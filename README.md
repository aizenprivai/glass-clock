# Glass Weather

> Branch `glass-weather` of the Glass Clock repository: a separate weather app
> (`com.aizen.glassweather`) that installs next to Glass Clock. Glass Clock itself lives on `main`.

A full weather app with an animated sky, built with Kotlin and Jetpack Compose.
No account, no ads, no analytics. Data: [Open-Meteo](https://open-meteo.com) (CC BY 4.0).

## Features
- Animated sky for the place's own time: dawn/day/dusk/night colours, sun on its arc, moon and
  stars, cloud layers, rain, snow, fog, lightning.
- Now: temperature, condition, high/low, feels like.
- Next 48 hours with a self-drawing temperature curve and rain chances.
- 16 days with temperature range bars and per-day details.
- Pull to refresh, offline cache, approximate location.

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
