package com.mini.pi.shared.device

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
    private var generation: Int = FIRST_GENERATION
    private val active: MutableMap<String, UiNode> = HashMap()

    fun invalidate() {
        generation += 1
        active.clear()
    }

    fun refFor(path: String): String = "n$path-g$generation"

    fun register(ref: String, node: UiNode) {
        active[ref] = node
    }

    fun resolve(ref: String): UiRefResolution {
        val refGeneration = parseGeneration(ref) ?: return UiRefResolution.Unknown
        if (refGeneration < generation) return UiRefResolution.Stale
        if (refGeneration > generation) return UiRefResolution.Unknown
        val node = active[ref] ?: return UiRefResolution.Unknown
        return UiRefResolution.Active(node)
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
