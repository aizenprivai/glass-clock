# Glass Clock

Native Android home-screen widget: a frosted-glass clock card (4×2). Free, no KWGT, no ads, no analytics.

| Reference | Layout render (layoutlib) |
|---|---|
| <img src="docs/preview.png" width="260"> | <img src="docs/render.png" width="260"> |

- **Time / day / date**: `TextClock`, ticks by itself.
- **Day progress, battery, next alarm**: refreshed by a 15-min inexact, non-wakeup alarm + system broadcasts
  (time/timezone change, next alarm change, boot).
- **Weather** (optional): Open-Meteo, no API key, every 30 min via WorkManager. Location is either automatic
  (coarse network/GPS fix via the platform `LocationManager`, no Play Services) or lat/lon typed in the app.
  Grant location *All the time* so it follows you while the app is closed; otherwise it updates when you open the app.
- **Glass Weather** widget (2×2): now, today's range, next 3 hours.
- **Taps**: time/alarm → clock app, battery → battery usage, weather → app settings.

## Install
1. Download the APK from [Releases](../../releases/latest).
2. Allow installs from unknown sources, install.
3. Open Glass Clock → *Add widget* (or long-press home → Widgets → Glass Clock).
4. HyperOS: App info → Battery → **No restrictions**, otherwise refreshes may be delayed.

## Build
`gradle assembleDebug` (Gradle 8.9, JDK 17) or `./gradlew assembleDebug`. CI builds every push to `main`
and publishes a release `build-N`. `app/debug.keystore` is a public debug key, committed on purpose so
each CI build installs over the previous one.

## Limits
- RemoteViews can't blur: the "glass" is a translucent tint.
- The widget uses system fonts (`sans-serif-black` / `sans-serif-medium`): the HyperOS launcher ignores
  `@font` resources in RemoteViews. Inter is still used inside the app.
- Android 8+ no longer delivers `POWER_CONNECTED/DISCONNECTED` and `DATE_CHANGED` to manifest receivers:
  a charging-constrained WorkManager job catches plug-in and a window alarm handles midnight. Unplugging
  still follows the 15-min refresh.

Inter font: SIL Open Font License (`docs/INTER-OFL.txt`).
