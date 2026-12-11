# pico v3 P0 执行契约（fan-out 用）

> 产品 PRD：`docs/prd/pico-v3-device.md`
> 状态：P0 frozen；P1-P3 的行为清单在各自 milestone 冻结前补齐，未补齐不得 fan-out。
> 本文件是 issue 的契约来源；worker 冷启动只读 issue + DECISIONS 相关节 + 本文件对应锚点。

## 2. 冻结接口与数据模型

### 2.1 `:core`（不改）

`AgentTool`、`ToolRegistry`、`ConfirmationGate`、`ConfirmationRequest`、`Workspace`、`Shell`、`PromptBuilder`、`EnvironmentInfo` 的签名不变。任何 worker 不得修改 `:core`。

### 2.2 `:shared` 加性扩展

```kotlin
package com.mini.pi.shared.domain

fun interface ToolGateProvider {
    fun gateFor(toolName: String): ConfirmationGate
}
```

```kotlin
package com.mini.pi.shared.domain

object ChatEngineFactory {
    fun create(
        paths: EnginePaths,
        settingsStore: SettingsStore,
        parentScope: CoroutineScope,
        workspace: Workspace? = null,
        shell: Shell? = null,
        toolFactory: ((ToolGateProvider) -> List<AgentTool>)? = null,
        promptBuilderFactory: ((EnvironmentInfo) -> PromptBuilder)? = null,
    ): ChatEngine
}
```

- 默认 `null` 时行为与 v2 完全一致：`JvmWorkspace(paths.workspaceDir)`、`JvmShell(paths.workspaceDir.path)`、`PicoPromptBuilder`、`ToolSetFactory.assemble`。
- `ChatEngineImpl` 构造增加 `toolFactory: ((ToolGateProvider) -> List<AgentTool>)? = null`；`buildTools()` 改为 `toolFactory?.invoke(broker) ?: ToolSetFactory.assemble(workspace, shell, broker)`。
- `ConfirmationBroker` 实现 `ToolGateProvider`（`gateFor` 已是同名方法，加 `override`）；`ChatEngine` / `AppSettings` / `ChatUiState` 不变。

### 2.3 `:shared` 能力模型（纯 JVM）

```kotlin
package com.mini.pi.shared.device

enum class Capability {
    ACCESSIBILITY_OBSERVE,
    ACCESSIBILITY_ACT,
    POST_NOTIFICATIONS,
    NOTIFICATION_LISTENER,
    OVERLAY,
    WRITE_SETTINGS,
    INSTALL_PACKAGES,
    APP_QUERY,
    WORKSPACE,
    SAF_TREE,
}

enum class CapabilityStatus { GRANTED, MISSING, DENIED, NOT_APPLICABLE }

data class CapabilityState(
    val capability: Capability,
    val status: CapabilityStatus,
    val effective: Boolean,
    val detail: String? = null,
)

fun interface CapabilityProbe {
    fun probe(): List<CapabilityState>
}
```

### 2.4 `:app` 设备设置与注册表

```kotlin
package com.mini.pi.device

data class DeviceSettings(
    val idleNotificationEnabled: Boolean = true,
    val overlayPanicEnabled: Boolean = false,
    val confirmationTimeoutMs: Long = 60_000L,
    val maxTaskSteps: Int = 40,
    val maxTaskDurationMs: Long = 600_000L,
    val dangerousKeywords: Set<String> = DEFAULT_DANGEROUS_KEYWORDS,
    val highRiskPackages: Set<String> = DEFAULT_HIGH_RISK_PACKAGES,
) {
    companion object {
        val DEFAULT_DANGEROUS_KEYWORDS: Set<String> = setOf(
            "发送", "支付", "购买", "转账", "下单", "删除", "卸载",
            "清空", "退出", "注销", "拉黑", "举报", "格式化",
        )
        val DEFAULT_HIGH_RISK_PACKAGES: Set<String> = setOf(
            "com.tencent.mm", "com.eg.android.AlipayGphone",
        )
    }
}

interface DeviceSettingsStore {
    val settings: StateFlow<DeviceSettings>
    suspend fun load()
    suspend fun save(settings: DeviceSettings)
}

class CapabilityRegistry(probes: List<CapabilityProbe>) {
    val states: StateFlow<Map<Capability, CapabilityState>>
    suspend fun refresh()
}
```

- `DeviceSettings` 用独立 DataStore（`device_settings`），不塞进 `AppSettings`。
- `CapabilityRegistry` 在 `:app`；`Capability`/`CapabilityState`/`CapabilityProbe` 在 `:shared`，便于纯 JVM 单测。

### 2.5 通知与 Intent 契约（`:app`）

```kotlin
object DeviceIntents {
    const val ACTION_SEND_TASK = "com.mini.pi.action.SEND_TASK"
    const val ACTION_STOP_TASK = "com.mini.pi.action.STOP_TASK"
    const val ACTION_CONFIRM_ALLOW = "com.mini.pi.action.CONFIRM_ALLOW"
    const val ACTION_CONFIRM_DENY = "com.mini.pi.action.CONFIRM_DENY"
    const val ACTION_OPEN_APP = "com.mini.pi.action.OPEN_APP"
    const val ACTION_TILE_TOGGLE = "com.mini.pi.action.TILE_TOGGLE"

    const val EXTRA_TEXT = "com.mini.pi.extra.TEXT"
    const val EXTRA_REQUEST_ID = "com.mini.pi.extra.REQUEST_ID"
    const val EXTRA_TASK_ID = "com.mini.pi.extra.TASK_ID"
}
```

- 通知 ID：`1001` 待命/执行，`1002` 待确认，`1003` 异常。
- 渠道：`pico_idle`（低）、`pico_task`（低）、`pico_confirm`（高）、`pico_error`（默认）。
- `FileProvider` authority：`com.mini.pi.fileprovider`。
- 无障碍 Service：`com.mini.pi.device.PicoAccessibilityService`；配置 `res/xml/pico_accessibility_service.xml`。
- 通知监听：`com.mini.pi.device.PicoNotificationListenerService`。
- 所有 Receiver/Service 显式 `exported=false`（除系统绑定的 Service 按平台要求）；`PendingIntent` 显式 + `FLAG_IMMUTABLE`。

## 3. 任务拆分预案与合并顺序

| 序号 | issue | 触碰模块 | 依赖 | 阶段 |
|---|---|---|---|---|
| 1 | V3-01 能力模型 + DeviceSettings + ToolGateProvider | `:shared`、`:app` 数据层 | — | P0 |
| 2 | V3-06 无障碍 Service + 连接状态 | `:app` | V3-01 | P0 |
| 3 | V3-10 DeviceToolSet + DevicePrompt + 工厂接线 | `:shared`、`:app` | V3-01 | P0 |
| 4 | V3-03 待命通知 + QS tile + Boot | `:app` | V3-01 | P0 |
| 5 | V3-07 树序列化 + `ui_observe`/`ui_wait` | `:shared`(纯逻辑)、`:app` | V3-06、V3-10 | P0 |
| 6 | V3-04 AgentService + FGS + 任务生命周期 | `:app` | V3-03、V3-10 | P0 |
| 7 | V3-02 能力中心 + Onboarding | `:app` | V3-01、V3-06 | P0 |
| 8 | V3-09 风险分类 + 确认锁 + 防自我批准 | `:shared`、`:app` | V3-01 | P1 |
| 9 | V3-05 确认通知 + 前后台路由 | `:app` | V3-04、V3-09 | P1 |
| 10 | V3-08 `ui_act` + 手势 + 稳定等待 | `:app` | V3-07、V3-09 | P1 |
| 11 | V3-15 任务状态 + 会话 + 隐私 | `:app` | V3-04、V3-10 | P1 |
| 12 | V3-11 App 控制 | `:app` | V3-10 | P1/P2 |
| 13 | V3-12 Intent 桥 + RelayActivity | `:app` | V3-10 | P2 |
| 14 | V3-13 workspace + SAF + FileProvider | `:app` | V3-10 | P2 |
| 15 | V3-14 通知监听/剪贴板/settings | `:app` | V3-10 | P3 |
| 16 | V3-16 测试矩阵 + 文档 | 全仓 | V3-01..15 | P3 |

`request_capability` 与 `ask_user` 不单独开 issue：前者随 V3-02 的 P1 增量，后者随 V3-05 的确认 UI 增量；P0 只交付 `device_capabilities`。

**合并顺序 = 序号顺序**；P0 按 1→2→3→4→5→6→7 依次 merge，后一单在前一单 merge 后 rebase。V3-07 会修改 V3-10 的 `DeviceToolSet` 注册点，故必须排在 V3-10 之后；V3-04 会使用 V3-03 的通知与 V3-10 的工具集，故排后。

## 4. 逐任务行为清单（P0）

### V3-01 能力模型 + DeviceSettings + ToolGateProvider

- [x] `Capability` 含 10 个枚举值；`CapabilityState` 能表达 `Granted=true, Effective=false` —— `CapabilityStateTest.effectiveCanDifferFromGranted`
- [x] `DeviceSettings` 默认 `maxTaskSteps=40`、`maxTaskDurationMs=600000`、`confirmationTimeoutMs=60000`、默认关键词集非空 —— `DeviceSettingsTest.defaults`
- [x] `ToolGateProvider` 可被 `ConfirmationBroker` 实现；`gateFor("write")` 返回同一 broker 的 gate —— `ToolGateProviderTest.brokerImplementsGate`
- [x] `ChatEngineFactory.create` 不传新参数时仍注册 `read/write/edit/bash/ls` —— `ChatEngineFactoryTest.defaultToolsUnchanged`
- [x] 传入 `toolFactory` 时注册自定义工具，且 `bash/edit` 不再出现 —— `ChatEngineFactoryTest.customToolFactoryReplacesDefaults`
- [x] 传入 `workspace`/`shell` 时工厂使用注入实现，不再构造 `JvmWorkspace` —— `ChatEngineFactoryTest.usesInjectedWorkspace`

### V3-06 无障碍 Service + 连接状态

- [x] Service 在 Manifest 声明 `BIND_ACCESSIBILITY_SERVICE`，配置 XML 含 `canRetrieveWindowContent=true`；未开启时 `effective=false` —— `AccessibilityCapabilityProbeTest.offWhenServiceDisabled`
- [x] `onServiceConnected` 后探针返回 `ACCESSIBILITY_OBSERVE`/`ACCESSIBILITY_ACT` 的 `effective=true` —— `AccessibilityCapabilityProbeTest.onWhenConnected`
- [x] `onInterrupt`/`onDestroy` 后回到 `effective=false` —— `AccessibilityCapabilityProbeTest.offAfterInterrupt`
- [x] 「读取当前屏幕节点数」测试能返回 `rootInActiveWindow` 的节点数，空树返回 0 而非崩溃 —— `AccessibilityTreeProbeTest.nodeCount`

### V3-10 DeviceToolSet + DevicePrompt + 工厂接线

- [x] Android `AppContainer` 用 `ChatEngineFactory.create(..., workspace, shell, toolFactory, promptBuilderFactory)`，不注册 `bash/edit` —— `AppContainerTest`（或编译期断言 + `DeviceToolSetTest`）
- [x] `DeviceToolSet` 默认只含 `read`/`write`/`ls`/`device_capabilities` —— `DeviceToolSetTest.defaultNames`
- [x] `DevicePromptBuilder` 的 prompt 含「先观察再操作、优先 app_launch/open_url/compose、危险动作确认、不操作自己」四句 —— `DevicePromptBuilderTest.containsSafetyRules`
- [x] 桌面 `:desktop` 仍走默认工厂，工具集含 `bash/edit` —— `ChatEngineFactoryTest.defaultToolsUnchanged`（共享）

### V3-03 待命通知 + QS tile + Boot

- [x] 通知权限已授予时创建 `pico_idle` 渠道并发 `1001` ongoing 通知；未授予时不发任务启动 —— `NotificationStateTest.idleRequiresPermission`
- [x] RemoteInput 的 `PendingIntent` 指向 `AgentService`，携带 `ACTION_SEND_TASK` 与 `EXTRA_TEXT` —— `DeviceIntentsTest.sendTaskIntent`
- [x] `TileService` 在待命时点击打开 App，执行中点击发 `ACTION_STOP_TASK` —— `TileStateTest.clickByState`
- [x] `BOOT_COMPLETED` 只重发待命通知，不调用 `startForeground` —— `BootReceiverTest.noFgsOnBoot`
- [x] 通知权限拒绝时 `TaskStartGate` 返回 `needs(POST_NOTIFICATIONS)`，不启动服务 —— `TaskStartGateTest.denied`

### V3-07 树序列化 + `ui_observe`/`ui_wait`

- [x] 序列化输出 `app`/`screen`/`nodes`/`truncated`；节点上限 120；文本上限 80 字 —— `UiTreeSerializerTest.limits`
- [x] 每个节点有稳定 `ref`；`ui_act` 使用后旧 ref 失效并返回新树 —— `UiRefRegistryTest.staleRef`
- [x] 密码字段 `isPassword=true` 时 `text` 输出 `••••`，不输出原文 —— `UiTreeSerializerTest.masksPassword`
- [x] 无 `rootInActiveWindow` 时返回 `NO_ACCESSIBLE_NODES`，不崩溃 —— `UiObserveToolTest.noRoot`
- [x] `ui_wait` 超时返回 `TIMEOUT`，不无限挂起 —— `UiWaitToolTest.timeout`

### V3-04 AgentService + FGS + 任务生命周期

- [ ] 收到 `ACTION_SEND_TASK` 后 5s 内 `startForeground`，`newSession()` 后 `send(text)` —— `AgentServiceControllerTest.startTask`
- [ ] 执行中收到 `ACTION_SEND_TASK` 走 `steer`，不新建 session —— `AgentServiceControllerTest.steerWhileRunning`
- [ ] `ACTION_STOP_TASK` 调用 `abort()`，FGS 停止，通知回待命 —— `AgentServiceControllerTest.stop`
- [ ] 超过 `maxTaskSteps` 或 `maxTaskDurationMs` 自动 `abort()` 并显示一条错误 —— `TaskBudgetTest.stepsAndDuration`
- [ ] 任务结束/异常时写 `TaskOutcome`，只保留最近一次；进程被杀后不自动重启 —— `TaskOutcomeStoreTest.noAutoResume`

### V3-02 能力中心 + Onboarding

- [ ] 列表显示 10 个能力及 `Granted/Effective/Missing`；缺能力显示下一步 —— `CapabilityCenterViewModelTest.states`
- [ ] 每个「去开启」映射到正确系统设置 Intent；未知能力不崩溃 —— `CapabilityIntentTest.targets`
- [ ] 从设置页返回后 `onResume` 重新 `refresh()`，状态更新 —— `CapabilityCenterViewModelTest.refreshOnResume`
- [ ] 通知权限被拒时禁止启动任务，并显示 `needs(POST_NOTIFICATIONS)` —— `CapabilityCenterViewModelTest.blocksTask`

## 5. 测试策略

| 层 | 目标 | 方式 |
|---|---|---|
| `:shared` 纯域（枚举、状态、工厂、序列化、风险规则） | 新代码行 100% | JUnit4 + 假 `Workspace`/`Shell`/`Gate` |
| `:app` 状态层（Controller/ViewModel/Registry） | ≥90% | JUnit4 + `kotlinx-coroutines-test`；Android 框架藏接口 |
| UI / Service / Receiver / Tile / 通知渲染 | n/a | 编译 + 真机手测；不为追数字 mock 框架 |
| 回归 | 全绿 | `:core:jvmTest`、`:shared:test`、`:app:testDebugUnitTest` |

- 不新增测试依赖；不用 Robolectric（当前依赖没有）；Android 类通过接口/纯函数隔离后再单测。
- 每条行为至少一条断言；禁止 `assertTrue(true)`、catch-all「不崩即过」。
- 设备验证仅当 issue 明确要求；P0 的 `ui_observe`/通知/服务要真机走通，证据贴 issue。

## 6. PRD 外决策清单

| 决策 | 理由 | 代码位置 |
|---|---|---|
| P0 先「通知 + 只读无障碍」；能力中心最后合 | 先证主链路；能力中心是引导层，不阻塞服务 | V3-04/V3-02 |
| `Capability` 枚举/状态放 `:shared`，探针放 `:app` | 纯 JVM 可测；Android 语义留在 app | `shared/.../device`、`app/.../device` |
| V3-07 在 V3-10 之后，改 `DeviceToolSet` 注册点 | 避免工具集与序列化循环依赖 | V3-07 |
| `settings_set` 只支持白名单，非白名单 `UNSUPPORTED` | 减少风险面；不承诺通用设置写入 | V3-14 |
| `app_install/uninstall` 系统界面最终确认，不叠加 Agent 确认 | 「谁按最后一步」；系统安装器已是最终确认 | V3-11 |
| QS tile 只保证可用，不自动添加 | Android 不允许 App 自动加 tile | V3-03 |
| `POST_NOTIFICATIONS` 拒绝即禁止任务 | 否则 FGS 通知不可见，用户失去停止入口 | V3-04 |

## 7. 契约影响面（红线 18）

- 不改埋点、Remote Config、广告 unit id/schema、FCM payload、Deep Link。
- 新增对外 Intent action/extra（§2.5）属于本项目内部显式 Intent，但仍按契约冻结；改名/删除必须走本文件变更记录。
- `ChatEngineFactory.create` 是加性参数（全部有默认值），不破坏 v2 调用点；`ChatEngine`/`AppSettings`/`ChatUiState` 不变。
- `AndroidManifest` 新增权限/Service/Receiver/Provider；`FileProvider` authority 冻结。
- 删除 Android 侧 `bash`/`edit` 注册；桌面默认工具集不变。
- 无 `:core` 改动；无新第三方依赖。

## 8. 状态协议

按 `multi-agent-pr-flow/references/status-protocol.md`：worker 只发 `claimed / compiled / tested / pr-open / rework-N`，blocked 即时；label 由主 agent 单写；review verdict 用固定格式。P0 milestone 名：`v3-p0-device-agent`。
