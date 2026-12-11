# pico v2 PRD — KMP 共享 UI + Windows 桌面端 + 视觉重设计

> 状态：**已确认**（2026-12-11 用户批准），执行中。
> 版本：v2.0 · 基线 main `7aad6a0`（v1 已交付，见 `docs/prd/pico-android.md`）
> **修订 v2.1（2026-12-11）**：依据 v1 代码盘点补充冻结签名（§2.2.1）、`:ui` 平台 source set 边界、测试迁移基线（NFR-3/G2/G3）、隐私与系统栏新增需求（FR-20/21）、决策 D-v2-10~19。评审以 v2.1 为准。
> **修订 v2.2（2026-12-11）**：解决 v2.1 内部冲突——FR-14 要求会话列表「当前高亮」，但 §2.2.1 `ChatUiState` 冻结为 v1 字段（无当前会话标识）。以**加性**方式在 `ChatUiState` 末尾新增 `currentSessionId: String? = null`（带默认值，v1 调用点与测试无需改动；不改变既有字段语义），见决策 D-v2-20。评审以 v2.2 为准。
> 需求来源（用户原话）："增加第二版本需求 支持kmp 需要能支持生成运行在windows上的产物 还有整体风格使用 ui-ux-pro-max 重新设计一下 这个任务整体使用 E:\work\.agents\skills\multi-agent-pr-flow 来完成"
> 已确认的用户选择：三角色模型均 `ss/deepseek-flash[1m]`（同家族违例，见 D-v2-8）；采用完整 Compose Multiplatform 形态；Windows 产物为便携版 app-image；UI 深色默认 + 支持亮色。

---

## 1. 目标与非目标

### 1.1 目标

1. **KMP 化前端**：把 UI 与状态层抽成 Compose Multiplatform 共享模块，Android 与 Windows 桌面共用同一套界面与 `ViewModel`。
2. **Windows 产物**：Windows 10/11 x64 上双击即用的便携版程序（`MiniPi.exe` + 自带 JRE，无需安装 JDK/额外依赖）。
3. **视觉重设计**：以 ui-ux-pro-max 产出的设计系统为基准，重做聊天主界面、设置页、会话管理、确认弹窗与状态呈现；深色为默认主题，支持亮色与跟随系统。
4. **行为不回退**：Android 端 v1 全部功能与数据（设置、会话 JSONL、工作区文件）保持可用，v1 测试迁移后全部通过。
5. 全流程按 multi-agent-pr-flow 执行：PRD → issues → worker/reviewer 并行 → 顺序合并 + 集成门禁。

### 1.2 非目标（本版本不做）

- iOS / macOS / Linux / Web 产物（模块按多平台设计，但不交付这些 target 的产物）。
- MSI 安装包、代码签名、自动更新、托盘常驻、多窗口、全局快捷键。
- Markdown 富文本渲染、代码高亮、图片粘贴（保持 v1 纯文本 + 工具输出等宽展示）。
- 新增业务能力（联网搜索、MCP、多 provider 预设管理等）；仅重设计既有能力。
- 修改 `:core` 行为与 v1 冻结签名；`:core` 仅允许为编译兼容做零行为改动。

## 2. 模块架构与冻结接口

### 2.1 目标模块图

```
:core  (KMP, 仅 jvm target —— 保持不变)
   ↑                         ↑
:shared (Kotlin/JVM)      :desktop (Kotlin/JVM + Compose Desktop)
   ↑                         ↑
:ui (Compose Multiplatform: androidTarget + jvm target)  ← :shared
   ↑
:app (Android application，薄壳)
```

- `:core` 不动：内核循环、工具、provider、会话存储、压缩、prompt（v1 冻结签名继续有效）。
- `:shared`（新，纯 JVM 11）：从 `:app` 原样迁入 domain 层与实现（`ChatEngine`、`ChatEngineImpl`、`SessionRepository`、`ConfirmationBroker`、`ConfirmingTool`、`BashCommandPolicy`、`ToolSetFactory`、`AppSettings`、`SettingsStore`），新增桌面可用的 `PreferencesSettingsStore` 与统一装配 `ChatEngineFactory`。**不引入 Android 依赖**，Android/桌面共用（与 `:core` 被 Android 消费的方式一致）。
- `:ui`（新，Compose Multiplatform：`androidTarget` + `jvm`）：主题/设计 token、聊天界面、设置页、会话侧栏/底部弹层、确认弹窗、状态栏、`ChatViewModel`/`ChatUiState`。公共 API 见 §2.2。
- `:desktop`（新，Kotlin/JVM 21 + Compose Desktop）：`main()`、窗口、桌面装配（`%APPDATA%` 数据目录、`PreferencesSettingsStore`）、打包配置（jpackage app-image）。
- `:app`（改造）：`MainActivity` 只保留 `MiniPiApp(engine)` 调用；`DataStoreSettingsStore` 留在 Android（依赖 DataStore/Context），新增 `theme_mode` 键读写；旧 `ui/` 包删除。

### 2.2 冻结接口（签名逐项一致——包名按本文；实现不得增删公共成员；Reviewer 以此为准）

#### `:shared` — `com.mini.pi.shared.domain`

```kotlin
enum class ThemeMode { DARK, LIGHT, SYSTEM }

data class AppSettings(
    val baseUrl: String = "https://api.deepseek.com",
    val apiKey: String = "",
    val model: String = "deepseek-chat",
    val contextWindow: Int = 128_000,
    val keepRecentTokens: Int = 20_000,
    val maxOutputTokens: Int = 8_192,
    val autoCompactRatio: Double = 0.8,
    val maxTurns: Int = 50,
    val requestTimeoutMs: Long = 120_000,
    val extraInstructions: String = "",
    val readOnlyMode: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
) {
    val isConfigured: Boolean get() = apiKey.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
}

interface SettingsStore {
    val settings: StateFlow<AppSettings>
    suspend fun load()
    suspend fun save(settings: AppSettings)
}

interface ChatEngine {   // 内容与 v1 完全一致，仅换包
    val state: StateFlow<AgentState>
    val events: SharedFlow<AgentEvent>
    val confirmations: SharedFlow<ConfirmationRequest>
    val settings: StateFlow<AppSettings>
    val sessions: StateFlow<List<SessionSummary>>
    suspend fun initialize(): Boolean
    fun send(text: String)
    fun steer(text: String)
    fun abort()
    suspend fun newSession()
    suspend fun openSession(sessionId: String)
    suspend fun refreshSessions()
    suspend fun compact(focus: String?): Boolean
    suspend fun updateSettings(newSettings: AppSettings)
    fun resolveConfirmation(requestId: String, decision: ConfirmationDecision)
    fun close()
}

/** 平台无关的目录/环境输入。dataDir 与 sessionsDir/workspaceDir 由平台层创建。 */
data class EnginePaths(
    val dataDir: File,
    val workspaceDir: File,
    val sessionsDir: File,
    val osName: String,
)

object ChatEngineFactory {
    fun create(paths: EnginePaths, settingsStore: SettingsStore, parentScope: CoroutineScope): ChatEngine
}

/** 桌面端设置持久化：java.util.prefs，键名与 Android DataStore 对齐（见 §3.4）。 */
class PreferencesSettingsStore(
    node: Preferences = Preferences.userRoot().node("com/mini/pi/settings"),
) : SettingsStore
```

约束：`ChatEngineImpl`、`SessionRepository` 保持 `internal`；`Window`/AWT/Swing 不得出现在 `:shared`。

#### `:ui` — `com.mini.pi.ui`

```kotlin
package com.mini.pi.ui

/** 根组件：内部提供 MiniPiTheme、ViewModel 与路由（Chat/Settings），无平台依赖。 */
@Composable
fun MiniPiApp(engine: ChatEngine, modifier: Modifier = Modifier)

package com.mini.pi.ui.theme

@Composable
fun MiniPiTheme(themeMode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit)

data class MiniPiColorTokens(
    val background: Color, val surface: Color, val surfaceElevated: Color,
    val surfaceMuted: Color, val border: Color, val borderStrong: Color,
    val textPrimary: Color, val textSecondary: Color, val textDisabled: Color,
    val accent: Color, val accentInk: Color, val accentMuted: Color,
    val info: Color, val warning: Color, val error: Color, val onError: Color,
    val scrim: Color, val isDark: Boolean,
)
val LocalMiniPiColors: ProvidableCompositionLocal<MiniPiColorTokens>
object MiniPiSpacing { /* xs=4, sm=8, md=12, lg=16, xl=24, xxl=32, xxxl=48 (dp) */ }
object MiniPiShapes  { /* sm=6, md=10, lg=14, xl=20 (dp), full=50% */ }

package com.mini.pi.ui.chat

data class ChatUiState(   // v1 字段 + v2.2 加性字段 currentSessionId
    val initialized: Boolean = false,
    val isConfigured: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val streamingMessage: ChatMessage? = null,
    val isStreaming: Boolean = false,
    val pendingToolCalls: Set<String> = emptySet(),
    val liveTools: List<ToolExecutionUi> = emptyList(),
    val input: String = "",
    val error: ChatError? = null,
    val confirmations: List<ConfirmationRequest> = emptyList(),
    val sessions: List<SessionSummary> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val contextTokens: Int = 0,
    val totalCostUsd: Double = 0.0,
    val turnCount: Int = 0,
    val currentSessionId: String? = null,   // v2.2 增量：会话列表选中高亮（FR-14）
) {
    val currentConfirmation: ConfirmationRequest?
    val canSend: Boolean
}

class ChatViewModel(engine: ChatEngine) : ViewModel() { /* 行为同 v1 */ }
```

`:ui` 补充冻结（v2.1，基线 v1 `ChatUiState.kt`/`ChatViewModel.kt`）：

```kotlin
data class ToolExecutionUi(
    val toolCallId: String, val toolName: String, val argumentsJson: String,
    val isPending: Boolean = true, val output: String? = null, val isError: Boolean = false,
)

data class ChatError(val category: ErrorCategory?, val message: String) {
    val label: String   // 已带 "[category] " 前缀时返回空串；否则返回 "[<category.name.lowercase()>] "；category=null 返回 ""
}

sealed interface ChatListItem {
    data class Bubble(val message: ChatMessage) : ChatListItem
    data class Tool(
        val toolCallId: String, val toolName: String, val summary: String,
        val output: String?, val isError: Boolean, val isPending: Boolean,
    ) : ChatListItem
}

fun ChatUiState.chatItems(): List<ChatListItem>      // 配对/去重语义按 v1 ChatUiState.kt:71-122
fun toolArgumentsSummary(argumentsJson: String): String  // 关键字段优先、80 字符截断，按 v1 :131-146

class ChatViewModel(engine: ChatEngine) : ViewModel() {
    val uiState: StateFlow<ChatUiState>
    fun onInputChange(text: String)
    fun send()
    fun abort()
    fun newSession()
    fun openSession(sessionId: String)
    fun loadSessions()
    fun resolveConfirmation(decision: ConfirmationDecision)
    fun saveSettings(settings: AppSettings, onSaved: () -> Unit)
}
```

`:shared` 补充冻结（v2.1）：

```kotlin
object SettingsKeys {
    const val BASE_URL = "base_url"; const val API_KEY = "api_key"; const val MODEL = "model"
    const val CONTEXT_WINDOW = "context_window"; const val KEEP_RECENT_TOKENS = "keep_recent_tokens"
    const val MAX_OUTPUT_TOKENS = "max_output_tokens"; const val AUTO_COMPACT_RATIO = "auto_compact_ratio"
    const val MAX_TURNS = "max_turns"; const val REQUEST_TIMEOUT_MS = "request_timeout_ms"
    const val EXTRA_INSTRUCTIONS = "extra_instructions"; const val READ_ONLY_MODE = "read_only_mode"
    const val THEME_MODE = "theme_mode"
}
```

约束：
- `MiniPiApp` 通过 `LocalViewModelStoreOwner` 取 owner（Android 为 Activity 提供的 owner；桌面为组件内 `remember` 的 fallback owner）。
- 平台边界：`:ui` 的 `commonMain` 不得出现 `androidx.activity`/`android.*`；允许 `ui/src/androidMain` 依赖 `androidx.activity:activity-compose`，且**只能**经 `expect/actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)` 使用（jvm actual 为空实现）。时间格式化同样走 `expect/actual fun formatTimestamp(epochMillis: Long): String`（android/jvm actual 均可用 `java.text.SimpleDateFormat`，不引入 kotlinx-datetime）。
- `:ui` 不得依赖 `:app`；`:shared` 与 `:ui` 的 `commonMain` 不得出现 Android-only API（`LocalContext`、`DataStore`、`Intent` 等）。
- 所有颜色/字号/间距只能来自 theme tokens；组件内禁止硬编码色值（`Color(0x...)` 仅出现在 `theme/`）。

#### `:desktop` — `com.mini.pi.desktop`

```kotlin
fun main()   // 入口模块内部实现自由；对外仅交付 exe 行为
```

#### `:app`

- `MainActivity.onCreate` → `setContent { MiniPiApp(container.engine) }`；`AppContainer` 改为调用 `ChatEngineFactory.create(EnginePaths(...), DataStoreSettingsStore, scope)`。
- `@Composable fun MiniPiApp(...)` 调用点签名不得改动。

### 2.3 依赖版本锁定（工具链 spike 未通过时可降级，须在 PR/DECISIONS 记录证据）

| 组件 | 版本 | 说明 |
|---|---|---|
| Kotlin | 2.2.10 | 不变；兼容 CMP 1.10.x（JVM 平台最低 Kotlin 2.1） |
| Compose Multiplatform | 1.10.3 | 备选 1.9.3（Kotlin 要求更低，Gradle 9 兼容性需实测） |
| JetBrains lifecycle KMP | 2.9.6 | `lifecycle-viewmodel-compose` + `lifecycle-runtime-compose` |
| AGP / Gradle / JDK(Gradle) | 9.5.3 / 9.6.0 / 25 | 不变 |
| Desktop 打包 JDK | 21（`jpackage` 所在） | `C:\Users\caizhixing\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2`，通过 `MINIPI_JDK_HOME` 或 `compose.desktop.application.javaHome` 注入 |
| Android Compose BOM | 2026.02.01 | `:app` 保持；`:ui` Android 变体由 CMP 解析，Gradle 取高版本 |

## 3. 功能需求

### 3.1 KMP / 架构

- FR-1 模块拆分与依赖方向：`:app → :ui → :shared → :core`，`:desktop → :ui, :shared, :core`；不得反向依赖，无循环依赖。
- FR-2 `:ui` 同时编译 `androidTarget` 与 `jvm`；桌面端与 Android 共用同一套 Composable 与 `ChatViewModel`。
- FR-3 `:shared` 可在 JVM 单测中直接构造引擎（provider/shell 用 fake），无 Android 类加载。

### 3.2 Windows 桌面端

- FR-4 桌面窗口：标题 `MiniPi`，默认 `1280×820dp`，最小 `960×600dp`，窗口尺寸/位置不持久化（非目标）。
- FR-5 桌面数据目录：`%APPDATA%\MiniPi\`（无 `APPDATA` 时 `~/.mini-pi/`），下含 `workspace/` 与 `sessions/`；设置经 `PreferencesSettingsStore` 存 `HKCU\Software\JavaSoft\Prefs\com\mini\pi\settings`。
- FR-6 桌面端功能与 Android 等价：发送/中断/steer（若 v1 UI 支持）、新会话、打开历史会话、刷新会话、确认弹窗、设置读写、紧凑压缩入口（`ChatEngine.compact` 若 v1 UI 暴露则保留）、错误与成本/上下文/turn 展示。
- FR-7 关闭窗口时 `engine.close()` 后退出进程；无残留子进程（Shell 用 `JvmShell.killAll`）。
- FR-8 打包：`.\gradlew.bat :desktop:createDistributable --offline`（注入 JDK21）产出
  `desktop/build/compose/binaries/main/app/MiniPi/MiniPi.exe`，并附 `zip` 任务打包为
  `E:\demo\agents_demo\artifacts\MiniPi-windows-x64-<version>.zip`（产物不入 git）。
- FR-9 双击 exe 可在无 JDK 的 Windows 10/11 x64 启动（jar 内嵌 `jpackage` runtime）；启动后 3s 内出现主窗口。

### 3.3 视觉重设计（详见 `docs/design/ui-spec.md`，该文档与本节同为验收依据）

- FR-10 深色默认主题 `ThemeMode.DARK`；设置页可切 `DARK/LIGHT/SYSTEM`；第一版 Android 用户升级后默认变为深色（v1 跟随系统），该行为变更记录 DECISIONS。
- FR-11 语义 token 体系：所有界面只用 §2.2 `MiniPiColorTokens` + `MaterialTheme` 语义色；深浅两套 token 均通过对比度检查（正文 ≥4.5:1，非文本控件/边框 ≥3:1）。
- FR-12 排版：Inter（随包内嵌 OFL 字体，Regular/Medium/SemiBold/Bold），工具输出用等宽（JetBrains Mono 或 `FontFamily.Monospace` 回退）。
- FR-13 响应式布局：
  - 宽度 ≥1024dp（桌面默认）：左侧 280dp 会话侧栏（可折叠）+ 主区；消息阅读列最大 880dp 居中。
  - 宽度 600–1023dp：无固定侧栏，会话列表走弹层。
  - 宽度 <600dp（手机）：顶栏 + 消息流 + 底部输入框，会话列表为底部弹层（v1 交互）。
- FR-14 组件覆盖：顶栏、消息气泡（用户/助手/工具行）、流式光标、工具执行卡片（pending/success/error 三态 + 等宽输出折叠）、输入框（多行、自适应高度、发送/停止按钮）、错误横幅、确认弹窗（危险操作样式、默认焦点在取消）、会话列表（标题/时间/当前高亮）、设置页（分组表单 + 主题选择 + 校验错误）、状态栏（上下文 tokens/成本/轮次/模型名）。
- FR-15 交互：桌面 hover/pressed/focus 可见；Enter 发送 / Shift+Enter 换行 / Esc 中断流式输出；键盘 Tab 顺序与可视顺序一致；触控目标 Android ≥48dp。
- FR-16 空态/首启：未配置 API Key → 引导进设置（v1 行为）；空会话 → 简短欢迎文案 + 操作提示。

### 3.4 设置持久化契约

- Android DataStore 既有键**保持不变**（`base_url`、`api_key`、`model`、…、`read_only_mode`），新增 `theme_mode`（字符串：`DARK`/`LIGHT`/`SYSTEM`，缺省/非法 → `DARK`）。
- 桌面 Preferences 使用同名键；`api_key` 明文（沿用 DECISIONS D4 的隐私边界：不写日志、不进会话文件）。
- 升级兼容：旧版本设置加载后 `themeMode=DARK`；不得丢失 `apiKey`。

### 3.5 打包与构建

- FR-17 新增模块构建任务：`:shared:test`、`:ui:compileKotlinJvm`、`:desktop:compileKotlin`、`:desktop:createDistributable`。
- FR-18 全仓库先 `--offline`；仅缓存缺失时联网重跑同一任务一次（AGENTS 规则）。
- FR-20 系统栏适配（Android）：`MainActivity` 按当前主题（DARK/LIGHT/SYSTEM 解析结果）设置 `enableEdgeToEdge` 的 `SystemBarStyle`，状态栏图标明暗与页面背景一致；深色主题下冷启动不得出现白色闪屏（XML 主题改为不依赖亮色的 DayNight/NoActionBar 方案，由实现选择并记录）。
- FR-21 隐私：Android 备份必须排除 `datastore/`（`api_key` 明文）；`AndroidManifest` 的 `fullBackupContent`/`dataExtractionRules` 指向的规则文件补充 `<exclude domain="file" path="datastore/"/>`（及 `device_root` 等必要域），并加测试或静态检查记录。
- FR-19 Gradle 配置缓存开启状态下以上任务必须可执行（`org.gradle.configuration-cache=true` 不能因新插件报错；若 CMP 插件不兼容需记录并说明关闭范围）。

## 4. 非功能需求

- NFR-1 代码规范沿用 `AGENTS.md`：不用 `!!`、不拿 `Any` 作业务类型、只用 coroutine；单文件 ≤400 行、单函数 ≤60 行；注释默认零注释。
- NFR-2 验证分级（沿用 A/B/C）：新增/修改 Kotlin 代码一律 B 级编译；`:core` 测试保持 147 通过；`:shared` 纯域 100% 行覆盖、状态/数据层 ≥90%（jacoco，脚本可置于仓库外）。
- NFR-3 测试迁移（v2.1 基线，v1 实测 38 个；迁移前后对照表）：

| 模块 | v1 基线 | v2 迁移要求 | v2 实测（`--rerun-tasks`） | 覆盖用例 |
|---|---|---|---|---|
| `:shared` | ≥27 | ChatEngineImpl 10 + BashConfirmation 7 + ConfirmationBridge 10（含 TestSupport 夹具拆分） | 32 | 5 个测试类、32 例 |
| `:ui` | ≥8 | ChatViewModelTest 8 | 60 | 7 个测试类、60 例 |
| `:app` | ≥3 | ChatEngineImplTest 中 2 个 DataStore 测试 + ExampleUnitTest | 5 | 2 个测试类、5 例 |

  `:shared`/`:ui`/`:app` 均不得净删除断言；本表为迁移对照结论，`:core` 保持 147 例不变（NFR-2/G1）。
- NFR-4 日志与隐私：新代码不打印 API Key、文件内容、会话正文（沿用 v1 边界）。
- NFR-5 可访问性：按 `docs/design/ui-spec.md` §7 checklist 交付（深浅对比、焦点、语义标签、减少动效）。
- NFR-6 性能：桌面冷启动到窗口可见 ≤3s（本机实测记录）；UI 不引入明显卡顿（消息列表 LazyColumn、长工具输出折叠）。

## 5. 验收标准（集成门禁 G1–G8）

在干净 worktree 的 `main` 上执行（lead 最终验收）：

| 编号 | 命令 | 通过条件 |
|---|---|---|
| G1 | `.\gradlew.bat :core:jvmTest --offline --console=plain` | 147 tests 全绿 |
| G2 | `.\gradlew.bat :shared:test --offline --console=plain` | 全绿且 ≥27 测试，纯域行覆盖 100% / 状态层 ≥90%（附 jacoco 报告） |
| G3 | `.\gradlew.bat :ui:jvmTest --offline --console=plain` | 全绿且 ≥8 测试（含 Compose UI 冒烟 + ChatViewModel/ChatUiState 测试） |
| G4 | `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --offline --console=plain` | 全绿，APK 产出 |
| G5 | `$env:MINIPI_JDK_HOME=<JDK21>; .\gradlew.bat :desktop:createDistributable --offline --console=plain` | 产出 `MiniPi.exe`，目录结构完整 |
| G6 | 启动 `MiniPi.exe`（PowerShell `Start-Process`），3s 内进程存活且主窗口出现（截图证据），`Stop-Process` 后无残留子进程 | 通过；截图存档 |
| G7 | 手动/自动 UI 冒烟：深浅主题切换、未配置引导、发送后流式渲染（可用 fake/local server 或真实 key 由 lead 决定）、工具卡片三态、确认弹窗、会话切换 | 通过；`docs/prd` 附录记录未覆盖路径 |
| G8 | `:app:assembleDebug` 无新增 warning 级 NewApi 泄漏；`:ui`/`:shared` 无 Android API 串味（Reviewer 静态检查） | 通过 |

## 6. 风险与回退

1. **CMP 1.10.3 与 Gradle 9.6 / Kotlin 2.2.10 不兼容** → spike 先验证；失败降级 CMP 1.9.3 并记录；再失败允许升 Kotlin 到 2.2.20（须记录并重跑 core 测试）。
2. **jpackage 不可用（Gradle 跑在 JDK25）** → 通过 `MINIPI_JDK_HOME` 注入 JDK21 到 `compose.desktop.application.javaHome`；仍失败则用 `-Dorg.gradle.java.home=<JDK21>` 跑打包任务并在 README 写明。
3. **Compose Desktop 在无显示环境不可测** → 本机为 Windows 有桌面，可用截图验证；CI 不要求。
4. **Android/桌面 Compose 版本冲突（BOM vs CMP）** → 以 Gradle 解析结果为准，必要时 `:app` 改用 `:ui` 传递的 Compose 版本，记录决策。
5. **UI 重设计被行为回归** → 每个 issue 的验收必须含"行为等价清单"；`:app` 测试 + 手动冒烟双保险。
6. **多 agent 写冲突** → 每个 issue 声明 write scopes；模块边界即写边界（见 §8）。
7. **`:ui` 平台 API 边界（v2.1 已解）** → 返回键与时间格式化走 expect/actual（`PlatformBackHandler`/`formatTimestamp`），仅 `ui/src/androidMain` 允许 `androidx.activity`。
8. **Compose 版本仲裁（v2.1 已解）** → JetBrains lifecycle 2.9.x 在 Android 解析为 androidx.lifecycle 2.9.x；`:app` 现有 2.8.7/2.6.1 声明由 Gradle 取高版本，允许并在 PR 记录解析结果；`:app` 显式 pin 的清理留 #26。
9. **`java.util.prefs` 在 Android 的类验证** → `PreferencesSettingsStore` 类被打进 APK 但 Android 调用链不引用（Android 用 `DataStoreSettingsStore`）；接受该风险并在 DECISIONS 记录（若 D8/运行时出现告警再隔离到 jvm source set）。

## 7. 范围外

- 见 §1.2；另外 PRD 未覆盖的产品决策（如新增交互、快捷键集合超出 FR-15）默认不做，需先更新本文件。

## 8. 里程碑、issue 拆分与依赖

里程碑：`v2 · KMP + Windows + UI 重设计`。

| # | 标题 | 依赖 | write scopes（仓库相对 `mini_pi/`） | 验证 |
|---|---|---|---|---|
| 1 | chore(build): KMP 骨架、CMP 工具链 spike 与设计基座 | 无 | `settings.gradle.kts`、`build.gradle.kts`、`gradle/libs.versions.toml`、`shared/**`、`ui/**`、`desktop/**`、`docs/design/**` | G5 早期冒烟（hello exe）+ `:ui:compileKotlinJvm` |
| 2 | feat(shared): 迁入 v1 域层 + EngineFactory/PreferencesSettingsStore + app 改接 | #1 | `shared/**`、`app/src/main/java/com/mini/pi/{AppContainer,MiniPiApplication}.kt`、`app/src/test/**`（domain 测试迁出） | G2 |
| 3 | feat(ui): 共享 UI 重设计（theme/聊天/设置/会话/确认/响应式） | #1（API 冻结在 #1 已就位） | `ui/**`、`docs/design/**`（token 落地偏差回写） | G3 + 视觉自查 |
| 4 | feat(desktop): Windows 桌面宿主与便携打包 | #2,#3 | `desktop/**`、`docs/usage-windows.md` | G5/G6 |
| 5 | refactor(app): Android 薄壳化与 v1 回归 | #2,#3 | `app/**`（除 #2 已改文件）、`README.md`(Android 段) | G4 |
| 6 | test+docs: 集成门禁、覆盖率、DECISIONS/README、产物归档 | #4,#5 | `DECISIONS.md`、`README.md`、`AGENTS.md`、`docs/**` | G1–G8 全量 |

并发：wave1={#1}，wave2={#2,#3}，wave3={#4,#5}，wave4={#6}。每个 issue 使用 `feat/issue-<N>` 分支与 `.worktrees/wt-issue-<N>`；PR body `Relates to #N` + 署名块。

## 9. 决策清单（PRD 外决策，需用户确认或后续记录 DECISIONS）

| ID | 决策 | 理由 |
|---|---|---|
| D-v2-1 | `:shared` 保持纯 JVM 而非 KMP | 域层依赖 `java.io.File`/进程/JSONL；`:core` 已 KMP，`:ui` 才是跨平台层；避免 expect/actual 复杂度。 |
| D-v2-2 | CMP 1.10.3 + Kotlin 2.2.10 不变 | 避免动 Kotlin 影响 v1 内核；1.10.x JVM 最低 Kotlin 2.1。 |
| D-v2-3 | 主题默认 DARK（v1 跟随系统） | 开发者工具定位 + 设计要求；用户可切回 SYSTEM。 |
| D-v2-4 | 移除 Android 动态取色（dynamicColor） | 品牌 token 体系统一跨端；动态取色破坏设计一致性。 |
| D-v2-5 | Windows 仅便携 app-image，不做 MSI | 无 WiX；便携版满足"双击可用"。 |
| D-v2-6 | 桌面数据放 `%APPDATA%\MiniPi`（非工作区目录） | 与"工作区=用户项目目录"解耦；v1 Android 用 filesDir。 |
| D-v2-7 | 主题切换写入 `AppSettings.themeMode` 并持久化 | 两平台一致；新增键向后兼容。 |
| D-v2-8 | 三角色（lead/worker/reviewer）均 `ss/deepseek-flash[1m]` | 客户端仅此一条路由；用户已确认；同家族违例记录 DECISIONS，Reviewer 额外加自检项降低同源偏差。 |
| D-v2-9 | 桌面快捷键集合固定为 Enter/Shift+Enter/Esc | 非目标不扩展；后续可迭代。 |
| D-v2-10 | 返回键契约：`:ui` expect/actual `PlatformBackHandler`；Android 路由/返回语义按 v1（设置页返回→聊天；未配置时返回=退出；确认弹窗吞返回） | 保留 v1 行为且不把 androidx.activity 引到 commonMain。 |
| D-v2-11 | 时间格式化 expect/actual（SimpleDateFormat），不引入 kotlinx-datetime | 两目标均为 JVM 系，避免新增依赖与版本仲裁。 |
| D-v2-12 | 测试基线 shared 27 / ui 8 / app 3 | v1 38 个实测归属；DataStore 测试物理上不能进纯 JVM 模块。 |
| D-v2-13 | `ChatEngineImpl` 改 `internal`，新增 internal `osName` 参数（默认 `System.getProperty("os.name")`）；`EnginePaths.osName` 由工厂传入 | 冻结签名要求 internal；避免 impl 硬读系统属性不可测。 |
| D-v2-14 | `EnginePaths`：`dataDir`=Android filesDir / 桌面 `%APPDATA%\MiniPi`；`sessionsDir`=`dataDir/sessions`；`workspaceDir`=`dataDir/workspace`；工厂只做目录创建与注入 | 与 v1 AppContainer 布局一致（`AppContainer.kt:25-28`）。 |
| D-v2-15 | `SettingsKeys` 常量对象放 `:shared`，两端实现共用；`theme_mode` 非法值→DARK | 防止键名漂移。 |
| D-v2-16 | Android 备份排除 `datastore/`（api_key 不参与云备份） | 隐私红线；属对外行为变更，已认证。 |
| D-v2-17 | 保持 v1 行为：新建/切换会话静默 abort 进行中本轮、无二次确认；`steer`/`compact` 无 UI 入口（不新增入口）；v1 从不 `engine.close()`（桌面新增关窗 close） | 行为不回退；新入口属新增能力，非目标。 |
| D-v2-18 | `PreferencesSettingsStore` 保留在 `:shared`（JVM），Android 仅打包不调用；接受 `java.util.prefs` 类验证风险 | 两端同 API；风险已记录。 |
| D-v2-19 | settings 页"保存后立即生效"文案改为"保存后下一轮对话生效"（行为仍为 v1：下一轮重建 agent 生效） | 修文案不修行为。 |
| D-v2-20 | `ChatUiState` 加性新增 `currentSessionId: String? = null`（v2.2） | FR-14 要求会话列表当前高亮，而 v2.1 冻结字段来自 v1、无当前会话标识；带默认值的加性字段不破坏 v1 构造/解构/测试，且两平台共用同一状态语义。被否：从 `ChatViewModel` 另开 `currentSessionId` 属性（同样改冻结公共 API 且状态分裂）、在 UI 侧推断（不可靠）。 |

## 10. 与 v1 行为等价的验收清单（Android）

- 首次启动未配置 → 自动进入设置页；保存合法配置 → 回聊天页。
- 旧设置/会话文件可直接读取，无迁移崩溃；升级后默认深色。
- 发送、流式渲染、工具卡片、确认弹窗（拒绝/允许一次等 v1 决策）、中断、新会话、打开历史会话、错误横幅、成本/上下文/turn 展示行为不变。
- 旋转屏幕不丢失进行中的输出（`ViewModel`/engine 存活语义与 v1 一致）。

## 11. 实现偏差与门禁备注（issue #27 收尾登记）

以下为实现相对 PRD 文字/图示的偏差或门禁解释说明。第 2/4/5/6/7/8 条有对应决策条目（D26/D32/D31/D34/D33/PRD 外清单 #3）；第 1/3 条是实现落地记录（#25 薄壳化、依赖版本内联），第 9/10 条为复审遗留项的如实登记；冻结签名清单（§2.2）未改动。

| # | 偏差/备注 | 决策依据 |
|---|---|---|
| 1 | `:app` 的 `MainActivity` 实际以 `MiniPiAppChrome + MiniPiApp(engine)` 组合承载共享 UI；`Chrome` 只负责系统窗口外观（edge-to-edge/系统栏/WindowInsets），界面仍全部来自 `:ui` | PRD §2 架构图按统一入口 `MiniPiApp` 描述，`#25` 薄壳化落地时引入 Chrome 包裹层 |
| 2 | 返回键语义由 `:ui` 的 `backAction` 状态 + expect/actual `PlatformBackHandler` 实现，`ChatUiState` 冻结字段未加返回相关字段 | D26（PRD `D-v2-10`） |
| 3 | `:desktop` 增加 `runtimeOnly kotlinx-coroutines-swing`：`Dispatchers.Main.immediate` 在桌面端需要 Swing 主线程调度器；版本取 catalog 既有声明，未改 `libs.versions.toml` | DECISIONS PRD 外决策清单 #5 |
| 4 | LIGHT/SYSTEM 主题冷启动首帧先按 DARK 绘制再切换：主题来自异步读 DataStore，首帧无法阻塞等待 | D32（PRD 外决策 #1） |
| 5 | 未配置（apiKey 空）点保存后 v2 回聊天页，v1 停留设置页：本轮不修，留后续 issue | D31（PRD 外决策 #2） |
| 6 | 便携 zip 首次冷启动 5.4–6.6s（杀软扫描自带 JRE），同目录 warm 启动 1.7–2.0s；G6 的 3s 门槛按 warm 启动判定，冷启动数字如实登记 | D34/#27 门禁备注（PRD 外决策 #6） |
| 7 | 覆盖率：`:shared` 纯域类行覆盖 100%、整体 90.10%，但状态层 `shared.domain.impl` 包行覆盖 89.74%，较 G2「状态层 ≥90%」低 0.26pp，如实登记为 v2 偏差，不在文档收尾中改测试 | D33 |
| 8 | 备份语义：仅 `datastore/` 按 FR-21 排除；`sessions/` 仍参与 Android 自动备份（v1 契约未改） | DECISIONS PRD 外决策清单 #3 |
| 9 | `:shared` 的 `ChatEngineFactory` 把 `EnginePaths.workspaceDir.path` 原样传给 `JvmShell`，而 v1 传的是 `JvmWorkspace.rootPath`（canonical）。当前 `JvmShell` 内部按 `absoluteFile` 解析，本机路径（无 `..`/短文件名）下行为一致；理论差异在于含 `..`、符号链接或 8.3 短名的路径可能解析到不同目录 | 复审 N7：理论差异，登记不阻塞；后续 issue 建议统一注入 canonical 路径并补 1 例路径断言 |
| 10 | 仓库没有 CI checks（无 GitHub Actions），门禁以本地 `--offline` + 独立 worktree 复跑证据为准；PR body 记录命令、日志与 sha256，评审可复现 | 复审 N8：以本地验证证据为准，最终交付报告引用同一批证据 |

### 11.1 G7 未覆盖路径（对照 checklist #27-6，每条含原因/风险/后续建议）

已覆盖：Windows 11 x64 / 150% DPI 桌面窗口与启动关闭（G6）、未配置引导与真实 API Key 手工会话（G7，截图证据）、深/浅主题桌面截图（G1–G5 同批）。

| 未覆盖路径 | 未覆盖原因 | 残余风险 | 后续 issue 建议 |
|---|---|---|---|
| Android FR-20 系统栏三主题/白闪 | 设备档（instrumented/真机）不在门禁内，无模拟器自动化 | 系统栏图标与主题切换在真机上可能白闪或对比不足 | 设备档冒烟脚本 + 三主题截图对照 ui-spec §7 |
| Android FR-21 备份真实排除 | 需真实云备份/设备迁移环境；门禁只静态核对 backup rules XML | 系统版本差异若忽略排除规则，`datastore/`（含 apiKey）可能被云备份 | 真机同账号备份恢复验证（隐私相关，优先） |
| Android 返回键真机手势/三键 | 无设备档；`:ui` 只有 `backAction` 纯函数与 `PlatformBackHandler` 测试 | 手势/三键返回在 Activity 容器上的实际分发可能与测试假设不同（确认弹窗吞返回、侧栏先关） | 设备档返回键回归（侧栏/确认弹窗/未配置三态） |
| Android IME/insets | 无设备档，桌面端无软键盘；Compose 测试不模拟 IME 动画 | 键盘弹出可能遮挡输入框/底部操作；edge-to-edge insets 在真机可能重复留白 | 设备档 IME 弹起/收起截图 + 输入区可用性断言 |
| Android 旋转 | 无设备档；`:ui` 仅有宽/窄尺寸 Compose 测试 | 旋转后 `ViewModel`/engine 存活语义无法仅由单测证明，可能丢进行中输出（PRD §10） | 设备档旋转回归（流式进行中旋转不丢输出） |
| 运行中 bash 任务关窗 kill | G6 只验证空闲关窗；构造长任务 + 关窗需额外 harness，杀进程树在无窗口环境不可靠 | `taskkill /T` 若失败会残留 javaw/子进程。代码路径存在（`ChatEngineImpl.close()` → `JvmShell.killAll()`），但该路径**未实机验证** | 构造 sleep 子进程 → 关窗 → `Get-Process` 校验残留 |
| 真实 API Key 端到端（含网络错误/限流） | 门禁用 fake provider/本地测试服务器，未消耗真实额度；真实 key 扣费与网络抖动不可控 | 真实 provider 的错误码/限流分支可能与 fake 不同（错误横幅文案/重试行为） | 真实 key 冒烟脚本（可复用 G7 手工步骤） |
| 桌面 100%/125%/200% DPI 与多显示器 | 只在 150% 单显示器验证；改 DPI 需重启显示配置 | 最小窗口钳制在非 150% DPI 下可能仍按物理像素误算（D27 只证明 150%） | DPI 矩阵冒烟脚本（含多显示器） |
| 干净 Windows 10 / SmartScreen | 本机仅 Windows 11；未签名 zip 的 SmartScreen 交互无法自动化 | Win10 的 JRE/DPI/字体差异可能导致窗口或文本异常 | Win10 VM 冒烟 + SmartScreen 提示截图 |
| 工具卡片三态/确认弹窗键盘路径/会话切换的自动化 UI 断言 | `:ui:jvmTest` 覆盖 Compose 冒烟与状态层；桌面侧为人工截图，无 UI 自动化框架 | 交互回归只能靠人工，后续 UI 改动缺少自动守护 | 引入 Compose UI test（desktop）或 `:ui` 语义树断言 |
