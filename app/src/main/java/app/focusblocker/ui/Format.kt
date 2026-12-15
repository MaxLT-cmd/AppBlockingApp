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

/** Epoch ms -> a short clock time such as "11:45", in the phone's own style. */
fun formatClock(epochMs: Long): String =
    java.time.Instant.ofEpochMilli(epochMs)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalTime()
        .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT))

/** 754_000 ms -> "12:34"; over an hour -> "1:02:03". */
fun formatCountdown(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
