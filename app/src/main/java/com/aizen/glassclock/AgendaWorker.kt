package com.aizen.glassclock

import android.content.Context
import android.provider.CalendarContract
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.Duration

/**
 * Calendar watcher: a job triggered by changes to the calendar provider (event added, moved,
 * synced…), so the agenda widget follows edits within seconds without polling. The system
 * runs it; it redraws, then re-arms itself for the next change.
 */
class AgendaWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        WidgetUpdater.updateAll(applicationContext) // agenda + clocks showing the calendar row
        enqueue(applicationContext, ExistingWorkPolicy.REPLACE)
        return Result.success()
    }

    companion object {
        private const val NAME = "calendar_watch"

        /** Starts watching if an agenda widget exists and the calendar may be read. */
        fun arm(context: Context) {
            if (AgendaWidget.ids(context).isEmpty() || !InfoRows.hasCalendar(context)) return
            enqueue(context, ExistingWorkPolicy.KEEP)
        }

        private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                NAME, policy,
                OneTimeWorkRequestBuilder<AgendaWorker>()
                    .setConstraints(
                        Constraints.Builder()
                            .addContentUriTrigger(CalendarContract.CONTENT_URI, true)
                            // A sync touches many rows at once: wait for it to settle.
                            .setTriggerContentUpdateDelay(Duration.ofSeconds(5))
                            .setTriggerContentMaxDelay(Duration.ofSeconds(30))
                            .build()
                    )
                    .build()
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
