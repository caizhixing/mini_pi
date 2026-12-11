package com.mini.pi.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.ui.LocalCapabilityCenterOpener
import com.mini.pi.ui.common.PiIconButton
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.common.PiPill
import com.mini.pi.ui.common.PiPrimaryButton
import com.mini.pi.ui.common.PiTextButton
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing
import kotlinx.coroutines.delay

@Composable
internal fun SettingsScreen(
    settings: AppSettings,
    onSave: (AppSettings, () -> Unit) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    contentMaxWidth: Dp = MiniPiSizes.settingsMaxWidth,
) {
    val colors = LocalMiniPiColors.current
    val openCapabilityCenter = LocalCapabilityCenterOpener.current
    var draft by remember(settings) { mutableStateOf(SettingsDraft.from(settings)) }
    var saved by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var apiKeyVisible by remember { mutableStateOf(false) }
    val errors = draft.errors
    LaunchedEffect(saved) {
        if (saved) {
            delay(700)
            onBack()
        }
    }
    Column(modifier.fillMaxSize().background(colors.background)) {
        SettingsTopBar(saved = saved, onBack = onBack)
        SettingsContent(
            draft = draft,
            errors = errors,
            apiKeyVisible = apiKeyVisible,
            contentMaxWidth = contentMaxWidth,
            onApiKeyVisibilityChange = { apiKeyVisible = !apiKeyVisible },
            onDraftChange = { draft = it },
            onOpenCapabilityCenter = openCapabilityCenter,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        SettingsSaveBar(
            saving = saving,
            errorCount = errors.size,
            onCancel = onBack,
            onSave = save@{
                val target = draft.toSettings() ?: return@save
                saving = true
                onSave(target) {
                    saving = false
                    saved = true
                }
            },
        )
    }
}

@Composable
private fun SettingsContent(
    draft: SettingsDraft,
    errors: Map<SettingsField, String>,
    apiKeyVisible: Boolean,
    contentMaxWidth: Dp,
    onApiKeyVisibilityChange: () -> Unit,
    onDraftChange: (SettingsDraft) -> Unit,
    onOpenCapabilityCenter: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = contentMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = MiniPiSpacing.lg, vertical = MiniPiSpacing.md),
            verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.md),
        ) {
            if (onOpenCapabilityCenter != null) {
                CapabilityCenterSection(onOpen = onOpenCapabilityCenter)
            }
            ConnectionSection(
                draft = draft,
                apiKeyVisible = apiKeyVisible,
                errors = errors,
                onApiKeyVisibilityChange = onApiKeyVisibilityChange,
                onDraftChange = onDraftChange,
            )
            ContextSection(draft = draft, errors = errors, onDraftChange = onDraftChange)
            RequestSection(draft = draft, errors = errors, onDraftChange = onDraftChange)
            ExtraInstructionsSection(draft = draft, errors = errors, onDraftChange = onDraftChange)
            SafetySection(draft = draft, onDraftChange = onDraftChange)
            AppearanceSection(draft = draft, onDraftChange = onDraftChange)
        }
    }
}

@Composable
private fun CapabilityCenterSection(onOpen: () -> Unit) {
    val colors = LocalMiniPiColors.current
    SettingsSectionCard(title = "设备能力") {
        Text(
            text = "查看通知、无障碍等 10 项能力的授权与生效状态，并前往系统设置开启。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        PiTextButton(text = "打开能力中心", onClick = onOpen)
    }
}

@Composable
private fun SettingsTopBar(saved: Boolean, onBack: () -> Unit) {
    val colors = LocalMiniPiColors.current
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .height(MiniPiSizes.appBarHeight)
                .padding(horizontal = MiniPiSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PiIconButton(PiIcons.Back, "返回", onBack)
            Text(
                text = "设置",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(start = MiniPiSpacing.xs),
            )
            Spacer(Modifier.weight(1f))
            if (saved) {
                PiPill(text = "已保存，下一轮对话生效", color = colors.accent)
            }
        }
        Box(Modifier.fillMaxWidth().height(MiniPiSizes.border).background(colors.border))
    }
}

@Composable
private fun SettingsSaveBar(
    saving: Boolean,
    errorCount: Int,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = LocalMiniPiColors.current
    Column(Modifier.fillMaxWidth().background(colors.surface)) {
        Box(Modifier.fillMaxWidth().height(MiniPiSizes.border).background(colors.border))
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = MiniPiSpacing.lg, vertical = MiniPiSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.xs),
        ) {
            if (errorCount > 0) {
                Text(
                    text = "有 $errorCount 处输入需要修正",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "保存后下一轮对话生效",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                PiTextButton(text = "取消", onClick = onCancel, enabled = !saving)
                PiPrimaryButton(
                    text = if (saving) "保存中…" else "保存",
                    onClick = onSave,
                    enabled = !saving && errorCount == 0,
                )
            }
        }
    }
}

@Composable
private fun ConnectionSection(
    draft: SettingsDraft,
    apiKeyVisible: Boolean,
    errors: Map<SettingsField, String>,
    onApiKeyVisibilityChange: () -> Unit,
    onDraftChange: (SettingsDraft) -> Unit,
) {
    SettingsSectionCard(title = "连接") {
        SettingsTextField(
            label = "Base URL",
            value = draft.baseUrl,
            onValueChange = { onDraftChange(draft.copy(baseUrl = it)) },
            error = errors[SettingsField.BASE_URL],
            hint = "https://api.deepseek.com",
        )
        SettingsPasswordField(
            value = draft.apiKey,
            visible = apiKeyVisible,
            onVisibilityChange = onApiKeyVisibilityChange,
            onValueChange = { onDraftChange(draft.copy(apiKey = it)) },
        )
        SettingsTextField(
            label = "模型",
            value = draft.model,
            onValueChange = { onDraftChange(draft.copy(model = it)) },
            error = errors[SettingsField.MODEL],
            hint = "deepseek-chat",
        )
    }
}

@Composable
private fun ContextSection(
    draft: SettingsDraft,
    errors: Map<SettingsField, String>,
    onDraftChange: (SettingsDraft) -> Unit,
) {
    SettingsSectionCard(title = "上下文与压缩") {
        SettingsTextField(
            label = "上下文窗口（token）",
            value = draft.contextWindow,
            onValueChange = { onDraftChange(draft.copy(contextWindow = it)) },
            error = errors[SettingsField.CONTEXT_WINDOW],
            keyboardType = KeyboardType.Number,
        )
        SettingsTextField(
            label = "保留最近 token（keepRecentTokens）",
            value = draft.keepRecentTokens,
            onValueChange = { onDraftChange(draft.copy(keepRecentTokens = it)) },
            error = errors[SettingsField.KEEP_RECENT_TOKENS],
            keyboardType = KeyboardType.Number,
        )
        SettingsTextField(
            label = "最大输出 token",
            value = draft.maxOutputTokens,
            onValueChange = { onDraftChange(draft.copy(maxOutputTokens = it)) },
            error = errors[SettingsField.MAX_OUTPUT_TOKENS],
            keyboardType = KeyboardType.Number,
        )
        SettingsRatioRow(
            label = "自动压缩阈值",
            value = draft.autoCompactRatio,
            onValueChange = { onDraftChange(draft.copy(autoCompactRatio = it)) },
        )
        SettingsTextField(
            label = "最大轮数",
            value = draft.maxTurns,
            onValueChange = { onDraftChange(draft.copy(maxTurns = it)) },
            error = errors[SettingsField.MAX_TURNS],
            keyboardType = KeyboardType.Number,
        )
    }
}

@Composable
private fun RequestSection(
    draft: SettingsDraft,
    errors: Map<SettingsField, String>,
    onDraftChange: (SettingsDraft) -> Unit,
) {
    SettingsSectionCard(title = "请求") {
        SettingsTextField(
            label = "请求超时（秒）",
            value = draft.requestTimeoutSeconds,
            onValueChange = { onDraftChange(draft.copy(requestTimeoutSeconds = it)) },
            error = errors[SettingsField.REQUEST_TIMEOUT],
            keyboardType = KeyboardType.Number,
        )
    }
}

@Composable
private fun ExtraInstructionsSection(
    draft: SettingsDraft,
    errors: Map<SettingsField, String>,
    onDraftChange: (SettingsDraft) -> Unit,
) {
    SettingsSectionCard(title = "附加指令") {
        SettingsTextField(
            label = "系统提示词补充",
            value = draft.extraInstructions,
            onValueChange = { onDraftChange(draft.copy(extraInstructions = it)) },
            error = errors[SettingsField.EXTRA_INSTRUCTIONS],
            hint = "例如：回答使用简体中文",
            singleLine = false,
            minLines = 4,
        )
    }
}

@Composable
private fun SafetySection(draft: SettingsDraft, onDraftChange: (SettingsDraft) -> Unit) {
    SettingsSectionCard(title = "安全") {
        SettingsSwitchRow(
            label = "只读模式",
            description = "开启后不允许写文件或执行修改类命令",
            checked = draft.readOnlyMode,
            onCheckedChange = { onDraftChange(draft.copy(readOnlyMode = it)) },
        )
    }
}

@Composable
private fun AppearanceSection(draft: SettingsDraft, onDraftChange: (SettingsDraft) -> Unit) {
    SettingsSectionCard(title = "外观") {
        Text(
            text = "主题模式",
            style = MaterialTheme.typography.labelMedium,
            color = LocalMiniPiColors.current.textSecondary,
        )
        SettingsThemeRow(
            selected = draft.themeMode,
            onSelect = { onDraftChange(draft.copy(themeMode = it)) },
        )
    }
}
