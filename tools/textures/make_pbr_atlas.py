#!/usr/bin/env python3
"""Authored PBR detail atlas (original procedural painting, no photos).

256x256, four 128px quadrants sampled triplanar-style in the bike shader:
  TL metallic paint flake / roughness variation
  TR brushed aluminium/titanium streaks
  BL exhaust heat-tint gradient (straw -> purple -> blue -> steel)
  BR tyre sidewall micro-grain
Regenerate: python3 tools/textures/make_pbr_atlas.py
"""
import math, random
from PIL import Image, ImageDraw

random.seed(90210)
S = 256
Q = 128
img = Image.new("RGB", (S, S))
px = img.load()

# TL: paint flake - dark base, sparse bright metallic flakes, soft mottling
for y in range(Q):
    for x in range(Q):
        mottle = 18 * math.sin(x * 0.021 + y * 0.013) + 12 * math.sin(x * 0.007 - y * 0.019)
        v = int(96 + mottle + random.randint(-14, 14))
        px[x, y] = (v, v, v)
d = ImageDraw.Draw(img)
for _ in range(5200):
    x, y = random.randrange(Q), random.randrange(Q)
    b = random.randint(165, 255)
    d.point((x, y), fill=(b, b, min(255, b + 12)))
    if random.random() < 0.25:
        d.point((x + 1, y), fill=(b - 40, b - 40, b - 28))

# TR: brushed metal - horizontal streaks with fine vertical jitter
for y in range(Q):
    row = 128 + int(34 * math.sin(y * 0.55) + random.randint(-18, 18))
    for x in range(Q):
        v = int(row + 22 * math.sin(x * 0.012 + y * 0.9) + random.randint(-9, 9))
        v = max(40, min(235, v))
        px[Q + x, y] = (v, v, min(255, v + 6))
for _ in range(420):
    y = random.randrange(Q)
    x0 = random.randrange(Q - 60)
    ln = random.randint(25, 60)
    b = random.randint(170, 240)
    d.line([(Q + x0, y), (Q + x0 + ln, y)], fill=(b, b, b))

# BL: heat tint gradient bands with weld-like waviness
stops = [(0.0, (196, 198, 202)), (0.22, (214, 178, 106)), (0.42, (176, 118, 72)),
         (0.58, (128, 84, 128)), (0.74, (74, 96, 168)), (0.88, (96, 120, 150)),
         (1.0, (168, 172, 178))]
def grad(t):
    for i in range(len(stops) - 1):
        t0, c0 = stops[i]; t1, c1 = stops[i + 1]
        if t0 <= t <= t1:
            f = (t - t0) / max(1e-6, t1 - t0)
            return tuple(int(c0[k] + (c1[k] - c0[k]) * f) for k in range(3))
    return stops[-1][1]
for y in range(Q):
    for x in range(Q):
        t = (x / Q + 0.05 * math.sin(y * 0.09) + 0.03 * math.sin(y * 0.021 + x * 0.01)) % 1.0
        c = grad(t)
        n = random.randint(-10, 10)
        px[x, Q + y] = tuple(max(0, min(255, c[k] + n)) for k in range(3))

# BR: tyre micro-grain - dense dark speckle with faint mould lines
for y in range(Q):
    for x in range(Q):
        v = int(74 + random.randint(-26, 30) + 10 * math.sin(x * 0.35))
        if y % 64 < 2:
            v += 26
        v = max(28, min(170, v))
        px[Q + x, Q + y] = (v, v, v)
for _ in range(2600):
    x, y = Q + random.randrange(Q), Q + random.randrange(Q)
    b = random.randint(120, 185)
    d.point((x, y), fill=(b, b, b))

img.save("app/src/main/assets/textures/pbr_atlas.png", optimize=True)
print("wrote app/src/main/assets/textures/pbr_atlas.png")
