# pico v3 — Android 设备 Agent issue 拆分

> 对应 PRD：`docs/prd/pico-v3-device.md`（v3.0，Draft）。
> 状态：P0 已按 `docs/prd/pico-v3-device-contract.md` 冻结；按本索引开 issue。
> 原则：P0 先做「通知栏能发指令 + 无障碍能读 + 危险动作能停」的垂直切片；桥接/上下文后置。

## 1. 依赖图

```
V3-01 能力模型/DeviceSettings
  ├─ V3-02 能力中心/Onboarding（另依赖 V3-06）
  ├─ V3-03 待命通知/QS tile/Boot
  │    └─ V3-04 AgentService/FGS/任务生命周期（另依赖 V3-10）
  │         └─ V3-05 确认通知/前台后台路由
  ├─ V3-06 无障碍 Service/连接状态
  │    └─ V3-07 树序列化/ui_observe/ui_wait（另依赖 V3-10）
  │         └─ V3-08 ui_act/手势/稳定等待
  ├─ V3-09 风险分类/确认锁/防自我批准
  └─ V3-10 ChatEngineFactory 注入/DeviceToolSet/DevicePrompt
       ├─ V3-11 App 控制
       ├─ V3-12 Intent 桥/RelayActivity
       ├─ V3-13 workspace/SAF/FileProvider
       └─ V3-14 通知监听/剪贴板/settings
V3-04 + V3-10 → V3-15 任务状态/会话/隐私
V3-01..15 → V3-16 测试矩阵/文档
```

## 2. Issue 总表

| ID | 标题 | 阶段 | 依赖 | 主要交付 | 验收摘要 |
|---|---|---|---|---|---|
| V3-01 | 能力模型 + DeviceSettings + ToolGateProvider | P0 | — | `Capability`/`CapabilityState`/`CapabilityProbe`；`DeviceSettings` DataStore；`ToolGateProvider`；工厂参数 | 单测状态迁移；`:shared:test`、`:app:compileDebugKotlin` |
| V3-02 | 能力中心 + Onboarding | P0 | 01,06 | Compose 能力列表；去开启；测试按钮；返回刷新 | 10 个能力状态正确；设置页深链正确 |
| V3-03 | 待命通知 + QS tile + Boot | P0 | 01 | 通知渠道；RemoteInput；PendingIntent；TileService；Boot Receiver | 待命通知可发指令；tile 可用；重启重发；无 FGS |
| V3-04 | AgentService + FGS + 任务生命周期 | P0 | 03,10 | `specialUse` FGS；send/steer/abort；状态观察；预算；停止回待命 | 任务从通知启动；FGS 仅任务期；停止真中止 |
| V3-05 | 确认通知 + 前台/后台路由 | P1 | 04,09 | 高优先级确认；Allow/Deny Receiver；60s 超时；应用内弹窗 | 危险动作弹确认；后台通知可决议；超时拒绝 |
| V3-06 | 无障碍 Service + 连接状态 | P0 | 01 | Service + XML 配置；`effective` 探测；节点数测试 | 开关/被杀后状态正确；测试能读节点数 |
| V3-07 | 树序列化 + `ui_observe`/`ui_wait` | P0 | 06,10 | 节点 schema；ref 表；120 节点/80 字上限；密码打码；等待 | 系统设置/Chrome/Compose 可读；无节点报错 |
| V3-08 | `ui_act` + 手势 + 稳定等待 | P1 | 07,09 | tap/longPress/setText/scroll/swipe/global；diff；旧 ref 恢复 | tap/输入/滚动可用；旧 ref 返回新树 |
| V3-09 | 风险分类 + 确认锁 + 防自我批准 | P1 | 01 | 关键词/包名/动作分类；全局串行；SystemUI/本包拦截 | 发送/支付/删除确认；并行被阻塞；不能点自己允许 |
| V3-10 | 工厂注入 + DeviceToolSet + 设备 Prompt | P0 | 01 | `ChatEngineFactory` 可选参数；`ToolGateProvider`；设备工具集（read/write/ls/device_capabilities）；Android 侧删 coding 工具（桌面默认不变） | `:core` 不动；设备工具注册；桌面行为不变 |
| V3-11 | App 控制 | P2 | 10 | `app_list/launch/info`；安装/卸载系统界面 | 列表/启动正常；安装卸载由系统确认 |
| V3-12 | Intent 桥 + RelayActivity | P2 | 10 | `open_url/view_file/share_file/pick_file/save_file`；compose 系列；FileProvider | 外部浏览器/查看器/分享/选择器可用 |
| V3-13 | workspace + SAF 工具 | P2 | 10 | `read/write/ls`；`saf_*`；持久树权限；覆盖/删除确认 | workspace/SAF 读写正常；零存储权限 |
| V3-14 | 上下文工具 | P3 | 10 | 通知监听、剪贴板、device_info、settings 白名单 | 列通知；后台剪贴板返回 needs；settings 白名单 |
| V3-15 | 任务状态 + 会话 + 隐私 | P1 | 04,10 | 状态通知/App 同源；中断态；`allowBackup=false`；清除会话；密码打码 | 中断可恢复显示；无备份；日志无敏感全文 |
| V3-16 | 测试矩阵 + 文档 | P3 | 01..15 | 单测；真机矩阵；DECISIONS/README | `:core:jvmTest`、`:shared:test`、`:app:compileDebugKotlin` |

## 3. P0 垂直切片（先做）

目标：**用户在通知栏输入一句话 → App 起 FGS → Agent 用无障碍读当前屏幕 → 把结果回到对话 → 用户能停。**

1. **V3-01 基座**：先落 `Capability` 枚举、`CapabilityState`、`CapabilityProbe`、`ToolGateProvider`、`DeviceSettings`（DataStore）。不碰 Android UI。
2. **V3-06 无障碍 Service**：只做连接/断开/`effective` 探测/节点数测试，不做动作。
3. **V3-10 设备 Agent 接线**：`ChatEngineFactory` 加可选参数（默认保持 v2）；`DeviceToolSet` 先只注册 `read/write/ls` + `device_capabilities`；`DevicePromptBuilder` 替换 `PicoPromptBuilder`。
4. **V3-03 待命通知**：渠道、RemoteInput、PendingIntent、QS tile、Boot。
5. **V3-07 `ui_observe`**：在 V3-06/V3-10 之后加树序列化 + ref 表 + 工具，并修改 `DeviceToolSet` 注册点；先支持系统设置和 Chrome。
6. **V3-04 AgentService**：FGS、send/steer/abort、状态观察、停止回待命、预算。
7. **V3-02 能力中心**：能看状态、能跳设置、能测试；否则用户不知道缺什么。

P0 完成即可真机走通「读屏幕」；`ui_act` 和确认通知放 P1。

## 4. P1/P2/P3 顺序

- **P1**：V3-09 风险分类/确认锁 → V3-05 确认通知 → V3-08 `ui_act` → V3-15 任务状态/隐私 → V3-11 基础 App 控制。
- **P2**：V3-12 Intent 桥 → V3-13 SAF → V3-11 安装/卸载。
- **P3**：V3-14 通知监听/剪贴板/settings → 悬浮急停/OEM 指引 → V3-16 测试矩阵/文档。

## 5. 每个 issue 的固定约束

- 分支 `feat/issue-<N>`；worktree `E:\demo\agents_demo\.worktrees\wt-issue-<N>`；PR body `Relates to #<N>` + 署名 trailers。
- 不改 `:core` 冻结签名；不改 `AppSettings`/`ChatEngine`/`ChatUiState`；`:shared` 只做加性参数。
- 不新增第三方依赖；先 `--offline`；只跑受影响模块最小任务。
- 新增公开 API 必须先在本 issue 的 PRD 引用处对齐；Reviewer 逐项 diff。
- 单文件 ≤400 行、单函数 ≤60 行；无 `!!`/`Any`/`GlobalScope`/Thread/Handler。
- 设备验证按 A/B 档；真机路径由用户在任务中明确开启，不默认跑模拟器。

## 6. 已冻结

1. P0 顺序：通知栏 + 只读无障碍先做，能力中心最后合（见 contract §3）。
2. `Capability` 枚举/状态在 `:shared`，探针在 `:app`（contract §2.3/§2.4）。
3. 风险关键词按 `DeviceSettings` 默认最小集；P1 可调，不阻塞 P0（contract §2.4）。
