package app.focusblocker.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import app.focusblocker.data.UsageReader
import app.focusblocker.data.UsageRepository
import java.util.concurrent.TimeUnit

/**
 * Saves the last week of screen time into the app's own history in the background, about twice
 * a day, so history keeps growing even if the app isn't opened. Android keeps only about a week.
 */
class UsageSaveWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        if (!UsageReader(applicationContext).hasUsageAccess()) return Result.success()
        return try {
            UsageRepository(applicationContext).saveRecent(7)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val NAME = "save-usage-history"

        /** Safe to call often: an existing schedule is kept. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UsageSaveWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
