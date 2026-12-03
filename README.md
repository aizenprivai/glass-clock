# Glass Weather

> Branch `glass-weather` of the Glass Clock repository: a separate weather app
> (`com.aizen.glassweather`) that installs next to Glass Clock. Glass Clock itself lives on `main`.

A full weather app with an animated sky, built with Kotlin and Jetpack Compose.
No account, no ads, no analytics. Data: [Open-Meteo](https://open-meteo.com) (CC BY 4.0).

## Features
- Real sky photos (CC0) matching the weather and time of day, with rain, snow, fog and lightning
  drawn over them, and raindrops on the glass cards when it rains.
- Now: temperature, condition, high/low, feels like, air quality; rain in the next 3 hours.
- Next 48 hours with a self-drawing temperature curve and rain chances; 5 and 16 days with
  temperature range bars.
- Detail tiles: UV, wind, humidity, pressure, sun, moon, feels like, precipitation, visibility;
  air quality and pollen.
- Day detail: tap a day for hour-by-hour charts (temperature, rain, wind, UV) up to 7 days ahead.
- Cities: search, swipe between pages, reorder, current location.
- Settings: units (°C/°F, km/h, m/s, mph, kn, mm/in, hPa/inHg/mmHg, 12/24 h), sky animations.
- Notifications (opt-in): rain starting within ~30 min, and a morning summary at the time you
  choose, both for your last known position (or your first city). They run with WorkManager; on
  HyperOS set the app's battery saver to "No restrictions" for on-time alerts.
- Update check when the app opens (at most every 6 h): a banner offers the new APK.
- Pull to refresh, offline cache, approximate location. No account, no ads, no tracking.

Not available: official weather warnings (Open-Meteo's free API doesn't provide them).

## Install
Download `glass-weather-X.Y.apk` from the `weather-v…` releases on the
[Releases page](../../releases) (they're not the "latest" release, which is Glass Clock).

## Build
`gradle testDebugUnitTest assembleRelease` (Gradle 8.9, JDK 17). Compose is pinned to the BOM
2024.12.01, the last line that builds with compileSdk 35 / AGP 8.7. See `CHANGELOG.md`.

## Photo credits

The sky backgrounds are CC0 photos from Wikimedia Commons; authors and links are in
[`app/src/main/assets/CREDITS.md`](app/src/main/assets/CREDITS.md).
