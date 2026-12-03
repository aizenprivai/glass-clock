package com.aizen.glassweather.work

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aizen.glassweather.MainActivity
import com.aizen.glassweather.R
import com.aizen.glassweather.data.Alerts
import com.aizen.glassweather.data.Nowcast
import com.aizen.glassweather.data.Place
import com.aizen.glassweather.data.Repository
import com.aizen.glassweather.data.SettingsStore
import com.aizen.glassweather.data.Wmo
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Background side of the notifications. WorkManager survives reboots by itself; HyperOS may still
 * delay runs when the app is battery-restricted (the settings screen says so).
 */
object Schedules {
    private const val RAIN = "rain"
    private const val MORNING = "morning"
    const val EXTRA_PLACE = "place"

    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Match the scheduled work to the settings; call at start-up and after each change. */
    fun sync(c: Context) {
        val s = SettingsStore.current(c)
        val wm = WorkManager.getInstance(c)
        if (s.rainAlert) {
            wm.enqueueUniquePeriodicWork(
                RAIN, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<RainWorker>(30, TimeUnit.MINUTES).setConstraints(network).build(),
            )
        } else wm.cancelUniqueWork(RAIN)
        if (s.morningSummary) scheduleMorning(c, ExistingWorkPolicy.REPLACE) else wm.cancelUniqueWork(MORNING)
    }

    /** One-shot at the next summary time; the worker chains the next day's itself. */
    internal fun scheduleMorning(c: Context, policy: ExistingWorkPolicy) {
        val s = SettingsStore.current(c)
        val delay = Alerts.delayMs(Instant.now(), s.morningHour, s.morningMinute, ZoneId.systemDefault())
        WorkManager.getInstance(c).enqueueUniqueWork(
            MORNING, policy,
            OneTimeWorkRequestBuilder<MorningWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
        )
    }

    fun canNotify(c: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** The place notifications follow: last known position (if used), else the first city. */
    fun place(c: Context): Place? {
        val repo = Repository.get(c)
        val loc = if (SettingsStore.current(c).useLocation) repo.lastCurrent() else null
        return loc ?: repo.saved.value.firstOrNull()
    }

    fun placeName(c: Context, p: Place) = p.name.ifBlank { c.getString(R.string.my_location) }

    internal fun notify(c: Context, channel: String, channelName: Int, id: Int, place: Place, title: String, text: String) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(channel, c.getString(channelName), NotificationManager.IMPORTANCE_DEFAULT))
        val tap = PendingIntent.getActivity(
            c, id,
            Intent(c, MainActivity::class.java).putExtra(EXTRA_PLACE, place.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(id, n) }
    }
}

/** Every ~30 min: rain starting within 35 min that wasn't announced yet → one notification. */
class RainWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!SettingsStore.current(c).rainAlert || !Schedules.canNotify(c)) return Result.success()
        val place = Schedules.place(c) ?: return Result.success()
        val f = runCatching { Repository.get(c).forecast(place) }.getOrNull() ?: return Result.success()
        val now = System.currentTimeMillis()
        val slots = Nowcast.slots(f, now)
        val start = Alerts.rainStart(slots, now) ?: return Result.success()
        val prefs = c.getSharedPreferences("alerts", Context.MODE_PRIVATE)
        if (!Alerts.isNewEpisode(start, prefs.getLong("rain_start", 0))) return Result.success()
        prefs.edit().putLong("rain_start", start).apply()

        val units = SettingsStore.current(c).units
        val minutes = Nowcast.minutes(start - now)
        val title = (if (minutes < 5) c.getString(R.string.rain_now) else c.getString(R.string.rain_in, minutes)) +
            " · " + Schedules.placeName(c, place)
        val text = c.getString(R.string.rain_amount, units.precip(Alerts.firstHourMm(slots, start)))
        Schedules.notify(c, "rain", R.string.rain_channel, 1, place, title, text)
        return Result.success()
    }
}

/** At the chosen time: today's weather in one line, then the next day's run is chained. */
class MorningWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        val s = SettingsStore.current(c)
        if (!s.morningSummary) return Result.success()
        if (Schedules.canNotify(c)) Schedules.place(c)?.let { place ->
            val repo = Repository.get(c)
            val f = runCatching { repo.forecast(place, force = true) }.getOrNull() ?: repo.cachedForecast(place)
            val m = f?.let { Alerts.morning(it) }
            if (m != null) {
                val u = s.units
                val parts = mutableListOf(c.getString(R.string.morning_temps, u.temp(m.min), u.temp(m.max)))
                parts += if (m.precip >= 0.2 || m.rainChance >= 30) c.getString(R.string.morning_rain, u.precip(m.precip), m.rainChance)
                else c.getString(R.string.morning_dry)
                m.windMax?.let { parts += c.getString(R.string.morning_wind, u.wind(it)) }
                val title = Schedules.placeName(c, place) + " · " + c.getString(Wmo.label(m.code))
                Schedules.notify(c, "morning", R.string.morning_channel, 2, place, title, parts.joinToString(" · "))
            }
        }
        // Next day's summary runs once this one has finished.
        Schedules.scheduleMorning(c, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }
}

