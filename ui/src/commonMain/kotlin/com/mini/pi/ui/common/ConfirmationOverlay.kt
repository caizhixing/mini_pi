package com.mini.pi.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.remember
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
import androidx.compose.ui.input.pointer.pointerInput
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.ui.platform.PlatformBackHandler
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing
import com.mini.pi.ui.theme.MiniPiTypography

@Composable
internal fun ConfirmationOverlay(
    request: ConfirmationRequest?,
    onResolve: (String, ConfirmationDecision) -> Unit,
) {
    if (request == null) return
    PlatformBackHandler(enabled = true) {}
    val colors = LocalMiniPiColors.current
    Box(Modifier.fillMaxSize().background(colors.scrim)) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { } },
        )
        ConfirmationDialog(
            request = request,
            onResolve = onResolve,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = MiniPiSpacing.lg)
                .widthIn(max = MiniPiSizes.dialogMaxWidth),
        )
    }
}

@Composable
private fun ConfirmationDialog(
    request: ConfirmationRequest,
    onResolve: (String, ConfirmationDecision) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    val denyFocus = remember { FocusRequester() }
    LaunchedEffect(request.id) { denyFocus.requestFocus() }
    Column(
        modifier = modifier
            .clip(MiniPiShapes.xl)
            .background(colors.surfaceElevated)
            .border(MiniPiSizes.border, colors.border, MiniPiShapes.xl)
            .padding(MiniPiSpacing.xl)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    onResolve(request.id, ConfirmationDecision.DENY)
                    true
                } else {
                    false
                }
            },
    ) {
        ConfirmationHeading(reason = request.reason)
        CommandPreview(
            command = request.command,
            modifier = Modifier.padding(top = MiniPiSpacing.md),
        )
        ConfirmationActions(
            denyFocus = denyFocus,
            onDeny = { onResolve(request.id, ConfirmationDecision.DENY) },
            onAlways = { onResolve(request.id, ConfirmationDecision.ALWAYS) },
            onAllow = { onResolve(request.id, ConfirmationDecision.ALLOW) },
        )
    }
}

@Composable
private fun ConfirmationHeading(reason: String) {
    val colors = LocalMiniPiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
    ) {
        Icon(
            imageVector = PiIcons.Warning,
            contentDescription = null,
            tint = colors.warning,
            modifier = Modifier.size(MiniPiSizes.iconLarge),
        )
        Text(
            text = "工具调用需要确认",
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
    }
    if (reason.isNotBlank()) {
        Text(
            text = reason,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = MiniPiSpacing.sm),
        )
    }
}

@Composable
private fun ConfirmationActions(
    denyFocus: FocusRequester,
    onDeny: () -> Unit,
    onAlways: () -> Unit,
    onAllow: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = MiniPiSpacing.xl),
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PiTextButton(
            text = "拒绝",
            onClick = onDeny,
            modifier = Modifier.focusRequester(denyFocus).focusable(),
        )
        Spacer(Modifier.weight(1f))
        PiTextButton(text = "始终允许", onClick = onAlways)
        PiPrimaryButton(text = "允许一次", onClick = onAllow)
    }
}

@Composable
private fun CommandPreview(command: String, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = MiniPiSizes.commandPreviewMaxHeight)
            .clip(MiniPiShapes.sm)
            .background(colors.surfaceMuted)
            .verticalScroll(rememberScrollState())
            .padding(MiniPiSpacing.sm),
    ) {
        Text(
            text = command,
            style = MiniPiTypography.codeSmall(),
            color = colors.textPrimary,
        )
    }
}
