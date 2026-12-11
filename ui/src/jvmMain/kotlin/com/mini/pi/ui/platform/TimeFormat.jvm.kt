package com.mini.pi.ui.platform

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

actual fun formatTimestamp(epochMillis: Long): String =
    formatSessionTime(epochMillis, System.currentTimeMillis())

internal actual fun formatSessionTime(epochMillis: Long, nowMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val zone = ZoneId.systemDefault()
    val moment = Instant.ofEpochMilli(epochMillis).atZone(zone)
    val clock = moment.format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))
    return when (sessionTimeGroup(epochMillis, nowMillis)) {
        SessionTimeGroup.TODAY -> "今天 $clock"
        SessionTimeGroup.YESTERDAY -> "昨天 $clock"
        SessionTimeGroup.EARLIER -> moment.format(DateTimeFormatter.ofPattern("MM-dd", Locale.getDefault()))
    }
}

internal actual fun sessionTimeGroup(epochMillis: Long, nowMillis: Long): SessionTimeGroup {
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val date = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
    return when (date) {
        today -> SessionTimeGroup.TODAY
        today.minusDays(1) -> SessionTimeGroup.YESTERDAY
        else -> SessionTimeGroup.EARLIER
    }
}

internal actual fun currentEpochMillis(): Long = System.currentTimeMillis()
