package com.mini.pi.device

import kotlinx.coroutines.flow.StateFlow

interface DeviceSettingsStore {
    val settings: StateFlow<DeviceSettings>

    suspend fun load()

    suspend fun save(settings: DeviceSettings)
}
