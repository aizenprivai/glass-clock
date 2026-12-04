# Changelog

Bumping `versionName` publishes release `vX.Y` with its `## X.Y` section as notes; other pushes are test builds.

## Unreleased (next: full clock app, see docs/ROADMAP.md)
- Built against Android 16 (SDK 36); Compose added for the new app screens.
- **Test Hyper Island** screen (main screen button): posts a Live Update and a classic countdown
  notification to check what HyperOS shows. Developer tool for now.
- Every branch gets a test build; unit tests (Robolectric) run in CI.
- New app screens use Glass Weather's look: same glass cards, type and real sky photos
  (rain, snow, fog, lightning drawn live; drops on the glass when it rains).
- Background choice (Look → Background): Auto follows the time of day (day, sunset glow, night),
  or pick a fixed sky: clear, sunset, starry night, partly cloudy, cloudy, fog, rain, snow, storm.
  Not tied to the weather.
- **Clock app** (new launcher icon target; widget settings move to Settings → Widgets):
  - Alarms: days, label, ringtone, vibration, gradual volume, snooze length, skip the next one.
    Rings with `setAlarmClock` (Doze-proof), over the lock screen, with a dawn animation; a backup ring
    5 min later if nobody answers; re-armed after reboot (even before unlock), time or time-zone change.
  - Timers: several at once, named, presets, +1 min; stopwatch with laps (best/worst);
    world clocks with each city's sky.
  - Live Updates (Hyper Island / status-bar chip) for running timers, the stopwatch and snoozed alarms,
    with pause, +1 min and reset buttons.
  - Reliability checklist for HyperOS (notifications, exact alarms, full screen, battery, autostart,
    Live Updates) and a 2-minute test alarm.
  - Other apps and assistants can set alarms and timers (`SET_ALARM`, `SET_TIMER`).

## 7.0
- New **Glass Agenda** widget (4×2, resizable): the week's next events on the same glass card,
  with each calendar's colour, all-day events, "Now · until 10:00", "Tomorrow · 09:00 – 10:00".
  As many rows as the widget is tall, "+N more" below. Tap an event to open it, the header to
  open the calendar.
- Follows calendar edits and syncs within seconds through a job triggered by calendar changes
  (no polling), plus the regular 15-min refresh and midnight.
- Asks for calendar access only when you add it (app button "Add the agenda widget", or by
  tapping the widget's message). Same theme, accent and glass as your clock widget.

## 6.4
- Glass strength setting in Customize: off, subtle, normal or strong.
- The glass light follows the time of day (on by default, can be turned off): reflection from
  the left in the morning, from above at midday, from the right in the evening, softer at night.
  Moves with the regular 15-min refresh; no extra background work.

## 6.3
- Stylised "liquid glass" card on every widget: specular sheen at the top, luminous edge lit
  from the top-left (with a faint back-light), soft inner glow and a gentle shadow towards the
  bottom. Slightly lighter dark tint. Nothing to configure; subtler on the light theme.
- Real blur of the wallpaper behind the card is still impossible in a widget (RemoteViews).

## 6.2
- Optimised release build (R8 + resource shrinking): the APK drops from ~6.5 MB to ~1.1 MB.
- Still signed with the same key, so it installs over every previous version (no uninstall).
- README with screenshots; fastlane/F-Droid-style metadata (EN/FR).

## 6.1
- Update check: opening the app (at most every 6 h, never in the background) looks for a newer
  GitHub release and shows a "download" banner that opens the APK.
- Works only once the repository is public; while private, GitHub answers 404 and nothing is shown.

## 6.0
- New widget: **Glass Weather** (2×2): temperature, condition (or "Rain in 20 min"), today's low/high
  and the next 3 hours. Tap opens the forecast.
- It borrows the look (theme, accent, opacity) of your first clock widget so both match.
- Background refresh keeps running as long as either widget is on the home screen.

## 5.2
- Short-term rain from 15-min data: the weather label becomes "Rain in 20 min" or "Rain stops in 30 min"
  when relevant (widget and forecast screen).
- Optional rain alert (off by default): a notification when rain is expected within ~30 min,
  once per rain episode. Asks for notification permission only when turned on.
- 15-min data is native over France/Central Europe and North America; interpolated elsewhere.

## 5.1
- Forecast screen: now, next 12 hours (with rain chance) and next 7 days, plus the city name
  (platform Geocoder, cached).
- Tapping the widget's weather row opens it; also reachable from the app ("Forecast").
- Opening it refreshes the weather if the last fetch is older than 10 min.

## 5.0
- Weather row shows today's low/high: `14°` · `9°/15° · Overcast`.
- Night icons (moon, partly cloudy night) after sunset.
- One Open-Meteo request now fetches current, hourly (24 h), daily (7 days) and 15-min rain data,
  stored as one snapshot for every screen and widget.

## 4.2
- Themes per widget: Dark (original), Light (white glass, dark text, deeper accents) and Material You
  (card, text and accent from the wallpaper's system palette).
- Every colour of the card (fill, outline, divider, text, bar track) now follows the theme.

## 4.1
- Choose what each of the 3 rows shows: weather, next alarm, battery, sunrise/sunset, next calendar event.
  Row 1 is also the row shown on the 4×1 and 2×2 sizes.
- Next event: timed events from every visible calendar over the next 7 days (asks for calendar access only
  when you pick it).
- Sunrise/sunset from Open-Meteo, shows whichever comes next.
- Clock: system, 24 h or 12 h. Date: 4 formats.

## 4.0
- Per-widget customisation: accent colour (amber, cyan, pink, green, white) and card opacity (40–90 %).
- Open it from the app ("Customize widget") or, if the launcher supports it, long-press the widget.
- Card fill and hairline are separate layers, so opacity never changes the outline.

## 3.2
- Day bar resets right after midnight (window alarm, no wake-up).
- "Charging" shows up as soon as the phone is plugged in (charging-constrained job).
- Weather older than 45 min is re-fetched on the next 15-min refresh.

## 3.1
- Adaptive layouts: the widget switches by itself when resized.
  - 4×2: full card (unchanged).
  - 4×1: time, day + date + progress, weather.
  - 2×2: day, time, date, progress, weather.
- Widget can now be resized down to 4×1 and 2×2.

## 3.0
- Right-column values (temperature, alarm, battery) in heavy system font, matching the bold clock.
- Version shown at the bottom of the app.
- Versioning: a new `versionName` publishes official release `vX.Y`; other pushes publish test builds (prereleases).

## 1.1
- Automatic weather location (coarse, no Play Services), optional background access.
- Widget uses system fonts: the HyperOS launcher ignored Inter in RemoteViews.

## 1.0
- First release: frosted-glass 4×2 clock card, day progress, next alarm, battery, Open-Meteo weather.
