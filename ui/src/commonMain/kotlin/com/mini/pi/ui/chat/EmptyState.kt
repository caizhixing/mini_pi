package com.mini.pi.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.common.PiPrimaryButton
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
internal fun ChatEmptyState(
    isConfigured: Boolean,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    Box(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = MiniPiSizes.emptyStateTop, start = MiniPiSpacing.xl, end = MiniPiSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.md),
        ) {
            Icon(
                imageVector = PiIcons.Terminal,
                contentDescription = null,
                tint = if (isConfigured) colors.accent else colors.textSecondary,
                modifier = Modifier.size(MiniPiSpacing.xxxl),
            )
            Text(
                text = "开始新的对话",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
            Text(
                text = if (isConfigured) {
                    "输入消息开始"
                } else {
                    "输入消息前请先在设置中配置 API Key"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            if (!isConfigured) {
                PiPrimaryButton(text = "打开设置", onClick = onOpenSettings)
            }
        }
    }
}

@Composable
internal fun ChatConfiguredBanner(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMiniPiColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MiniPiShapes.md)
            .background(colors.surfaceMuted)
            .border(MiniPiSizes.border, colors.border, MiniPiShapes.md)
            .padding(horizontal = MiniPiSpacing.md, vertical = MiniPiSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MiniPiSpacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "尚未完成配置",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
            )
            Text(
                text = "配置 Base URL 与 API Key 后才能开始对话",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.width(MiniPiSpacing.sm))
        PiPrimaryButton(text = "去设置", onClick = onOpenSettings)
    }
}
