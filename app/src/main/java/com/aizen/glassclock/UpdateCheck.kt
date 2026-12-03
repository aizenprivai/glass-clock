package com.aizen.glassclock

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Looks for a newer GitHub release. Runs only when the app is opened (never in the
 * background), at most every 6 h. Needs the repository to be public: a private one
 * answers 404 and the check stays silent.
 */
object UpdateCheck {

    private const val API = "https://api.github.com/repos/aizenprivai/glass-clock/releases/latest"
    private const val EVERY_MS = 6L * 3600_000L

    class Update(val version: String, val url: String)

    /** "v6.1" → 601, matching versionCode = X*100 + Y. */
    fun code(tag: String): Int? {
        val m = Regex("""v?(\d+)\.(\d+)""").find(tag) ?: return null
        return m.groupValues[1].toInt() * 100 + m.groupValues[2].toInt()
    }

    /** Blocking; call off the main thread. Null when up to date, offline, private repo, or checked recently. */
    fun check(c: Context, currentCode: Long, force: Boolean = false): Update? {
        val sp = c.getSharedPreferences("update", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - sp.getLong("checked", 0) < EVERY_MS) return cached(c, currentCode)
        return try {
            val conn = URL(API).openConnection() as HttpURLConnection
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            try {
                if (conn.responseCode != 200) return null
                val j = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val tag = j.getString("tag_name")
                // Direct APK link if present, else the release page.
                val assets = j.optJSONArray("assets")
                var url = j.getString("html_url")
                if (assets != null) for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.getString("name").endsWith(".apk")) url = a.getString("browser_download_url")
                }
                sp.edit().putLong("checked", now).putString("tag", tag).putString("url", url).apply()
                cached(c, currentCode)
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun cached(c: Context, currentCode: Long): Update? {
        val sp = c.getSharedPreferences("update", Context.MODE_PRIVATE)
        val tag = sp.getString("tag", null) ?: return null
        val url = sp.getString("url", null) ?: return null
        val code = code(tag) ?: return null
        return if (code > currentCode) Update(tag.removePrefix("v"), url) else null
    }
}
