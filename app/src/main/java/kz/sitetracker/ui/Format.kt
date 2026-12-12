package kz.sitetracker.ui

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val dateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

fun formatDate(date: LocalDate): String = date.format(dateFormatter)

private val dayFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

fun formatTemp(value: Double): String {
    val rounded = value.roundToInt()
    return if (rounded > 0) "+$rounded°" else "$rounded°"
}

fun formatWind(value: Double): String = String.format(Locale.ENGLISH, "%.1f m/s", value)

fun formatPrecip(value: Double): String = String.format(Locale.ENGLISH, "%.1f mm", value)

fun formatTime(value: LocalDateTime): String = value.format(timeFormatter)

fun formatDay(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> "Today"
    today.plusDays(1) -> "Tomorrow"
    else -> date.format(dayFormatter)
}

fun java.time.Instant.toLocalTime(): LocalDateTime =
    LocalDateTime.ofInstant(this, java.time.ZoneId.systemDefault())

fun formatDate(instant: java.time.Instant): String =
    formatDate(instant.atZone(java.time.ZoneId.systemDefault()).toLocalDate())
