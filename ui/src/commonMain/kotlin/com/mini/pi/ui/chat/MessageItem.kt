package com.mini.pi.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.mini.pi.core.ChatMessage
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.common.PiPill
import com.mini.pi.ui.platform.PiPlatform
import com.mini.pi.ui.platform.formatTimestamp
import com.mini.pi.ui.platform.piPlatform
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiMotion
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun UserMessageBubble(message: ChatMessage, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Box(
            Modifier.fillMaxWidth(MiniPiSizes.messageBubbleFraction),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                Modifier
                    .widthIn(max = MiniPiSizes.messageBubbleMaxWidth)
                    .clip(MiniPiShapes.lg)
                    .background(if (colors.isDark) colors.surfaceElevated else colors.surfaceMuted)
                    .padding(horizontal = MiniPiSpacing.lg, vertical = MiniPiSpacing.md),
            ) {
                SelectionContainer {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AssistantMessageRow(message: ChatMessage, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val metaAlwaysVisible = piPlatform != PiPlatform.DESKTOP
    Column(modifier.fillMaxWidth().hoverable(interactionSource)) {
        AssistantMessageContent(message.content)
        if (message.content.isNotBlank()) {
            MessageMetaRow(
                createdAt = message.createdAt,
                textToCopy = message.content,
                visible = metaAlwaysVisible || hovered,
            )
        }
    }
}

@Composable
internal fun StreamingMessageRow(content: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.xs)) {
        if (content.isNotBlank()) {
            AssistantMessageContent(content)
        }
        StreamingCursor()
    }
}

@Composable
private fun StreamingCursor() {
    val colors = LocalMiniPiColors.current
    val transition = rememberInfiniteTransition()
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(MiniPiMotion.cursorBlink),
            repeatMode = RepeatMode.Reverse,
        ),
    )
    Box(
        Modifier
            .width(MiniPiSizes.streamingCursorWidth)
            .height(MiniPiSizes.streamingCursorHeight)
            .alpha(alpha)
            .background(colors.accent),
    )
}

@Composable
internal fun SystemMessagePill(message: ChatMessage, modifier: Modifier = Modifier) {
    val isCompaction = message.content.startsWith(COMPACTION_PREFIX)
    if (isCompaction) {
        CompactionPill(message, modifier)
    } else {
        SystemPromptPill(message, modifier)
    }
}

@Composable
private fun CompactionPill(message: ChatMessage, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    val summary = remember(message.content) {
        message.content.removePrefix(COMPACTION_PREFIX).trim()
    }
    var expanded by remember(message.content) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clickable { expanded = !expanded }) {
            PiPill(text = "上下文已压缩")
        }
        if (expanded) {
            Box(
                Modifier
                    .padding(top = MiniPiSpacing.xs)
                    .clip(MiniPiShapes.md)
                    .background(colors.surfaceMuted)
                    .padding(MiniPiSpacing.md),
            ) {
                Text(
                    text = summary.ifBlank { "暂无摘要" },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun SystemPromptPill(message: ChatMessage, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    var expanded by remember(message.content) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clickable { expanded = !expanded }) {
            PiPill(text = "系统提示词")
        }
        if (expanded) {
            Box(
                Modifier
                    .padding(top = MiniPiSpacing.xs)
                    .clip(MiniPiShapes.md)
                    .background(colors.surfaceMuted)
                    .padding(MiniPiSpacing.md),
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
internal fun MessageMetaRow(createdAt: Long, textToCopy: String, visible: Boolean) {
    if (!visible) return
    val colors = LocalMiniPiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.xs),
        modifier = Modifier.padding(top = MiniPiSpacing.xs),
    ) {
        Text(
            text = formatTimestamp(createdAt),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
        CopyIcon(textToCopy = textToCopy)
    }
}

@Composable
private fun CopyIcon(textToCopy: String) {
    val colors = LocalMiniPiColors.current
    val clipboard = LocalClipboardManager.current
    Box(
        Modifier
            .size(MiniPiSizes.codeCopyButton)
            .clip(MiniPiShapes.sm)
            .clickable { clipboard.setText(AnnotatedString(textToCopy)) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = PiIcons.Copy,
            contentDescription = "复制消息",
            tint = colors.textSecondary,
            modifier = Modifier.size(MiniPiSizes.iconSmall),
        )
    }
}

internal const val COMPACTION_PREFIX = "[compaction summary]"
