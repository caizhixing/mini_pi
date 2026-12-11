package com.mini.pi.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mini.pi.core.MessageRole
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing
import kotlinx.coroutines.launch

@Composable
internal fun ChatScreen(
    state: ChatUiState,
    actions: ChatActions,
    modifier: Modifier = Modifier,
    showSessionsButton: Boolean = false,
    onToggleSessions: (() -> Unit)? = null,
    bottomInset: Dp = 0.dp,
    showStatus: Boolean = true,
) {
    val colors = LocalMiniPiColors.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var statusOpen by remember { mutableStateOf(false) }
    val isAtBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            info.totalItemsCount == 0 ||
                info.visibleItemsInfo.lastOrNull()?.index ?: 0 >= info.totalItemsCount - 2
        }
    }
    val itemCount = state.chatItems().size + if (state.isStreaming) 1 else 0
    LaunchedEffect(itemCount, state.streamingMessage?.content?.length ?: 0) {
        if (isAtBottom && itemCount > 0) {
            listState.animateScrollToItem(itemCount - 1)
        }
    }
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(colors.background)) {
            ChatTopBar(
                isStreaming = state.isStreaming,
                contextTokens = state.contextTokens,
                contextWindow = state.settings.contextWindow,
                totalCostUsd = state.totalCostUsd,
                onNewSession = actions.onNewSession,
                onOpenSettings = actions.onOpenSettings,
                onToggleSessions = onToggleSessions.takeIf { showSessionsButton },
                showStatus = showStatus,
                onOpenStatus = { statusOpen = !statusOpen },
            )
            ChatMessageArea(
                state = state,
                listState = listState,
                itemCount = itemCount,
                isAtBottom = isAtBottom,
                onOpenSettings = actions.onOpenSettings,
                onScrollToBottom = { scope.launch { listState.animateScrollToItem(itemCount - 1) } },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            ChatBottomArea(
                state = state,
                actions = actions,
                bottomInset = bottomInset,
                showStatus = showStatus,
            )
        }
        if (!showStatus && statusOpen) {
            CompactStatusOverlay(
                state = state,
                onDismiss = { statusOpen = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun ChatMessageArea(
    state: ChatUiState,
    listState: LazyListState,
    itemCount: Int,
    isAtBottom: Boolean,
    onOpenSettings: () -> Unit,
    onScrollToBottom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        when {
            !state.initialized -> ChatLoadingState()
            state.messages.isEmpty() && !state.isStreaming -> ChatEmptyState(
                isConfigured = state.isConfigured,
                onOpenSettings = onOpenSettings,
            )
            else -> ChatMessageList(
                state = state,
                listState = listState,
                contentPadding = PaddingValues(vertical = MiniPiSpacing.md),
            )
        }
        if (!isAtBottom && itemCount > 0) {
            ScrollToBottomButton(
                onClick = onScrollToBottom,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(MiniPiSpacing.md),
            )
        }
    }
}

@Composable
private fun ChatBottomArea(
    state: ChatUiState,
    actions: ChatActions,
    bottomInset: Dp,
    showStatus: Boolean,
) {
    var dismissedError by remember { mutableStateOf<ChatError?>(null) }
    val visibleError = state.error?.takeIf { it != dismissedError }
    if (state.error == null) dismissedError = null
    val lastUserInput = remember(state.messages) {
        state.messages.lastOrNull { it.role == MessageRole.USER }?.content
    }
    Column(Modifier.fillMaxWidth()) {
        if (visibleError != null) {
            ChatErrorBanner(
                error = visibleError,
                onDismiss = { dismissedError = visibleError },
                onRetry = lastUserInput?.let { retryText ->
                    {
                        actions.onInputChange(retryText)
                        actions.onSend()
                    }
                },
                modifier = Modifier.padding(horizontal = MiniPiSpacing.md),
            )
        }
        if (!state.isConfigured) {
            ChatConfiguredBanner(
                onOpenSettings = actions.onOpenSettings,
                modifier = Modifier.padding(horizontal = MiniPiSpacing.md, vertical = MiniPiSpacing.xs),
            )
        }
        ChatInputBar(
            input = state.input,
            canSend = state.canSend,
            isStreaming = state.isStreaming,
            isConfigured = state.isConfigured,
            onInputChange = actions.onInputChange,
            onSend = actions.onSend,
            onAbort = actions.onAbort,
            onOpenSettings = actions.onOpenSettings,
        )
        Spacer(Modifier.height(bottomInset))
        if (showStatus) {
            ChatStatusBar(
                contextTokens = state.contextTokens,
                contextWindow = state.settings.contextWindow,
                totalCostUsd = state.totalCostUsd,
                turnCount = state.turnCount,
                model = state.settings.model,
            )
        }
    }
}

@Composable
private fun ChatLoadingState() {
    val colors = LocalMiniPiColors.current
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            color = colors.accent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(MiniPiSizes.spinner),
        )
        Text(
            text = "正在加载…",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = MiniPiSpacing.md),
        )
    }
}

@Composable
private fun ScrollToBottomButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    Box(
        modifier = modifier
            .size(MiniPiSizes.scrollBottomButton)
            .clip(MiniPiShapes.full)
            .background(colors.surface)
            .border(MiniPiSizes.border, colors.accent, MiniPiShapes.full)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(
            imageVector = PiIcons.ArrowDown,
            contentDescription = "回到最新消息",
            tint = colors.accent,
            modifier = Modifier.size(MiniPiSizes.iconMedium),
        )
    }
}
