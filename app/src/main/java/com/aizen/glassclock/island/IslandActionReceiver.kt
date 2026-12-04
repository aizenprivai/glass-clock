package com.aizen.glassclock.island

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** "Stop" button on the probe notifications: removes them. */
class IslandActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        IslandNotifications.cancelAll(context)
    }
}
