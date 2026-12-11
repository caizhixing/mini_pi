package com.mini.pi.shared.domain

import kotlinx.coroutines.flow.StateFlow

interface SettingsStore {
    val settings: StateFlow<AppSettings>

    suspend fun load()

    suspend fun save(settings: AppSettings)
}
