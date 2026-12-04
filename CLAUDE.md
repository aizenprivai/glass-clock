# CLAUDE.md — Glass Clock (Android clock app + home-screen widgets)

## Goal
Glass Clock started as a **native Android app whose only purpose was home-screen widgets** (frosted-glass
clock, weather and agenda cards, v1–7). Since Dec 2026 it is becoming a **full clock app** that replaces
HyperOS's Clock: alarms, timers, stopwatch, world clocks, with **Hyper Island** support, in the Glass style
(`docs/STYLE_PROMPT.md`). Plan and phases: `docs/ROADMAP.md`. iPhone comes later (logic kept platform-free
so it can be extracted).
Free, no ads, no account, no tracking. APK built by **GitHub Actions** and downloaded from the phone.

Target device: Xiaomi 15T, **HyperOS 3.0 (Android 16)**. minSdk 31, targetSdk/compileSdk 36.
Language: **Kotlin**. Widgets: classic `AppWidgetProvider` + `RemoteViews` (no Glance). App screens: **Jetpack
Compose** (new screens only; the existing View-based settings screens stay until replaced).

## Clock app layout
`clock/domain` (pure rules: `AlarmSchedule`, timers, stopwatch), `clock/data` (`ClockStore`: JSON in
device-protected prefs, StateFlows; `Cities`), `clock/alarm` (scheduler, receivers, `RingService`, `Ringer`,
`AlarmActivity`), `clock/live` (Live Update notifications, actions, `Timers`/`Stopwatches`), `clock/ui`
(`ClockActivity` = launcher, one file per tab, settings, reliability). `MainActivity` is now the widget screen.

## Working agreement (set by the user)
- Work in phases (`docs/ROADMAP.md`); each ends with a report (done, tested, missing, known bugs) and the
  user's approval before the next one starts. Ask before adding/removing features or big dependencies.
- Never claim something works without testing it; say what was only tested in Robolectric vs on the phone.
- Hyper Island / HyperOS findings go in `docs/HYPEROS.md`.
- App screens reuse **Glass Weather's UI** (branch `glass-weather`): `ui/theme`, `ui/components` (glass card,
  raindrops), `ui/sky` (photo sky). The background is the user's choice (`ui/sky/Backdrop.kt`), not the weather.
- Dependencies: keep them few. Allowed so far: WorkManager, androidx.core, Compose (BOM, incl. material-icons-core), activity-compose;
  tests: JUnit, Robolectric, Roborazzi.

The sections below are the original widget spec; they still apply to the widgets.

## Visual spec (match exactly)
Widget = 4×2 cells, full width, sits above two 2×2 folders on a light-sky wallpaper.
Design reference: `docs/preview.png` (add it if available).

Card:
- Rounded rectangle, corner radius **28dp**, fill `#A61C1E24` (dark translucent), 1dp stroke `#28FFFFFF`.
- Real blur is impossible in RemoteViews → translucent tint only.
- Padding 18dp.

Left column (~62% width):
- Day name, UPPERCASE, 12sp, semibold, color `#FFC85A` (amber accent) → `TextClock` format `EEEE`, `android:textAllCaps="true"`.
- Time `HH:mm`, ~72sp, bold, white, letterSpacing -0.04 → `TextClock` (format12Hour and format24Hour both `HH:mm`).
- Date `d MMMM`, 14sp, medium, `#96FFFFFF` → `TextClock`.
- Day-progress bar: horizontal `ProgressBar`, 3dp tall, max 1440, progress = minutes since midnight,
  progress color `#FFC85A`, track `#28FFFFFF` (custom layer-list drawable, rounded).

Divider: 1dp wide vertical line `#2DFFFFFF`, 70% height.

Right column (3 rows, each = small amber icon + value 17sp bold white + label 10sp `#96FFFFFF`):
1. Weather: `11°` / `Partly cloudy`
2. Next alarm: `07:00` / `Next alarm` (`--:--` if none)
3. Battery: `74%` / `Battery` or `Charging`

Icons: vector drawables (cloud, alarm, bolt), tint `#FFC85A`, 14dp.

Font: Inter (OFL). Put `inter_bold.ttf`, `inter_semibold.ttf`, `inter_medium.ttf` in `res/font/` and reference with
`android:fontFamily="@font/..."` — supported in RemoteViews on API 31+. If it fails on device, fall back to
`sans-serif-medium` / `sans-serif-black`.

## Data & updates
- Time/day/date: `TextClock` → updates itself, no code needed.
- Progress bar + battery: update via `AlarmManager.setExact`-free approach → schedule `setWindow` / inexact repeating every
  15 min **plus** refresh on `ACTION_POWER_CONNECTED`, `ACTION_POWER_DISCONNECTED`, `ACTION_TIME_CHANGED`,
  `ACTION_TIMEZONE_CHANGED`, `ACTION_DATE_CHANGED` (manifest receivers allowed for these).
  Battery level: `BatteryManager.getIntProperty(BATTERY_PROPERTY_CAPACITY)`, charging via `isCharging`.
- Next alarm: `AlarmManager.nextAlarmClock?.triggerTime`, refresh on `AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED`.
- Weather (v2, optional): Open-Meteo API (no key) `https://api.open-meteo.com/v1/forecast?latitude=..&longitude=..&current=temperature_2m,weather_code`.
  Coordinates entered once in the app's main activity (saved in SharedPreferences); fetched by WorkManager every 30 min.
  Map WMO weather_code → short label. If no coords set, show `--°` / `Set location`.
  If adding WorkManager, that's the only allowed extra dependency.

Taps (PendingIntent):
- Time → system clock app (`AlarmClock.ACTION_SHOW_ALARMS`).
- Battery row → `Intent.ACTION_POWER_USAGE_SUMMARY`.
- Weather row → open the app's activity.

Main activity: minimal dark screen — preview text, "add widget" button using
`AppWidgetManager.requestPinAppWidget`, lat/lon fields for weather.

Widget provider info (`res/xml/glass_clock_info.xml`): targetCellWidth 4, targetCellHeight 2,
minWidth 250dp, minHeight 110dp, resizeMode horizontal|vertical, `widgetCategory home_screen`,
`previewLayout` = the widget layout, `updatePeriodMillis` 1800000.

## Project layout
```
settings.gradle.kts
build.gradle.kts
gradle.properties
gradle/wrapper/ (wrapper jar + properties, Gradle 8.9+)
gradlew, gradlew.bat
app/build.gradle.kts            # AGP 8.5+, Kotlin 2.0+, namespace com.aizen.glassclock
app/src/main/AndroidManifest.xml
app/src/main/java/com/aizen/glassclock/{GlassClockWidget.kt, MainActivity.kt, WidgetUpdater.kt}
app/src/main/res/layout/widget_glass_clock.xml
app/src/main/res/drawable/{card_bg.xml, progress_amber.xml, ic_cloud.xml, ic_alarm.xml, ic_bolt.xml}
app/src/main/res/font/
app/src/main/res/xml/glass_clock_info.xml
.github/workflows/build.yml
```
If the Gradle wrapper jar can't be generated locally, the workflow should use `gradle/actions/setup-gradle` with
`gradle-version: 8.9` and run `gradle assembleDebug` instead of `./gradlew`.

## CI — `.github/workflows/build.yml`
```yaml
name: Build APK
on:
  push:
    branches: [main]
  workflow_dispatch:
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '17' }
      - uses: gradle/actions/setup-gradle@v4
        with: { gradle-version: '8.9' }
      - run: gradle assembleDebug --no-daemon
      - uses: actions/upload-artifact@v4
        with:
          name: glass-clock-apk
          path: app/build/outputs/apk/debug/*.apk
      - name: Publish release (easy phone download)
        uses: softprops/action-gh-release@v2
        with:
          tag_name: build-${{ github.run_number }}
          files: app/build/outputs/apk/debug/*.apk
        env:
          GITHUB_TOKEN: ${{ secrets.GITHUB_TOKEN }}
```
Add `permissions: contents: write` at job level for the release step.
Releases are easier than artifacts on mobile (artifacts download as zip and need login).

## Workflow for Claude
1. The repo exists (`aizenprivai/glass-clock`). Glass Weather lives on the `glass-weather` branch.
2. Work on the session's branch; every pushed branch gets a test build (pre-release). Official
   releases only come from `main` when `versionName` is bumped.
   Local checks: `gradle testDebugUnitTest lintDebug assembleRelease` (Robolectric tests, no device);
   `gradle recordRoborazziDebug` writes screen captures to `app/build/outputs/roborazzi/`.
3. Watch the run: `gh run watch` / `gh run view --log-failed`; fix and re-push until green.
4. Give the user the release URL: `https://github.com/aizenprivai/glass-clock/releases/latest`.
5. Install on phone: download APK → allow install from unknown sources → long-press home → Widgets → Glass Clock.

## Constraints
- (Widgets) Only RemoteViews-compatible views: FrameLayout, LinearLayout, RelativeLayout, TextView, TextClock, ImageView, ProgressBar.
- No custom views, no ConstraintLayout in the widget layout.
- HyperOS kills background work aggressively → widgets never rely on a foreground service; TextClock + broadcasts + periodic refresh only.
  Alarms use `AlarmManager.setAlarmClock()` (exempt from Doze); live timers use self-counting chronometer
  notifications / Android 16 Live Updates, not a polling service.
- Keep it battery-friendly. No ads, no analytics, no internet permission unless weather is enabled.

## User
French-speaking tinkerer, likes low-level/CLI, direct technical tone. Phone: Xiaomi 15T. Reply in the user's language.
