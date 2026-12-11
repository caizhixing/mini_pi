package com.mini.pi.ui.platform

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

actual fun formatTimestamp(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val zone = ZoneId.systemDefault()
    val moment = Instant.ofEpochMilli(epochMillis).atZone(zone)
    val date = moment.toLocalDate()
    val today = LocalDate.now(zone)
    val clock = moment.format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))
    return when (date) {
        today -> "今天 $clock"
        today.minusDays(1) -> "昨天 $clock"
        else -> moment.format(DateTimeFormatter.ofPattern("MM-dd", Locale.getDefault()))
    }
}
