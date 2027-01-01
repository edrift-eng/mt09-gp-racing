#!/usr/bin/env python3
"""Offline rider-eye cluster orientation proof (v1.9.1).

Rasterises the shipped cluster quad UVs through the FS_TEX sampling
rule texture(u, 1.0 - v) with bitmap top row at t=0, projected from
the rider eye point. Asymmetric digits must read left-to-right and
upright, matching the HUD bitmap. Labelled offline: proves UV /
winding / sampling orientation, not on-device GL behaviour.
Usage: cluster_proof.py <out.png>"""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

OUT = sys.argv[1]
try:
    BIG = ImageFont.truetype(
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 120)
    MID = ImageFont.truetype(
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 44)
    SMALL = ImageFont.truetype(
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 30)
except Exception:
    BIG = MID = SMALL = ImageFont.load_default()

# Face bitmap as ClusterPainter paints it: top row first.
face = Image.new("RGB", (512, 256), (10, 14, 20))
d = ImageDraw.Draw(face)
d.arc([30, 20, 482, 300], start=180, end=360, fill=(0, 200, 255), width=14)
d.text((150, 70), "64", fill=(255, 255, 255), font=BIG)
d.text((330, 120), "128", fill=(120, 220, 255), font=MID)
d.text((330, 175), "km/h", fill=(170, 185, 200), font=SMALL)
d.text((24, 200), "L", fill=(80, 255, 120), font=MID)
d.text((462, 200), "R", fill=(255, 90, 90), font=MID)
d.text((200, 16), "TOP", fill=(255, 220, 120), font=SMALL)
FACE = np.asarray(face).astype(np.float32)

EYE = np.array([0.0, 1.42, 0.12])


def quad(centre, w, h):
    cx, cy, cz = centre
    uy, uz = 0.899, -0.438
    corners = np.array([
        [cx - w / 2, cy - uy * h / 2, cz - uz * h / 2],   # BL
        [cx + w / 2, cy - uy * h / 2, cz - uz * h / 2],   # BR
        [cx + w / 2, cy + uy * h / 2, cz + uz * h / 2],   # TR
        [cx - w / 2, cy + uy * h / 2, cz + uz * h / 2]])  # TL
    # Shipped cluster UVs (BikeFactory flipV): BL(0,0) BR(1,0)
    # TR(1,1) TL(0,1); FS_TEX samples texture(u, 1.0 - v).
    uv = np.array([[0, 0], [1, 0], [1, 1], [0, 1]], dtype=np.float64)
    return corners, uv


def render(W, H, centre, w, h):
    corners, uv = quad(centre, w, h)
    look = np.array(centre, dtype=np.float64)
    fwd = look - EYE
    fwd /= np.linalg.norm(fwd)
    right = np.cross(fwd, [0, 1, 0])
    right /= np.linalg.norm(right)
    upv = np.cross(right, fwd)
    focal = (H / 2) / np.tan(np.radians(13))
    rel = corners - EYE
    sx = W / 2 + focal * (rel @ right) / (rel @ fwd)
    sy = H / 2 - focal * (rel @ upv) / (rel @ fwd)
    img = np.zeros((H, W, 3), dtype=np.float32)
    img[:] = (24, 30, 40)
    FH, FW = FACE.shape[:2]
    for tri in [(0, 1, 2), (0, 2, 3)]:
        x, y, t = sx[list(tri)], sy[list(tri)], uv[list(tri)]
        x0, x1 = int(max(0, np.floor(x.min()))), int(min(W - 1, np.ceil(x.max())))
        y0, y1 = int(max(0, np.floor(y.min()))), int(min(H - 1, np.ceil(y.max())))
        xs, ys = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1))
        den = (y[1] - y[2]) * (x[0] - x[2]) + (x[2] - x[1]) * (y[0] - y[2])
        w0 = ((y[1] - y[2]) * (xs - x[2]) + (x[2] - x[1]) * (ys - y[2])) / den
        w1 = ((y[2] - y[0]) * (xs - x[2]) + (x[0] - x[2]) * (ys - y[2])) / den
        w2 = 1 - w0 - w1
        inside = (w0 >= 0) & (w1 >= 0) & (w2 >= 0)
        u = w0 * t[0, 0] + w1 * t[1, 0] + w2 * t[2, 0]
        v = w0 * t[0, 1] + w1 * t[1, 1] + w2 * t[2, 1]
        # FS_TEX: texture(u, 1.0 - v); bitmap top row at t=0.
        sample_t = 1.0 - v
        tex = FACE[np.clip((sample_t * FH).astype(int), 0, FH - 1),
                   np.clip((u * FW).astype(int), 0, FW - 1)]
        img[y0:y1 + 1, x0:x1 + 1][inside] = tex[inside]
    return Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))


PW, PH = 760, 520
panels = [
    ("GEN 3 procedural cluster - rider eye",
     render(PW, PH, (0, 1.10, -0.451), 0.126, 0.079)),
    ("GEN 4 VTX model cluster overlay - rider eye",
     render(PW, PH, (0.003, 1.044, -0.455), 0.170, 0.078)),
]
sheet = Image.new("RGB", (PW * 2, PH + 110), (18, 20, 26))
sd = ImageDraw.Draw(sheet)
try:
    title = ImageFont.truetype(
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 26)
    lab = ImageFont.truetype(
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 20)
except Exception:
    title = lab = ImageFont.load_default()
sd.text((16, 12), "MT-09 GP Racing v1.9.1 - cluster orientation proof",
        fill=(255, 255, 255), font=title)
sd.text((16, 48), "OFFLINE rider-eye render through shipped quad UVs + "
        "FS_TEX sampling texture(u, 1-v). Digits must read L-to-R, upright.",
        fill=(170, 185, 200), font=lab)
for i, (name, im) in enumerate(panels):
    x = i * PW
    sheet.paste(im, (x, 110))
    sd.rectangle([x + 8, 118, x + 8 + sd.textlength(name, font=lab) + 16, 150],
                 fill=(0, 0, 0))
    sd.text((x + 16, 122), name, fill=(255, 220, 120), font=lab)
sheet.save(OUT)
print("wrote", OUT, sheet.size)
