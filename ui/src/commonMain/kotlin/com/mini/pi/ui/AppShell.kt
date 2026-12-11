package com.mini.pi.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mini.pi.core.SessionSummary
import com.mini.pi.ui.chat.ChatActions
import com.mini.pi.ui.chat.ChatScreen
import com.mini.pi.ui.chat.ChatUiState
import com.mini.pi.ui.common.ConfirmationOverlay
import com.mini.pi.ui.platform.BackAction
import com.mini.pi.ui.platform.PlatformBackHandler
import com.mini.pi.ui.platform.backAction
import com.mini.pi.ui.platform.currentEpochMillis
import com.mini.pi.ui.session.SessionDrawerOverlay
import com.mini.pi.ui.session.SessionListPanel
import com.mini.pi.ui.session.SessionSheet
import com.mini.pi.ui.settings.SettingsScreen
import com.mini.pi.ui.theme.MiniPiSizes
import androidx.compose.runtime.saveable.Saver

internal const val COMPACT_MAX_WIDTH = 599f
internal const val MEDIUM_MAX_WIDTH = 1023f

private enum class AppRoute { CHAT, SETTINGS }

@Composable
internal fun MiniPiAppContent(
    state: ChatUiState,
    actions: ChatActions,
    modifier: Modifier = Modifier,
    nowMillis: Long = currentEpochMillis(),
) {
    val routeSaver = remember { Saver<AppRoute, String>(save = { it.name }, restore = { AppRoute.entries.firstOrNull { e -> e.name == it } }) }
    var route by rememberSaveable(stateSaver = routeSaver) { mutableStateOf(AppRoute.CHAT) }
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    var sidebarCollapsed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.initialized, state.isConfigured) {
        if (state.initialized && !state.isConfigured) route = AppRoute.SETTINGS
    }
    val navActions = remember(actions, route) {
        actions.copy(
            onOpenSettings = { route = AppRoute.SETTINGS },
            onOpenSession = { session ->
                drawerOpen = false
                actions.onOpenSession(session)
            },
        )
    }
    val back = backAction(
        confirmationVisible = state.currentConfirmation != null,
        drawerOpen = drawerOpen,
        onSettings = route == AppRoute.SETTINGS,
        isConfigured = state.isConfigured,
    )
    PlatformBackHandler(enabled = back != BackAction.EXIT_APP) {
        when (back) {
            BackAction.SWALLOW -> Unit
            BackAction.CLOSE_DRAWER -> drawerOpen = false
            BackAction.BACK_TO_CHAT -> route = AppRoute.CHAT
            BackAction.EXIT_APP -> Unit
        }
    }
    Box(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = maxWidth.value
            when {
                route == AppRoute.SETTINGS -> SettingsRoute(state, navActions, onBack = { route = AppRoute.CHAT }, width)
                width <= COMPACT_MAX_WIDTH -> CompactLayout(
                    state = state,
                    actions = navActions,
                    drawerOpen = drawerOpen,
                    onDrawerChange = { drawerOpen = it },
                    nowMillis = nowMillis,
                )
                width <= MEDIUM_MAX_WIDTH -> MediumLayout(
                    state = state,
                    actions = navActions,
                    drawerOpen = drawerOpen,
                    onDrawerChange = { drawerOpen = it },
                    nowMillis = nowMillis,
                )
                else -> ExpandedLayout(
                    state = state,
                    actions = navActions,
                    collapsed = sidebarCollapsed,
                    onToggleCollapse = { sidebarCollapsed = !sidebarCollapsed },
                    nowMillis = nowMillis,
                )
            }
        }
        ConfirmationOverlay(
            request = state.currentConfirmation,
            onResolve = navActions.onResolveConfirmation,
        )
    }
}

@Composable
private fun SettingsRoute(
    state: ChatUiState,
    actions: ChatActions,
    onBack: () -> Unit,
    width: Float,
) {
    val content = @Composable {
        SettingsScreen(
            settings = state.settings,
            onSave = actions.onSaveSettings,
            onBack = onBack,
            modifier = Modifier.fillMaxSize(),
        )
    }
    if (width <= COMPACT_MAX_WIDTH) {
        content()
        return
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = MiniPiSizes.settingsMaxWidth).fillMaxWidth().fillMaxHeight()) {
            content()
        }
    }
}

@Composable
private fun CompactLayout(
    state: ChatUiState,
    actions: ChatActions,
    drawerOpen: Boolean,
    onDrawerChange: (Boolean) -> Unit,
    nowMillis: Long,
) {
    Box(Modifier.fillMaxSize()) {
        ChatScreen(
            state = state,
            actions = actions,
            modifier = Modifier.fillMaxSize(),
            showSessionsButton = true,
            onToggleSessions = { onDrawerChange(true) },
            showStatus = false,
        )
        SessionSheet(visible = drawerOpen, onDismiss = { onDrawerChange(false) }) {
            SessionPanel(state, actions, collapsed = false, onToggleCollapse = {}, nowMillis = nowMillis)
        }
    }
}

@Composable
private fun MediumLayout(
    state: ChatUiState,
    actions: ChatActions,
    drawerOpen: Boolean,
    onDrawerChange: (Boolean) -> Unit,
    nowMillis: Long,
) {
    Box(Modifier.fillMaxSize()) {
        ChatScreen(
            state = state,
            actions = actions,
            modifier = Modifier.fillMaxSize(),
            showSessionsButton = true,
            onToggleSessions = { onDrawerChange(true) },
        )
        SessionDrawerOverlay(visible = drawerOpen, onDismiss = { onDrawerChange(false) }) {
            SessionPanel(state, actions, collapsed = false, onToggleCollapse = {}, nowMillis = nowMillis)
        }
    }
}

@Composable
private fun ExpandedLayout(
    state: ChatUiState,
    actions: ChatActions,
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    nowMillis: Long,
) {
    Row(Modifier.fillMaxSize()) {
        SessionPanel(
            state = state,
            actions = actions,
            collapsed = collapsed,
            onToggleCollapse = onToggleCollapse,
            nowMillis = nowMillis,
        )
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = MiniPiSizes.readingMaxWidth).fillMaxWidth().fillMaxHeight()) {
                ChatScreen(state = state, actions = actions, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun SessionPanel(
    state: ChatUiState,
    actions: ChatActions,
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    nowMillis: Long,
) {
    SessionListPanel(
        sessions = state.sessions,
        selectedSessionId = state.currentSessionId,
        collapsed = collapsed,
        onToggleCollapse = onToggleCollapse,
        onNewSession = actions.onNewSession,
        onOpenSession = { session: SessionSummary -> actions.onOpenSession(session) },
        onRefresh = actions.onRefreshSessions,
        nowMillis = nowMillis,
    )
}
