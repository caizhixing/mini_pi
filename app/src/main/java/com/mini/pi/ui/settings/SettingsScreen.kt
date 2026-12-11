package com.mini.pi.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mini.pi.shared.domain.AppSettings
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSave: (AppSettings) -> Unit,
    onBack: () -> Unit,
) {
    var draft by rememberSaveable(stateSaver = SettingsDraftSaver) { mutableStateOf(settings.toDraft()) }
    var revealed by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val validation = validateSettings(draft)
    val save: () -> Unit = {
        val updated = draft.toSettings(settings, validation)
        if (updated == null) {
            scope.launch { snackbarHostState.showSnackbar("有未修正的输入，未保存") }
        } else {
            onSave(updated)
            revealed = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        SettingsFormColumn(
            draft = draft,
            validation = validation,
            revealed = revealed,
            onDraftChange = { draft = it },
            onToggleReveal = { revealed = !revealed },
            onSave = save,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        )
    }
}

@Composable
private fun SettingsFormColumn(
    draft: SettingsDraft,
    validation: SettingsValidation,
    revealed: Boolean,
    onDraftChange: (SettingsDraft) -> Unit,
    onToggleReveal: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ConnectionSection(draft, validation, revealed, onDraftChange, onToggleReveal)
        HorizontalDivider()
        ModelSection(draft, validation, onDraftChange)
        HorizontalDivider()
        BehaviorSection(draft, onDraftChange)
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) {
            Text("保存")
        }
        Text(
            text = "保存后立即生效，新会话使用新配置",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ConnectionSection(
    draft: SettingsDraft,
    validation: SettingsValidation,
    revealed: Boolean,
    onDraftChange: (SettingsDraft) -> Unit,
    onToggleReveal: () -> Unit,
) {
    SectionTitle("连接")
    SettingsTextField(
        value = draft.baseUrl,
        onValueChange = { onDraftChange(draft.copy(baseUrl = it)) },
        label = "Base URL（http:// 或 https://）",
        error = validation.baseUrlError,
        keyboardType = KeyboardType.Uri,
    )
    ApiKeyField(
        value = draft.apiKey,
        onValueChange = { onDraftChange(draft.copy(apiKey = it)) },
        revealed = revealed,
        onToggleReveal = onToggleReveal,
    )
}

@Composable
private fun ModelSection(
    draft: SettingsDraft,
    validation: SettingsValidation,
    onDraftChange: (SettingsDraft) -> Unit,
) {
    SectionTitle("模型")
    SettingsTextField(
        value = draft.model,
        onValueChange = { onDraftChange(draft.copy(model = it)) },
        label = "模型名",
        error = validation.modelError,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsTextField(
            value = draft.contextWindow,
            onValueChange = { onDraftChange(draft.copy(contextWindow = it)) },
            label = "上下文窗口 (tokens)",
            error = validation.contextWindowError,
            keyboardType = KeyboardType.Number,
            modifier = Modifier.weight(1f),
        )
        SettingsTextField(
            value = draft.maxOutputTokens,
            onValueChange = { onDraftChange(draft.copy(maxOutputTokens = it)) },
            label = "最大输出 (tokens)",
            error = validation.maxOutputTokensError,
            keyboardType = KeyboardType.Number,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BehaviorSection(
    draft: SettingsDraft,
    onDraftChange: (SettingsDraft) -> Unit,
) {
    SectionTitle("行为")
    ReadOnlyRow(
        checked = draft.readOnlyMode,
        onCheckedChange = { onDraftChange(draft.copy(readOnlyMode = it)) },
    )
    SettingsTextField(
        value = draft.extraInstructions,
        onValueChange = { onDraftChange(draft.copy(extraInstructions = it)) },
        label = "额外系统指令",
        error = null,
        singleLine = false,
        minLines = 3,
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}
