package app.focusblocker.ui

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** 8_100_000 ms -> "2h 15m". */
fun formatDuration(ms: Long): String {
    val totalMinutes = ms / 60_000
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return when {
        totalMinutes < 1 -> "<1m"
        h == 0L -> "${m}m"
        m == 0L -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

fun shortDayName(day: LocalDate, today: LocalDate): String =
    if (day == today) "Today"
    else day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

fun longDayName(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()) +
        ", " + day.dayOfMonth + " " + day.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
}
