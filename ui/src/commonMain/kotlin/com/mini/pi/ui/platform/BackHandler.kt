package com.mini.pi.ui.platform

import androidx.compose.runtime.Composable

/**
 * 返回键契约（D-v2-10）：设置页返回聊天、未配置时返回退出、确认弹窗吞掉返回。
 * Android 接 androidx.activity.compose.BackHandler；桌面没有系统返回键，空实现。
 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
