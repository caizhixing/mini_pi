package com.mini.pi.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.platform.PiPlatform
import com.mini.pi.ui.platform.piPlatform
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun ChatInputBar(
    input: String,
    canSend: Boolean,
    isStreaming: Boolean,
    isConfigured: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onAbort: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    val isDesktop = piPlatform == PiPlatform.DESKTOP
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .drawBehind {
                drawLine(
                    color = colors.border,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = MiniPiSizes.border.toPx(),
                )
            }
            .padding(horizontal = MiniPiSpacing.lg, vertical = MiniPiSpacing.md),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
        ) {
            InputField(
                input = input,
                isStreaming = isStreaming,
                onInputChange = onInputChange,
                onSend = onSend,
                onAbort = onAbort,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.weight(1f),
            )
            SendStopButton(
                canSend = canSend,
                isStreaming = isStreaming,
                isConfigured = isConfigured,
                isDesktop = isDesktop,
                onSend = onSend,
                onAbort = onAbort,
                onOpenSettings = onOpenSettings,
            )
        }
    }
}

@Composable
private fun InputField(
    input: String,
    isStreaming: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onAbort: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = MiniPiShapes.md
    Box(
        modifier
            .heightIn(min = MiniPiSizes.inputFieldHeight, max = MiniPiSizes.inputMaxHeight)
            .clip(shape)
            .background(colors.surfaceMuted)
            .border(
                width = if (focused) 2.dp else MiniPiSizes.border,
                color = if (focused) colors.accent else colors.border,
                shape = shape,
            )
            .padding(horizontal = MiniPiSpacing.md, vertical = MiniPiSpacing.sm),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (input.isEmpty()) {
            Text(
                text = "输入消息，Enter 发送，Shift+Enter 换行",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textDisabled,
            )
        }
        BasicTextField(
            value = input,
            onValueChange = onInputChange,
            textStyle = TextStyle(
                color = colors.textPrimary,
                fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
            ),
            cursorBrush = SolidColor(colors.accent),
            maxLines = 8,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
            modifier = Modifier
                .fillMaxWidth()
                .onPreviewKeyEvent { event ->
                    handleInputKeyEvent(
                        event = event,
                        input = input,
                        isStreaming = isStreaming,
                        onSend = onSend,
                        onAbort = onAbort,
                    )
                },
        )
    }
}

private fun handleInputKeyEvent(
    event: KeyEvent,
    input: String,
    isStreaming: Boolean,
    onSend: () -> Unit,
    onAbort: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    return when {
        event.key == Key.Escape && isStreaming -> {
            onAbort()
            true
        }
        event.key == Key.Enter && !event.isShiftPressed -> {
            if (input.isNotBlank()) onSend()
            true
        }
        else -> false
    }
}

@Composable
private fun SendStopButton(
    canSend: Boolean,
    isStreaming: Boolean,
    isConfigured: Boolean,
    isDesktop: Boolean,
    onSend: () -> Unit,
    onAbort: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = LocalMiniPiColors.current
    val shape = if (isDesktop) MiniPiShapes.md else MiniPiShapes.full
    val size = if (isDesktop) MiniPiSizes.desktopButton else MiniPiSizes.sendButton
    val background = when {
        isStreaming -> colors.error
        !isConfigured -> colors.surfaceMuted
        canSend -> colors.accent
        else -> colors.surfaceMuted
    }
    val contentColor = when {
        isStreaming -> colors.onError
        !isConfigured -> colors.textSecondary
        canSend -> colors.accentInk
        else -> colors.textDisabled
    }
    val icon = if (isStreaming) PiIcons.Stop else PiIcons.Send
    val description = when {
        isStreaming -> "停止生成"
        !isConfigured -> "打开设置"
        else -> "发送"
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(background)
            .clickable {
                when {
                    isStreaming -> onAbort()
                    !isConfigured -> onOpenSettings()
                    canSend -> onSend()
                }
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(MiniPiSizes.iconMedium),
        )
    }
}
