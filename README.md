# Glass Clock

Native Android home-screen widgets: a frosted-glass clock card with matching weather and agenda cards.
Free, no KWGT, no ads, no analytics. Kotlin, `AppWidgetProvider` + `RemoteViews`, one dependency (WorkManager).

| Reference | Themes | Forecast | Weather widget | Agenda widget |
|---|---|---|---|---|
| <img src="docs/preview.png" width="180"> | <img src="docs/screens/themes.png" width="200"> | <img src="docs/screens/forecast.png" width="150"> | <img src="docs/screens/weather-widget.png" width="180"> | <img src="docs/screens/agenda.png" width="200"> |

## Features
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
- **Update check** on app open (needs the repository to be public).

## Install
1. Download the APK from [Releases](../../releases/latest).
2. Allow installs from unknown sources, install (updates install over the previous version).
3. Open Glass Clock → *Add widget* (or long-press home → Widgets → Glass Clock / Glass Weather / Glass Agenda).
4. HyperOS: App info → Battery → **No restrictions**, otherwise refreshes may be delayed.

## Build
`gradle assembleRelease` (Gradle 8.9, JDK 17, R8 on). Bumping `versionName` (`X.Y`, `versionCode` = `X*100+Y`)
and pushing to `main` publishes release `vX.Y` with its `CHANGELOG.md` section; other pushes publish
prerelease test builds. `app/debug.keystore` is a public key (password `android`), committed on purpose so
every build installs over the previous one.

## Refresh & battery
- Time/date: `TextClock`, ticks by itself.
- Everything else: a 15-min inexact non-wakeup alarm, a window alarm after midnight, a charging-constrained
  job (plug-in), system broadcasts (time zone, next alarm, boot) and the 30-min weather job.
  No foreground service, nothing runs while the screen is off.

## Limits
- RemoteViews can't blur: the "glass" is a translucent tint.
- The widgets use system fonts: the HyperOS launcher ignores `@font` resources in RemoteViews.
- Unplugging and calendar edits show up on the next 15-min refresh.
- 15-min rain data is native over France/Central Europe and North America, interpolated elsewhere.

Weather data: [Open-Meteo.com](https://open-meteo.com) (CC BY 4.0). Inter font: SIL OFL (`docs/INTER-OFL.txt`).
