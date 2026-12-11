package com.mini.pi.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mini.pi.core.MessageRole
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun ChatMessageList(
    state: ChatUiState,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val colors = LocalMiniPiColors.current
    val items = state.chatItems()
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.md),
    ) {
        itemsIndexed(
            items = items,
            key = { index, item ->
                when (item) {
                    is ChatListItem.Tool -> "tool-${item.toolCallId}"
                    is ChatListItem.Bubble -> "message-$index"
                }
            },
        ) { _, item ->
            when (item) {
                is ChatListItem.Bubble -> ChatBubbleRow(
                    item = item,
                    modifier = Modifier.padding(horizontal = MiniPiSpacing.md),
                )
                is ChatListItem.Tool -> ToolCard(item = item)
            }
        }
        if (state.isStreaming) {
            item(key = "streaming") {
                StreamingMessageRow(
                    content = state.streamingMessage?.content.orEmpty(),
                    modifier = Modifier.padding(horizontal = MiniPiSpacing.md),
                )
            }
        } else if (items.isEmpty()) {
            item(key = "empty-hint") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "开始新的对话",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleRow(item: ChatListItem.Bubble, modifier: Modifier = Modifier) {
    when (item.message.role) {
        MessageRole.USER -> UserMessageBubble(message = item.message, modifier = modifier)
        MessageRole.ASSISTANT -> AssistantMessageRow(message = item.message, modifier = modifier)
        MessageRole.SYSTEM -> SystemMessagePill(message = item.message, modifier = modifier)
        MessageRole.TOOL -> ToolCard(
            item = ChatListItem.Tool(
                toolCallId = item.message.toolCallId.orEmpty(),
                toolName = item.message.toolName.orEmpty(),
                summary = "",
                output = item.message.content,
                isError = item.message.isError,
                isPending = false,
            ),
            modifier = modifier,
        )
    }
}
