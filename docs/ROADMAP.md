# Roadmap — Glass Clock as a full clock app

Approved by the user in Dec 2026. Glass Clock grows from widgets into an app that replaces HyperOS's Clock,
in the Glass style (`STYLE_PROMPT.md`), with Hyper Island support. Android first (Xiaomi 15T, HyperOS 3.0,
Android 16); iPhone later. Each phase ends with a report and the user's approval.

| Phase | Content | Status |
|---|---|---|
| **0. Foundations** | Build on Android 16 SDK (AGP 8.13, Kotlin 2.2), Compose for new screens, Robolectric + Roborazzi tests in CI, test builds for every branch, **Hyper Island probe** (developer screen) | Done — waiting for the phone report |
| **1. Glass visual system** | Started early at the user's request: Glass Weather's glass cards, theme and photo sky ported; background chooser (Auto by time of day, or a fixed sky). Left: 5-tab glass navigation, buttons and pills for the clock screens | In progress |
| **2. Reliable alarms** | Alarm model (days, label, sound, vibration, gradual volume, snooze, skip once), next-occurrence logic (tested across DST and time zones), `setAlarmClock()`, re-arm on boot / time change / update, full-screen Glass alarm screen, simulated dawn, backup alarm, **HyperOS reliability wizard** (autostart, battery, lock in recents, 2-min test alarm) | Planned |
| **3. Timers, stopwatch, world, island** | Named parallel timers, presets, chained sequences; stopwatch with laps; world clocks with each city's sky; Live Updates / Hyper Island for timers, stopwatch and snooze, with actions; classic notification fallback | Planned |
| **4. Widgets and polish** | Widgets reuse the new state (next alarm, active timer), animations, accessibility, FR/EN | Planned |

Later, each with its own approval: weather-aware alarm and morning summary, wake-up missions, public holidays
(v2); sleep tab, smart wake window, ambient sounds (v3); iPhone with AlarmKit, Dynamic Island, WidgetKit (v4,
needs a Mac).
