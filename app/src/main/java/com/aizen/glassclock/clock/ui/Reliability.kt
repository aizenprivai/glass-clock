package com.aizen.glassclock.clock.ui

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/**
 * What an alarm needs to ring reliably on HyperOS, and where the user fixes each item. HyperOS
 * restricts sideloaded apps hard (autostart off, battery saver), so the app checks what it can and
 * opens the right settings page for the rest.
 */
object Reliability {

    enum class Item { NOTIFICATIONS, EXACT_ALARMS, FULL_SCREEN, BATTERY, AUTOSTART, LIVE_UPDATES }

    /** true = OK, false = needs fixing, null = can't be checked (Xiaomi autostart). */
    fun status(c: Context, item: Item): Boolean? = when (item) {
        Item.NOTIFICATIONS -> NotificationManagerCompat.from(c).areNotificationsEnabled()
        Item.EXACT_ALARMS -> c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        Item.FULL_SCREEN -> if (Build.VERSION.SDK_INT >= 34) c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() else true
        Item.BATTERY -> c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
        Item.AUTOSTART -> null
        Item.LIVE_UPDATES -> if (Build.VERSION.SDK_INT >= 36) c.getSystemService(NotificationManager::class.java).canPostPromotedNotifications() else null
    }

    /** Items that are known to be wrong and matter for alarms ringing at all. */
    fun problems(c: Context): List<Item> =
        listOf(Item.NOTIFICATIONS, Item.EXACT_ALARMS, Item.FULL_SCREEN, Item.BATTERY).filter { status(c, it) == false }

    /** Opens the settings page that fixes [item]. */
    @SuppressLint("BatteryLife") // An alarm clock is an accepted case for this request.
    fun open(c: Context, item: Item) {
        val pkg = Uri.fromParts("package", c.packageName, null)
        val intents = when (item) {
            Item.NOTIFICATIONS -> listOf(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
            Item.EXACT_ALARMS -> listOf(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg))
            Item.FULL_SCREEN -> if (Build.VERSION.SDK_INT >= 34) listOf(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)) else emptyList()
            Item.BATTERY -> listOf(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            )
            // Xiaomi's autostart list (Security app); other phones: the app's info page.
            Item.AUTOSTART -> listOf(
                Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg),
            )
            Item.LIVE_UPDATES -> listOf(
                if (Build.VERSION.SDK_INT >= 36) Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
                else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName),
            )
        } + Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
        for (i in intents) {
            if (runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }
}
