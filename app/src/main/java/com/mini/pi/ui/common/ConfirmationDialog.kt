package com.mini.pi.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest

/**
 * 写操作确认。必须点三个按钮之一才能关闭：静默关闭会让引擎一直等待，
 * 所以 onDismissRequest 不处理。
 */
@Composable
fun ConfirmationDialog(
    request: ConfirmationRequest,
    onDecision: (ConfirmationDecision) -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        icon = { Icon(Icons.Filled.Warning, contentDescription = null) },
        title = { Text("需要确认写操作") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = request.command,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                )
                if (request.reason.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = request.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDecision(ConfirmationDecision.ALLOW) }) {
                Text("允许一次")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onDecision(ConfirmationDecision.ALWAYS) }) {
                    Text("本会话总是允许")
                }
                TextButton(onClick = { onDecision(ConfirmationDecision.DENY) }) {
                    Text("拒绝")
                }
            }
        },
    )
}
