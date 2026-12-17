# 技术文章收藏

用 Kotlin 编写的 Android 学习项目。输入关键词搜索 Hacker News，打开详情、收藏文章，也可以从 Compose 的「我的收藏」和 Fragment 的「XML 收藏」查看同一份数据。离线时可以查看最近一次成功搜索的结果和已收藏的详情字段。原文仍需联网。

[学习进度](docs/android-learning-progress.md) · [异常与卡顿复盘](docs/debugging-practice.md) · [双端面试演练](docs/interview-practice.md)

## 运行 Debug 版

用 Android Studio 打开含 `settings.gradle.kts` 的仓库根目录，安装 Android SDK Platform 37、Build Tools 36.0.0 和 Platform Tools。Gradle Wrapper 版本为 9.6.0，仓库的 Daemon 配置指定 JDK 25。首次同步需要能下载依赖或具备对应缓存。运行设备最低为 Android 7.0（API 24）。

选择 `app` 和 `debug` 后点击 Run。也可以在仓库根目录使用 PowerShell，以下命令假定 `adb` 在 PATH 中。

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest
adb devices -l
.\gradlew.bat :app:connectedDebugAndroidTest
```

第一条命令可在无设备时执行。最后一条需要处于 `device` 状态的测试设备。设备测试使用模拟搜索仓库和独立的 Room 内存库。测试中第一次搜索 `Swift` 会失败，方便验证重试。普通安装包使用真实接口。

| 想验证什么 | 从哪里看结果 |
| --- | --- |
| 协程、数据映射、收藏和链接处理 | `app/build/reports/tests/testDebugUnitTest/index.html` |
| 搜索重试、收藏及跨页面同步 | 在 Android Studio 运行 `ArticleNavigationTest.favoriteRoundTripAfterSearchRetryKeepsBothListsAndDetailInSync` |
| 旋转、任务恢复与数据库重开 | `ArticleNavigationTest`、`ArticleTaskRestoreTest`、`FavoriteArticleDaoTest` |

## 构建并签名练习版

| 项目 | Debug | 练习版 Release |
| --- | --- | --- |
| applicationId | `com.example.myapplication` | `com.example.myapplication.practice` |
| 版本 | `1.0` | `1.0-practice` |
| 用途 | 断点、日志、设备测试 | 检查优化后的安装包、签名和真机行为 |
| 签名 | Android 调试密钥 | 本机创建的独立练习密钥 |

两版可同时安装，数据库各自独立。练习版只在指定 `-PpracticeRelease=true` 时使用独立包名，默认 Release 的包名不变。

在 Windows PowerShell 中将 JDK 的 `bin` 目录加入 PATH。签名脚本从 `ANDROID_HOME` 或 `%LOCALAPPDATA%\Android\Sdk` 查找 SDK，也可传入 `-Sdk`。依次执行以下命令，构建成功后再签名。

```powershell
.\gradlew.bat :app:assembleRelease -PpracticeRelease=true
if ($LASTEXITCODE -ne 0) { throw "Release build failed" }
.\tools\sign-practice.ps1
```

脚本先核对包名、调试标志和文件对齐，再签名并验证。首次运行会在仓库的上一级目录创建 `.android-learning-signing`，后续运行复用其中的 PKCS12 密钥和经 Windows DPAPI 保护的密码文件。保留这两份本机文件，勿提交或分享。这个密钥只用于练习。签名包输出到 `build/practice/articles-practice-release.apk`，执行 `clean` 会删除构建产物。

## 真机验收

连接已授权的测试手机，确认 `adb devices -l` 中只出现目标设备。若有多台设备，给每条命令加上 `-s 设备序列号`。从命令行启动可以避免点错同名应用。

```powershell
adb install -r .\build\practice\articles-practice-release.apk
adb shell am start -n com.example.myapplication.practice/com.example.myapplication.MainActivity
```

| 步骤 | 操作 | 通过条件 |
| --- | --- | --- |
| 1 | 联网搜索 `Kotlin`，打开一篇有链接的文章 | 标题与列表一致，点击「打开原文」能交给浏览器 |
| 2 | 收藏并返回，分别打开「我的收藏」和「XML 收藏」 | 两处都是同一篇文章，各出现一次 |
| 3 | 回到搜索页，保持关键词不变。断网后从最近任务划掉练习版，再打开 | 关键词和结果恢复，刷新失败时仍能看缓存详情，收藏仍在 |
| 4 | 保持断网，改搜 `Swift`，再恢复网络并点「重试」 | 失败时不把 Kotlin 结果显示成 Swift，重试成功后结果更新 |
| 5 | 从「XML 收藏」进入详情取消收藏，返回再检查「我的收藏」 | 两个列表都移除了对应文章 |

记录设备型号、Android 版本、APK 的 SHA-256 和各步观察结果。若安装提示签名冲突，先核对设备上的包名和证书，保留已有应用数据。

## 阅读代码

- 输入与状态从 `ArticleSearchScreen`、`ArticleSearchViewModel` 读起。`ArticleNavigation` 负责绑定页面事件和返回栈。
- 请求与离线缓存见 `HackerNewsArticleRepository`、`CachingArticleRepository` 和 `SearchCacheDao`。
- 收藏从 `FavoriteArticlesViewModel` 进入 Room。对照 `FavoriteArticlesScreen` 和 `XmlFavoritesFragment`，观察同一份数据怎样驱动两套界面。
