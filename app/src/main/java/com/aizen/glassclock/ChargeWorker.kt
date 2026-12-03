package com.aizen.glassclock

import android.content.Context
import android.os.BatteryManager
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters

/**
 * Plug-in detector. ACTION_POWER_CONNECTED no longer reaches manifest receivers, but a job
 * constrained on "charging" is started by the system as soon as the phone is plugged in.
 * It only redraws the widget; the next tick re-arms it once the phone is unplugged
 * (re-arming while charging would make it run again immediately).
 */
class ChargeWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        WidgetUpdater.updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val NAME = "charge_watch"

        fun arm(context: Context) {
            val charging = context.getSystemService(BatteryManager::class.java)?.isCharging == true
            if (charging) return
            WorkManager.getInstance(context).enqueueUniqueWork(
                NAME,
                ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<ChargeWorker>()
                    .setConstraints(Constraints.Builder().setRequiresCharging(true).build())
                    .build()
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
