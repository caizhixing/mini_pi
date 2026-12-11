# mini_pi — 项目事实（AI agent 必读）

## 模块地图（v2，五模块）

- `:core` — KMP 模块（当前仅 jvm target，JVM 11）。全部内核逻辑与平台实现（文件系统、进程、HTTP、JSONL），禁止依赖 Android。
- `:shared` — 纯 Kotlin/JVM 领域层（`java-library` + `kotlin.jvm`，JVM 11）。Settings/ChatEngine/EnginePaths 门面与 `PreferencesSettingsStore`，`api(:core)`。
- `:ui` — Compose Multiplatform UI 层（KMP：`jvm` + `android`）。`MiniPiApp`、主题/Token、`ChatViewModel`、会话侧栏；Android target 用 `com.android.kotlin.multiplatform.library`，jvm target JVM 11。
- `:app` — Android 前端（minSdk 24 / compileSdk 37 / targetSdk 37）。薄壳：Application/Activity + `MiniPiAppChrome` + `DataStoreSettingsStore`。
- `:desktop` — Windows 桌面（Compose Desktop，JDK 21）。`Main.kt` 窗口/DPI 钳制、jpackage 打包、便携 zip；`runtimeOnly kotlinx-coroutines-swing`。
- `docs/prd/pico-android.md` — v1 需求与冻结接口清单。
- `docs/prd/pico-v2-kmp-windows.md` — v2 需求、模块边界与冻结接口清单（§2.2）。
- `DECISIONS.md` — 业务决策，动手前先查。

## 构建与验证（统一命令）

```powershell
$env:GRADLE_OPTS="-Dorg.gradle.java.installations.auto-download=false"
.\gradlew.bat :core:compileKotlinJvm --offline --console=plain    # core 编译（任务名带 Jvm）
.\gradlew.bat :core:jvmTest --offline --console=plain             # core 单测（147）
.\gradlew.bat :shared:test --offline --console=plain              # shared 单测（32）
.\gradlew.bat :ui:jvmTest --offline --console=plain               # ui 单测 + 12 张截图生成
.\gradlew.bat :app:compileDebugKotlin --offline --console=plain   # app 编译（比 assembleDebug 快）
.\gradlew.bat :app:testDebugUnitTest --offline --console=plain    # app 单测
.\gradlew.bat :app:assembleDebug --offline --console=plain        # app 打包（仅集成门禁）
.\gradlew.bat :desktop:createDistributable --offline --console=plain  # 需 MINIPI_JDK_HOME=JDK21
.\gradlew.bat :desktop:packagePortableZip --offline --console=plain   # 需 MINIPI_JDK_HOME=JDK21
```

- 工具链：JDK 25（`JAVA_HOME=E:\android_studio\jbr`）构建；jpackage/产物用 JDK 21（`MINIPI_JDK_HOME` 指向本地 JDK21，缺失会 fail fast）。
- 版本矩阵：Kotlin 2.2.10 / Gradle 9.6.0 / AGP 9.5.3 / CMP 1.10.3 / Compose BOM 2026.02.01（Android）/ coroutines 1.10.2 / lifecycle 2.9.6 / datastore 1.1.7 / ktor 3.2.4 / serialization 1.8.1。
- UI 截图由 `:ui:jvmTest` 的 `ComposeSmokeTest`（`ImageComposeScene`）生成 12 张 PNG 到 `ui/build/screenshots/`，并断言进程内两次渲染一致；`-DupdateScreenshots=true` 时复制到 `docs/design/screenshots/`。仓库没有基线截图 diff 框架（G3 的「12 张一致」是两次生成后人工 sha256 复核结论，不是自动门禁）。
- 产物输出默认 `E:\demo\agents_demo\artifacts\`，可用环境变量 `MINIPI_ARTIFACTS_DIR` 覆盖；产物不进 git。
- 先 `--offline`；仅当缓存缺失报错时才联网重跑同一任务一次。
- 不要跑全量 `build`、不要跑 instrumented test、不要动 `gradle/libs.versions.toml`。

## 代码规范

- 非空断言 `!!` 禁止；`Any` 禁止作为业务类型；只用 coroutine，不用 Thread/Handler/GlobalScope。
- 单文件 ≤400 行、单函数 ≤60 行、无循环依赖。
- 注释默认零注释，只写代码读不出来的信息（守卫原因、平台怪癖、契约语义、决策来源）。
- 新增公开 API 必须与 `docs/prd/pico-v2-kmp-windows.md` §2.2 的冻结签名一致；禁止修改冻结签名（v1 Android 冻结清单见 `docs/prd/pico-android.md` §2）。
- `:shared`/`:ui` 不得引入任何 Android 专有 API（`android.*`）：`:shared` 保持纯 JVM，`:ui` 的 `commonMain` 保持可跨端。

## 提交与署名

- commit 正文写清改了什么、为什么；尾部空一行加 Git trailers：

```
AI-Role: worker
AI-Model: ss/deepseek-flash[1m]
AI-Level: unknown
```

- 不要 `git push --force`；不要直接推 `main`（main 只接受 PR 合并）。

## 分支与 worktree

- 分支名 `feat/issue-<N>`，worktree 固定放 `E:\demo\agents_demo\.worktrees\wt-issue-<N>`。
- PR body 写 `Relates to #<N>`，并附署名块。
