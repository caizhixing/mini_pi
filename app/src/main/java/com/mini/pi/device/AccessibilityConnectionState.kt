package com.mini.pi.device

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 进程内无障碍连接事实：系统设置只说明"被用户勾选"，Service 真正连上（拿到
 * `AccessibilityServiceInfo`）才能读树/操作，两者分叉时必须按本状态判断可用性。
 */
class AccessibilityConnectionState {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    val isConnected: Boolean
        get() = _connected.value

    /**
     * `serviceId` 取 Service 实例身份：系统在 `onServiceConnected` 之后可能先发一次
     * `onInterrupt` 再重连，旧实例迟到的回调不能把新连接标记成断开。
     */
    fun connect(serviceId: String) {
        holderId = serviceId
        _connected.value = true
    }

    fun disconnect(serviceId: String) {
        if (holderId != serviceId) return
        holderId = null
        _connected.value = false
    }

    @Volatile
    private var holderId: String? = null
}
