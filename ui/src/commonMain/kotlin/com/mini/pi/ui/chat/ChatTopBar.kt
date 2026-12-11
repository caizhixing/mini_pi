package com.mini.pi.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mini.pi.ui.common.PiIconButton
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiMotion
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun ChatTopBar(
    isStreaming: Boolean,
    contextTokens: Int,
    contextWindow: Int,
    totalCostUsd: Double,
    onNewSession: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleSessions: (() -> Unit)?,
    showStatus: Boolean,
    modifier: Modifier = Modifier,
    onOpenStatus: () -> Unit = {},
) {
    val colors = LocalMiniPiColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPiSizes.appBarHeight)
            .background(colors.surface)
            .padding(horizontal = MiniPiSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onToggleSessions != null) {
            PiIconButton(PiIcons.Sessions, "会话列表", onToggleSessions)
        }
        Row(
            modifier = Modifier.padding(start = if (onToggleSessions == null) MiniPiSpacing.md else MiniPiSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
        ) {
            Text(
                text = "MiniPi",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            StreamingDot(visible = isStreaming)
        }
        Spacer(Modifier.weight(1f))
        if (showStatus) {
            TopBarStatus(contextTokens = contextTokens, contextWindow = contextWindow, totalCostUsd = totalCostUsd)
        } else {
            CompactStatusEntry(
                contextTokens = contextTokens,
                contextWindow = contextWindow,
                totalCostUsd = totalCostUsd,
                onOpen = onOpenStatus,
            )
        }
        PiIconButton(PiIcons.Add, "新建会话", onNewSession)
        PiIconButton(PiIcons.Settings, "设置", onOpenSettings)
    }
    Box(Modifier.fillMaxWidth().height(MiniPiSizes.border).background(colors.border))
}

@Composable
private fun StreamingDot(visible: Boolean) {
    if (!visible) return
    val colors = LocalMiniPiColors.current
    val transition = rememberInfiniteTransition()
    val alpha by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(MiniPiMotion.breathe),
            repeatMode = RepeatMode.Reverse,
        ),
    )
    Box(
        Modifier
            .size(MiniPiSizes.titleDot)
            .clip(MiniPiShapes.full)
            .alpha(alpha)
            .background(colors.accent),
    )
}

@Composable
private fun TopBarStatus(contextTokens: Int, contextWindow: Int, totalCostUsd: Double) {
    val colors = LocalMiniPiColors.current
    val tokensColor = if (contextWindow > 0 && contextTokens * 5 >= contextWindow * 4) {
        colors.warning
    } else {
        colors.textSecondary
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
        modifier = Modifier.padding(horizontal = MiniPiSpacing.xs),
    ) {
        Text(
            text = "${formatTokenCount(contextTokens)}/${formatTokenCount(contextWindow)}",
            style = MaterialTheme.typography.labelMedium,
            color = tokensColor,
        )
        Text(
            text = formatCostUsd(totalCostUsd),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
        )
    }
    Spacer(Modifier.width(MiniPiSpacing.xs))
}

@Composable
private fun CompactStatusEntry(
    contextTokens: Int,
    contextWindow: Int,
    totalCostUsd: Double,
    onOpen: () -> Unit,
) {
    val colors = LocalMiniPiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .heightIn(min = MiniPiSizes.touchTarget)
            .clip(MiniPiShapes.full)
            .background(if (hovered) colors.surfaceMuted else Color.Transparent)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onOpen)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                contentDescription = "查看上下文与成本"
                role = Role.Button
            }
            .padding(horizontal = MiniPiSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "${formatTokenCount(contextTokens)}/${formatTokenCount(contextWindow)} · ${formatCostUsd(totalCostUsd)}",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
        )
    }
}

@Composable
internal fun ChatStatusBar(
    contextTokens: Int,
    contextWindow: Int,
    totalCostUsd: Double,
    turnCount: Int,
    model: String,
    modifier: Modifier = Modifier,
    color: Color = LocalMiniPiColors.current.textSecondary,
) {
    val colors = LocalMiniPiColors.current
    val tokensColor = if (contextWindow > 0 && contextTokens * 5 >= contextWindow * 4) {
        colors.warning
    } else {
        color
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPiSizes.statusBarHeight)
            .padding(horizontal = MiniPiSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
    ) {
        Text(
            text = "${formatTokenCount(contextTokens)}/${formatTokenCount(contextWindow)}",
            style = MaterialTheme.typography.labelMedium,
            color = tokensColor,
        )
        Text(text = "·", style = MaterialTheme.typography.labelMedium, color = color)
        Text(
            text = formatCostUsd(totalCostUsd),
            style = MaterialTheme.typography.labelMedium,
            color = color,
        )
        Text(text = "·", style = MaterialTheme.typography.labelMedium, color = color)
        Text(
            text = "$turnCount turns",
            style = MaterialTheme.typography.labelMedium,
            color = color,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = model,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 200.dp),
        )
    }
}
