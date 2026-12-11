package com.mini.pi.ui.platform

/**
 * 会话时间显示（D-v2 不引 kotlinx-datetime，D-v2-11）：今天「今天 HH:mm」、昨天「昨天 HH:mm」、更早「MM-dd」。
 * 分组与相对文案由平台实现，测试可用固定 nowMillis 避免时区/时钟依赖。
 */
internal enum class SessionTimeGroup(val label: String) {
    TODAY("今天"),
    YESTERDAY("昨天"),
    EARLIER("更早"),
}

expect fun formatTimestamp(epochMillis: Long): String

internal expect fun formatSessionTime(epochMillis: Long, nowMillis: Long): String

internal expect fun sessionTimeGroup(epochMillis: Long, nowMillis: Long): SessionTimeGroup

internal expect fun currentEpochMillis(): Long
