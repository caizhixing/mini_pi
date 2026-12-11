package com.mini.pi.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiAlpha
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun PiIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = LocalMiniPiColors.current.textSecondary,
) {
    val colors = LocalMiniPiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val background = when {
        !enabled -> Color.Transparent
        hovered -> colors.surfaceMuted
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .size(MiniPiSizes.touchTarget)
            .clip(MiniPiShapes.full)
            .background(background)
            .then(
                if (focused) {
                    Modifier.border(MiniPiSizes.border, colors.accent, MiniPiShapes.full)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) tint else colors.textDisabled,
            modifier = Modifier.size(MiniPiSizes.iconMedium),
        )
    }
}

@Composable
internal fun PiTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = LocalMiniPiColors.current.textSecondary,
) {
    val colors = LocalMiniPiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = MiniPiSizes.desktopButton)
            .clip(MiniPiShapes.md)
            .background(if (hovered && enabled) colors.surfaceMuted else Color.Transparent)
            .then(
                if (focused) {
                    Modifier.border(MiniPiSizes.border, colors.accent, MiniPiShapes.md)
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = MiniPiSpacing.md, vertical = MiniPiSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
            color = if (enabled) color else colors.textDisabled,
        )
    }
}

@Composable
internal fun PiPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val colors = LocalMiniPiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = MiniPiSizes.newSessionButtonHeight)
            .clip(MiniPiShapes.md)
            .background(if (enabled) colors.accent else colors.surfaceMuted)
            .then(
                if (focused) {
                    Modifier.border(MiniPiSizes.border, colors.borderStrong, MiniPiShapes.md)
                } else {
                    Modifier
                },
            )
            .alpha(if (pressed) MiniPiAlpha.pressed else 1f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = MiniPiSpacing.lg, vertical = MiniPiSpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (enabled) colors.accentInk else colors.textDisabled,
                    modifier = Modifier.size(MiniPiSizes.iconSmall),
                )
            }
            Text(
                text = text,
                style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                color = if (enabled) colors.accentInk else colors.textDisabled,
            )
        }
    }
}

@Composable
internal fun PiPill(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalMiniPiColors.current.textSecondary,
    background: Color = LocalMiniPiColors.current.surfaceMuted,
    shape: RoundedCornerShape = MiniPiShapes.full,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(background)
            .padding(horizontal = MiniPiSpacing.md, vertical = MiniPiSpacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
            color = color,
            modifier = Modifier.widthIn(max = MiniPiSizes.readingMaxWidth),
        )
    }
}
