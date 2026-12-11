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
