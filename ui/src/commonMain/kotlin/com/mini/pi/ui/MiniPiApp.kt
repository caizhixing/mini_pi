package com.mini.pi.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mini.pi.shared.domain.ChatEngine
import com.mini.pi.ui.chat.ChatActions
import com.mini.pi.ui.chat.ChatViewModel
import com.mini.pi.ui.common.ProvideViewModelStoreOwner
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiTheme

@Composable
fun MiniPiApp(engine: ChatEngine, modifier: Modifier = Modifier) {
    ProvideViewModelStoreOwner {
        val viewModel: ChatViewModel = viewModel(
            factory = viewModelFactory {
                initializer { ChatViewModel(engine) }
            },
        )
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        MiniPiTheme(themeMode = state.settings.themeMode) {
            Surface(color = LocalMiniPiColors.current.background, modifier = modifier.fillMaxSize()) {
                MiniPiAppContent(
                    state = state,
                    actions = ChatActions(
                        onInputChange = viewModel::onInputChange,
                        onSend = viewModel::send,
                        onAbort = viewModel::abort,
                        onNewSession = viewModel::newSession,
                        onOpenSession = { viewModel.openSession(it.id) },
                        onResolveConfirmation = { _, decision -> viewModel.resolveConfirmation(decision) },
                        onSaveSettings = viewModel::saveSettings,
                        onRefreshSessions = viewModel::loadSessions,
                        onOpenSettings = {},
                    ),
                )
            }
        }
    }
}
