package app.focusblocker.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

/**
 * Saves daily screen time in a small database inside the app's private storage.
 * Android only keeps detailed usage history for about a week, so this lets graphs go further back.
 */
class UsageStore(context: Context) :
    SQLiteOpenHelper(context, "usage.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE daily_usage (
                day TEXT NOT NULL,
                pkg TEXT NOT NULL,
                ms INTEGER NOT NULL,
                PRIMARY KEY (day, pkg)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /**
     * Saves one day's totals. Keeps the larger of the old and new value per app, so a day is
     * never lost or shrunk when Android deletes its older history.
     */
    fun save(day: LocalDate, totals: Map<String, Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            totals.forEach { (pkg, ms) ->
                db.execSQL(
                    """
                    INSERT INTO daily_usage (day, pkg, ms) VALUES (?, ?, ?)
                    ON CONFLICT(day, pkg) DO UPDATE SET ms = MAX(ms, excluded.ms)
                    """.trimIndent(),
                    arrayOf<Any>(day.toString(), pkg, ms),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Per-app totals for each day from [from] to [to], inclusive. */
    fun load(from: LocalDate, to: LocalDate): Map<LocalDate, Map<String, Long>> {
        val result = HashMap<LocalDate, HashMap<String, Long>>()
        readableDatabase.rawQuery(
            "SELECT day, pkg, ms FROM daily_usage WHERE day BETWEEN ? AND ?",
            arrayOf(from.toString(), to.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val day = LocalDate.parse(c.getString(0))
                result.getOrPut(day) { HashMap() }[c.getString(1)] = c.getLong(2)
            }
        }
        return result
    }

}
