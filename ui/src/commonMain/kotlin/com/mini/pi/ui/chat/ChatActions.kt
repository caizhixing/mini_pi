package com.mini.pi.ui.chat

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.SessionSummary
import com.mini.pi.shared.domain.AppSettings

internal data class ChatActions(
    val onInputChange: (String) -> Unit,
    val onSend: () -> Unit,
    val onAbort: () -> Unit,
    val onNewSession: () -> Unit,
    val onOpenSession: (SessionSummary) -> Unit,
    val onResolveConfirmation: (String, ConfirmationDecision) -> Unit,
    val onSaveSettings: (AppSettings, () -> Unit) -> Unit,
    val onRefreshSessions: () -> Unit,
    val onOpenSettings: () -> Unit,
)
