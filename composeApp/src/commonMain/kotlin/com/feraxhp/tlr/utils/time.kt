package com.feraxhp.tlr.utils

import androidx.compose.ui.graphics.Color
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.ExperimentalTime
import kotlin.time.Instant


sealed class Distance {
    open val string: String = "Error"

    data class Close(override val string: String): Distance()
    data class Medium(override val string: String): Distance()
    data class Far(override val string: String): Distance()
    data class VeryFar(override val string: String): Distance()
}


@OptIn(ExperimentalTime::class)
fun Long.toDistance(): Distance {
    val inputInstant = Instant.fromEpochMilliseconds(this)
    val nowInstant = Clock.System.now()

    val diff = nowInstant - inputInstant

    if (diff > Duration.ZERO) {
        if (diff < Duration.parse("PT10M")) return Distance.Close("Ahora")
        if (diff < Duration.parse("PT1H")) {
            val minutes = diff.inWholeMinutes
            return Distance.Medium("Hace $minutes minutos")
        }
    }

    val timeZone = TimeZone.currentSystemDefault()

    val inputLocalDateTime = inputInstant.toLocalDateTime(timeZone)
    val nowLocalDateTime = nowInstant.toLocalDateTime(timeZone)

    val inputLocalDate = inputLocalDateTime.date
    val nowLocalDate = nowLocalDateTime.date

    if (inputLocalDate == nowLocalDate) {
        return Distance.Medium(
            "Hoy a las " +
            "${inputLocalDateTime.hour.toTwoDigits()}:${inputLocalDateTime.minute.toTwoDigits()}"
        )
    }

    val yesterdayLocalDate = nowLocalDate.minus(1, DateTimeUnit.DAY)
    if (inputLocalDate == yesterdayLocalDate) {
        if (
            diff < Duration.parse("PT48H") &&
            diff > Duration.ZERO
        ) return Distance.Far("Ayer")
    }

    return Distance.VeryFar(
        "${inputLocalDateTime.day.toTwoDigits()} " +
        "${inputLocalDateTime.month.name} " +
        "${inputLocalDateTime.year}"
    )
}

private fun Int.toTwoDigits(): String {
    return this.toString().padStart(2, '0')
}

/**
 * Compara 2 tiempos en milisegundos y verifica que esten dentro de una duracion
 */
@OptIn(ExperimentalTime::class)
fun Long.isLessThan(time: Long, duration: Duration = Duration.parse("PT10M")): Boolean {
    val instant1 = Instant.fromEpochMilliseconds(this)
    val instant2 = Instant.fromEpochMilliseconds(time)

    var diff = instant2 - instant1
    if (diff >= Duration.ZERO && diff <= duration) return true

    diff = instant1 - instant2
    return diff >= Duration.ZERO && diff <= duration
}