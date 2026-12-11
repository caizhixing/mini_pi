package com.mini.pi.ui.platform

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

actual fun formatTimestamp(epochMillis: Long): String =
    formatSessionTime(epochMillis, System.currentTimeMillis())

internal actual fun formatSessionTime(epochMillis: Long, nowMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMillis))
    return when (sessionTimeGroup(epochMillis, nowMillis)) {
        SessionTimeGroup.TODAY -> "今天 $clock"
        SessionTimeGroup.YESTERDAY -> "昨天 $clock"
        SessionTimeGroup.EARLIER -> SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(epochMillis))
    }
}

internal actual fun sessionTimeGroup(epochMillis: Long, nowMillis: Long): SessionTimeGroup {
    val now = calendar(nowMillis)
    val then = calendar(epochMillis)
    val yesterday = calendar(nowMillis).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        isSameDay(now, then) -> SessionTimeGroup.TODAY
        isSameDay(yesterday, then) -> SessionTimeGroup.YESTERDAY
        else -> SessionTimeGroup.EARLIER
    }
}

internal actual fun currentEpochMillis(): Long = System.currentTimeMillis()

private fun calendar(epochMillis: Long): Calendar =
    Calendar.getInstance().apply { timeInMillis = epochMillis }

private fun isSameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
