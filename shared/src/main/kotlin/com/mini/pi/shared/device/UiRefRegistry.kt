package com.mini.pi.shared.device

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface UiRefResolution {
    data class Active(val node: UiNode) : UiRefResolution

    data object Stale : UiRefResolution

    data object Unknown : UiRefResolution
}

/**
 * `ref` 注册表：ref 字符串按「树内路径 + 代」生成，因此同一棵树重复序列化得到同一批 ref，
 * [invalidate] 换代后旧 ref 全部 [UiRefResolution.Stale]。V3-08 的 `ui_act` 使用后调用
 * [invalidate]，旧 ref 查不到并让模型重新观察（contract §4 V3-07 / FR-A A3）。
 */
class UiRefRegistry {
    private val mutex = Mutex()
    private var generation: Int = FIRST_GENERATION
    private val active: MutableMap<String, UiNode> = HashMap()

    suspend fun invalidate() {
        mutex.withLock {
            generation += 1
            active.clear()
        }
    }

    suspend fun refFor(path: String): String = mutex.withLock { "n$path-g$generation" }

    suspend fun register(ref: String, node: UiNode) {
        mutex.withLock { active[ref] = node }
    }

    suspend fun resolve(ref: String): UiRefResolution = mutex.withLock {
        val refGeneration = parseGeneration(ref) ?: return@withLock UiRefResolution.Unknown
        if (refGeneration < generation) return@withLock UiRefResolution.Stale
        if (refGeneration > generation) return@withLock UiRefResolution.Unknown
        val node = active[ref] ?: return@withLock UiRefResolution.Unknown
        UiRefResolution.Active(node)
    }

    private fun parseGeneration(ref: String): Int? {
        val marker = ref.lastIndexOf(GENERATION_MARKER)
        if (marker <= 1) return null
        return ref.substring(marker + GENERATION_MARKER.length).toIntOrNull()
    }

    private companion object {
        const val FIRST_GENERATION = 1
        const val GENERATION_MARKER = "-g"
    }
}
