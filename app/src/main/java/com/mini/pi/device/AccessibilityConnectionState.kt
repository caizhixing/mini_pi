package com.mini.pi.device

import android.accessibilityservice.AccessibilityService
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
     * 读树入口按当前连接事实取 Service：系统设置勾选但进程内未连接时返回 null，
     * 调用方必须按「读不到」处理，不能拿旧实例继续读。
     */
    fun currentService(): AccessibilityService? = holder

    fun connect(owner: AccessibilityService) {
        holder = owner
        _connected.value = true
    }

    /**
     * 比较按实例身份：系统在 `onServiceConnected` 之后可能先发一次 `onInterrupt` 再重连，
     * 旧实例迟到的回调不能把新连接标记成断开。读写都在主线程，检查-写入不额外加锁，
     * 竞态由 `staleServiceCannotDropNewerConnection` 覆盖。
     */
    fun disconnect(owner: AccessibilityService) {
        if (holder !== owner) return
        holder = null
        _connected.value = false
    }

    @Volatile
    private var holder: AccessibilityService? = null
}

/**
 * Service 生命周期接线：`onServiceConnected` 先调 `serviceInfo` 再置连接，
 * `onInterrupt`/`onDestroy` 断开。行为单测只覆盖这一层。
 */
internal class AccessibilityServiceLifecycle(
    private val connectionState: AccessibilityConnectionState,
    private val tuneServiceInfo: (AccessibilityService) -> Unit,
) {
    fun onServiceConnected(service: AccessibilityService) {
        tuneServiceInfo(service)
        connectionState.connect(service)
    }

    fun onInterrupt(service: AccessibilityService) {
        connectionState.disconnect(service)
    }

    fun onDestroy(service: AccessibilityService) {
        connectionState.disconnect(service)
    }
}
