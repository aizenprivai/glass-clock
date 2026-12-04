# HyperOS and the Hyper Island — what we know

## How a third-party app reaches the island
- **HyperOS 3.0**: the Hyper Island used Xiaomi-internal protocols, effectively limited to Xiaomi's own apps
  ([Ximitime, HyperOS 3.1 vs 3](https://ximitime.com/?p=87910)).
- **HyperOS 3.1**: reported to move the island onto Android 16's standard **Live Updates** (promoted ongoing
  notifications). Was in Mi Pilot testing in China in Jan 2026; global timing unknown.
- Android itself: Live Updates are shown by devices on **API 36.1 (Android 16 QPR1)** or later. Rules
  ([developer.android.com](https://developer.android.com/develop/ui/views/notifications/live-update)):
  `POST_PROMOTED_NOTIFICATIONS` in the manifest, `requestPromotedOngoing`, ongoing, a content title, standard /
  BigText / Call / Progress style, **not colorized**, no custom views, not a group summary, channel above
  `IMPORTANCE_MIN`. The user can turn promotion off per app (`NotificationManager.canPostPromotedNotifications()`).

So Glass Clock builds on Live Updates (confirmed on HyperOS 3.0 global, see below; also other Android 16
phones), with a plain chronometer notification as the fallback.

## The probe (Phase 0)
Main screen → **Test Hyper Island**. It shows Android/HyperOS version and whether Live Updates are allowed, and
posts two 5-minute countdowns:
1. **Live Update**: `ProgressStyle`, `requestPromotedOngoing`, short status-bar text "5 min".
2. **Classic notification**: ongoing chronometer countdown, no promotion.

Checked in Robolectric (JVM): both notifications carry the right flags; the screen renders. **Not yet checked on
a phone.**

## Results on the user's phone
| Device | HyperOS | Live Updates allowed | Live Update shows in | Classic shows in |
|---|---|---|---|---|
| Xiaomi 15T | 3.0.311.0.WOEEUXM (Android 16) | yes (island shown) | **Hyper Island** (unlocked: amber icon + short text "5 min"), plus lock screen and shade | Lock screen + shade only |

Build 30, 4 Dec 2026: **HyperOS 3.0 global already promotes Android 16 Live Updates into the Hyper Island.**
The island showed the notification's small icon (tinted amber) and its `shortCriticalText` ("5 min").
Both countdowns tick on their own. So Glass Clock uses Live Updates for timers, stopwatch and snooze.
Open question: what the island shows when there is no short text (the chronometer itself?): the probe
has a third test for that.

## HyperOS reliability notes (for Phase 2)
- Autostart is off by default for sideloaded apps: alarms may not be re-armed after a reboot without it.
- Battery saver should be "No restrictions" for the app; locking it in recents helps.
