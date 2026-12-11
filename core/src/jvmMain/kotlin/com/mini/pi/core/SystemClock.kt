package com.mini.pi.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

actual object SystemClock : Clock {
    private val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    private val fileStampFormat = SimpleDateFormat("yyyy-MM-dd'T'HH-mm-ss", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    override fun nowMillis(): Long = System.currentTimeMillis()

    override fun nowIso(): String = synchronized(isoFormat) { isoFormat.format(Date(nowMillis())) }

    fun fileStamp(): String = synchronized(fileStampFormat) { fileStampFormat.format(Date(nowMillis())) }
}
