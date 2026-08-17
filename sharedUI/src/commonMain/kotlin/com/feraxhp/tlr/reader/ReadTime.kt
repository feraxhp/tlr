package com.feraxhp.tlr.reader

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

data class ReadTime(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val second: Int
) {
    override fun toString(): String {
        return "$year-$month-$day $hour:$minute:$second"
    }

    @OptIn(ExperimentalTime::class)
    fun toInstant(): Instant {
        val localDateTime = LocalDateTime(
            year = year,
            month = month,
            day = day,
            hour = hour,
            minute = minute,
            second = second,
            nanosecond = 0
        )

        val timeZone = TimeZone.currentSystemDefault()

        return localDateTime.toInstant(timeZone)
    }
}
