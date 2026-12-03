package com.aizen.glassclock

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Fetches current weather from Open-Meteo (no API key) and redraws the widget. */
class WeatherWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (Prefs.isAuto(ctx)) {
            // Fresh fix if the system lets us; otherwise keep the last known coords.
            Locator.current(ctx)?.let { Prefs.setFix(ctx, it.latitude, it.longitude) }
        }
        val (lat, lon) = Prefs.location(ctx) ?: run {
            WidgetUpdater.updateAll(ctx)
            return Result.success()
        }
        return try {
            val r = withContext(Dispatchers.IO) { fetch(lat, lon) }
            Prefs.saveWeather(applicationContext, r.temperature, r.code)
            Prefs.saveSun(applicationContext, r.sun)
            WidgetUpdater.updateAll(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "weather fetch failed: ${e.message}")
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    private class Reading(val temperature: Double, val code: Int, val sun: List<Long>)

    private fun fetch(lat: Double, lon: Double): Reading {
        val url = URL(
            String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code&daily=sunrise,sunset&forecast_days=2&timezone=auto&timeformat=unixtime",
                lat, lon
            )
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val current = json.getJSONObject("current")
            // unixtime → instants, independent of the location's timezone
            val daily = json.optJSONObject("daily")
            val sun = mutableListOf<Long>()
            if (daily != null) {
                val rise = daily.getJSONArray("sunrise")
                val set = daily.getJSONArray("sunset")
                for (i in 0 until minOf(rise.length(), set.length())) {
                    sun += rise.getLong(i) * 1000
                    sun += set.getLong(i) * 1000
                }
            }
            return Reading(current.getDouble("temperature_2m"), current.getInt("weather_code"), sun)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val TAG = "GlassClockWeather"
        private const val PERIODIC = "weather_periodic"
        const val NOW = "weather_now"

        private val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        fun schedule(context: Context, refreshNow: Boolean, replace: Boolean = true) {
            if (!Prefs.weatherEnabled(context)) return
            val wm = WorkManager.getInstance(context)
            wm.enqueueUniquePeriodicWork(
                PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<WeatherWorker>(30, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .build()
            )
            if (refreshNow) {
                wm.enqueueUniqueWork(
                    NOW,
                    if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequestBuilder<WeatherWorker>().setConstraints(constraints).build()
                )
            }
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).apply {
                cancelUniqueWork(PERIODIC)
                cancelUniqueWork(NOW)
            }
        }
    }
}
