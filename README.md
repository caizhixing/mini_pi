# mini_pi

轻量 coding agent：Pi 风格内核（`:core`）+ Android Compose 前端（`:app`）。内核负责
Agent 循环、流式模型调用、工具执行、会话 JSONL 持久化、提示词组装与上下文压缩；
前端只做 UI 与领域编排，不直接触碰网络/文件。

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

依赖方向：`app → core`，`:core` 不依赖 Android，可单独在 JVM 上运行与测试。

```mermaid
flowchart TB
    subgraph APP[":app — Android Compose 前端"]
        direction TB
        UI["Compose UI<br/>ChatScreen / SessionListSheet / SettingsScreen"]
        VM["ChatViewModel<br/>StateFlow&lt;ChatUiState&gt;"]
        ENGINE["ChatEngine<br/>领域门面"]
        UI --> VM --> ENGINE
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

    ENGINE -- 依赖 --> AGENT
```

## 模块地图

| 模块 | 说明 |
| --- | --- |
| `:core` | KMP 模块（当前仅 JVM target，JVM 11）。`commonMain` 放纯逻辑，`jvmMain` 放文件系统 / 进程 / HTTP / JSONL 等平台实现；禁止依赖 Android。 |
| `:app` | Android 前端，Compose UI（minSdk 24 / compileSdk 37 / targetSdk 37）。 |

`docs/prd/pico-android.md` 是需求与冻结接口清单；`DECISIONS.md` 记录业务决策。

## 运行方式

工具链：JDK 25（本机 `E:\android_studio\jbr`）、Gradle wrapper 9.6.0、AGP 9.5.3、Kotlin 2.2.10。

```powershell
$env:JAVA_HOME = "E:\android_studio\jbr"
$env:GRADLE_OPTS = "-Dorg.gradle.java.installations.auto-download=false"

.\gradlew.bat :app:assembleDebug --offline --console=plain   # 打包 APK
.\gradlew.bat :core:compileKotlinJvm --offline --console=plain # 只编译内核
.\gradlew.bat :core:jvmTest --offline --console=plain          # 内核单测
```

APK 产物：`app/build/outputs/apk/debug/app-debug.apk`。

安装后进入 App 设置页配置 **API Key、baseUrl、模型名**（默认 `deepseek-chat`，
baseUrl 指向任意 OpenAI 兼容 `/chat/completions` 端点），即可在聊天页发起任务。

## Windows 桌面版（便携 zip）

同一套 Compose UI 也构建为 Windows 桌面应用，以免安装便携 zip 分发（自带 JRE，运行端无需 JDK）：

- 取得 `MiniPi-windows-x64-2.0.0.zip`（仓库构建产物，位于仓库外 `artifacts` 目录，不入 git），
  解压后双击 `MiniPi\MiniPi.exe` 启动；标题 `MiniPi`，初始窗口 1280×820 dp（最小 960×600 dp）。
- 数据目录：`%APPDATA%\MiniPi\workspace`（工作区）与 `%APPDATA%\MiniPi\sessions`（会话 JSONL）；
  设置写入 `HKCU\Software\JavaSoft\Prefs\com\mini\pi\settings`。
- 关闭窗口即退出，内核会先结束正在运行的 `bash` 子进程；正常关闭后无残留进程。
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
.\gradlew.bat :app:testDebugUnitTest --offline --console=plain   # app 侧单测
.\gradlew.bat :app:assembleDebug --offline --console=plain       # 集成门禁（APK 打包）
```

单测使用 fake provider / 假时钟 / 临时工作区，不需要真实 API Key。核心行覆盖约 94%
（`commonMain` 纯逻辑约 95%，状态层 Agent/AgentLoop 等 ≥94%）。

## 限制

- UI 未在真机/模拟器验证；instrumented test 不在当前门禁内。
- 压缩只有一层（新压缩覆盖旧摘要），未做分层摘要。
