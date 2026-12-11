package com.mini.pi.ui.platform

/**
 * 会话/消息时间：今天显示「今天 HH:mm」，昨天显示「昨天 HH:mm」，更早显示「MM-dd」。
 * 不引 kotlinx-datetime（D-v2-11）：Android 用 SimpleDateFormat，JVM 用 java.time。
 */
expect fun formatTimestamp(epochMillis: Long): String
