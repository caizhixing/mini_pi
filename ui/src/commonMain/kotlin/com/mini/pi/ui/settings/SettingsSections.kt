package com.mini.pi.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.mini.pi.shared.domain.ThemeMode
import com.mini.pi.ui.common.PiIconButton
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing
import kotlin.math.roundToInt

@Composable
internal fun SettingsSectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalMiniPiColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MiniPiShapes.lg)
            .background(colors.surface)
            .border(MiniPiSizes.border, colors.border, MiniPiShapes.lg)
            .padding(MiniPiSpacing.md),
        verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.xs),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
        )
        content()
    }
}

@Composable
internal fun SettingsTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    hint: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalMiniPiColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val borderColor = when {
        error != null -> colors.error
        focused -> colors.accent
        else -> colors.border
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.xs)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
        )
        FieldInput(
            value = value,
            onValueChange = onValueChange,
            hint = hint,
            singleLine = singleLine,
            minLines = minLines,
            keyboardType = keyboardType,
            visualTransformation = visualTransformation,
            interactionSource = interactionSource,
            borderColor = borderColor,
            trailing = trailing,
            error = error,
        )
        if (error != null) {
            FieldErrorText(error = error)
        }
    }
}

@Composable
private fun FieldInput(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String?,
    singleLine: Boolean,
    minLines: Int,
    keyboardType: KeyboardType,
    visualTransformation: VisualTransformation,
    interactionSource: MutableInteractionSource,
    borderColor: androidx.compose.ui.graphics.Color,
    trailing: (@Composable () -> Unit)?,
    error: String?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = MiniPiSizes.inputFieldHeight)
            .clip(MiniPiShapes.md)
            .background(colors.surfaceMuted)
            .border(MiniPiSizes.border, borderColor, MiniPiShapes.md)
            .semantics { if (error != null) error(error) }
            .padding(start = MiniPiSpacing.md, end = MiniPiSpacing.xs, top = MiniPiSpacing.xs, bottom = MiniPiSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FieldEditor(
            value = value,
            onValueChange = onValueChange,
            hint = hint,
            singleLine = singleLine,
            minLines = minLines,
            keyboardType = keyboardType,
            visualTransformation = visualTransformation,
            interactionSource = interactionSource,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
private fun FieldErrorText(error: String) {
    val colors = LocalMiniPiColors.current
    Text(
        text = error,
        style = MaterialTheme.typography.labelSmall,
        color = colors.error,
        modifier = Modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            this.error(error)
        },
    )
}

@Composable
private fun FieldEditor(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String?,
    singleLine: Boolean,
    minLines: Int,
    keyboardType: KeyboardType,
    visualTransformation: VisualTransformation,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    Box(modifier) {
        if (value.isEmpty() && hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textDisabled,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            singleLine = singleLine,
            minLines = minLines,
            visualTransformation = visualTransformation,
            interactionSource = interactionSource,
            cursorBrush = SolidColor(colors.accent),
        )
    }
}

@Composable
internal fun SettingsPasswordField(
    value: String,
    visible: Boolean,
    onVisibilityChange: () -> Unit,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsTextField(
        label = "API Key",
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        hint = "sk-…",
        keyboardType = KeyboardType.Password,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailing = {
            PiIconButton(
                icon = if (visible) PiIcons.EyeOff else PiIcons.Eye,
                contentDescription = if (visible) "隐藏 API Key" else "显示 API Key",
                onClick = onVisibilityChange,
            )
        },
    )
}

@Composable
internal fun SettingsSwitchRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = MiniPiSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.accentInk,
                checkedTrackColor = colors.accent,
                checkedBorderColor = colors.accent,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surfaceMuted,
                uncheckedBorderColor = colors.border,
            ),
        )
    }
}

@Composable
internal fun SettingsRatioRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${(value * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = colors.accent,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = SettingsLimits.MIN_COMPACT_RATIO..SettingsLimits.MAX_COMPACT_RATIO,
            steps = 3,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.border,
                activeTickColor = colors.accentMuted,
                inactiveTickColor = colors.border,
            ),
        )
    }
}

@Composable
internal fun SettingsThemeRow(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm)) {
        ThemeMode.entries.forEach { mode ->
            val isSelected = mode == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = MiniPiSizes.touchTarget)
                    .clip(MiniPiShapes.md)
                    .background(if (isSelected) colors.accentMuted else colors.surfaceMuted)
                    .border(
                        width = MiniPiSizes.border,
                        color = if (isSelected) colors.accent else colors.border,
                        shape = MiniPiShapes.md,
                    )
                    .clickable { onSelect(mode) }
                    .semantics {
                        role = Role.RadioButton
                        this.selected = isSelected
                        contentDescription = "主题 ${themeModeLabel(mode)}"
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = themeModeLabel(mode),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) colors.accent else colors.textSecondary,
                )
            }
        }
    }
}

private fun themeModeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.DARK -> "深色"
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.SYSTEM -> "跟随系统"
}
