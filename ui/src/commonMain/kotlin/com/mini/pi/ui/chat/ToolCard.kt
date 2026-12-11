package com.mini.pi.ui.chat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.mini.pi.ui.common.PiIconButton
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.common.PiTextButton
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiMotion
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun ToolCard(item: ChatListItem.Tool, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    val indicatorColor = when {
        item.isPending -> colors.info
        item.isError -> colors.error
        else -> colors.accent
    }
    var expanded by remember(item.toolCallId) { mutableStateOf(item.isError) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(MiniPiShapes.md)
            .background(colors.surface)
            .border(MiniPiSizes.border, colors.border, MiniPiShapes.md),
    ) {
        Box(
            Modifier
                .width(MiniPiSizes.toolIndicator)
                .fillMaxHeight()
                .background(indicatorColor),
        )
        Column(Modifier.weight(1f)) {
            ToolHeader(item = item, expanded = expanded, onToggle = { expanded = !expanded })
            Box(Modifier.fillMaxWidth().height(MiniPiSizes.border).background(colors.border))
            ToolBody(item = item, expanded = expanded, onToggle = { expanded = !expanded })
        }
    }
}

@Composable
private fun ToolHeader(item: ChatListItem.Tool, expanded: Boolean, onToggle: () -> Unit) {
    val colors = LocalMiniPiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val icon = when {
        item.isPending -> PiIcons.Refresh
        item.isError -> PiIcons.Warning
        else -> PiIcons.Check
    }
    val iconColor = when {
        item.isPending -> colors.info
        item.isError -> colors.error
        else -> colors.accent
    }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        animationSpec = tween(MiniPiMotion.fast),
        label = "toolChevron",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MiniPiSizes.touchTarget)
            .then(if (hovered) Modifier.background(colors.surfaceMuted) else Modifier)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onToggle)
            .padding(horizontal = MiniPiSpacing.md, vertical = MiniPiSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = toolStatusLabel(item.isPending, item.isError),
            tint = iconColor,
            modifier = Modifier.size(MiniPiSizes.iconSmall),
        )
        Text(
            text = item.toolName,
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
        )
        ToolArgumentsSummary(summary = item.summary)
        Spacer(Modifier.weight(1f))
        Icon(
            imageVector = PiIcons.ChevronDown,
            contentDescription = if (expanded) "收起工具详情" else "展开工具详情",
            tint = colors.textSecondary,
            modifier = Modifier.size(MiniPiSizes.iconSmall).rotate(rotation),
        )
    }
}

@Composable
private fun RowScope.ToolArgumentsSummary(summary: String) {
    val colors = LocalMiniPiColors.current
    if (summary.isNotBlank()) {
        Text(
            text = summary,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    } else {
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ToolBody(item: ChatListItem.Tool, expanded: Boolean, onToggle: () -> Unit) {
    val colors = LocalMiniPiColors.current
    val output = item.output
    if (output == null) {
        Text(
            text = if (item.isPending) "执行中…" else "（无输出）",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = MiniPiSpacing.md, vertical = MiniPiSpacing.sm),
        )
        return
    }
    val lines = remember(output) { output.lines() }
    val previewLines = if (item.isError) MiniPiSizes.toolErrorPreviewLines else MiniPiSizes.toolCollapsedLines
    val visibleText = if (expanded) output else lines.take(previewLines).joinToString("\n")
    val clipboard = LocalClipboardManager.current
    Column(
        Modifier.padding(horizontal = MiniPiSpacing.md, vertical = MiniPiSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (item.isError) "错误" else "结果",
                style = MaterialTheme.typography.labelMedium,
                color = if (item.isError) colors.error else colors.textSecondary,
            )
            Spacer(Modifier.weight(1f))
            PiIconButton(
                icon = PiIcons.Copy,
                contentDescription = "复制工具输出",
                onClick = { clipboard.setText(AnnotatedString(output)) },
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = MiniPiSizes.toolOutputMaxHeight)
                .clip(MiniPiShapes.sm)
                .background(colors.surfaceMuted)
                .verticalScroll(rememberScrollState())
                .padding(MiniPiSpacing.sm),
        ) {
            Text(
                text = visibleText.ifBlank { "（无输出）" },
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = if (item.isError) colors.error else colors.textPrimary,
            )
        }
        if (!expanded && lines.size > previewLines) {
            PiTextButton(
                text = "展开全部（${lines.size} 行）",
                onClick = onToggle,
                color = colors.accent,
            )
        }
    }
}
