package com.aizen.glassclock

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Coarse position without Google Play Services: platform LocationManager only
 * (fused provider on API 31+, network as fallback, then last known fix).
 */
object Locator {

    private const val TIMEOUT_MS = 20_000L
    /** A cached fix younger than this is good enough for weather. */
    private const val FRESH_MS = 20L * 60_000L

    fun hasPermission(c: Context) =
        c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackground(c: Context) =
        c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun current(c: Context): Location? {
        if (!hasPermission(c)) return null
        val lm = c.getSystemService(LocationManager::class.java) ?: return null
        if (!lm.isLocationEnabled) return lastKnown(lm)
        try {
            val last = lastKnown(lm)
            if (last != null && System.currentTimeMillis() - last.time < FRESH_MS) return last

            val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER).firstOrNull { lm.allProviders.contains(it) && lm.isProviderEnabled(it) }
                ?: return last
            val fresh = withTimeoutOrNull(TIMEOUT_MS) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cancel = CancellationSignal()
                    cont.invokeOnCancellation { cancel.cancel() }
                    lm.getCurrentLocation(provider, cancel, c.mainExecutor) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                }
            }
            return fresh ?: last
        } catch (e: SecurityException) {
            // Background access not granted and we're in the background.
            return null
        }
    }

    private fun lastKnown(lm: LocationManager): Location? = try {
        lm.allProviders.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
    } catch (e: SecurityException) {
        null
    }
}
