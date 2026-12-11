package com.mini.pi.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mini.pi.core.SessionSummary
import com.mini.pi.ui.platform.formatTimestamp
import com.mini.pi.ui.common.PiIconButton
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.common.PiTextButton
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun SessionListPanel(
    sessions: List<SessionSummary>,
    selectedSessionId: String?,
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onNewSession: () -> Unit,
    onOpenSession: (SessionSummary) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (collapsed) {
        SessionRail(
            sessions = sessions,
            selectedSessionId = selectedSessionId,
            onToggleCollapse = onToggleCollapse,
            onNewSession = onNewSession,
            onOpenSession = onOpenSession,
            onRefresh = onRefresh,
            modifier = modifier,
        )
    } else {
        SessionExpanded(
            sessions = sessions,
            selectedSessionId = selectedSessionId,
            onToggleCollapse = onToggleCollapse,
            onNewSession = onNewSession,
            onOpenSession = onOpenSession,
            onRefresh = onRefresh,
            modifier = modifier,
        )
    }
}

@Composable
private fun SessionExpanded(
    sessions: List<SessionSummary>,
    selectedSessionId: String?,
    onToggleCollapse: () -> Unit,
    onNewSession: () -> Unit,
    onOpenSession: (SessionSummary) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    Column(
        modifier = modifier
            .width(MiniPiSizes.sidebarWidth)
            .fillMaxHeight()
            .background(colors.surface)
            .drawBehind {
                val stroke = MiniPiSizes.border.toPx()
                drawLine(
                    color = colors.border,
                    start = Offset(size.width - stroke / 2f, 0f),
                    end = Offset(size.width - stroke / 2f, size.height),
                    strokeWidth = stroke,
                )
            },
    ) {
        Row(
            Modifier.fillMaxWidth().height(MiniPiSizes.appBarHeight).padding(start = MiniPiSpacing.lg, end = MiniPiSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "会话",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Spacer(Modifier.weight(1f))
            PiIconButton(PiIcons.ChevronLeft, "收起会话列表", onToggleCollapse)
        }
        NewSessionButton(onClick = onNewSession, modifier = Modifier.padding(horizontal = MiniPiSpacing.md))
        Box(Modifier.weight(1f)) {
            if (sessions.isEmpty()) {
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "还没有会话",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(top = MiniPiSpacing.sm)) {
                    items(sessions, key = { it.id }) { session ->
                        SessionRow(
                            session = session,
                            selected = session.id == selectedSessionId,
                            onClick = { onOpenSession(session) },
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().height(MiniPiSizes.newSessionButtonHeight).padding(horizontal = MiniPiSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "共 ${sessions.size} 个会话",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
            )
            Spacer(Modifier.weight(1f))
            PiTextButton(text = "刷新", onClick = onRefresh)
        }
    }
}

@Composable
private fun NewSessionButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPiSizes.newSessionButtonHeight)
            .clip(MiniPiShapes.md)
            .background(if (hovered) colors.surfaceMuted else colors.surface)
            .border(MiniPiSizes.border, colors.accent, MiniPiShapes.md)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                contentDescription = "新建会话"
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "新建会话",
            style = MaterialTheme.typography.labelLarge,
            color = colors.accent,
        )
    }
}

@Composable
private fun SessionRow(session: SessionSummary, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalMiniPiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val title = session.title.ifBlank { "未命名会话" }
    val background = when {
        selected -> colors.accentMuted
        hovered -> colors.surfaceMuted
        else -> colors.surface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(MiniPiSizes.sessionRowHeight)
            .background(background)
            .then(if (focused) Modifier.border(MiniPiSizes.border, colors.accent) else Modifier)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                contentDescription = "打开会话 $title"
                role = Role.Button
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(MiniPiSizes.toolIndicator).fillMaxHeight().background(if (selected) colors.accent else colors.surface))
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = MiniPiSpacing.md),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${session.messageCount} 条消息",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
            )
        }
        Text(
            text = formatTimestamp(session.createdAt),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            modifier = Modifier.padding(end = MiniPiSpacing.md).width(MiniPiSizes.sessionTimeWidth),
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SessionRail(
    sessions: List<SessionSummary>,
    selectedSessionId: String?,
    onToggleCollapse: () -> Unit,
    onNewSession: () -> Unit,
    onOpenSession: (SessionSummary) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    Column(
        modifier = modifier
            .width(MiniPiSizes.sidebarCollapsedWidth)
            .fillMaxHeight()
            .background(colors.surface)
            .drawBehind {
                val stroke = MiniPiSizes.border.toPx()
                drawLine(
                    color = colors.border,
                    start = Offset(size.width - stroke / 2f, 0f),
                    end = Offset(size.width - stroke / 2f, size.height),
                    strokeWidth = stroke,
                )
            }
            .padding(vertical = MiniPiSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.xs),
    ) {
        PiIconButton(PiIcons.ChevronRight, "展开会话列表", onToggleCollapse)
        PiIconButton(PiIcons.Add, "新建会话", onNewSession)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.xs),
        ) {
            items(sessions, key = { it.id }) { session ->
                Box(
                    modifier = Modifier
                        .size(MiniPiSizes.sessionRowHeight)
                        .clip(MiniPiShapes.full)
                        .background(if (session.id == selectedSessionId) colors.accentMuted else colors.surface)
                        .clickable { onOpenSession(session) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = session.title.firstOrNull()?.uppercase() ?: "·",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (session.id == selectedSessionId) colors.accent else colors.textSecondary,
                    )
                }
            }
        }
        PiIconButton(PiIcons.Refresh, "刷新会话列表", onRefresh)
    }
}
