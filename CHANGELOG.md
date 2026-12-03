# Changelog — Glass Weather

Branch `glass-weather`. Bumping `versionName` publishes release `weather-vX.Y` with its `## X.Y`
section as notes (never marked "latest", that stays Glass Clock's); other pushes are test builds.

## 1.1
- Realistic sky (Android 13+): the whole sky is now drawn by the GPU — volumetric clouds that
  slowly change shape, lit by the sun with bright tops, shaded bases and silver linings; sun glow
  behind them; moon with maria; fine rain streaks at three depths; soft snow; low fog; lightning
  that lights the clouds from inside. Older phones (or a GPU that refuses the shader) keep the
  previous drawing.
- New home layout in the style of the system weather apps: huge ultra-thin temperature that fades
  towards its base, place name on the left with page dots and a location arrow, condition with
  high/low, air-quality pill with a leaf coloured by the level, "+" and "⋮" at the top.
- Water droplets sit on the glass cards when it rains (more when it pours); a few slide down.
- 5-day forecast card right under the hero; 48 hours and 16 days below it.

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
