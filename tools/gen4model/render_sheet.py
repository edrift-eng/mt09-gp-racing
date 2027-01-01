#!/usr/bin/env python3
"""Offline proof sheet for v1.9.1: VTX Gen4 model front/side/rear +
cockpit dash view. Software rasteriser over the shipped asset
(gen4_vtx.bin + atlas); labelled offline, not on-device proof.
Usage: render_sheet.py <assets/models dir> <out.png>"""
import struct, sys, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ASSETS, OUT = sys.argv[1], sys.argv[2]
data = open(os.path.join(ASSETS, "gen4_vtx.bin"), "rb").read()
atlas = np.asarray(Image.open(os.path.join(ASSETS, "gen4_vtx_atlas.png"))
                   .convert("RGB")).astype(np.float32) / 255.0
assert data[:8] == b"MT09G4V1"
off = 8
lod_count, = struct.unpack_from("<I", data, off); off += 4
lods = []
for lod in range(lod_count):
    ngroups, = struct.unpack_from("<I", data, off); off += 4
    groups = []
    for _ in range(ngroups):
        gid, transp, nv, ni = struct.unpack_from("<BBII", data, off); off += 10
        verts = np.frombuffer(data, dtype="<f4", count=nv * 16,
                              offset=off).reshape(nv, 16).copy()
        off += nv * 64
        idx = np.frombuffer(data, dtype="<i4", count=ni,
                            offset=off).reshape(-1, 3).copy()
        off += ni * 4
        groups.append((gid, transp, verts, idx))
    lods.append(groups)

# Icon Blue colourway, SP gold forks (matches Gen4Model uniforms)
PAINT = {1: (0x16/255, 0x44/255, 0x9C/255), 2: (0xD7/255, 0xDB/255, 0xDE/255),
         3: (0x10/255, 0x47/255, 0x9E/255), 5: (0xC9/255, 0xA2/255, 0x27/255)}
WHEEL_OFF = {3: (0, 0.307, -0.72), 5: (0, 0.321, 0.72)}

def collect(lod=0):
    tris = []
    for gid, transp, v, idx in lods[lod]:
        pos = v[:, :3].copy()
        if gid in WHEEL_OFF:
            pos += np.array(WHEEL_OFF[gid], dtype=np.float32)
        tris.append((transp, pos, v[:, 3:6], v[:, 6:8], v[:, 8:11],
                     v[:, 11], v[:, 12], idx))  # mask, emissive
    return tris

def render(W, H, eye, look, up, fov_deg, bg=(0.62, 0.74, 0.86)):
    eye, look, up = map(lambda a: np.array(a, dtype=np.float64), (eye, look, up))
    fwd = look - eye; fwd /= np.linalg.norm(fwd)
    right = np.cross(fwd, up); right /= np.linalg.norm(right)
    upv = np.cross(right, fwd)
    focal = (H / 2) / np.tan(np.radians(fov_deg / 2))
    img = np.zeros((H, W, 3), dtype=np.float32)
    img[:] = bg
    # ground
    depth = np.full((H, W), 1e9)
    sun = np.array([0.55, 0.75, -0.45]); sun /= np.linalg.norm(sun)
    all_tris = []
    for transp, pos, norm, uv, tint, mask, emis, idx in collect():
        rel = pos.astype(np.float64) - eye
        cx = rel @ right; cy = rel @ upv; cz = rel @ fwd
        for t in idx:
            if cz[t].min() < 0.05:
                continue
            sx = W / 2 + focal * cx[t] / cz[t]
            sy = H / 2 - focal * cy[t] / cz[t]
            if sx.max() < 0 or sx.min() >= W or sy.max() < 0 or sy.min() >= H:
                continue
            all_tris.append((transp, cz[t].mean(), sx, sy, uv[t], norm[t], cz[t],
                             tint[t], mask[t], emis[t]))
    all_tris.sort(key=lambda t: (t[0], -t[1]))
    AH, AW = atlas.shape[:2]
    for transp, zmean, sx, sy, uv, norm, czv, tint, mask, emis in all_tris:
        x0, x1 = int(max(0, np.floor(sx.min()))), int(min(W - 1, np.ceil(sx.max())))
        y0, y1 = int(max(0, np.floor(sy.min()))), int(min(H - 1, np.ceil(sy.max())))
        if x1 < x0 or y1 < y0:
            continue
        xs, ys = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1))
        den = (sy[1] - sy[2]) * (sx[0] - sx[2]) + (sx[2] - sx[1]) * (sy[0] - sy[2])
        if abs(den) < 1e-9:
            continue
        w0 = ((sy[1] - sy[2]) * (xs - sx[2]) + (sx[2] - sx[1]) * (ys - sy[2])) / den
        w1 = ((sy[2] - sy[0]) * (xs - sx[2]) + (sx[0] - sx[2]) * (ys - sy[2])) / den
        w2 = 1 - w0 - w1
        inside = (w0 >= 0) & (w1 >= 0) & (w2 >= 0)
        if not inside.any():
            continue
        u = w0 * uv[0, 0] + w1 * uv[1, 0] + w2 * uv[2, 0]
        vv = w0 * uv[0, 1] + w1 * uv[1, 1] + w2 * uv[2, 1]
        tex = atlas[np.clip((vv * AH).astype(int), 0, AH - 1),
                    np.clip((u * AW).astype(int), 0, AW - 1)]
        n = (w0[..., None] * norm[0] + w1[..., None] * norm[1]
             + w2[..., None] * norm[2]).astype(np.float64)
        nl = np.linalg.norm(n, axis=2, keepdims=True); n /= np.maximum(nl, 1e-9)
        m = mask[0]
        paint = np.array(PAINT.get(int(round(m)), (1, 1, 1)), dtype=np.float32)
        base = tint[0] if round(m) == 6 else tex * tint[0] * paint  # tyre: plain matte black, no texture
        ndl = np.clip(n @ sun, 0, 1)[..., None]
        col = base * (0.85 + 1.05 * ndl) + base * emis[0]
        sub_d = depth[y0:y1 + 1, x0:x1 + 1]
        pix_z = 1.0 / np.maximum(w0 / czv[0] + w1 / czv[1] + w2 / czv[2], 1e-9)
        win = inside & (pix_z < sub_d)
        if transp:
            img[y0:y1 + 1, x0:x1 + 1][win] = (
                img[y0:y1 + 1, x0:x1 + 1][win] * 0.55 + col[win] * 0.45)
        else:
            img[y0:y1 + 1, x0:x1 + 1][win] = col[win]
            sub_d[win] = pix_z[win]
    return Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8))

PW, PH = 640, 480
panels = [
    ("FRONT", render(PW, PH, (0, 0.85, -3.4), (0, 0.62, 0), (0, 1, 0), 42)),
    ("SIDE", render(PW, PH, (3.6, 0.75, 0.1), (0, 0.58, 0), (0, 1, 0), 42)),
    ("REAR", render(PW, PH, (0, 0.95, 3.4), (0, 0.62, 0), (0, 1, 0), 42)),
]
# Cockpit: rider eye looking forward/down over bars/dash. Dash overlay
# quad (BikeFactory.clusterScreen gen4, scaled/offset as in GlRenderer)
# textured with a readable test face drawn left-to-right.
cock = render(PW, PH, (0, 1.42, 0.12), (0, 0.95, -3), (0, 1, 0), 68)
d = ImageDraw.Draw(cock)
eye = np.array([0, 1.42, 0.12]); look = np.array([0, 0.95, -3.0])
fwd = look - eye; fwd /= np.linalg.norm(fwd)
right = np.cross(fwd, [0, 1, 0]); right /= np.linalg.norm(right)
upv = np.cross(right, fwd)
focal = (PH / 2) / np.tan(np.radians(34))
def project(p):
    rel = np.array(p, dtype=np.float64) - eye
    return (PW / 2 + focal * (rel @ right) / (rel @ fwd),
            PH / 2 - focal * (rel @ upv) / (rel @ fwd))
# clusterScreen(4) corners BL,BR,TR,TL then GlRenderer offset/scale approx
cx, w, h, cy, cz = 0, 0.212, 0.100, 1.088 + 0.438 * 0.027, -0.475 + 0.899 * 0.027
uy, uz = 0.899, -0.438
corners = [(cx - w/2, cy - uy*h/2, cz - uz*h/2), (cx + w/2, cy - uy*h/2, cz - uz*h/2),
           (cx + w/2, cy + uy*h/2, cz + uz*h/2), (cx - w/2, cy + uy*h/2, cz + uz*h/2)]
corners = [(x * 0.92, (y - cy) * 0.92 + cy - 0.055, z + 0.055) for x, y, z in corners]
pts = [project(c) for c in corners]
d.polygon(pts, fill=(12, 16, 22), outline=(200, 210, 220), width=2)
try:
    font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 30)
    small = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 15)
except Exception:
    font = small = ImageFont.load_default()
ctr = (sum(p[0] for p in pts) / 4, sum(p[1] for p in pts) / 4)
d.text((ctr[0] - 62, ctr[1] - 20), "128", fill=(255, 255, 255), font=font)
d.text((ctr[0] + 28, ctr[1] - 12), "km/h 3", fill=(120, 220, 255), font=small)
d.text((pts[0][0] + 4, pts[0][1] - 18), "L", fill=(80, 255, 120), font=small)
d.text((pts[1][0] - 16, pts[1][1] - 18), "R", fill=(80, 255, 120), font=small)
panels.append(("COCKPIT (rider eye) - dash reads L-to-R", cock))

sheet = Image.new("RGB", (PW * 2, PH * 2 + 90), (18, 20, 26))
sd = ImageDraw.Draw(sheet)
try:
    title = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 26)
    lab = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 20)
except Exception:
    title = lab = ImageFont.load_default()
sd.text((16, 12), "MT-09 GP Racing v1.9.1 - Gen4 VTX model, plain matte black tyres",
        fill=(255, 255, 255), font=title)
sd.text((16, 46), "OFFLINE software render of shipped asset - not on-device proof. "
        "2025 Yamaha MT-09 SP V4 by VTX, CC BY-NC-SA (decimated/recoloured).",
        fill=(170, 185, 200), font=lab)
for i, (name, im) in enumerate(panels):
    x, y = (i % 2) * PW, 90 + (i // 2) * PH
    sheet.paste(im, (x, y))
    sd.rectangle([x + 8, y + 8, x + 8 + sd.textlength(name, font=lab) + 16, y + 40],
                 fill=(0, 0, 0))
    sd.text((x + 16, y + 12), name, fill=(255, 220, 120), font=lab)
sheet.save(OUT)
print("wrote", OUT, sheet.size)
