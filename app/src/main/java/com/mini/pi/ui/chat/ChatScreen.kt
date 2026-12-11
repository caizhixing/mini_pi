package com.mini.pi.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.ui.common.ConfirmationDialog
import com.mini.pi.ui.session.SessionListSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    uiState: ChatUiState,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onAbort: () -> Unit,
    onNewSession: () -> Unit,
    onOpenSession: (String) -> Unit,
    onRefreshSessions: () -> Unit,
    onOpenSettings: () -> Unit,
    onResolveConfirmation: (ConfirmationDecision) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showSessions by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        topBar = {
            ChatTopBar(
                onNewSession = onNewSession,
                onOpenSessions = {
                    onRefreshSessions()
                    showSessions = true
                },
                onOpenSettings = onOpenSettings,
            )
        },
        bottomBar = {
            ChatInputBar(
                input = uiState.input,
                isStreaming = uiState.isStreaming,
                canSend = uiState.canSend,
                onInputChange = onInputChange,
                onSend = onSend,
                onAbort = onAbort,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            if (!uiState.isConfigured) {
                ConfigBanner(onOpenSettings = onOpenSettings)
            }
            uiState.error?.let { error -> ErrorBanner(error) }
            ChatMessageList(uiState = uiState, modifier = Modifier.weight(1f).fillMaxWidth())
        }
    }
    if (showSessions) {
        SessionListSheet(
            sessions = uiState.sessions,
            onDismiss = { showSessions = false },
            onSelect = { sessionId ->
                showSessions = false
                onOpenSession(sessionId)
            },
        )
    }
    uiState.currentConfirmation?.let { request ->
        ConfirmationDialog(request = request, onDecision = onResolveConfirmation)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatTopBar(
    onNewSession: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    TopAppBar(
        title = { Text("Mini Pi") },
        navigationIcon = {
            IconButton(onClick = onNewSession) {
                Icon(Icons.Filled.Add, contentDescription = "新建会话")
            }
        },
        actions = {
            IconButton(onClick = onOpenSessions) {
                Icon(Icons.Outlined.History, contentDescription = "会话列表")
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "设置")
            }
        },
    )
}

@Composable
private fun ChatInputBar(
    input: String,
    isStreaming: Boolean,
    canSend: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onAbort: () -> Unit,
) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("输入消息…") },
                maxLines = 5,
                shape = RoundedCornerShape(24.dp),
            )
            Spacer(Modifier.width(8.dp))
            if (isStreaming) {
                FilledIconButton(onClick = onAbort, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Stop, contentDescription = "停止")
                }
            } else {
                FilledIconButton(onClick = onSend, enabled = canSend, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送")
                }
            }
        }
    }
}

@Composable
private fun ChatMessageList(uiState: ChatUiState, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    val items = remember(uiState.messages, uiState.pendingToolCalls, uiState.liveTools) {
        uiState.chatItems()
    }
    val streamingMessage = uiState.streamingMessage
    val totalCount = items.size + if (streamingMessage != null) 1 else 0
    LaunchedEffect(totalCount, streamingMessage?.content?.length) {
        if (totalCount > 0) {
            listState.animateScrollToItem(totalCount - 1)
        }
    }
    if (totalCount == 0) {
        EmptyState(isConfigured = uiState.isConfigured, modifier = modifier)
        return
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(items) { item ->
            when (item) {
                is ChatListItem.Bubble -> MessageBubble(item.message)
                is ChatListItem.Tool -> ToolCallRow(item)
            }
        }
        if (streamingMessage != null) {
            item { StreamingBubble(streamingMessage) }
        }
    }
}
