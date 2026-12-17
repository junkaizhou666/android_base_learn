# 第 17 项 · 搜索异常与卡顿复盘

2026-12-17 在两个独立副本中对照运行，基线为 `f0c7ff7`，另加本次的搜索调度测试。只在故障副本改动两行。正常副本、Git 工作区和练习 APK 保留原来的业务实现。

| 观察项 | 故障副本 | 正常副本 |
| --- | --- | --- |
| 非法文章 ID | 独立 JVM 的 main 线程抛出未捕获异常，进程退出码 1 | 退出码 0，跳过非法记录，返回两篇有效文章 |
| 模拟搜索期间的主线程 | Java Flight Recorder（JFR）记录到一次 500 ms 休眠 | 相同调用栈没有休眠事件，加载态测试通过 |

这里的 main 是 JVM 测试进程主线程。Android 设备上的 Logcat、界面帧时间和 Profiler 仍待采集，500 ms 休眠本身不能判定为 ANR。

## 案例一　搜索结果里有一个非法 ID

**复现**　在隔离副本的 `HackerNewsArticleRepository.search` 中，把 `hit.objectId?.toIntOrNull()` 改成 `hit.objectId?.toInt()`。运行 `HackerNewsArticleRepositoryTest.searchSendsKeywordAndMapsStoryResults`。它用本地拦截器返回包含 `123`、`124`、`bad` 和一条无标题记录的响应，复现不依赖线上数据。

**定位**　先看异常类型和输入，再找第一帧项目代码。通过独立 JVM 入口调用同一个用例时，异常没有被 JUnit 捕获。关键帧如下。

```text
Exception in thread "main" java.lang.NumberFormatException: For input string: "bad"
    at java.base/java.lang.Integer.parseInt(Integer.java:778)
    at com.example.myapplication.HackerNewsArticleRepository.search(HackerNewsArticleRepository.kt:61)
```

这里已经收到了 HTTP 响应。失败点是将服务端字符串映射为整数 ID，简单重复请求可能仍然拿到同一条脏数据。

**修复和复验**　恢复 `toIntOrNull() ?: return@mapNotNull null`，只跳过无效记录，保留合法数据。用原响应复验，得到 ID 为 123 和 124 的两条文章，顺序不变。与之不同，若整个响应缺少必需的 `hits` 字段，仓库将解析失败转成 `IOException`，页面可提示重试。

## 案例二　等待搜索结果时界面可能无法响应

**复现**　只在隔离副本的 `FakeArticleRepository.search` 中把 `delay(500)` 改成 `Thread.sleep(500)`。运行 `ArticleSearchViewModelTest.fakeSearchYieldsToTheMainDispatcherBeforeReturningResults`。运行至 `runCurrent()` 返回时，预期仍为 `Loading`，故障版本已变成 `Success`。

**定位**　断言失败只能证明状态变化的时机不对。继续检查 JFR 的 `jdk.ThreadSleep` 事件，才能确认调用线程在等待。以下为本次记录的关键字段。

```text
startTime = 07:57:31.373 (2026-12-17)
duration = 500 ms
eventThread = "main"
java.lang.Thread.sleep(long)
com.example.myapplication.FakeArticleRepository.search(...) line: 17
com.example.myapplication.ArticleSearchViewModel$search$1.invokeSuspend(...) line: 83
```

**修复和复验**　恢复 `delay(500)`。本例在模拟等待，挂起后调度器能继续处理其他任务。`runCurrent()` 返回时状态是 `Loading`，执行 `advanceUntilIdle()` 后变成 `Success`。在正常副本重跑全部 29 项 JVM 单测，均通过，JFR 中没有上述调用栈的休眠事件。若遇到真正的阻塞读写，应把阻塞操作移出主线程。

## 如何再跑一遍

在隔离副本中运行下面的命令。恢复上述两行后，再用相同命令核对结果。

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "*HackerNewsArticleRepositoryTest.searchSendsKeywordAndMapsStoryResults" --tests "*ArticleSearchViewModelTest.fakeSearchYieldsToTheMainDispatcherBeforeReturningResults"
```

如需自己录制 JFR，可在 IntelliJ 或 Android Studio 的 JUnit 运行配置中给测试 JVM 添加 `-XX:StartFlightRecording=filename=diagnostic.jfr,settings=profile,dumponexit=true`，用 `jfr print --events jdk.ThreadSleep diagnostic.jfr` 检查对应调用栈。

**设备补验**　只在隔离的 Debug 测试工程复现。异常场景需要注入同一份固定响应，不能依赖真实接口恰好返回非法 ID。Logcat 选择应用进程，记录异常类型、首个项目栈帧及触发操作。卡顿场景使用设备测试里的假仓库，运行搜索测试时在 Android Studio Profiler 录制 System Trace。对比修复前后主线程的等待区间和帧时间，保留设备型号、系统版本与两次记录。
