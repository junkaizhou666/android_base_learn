# 第 20 项 · iOS 与 Android 双端面试演练

这份材料以当前技术文章 App 为例，包含项目讲解、追问和实测证据。口述时只讲自己实际做过、验证过的部分。

## 一分钟项目介绍

> 这个 Android 项目解决了一个具体问题。用户搜索到一篇有用的文章后，即使换了搜索词或者没有网络，也能从收藏夹找回它。
>
> 首页和详情用 Compose，收藏列表我保留了两种实现，一种用 Compose，另一种用 Fragment、XML 和 RecyclerView。它们通过同一个 ViewModel 观察 Room，方便我比较两套 UI 怎样响应同一次数据变化。
>
> 最值得讲的是搜索。用户连续输入时，我用 300 毫秒防抖减少请求。旧请求即使在取消后才返回，也不能把新结果从界面或缓存里挤掉。我用可控的返回顺序写了测试，同时检查界面状态和最后存下的关键词。

## 演示顺序

1. 搜索 `Kotlin`，打开一篇文章并收藏。指出详情页如何区分「收藏中」与「已收藏」。
2. 改搜另一个词，从「XML 收藏」打开刚才的文章。说明详情读取点击行的快照，当前搜索结果不必包含它。
3. 在详情取消收藏，返回 XML 列表，再打开「我的收藏」。解释两个页面怎样得到更新。
4. 联网再搜一次 `Kotlin`，等结果返回。断网划掉应用并重开，演示缓存可读、刷新失败和联网重试。区分可用的本地详情字段和仍需联网的原网页。

## 面试官追问

### 输入一个词，数据经过哪些地方？

`ArticleSearchScreen` 的 `OutlinedTextField.onValueChange` 把输入交给 `ArticleSearchViewModel.onQueryChange`。ViewModel 将关键词写进 `SavedStateHandle`，取消旧任务，等待防抖窗口结束。`CachingArticleRepository` 先提供已有缓存，再通过 `HackerNewsArticleRepository` 发起 Retrofit 请求。接口返回的 `hits` 会过滤掉非法 ID 和空白标题。请求仍有效时，查询词和整页文章一起写入 Room。

ViewModel 更新 `StateFlow`，`ArticleNavigation` 用 `collectAsStateWithLifecycle()` 收集状态，`ArticleSearchScreen` 据此显示加载、结果、空列表或错误。相同关键词刷新失败时，用户仍可以浏览缓存。

### 已经取消旧请求，为什么还要检查协程状态？

取消需要被调用的代码配合。请求可能忽略了取消信号，稍后仍返回数据。缓存层在写 Room 前调用 `ensureActive()`，ViewModel 在更新界面前再检查协程状态。若只保护界面，当前页面看起来正确，离线重开却可能读到旧结果。

**可复现的边界场景**　运行 `ArticleSearchViewModelTest.lateResultFromCancelledSearchDoesNotOverwriteNewResults`。测试使用虚拟时间，不依赖网络速度。

| 时刻 | 操作或返回 | 验证点 |
| --- | --- | --- |
| 输入后 299 ms | 输入 `Swift` | 还没有发出 Swift 请求 |
| 300 ms | Swift 请求启动，用 `NonCancellable` 故意延迟返回。随即改搜 `Kotlin` | 旧任务收到取消信号 |
| 600 ms | Kotlin 请求先返回 | 页面显示 Kotlin |
| 所有任务结束 | 确认旧请求在取消后确实返回 | 页面和内存模拟缓存都保持 Kotlin |

2026-12-17 本机 JVM 测试通过。此用例检查的是应用逻辑和模拟缓存，真实设备重启后还需要检查 Room 落盘结果。

### 收藏按钮连点两次，为什么列表里只出现一条？

`FavoriteArticlesViewModel` 按文章 ID 记录正在执行的写操作，重复点击同一篇时跳过重复写入，其他文章仍可保存。数据库用 ID 做主键，插入冲突时执行 `IGNORE`。列表和详情分别观察 `observeAll()`、`observeFavorite(id)`，写入失败时提供重试。两篇标题相同的文章仍能分别收藏。

### 屏幕旋转、后台回收和重新启动有什么区别？

旋转时 Activity 通常会重建，作用域内的 ViewModel 可以保留。系统回收进程后，恢复原任务时可从 `SavedStateHandle` 取回输入。作为新任务启动时，从 Room 读取最近成功的查询和文章。`null` 表示初次读取尚未完成，空串表示用户明确清空，这两种状态混用会让旧缓存覆盖用户意图。

### iOS 经验能怎样迁移？

| iOS 经验 | 对应的 Android 实践 | 面试时要说清的区别 |
| --- | --- | --- |
| SwiftUI 状态驱动 UI | Compose 收集 `StateFlow` | 组合中记住的值、ViewModel 状态和数据库内容的保留期限不同 |
| Swift 并发任务的协作式取消 | `viewModelScope`、`Job.cancel()`、`ensureActive()` | 说明任务由谁持有，以及更新界面或缓存前在哪里检查取消 |
| UITableView 复用与差量更新 | RecyclerView、ListAdapter、DiffUtil | 按 ID 判定身份，按内容判定刷新。点击时重新取位置，绑定时覆盖空作者 |
| 本地持久化与列表观察 | Room DAO 和 Flow | 对照收藏表与单条搜索缓存，解释各自何时插入、替换和清空 |

## 口述自检

合上文档，试着在三分钟内完成项目介绍，画出搜索请求到界面的路径，并解释「为什么只防止旧结果刷新 UI 仍然不够」。能说出断言检查的两份数据，再结合一次设备演示说明结果，就有了这次面试练习的个人复盘依据。
