# mini_pi — 项目事实（AI agent 必读）

## 模块地图

- `:core` — KMP 模块（当前仅 jvm target，JVM 11）。全部内核逻辑，禁止依赖 Android。
  `commonMain` 放纯逻辑；`jvmMain` 放平台实现（文件系统、进程、HTTP、JSONL）。
- `:app` — Android 前端（minSdk 24 / compileSdk 37 / targetSdk 37）。Compose UI + Domain 门面。
- `docs/prd/pico-android.md` — 需求与冻结接口清单。
- `DECISIONS.md` — 业务决策，动手前先查。

## 构建与验证（统一命令）

```powershell
$env:GRADLE_OPTS="-Dorg.gradle.java.installations.auto-download=false"
.\gradlew.bat :core:compileKotlinJvm --offline --console=plain   # core 编译
.\gradlew.bat :core:jvmTest --offline --console=plain            # core 单测
.\gradlew.bat :app:compileDebugKotlin --offline --console=plain  # app 编译（比 assembleDebug 快）
.\gradlew.bat :app:assembleDebug --offline --console=plain       # app 打包（仅集成门禁）
```

- 工具链：JDK 25（`JAVA_HOME=E:\android_studio\jbr`），Gradle 9.6.0（wrapper），AGP 9.5.3，Kotlin 2.2.10。
- 先 `--offline`；仅当缓存缺失报错时才联网重跑同一任务一次。
- 不要跑全量 `build`、不要跑 instrumented test、不要动 `libs.versions.toml`。

## 代码规范

- 非空断言 `!!` 禁止；`Any` 禁止作为业务类型；只用 coroutine，不用 Thread/Handler/GlobalScope。
- 单文件 ≤400 行、单函数 ≤60 行、无循环依赖。
- 注释默认零注释，只写代码读不出来的信息（守卫原因、平台怪癖、契约语义、决策来源）。
- 新增公开 API 必须与 `docs/prd/pico-android.md` §2 的冻结签名一致；禁止修改冻结签名。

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
