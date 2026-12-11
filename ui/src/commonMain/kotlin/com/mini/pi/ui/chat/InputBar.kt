package com.mini.pi.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.common.colorWithAlpha
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiAlpha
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
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val borderColor = when {
        focused -> colors.accent
        else -> colors.border
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = MiniPiSpacing.lg, vertical = MiniPiSpacing.sm),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
    ) {
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = MiniPiSizes.inputFieldHeight, max = MiniPiSizes.inputMaxHeight)
                .clip(MiniPiShapes.lg)
                .background(colors.surfaceMuted)
                .border(MiniPiSizes.border, borderColor, MiniPiShapes.lg),
        ) {
            BasicTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        if (event.key == Key.Escape && isStreaming) {
                            onAbort()
                            return@onPreviewKeyEvent true
                        }
                        if (event.key == Key.Enter && !event.isShiftPressed) {
                            if (isConfigured) onSend() else onOpenSettings()
                            return@onPreviewKeyEvent true
                        }
                        false
                    },
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                interactionSource = interactionSource,
                decorationBox = { innerTextField ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = MiniPiSpacing.md)
                            .padding(vertical = MiniPiSpacing.sm),
                    ) {
                        if (input.isEmpty()) {
                            Text(
                                text = "输入消息，Enter 发送，Shift+Enter 换行",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textDisabled,
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }
        SendStopButton(
            canSend = canSend,
            isStreaming = isStreaming,
            onSend = onSend,
            onAbort = onAbort,
        )
    }
}

@Composable
private fun SendStopButton(
    canSend: Boolean,
    isStreaming: Boolean,
    onSend: () -> Unit,
    onAbort: () -> Unit,
) {
    val colors = LocalMiniPiColors.current
    val background = when {
        isStreaming -> colors.error
        canSend -> colors.accent
        else -> colors.surfaceMuted
    }
    val contentColor = when {
        isStreaming -> colors.onError
        canSend -> colors.accentInk
        else -> colors.textDisabled
    }
    val description = if (isStreaming) "停止" else "发送"
    val enabled = isStreaming || canSend
    Box(
        modifier = Modifier
            .size(MiniPiSizes.sendButton)
            .clip(MiniPiShapes.full)
            .background(background)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .clickable(enabled = enabled, onClick = { if (isStreaming) onAbort() else onSend() })
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isStreaming) PiIcons.Stop else PiIcons.Send,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(MiniPiSizes.iconLarge),
        )
    }
}
