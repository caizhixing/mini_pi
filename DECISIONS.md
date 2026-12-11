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
