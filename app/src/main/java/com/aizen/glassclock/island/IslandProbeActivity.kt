package com.aizen.glassclock.island

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.aizen.glassclock.R
import com.aizen.glassclock.ui.GlassButton
import com.aizen.glassclock.ui.GlassPanel
import com.aizen.glassclock.ui.GlassType
import com.aizen.glassclock.ui.SkyBackdrop

/**
 * Developer screen for the Hyper Island probe (Phase 0). Shows what the system reports about Live
 * Updates and posts test notifications, so the user can report what HyperOS displays.
 */
class IslandProbeActivity : ComponentActivity() {

    /** Bumped on resume so the status lines re-read the system after a trip to the settings. */
    private var refresh by mutableIntStateOf(0)

    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { SkyBackdrop { Screen(refresh) } }
    }

    override fun onResume() {
        super.onResume()
        refresh++
    }

    @Composable
    private fun Screen(@Suppress("UNUSED_PARAMETER") refreshKey: Int) {
        // Covers both the runtime permission (Android 13+) and the user's per-app switch.
        val notifOk = NotificationManagerCompat.from(this).areNotificationsEnabled()
        val promo = IslandNotifications.promotionStatus(this)
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.island_title), style = GlassType.Heading)
            Text(stringResource(R.string.island_intro), style = GlassType.Secondary)

            GlassPanel(Modifier.fillMaxWidth(), title = stringResource(R.string.island_system)) {
                Line(R.string.island_android, "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                Line(R.string.island_hyperos, hyperOsVersion())
                Line(R.string.island_device, "${Build.MANUFACTURER} ${Build.MODEL}")
                Line(
                    R.string.island_notifications,
                    stringResource(if (notifOk) R.string.island_yes else R.string.island_no),
                )
                Line(
                    R.string.island_promotion,
                    stringResource(
                        when (promo) {
                            IslandNotifications.PromotionStatus.ALLOWED -> R.string.island_yes
                            IslandNotifications.PromotionStatus.BLOCKED -> R.string.island_no
                            IslandNotifications.PromotionStatus.UNSUPPORTED -> R.string.island_unsupported
                        },
                    ),
                )
            }

            GlassPanel(Modifier.fillMaxWidth(), title = stringResource(R.string.island_tests)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!notifOk) {
                        GlassButton(stringResource(R.string.island_allow), Modifier.fillMaxWidth(), primary = true) {
                            askForNotifications()
                        }
                    }
                    GlassButton(stringResource(R.string.island_btn_live), Modifier.fillMaxWidth(), primary = notifOk) {
                        report(IslandNotifications.postLiveUpdate(this@IslandProbeActivity, 5))
                    }
                    GlassButton(stringResource(R.string.island_btn_classic), Modifier.fillMaxWidth()) {
                        report(IslandNotifications.postClassic(this@IslandProbeActivity, 5))
                    }
                    GlassButton(stringResource(R.string.island_btn_stop), Modifier.fillMaxWidth()) {
                        IslandNotifications.cancelAll(this@IslandProbeActivity)
                    }
                    GlassButton(stringResource(R.string.island_btn_settings), Modifier.fillMaxWidth()) {
                        openPromotionSettings()
                    }
                }
            }

            GlassPanel(Modifier.fillMaxWidth(), title = stringResource(R.string.island_report)) {
                Text(stringResource(R.string.island_report_text), style = GlassType.Body)
            }
        }
    }

    @Composable
    private fun Line(label: Int, value: String) {
        Text(stringResource(R.string.island_line, stringResource(label), value), style = GlassType.Body, modifier = Modifier.padding(vertical = 2.dp))
    }

    /** Runtime permission on Android 13+; before that (or once refused) the app's notification page. */
    private fun askForNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
            )
        }
    }

    private fun report(posted: Boolean) {
        val msg = if (posted) R.string.island_posted else R.string.island_blocked
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    /** Android 16 has a per-app "Live Updates" page; older systems get the app's notification page. */
    private fun openPromotionSettings() {
        val action = if (Build.VERSION.SDK_INT >= 36) {
            Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS
        } else {
            Settings.ACTION_APP_NOTIFICATION_SETTINGS
        }
        val intent = Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        try {
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
            )
        }
    }

    /** HyperOS version from Xiaomi's system properties ("OS3.0.311.0..."), or "—" elsewhere. */
    private fun hyperOsVersion(): String {
        val name = sysProp("ro.mi.os.version.name")
        val inc = sysProp("ro.mi.os.version.incremental")
        return listOf(name, inc).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "—" }
    }

    // Reading Xiaomi's version property needs the hidden SystemProperties class; display only.
    @android.annotation.SuppressLint("PrivateApi")
    private fun sysProp(key: String): String = try {
        Class.forName("android.os.SystemProperties")
            .getMethod("get", String::class.java)
            .invoke(null, key) as String
    } catch (_: Exception) {
        ""
    }
}
