package com.mini.pi.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.mini.pi.ui.common.PiIconButton
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.common.colorWithAlpha
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiAlpha
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun ChatErrorBanner(
    error: ChatError,
    onDismiss: () -> Unit,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MiniPiShapes.md)
            .background(colorWithAlpha(colors.error, MiniPiAlpha.errorBanner))
            .border(MiniPiSizes.border, colors.error, MiniPiShapes.md)
            .padding(start = MiniPiSpacing.md, end = MiniPiSpacing.xs, top = MiniPiSpacing.xs, bottom = MiniPiSpacing.xs)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
    ) {
        Column(Modifier.weight(1f).padding(vertical = MiniPiSpacing.xs)) {
            val label = error.label.trim()
            if (label.isNotEmpty()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.error,
                )
            }
            Text(
                text = error.message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
        if (onRetry != null) {
            PiIconButton(PiIcons.Refresh, "重试", onRetry)
        }
        PiIconButton(PiIcons.Close, "关闭错误提示", onDismiss)
    }
}
