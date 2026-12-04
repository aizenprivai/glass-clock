<p align="center">
  <img src="docs/banner-weather.webp" alt="Glass Weather" width="100%">
</p>

<p align="center">
  <img src="docs/icons/glass-weather.png" width="88" alt="Glass Weather icon"><br>
  <b>Real skies. Glass cards. Every detail.</b><br>
  A free Android weather app: no ads, no account, no tracking.
</p>

<p align="center">
  <a href="https://github.com/aizenprivai/glass-clock/releases/tag/weather-latest"><img alt="Download" src="https://img.shields.io/github/v/release/aizenprivai/glass-clock?filter=weather-v*&display_name=tag&label=download&color=4FB3E8&style=flat-square"></a>
  <img alt="Android 12+" src="https://img.shields.io/badge/Android-12%2B-3DDC84?style=flat-square&logo=android&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack-Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white">
  <img alt="Open-Meteo" src="https://img.shields.io/badge/data-Open--Meteo-FF8C42?style=flat-square">
  <img alt="No ads, no tracking" src="https://img.shields.io/badge/ads%20%26%20tracking-none-555?style=flat-square">
</p>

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

## Features

**Sky**
- Real CC0 sky photos for each weather and time of day (dawn, day, dusk, night), with a slow drift.
- Rain, snow, fog and lightning drawn on top; raindrops on the glass cards when it rains.

**Forecast**
- Now: temperature, condition, high/low, feels like, air-quality pill.
- Rain in the next 3 hours, minute by minute (15-min data), when rain is coming.
- Next 48 hours with a self-drawing temperature curve; 5 and 16 days with temperature range bars.
- Detail tiles: UV, wind compass, humidity, pressure and trend, sun, moon phase, feels like,
  precipitation, visibility. Air quality (AQI, PM2.5, PM10, NO₂, O₃) and pollen.

**Day detail**
- Tap a day: its icon, name and bar fly into a full-screen page for that day.
- Hour-by-hour charts up to 7 days ahead, with animated tabs: temperature (feels-like dashed), rain
  (chance and amount), wind (speed, gusts, direction), UV. Drag a finger to read each hour.
- Summary: rain, wind, UV, sunrise and sunset, moon phase, average humidity.

**Cities**
- Search any city (any language), swipe between pages, reorder by dragging, swipe to remove with Undo.
- Optional current location (approximate, no Play Services).

**Notifications** (opt-in)
- Rain starting within ~30 min, once per shower.
- Morning summary at the time you choose.
- Both for your last known position or your first city; no background location.

**Settings**
- Units (°C/°F, km/h, m/s, mph, kn, mm/in, hPa/inHg/mmHg), 12/24 h, sky animations,
  update check (a banner offers each new version's APK).

Not available: official weather warnings (Open-Meteo's free API doesn't provide them).

## Install
1. Download the APK from the [latest Glass Weather release](https://github.com/aizenprivai/glass-clock/releases/tag/weather-latest) (direct APK: [glass-weather.apk](https://github.com/aizenprivai/glass-clock/releases/download/weather-latest/glass-weather.apk))
   (they're never marked "latest": that one is Glass Clock's).
2. Allow installs from unknown sources and install; updates install over the previous version.
3. For on-time notifications on HyperOS: App info → Battery saver → **No restrictions**.

## Build
`gradle testDebugUnitTest assembleRelease` (Gradle 8.9, JDK 17). Compose is pinned to the BOM
2024.12.01, the last line that builds with compileSdk 35 / AGP 8.7. Bumping `versionName` publishes
release `weather-vX.Y` with its `CHANGELOG.md` section. See [`CHANGELOG.md`](CHANGELOG.md).

## Also in this repository
<a href="../../tree/main#readme"><img src="docs/icons/glass-clock.png" width="48" align="left" alt="Glass Clock icon"></a>
**[Glass Clock](../../tree/main#readme)**: frosted-glass home-screen widgets (clock, weather, agenda).
<br clear="left">

## Credits
- Weather data: [Open-Meteo.com](https://open-meteo.com) (CC BY 4.0).
- Sky photos: CC0 photos from Wikimedia Commons; authors and links in
  [`app/src/main/assets/CREDITS.md`](app/src/main/assets/CREDITS.md).
- Inter font: SIL Open Font License.
