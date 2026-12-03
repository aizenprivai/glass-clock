# Changelog — Glass Weather

Branch `glass-weather`. Bumping `versionName` publishes release `weather-vX.Y` with its `## X.Y`
section as notes (never marked "latest", that stays Glass Clock's); other pushes are test builds.

## 1.6
- Settings screen (⋮ → Settings): units for temperature, wind, precipitation, pressure and time
  format; sky animations; current location; notifications; updates; credits.
- Rain notification (opt-in): a heads-up about 30 min before rain starts, once per shower, with
  the amount expected in the first hour. Checked every ~30 min in the background.
- Morning summary (opt-in) at the time you choose (7:00 by default): condition, low → high, rain,
  and the wind when it's strong.
- Both follow your last known position (updated when you open the app), or your first city; no
  background location. Tapping one opens that place's page. The notification permission is asked
  only when you turn one on. HyperOS may delay them unless the app's battery saver is set to
  "No restrictions" (shortcut in Settings).
- Update check when the app opens (at most every 6 h, can be turned off): a banner offers the new
  version's APK; "Check now" in Settings.

## 1.5
- Day detail. Tap a day in the 5-day or 16-day card: its icon, name and temperature bar fly into
  the header of a full-screen page for that day (sky photo of its weather).
- Hour-by-hour charts for the next 7 days, with animated tabs: Temperature (curve coloured by
  temperature, feels-like dashed, min/max marked), Rain (chance and amount), Wind (speed, gusts,
  direction arrows every 3 h) and UV (bars by level). Night hours are shaded, a dotted line marks
  "now" on today. Drag a finger across a chart to read each hour.
- Strip of the 16 days at the top to switch day without going back; the page slides in the
  direction of travel. Beyond 7 days, the summary only (hourly data stops there).
- Summary tiles: rain total and peak chance, wind and gusts with direction, peak UV, sunrise and
  sunset with day length, the Moon's phase that day, average humidity.
- Back returns to the same city, at the same scroll position.
- The forecast now fetches 7 days of hourly data (was 48 h).

## 1.4
- Cities. "+" opens the city search (Open-Meteo geocoding, any language, results as you type);
  tap a result to add it and land on its page. "⋮ → Manage cities" opens the list.
- City list: "Current location" with a switch (asks for the permission if needed), then your
  cities with their current weather. Hold the handle and drag to reorder; swipe a city away to
  remove it, with Undo. Tap a city to open its page.
- Swipe between pages on the home screen; the page dots follow the order of the list. Coming
  back from the list keeps the page you were on.
- Works without location too: turn it off, or decline the permission and "Choose a city instead".
- The city list slides in from the right; back slides it away.

## 1.3
- Detail tiles in glass, two by two:
  - UV index with its level and a coloured scale, plus today's peak;
  - wind compass whose arrow swings to the direction with a spring, speed, gusts;
  - humidity bar and dew point;
  - pressure gauge with a springy needle and the 3-hour trend (rising, falling, steady);
  - sun arc with the sun at its place between sunrise and sunset, and the day length;
  - moon drawn at its real phase, lit percentage, days to the next full moon;
  - feels like, rain in the last 24 h and expected in the next 24 h, visibility.
- "Rain, next 3 hours" card when rain is coming or falling: "Rain in 45 min" / "Rain stops in
  20 min" and 15-minute bars that grow in.
- Air quality card: European AQI with its band and gauge, PM2.5, PM10, NO₂, O₃, and pollen by
  kind (grass, birch, alder, mugwort, ragweed, olive) with a four-step level, in Europe.

## 1.2
- The sky is now a real photo for the weather (clear, partly cloudy, overcast, rain, storm, fog,
  snow, clear night, sunset), all CC0 from Wikimedia Commons. It drifts and zooms very slowly,
  faster in strong wind, and crossfades to night (graded darker and bluer, or a starry photo for
  clear nights) and to a sunset on clear evenings, following the place's own sunrise/sunset.
- Rain is drawn over it in three depths, thinner and subtler; soft near snowflakes; drifting fog;
  lightning with flash and bolt. Bright photos get a light veil so white text stays readable.
- Fixes the 1.1 sky on the Xiaomi 15T (square blocks, vertical seams, brown tint) and its lag: the
  GPU shader is gone; drawing a photo costs almost nothing.
- Droplets on the glass cards are recorded once; only the few sliding ones redraw each frame.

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
