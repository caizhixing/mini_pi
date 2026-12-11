package com.mini.pi.device

/**
 * 对外 Intent 契约（contract §2.5，红线 18）：这 9 个字面值是通知、QS tile 与 AgentService
 * 之间（以及未来跨版本组件）依赖的公开锚点，改名/改值必须先改契约文档，禁止顺手重命名。
 */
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

    /**
     * V3-04 才创建 `AgentService`；V3-03 只按类名常量组装显式 Intent，不提前建空 Service（越界）。
     */
    const val AGENT_SERVICE_CLASS_NAME = "com.mini.pi.device.AgentService"
}
