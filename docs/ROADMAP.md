# Roadmap — Glass Clock as a full clock app

Approved by the user in Dec 2026. Glass Clock grows from widgets into an app that replaces HyperOS's Clock,
in the Glass style (`STYLE_PROMPT.md`), with Hyper Island support. Android first (Xiaomi 15T, HyperOS 3.0,
Android 16); iPhone later. Each phase ends with a report and the user's approval.

| Phase | Content | Status |
|---|---|---|
| **0. Foundations** | Build on Android 16 SDK (AGP 8.13, Kotlin 2.2), Compose for new screens, Robolectric + Roborazzi tests in CI, test builds for every branch, **Hyper Island probe** (developer screen) | Done — island confirmed on the phone (`HYPEROS.md`) |
| **1. Glass visual system** | Started early at the user's request: Glass Weather's glass cards, theme and photo sky ported; background chooser (Auto by time of day, or a fixed sky). 4-tab glass navigation, pills, round buttons, switches | Done (Robolectric screenshots; phone check pending) |
| **2. Reliable alarms** | Alarm model (days, label, sound, vibration, gradual volume, snooze, skip once), next-occurrence logic (tested across DST and time zones), `setAlarmClock()`, re-arm on boot / time change / update, full-screen Glass alarm screen, simulated dawn, backup alarm, **HyperOS reliability wizard** (autostart, battery, lock in recents, 2-min test alarm) | Built, tested in Robolectric; to test on the phone. Dawn plays on the ringing screen, not before it; "lock in recents" is explained, not checkable |
| **3. Timers, stopwatch, world, island** | Named parallel timers, presets, chained sequences; stopwatch with laps; world clocks with each city's sky; Live Updates / Hyper Island for timers, stopwatch and snooze, with actions; classic notification fallback | Built except chained sequences; to test on the phone |
| **4. Widgets and polish** | Widgets reuse the new state (next alarm, active timer), animations, accessibility, FR/EN | Partly: FR/EN done, widget clock tap opens the app; widget timer row not done |

Later, each with its own approval: weather-aware alarm and morning summary, wake-up missions, public holidays
(v2); sleep tab, smart wake window, ambient sounds (v3); iPhone with AlarmKit, Dynamic Island, WidgetKit (v4,
needs a Mac).

Deviations from the first plan: one Android module instead of Kotlin Multiplatform (rules kept pure in
`clock/domain/` so they can move later), JSON in device-protected preferences instead of Room (a few dozen
items, readable before the first unlock), 4 tabs (the sleep tab waits for v3).
