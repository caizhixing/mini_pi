package com.mini.pi.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun CompactStatusOverlay(
    state: ChatUiState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.pointerInput(onDismiss) {
            detectTapGestures { onDismiss() }
        },
    ) {
        CompactStatusPanel(state = state, modifier = Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun CompactStatusPanel(state: ChatUiState, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    val tokensColor = if (state.settings.contextWindow > 0 && state.contextTokens * 5 >= state.settings.contextWindow * 4) {
        colors.warning
    } else {
        colors.textPrimary
    }
    Column(
        modifier = modifier
            .padding(top = MiniPiSizes.appBarHeight, end = MiniPiSpacing.md)
            .width(260.dp)
            .clip(MiniPiShapes.md)
            .background(colors.surfaceElevated)
            .border(MiniPiSizes.border, colors.border, MiniPiShapes.md)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(MiniPiSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
    ) {
        CompactStatusRow(
            label = "上下文",
            value = "${formatTokenCount(state.contextTokens)} / ${formatTokenCount(state.settings.contextWindow)}",
            valueColor = tokensColor,
        )
        CompactStatusRow(label = "成本", value = formatCostUsd(state.totalCostUsd))
        CompactStatusRow(label = "轮次", value = "${state.turnCount} turns")
        CompactStatusRow(label = "模型", value = state.settings.model, maxLines = 1)
    }
}

@Composable
private fun CompactStatusRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = LocalMiniPiColors.current.textPrimary,
    maxLines: Int = 1,
) {
    val colors = LocalMiniPiColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(MiniPiSpacing.sm))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = valueColor,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
