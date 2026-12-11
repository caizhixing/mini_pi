package com.mini.pi.ui.device

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mini.pi.device.CapabilityRow
import com.mini.pi.shared.device.Capability

@Composable
fun CapabilityCenterScreen(
    rows: List<CapabilityRow>,
    onOpenSettings: (Capability) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val blocked = rows.firstOrNull {
        it.capability == Capability.POST_NOTIFICATIONS && !it.effective
    }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            CapabilityCenterHeader(rows = rows, onBack = onBack)
            if (blocked != null) {
                NotificationBlockedCard()
            }
            CapabilityList(
                rows = rows,
                onOpenSettings = onOpenSettings,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CapabilityCenterHeader(
    rows: List<CapabilityRow>,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onBack) { Text("返回") }
        Spacer(Modifier.width(4.dp))
        Column {
            Text(
                text = "设备能力",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "${rows.count { it.effective }} / ${rows.size} 项已生效",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NotificationBlockedCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "任务启动被阻止",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "通知无效。先允许通知并打开系统通知开关，任务才能启动。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun CapabilityList(
    rows: List<CapabilityRow>,
    onOpenSettings: (Capability) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(rows, key = { it.capability.name }) { row ->
            CapabilityRowCard(row = row, onOpenSettings = onOpenSettings)
        }
        item {
            Text(
                text = "从系统设置返回后，本页会自动刷新状态。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun CapabilityRowCard(
    row: CapabilityRow,
    onOpenSettings: (Capability) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                StatusBadge(row = row)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = statusText(row),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            row.nextStep?.let { nextStep ->
                Spacer(Modifier.height(8.dp))
                Text(text = nextStep, style = MaterialTheme.typography.bodyMedium)
                if (row.opensSettings) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { onOpenSettings(row.capability) }) {
                            Text("去开启")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(row: CapabilityRow) {
    val (label: String, color: Color) = when {
        row.effective -> "已生效" to MaterialTheme.colorScheme.primary
        row.granted -> "已授权未生效" to MaterialTheme.colorScheme.tertiary
        else -> "未授权" to MaterialTheme.colorScheme.error
    }
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

private fun statusText(row: CapabilityRow): String = when {
    row.effective -> "系统状态正常，可以正常使用。"
    row.granted -> "已授权，但当前不可用，可能需要重新开启或等待服务连接。"
    else -> "尚未授权。"
}
