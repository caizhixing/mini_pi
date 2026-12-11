package com.mini.pi.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiSpacing
import com.mini.pi.ui.theme.MiniPiTheme

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "MiniPi",
        state = rememberWindowState(width = 1280.dp, height = 820.dp),
    ) {
        MiniPiPlaceholder()
    }
}

@Composable
private fun MiniPiPlaceholder() {
    MiniPiTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm),
                ) {
                    Text("MiniPi v2", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Windows 桌面端 · 打包工具链验证占位",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalMiniPiColors.current.textSecondary,
                    )
                }
            }
        }
    }
}
