#!/usr/bin/env python3
"""Offline proof render of the v1.9.18 racing-line overlay zones.

Replicates RacingLineOverlay.build (grip speed profile, braking
pass at Gen1 cloudy brake decel, demand classification) over the
shipped Phillip Island centreline and draws it top-down. Labelled
offline: proves zone placement, not in-game GL/lighting.
"""
import json, math, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.expanduser(
    "~/workspace/your_files/MT09-v1.9.18-racing-line-offline.png")

with open(os.path.join(ROOT, "app/src/main/assets/tracks/"
                       "phillip_island.json")) as f:
    data = json.load(f)
pts = np.array([[p[0], p[1]] for p in data["centreline"]], float)
width = float(data.get("track_width_m", 13))
n = len(pts)
seg = np.roll(pts, -1, axis=0) - pts
seglen = np.hypot(seg[:, 0], seg[:, 1])
cum = np.concatenate([[0], np.cumsum(seglen)[:-1]])
length = seglen.sum()
# curvature like TrackData: heading change / mean segment, smoothed
head = np.arctan2(seg[:, 0], -seg[:, 1])
dhead = (np.roll(head, -1) - head + np.pi) % (2 * np.pi) - np.pi
curv = dhead / np.maximum(4.0, (seglen + np.roll(seglen, -1)) * 0.5)
curv = (np.roll(curv, 1) + 2 * curv + np.roll(curv, -1)) * 0.25

mu = 1.45 * 1.00 * 0.985          # cloudy Gen1, as in game
decel = 11.8                       # Gen1 brakeDecel, cloudy factor 1
lat = np.zeros(n)
for i in range(n):
    s = w = 0.0
    for k in range(-14, 15):
        wk = 1 - abs(k) / 15
        s += curv[(i + k) % n] * wk
        w += wk
    lat[i] = np.clip(s / w * 300, -1, 1) * width * 0.34
lat = np.clip(lat, -(width / 2 - 1.3), width / 2 - 1.3)
v = np.where(np.abs(curv) > 0.0004,
             np.sqrt(mu * 9.81 / np.maximum(np.abs(curv), 1e-9)), 68.0)
v = np.clip(v, 10, 68)
ds = np.maximum(1.0, seglen)
for _ in range(3):
    for i in range(n - 1, -1, -1):
        j = (i + 1) % n
        v[i] = min(v[i], math.sqrt(v[j] ** 2 + 2 * decel * ds[i]))
    for i in range(n):
        j = (i + 1) % n
        v[j] = min(v[j], math.sqrt(v[i] ** 2 + 2 * 7 * ds[i]))
demand = np.maximum(0, -v * (np.roll(v, -1) - v) / ds)
smooth = np.zeros(n)
for i in range(n):
    s = w = 0.0
    for k in range(-3, 4):
        wk = 1 - abs(k) / 4
        s += demand[(i + k) % n] * wk
        w += wk
    smooth[i] = s / w
zone = np.where(smooth / decel >= 0.62, 2,
                np.where(smooth / decel >= 0.22, 1, 0))
dil = zone.copy()
for i in range(n):
    if zone[i]:
        for k in (1, 2):
            dil[(i - k) % n] = max(dil[(i - k) % n], zone[i])
zone = dil

# offset points along right vector (-tz, tx) as in ribbonPoint
tan = seg / seglen[:, None]
right = np.stack([-tan[:, 1], tan[:, 0]], axis=1)
line_pts = pts + right * lat[:, None]

W, H = 1600, 1100
img = Image.new("RGB", (W, H), (16, 24, 18))
d = ImageDraw.Draw(img, "RGBA")
allp = np.vstack([pts, line_pts])
mn, mx = allp.min(0), allp.max(0)
scale = min((W - 160) / (mx[0] - mn[0]), (H - 220) / (mx[1] - mn[1]))


def px(p):
    return (80 + (p[0] - mn[0]) * scale, 120 + (p[1] - mn[1]) * scale)


# road ribbon
for i in range(n):
    j = (i + 1) % n
    d.line([px(pts[i]), px(pts[j])], fill=(52, 55, 60),
           width=max(3, int(width * scale)))
colours = [(26, 107, 255, 190), (255, 133, 13, 210), (235, 26, 26, 220)]
for i in range(n):
    j = (i + 1) % n
    d.line([px(line_pts[i]), px(line_pts[j])], fill=colours[zone[i]],
           width=max(2, int(1.7 * scale)))
try:
    font = ImageFont.truetype(
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 34)
    small = ImageFont.truetype(
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 24)
except Exception:
    font = small = ImageFont.load_default()
d.text((60, 36), "RACING LINE OVERLAY - PHILLIP ISLAND (OFFLINE RENDER)",
       fill=(255, 255, 255), font=font)
counts = [int((zone == z).sum()) for z in range(3)]
d.text((60, H - 64),
       "blue = default   orange = lighter braking   red = heavy braking"
       f"   samples blue/orange/red = {counts[0]}/{counts[1]}/{counts[2]}"
       "   Gen 1, cloudy",
       fill=(220, 232, 245), font=small)
img.save(OUT)
print(OUT, "zone counts", counts, "length", round(float(length)))
