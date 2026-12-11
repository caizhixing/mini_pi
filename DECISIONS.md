# DECISIONS

按业务问题索引。需求变更前先查这里，避免把深思熟虑的行为当垃圾清掉。

## 模型选型（流程约束，非 PRD）

- 日期：2026-12-11
- 背景：`multi-agent-pr-flow` 要求三角色模型分离（worker 与 reviewer 不同家族，review 用最高档）。
- 选定：主 agent / worker / reviewer 均为 `ss/deepseek-flash[1m]`（provider `ss`）。
- 被否：无。运行环境只暴露这一个模型路由，不存在可分离的候选。
- 违例记录：worker 与 reviewer 同家族，跨模型复核退化为**独立上下文复核**（reviewer 不继承 worker 对话）。
  记录为已知流程违例，不伪造模型名；issue/PR 署名如实写 `ai_model: ss/deepseek-flash[1m]`。

## D1 为什么用 JSONL 而不是 SQLite

- 会话是 append-only 事件流，天然适合一行一条记录；损坏一行不影响其他行。
- SQLite 需要 schema/迁移/事务，对 ≤2200 行的教学项目是过度设计。

## D2 为什么只做单层压缩

- 多层压缩（branch summary、递归摘要）收益低、测试成本高；单层锚点 + 保留 20000 token 已覆盖长会话。
- 切点不落 toolResult 之上，避免 toolCall 与 toolResult 失配。

## D3 Android 前端为什么把会话目录放 filesDir

- PRD 原为 `~/.pico/sessions`（桌面 CLI 概念）；Android 上没有可写的 HOME，应用私有目录是等价物。
- 选定：`context.filesDir/sessions/<cwd-slug>/<timestamp>-<hash>.jsonl`；`cwd` 概念保留为「工作区根」，
  v1 固定为 App 私有 workspace 目录，UI 显示为「工作区」。被否：SAF 目录选择（v1 无必要，且需要权限矩阵）。

## D4 API Key 存哪

- 选定：DataStore Preferences 明文存储（应用私有目录）。被否：EncryptedSharedPreferences（依赖加密库且 v1 无上传风险面）；
  Keystore 加密（设备兼容性与调试成本高）。
- 隐私：key 只进 HTTP Authorization 头，不进日志、不进会话 JSONL、不进崩溃上报。
- 设置页展示时做遮罩（只显示后 4 位）。

## D5 provider 只做 DeepSeek（OpenAI 兼容）

- 选定：`https://api.deepseek.com/chat/completions`，SSE 流式；`deepseek-chat` 默认，`deepseek-reasoner` 可选。
- 被否：多 provider 抽象（PRD 明确砍掉）；直接接 pi 的 provider 层（其结构依赖 TS 运行时）。
- 流中断：重试一次（2s 退避）；401/402/403 不重试；400 + context_length 强压一次后重试一次。

## D6 写操作确认在 Android 上怎么表达

- 选定：`beforeToolCall` 钩子发出确认请求 → UI 弹窗 → 返回 `BeforeToolCallResult.Allow/Block`。
  「本会话总是允许」记在 ChatEngine 内存里，进程重启失效。
- 被否：常驻通知栏交互（v1 复杂）；-p 模式（Android 无命令行，用「只读模式」开关等价：关闭写工具确认即全部拒绝）。

## D7 edit 的并发保护

- PRD 的 Q7 建议：`expectedModifiedAt` 与磁盘 mtime 不一致时返回 Conflict 而不是覆盖。
- 选定：实现该检测（`EditOutcome.Conflict`）；Android 端的 `JvmWorkspace` 已提供 mtime。

## D8 前台/后台

- 选定：Agent 跑在 ViewModel 的 `viewModelScope`；离开页面不中断，`StateFlow` 保留历史。
- 被否：ForegroundService（v1 无需常驻通知）；WorkManager（不适配交互式工具确认）。

## D9 测试怎么在不联网下跑

- 选定：`FakeLlmProvider`（可编排脚本化响应：文本/工具调用/错误/截断/非法响应）+ `FakeWorkspace`/临时目录。
- 集成门禁不需要 API key；真机手工验证走「DeepSeek key 由用户填」路径。

## D10 提示词里的 git 状态

- Android 无 git 命令可靠依赖（`/system/bin/sh` 可能没有 git）；选定：`EnvironmentInfo.gitStatus` 尽力而为，
  取不到则留空，不阻塞发送。被否：自带 JGit（体积大）。

## D11 为什么 app 用 ChatEngine 门面而不是 ViewModel 直连 core

- Compose UI 只依赖 `ChatEngine`（domain 层），core 的 Agent/事件/会话细节不泄漏到 UI。
- 被否：ViewModel 直接用 Agent（UI 与 core 耦合，PRD §10 分层要求 Repository/UseCase 唯一入口）。

## D12 写操作确认的实现位置（与 D6 的偏差记录）

- 背景：D6 设想用 `beforeToolCall` 钩子发确认，但 core `Agent` 内部固定构造 `AgentLoopHooks()`，
  未暴露 app 可注入的钩子；core 接口冻结，本轮不允许改。
- 选定：app 层 `ConfirmingTool` 装饰器包装 write/edit/bash，工具入口先过 `ConfirmationBroker`
  （ALLOW/DENY/ALWAYS、只读模式拦截、关闭时拒绝挂起请求），拿到 Allow 才真正执行。
  bash 只对写命令确认（只读白名单 app 侧镜像），BashTool 自带 gate 恒 ALLOW 避免二次确认；
  `ConfirmationBroker.gateFor` 仍保留以适配 BashTool 签名与后续 core 接入。
- 偏差影响：确认请求的 `toolName` 由装饰器提供，命令摘要沿用 app 的 `ConfirmationRequest`；
  后续 core 若暴露 beforeToolCall 注入点，应迁回 core 钩子并删除 `ConfirmingTool`（届时本决策作废）。
- 被否：修改 core 冻结 API 加钩子（本轮禁止）；在 core BashTool 内改拒绝文案（污染 core 通用语义，
  且只读模式文案由 app 的 broker 决定）。

## D13 initialize 幂等与真实 Agent 重建语义

- 背景：core `ChatEngineImpl.initialize()` 每次都 `replaceAgent()`，而 `replaceAgent()` 先 `activeAgent?.abort()`
  （`ChatEngineImpl.kt:223-227`），会中断进行中的一轮；Android 返回键结束 Activity 后重进时，新 ViewModel 若无条件
  `initialize()` 会触发 core 侧 abort，把引擎里仍在运行的流打断（PRD §3.6 要求离开页面不中断）。
- 选定：`ChatViewModel` 仅在 `engine.state.value.sessionId.isBlank()` 时调用 `initialize()`
  （`ChatViewModel.kt:68-77`），否则只 `refreshSessions()` 并标记 initialized；有回归测试
  `existing engine session skips initialize and keeps streaming state` 覆盖。
- 被否：改 core `initialize()` 为幂等（core 公开接口冻结）；让 Activity 常驻不重建 ViewModel（不解决进程内重建）。

## D14 temperature 设置延后

- 背景：issue #6 要求设置页可选温度，但 `AppSettings` 是冻结契约，本轮禁止改 domain/公开签名。
- 选定：UI 不展示温度设置，请求固定使用 provider 默认；单独开 issue #16 跟踪（需扩 `AppSettings` 契约 + DataStore 持久化 +
  `SettingsProvider.temperature: Float?` 映射 + 取值校验，属契约变更，须显式评审后再做）。
- 被否：UI 放一个不落盘的假设置（用户会误以为生效）；直接改冻结 `AppSettings`（违反冻结签名）。

## D15 UI 实现细节决策（导航 / 会话快照 / 二次停止）

- 导航：`AppRoute` + `rememberSaveable` 状态路由，不引入 `navigation-compose`（不新增依赖，3 屏规模足够）；
  被否：Navigation3（引入依赖并拆 NavHost，收益低）。
- 会话列表：打开 sheet 时刷新快照，非实时 Flow 订阅；v1 可接受，登记 issue #18。
- 二次停止关闭会话（PRD §3.6 U2）：本轮未实现，仅 abort（issue #6 只要求 abort）；需产品确认语义后落地，登记 #18。
- 新增 `MiniPiApplication.kt` + manifest 单行注册：main 上 `AppContainer` 原先无人实例化，进程级引擎需要 Application 持有；
  属「新文件 + 一行注册」挂点级改动，未改存量逻辑。

## D16 会话投影首条保留 id 保底

- 背景：`SessionProjection` 对最后一条 compaction 若在 entries 中找不到 `firstKeptEntryId`，原实现 `?: entries.size`
  会把全部历史当作「已被摘要替代」（只剩摘要），属静默丢数据；`SessionAppender` 的 `projectedEntryIds` 对同一缺口用
  `?: 0`（保留全部），两处语义不一致。
- 选定：`SessionModels.kt` 改为 `?: 0`，与 appender 语义对齐；由 `SessionProjectionTest`（6 用例）覆盖，含「首条保留 id
  缺失时保留全部历史」。
- 被否：改为抛错（历史会话文件容错优先）；只改 appender（投影路径仍是丢数据）。

## D17 v2 工具链组合：CMP 1.10.3 + Kotlin 2.2.10 + Gradle 9.6

- 日期：2026-12-11
- 背景：issue #22 需验证 Compose Multiplatform（androidTarget + jvm）与 Compose Desktop 打包在本仓库
  AGP 9.5.3 / Kotlin 2.2.10 / Gradle 9.6.0 / JDK 25 组合下可用。
- 选定：沿用 PRD D-v2-2 的 CMP 1.10.3。证据：`:ui:compileKotlinJvm`、`:desktop:compileKotlin`、
  `:desktop:createDistributable`（AppImage）全部通过，打包产物 `MiniPi.exe` 可启动并渲染深色主题窗口。
- 被否：回退 CMP 1.9.3（未触发，无需降级）。

## D18 `:ui` 的 Android target 用 `com.android.kotlin.multiplatform.library`

- 日期：2026-12-11
- 背景：AGP 9.5.3 起 `com.android.library` 与 `org.jetbrains.kotlin.multiplatform` 不再兼容（报错要求
  AGP 9.0+ 使用 KMP Android 插件）。
- 选定：`ui/build.gradle.kts` 应用插件 `com.android.kotlin.multiplatform.library`，在 `kotlin {}` 内用
  `androidLibrary { namespace/compileSdk/minSdk/jvmTarget }` 配置（compileSdk 37 / minSdk 24，与 `:app` 对齐）。
- 被否：在 gradle.properties 关 `android.builtInKotlin`/`android.newDsl`（全局开关会影响 `:app`，`:app` 依赖
  AGP 内置 Kotlin 编译）。

## D19 jpackage 用 JDK 21，经 `MINIPI_JDK_HOME` 注入

- 日期：2026-12-11
- 背景：Gradle/JDK 25 运行构建，但 `createDistributable` 的 jpackage 需要 JDK 21（本机
  `C:\Users\caizhixing\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2`）。
- 选定：`desktop/build.gradle.kts` 读环境变量 `MINIPI_JDK_HOME` 赋给
  `compose.desktop.application.javaHome`；未设置时回退 Gradle 当前 JDK。CI/本地只需导出该变量。
- 被否：把 JDK21 路径硬编码进构建脚本（不可移植）；改用 Gradle toolchain 自动探测（jpackage 需完整 JDK，
  且不能依赖自动下载）。

## D20 依赖版本内联，不改 `gradle/libs.versions.toml`

- 日期：2026-12-11
- 背景：issue #22 禁止修改 `gradle/libs.versions.toml`，但需要新增 CMP/Compose 插件与 lifecycle 依赖。
- 选定：插件版本写在 `settings.gradle.kts` 的 `pluginManagement.plugins`，库版本（
  `org.jetbrains.androidx.lifecycle:*:2.9.6`）内联在 `ui/build.gradle.kts`；coroutines 复用 toml 既有 alias。
- 被否：把新版本加进 toml（违反 issue write scope）。待后续 issue 统一收敛进 version catalog。

## D21 关闭 compose 插件的 WiX 下载任务（AppImage 不需要）

- 日期：2026-12-11
- 背景：compose 插件在 Windows 上为所有 jpackage 任务挂 `downloadWix`/`unzipWix`（`createDistributable`
  也依赖），其内置 Download task 在 Gradle 9.6 下执行期调用 `Task.project`，与仓库开启的
  `org.gradle.configuration-cache=true` 冲突，且离线不可用；v2 只打 AppImage，jpackage app-image 不使用 WiX。
- 选定：`gradle.properties` 设 `compose.desktop.application.downloadWix=false` 跳过插件 WiX 任务；
  `desktop/build.gradle.kts` 自建空目录任务 `prepareWixToolsetDir` 并显式设置
  `AbstractJPackageTask.wixToolsetDir`，满足属性校验。结果：离线 `createDistributable` 通过且配置缓存正常存储。
- 被否：`--no-configuration-cache` 跑打包（降低配置缓存收益，且不在统一验收命令内）；保留 WiX 下载
  （离线必失败）。若后续要打 MSI/EXE，需移除该属性并恢复 WiX 安装目录。

## D22 `SYSTEM` 主题在桌面兜底 DARK

- 日期：2026-12-11
- 背景：`:ui` 的 `MiniPiTheme` 支持 DARK/LIGHT/SYSTEM；Android 可用 `isSystemInDarkTheme()`，JVM 桌面目标
  无对应的跨平台系统主题 API。
- 选定：`SystemTheme.kt` 用 expect/actual：androidMain actual 返回 `isSystemInDarkTheme()`，jvmMain actual
  返回 `null`，`MiniPiTheme` 在 SYSTEM 且无系统值时回退 `MiniPiColorTokens.Dark`（与桌面默认深色一致）。
- 被否：在 `:ui` 里查 AWT/系统属性（`:ui` 公共代码不得串 AWT，且桌面无可靠深色模式探测）。

## D23 `:shared` 保持纯 Kotlin/JVM，编译任务名是 `:shared:compileKotlin`

- 日期：2026-12-11
- 背景：issue #22 验收命令写 `:shared:compileKotlinJvm`，但 PRD D-v2-1 明确 `:shared` 是纯 JVM 模块
  （`kotlin("jvm")`），且 PRD FR-17 只要求 `:shared:test`。
- 选定：按 PRD 用 `kotlin("jvm")`，验收时以 `:shared:compileKotlin` 替代；`:shared:test`、`:ui:jvmTest`
  空源集 NO-SOURCE 通过。
- 被否：为凑任务名把 `:shared` 改成 KMP jvm target（增加 expect/actual 复杂度且与 PRD 决策冲突）。

## D24 `ChatUiState` 加性新增 `currentSessionId`（PRD D-v2-20）

- 日期：2026-12-11
- 背景：PRD v2.1 FR-14 要求会话列表「当前高亮」，但 §2.2.1 把 `ChatUiState` 冻结为 v1 字段（v1 没有
  当前会话标识），#24 实现时无法在不改契约的前提下高亮；这是 PRD v2.1 的内部冲突。
- 选定：PRD 升 v2.2，在 `ChatUiState` **末尾**加 `val currentSessionId: String? = null`。带默认值属加性
  扩展：v1 构造点、copy、测试与 `chatItems()` 语义均不受影响；`ChatViewModel` 从 engine 状态映射当前
  会话；两端共用同一状态语义。UI 选中态由该字段驱动。
- 被否：从 `ChatViewModel` 另开 `currentSessionId: StateFlow`（同样动冻结公共 API，且状态双源）；
  UI 侧用 `sessions` 顺序/最近时间推断（会错标）；不加高亮（违反 FR-14）。

## D25 多智能体角色同族模型

- 日期：2026-12-11
- 背景：用户明确 v2 全部角色（lead/worker/reviewer）使用同一模型 `ss/deepseek-flash[1m]`；PRD D-v2-8 要求角色模型尽量不同族以避免同源盲区。
- 选定：**尊重用户指令，同族使用**。补偿手段：每 PR 由固定 reviewer 独立 worktree 复跑门禁 + lead 独立复核 + 逐 PR 前置检查清单 + PRD §2 冻结签名逐字节比对；同源风险如实登记。
- 被否：为满足形式换用其他模型（违背用户明确指令，且角色分工仍独立）。

## D26 v1 返回键语义修复来源（issue #34）

- 日期：2026-12-11
- 背景：#26 复核发现 v2 返回键与 v1 三处子行为不一致（未配置保存后应退出而非回聊天、确认弹窗应吞返回、侧栏打开先关侧栏）；根因是 `:ui` 缺返回键表达，app 不能重复 `BackHandler`（FR-6 薄壳 + FR-10 边界）。
- 选定：建 **issue #34** 在 `:ui` 新增 `internal fun backAction(...)` 纯函数 + `PlatformBackHandler` 消费（SWALLOW > CLOSE_DRAWER > BACK_TO_CHAT > EXIT_APP），#26 合入后回归。
- 被否：在 `:app` 补 `BackHandler` 重复消费（违反 FR-6/FR-10，与薄壳目标冲突）；不阻塞先合并 #26（会留下契约违反）。

## D27 Windows 最小窗口按 dp 语义钳制

- 日期：2026-12-11
- 背景：150% 缩放下 `setMinimumSize(Dimension(960,600))` 按物理像素解释，实际最小只有 640×400dp，违反 FR-4。
- 选定：在 AWT 用户坐标（dp）侧于 `componentResized` 钳制，且在最后一次 resize 后**延迟 120ms 再校正一次**（拖拽期间即时 `setSize` 会被原生尺寸消息覆盖）；不乘 density，不影响默认 1280×820dp。
- 被否：`minimumSize × density`（会抬高默认窗口、破坏默认尺寸）；仅即时校正（拖拽后仍停在 ~722×233 物理）。

## D28 README 分区写入与合并策略

- 日期：2026-12-11
- 背景：#25（Windows 段）与 #26（Android 段）并行改 README，存在重叠冲突；#33 又重写了 v2 README 结构。
- 选定：worker 各写各的「段」以降低冲突；先合并者定结构，后合并者 `git merge origin/main` 并在**保留新版结构**前提下并入自己的小节（#25 的 Windows 小节插入 Android 段后）。
- 被否：让 worker 全量重写 README（冲突更大）；冻结 README 到全部代码合并后再写（文档落后于 PR）。

## D29 desktop 复用 v1 设置存储（HKCU），数据目录仍在 %APPDATA%

- 日期：2026-12-11
- 背景：v1 设置存 HKCU `JavaSoft\Prefs\com\mini\pi\settings`（12 键），会话/工作区在 `%APPDATA%\MiniPi\{workspace,sessions}`。
- 选定：desktop 复用 `PreferencesSettingsStore` 读写同一 HKCU 键，保证 v1→v2 升级后设置不丢；数据目录继续走 `EnginePaths` 的 `%APPDATA%\MiniPi` 布局。
- 风险（复审 N3，D-v2-18 补记）：`java.util.prefs` 不是 Android 官方 API，`:shared` 中 `PreferencesSettingsStore` 会被打进 APK 但 Android 侧不调用（Android 走 `app` 的 `DataStoreSettingsStore`）；类校验/初始化风险留在 APK 内，后续若 Android 误用需以 lint 或测试兜底，不视为当前阻塞。
- 被否：把设置迁到 `%APPDATA%\MiniPi\settings.json`（破坏 v1 升级兼容、需迁移逻辑）。

## D30 产物版本常量位置

- 日期：2026-12-11
- 背景：zip/exe 版本 `2.0.0` 需可追踪，但项目禁止改 `libs.versions.toml`（v2 D-v2-3）。
- 选定：版本常量放在 `desktop/build.gradle.kts`（`appVersion` / jpackage `--app-version`），与 catalog 解耦并在 PR 注明。
- 被否：改 toml 增 app 版本（影响全模块依赖解析，违反 D-v2-3）。

## D31 未配置保存行为（N7）留作后续 issue

- 日期：2026-12-11
- 背景：v1 未配置（apiKey 空）点保存后停留在设置页；v2 `:ui` 当前回聊天页。属于 FR-10 边界语义，不影响 G4 门禁。
- 选定：#26 不修，登记为后续 issue 候选（与 #18 合并考虑），在 PR body/issue 评论如实标注。
- 被否：本轮在 `:ui` 加未配置拦截（会扩大 #26 scope、需产品决策「空配置是否允许保存」）。

## D32 LIGHT/SYSTEM 冷启动首帧先深后浅

- 日期：2026-12-11
- 背景：主题来自 DataStore 异步读取（协程规范禁止同步阻塞读），冷启动首帧只能按默认 DARK 绘制，再切 LIGHT/SYSTEM。
- 选定：接受该顺序（无白闪，默认深色），在 PR body 与使用文档登记为已知限制；不引入同步读/额外持久化。
- 被否：`runBlocking` 同步读 DataStore（阻塞启动、违反协程规范）；把主题写入 SharedPreferences 双读（新增双源不一致风险）。

## D33 v2 覆盖率基线沿用 v1 数字

- 日期：2026-12-11
- 背景：v1 基线 core 94.27%/94.65%/96.35%（branch 41.14% 历史快照）；v2 只新增迁移/UI 代码，不设新硬阈值。
- 选定：以 v1 数字为对照基线，用 jacoco init script 复测 core；`:ui` 覆盖率如实报告；G7 未覆盖路径逐条列出（设备档、API Key 端到端等）。
- 被否：强行把 `:ui` 提到 90%（工作量无上限，且大部分为 Compose 渲染代码，边际收益低）。
- v2 实测（2026-12-11，`:core:jvmTest`/`:shared:test`/`:ui:jvmTest` 全量重跑后 jacoco 汇总，报告在仓库外 `artifacts/v2-gate/coverage/`）：
  - `:core` 行 94.27%（1564/1659）、分支 74.46%（688/924），与 v1 基线一致；
  - `:shared` 行 90.10%（355/394）、分支 61.94%（96/155）；纯域类（`AppSettings`/`ThemeMode`/`EnginePaths`/`SettingsKeys`/`BashCommandPolicy`/`ConfirmationBroker`/`ConfirmingTool`/`ToolSetFactory` 及 `PreferencesSettingsStoreKt`）行覆盖 100%，状态层 `shared.domain.impl` 包行覆盖 89.74%（280/312），较 PRD G2 的「状态层 ≥90%」低 0.26pp——如实登记为 v2 偏差，不在文档收尾中改测试；
  - `:ui` 行 81.11%（2443/3012）、分支 55.98%（496/886），`ui.chat` 76% 为最大缺口，与 D33 原判断一致（Compose 渲染代码为主）。


## D34 G6 证据的像素语义

- 日期：2026-12-11
- 背景：最小窗口验证需区分逻辑像素（截图）与物理像素（`GetWindowRect`）。在 150% DPI 下两者不一致。
- 选定：截图按逻辑像素记录，物理尺寸用 per-monitor DPI-aware 的 `GetWindowRect` 数值佐证（表格同时给两种数字）；PR 注明证据性质。
- 被否：只用截图断言（150% 下无法证明物理钳制）；只用 API 数值（缺少可视化证据）。

## DECISIONS ↔ PRD D-v2-* 编号映射（#22 review N6 收敛）

PRD §9 用 `D-v2-N`，本文件用 `DNN`；两者并存，映射如下（其余 D-v2-* 在对应 issue/PR 内直接落地，无独立 DECISIONS 条目）：

| PRD 决策 | 本文件条目 | 说明 |
|---|---|---|
| D-v2-1 | D23 | `:shared` 保持纯 Kotlin/JVM（任务名 `:shared:compileKotlin`） |
| D-v2-2 | D17 | CMP 1.10.3 + Kotlin 2.2.10 实测可用，未触发 1.9.3 降级 |
| D-v2-5 | D21 | 只打便携 AppImage，关闭 WiX 下载任务 |
| D-v2-8 | D25 | 三角色同族模型的违例与补偿 |
| D-v2-10 | D26 | 返回键语义修复（`backAction` + `PlatformBackHandler`） |
| D-v2-17 | D29 | desktop 复用 v1 HKCU 设置，v1→v2 不丢配置 |
| D-v2-20 | D24 | `ChatUiState.currentSessionId` 加性扩展 |

## PRD 外决策清单（issue #27 收尾，2026-12-11）

1. LIGHT/SYSTEM 冷启动首帧先深后浅（D32，Android FR-4 已知限制）。
2. 未配置保存后回聊天页 vs v1 停留设置页（D31，留 issue）。
3. `sessions/` 等目录仍参与 Android 自动备份（v1 契约未改；仅 `datastore/` 按 FR-21 排除）。
4. app 侧只保留 5 个单测（`ChatViewModelTest` 21 用例迁 `:ui`，FR-20 薄壳的预期结果）。
5. desktop `runtimeOnly kotlinx-coroutines-swing`（`:ui` 依赖 `Dispatchers.Main.immediate`；catalog 已声明版本，未改 toml）。
6. zip 首次冷启动可能 >3s（杀软扫描 JRE），warm 启动 ≤2s 达标。
7. zip 用 jpackage 打包（JDK21）+ Gradle 构建（JDK25）；jpackage 规范上不保证产物字节可复现（含时间戳等元数据），但本环境本轮独立复跑 exe/zip sha256 逐字节一致（见 PR #37 证据），以本轮 sha256 为准。
8. G6 最小窗口证据为逻辑像素截图 + 物理 rect 数值双证（D34）。
9. 三角色同族模型（D25）。
10. v1 的 `datastore/` 备份排除依赖 Android backup XML（无 OS 级 verify，静态证据为据）。

## D35 v3 多 agent PR 流程：沿用 D25 同族选型

- 日期：2026-12-11
- 背景：multi-agent-pr-flow 阶段 0 要求三角色模型由用户选定，worker 与 reviewer 不同家族；当前环境只暴露 `ss/deepseek-flash[1m]` 一个路由。D25 已登记 v2 的同族选型与补偿。
- 选定：main = `ss/deepseek-flash[1m]`（level unknown）；worker = `ss/deepseek-flash[1m]`（默认档）；reviewer = `ss/deepseek-flash[1m]`（max）。用户明确选择同家族组合，v3 沿用 D25 的违例与补偿。
- 补偿：reviewer 独立上下文进场、不继承 worker 对话，按 `review-rubric.md` 七项硬门禁复核；review 用 max 推理档；主 agent 逐 PR 独立 gate。
- 豁免：按 skill 阶段 0 登记，本流程执行期间本项目仓库与 worktree 的红线 15（git 操作）、红线 16（ADB/模拟器/本项目 app 界面验证）放开；不外溢到其他项目、仓库或 app。
- worktree 根：`E:\demo\agents_demo\.worktrees`，命名 `wt-issue-<N>` / `wt-review-<P>`。
- 署名：每次 issue/PR/评论/commit 写实际模型与 level；不可见写 `unknown`，不伪造。主 agent 产出 `ss/deepseek-flash[1m]` / `unknown`。

## D36 Android 端只做纯 app 层，不接 Shizuku/adb/root/RoleManager

- 日期：2026-12-11
- 背景：v3 目标是「尽可能大的 Android 控制权」；特权通道能补无障碍盲区，但用户明确否掉。
- 选定：只走普通 app 能拿到的运行时权限、特殊访问、无障碍 Service、通知监听、SAF；所有授权由用户在系统设置页手动完成。
- 被否：Shizuku、adb shell、root、默认助理角色（RoleManager）；它们能提权，但引入配对/常驻/兼容成本，且用户当前不需要。
- 影响：接受不能静默授权、不能读 `Android/data`、不能全局注入按键、不能保证后台常驻；这些缺口用明确错误和能力中心引导处理，不藏起来。

## D37 通知栏主入口：待命普通通知，FGS 只在任务期

- 日期：2026-12-11
- 背景：待命常驻 FGS 省事但耗电、常驻通知重；纯 App 入口又不够快。
- 选定：待命态用低优先级普通 ongoing 通知 + RemoteInput；执行中同一通知 ID 升级 `specialUse` FGS；待确认用独立高优先级通知；QS tile 常驻；`BOOT_COMPLETED` 只重发待命通知，不自动起 FGS。
- 被否：常驻 FGS（电池/通知负担）；只靠桌面图标（任务中无法快速停止）；Android 13+ 不申请通知权限（FGS 通知不可见，用户失去停止入口）。
- 影响：`POST_NOTIFICATIONS` 是任务启动硬门槛；被拒时禁止起任务，给出设置指引；QS tile/桌面图标只作兜底。

## D38 确认边界：「谁按下最后一步」

- 日期：2026-12-11
- 背景：全量确认会把 Agent 变成点一步问一次；完全不确认又可能误发/误删。
- 选定：系统/用户完成最后一步的桥接（`open_url`、`view_file`、`share_file`、`pick_file`、`save_file`、`compose_sms`、`dial`、`app_install`、`app_uninstall`）不重复确认；Agent 自己执行的不可逆/敏感动作（发送、支付、删除、卸载、覆盖 SAF、白名单 settings、通知回复）必须确认；确认期间全局串行锁；禁止 Agent 操作本 App/系统权限弹窗/确认通知；60s 超时默认拒绝。
- 被否：只确认写工具（设备动作不在写工具里）；按包名自动放行（支付/银行类不能放）；每个动作都确认（不可用）。
- 影响：风险分类器只能做启发式，关键词表/支付包列表是长期维护项；漏判由「Agent 不能自我批准 + 全局串行 + 可停止」兜底，不承诺零误判。

## D39 只做无障碍树，不做截图/OCR/坐标点击

- 日期：2026-12-11
- 背景：当前接的是文本模型，无视觉；截图 + OCR 会引入 MediaProjection、隐私和延迟。
- 选定：`ui_observe` 只读 `AccessibilityNodeInfo` 树；`ui_act` 只按节点 ref 操作，不做坐标 tap；不申请 `canTakeScreenshot`；游戏/Canvas/Flutter 自绘/FLAG_SECURE 读不到时明确报错。
- 被否：MediaProjection 截图 + OCR（模型不支持图，链路长）；坐标点击（无视觉就是盲点）；WebView DOM 注入（只对自家 WebView 有效）。
- 影响：可支持应用边界由无障碍树质量决定；后续若换视觉模型，可加截图工具而不改现有 ref 语义。

## D40 Android App 只做设备 Agent，删 coding 工具/prompt

- 日期：2026-12-11
- 背景：v2 的 Android 端是 coding agent；用户明确「App 只做设备 Agent」。
- 选定：Android 用 `DevicePromptBuilder` + `DeviceToolSet`；删除 `bash`、`edit`；保留 `read/write/ls` 作为 workspace 文件工具；桌面 coding 宿主继续用 v2 工具集与 prompt，不受影响。
- 被否：双模式 coding+device（prompt/工具混淆，模型容易走错）；保留 `bash`（等于给设备开 shell，违背纯 app 层边界）。
- 影响：`ChatEngineFactory` 必须支持注入工具集/prompt；Android 不再具备代码编辑能力；`:core` 不变。

## D41 文件只做 workspace + SAF，零存储权限

- 日期：2026-12-11
- 背景：`MANAGE_EXTERNAL_STORAGE` 也读不到 `Android/data`，且权限重、审核风险高；用户只需要自己用。
- 选定：`read/write/ls` 只操作 App 私有 workspace；外部文件走 SAF tree/URI（`saf_*`、`pick_file`、`save_file`）；`view_file`/`share_file` 用 `content://` + FileProvider + grant；覆盖/删除需确认。
- 被否：`MANAGE_EXTERNAL_STORAGE`（仍读不到 Android/data）；MediaStore（只覆盖媒体）；root（D36 否掉）。
- 影响：用户首次用 SAF 要选目录；provider 差异/慢/失败要返回明确错误；不实现文件浏览器 UI。

## D42 QS tile 常驻 + 可选悬浮急停

- 日期：2026-12-11
- 背景：通知可能被用户划掉或被系统折叠；任务跑飞时需要永远可达的停止入口。
- 选定：QS tile 常驻（待命打开 App，执行中停止）；悬浮按钮只做 48dp 急停，可选、可拖动、不抢焦点、不参与无障碍树；不做聊天悬浮球。
- 被否：常驻悬浮聊天球（遮挡、权限重、与 Agent 操作互相干扰）；只靠通知（被划掉后无法停）。
- 影响：`SYSTEM_ALERT_WINDOW` 为可选能力；未授权时通知 + QS tile 仍可用；悬浮按钮默认关闭，设置里开。
