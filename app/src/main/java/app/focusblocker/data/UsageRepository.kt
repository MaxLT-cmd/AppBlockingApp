package app.focusblocker.data

import android.content.Context
import java.time.LocalDate

/** One day's screen time, split per app. */
data class DayUsage(
    val day: LocalDate,
    val perApp: Map<String, Long>,
) {
    val totalMs: Long get() = perApp.values.sum()
}

/** Combines live usage from Android with the saved history. */
class UsageRepository(context: Context) {
    val reader = UsageReader(context.applicationContext)
    private val store = UsageStore(context.applicationContext)

    /** Refreshes the last [days] days from Android, saves them, and returns them oldest first. */
    fun lastDays(days: Int = 7, today: LocalDate = LocalDate.now()): List<DayUsage> {
        val from = today.minusDays((days - 1).toLong())
        for (i in 0 until days) {
            val day = from.plusDays(i.toLong())
            val live = reader.foregroundTimeFor(day)
            if (live.isNotEmpty()) store.save(day, live)
        }
        val saved = store.load(from, today)
        return (0 until days).map { i ->
            val day = from.plusDays(i.toLong())
            DayUsage(day, saved[day] ?: emptyMap())
        }
    }
}
