package com.mini.pi.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.mini.pi.ui.common.PiIconButton
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.common.PiTextButton
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun ToolCard(item: ChatListItem.Tool, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    val statusColor = when {
        item.isPending -> colors.accent
        item.isError -> colors.error
        else -> colors.borderStrong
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
                .background(statusColor),
        )
        Column(Modifier.weight(1f)) {
            ToolHeader(item = item, expanded = expanded, onToggle = { expanded = !expanded })
            if (expanded) {
                Box(Modifier.fillMaxWidth().height(MiniPiSizes.border).background(colors.border))
                ToolBody(item = item)
            }
        }
    }
}

@Composable
private fun ToolHeader(item: ChatListItem.Tool, expanded: Boolean, onToggle: () -> Unit) {
    val colors = LocalMiniPiColors.current
    val icon = when {
        item.isPending -> PiIcons.Refresh
        item.isError -> PiIcons.Warning
        else -> PiIcons.Check
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = MiniPiSpacing.md, vertical = MiniPiSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = toolStatusLabel(item.isPending, item.isError),
            tint = if (item.isPending) colors.accent else if (item.isError) colors.error else colors.textSecondary,
            modifier = Modifier.size(MiniPiSizes.iconSmall),
        )
        Text(
            text = item.toolName,
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary,
        )
        if (item.summary.isNotBlank()) {
            Text(
                text = item.summary,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        Icon(
            imageVector = if (expanded) PiIcons.ChevronDown else PiIcons.ChevronRight,
            contentDescription = if (expanded) "收起工具详情" else "展开工具详情",
            tint = colors.textSecondary,
            modifier = Modifier.size(MiniPiSizes.iconSmall),
        )
    }
}

@Composable
private fun ToolBody(item: ChatListItem.Tool) {
    val colors = LocalMiniPiColors.current
    var showFullOutput by remember(item.toolCallId) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    Column(
        Modifier.padding(horizontal = MiniPiSpacing.md, vertical = MiniPiSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.xs),
    ) {
        if (item.output != null) {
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
                    onClick = { clipboard.setText(AnnotatedString(item.output)) },
                )
            }
            val lines = remember(item.output) { item.output.lines() }
            val outputText = if (showFullOutput) {
                item.output
            } else {
                lines.take(MiniPiSizes.toolOutputLines).joinToString("\n")
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = MiniPiSizes.toolOutputMaxHeight)
                    .clip(MiniPiShapes.sm)
                    .background(colors.surfaceMuted)
                    .padding(MiniPiSpacing.sm),
            ) {
                Text(
                    text = outputText.ifBlank { "（无输出）" },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = if (item.isError) colors.error else colors.textPrimary,
                )
            }
            if (lines.size > MiniPiSizes.toolOutputLines && !showFullOutput) {
                PiTextButton(
                    text = "显示全部（${lines.size} 行）",
                    onClick = { showFullOutput = true },
                    color = colors.accent,
                )
            }
        }
    }
}
