# Changelog — Glass Weather

Branch `glass-weather`. Bumping `versionName` publishes release `weather-vX.Y` with its `## X.Y`
section as notes (never marked "latest", that stays Glass Clock's); other pushes are test builds.

## 1.0
- First version of Glass Weather, a full weather app that installs next to Glass Clock.
- Animated sky behind everything, drawn live for the place's own time: dawn, day, dusk and night
  colours; the sun travels along an arc from sunrise to sunset; moon and twinkling stars at night;
  drifting cloud layers; rain slanted by the wind; snow; fog; lightning in storms.
- Big temperature that counts up, condition, today's high/low and "feels like".
- Next 48 hours: icons, rain chance, and a temperature curve that draws itself.
- 16-day forecast with range bars on a common scale (coloured by temperature, growing in one after
  the other); tap a day for rain, wind, UV, sunrise and sunset.
- Pull to refresh, offline cache (last forecast shown instantly), compact header when scrolling.
- Approximate location only (no GPS precision); data from Open-Meteo, no account, no ads.
- Entrance animations are skipped when the system's "remove animations" is on.
