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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.aizen.glassclock.R
import com.aizen.glassclock.ui.components.LocalRain
import com.aizen.glassclock.ui.components.glass
import com.aizen.glassclock.ui.sky.SkyBackground
import com.aizen.glassclock.ui.sky.Backdrop
import com.aizen.glassclock.ui.theme.Amber
import com.aizen.glassclock.ui.theme.GlassClockTheme
import com.aizen.glassclock.ui.theme.LocalReduceMotion
import com.aizen.glassclock.ui.theme.TextDim
import com.aizen.glassclock.ui.theme.TextFaint

/**
 * Developer screen for the Hyper Island probe (Phase 0), in Glass Weather's style: a live sky
 * (background chosen by the user) behind glass sections. Shows what the system reports about Live Updates and
 * posts test notifications, so the user can report what HyperOS displays.
 */
class IslandProbeActivity : ComponentActivity() {

    /** Bumped on resume so the status lines re-read the system after a trip to the settings. */
    private var refresh by mutableIntStateOf(0)

    /** Background chosen by the user (saved; Auto = follows the time of day). */
    private var backdrop by mutableStateOf(Backdrop.AUTO)

    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backdrop = Backdrop.load(this)
        // System "remove animations" (animator scale 0): sky and drops show a still frame.
        val still = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        setContent {
            GlassClockTheme {
                CompositionLocalProvider(LocalReduceMotion provides still) { Screen(refresh) }
            }
        }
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
        val scene = backdrop.scene()
        val yes = stringResource(R.string.island_yes)
        val no = stringResource(R.string.island_no)

        Box(Modifier.fillMaxSize()) {
            SkyBackground(scene.sky, scene.time, Modifier.fillMaxSize(), intensity = scene.intensity)
            CompositionLocalProvider(LocalRain provides scene.rain) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.island_back), tint = Color.White)
                        }
                        Text(stringResource(R.string.island_title), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            stringResource(R.string.island_intro), style = MaterialTheme.typography.bodyMedium,
                            color = TextDim, modifier = Modifier.padding(horizontal = 6.dp),
                        )
                        Section(stringResource(R.string.bg_section)) {
                            BackdropChoice(backdrop) { picked ->
                                backdrop = picked
                                Backdrop.save(this@IslandProbeActivity, picked)
                            }
                        }
                        Section(stringResource(R.string.island_system)) {
                            Value(stringResource(R.string.island_android), "${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
                            Line()
                            Value(stringResource(R.string.island_hyperos), hyperOsVersion())
                            Line()
                            Value(stringResource(R.string.island_device), "${Build.MANUFACTURER} ${Build.MODEL}")
                            Line()
                            Value(stringResource(R.string.island_notifications), if (notifOk) yes else no)
                            Line()
                            Value(
                                stringResource(R.string.island_promotion),
                                when (promo) {
                                    IslandNotifications.PromotionStatus.ALLOWED -> yes
                                    IslandNotifications.PromotionStatus.BLOCKED -> no
                                    IslandNotifications.PromotionStatus.UNSUPPORTED -> stringResource(R.string.island_unsupported)
                                },
                            )
                        }
                        Section(stringResource(R.string.island_tests)) {
                            if (!notifOk) {
                                Action(stringResource(R.string.island_allow), null) { askForNotifications() }
                                Line()
                            }
                            Action(stringResource(R.string.island_btn_live), stringResource(R.string.island_live_sub)) {
                                report(IslandNotifications.postLiveUpdate(this@IslandProbeActivity, 5))
                            }
                            Line()
                            Action(stringResource(R.string.island_btn_classic), stringResource(R.string.island_classic_sub)) {
                                report(IslandNotifications.postClassic(this@IslandProbeActivity, 5))
                            }
                            Line()
                            Action(stringResource(R.string.island_btn_stop), null) {
                                IslandNotifications.cancelAll(this@IslandProbeActivity)
                            }
                            Line()
                            Action(stringResource(R.string.island_btn_settings), null) { openPromotionSettings() }
                        }
                        Section(stringResource(R.string.island_report)) {
                            Text(
                                stringResource(R.string.island_report_text), style = MaterialTheme.typography.bodyMedium,
                                color = Color.White, modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    /** Small uppercase title above a glass block (Glass Weather's settings sections). */
    @Composable
    private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
        Text(
            title.uppercase(), style = MaterialTheme.typography.labelMedium, color = TextDim,
            modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 2.dp),
        )
        Column(Modifier.fillMaxWidth().glass(), content = content)
    }

    @Composable
    private fun Line() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color(0x1AFFFFFF))

    /** "Background" row: shows the current choice; tapping it drops the list down under it. */
    @Composable
    private fun BackdropChoice(current: Backdrop, onPick: (Backdrop) -> Unit) {
        var open by remember { mutableStateOf(false) }
        Box {
            Row(
                Modifier.fillMaxWidth().clickable { open = true }.heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.bg_title), style = MaterialTheme.typography.bodyLarge, color = Color.White,
                    modifier = Modifier.weight(1f))
                Text(stringResource(current.label), style = MaterialTheme.typography.bodyLarge, color = Amber)
            }
            DropdownMenu(open, onDismissRequest = { open = false }, modifier = Modifier.align(Alignment.TopEnd)) {
                Backdrop.entries.forEach { b ->
                    DropdownMenuItem(
                        text = { Text(stringResource(b.label), color = if (b == current) Amber else Color.Unspecified) },
                        onClick = {
                            open = false
                            onPick(b)
                        },
                    )
                }
            }
        }
    }

    /** Read-only row: label on the left, value in amber. */
    @Composable
    private fun Value(title: String, value: String) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(value, style = MaterialTheme.typography.bodyLarge, color = Amber)
        }
    }

    /** Tappable row: title (amber, it's an action) and an optional explanation under it. */
    @Composable
    private fun Action(title: String, sub: String?, onClick: () -> Unit) {
        Column(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Amber)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = TextFaint)
        }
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
