package com.mini.pi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mini.pi.shared.domain.ChatEngine
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiTheme
import com.mini.pi.ui.theme.MiniPiSpacing

@Composable
fun MiniPiApp(engine: ChatEngine, modifier: Modifier = Modifier) {
    val settings by engine.settings.collectAsState()
    MiniPiTheme(settings.themeMode) {
        Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
                ) {
                    Text("MiniPi v2", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "主题：${settings.themeMode.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalMiniPiColors.current.textSecondary,
                    )
                }
            }
        }
    }
}
