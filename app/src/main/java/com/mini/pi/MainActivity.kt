package com.mini.pi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mini.pi.ui.chat.ChatScreen
import com.mini.pi.ui.chat.ChatViewModel
import com.mini.pi.ui.settings.SettingsScreen
import com.mini.pi.ui.theme.MiniPiTheme

class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels {
        ChatViewModel.factory((application as MiniPiApplication).container.engine)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MiniPiTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MiniPiApp(viewModel)
                }
            }
        }
    }
}

private enum class AppRoute { CHAT, SETTINGS }

@Composable
private fun MiniPiApp(viewModel: ChatViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var route by rememberSaveable { mutableStateOf(AppRoute.CHAT) }
    LaunchedEffect(uiState.initialized, uiState.isConfigured) {
        if (uiState.initialized && !uiState.isConfigured) {
            route = AppRoute.SETTINGS
        }
    }
    when (route) {
        AppRoute.CHAT -> ChatScreen(
            uiState = uiState,
            onInputChange = viewModel::onInputChange,
            onSend = viewModel::send,
            onAbort = viewModel::abort,
            onNewSession = viewModel::newSession,
            onOpenSession = viewModel::openSession,
            onRefreshSessions = viewModel::loadSessions,
            onOpenSettings = { route = AppRoute.SETTINGS },
            onResolveConfirmation = viewModel::resolveConfirmation,
        )

        AppRoute.SETTINGS -> {
            BackHandler(enabled = uiState.isConfigured) { route = AppRoute.CHAT }
            SettingsScreen(
                settings = uiState.settings,
                onSave = { settings ->
                    viewModel.saveSettings(settings) {
                        if (settings.isConfigured) route = AppRoute.CHAT
                    }
                },
                onBack = { route = AppRoute.CHAT },
            )
        }
    }
}
