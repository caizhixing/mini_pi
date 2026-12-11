package com.mini.pi.ui.platform

internal enum class BackAction {
    SWALLOW,
    CLOSE_DRAWER,
    BACK_TO_CHAT,
    EXIT_APP,
}

/**
 * 返回键决策（D-v2-10）：确认弹窗/抽屉优先于路由，未配置时设置页不拦截。
 * EXIT_APP 交由系统默认返回处理，与 v1 聊天页不注册 BackHandler 的行为一致。
 */
internal fun backAction(
    confirmationVisible: Boolean,
    drawerOpen: Boolean,
    onSettings: Boolean,
    isConfigured: Boolean,
): BackAction = when {
    confirmationVisible -> BackAction.SWALLOW
    drawerOpen -> BackAction.CLOSE_DRAWER
    onSettings -> if (isConfigured) BackAction.BACK_TO_CHAT else BackAction.EXIT_APP
    else -> BackAction.EXIT_APP
}
