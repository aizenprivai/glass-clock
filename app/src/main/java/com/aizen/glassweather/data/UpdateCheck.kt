package com.aizen.glassweather.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Looks for a newer Glass Weather release on GitHub. The repository also holds Glass Clock, whose
 * release is the "latest" one, so this lists recent releases (GitHub doesn't sort them by date) and takes the highest `weather-v*`.
 * Runs only when the app is opened, at most every 6 h; offline or on error it stays silent.
 */
object UpdateCheck {
    private const val API = "https://api.github.com/repos/aizenprivai/glass-clock/releases?per_page=100"
    private const val EVERY_MS = 6L * 3600_000L
    private const val PREFIX = "weather-v"

    class Update(val version: String, val url: String, val code: Int)

    /** "weather-v1.6" → 160, matching versionCode = X*100 + Y*10. Null for other tags. */
    fun code(tag: String): Int? {
        if (!tag.startsWith(PREFIX)) return null
        val m = Regex("""^(\d+)\.(\d+)$""").find(tag.removePrefix(PREFIX)) ?: return null
        return m.groupValues[1].toInt() * 100 + m.groupValues[2].toInt() * 10
    }

    /** Newest weather release in a GitHub releases list (drafts and prereleases skipped). */
    fun newest(json: String): Update? {
        val a = JSONArray(json)
        var best: Update? = null
        for (i in 0 until a.length()) {
            val r = a.getJSONObject(i)
            if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue
            val tag = r.optString("tag_name")
            val c = code(tag) ?: continue
            if (best != null && best.code >= c) continue
            var url = r.optString("html_url")
            r.optJSONArray("assets")?.let { assets ->
                for (j in 0 until assets.length()) {
                    val asset = assets.getJSONObject(j)
                    if (asset.optString("name").endsWith(".apk")) url = asset.optString("browser_download_url")
                }
            }
            best = Update(tag.removePrefix(PREFIX), url, c)
        }
        return best
    }

    private fun sp(c: Context) = c.getSharedPreferences("update", Context.MODE_PRIVATE)

    /** Null when up to date, offline, or (unless [force]) checked recently and nothing new. */
    suspend fun check(c: Context, currentCode: Long, force: Boolean = false): Update? = withContext(Dispatchers.IO) {
        val p = sp(c)
        val now = System.currentTimeMillis()
        if (force || now - p.getLong("checked", 0) >= EVERY_MS) {
            runCatching { newest(Http.get(API)) }.onSuccess { u ->
                p.edit().putLong("checked", now).apply {
                    if (u != null) putString("version", u.version).putString("url", u.url).putInt("code", u.code)
                }.apply()
                p.edit().putBoolean("failed", false).apply()
            }.onFailure { p.edit().putBoolean("failed", true).apply() }
        }
        cached(c, currentCode)
    }

    /** The last network check failed (offline, rate limit…). */
    fun lastFailed(c: Context): Boolean = sp(c).getBoolean("failed", false)

    fun cached(c: Context, currentCode: Long): Update? {
        val p = sp(c)
        val code = p.getInt("code", 0)
        if (code <= currentCode) return null
        return Update(p.getString("version", null) ?: return null, p.getString("url", null) ?: return null, code)
    }

    /** "Later" on the banner: hide it until an even newer version comes. */
    fun dismiss(c: Context, code: Int) = sp(c).edit().putInt("dismissed", code).apply()
    fun dismissed(c: Context): Int = sp(c).getInt("dismissed", 0)
}
