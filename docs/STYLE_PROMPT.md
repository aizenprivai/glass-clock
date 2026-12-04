# Glass style prompt

A ready-to-paste prompt that describes the visual style shared by **Glass Clock** and **Glass Weather**,
so an AI (code or design) can recreate it. Values come from the apps' code
(`GlassCard.kt`, `SkyPalette.kt`, `TempColors.kt`, `Theme.kt`, `res/drawable/glass_overlay_*.xml`, `colors.xml`).

---

**Recreate the "Glass" visual style (Glass Clock / Glass Weather).**
Build the UI in a frosted / liquid-glass style: translucent panels floating over a living sky. Always dark
with white text; calm, premium, readable. No clutter, no hard drop shadows, no flat opaque cards.

**1. Backdrop**
- Full-screen sky behind everything: a real photo for the current weather (clear, partly cloudy, cloudy,
  fog, drizzle, rain, snow, storm) with a slow Ken Burns move (zoom 1.08–1.14, gentle sideways drift that
  speeds up with wind). Crossfade to a night version after sunset and to a sunset photo during golden hour
  (±50 min around sunrise/sunset).
- Fallback gradients (top → bottom). Day: clear `#2C7BD0 → #8FC6F2`, partly `#3877BC → #9CC1E2`,
  cloudy `#5D6C7E → #A6B3C1`, fog `#7A8591 → #C3CAD1`, rain `#38455A → #6E7C8E`, snow `#7D93AB → #D3DCE6`,
  storm `#1D2431 → #424B5B`. Night: clear `#050A1C → #1E2A54`, cloudy `#151A25 → #323A49`,
  rain `#0D121B → #252D3A`. Golden-hour tint: top `#3E3A82`, bottom `#F39A6A` (strongest on clear skies).
- Live layers on top: slanted rain streaks, drifting snow, fog bands, a double lightning flash about every
  7 s, a soft sun glow on an arc (low left at sunrise, high at noon, low right at sunset).
- A light dark veil over bright photos (fog, snow, white clouds) so white text always stays legible.

**2. Glass panel (the core element)**
- Corner radius 24 dp in the app, 28 dp on widgets.
- Fill: dark translucent tint — `#2E10161F` in the app; widgets default to `#A623262E`, user-tunable
  colour and opacity.
- Sheen (vertical gradient): white 14–22 % at the top → transparent at 45–48 % height → black 8–13 % at
  the bottom.
- Specular lobe: radial white glow (10–19 %) centred on the top edge, about 18 % from the left (light from
  the top-left; on widgets it can follow the time of day and sit top-centre at midday), radius ≈ 55–60 %
  of the panel.
- Rim: 1 dp gradient border, brightest top-left (white 50 %), fading along the edges (6–10 %), picking up
  again bottom-right (25 %).
- No real blur needed: the look comes from tint + sheen + lobe + rim.
- Padding 16 dp. Optional title in uppercase (label size ≈ 12 sp, SemiBold, letter-spacing 0.8,
  white 70 %), 10 dp above the content.
- When it rains: water droplets on the glass — mostly tiny, a few large ones slowly sliding down; each with
  a darker top edge, a lit lower rim and a small specular dot.

**3. Colour**
- Text: white 100 % (primary), 70 % (secondary), 50 % (faint).
- Accent: amber `#FFC85A` (primary buttons, active states, highlights; text on amber `#1C1E24`).
- Rain: `#7FC4FF`.
- Screens without sky: background `#101114`; surfaces and fields `#1A1C22` / `#1C1E24`.
- Tracks and dividers: white 16–18 %.
- Temperature scale (interpolated, for range bars and curves): −15 °C `#7B6CF6`, −5 `#5B8DEF`,
  3 `#4FB3E8`, 10 `#5CCDA8`, 17 `#F2D04C`, 24 `#F59E4A`, 32 `#EB5757`, 40 `#C2185B`.

**4. Typography**
- Inter: Medium for body text, SemiBold for titles and labels, Bold for emphasis.
- App hero number (current temperature): huge and thin — system sans Thin, ≈ 104 sp, letter-spacing −4.
- Widget numbers (time, temperatures, values): heavy system sans Black for contrast at small sizes.
- Tabular figures, discreet units, secondary info at 70 % opacity.

**5. Components**
- A vertical stack of glass cards on the sky: hero block (place, big number, condition), hourly strip,
  day list with temperature range bars (gradient from the temperature scale, scaled to the week),
  2-column grid of detail tiles, smooth charts (Catmull-Rom curves with a soft gradient fill under the line).
- Pills and buttons: radius 24 dp; amber fill for the primary action, glass for secondary ones.
- Weather icons: simple filled shapes; amber sun, white clouds.

**6. Motion**
- Gentle and slow: counters roll up on first display, curves draw in, bars grow; shared-element transition
  when a day card opens its detail screen.
- The sky animates continuously but cheaply (animate in the draw phase only, never re-layout).
- Respect the system "remove animations": show final states at once and freeze the sky.

**7. Home-screen widgets**
- The same glass card from layered drawables: tinted fill → sheen + lobe overlay → 1 dp hairline rim.
- Themes: dark, light and dynamic (wallpaper colours); user-set tint and opacity.
- Sizes 4×1, 2×2 and 4×2.
