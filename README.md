<p align="center">
  <img src="docs/banner.webp" alt="Glass Clock and Glass Weather" width="100%">
</p>

<p align="center">
  <b>Two free Android apps in frosted glass.</b> No ads, no account, no tracking.
</p>

<p align="center">
  <a href="https://github.com/aizenprivai/glass-clock/releases/latest"><img alt="Glass Clock release" src="https://img.shields.io/github/v/release/aizenprivai/glass-clock?filter=Glass%20Clock*&display_name=release&label=download&color=FFC85A&style=flat-square"></a>
  <a href="https://github.com/aizenprivai/glass-clock/releases/tag/weather-latest"><img alt="Glass Weather release" src="https://img.shields.io/github/v/release/aizenprivai/glass-clock?filter=weather-v*&display_name=tag&label=download&color=4FB3E8&style=flat-square"></a>
  <img alt="Android 12+" src="https://img.shields.io/badge/Android-12%2B-3DDC84?style=flat-square&logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0-7F52FF?style=flat-square&logo=kotlin&logoColor=white">
  <img alt="No ads, no tracking" src="https://img.shields.io/badge/ads%20%26%20tracking-none-555?style=flat-square">
</p>

<table>
<tr>
<td width="50%" valign="top" align="center">
  <img src="docs/icons/glass-clock.png" width="96" alt="Glass Clock icon"><br>
  <h3>Glass Clock</h3>
  Home-screen widgets: a frosted-glass clock card, weather and agenda.<br><br>
  <a href="https://github.com/aizenprivai/glass-clock/releases/latest"><b>⬇ Download</b></a> · <a href="#glass-clock">More</a>
</td>
<td width="50%" valign="top" align="center">
  <img src="docs/icons/glass-weather.png" width="96" alt="Glass Weather icon"><br>
  <h3>Glass Weather</h3>
  A full weather app: real sky photos, glass cards, hour-by-hour charts.<br><br>
  <a href="https://github.com/aizenprivai/glass-clock/releases/download/weather-latest/glass-weather.apk"><b>⬇ Download</b></a> · <a href="#glass-weather">More</a>
</td>
</tr>
</table>

---

## Glass Clock

<p align="center"><img src="docs/banner-clock.webp" alt="Glass Clock" width="100%"></p>

Native home-screen widgets: a frosted-glass clock card with matching weather and agenda cards.
Free, no KWGT. Kotlin, `AppWidgetProvider` + `RemoteViews`, one dependency (WorkManager).

<p align="center">
  <img src="docs/screens/clock-home.webp" width="31%" alt="On the home screen">
  <img src="docs/screens/clock-widgets.webp" width="62%" alt="Clock, weather and agenda widgets">
</p>
<p align="center">
  <img src="docs/screens/clock-themes.webp" width="48%" alt="Dark and light themes">
  <img src="docs/screens/clock-forecast.webp" width="23%" alt="Forecast screen">
</p>

### Features
- **Clock widget**: 4×2 card (adaptive 4×1 and 2×2): day, time, date, day-progress bar, 3 info rows.
- **Info rows** (per widget): weather, next alarm, battery/charging, sunrise/sunset, next calendar event.
- **Customise** (app → *Customize widget*, or long-press if the launcher supports it): Dark / Light /
  Material You theme, accent colour, card opacity, 12/24 h, date format, glass strength,
  light that follows the time of day.
- **Stylised liquid glass**: top sheen, luminous edge, inner glow, soft shadow (real blur is impossible
  in a widget).
- **Weather**: Open-Meteo (no key), automatic coarse location (no Play Services) or manual coordinates,
  low/high, day/night icons, "Rain in 20 min", optional rain alert notification.
- **Forecast screen**: now, next 12 hours, next 7 days, city name.
- **Glass Weather** widget (2×2): now, today's range, next 3 hours.
- **Glass Agenda** widget (4×2, resizable): next events of the week with calendar colours, all-day
  events, "now · until…"; follows calendar changes within seconds (content-change job, no polling).
- **Update check** on app open.

### Install
1. Download the APK from [Releases](https://github.com/aizenprivai/glass-clock/releases/latest).
2. Allow installs from unknown sources, install (updates install over the previous version).
3. Open Glass Clock → *Add widget* (or long-press home → Widgets → Glass Clock / Glass Weather / Glass Agenda).
4. HyperOS: App info → Battery → **No restrictions**, otherwise refreshes may be delayed.

<details>
<summary><b>Refresh, battery and limits</b></summary>

- Time/date: `TextClock`, ticks by itself.
- Everything else: a 15-min inexact non-wakeup alarm, a window alarm after midnight, a charging-constrained
  job (plug-in), system broadcasts (time zone, next alarm, boot) and the 30-min weather job.
  No foreground service, nothing runs while the screen is off.
- RemoteViews can't blur: the "glass" is a translucent tint.
- The widgets use system fonts: the HyperOS launcher ignores `@font` resources in RemoteViews.
- Unplugging and calendar edits show up on the next 15-min refresh.
- 15-min rain data is native over France/Central Europe and North America, interpolated elsewhere.
</details>

<details>
<summary><b>Build</b></summary>

`gradle assembleRelease` (Gradle 8.9, JDK 17, R8 on). Bumping `versionName` (`X.Y`, `versionCode` = `X*100+Y`)
and pushing to `main` publishes release `vX.Y` with its `CHANGELOG.md` section; other pushes publish
prerelease test builds. `app/debug.keystore` is a public key (password `android`), committed on purpose so
every build installs over the previous one.
</details>

---

## Glass Weather

<p align="center"><img src="docs/banner-weather.webp" alt="Glass Weather" width="100%"></p>

A separate Jetpack Compose app (branch [`glass-weather`](../../tree/glass-weather)): the weather of your
places over real sky photos that follow the weather and the time of day, in glass cards.

<p align="center">
  <img src="docs/screens/weather-home.webp" width="24%" alt="Home">
  <img src="docs/screens/weather-dusk.webp" width="24%" alt="Dusk sky">
  <img src="docs/screens/weather-night.webp" width="24%" alt="Night sky">
  <img src="docs/screens/weather-rain.webp" width="24%" alt="Rain on the glass">
</p>
<p align="center">
  <img src="docs/screens/weather-day.webp" width="24%" alt="Day detail with charts">
  <img src="docs/screens/weather-air.webp" width="24%" alt="Rain in 3 hours, air quality and pollen">
  <img src="docs/screens/weather-cities.webp" width="24%" alt="Cities">
  <img src="docs/screens/weather-settings.webp" width="24%" alt="Settings">
</p>

- **Skies**: CC0 photos for each weather and time of day, with rain, snow, fog and lightning on top,
  and raindrops on the glass when it rains.
- **Forecast**: now, rain in the next 3 hours, 48 hours, 5 and 16 days, detail tiles (UV, wind, humidity,
  pressure, sun, moon…), air quality and pollen.
- **Day detail**: tap a day for hour-by-hour temperature, rain, wind and UV charts.
- **Cities**: search, swipe between pages, reorder, current location.
- **Notifications** (opt-in): rain within ~30 min, morning summary at your chosen time.
- **Settings**: units, 12/24 h, sky animations, update check.

Download the APK from the [latest Glass Weather release](https://github.com/aizenprivai/glass-clock/releases/tag/weather-latest) (direct APK: [glass-weather.apk](https://github.com/aizenprivai/glass-clock/releases/download/weather-latest/glass-weather.apk))
(they're never marked "latest": that one is Glass Clock's). Full details in the
[Glass Weather README](../../tree/glass-weather#readme).

---

<sub>Weather data: [Open-Meteo.com](https://open-meteo.com) (CC BY 4.0). Inter font: SIL OFL (`docs/INTER-OFL.txt`).
Sky photos: CC0, from Wikimedia Commons (credits in the app and on the `glass-weather` branch).
APKs are built and published by GitHub Actions from this repository.</sub>
