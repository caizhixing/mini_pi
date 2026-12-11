package com.mini.pi.core.support

import com.mini.pi.core.Clock

class FakeClock(private var millis: Long = 1_700_000_000_000L) : Clock {
    override fun nowMillis(): Long = millis

    override fun nowIso(): String = "2023-11-14T00:00:00Z"

    fun advance(by: Long) {
        millis += by
    }
}
