package com.mini.pi.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.mini.pi.core.SessionSummary
import com.mini.pi.ui.platform.formatSessionTime
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiColorTokens
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

internal data class SessionRowVisual(
    val background: Color,
    val showSelectionBar: Boolean,
)

internal fun sessionRowVisual(
    selected: Boolean,
    hovered: Boolean,
    colors: MiniPiColorTokens,
): SessionRowVisual {
    val background = when {
        selected -> colors.accentMuted
        hovered -> colors.surfaceMuted
        else -> colors.surface
    }
    return SessionRowVisual(background = background, showSelectionBar = selected)
}

@Composable
internal fun SessionRow(
    session: SessionSummary,
    selected: Boolean,
    onClick: () -> Unit,
    nowMillis: Long,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val title = session.title.ifBlank { "未命名会话" }
    val visual = sessionRowVisual(selected = selected, hovered = hovered, colors = colors)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPiSizes.sessionRowHeight)
            .background(visual.background)
            .then(if (focused) Modifier.border(MiniPiSizes.border, colors.accent) else Modifier)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                contentDescription = "打开会话 $title"
                role = Role.Button
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(MiniPiSizes.toolIndicator)
                .fillMaxHeight()
                .background(if (visual.showSelectionBar) colors.accent else Color.Transparent),
        )
        Column(
            Modifier
                .weight(1f)
                .padding(start = MiniPiSpacing.md),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${session.messageCount} 条消息",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = formatSessionTime(session.createdAt, nowMillis),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.width(MiniPiSizes.sessionTimeWidth).padding(end = MiniPiSpacing.md),
        )
    }
}
