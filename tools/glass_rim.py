#!/usr/bin/env python3
"""Generates res/drawable-xxhdpi/glass_rim*.9.png: the card's luminous glass edge.

A 9-patch so the 28dp corners stay round at any widget size. Light comes from the
top-left: the rim is brightest where the edge faces it, with a faint back-light on
the opposite side, plus a soft inner glow that fades inwards (the lens-like edge of
thick glass). White only: the widget sets the overall strength with setImageAlpha.

    python3 tools/glass_rim.py
"""
import math
from pathlib import Path
from PIL import Image

DENSITY = 3                    # xxhdpi
R = 28 * DENSITY               # corner radius, px
SIZE = 2 * R + 2               # content size (2 px stretchable middle)
SS = 4                         # supersampling for anti-aliasing
RIM = 1.0 * DENSITY            # crisp rim width, px
GLOW = 7.0 * DENSITY           # inner glow falloff, px
# Light direction per variant (towards the light, screen coordinates: y grows downwards).
# The widget picks one by time of day when "light follows the time" is on.
VARIANTS = {
    "glass_rim": (-0.55, -0.83),        # morning / fixed: up, a bit left
    "glass_rim_top": (0.0, -1.0),       # midday: straight up
    "glass_rim_right": (0.55, -0.83),   # evening: up, a bit right
}
L = VARIANTS["glass_rim"]


def sample(x, y):
    """Returns (alpha 0..1) of white at content point (x, y)."""
    cx = min(max(x, R), SIZE - R)
    cy = min(max(y, R), SIZE - R)
    dx, dy = x - cx, y - cy
    dist = math.hypot(dx, dy)
    if dist > 0:                           # corner region
        d = R - dist                       # distance inside the edge
        nx, ny = dx / dist, dy / dist
    else:                                  # straight edges: nearest side
        sides = [(x, (-1, 0)), (SIZE - x, (1, 0)), (y, (0, -1)), (SIZE - y, (0, 1))]
        d, (nx, ny) = min(sides, key=lambda s: s[0])
    if d < 0:
        return 0.0
    facing = nx * L[0] + ny * L[1]
    light = 0.12 + 0.95 * max(0.0, facing) ** 2.5 + 0.28 * max(0.0, -facing) ** 3
    if d <= RIM:
        return min(1.0, light)
    return min(1.0, light * 0.55 * math.exp(-(d - RIM) / (GLOW / 3)))


def render(name):
    img = Image.new("RGBA", (SIZE + 2, SIZE + 2), (0, 0, 0, 0))
    px = img.load()
    for y in range(SIZE):
        for x in range(SIZE):
            a = sum(sample(x + (i + .5) / SS, y + (j + .5) / SS)
                    for i in range(SS) for j in range(SS)) / SS ** 2
            px[x + 1, y + 1] = (255, 255, 255, round(a * 255))
    # 9-patch markers: the 2 middle columns/rows stretch; content = everything.
    for k in (R + 1, R + 2):
        px[k, 0] = (0, 0, 0, 255)
        px[0, k] = (0, 0, 0, 255)
    out = Path(__file__).resolve().parent.parent / f"app/src/main/res/drawable-xxhdpi/{name}.9.png"
    out.parent.mkdir(exist_ok=True)
    img.save(out)
    print(out)


def main():
    global L
    for name, light in VARIANTS.items():
        L = light
        render(name)


if __name__ == "__main__":
    main()
