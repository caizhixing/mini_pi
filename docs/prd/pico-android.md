# pico（Android 前端）需求文档

> 来源：`E:\demo\agents_demo\PRD.md`（cargo/pi 内核的 KMP 移植，本版前端为 Android）。
> 核心逻辑照搬 pi 的 `packages/agent`：不做重新设计，只做平台适配。

## 1. 目标与范围

交付一个 ≤2200 行生产代码的 coding agent App。内核（`:core`）是 Kotlin Multiplatform 模块，
当前只启用 JVM target；`:app` 是 Android 前端，用 Compose 呈现对话流。

**保留**（与 PRD 一致）：双层 while 循环（内层续跑工具、外层接收 steering/followUp）、
transcript 单一真相（系统提示词与工具声明存在历史里、每次全量重放）、事件流、
流式 partial 占位替换、工具三阶段（预检/执行/收尾）+ 同批并行、
截断消息作废整批工具调用、压缩锚点（只追加不删历史）、JSONL append-only + resume、
4 段固定提示词 + AGENTS.md 注入、写操作确认、错误用 stopReason 编码而不是 throw。

**砍掉**：扩展系统、TUI、多 provider、会话树、RPC/SDK、沙箱、图片输入、
branch summary / 多层压缩、skills / prompt templates、五种运行模式（只留单次对话 + 连续对话）、live 树。

## 2. 模块与冻结接口

- `:core`（KMP，仅 jvm target，JVM 11）：全部内核逻辑，无 Android 依赖。测试只跑 `:core:jvmTest`。
- `:app`（Android，minSdk 24，compileSdk 37）：Compose UI + `ChatEngine`（domain 门面）+ DataStore 设置。

冻结的 core 公开签名见 `core/src/commonMain/kotlin/com/mini/pi/core/` 现有声明，任何 issue 都不得修改
这些签名（只能实现 `TODO()` / `STUB` / 新增文件）。关键词：`ChatMessage`、`ToolCall`、`ToolResult`、
`ToolSpec`、`Usage`、`AgentTool`、`ToolRegistry`、`AgentLoopHooks`、`AgentLoopResult`、
`AgentEvent`、`AgentState`、`LlmProvider`、`LlmRequest`、`ProviderEvent`、`Compactor`、
`CompactionOutcome`、`PromptBuilder`、`EnvironmentInfo`、`AgentConfig`、`Workspace`、`PathCheck`、
`FileEntry`、`EditOutcome`、`Shell`、`ShellResult`、`SessionStore`、`SessionEntry`、`SessionJson`、
`Agent`、`AgentInitialState`、`Clock`/`SystemClock`。

## 3. 行为清单（对应测试/验收）

### 3.1 工具（FR-T）
- T1 `read`：offset/limit；超过 2000 行截断并提示剩余行数；路径越界返回 isError。
- T2 `write`：整文件写、自动建父目录；路径越界 isError。
- T3 `edit`：唯一匹配才替换；0 匹配返回「未找到」并给实际匹配数（0）；>1 匹配返回「多处匹配」并给匹配数；
  可选 `expectedModifiedAt` 与文件 mtime 不一致时返回 Conflict 且不写入。
- T4 `bash`：返回 stdout+stderr+exitCode；输出 >50KB 截断；默认超时 120s 杀进程；
  写操作（rm、> 重定向等）默认需确认；`-p` 单次模式下默认拒绝写；命令不存在返回 127。
- T5 `ls`：列目录（路径、名称、是否目录、大小、mtime），越界 isError。
- T6 所有工具参数在 spawn/执行前做 JSON Schema 校验，校验失败回 isError 而不是崩溃；
  工具抛异常转 isError，不中断循环；同批多个工具并行执行，结果按模型给出的顺序返回。

### 3.2 循环（FR-C）
- C1 一次 prompt → 请求 → 若有工具则执行并继续请求 → 直到无工具调用；stop 结束发一次 `agent_end`。
- C2 error / aborted：不执行任何工具，直接 end。
- C3 length + toolCall：整批工具调用作废，补 isError 的 toolResult，随后立即结束本轮。
- C4 length 无工具：当作正常文本，但 `lastStopReason` 记录为 length。
- C5 steering 在下次请求前注入（位于 toolResult 之后）；followUp 在 agent_end 后开新 agent_start。
- C6 并行工具全部返回 terminate=true 才跳过续跑（全票）。
- C7 abort 后不再发请求，且工具拿到的 signal 被取消。
- C8 有 toolCall 但 stopReason=stop：抛明确 `[model] 非法响应`，且不写入半截历史。
- C9 事件顺序：message_start → message_update* → message_end；工具 start/update/end；turn_start/turn_end。

### 3.3 压缩（FR-X）
- X1 估算：优先用上次 usage.input + 新增估算（误差 <20%）；估算 > contextWindow − 16384（或 >80%）自动压缩。
- X2 保留最近 20000 token 原文，更早消息生成固定五段摘要作为锚点；只追加 compaction 条目，不删历史。
- X3 切点不落在 toolResult 上（向前移到它对应的 assistant 消息）。
- X4 压缩失败保持原历史；overflow 错误时强制压缩一次、只重试一次；压缩后 usage 作废重新估算。

### 3.4 会话（FR-S）
- S1 会话文件 `filesDir/sessions/<cwd-slug>/<timestamp>-<hash>.jsonl`（Android 下用应用私有目录，见决策 D3）。
- S2 首行 `{"type":"session_header","version":1,...}`；append-only；`--continue` 语义 = 打开最近会话重放。
- S3 半行/损坏行跳过并 stderr（Logcat）警告；版本不符拒绝加载并给出迁移提示。
- S4 首次落盘要求至少一条 user/assistant 消息；写失败报 `[session]`，本轮继续但提示「历史未落盘」。

### 3.5 提示词（FR-P）
- P1 四段固定：角色 / 工具说明 / 规则 / 环境（cwd、OS、git 状态）。
- P2 cwd 或其父目录有 AGENTS.md 则作为「项目指令」段注入并注明来源路径。
- P3 提示词只注入一次（历史第一条）；超 4000 token 警告。

### 3.6 交互（FR-U / FR-O）
- U1 单次对话跑完给出 exit 语义（Android 换成「本轮结束状态」），失败有 `[model]/[tool]/[session]/[user]` 归因。
- U2 中断：第一次点停止 = abort（工具进程真死），第二次 = 关闭会话。
- U3 工具调用显示一行摘要（名称 + 关键参数），可展开看输出。
- U4 --debug 语义 = 写 logcat 日志 `pico` tag；每轮显示 token 与成本。

### 3.7 Android 适配
- A1 API Key / baseUrl / model / temperature 存 DataStore，设置页可改，修改后下一轮生效。
- A2 确认弹窗：write/edit/bash 写操作触发确认，选项「允许一次 / 本会话总是允许 / 拒绝」。
- A3 后台运行：离开页面不中断本轮，回到页面看到完整历史；`StateFlow` 驱动，ViewModel 不持 Context。
- A4 会话列表页可打开历史会话；新建会话清空 transcript 但保留设置。

## 4. 测试策略

- 纯域逻辑（循环、压缩切点、投影、JSONL 解析、schema 校验、edit 匹配、bash 确认判定）用假 provider / 假 clock 做单元测试，目标 100% 行覆盖。
- 状态层（AgentState 投影、Repository/Store 类）≥90%。
- UI 不设数字覆盖要求；Compose 只做编译验证 + 手工路径说明。
- 集成门禁：`:core:jvmTest` 全绿 + `:app:assembleDebug` 成功。

## 5. PRD 外决策

见 `DECISIONS.md`。issue 中标注「相关决策」引用对应小节。

## 6. 合并顺序

1. `feat/issue-1` AgentLoop + Agent 队列/事件流（core）
2. `feat/issue-2` 五个工具实现（core）
3. `feat/issue-3` OpenAiProvider(SSE) + PicoCompactor（core）
4. `feat/issue-5` ChatEngine 实现（app/domain）
5. `feat/issue-6` Compose UI + ViewModel + MainActivity（app）
6. `feat/issue-4` core 测试补全 + 集成门禁（依赖 1/2/3 已合并）

## 7. 契约影响面

- 对外无网络 API；DeepSeek `/chat/completions` 是唯一外部契约（OpenAI 兼容）。
- 会话 JSONL 的 `version: 1` 即文件契约：字段改名需 bump version。
- 设置 DataStore key 属于应用内部契约，改名需迁移。
