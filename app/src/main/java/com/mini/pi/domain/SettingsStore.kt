package com.mini.pi.domain

import kotlinx.coroutines.flow.StateFlow

/**
 * 设置的唯一读写入口。实现可以是 DataStore（Android）或内存（测试）。
 */
interface SettingsStore {
    val settings: StateFlow<AppSettings>

    suspend fun load()

    suspend fun save(settings: AppSettings)
}
