package com.mini.pi.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun ConfirmationOverlay(
    request: ConfirmationRequest?,
    onResolve: (String, ConfirmationDecision) -> Unit,
) {
    if (request == null) return
    val colors = LocalMiniPiColors.current
    Dialog(
        onDismissRequest = { onResolve(request.id, ConfirmationDecision.DENY) },
        properties = DialogProperties(dismissOnClickOutside = false, dismissOnBackPress = true),
    ) {
        val denyFocus = remember { FocusRequester() }
        LaunchedEffect(request.id) { denyFocus.requestFocus() }
        Column(
            modifier = Modifier
                .widthIn(max = MiniPiSizes.dialogMaxWidth)
                .clip(MiniPiShapes.xl)
                .background(colors.surfaceElevated)
                .border(MiniPiSizes.border, colors.border, MiniPiShapes.xl)
                .padding(MiniPiSpacing.lg)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                        onResolve(request.id, ConfirmationDecision.DENY)
                        true
                    } else {
                        false
                    }
                },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm)) {
                Icon(
                    imageVector = PiIcons.Warning,
                    contentDescription = null,
                    tint = colors.warning,
                    modifier = Modifier.size(MiniPiSizes.iconLarge),
                )
                Text(
                    text = "工具调用需要确认",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
            }
            if (request.reason.isNotBlank()) {
                Text(
                    text = request.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = MiniPiSpacing.sm),
                )
            }
            CommandPreview(command = request.command, modifier = Modifier.padding(top = MiniPiSpacing.md))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = MiniPiSpacing.lg),
                horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PiTextButton(
                    text = "拒绝",
                    onClick = { onResolve(request.id, ConfirmationDecision.DENY) },
                    modifier = Modifier.focusRequester(denyFocus).focusable(),
                )
                Spacer(Modifier.weight(1f))
                PiTextButton(
                    text = "始终允许",
                    onClick = { onResolve(request.id, ConfirmationDecision.ALWAYS) },
                )
                PiPrimaryButton(
                    text = "允许一次",
                    onClick = { onResolve(request.id, ConfirmationDecision.ALLOW) },
                )
            }
        }
    }
}

@Composable
private fun CommandPreview(command: String, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    val lines = remember(command) { command.lines() }
    var expanded by remember(command) { mutableStateOf(lines.size <= MiniPiSizes.commandPreviewLines) }
    val shown = if (expanded) command else lines.take(MiniPiSizes.commandPreviewLines).joinToString("\n")
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = MiniPiSizes.commandPreviewMaxHeight)
                .clip(MiniPiShapes.md)
                .background(colors.surfaceMuted)
                .padding(MiniPiSpacing.sm)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = shown,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = colors.textPrimary,
            )
        }
        if (!expanded) {
            PiTextButton(
                text = "展开全部（${lines.size} 行）",
                onClick = { expanded = true },
                color = colors.accent,
            )
        }
    }
}
