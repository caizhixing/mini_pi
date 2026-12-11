package com.mini.pi.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LocalContentColor
import com.mini.pi.shared.domain.AppSettings

internal data class SettingsDraft(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val contextWindow: String,
    val maxOutputTokens: String,
    val readOnlyMode: Boolean,
    val extraInstructions: String,
)

internal data class SettingsValidation(
    val baseUrlError: String? = null,
    val modelError: String? = null,
    val contextWindowError: String? = null,
    val maxOutputTokensError: String? = null,
    val contextWindow: Int = 0,
    val maxOutputTokens: Int = 0,
) {
    val isValid: Boolean
        get() = baseUrlError == null &&
            modelError == null &&
            contextWindowError == null &&
            maxOutputTokensError == null
}

private const val MIN_CONTEXT_WINDOW = 1_000
private const val MAX_CONTEXT_WINDOW = 2_000_000
private const val MIN_OUTPUT_TOKENS = 128
private const val MAX_OUTPUT_TOKENS = 500_000
private const val VISIBLE_KEY_SUFFIX = 4

internal fun AppSettings.toDraft(): SettingsDraft = SettingsDraft(
    baseUrl = baseUrl,
    apiKey = apiKey,
    model = model,
    contextWindow = contextWindow.toString(),
    maxOutputTokens = maxOutputTokens.toString(),
    readOnlyMode = readOnlyMode,
    extraInstructions = extraInstructions,
)

internal fun validateSettings(draft: SettingsDraft): SettingsValidation {
    val url = draft.baseUrl.trim()
    val baseUrlError = when {
        url.isEmpty() -> "Base URL 不能为空"
        !url.startsWith("http://") && !url.startsWith("https://") -> "必须以 http:// 或 https:// 开头"
        else -> null
    }
    val contextWindow = draft.contextWindow.trim().toIntOrNull()
    val contextWindowError = when {
        contextWindow == null -> "请输入数字"
        contextWindow !in MIN_CONTEXT_WINDOW..MAX_CONTEXT_WINDOW -> "范围 $MIN_CONTEXT_WINDOW..$MAX_CONTEXT_WINDOW"
        else -> null
    }
    val maxOutputTokens = draft.maxOutputTokens.trim().toIntOrNull()
    val maxOutputTokensError = when {
        maxOutputTokens == null -> "请输入数字"
        maxOutputTokens !in MIN_OUTPUT_TOKENS..MAX_OUTPUT_TOKENS -> "范围 $MIN_OUTPUT_TOKENS..$MAX_OUTPUT_TOKENS"
        contextWindow != null && maxOutputTokens >= contextWindow -> "必须小于上下文窗口"
        else -> null
    }
    return SettingsValidation(
        baseUrlError = baseUrlError,
        modelError = if (draft.model.isBlank()) "模型名不能为空" else null,
        contextWindowError = contextWindowError,
        maxOutputTokensError = maxOutputTokensError,
        contextWindow = contextWindow ?: 0,
        maxOutputTokens = maxOutputTokens ?: 0,
    )
}

internal fun SettingsDraft.toSettings(original: AppSettings, validation: SettingsValidation): AppSettings? {
    if (!validation.isValid) return null
    return original.copy(
        baseUrl = baseUrl.trim().trimEnd('/'),
        apiKey = apiKey.trim(),
        model = model.trim(),
        contextWindow = validation.contextWindow,
        maxOutputTokens = validation.maxOutputTokens,
        readOnlyMode = readOnlyMode,
        extraInstructions = extraInstructions.trim(),
    )
}

internal val SettingsDraftSaver = listSaver<SettingsDraft, String>(
    save = { draft ->
        listOf(
            draft.baseUrl,
            draft.apiKey,
            draft.model,
            draft.contextWindow,
            draft.maxOutputTokens,
            draft.readOnlyMode.toString(),
            draft.extraInstructions,
        )
    },
    restore = { values ->
        SettingsDraft(
            baseUrl = values.getOrNull(0).orEmpty(),
            apiKey = values.getOrNull(1).orEmpty(),
            model = values.getOrNull(2).orEmpty(),
            contextWindow = values.getOrNull(3).orEmpty(),
            maxOutputTokens = values.getOrNull(4).orEmpty(),
            readOnlyMode = values.getOrNull(5)?.toBooleanStrictOrNull() ?: false,
            extraInstructions = values.getOrNull(6).orEmpty(),
        )
    },
)

internal class MaskLastFourTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val visible = raw.takeLast(VISIBLE_KEY_SUFFIX)
        val masked = "•".repeat(raw.length - visible.length) + visible
        return TransformedText(AnnotatedString(masked), OffsetMapping.Identity)
    }
}

@Composable
internal fun SettingsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            isError = error != null,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            singleLine = singleLine,
            minLines = minLines,
        )
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}

@Composable
internal fun ApiKeyField(
    value: String,
    onValueChange: (String) -> Unit,
    revealed: Boolean,
    onToggleReveal: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text("API Key") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = if (revealed) VisualTransformation.None else MaskLastFourTransformation(),
            trailingIcon = {
                IconButton(onClick = onToggleReveal) {
                    Icon(
                        imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (revealed) "隐藏 API Key" else "显示 API Key",
                    )
                }
            },
        )
        Text(
            text = "仅保存在本机；默认只显示后 4 位",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp),
        )
    }
}

@Composable
internal fun ReadOnlyRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("只读模式", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(2.dp))
            Text(
                text = "开启后拒绝 write / edit / bash 写命令",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
