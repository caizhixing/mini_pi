# mini_pi

轻量 coding agent：KMP 内核（`:core`）+ 共享域层（`:shared`）+ 共享 Compose UI（`:ui`），
Android（`:app`）与桌面（`:desktop`）只是薄壳宿主。内核负责 Agent 循环、流式模型调用、工具执行、
会话 JSONL 持久化、提示词组装与上下文压缩；`:shared` 做领域编排与设置持久化；`:ui` 只消费
`ChatUiState` 渲染界面，不直接触碰网络/文件。

> **📌 想了解本项目的工程流程，请先读「已关闭的 Issue」和「已合并的 PR」。**
>
> 本仓库不是一次性提交的代码堆，而是按
> **Issue（需求/范围/冻结接口）→ 独立 worktree 分支实现 → PR → 另一角色独立评审（必要时多轮 CHANGES_REQUESTED 后返工）→ main 只接受 PR 合并** 的流程推进的。
> 每个 closed issue 记录了需求拆解、验收点、范围裁剪与后续项；每个 merged PR 记录了改动清单、
> 评审结论（阻塞项、修复过程、复判证据）、实际使用的验证命令与测试/覆盖率数据。想快速看懂「一个需求如何被拆解、
> 实现、被挑错、修到通过」，建议按顺序读：
>
> - [已关闭的 Issue](https://github.com/caizhixing/mini_pi/issues?q=is%3Aissue+is%3Aclosed) —— 需求与验收标准如何写；
> - [已合并的 PR](https://github.com/caizhixing/mini_pi/pulls?q=is%3Apr+is%3Amerged) —— 实现、评审轮次与门禁证据
>   （推荐先看 [#12](https://github.com/caizhixing/mini_pi/pull/12)、[#15](https://github.com/caizhixing/mini_pi/pull/15)、[#17](https://github.com/caizhixing/mini_pi/pull/17) 的 review 线程）；
> - [DECISIONS.md](DECISIONS.md) —— PRD 之外的业务决策、偏差记录与被否方案。

## 架构

依赖方向：`app → ui → shared → core` 与 `desktop → ui`。`:core`/`:shared` 不依赖 Android，
`:ui` 的 Compose 代码全部在 `commonMain`，Android 与桌面共用同一套界面与状态层；`:app` 只保留
engine 装配与系统窗口外观（edge-to-edge / 系统栏 / WindowInsets）。

```mermaid
flowchart TB
    subgraph APP[":app — Android 薄壳"]
        direction TB
        ACT["MainActivity<br/>MiniPiAppChrome + MiniPiApp(engine)"]
        CONTAINER["AppContainer<br/>ChatEngineFactory + DataStoreSettingsStore"]
        ACT --> CONTAINER
    end

    subgraph DESKTOP[":desktop — 桌面宿主"]
        WIN["窗口 / 打包入口<br/>复用 MiniPiApp"]
    end

    subgraph UI[":ui — 共享 Compose UI（commonMain）"]
        direction TB
        SCREENS["ChatScreen / SettingsScreen / SessionListPanel"]
        VM["ChatViewModel<br/>StateFlow&lt;ChatUiState&gt;"]
        THEME["MiniPiTheme / MiniPiColorTokens<br/>响应式布局"]
        SCREENS --> VM
        SCREENS --> THEME
    end

    subgraph SHARED[":shared — 共享域层（JVM 11）"]
        direction TB
        ENGINE["ChatEngine<br/>领域门面：Agent 生命周期 / 会话 / 设置"]
        STORE["SettingsStore<br/>Preferences 持久化"]
        ENGINE --> STORE
    end

    subgraph CORE[":core — KMP 内核（JVM 11，无 Android 依赖）"]
        direction TB
        AGENT["Agent / AgentLoop<br/>多轮循环 · steering · 中断恢复"]
        PROV["LlmProvider<br/>OpenAI 兼容流式 HTTP"]
        TOOLS["AgentTool<br/>read / write / edit / bash / ls"]
        SESSION["SessionStore<br/>JSONL 落盘 + 消息投影"]
        COMPACT["Compactor<br/>上下文压缩与摘要"]
        PROMPT["PromptBuilder<br/>系统提示词 + AGENTS.md"]
        PLAT["JvmWorkspace / JvmShell<br/>文件与进程平台实现"]
        AGENT --> PROV
        AGENT --> TOOLS
        TOOLS --> PLAT
        AGENT --> SESSION
        AGENT --> COMPACT
        AGENT --> PROMPT
    end

    ACT -- "MiniPiApp(engine)" --> SCREENS
    WIN -- "MiniPiApp(engine)" --> SCREENS
    CONTAINER -- "装配" --> ENGINE
    ENGINE -- 依赖 --> AGENT
```

## 模块地图

| 模块 | 说明 |
| --- | --- |
| `:core` | KMP 模块（当前仅 JVM target，JVM 11）。`commonMain` 放纯逻辑，`jvmMain` 放文件系统 / 进程 / HTTP / JSONL 等平台实现；禁止依赖 Android。 |
| `:shared` | 共享域层（JVM 11）：`ChatEngine` 领域门面、`SettingsStore` 持久化与设置/会话编排；禁止依赖 Android。 |
| `:ui` | Compose Multiplatform 共享 UI：聊天、设置、会话面板，`ChatViewModel` 与 `ChatUiState`、主题色板与响应式布局；Compose 代码在 `commonMain`，Android 与桌面共用。 |
| `:app` | Android 薄壳（minSdk 24 / compileSdk 37 / targetSdk 37）：`MainActivity` 仅装配 engine 与系统窗口外观，界面全部来自 `:ui`。 |
| `:desktop` | 桌面宿主（Compose for Desktop）：窗口入口与打包，界面与状态复用 `:ui`。 |

`docs/prd/pico-v2-kmp-windows.md`（v2.2）是当前需求与冻结接口清单；`docs/prd/pico-android.md`
保留 v1 的冻结记录；`DECISIONS.md` 记录业务决策。

## 运行方式

工具链：JDK 25（本机 `E:\android_studio\jbr`）、Gradle wrapper 9.6.0、AGP 9.5.3、Kotlin 2.2.10。

```powershell
$env:JAVA_HOME = "E:\android_studio\jbr"
$env:GRADLE_OPTS = "-Dorg.gradle.java.installations.auto-download=false"

.\gradlew.bat :app:assembleDebug --offline --console=plain      # 打包 Android APK
.\gradlew.bat :app:compileDebugKotlin --offline --console=plain # 只编译 Android 薄壳与共享 UI
.\gradlew.bat :core:compileKotlinJvm --offline --console=plain  # 只编译内核
.\gradlew.bat :shared:test --offline --console=plain            # 共享域层单测
.\gradlew.bat :ui:jvmTest --offline --console=plain             # 共享 UI 单测 + 截图测试
```

Windows 产物另需 JDK 21 供 jpackage 使用（`MINIPI_JDK_HOME` 指定），见下方 Windows 桌面版。

### 产物获取

构建产物默认输出到仓库外的 `artifacts/` 目录（默认取仓库父目录，可用 `MINIPI_ARTIFACTS_DIR` 覆盖），不提交进 git：

- Android APK：`app/build/outputs/apk/debug/app-debug.apk`（集成门禁会复制到 `artifacts/v2-apk/`）。
- Windows 便携 zip：`artifacts/MiniPi-windows-x64-2.0.0.zip`，解压后双击 `MiniPi\MiniPi.exe` 即可运行，无需安装 JDK。
- 桌面分发目录（未压缩）：`desktop/build/compose/binaries/main/app/MiniPi/`。

APK 安装后进入 App 设置页配置 **API Key、baseUrl、模型名**（默认 `deepseek-chat`，
baseUrl 指向任意 OpenAI 兼容 `/chat/completions` 端点），即可在聊天页发起任务。

v2 起默认深色主题（`theme_mode` 可切 `DARK`/`LIGHT`/`SYSTEM`），系统栏图标随解析后的主题切换
（edge-to-edge），冷启动以深色为基线避免白闪。设置与 `apiKey` 存在 app 私有 `datastore/` 目录，
并已被备份规则排除，不参与云备份与设备迁移（FR-21）。

## Windows 桌面版（便携 zip）

同一套 Compose UI 也构建为 Windows 桌面应用，以免安装便携 zip 分发（自带 JRE，运行端无需 JDK）：

- 取得 `MiniPi-windows-x64-2.0.0.zip`（仓库构建产物，位于仓库外 `artifacts` 目录，不入 git），
  解压后双击 `MiniPi\MiniPi.exe` 启动；标题 `MiniPi`，初始窗口 1280×820 dp（最小 960×600 dp）。
- 数据目录：`%APPDATA%\MiniPi\workspace`（工作区）与 `%APPDATA%\MiniPi\sessions`（会话 JSONL）；
  设置写入 `HKCU\Software\JavaSoft\Prefs\com\mini\pi\settings`。
- 关闭窗口即退出；代码路径上内核会先结束正在运行的 `bash` 子进程（`ChatEngineImpl.close()` → `JvmShell.killAll()`，Windows 用 `taskkill /F /T`）。G6 已实测空闲关窗无 `MiniPi.exe`/`javaw.exe` 残留；**运行中 bash 任务关窗 kill 未实机验证**（见 PRD §11.1 与 docs/usage-windows.md）。
- 构建：`.\gradlew.bat :desktop:packagePortableZip --offline --console=plain`（jpackage 用 JDK 21，
  通过 `MINIPI_JDK_HOME` 指定）。详细说明（SmartScreen、离线构建、限制）见
  [docs/usage-windows.md](docs/usage-windows.md)。

## 工具

| 工具 | 行为 |
| --- | --- |
| `read` | 读取工作区文件，支持 `offset`/`limit`，超长时提示剩余行数。 |
| `write` | 写入/覆盖文件（父目录自动创建）。 |
| `edit` | 按 `oldText → newText` 替换，可用 `expectedModifiedAt` 做并发修改冲突检测。 |
| `bash` | 执行 shell 命令，带超时与输出截断；非只读白名单命令先经确认门。 |
| `ls` | 列出目录条目。 |

确认门：写操作与危险命令（如 `rm`、重定向、管道）需要用户在 UI 确认，DENY 时工具不执行；
app 层另有只读模式（只读工具可用，写/危险命令被拒绝）。工作区路径越界（`..`、
符号链接逃逸）直接拒绝。

会话以 JSONL 持久化在 app 私有目录：每轮追加消息/压缩/用量记录，重启 App 可从会话文件恢复；
压缩后保留「结构化摘要 + 最近原文」，不会因压缩丢失近期上下文。

## 测试与门禁

```powershell
.\gradlew.bat :core:jvmTest --offline --console=plain            # 内核单测（147 tests）
.\gradlew.bat :ui:jvmTest --offline --console=plain              # 共享 UI 单测（60 tests，含截图）
.\gradlew.bat :shared:test --offline --console=plain             # 共享域层单测（32 tests）
.\gradlew.bat :app:testDebugUnitTest --offline --console=plain   # Android 薄壳单测（5 tests）
.\gradlew.bat :app:assembleDebug --offline --console=plain       # 集成门禁（APK 打包）
```

单测使用 fake provider / 假时钟 / 临时工作区，不需要真实 API Key。jacoco 行覆盖
（G1–G3 同期产物，报告在仓库外 `artifacts/v2-gate/coverage/`）：

| 模块 | tests | 行覆盖 | 分支覆盖 |
| --- | --- | --- | --- |
| `:core` | 147 | 94.27%（1564/1659） | 74.46% |
| `:shared` | 32 | 90.10%（355/394） | 61.94% |
| `:ui` | 60 | 81.11%（2443/3012） | 55.98% |

`:shared` 的纯域类（`AppSettings`/`ThemeMode`/`EnginePaths`/`BashCommandPolicy`/
`ConfirmationBroker`/`ConfirmingTool`/`ToolSetFactory`）行覆盖 100%；状态层
`domain.impl` 包行覆盖 89.74%（距 PRD G2 的 ≥90% 差 0.26pp，已在 DECISIONS D33 登记 v2 偏差）。

## 限制

- LIGHT/SYSTEM 主题冷启动首帧先按深色绘制再切换（`D32`）：主题来自异步读 DataStore，首帧只能按默认
  DARK 渲染，避免白闪但存在一帧深色。
- Android 未在真机/模拟器验证：系统栏随主题切换（FR-20）、备份规则实际生效（FR-21）、
  APK 安装启动都只有编译与静态检查证据；instrumented test 不在当前门禁内。
- 桌面 G6 只验证本机 Windows 11 / 150% DPI 环境（冷启动数字见 usage-windows 已知限制）。
- 压缩只有一层（新压缩覆盖旧摘要），未做分层摘要。
