package com.mini.pi.ui.platform

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

actual fun formatTimestamp(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = epochMillis }
    val clock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMillis))
    return when {
        isSameDay(now, then) -> "今天 $clock"
        isYesterday(now, then) -> "昨天 $clock"
        else -> SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(epochMillis))
    }
}

private fun isSameDay(now: Calendar, then: Calendar): Boolean =
    now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)

private fun isYesterday(now: Calendar, then: Calendar): Boolean {
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return isSameDay(yesterday, then)
}
