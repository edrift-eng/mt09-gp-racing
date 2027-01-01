#!/usr/bin/env python3
"""Offline-render packaged texture atlases for MT-09 GP Racing v1.9.16.

Original artwork only. Fictional sponsor brands (mirrors Sponsors.java).
Outputs WebP assets (sRGB albedo; PBR normal+roughness) + a labelled
offline contact sheet + generated SignageAtlas.java region table.
Run from project root: python3 tools/textures/render_packaged_textures.py
"""
import json, math, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "app/src/main/assets/textures")
FONT = "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf"
FONT_I = "/usr/share/fonts/truetype/liberation/LiberationSans-BoldItalic.ttf"
rng = np.random.default_rng(20270101)

def font(size, italic=False):
    return ImageFont.truetype(FONT_I if italic else FONT, size)

def tile_noise(n, cells, seed):
    """Tileable value noise via periodic Fourier sum."""
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:n, 0:n].astype(np.float32) / n
    out = np.zeros((n, n), np.float32); amp = 1.0; tot = 0.0
    for c in cells:
        ph = r.uniform(0, 2 * math.pi, (2, 6))
        for k in range(6):
            fx = int(r.integers(-c, c + 1)); fy = int(r.integers(-c, c + 1))
            out += amp * np.sin(2 * math.pi * (fx * x + fy * y) + ph[0, k])
            out += amp * np.cos(2 * math.pi * (fx * x - fy * y) + ph[1, k])
        tot += amp * 2; amp *= 0.55
    out /= max(tot, 1e-6)
    return np.clip(0.5 + out * 0.9, 0, 1)

def mix(a, b, t):
    a = np.array(a, np.float32); b = np.array(b, np.float32)
    return a[None, None, :] * (1 - t[..., None]) + b[None, None, :] * t[..., None]

def to_img(arr):
    return Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8))

def wrap_draw(draw_fn, img):
    """Draw with 3x3 wrap offsets so strokes tile seamlessly."""
    w, h = img.size
    for dx in (-w, 0, w):
        for dy in (-h, 0, h):
            draw_fn(ImageDraw.Draw(img), dx, dy)

# ---------------------------------------------------------------- world tiles
T = 512
def grass_tile(base, dark, light, dry, dry_amt, seed):
    n1 = tile_noise(T, [3, 7, 15], seed)
    n2 = tile_noise(T, [24, 48], seed + 1)
    drym = np.clip((tile_noise(T, [2, 5], seed + 2) - (0.80 - dry_amt)) * 2.2, 0, 1) * 0.55
    arr = mix(dark, light, np.clip(0.28 + n1 * 0.34 + n2 * 0.30, 0, 1))
    arr = arr * (1 - drym[..., None] * 0.8) + np.array(dry, np.float32)[None, None] * drym[..., None] * 0.8
    img = to_img(arr)
    r = np.random.default_rng(seed + 3)
    def blades(d, dx, dy):
        for _ in range(5200):
            x, y = r.uniform(0, T), r.uniform(0, T)
            ln = r.uniform(4, 11); lean = r.uniform(-2.5, 2.5)
            c = tuple(int(v) for v in (np.array(light) * r.uniform(0.55, 1.25)))
            if r.random() < dry_amt: c = tuple(int(v * r.uniform(0.7, 1.1)) for v in dry)
            d.line([x + dx, y + dy, x + lean + dx, y - ln + dy], fill=c, width=1)
    wrap_draw(blades, img)
    height = n2 * 0.6 + n1 * 0.4
    return img, height, 0.96

def asphalt_tile():
    n1 = tile_noise(T, [4, 11, 23], 41); n2 = tile_noise(T, [40, 80], 42)
    arr = mix((38, 40, 45), (86, 90, 97), np.clip(n1 * 0.55 + n2 * 0.55, 0, 1))
    img = to_img(arr); r = np.random.default_rng(43)
    def stones(d, dx, dy):
        for _ in range(9000):
            x, y = r.uniform(0, T), r.uniform(0, T); s = r.uniform(0.7, 2.6)
            v = int(r.uniform(55, 165))
            d.ellipse([x + dx, y + dy, x + s + dx, y + s * 0.7 + dy], fill=(v, v, v + 4))
        for _ in range(26):  # cracks
            x, y = r.uniform(0, T), r.uniform(0, T)
            pts = [(x + dx, y + dy)]
            for _ in range(7):
                x += r.uniform(-16, 16); y += r.uniform(-6, 14); pts.append((x + dx, y + dy))
            d.line(pts, fill=(24, 25, 28), width=1)
    wrap_draw(stones, img)
    return img, n2, 0.9

def kerb_tile():
    img = Image.new("RGB", (T, T), (242, 242, 240))  # neutral worn paint; vertex colour tints red/white/blue
    n = tile_noise(T, [8, 20, 44], 51)
    arr = np.asarray(img).astype(np.float32) * (0.78 + n[..., None] * 0.34)
    img = to_img(arr); r = np.random.default_rng(52)
    def wear(d, dx, dy):
        for _ in range(260):
            x, y = r.uniform(0, T), r.uniform(0, T); s = r.uniform(2, 14)
            d.ellipse([x + dx, y + dy, x + s + dx, y + s * 0.4 + dy], fill=(96, 92, 88))
        for _ in range(60):
            x, y = r.uniform(0, T), r.uniform(0, T)
            d.line([x + dx, y + dy, x + r.uniform(20, 90) + dx, y + r.uniform(-4, 4) + dy],
                   fill=(30, 30, 32), width=2)
    wrap_draw(wear, img)
    return img, n, 0.62

def gravel_tile():
    n = tile_noise(T, [10, 26], 61)
    img = to_img(mix((140, 126, 102), (196, 182, 152), n)); r = np.random.default_rng(62)
    def stones(d, dx, dy):
        for _ in range(6500):
            x, y = r.uniform(0, T), r.uniform(0, T); s = r.uniform(2, 7)
            v = r.uniform(0.55, 1.2)
            c = tuple(int(min(255, ch * v)) for ch in (178, 162, 134))
            d.ellipse([x + dx, y + dy, x + s + dx, y + s * 0.75 + dy], fill=c, outline=(90, 80, 64))
    wrap_draw(stones, img)
    return img, tile_noise(T, [30, 60], 63), 1.0

def concrete_tile():
    n = tile_noise(T, [5, 14, 34], 71)
    arr = mix((158, 162, 166), (206, 210, 214), n)
    img = to_img(arr); d = ImageDraw.Draw(img)
    for y in (0, 170, 341): d.line([0, y, T, y], fill=(110, 114, 118), width=3)
    for x in (0, 256): d.line([x, 0, x, T], fill=(120, 124, 128), width=2)
    r = np.random.default_rng(72)
    def stains(d, dx, dy):
        for _ in range(90):
            x, y = r.uniform(0, T), r.uniform(0, T); s = r.uniform(8, 44)
            d.ellipse([x + dx, y + dy, x + s + dx, y + s * 0.5 + dy], fill=(128, 130, 128))
    wrap_draw(stains, img)
    return img.filter(ImageFilter.GaussianBlur(0.6)), n, 0.85

def armco_tile():
    y = np.linspace(0, 1, T, dtype=np.float32)[:, None]
    rib = 0.5 + 0.5 * np.sin(y * math.pi * 6)
    n = tile_noise(T, [6, 18], 81)
    arr = mix((132, 140, 148), (216, 224, 232), np.clip(rib * 0.75 + n * 0.35, 0, 1) * np.ones((1, T)))
    img = to_img(arr); d = ImageDraw.Draw(img)
    for yy in (64, 192, 320, 448):
        for xx in range(32, T, 128):
            d.ellipse([xx - 7, yy - 7, xx + 7, yy + 7], fill=(88, 94, 100), outline=(60, 64, 70))
    r = np.random.default_rng(82)
    def scuff(d, dx, dy):
        for _ in range(70):
            x, yy = r.uniform(0, T), r.uniform(0, T)
            d.line([x + dx, yy + dy, x + r.uniform(30, 130) + dx, yy + r.uniform(-3, 3) + dy],
                   fill=(70, 72, 74), width=2)
    wrap_draw(scuff, img)
    return img, rib * np.ones((1, T)), 0.38

def tyre_tile():
    n = tile_noise(T, [12, 30], 91)
    arr = mix((16, 16, 18), (52, 52, 56), n)
    img = to_img(arr); d = ImageDraw.Draw(img)
    for yy in range(0, T, 64):
        d.rectangle([0, yy, T, yy + 30], fill=(24, 24, 27))
        d.line([0, yy + 30, T, yy + 30], fill=(70, 70, 74), width=2)
    return img, n, 0.94

def line_tile():
    # painted line + rubbered racing-line decal tile
    n = tile_noise(T, [8, 22], 101)
    arr = mix((40, 42, 47), (80, 84, 90), n)
    img = to_img(arr); d = ImageDraw.Draw(img)
    d.rectangle([0, 196, T, 316], fill=(240, 240, 238))
    r = np.random.default_rng(102)
    def wear(d, dx, dy):
        for _ in range(500):
            x, y = r.uniform(0, T), r.uniform(190, 322); s = r.uniform(2, 16)
            d.ellipse([x + dx, y + dy, x + s + dx, y + s * 0.35 + dy], fill=(52, 54, 58))
        for _ in range(46):
            x, y = r.uniform(0, T), r.uniform(0, T)
            d.line([x + dx, y + dy, x + r.uniform(60, 200) + dx, y + r.uniform(-5, 5) + dy],
                   fill=(14, 14, 16), width=3)
    wrap_draw(wear, img)
    return img, n, 0.55

def foliage_tile():
    n = tile_noise(T, [9, 21, 45], 111)
    img = to_img(mix((30, 66, 34), (92, 138, 62), n)); r = np.random.default_rng(112)
    def leaves(d, dx, dy):
        for _ in range(4200):
            x, y = r.uniform(0, T), r.uniform(0, T); s = r.uniform(3, 9)
            c = tuple(int(v) for v in (np.array([62, 112, 48]) * r.uniform(0.5, 1.45)))
            d.ellipse([x + dx, y + dy, x + s + dx, y + s * 0.6 + dy], fill=c)
    wrap_draw(leaves, img)
    return img, n, 0.95

def crowd_tile():
    img = Image.new("RGB", (T, T), (52, 58, 68)); d = ImageDraw.Draw(img)
    cols = [(213,0,28),(20,52,164),(245,245,245),(242,169,0),(34,34,34),(0,168,200),(255,122,26),(20,140,90)]
    r = np.random.default_rng(121)
    def people(d, dx, dy):
        for row in range(16):
            for col in range(22):
                x = col * 24 + (row % 2) * 11 + r.uniform(-3, 3)
                y = row * 32 + r.uniform(-2, 2)
                c = cols[int(r.integers(0, len(cols)))]
                d.rounded_rectangle([x + dx, y + 10 + dy, x + 17 + dx, y + 32 + dy], 5, fill=c)
                skin = tuple(int(v) for v in (np.array([232, 190, 160]) * r.uniform(0.55, 1.05)))
                d.ellipse([x + 3 + dx, y + dy, x + 14 + dx, y + 13 + dy], fill=skin)
    wrap_draw(people, img)
    return img, tile_noise(T, [16, 32], 122), 0.9

def facade_tile():
    n = tile_noise(T, [6, 16], 131)
    img = to_img(mix((196, 202, 210), (232, 236, 242), n)); d = ImageDraw.Draw(img)
    for row in range(4):
        for col in range(6):
            x, y = 18 + col * 84, 24 + row * 128
            d.rectangle([x, y, x + 62, y + 84], fill=(38, 62, 88), outline=(120, 130, 142), width=3)
            d.line([x, y + 84, x + 62, y], fill=(150, 190, 220), width=5)
    d.rectangle([0, 0, T, 14], fill=(200, 16, 46))
    return img, n, 0.6

def roof_tile():
    n = tile_noise(T, [8, 20], 141)
    img = to_img(mix((96, 108, 122), (150, 162, 176), n)); d = ImageDraw.Draw(img)
    for x in range(0, T, 42): d.line([x, 0, x, T], fill=(70, 80, 94), width=3)
    return img, n, 0.55

WORLD = [
    # row 0: venue grass (Phillip Island, Mugello, Silverstone, Laguna)
    lambda: grass_tile((95,158,70), (46,96,40), (126,186,88), (168,152,84), 0.10, 11),
    lambda: grass_tile((94,143,62), (40,88,36), (128,172,80), (186,158,88), 0.22, 21),
    lambda: grass_tile((111,160,74), (52,104,44), (146,196,98), (176,168,96), 0.08, 31),
    lambda: grass_tile((138,154,78), (84,104,46), (178,184,104), (206,178,104), 0.55, 41),
    asphalt_tile, kerb_tile, gravel_tile, concrete_tile,
    armco_tile, tyre_tile, line_tile, foliage_tile,
    crowd_tile, facade_tile, roof_tile, concrete_tile,
]
WORLD_NAMES = ["grass_phillip_island","grass_mugello","grass_silverstone","grass_laguna",
               "asphalt","kerb","gravel","concrete","armco","tyre","line_rubber","foliage",
               "crowd","facade","roof","concrete2"]

def build_world():
    albedo = Image.new("RGB", (2048, 2048))
    pbr = Image.new("RGBA", (1024, 1024))
    for i, fn in enumerate(WORLD):
        img, height, rough = fn()
        cx, cy = (i % 4) * T, (i // 4) * T
        albedo.paste(img, (cx, cy))
        h = np.asarray(Image.fromarray((height * 255).astype(np.uint8)).resize((256, 256)),
                       np.float32) / 255.0
        gx = (np.roll(h, -1, 1) - np.roll(h, 1, 1)) * 2.2
        gy = (np.roll(h, -1, 0) - np.roll(h, 1, 0)) * 2.2
        nz = np.ones_like(h)
        ln = np.sqrt(gx * gx + gy * gy + nz * nz)
        normal = np.stack([(-gx / ln * 0.5 + 0.5), (-gy / ln * 0.5 + 0.5),
                           (nz / ln * 0.5 + 0.5)], -1)
        rgba = np.dstack([normal * 255, np.full_like(h, rough * 255)])
        pbr.paste(to_img(rgba), ((i % 4) * 256, (i // 4) * 256))
    return albedo, pbr

# ---------------------------------------------------------------- sky atlas
def sky_quad(kind):
    n = 512
    y = np.linspace(0, 1, n, dtype=np.float32)[:, None]  # 0 top
    palettes = {
        "sunny":  ((46, 110, 196), (150, 196, 238), (250, 226, 190)),
        "cloudy": ((96, 122, 156), (168, 186, 204), (214, 216, 210)),
        "rain":   ((62, 78, 98), (118, 134, 152), (168, 176, 182)),
        "dusk":   ((36, 52, 110), (120, 110, 168), (252, 164, 96)),
    }
    top, mid, hor = [np.array(c, np.float32) for c in palettes[kind]]
    t1 = np.clip(y / 0.55, 0, 1); t2 = np.clip((y - 0.55) / 0.45, 0, 1)
    arr = top[None, None] * (1 - t1[..., None]) + mid[None, None] * t1[..., None]
    arr = arr * (1 - t2[..., None]) + hor[None, None] * t2[..., None]
    arr = np.repeat(arr, n, axis=1)
    img = to_img(arr)
    # clouds: soft ellipses, wrap in x for equirect seam
    layer = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    r = np.random.default_rng(hash(kind) % 9999)
    cover = {"sunny": 26, "cloudy": 70, "rain": 110, "dusk": 34}[kind]
    base_a = {"sunny": 120, "cloudy": 165, "rain": 200, "dusk": 110}[kind]
    def clouds(d, dx, dy):
        for _ in range(cover):
            cx, cy = r.uniform(0, n), r.uniform(30, 330)
            w, h = r.uniform(60, 210), r.uniform(12, 34)
            shade = int(r.uniform(225, 255)) if kind in ("sunny", "dusk") else int(r.uniform(120, 205))
            tint = (shade, shade, min(255, shade + 6)) if kind != "dusk" else (255, 205, 180)
            d.ellipse([cx - w/2 + dx, cy - h/2 + dy, cx + w/2 + dx, cy + h/2 + dy],
                      fill=tint + (int(base_a * r.uniform(0.5, 1.0)),))
    for dx in (-n, 0, n):
        clouds(ImageDraw.Draw(layer), dx, 0)
    layer = layer.filter(ImageFilter.GaussianBlur(7))
    img = Image.alpha_composite(img.convert("RGBA"), layer).convert("RGB")
    d = ImageDraw.Draw(img)
    # horizon silhouette strip (hills + sea glint), bottom of quad
    pts = [(0, n)]
    for x in range(0, n + 32, 32):
        pts.append((x, n - 26 - 18 * abs(math.sin(x * 0.021 + len(kind))) - (x % 97) * 0.12))
    pts.append((n, n))
    sil = {"sunny": (74, 104, 92), "cloudy": (88, 104, 102),
           "rain": (70, 86, 94), "dusk": (44, 48, 78)}[kind]
    d.polygon(pts, fill=sil)
    return img

def build_sky():
    img = Image.new("RGB", (1024, 1024))
    for i, kind in enumerate(["sunny", "cloudy", "rain", "dusk"]):
        img.paste(sky_quad(kind), ((i % 2) * 512, (i // 2) * 512))
    return img

# ---------------------------------------------------------------- signage
BOARDS = [
    ("VELOTYRE","POWER SLICK",(11,30,75),(255,255,255),(242,169,0),1),
    ("TORQOIL","RACING 300",(200,16,46),(255,255,255),(17,17,17),3),
    ("CHRONOVA","OFFICIAL TIMEKEEPER",(17,17,17),(255,255,255),(200,16,46),2),
    ("SWIFTHAUL","GLOBAL LOGISTICS",(242,169,0),(200,16,46),(17,17,17),0),
    ("LUBRIMAX","MOTOR OILS",(11,61,145),(255,255,255),(200,16,46),3),
    ("APEXGEAR","RACING AHEAD",(17,17,17),(255,255,255),(242,169,0),1),
    ("HELMETIX","HELMETS",(255,255,255),(17,17,17),(200,16,46),2),
    ("TITANFLOW","EXHAUST SYSTEMS",(26,26,26),(242,169,0),(255,255,255),0),
    ("STOPFORCE","BRAKING SYSTEMS",(200,16,46),(255,255,255),(17,17,17),1),
    ("SPARKLINE","IGNITION",(255,255,255),(11,61,145),(200,16,46),3),
    ("CHAINWORKS","RACING CHAINS",(17,17,17),(242,169,0),(255,255,255),2),
    ("SOLARA","ENERGY",(255,122,26),(255,255,255),(11,61,145),1),
    ("NORTHPETROL","ADVANCE FUEL",(242,169,0),(200,16,46),(255,255,255),0),
    ("VISORLINE","EYEWEAR",(34,34,34),(255,255,255),(0,168,200),2),
    ("NOVATECH","TECHNOLOGY",(200,16,46),(255,255,255),(17,17,17),3),
    ("SKYWARD AIR","FLY TO THE RACE",(92,6,50),(255,255,255),(242,169,0),1),
    ("CERVEZA SOL","0,0",(14,122,95),(255,255,255),(242,169,0),0),
    ("ENDURA FUEL","RACE BLEND",(11,122,62),(255,255,255),(200,16,46),2),
    ("SLICKOIL","LUBRICANTS",(255,255,255),(200,16,46),(17,17,17),1),
    ("TIGERBREW","CORPORATION",(11,30,75),(242,169,0),(255,255,255),3),
    ("VOLTDRINK","UNLEASH IT",(10,10,10),(143,224,0),(255,255,255),0),
    ("PACESETTER","OFFICIAL SAFETY CAR",(17,17,17),(255,255,255),(53,182,201),2),
    ("DARK SIDE","OF JAPAN",(11,30,75),(255,255,255),(200,16,46),1),
    ("CP3","HYPER NAKED",(20,24,31),(255,255,255),(25,184,201),3),
]
VENUES = ["PHILLIP ISLAND", "MUGELLO", "SILVERSTONE", "LAGUNA SECA"]

def fit_font(d, text, max_w, start, italic=True):
    s = start
    while s > 12 and d.textlength(text, font=font(s, italic)) > max_w:
        s -= 2
    return font(s, italic)

def board_img(board, w=512, h=96):
    text, sub, bg, fg, accent, style = board
    img = Image.new("RGB", (w, h), bg); d = ImageDraw.Draw(img)
    if style == 1:
        d.rectangle([0, 0, w, 9], fill=accent); d.rectangle([0, h - 9, w, h], fill=accent)
    elif style == 2:
        d.rectangle([5, 5, w - 6, h - 6], outline=accent, width=6)
    elif style == 3:
        d.polygon([(w*0.74, 0), (w, 0), (w, h), (w*0.86, h)], fill=accent)
    cx = w * 0.40 if style == 3 else w / 2
    f = fit_font(d, text, w * 0.70 if style == 3 else w * 0.92, 52)
    d.text((cx, h * 0.40), text, font=f, fill=fg, anchor="mm")
    if sub:
        d.text((cx, h * 0.80), sub, font=font(19), fill=accent if style != 3 else fg, anchor="mm")
    # weathering
    n = tile_noise(w, [10, 26], len(text) * 7)[:h, :w] if False else None
    return img

def text_board(text, bg, fg, w=512, h=64, sub=""):
    img = Image.new("RGB", (w, h), bg); d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 10, h], fill=(200, 16, 46))
    f = fit_font(d, text, w - 44, 40)
    d.text(((w + 10) / 2, h / 2 - (8 if sub else 0)), text, font=f, fill=fg, anchor="mm")
    if sub:
        d.text(((w + 10) / 2, h - 13), sub, font=font(16), fill=(242, 169, 0), anchor="mm")
    return img

def corner_names():
    names = []
    for tid in ["phillip_island", "mugello", "silverstone", "laguna_seca"]:
        with open(os.path.join(ROOT, "app/src/main/assets/tracks", tid + ".json")) as fh:
            names += [c["name"].upper() for c in json.load(fh).get("corners", [])]
    return names

def build_signage():
    W, H = 2048, 2048
    img = Image.new("RGB", (W, H), (16, 18, 22))
    regions = {}
    # sponsor boards: 512x96, 4 cols x 6 rows
    for i, b in enumerate(BOARDS):
        x, y = (i % 4) * 512, (i // 4) * 96
        img.paste(board_img(b), (x, y))
        regions[f"board{i}"] = (x, y, 512, 96)
    # corner boards: 512x64 from y=576, 4 cols
    names = corner_names()
    for i, name in enumerate(names):
        x, y = (i % 4) * 512, 576 + (i // 4) * 64
        img.paste(text_board(name, (20, 24, 31), (255, 255, 255)), (x, y))
        regions[f"corner:{name}"] = (x, y, 512, 64)
    misc_y = 576 + math.ceil(len(names) / 4) * 64
    misc = []
    for dist in (300, 200, 100, 50):
        misc.append((f"distance{dist}", text_board(str(dist), (245, 245, 245), (17, 17, 17),
                                                   512, 96, "METRES")))
    for label, bg in [("MARSHAL", (255, 106, 0)), ("MEDICAL", (255, 255, 255)),
                      ("PIT LANE", (11, 61, 145)), ("PADDOCK", (20, 24, 31))]:
        misc.append((f"marshal:{label}", text_board(label, bg,
                     (17, 17, 17) if bg == (255, 255, 255) else (255, 255, 255), 512, 96)))
    misc.append(("gantry", board_img(("MT-09 GP RACING", "DARK SIDE OF JAPAN",
                                      (11, 30, 75), (255, 255, 255), (200, 16, 46), 1))))
    misc.append(("gantry2", board_img(("CP3", "HYPER NAKED GP",
                                       (20, 24, 31), (255, 255, 255), (25, 184, 201), 3))))
    for v in VENUES:
        misc.append((f"pit:{v}", board_img((v, "GRAND PRIX CIRCUIT",
                                            (20, 24, 31), (255, 255, 255), (200, 16, 46), 1))))
    for i, (key, cell) in enumerate(misc):
        x, y = (i % 4) * 512, misc_y + (i // 4) * 96
        img.paste(cell, (x, y))
        regions[key] = (x, y, 512, 96)
    return img, regions

# ---------------------------------------------------------------- rider atlas
OUTFITS = [
    ("Midnight GP", 9, (16,42,107), (11,14,22), (25,211,230), (244,246,248), (16,42,107)),
    ("Crimson Apex", 27, (176,0,32), (21,22,26), (244,244,240), (176,0,32), (21,22,26)),
    ("Solar Factory", 41, (242,169,0), (20,52,164), (21,22,26), (247,197,0), (20,52,164)),
    ("Emerald GP", 63, (14,122,95), (16,32,28), (198,224,33), (244,246,248), (14,122,95)),
    ("Violet Storm", 77, (91,44,180), (20,14,36), (255,79,163), (59,29,122), (255,79,163)),
    ("Arctic Racer", 12, (240,243,245), (23,74,122), (213,0,28), (247,249,250), (23,74,122)),
    ("Carbon Orange", 88, (36,39,43), (12,13,15), (255,106,0), (23,24,26), (255,106,0)),
    ("Rose GP", 35, (194,24,91), (24,10,20), (53,224,200), (255,79,163), (24,10,20)),
]

def build_rider():
    img = Image.new("RGBA", (1024, 1024), (0, 0, 0, 255))
    for i, (name, num, suit, second, accent, helmet, hacc) in enumerate(OUTFITS):
        x0, y0 = (i % 4) * 256, (i // 4) * 512
        cell = Image.new("RGBA", (256, 512), suit + (242,))  # alpha=roughness .95
        d = ImageDraw.Draw(cell)
        # suit panel (top 320): secondary sides, accent slash, seams, number
        d.polygon([(0, 0), (58, 0), (30, 320), (0, 320)], fill=second + (242,))
        d.polygon([(256, 0), (198, 0), (226, 320), (256, 320)], fill=second + (242,))
        d.polygon([(30, 250), (226, 120), (226, 168), (30, 298)], fill=accent + (242,))
        for yy in range(24, 320, 36):
            d.line([58, yy, 198, yy], fill=tuple(int(c * 0.72) for c in suit) + (242,), width=2)
            for xx in range(64, 196, 12):
                d.point((xx, yy + 3), fill=(235, 235, 235, 242))
        d.ellipse([78, 36, 178, 136], fill=second + (242,), outline=accent + (242,), width=5)
        d.text((128, 86), str(num), font=font(58), fill=(255, 255, 255, 242), anchor="mm")
        d.text((128, 292), name.upper(), font=fit_font(d, name.upper(), 190, 24),
               fill=(255, 255, 255, 242), anchor="mm")
        # helmet panel (320-448): gloss (low roughness alpha), stripe, visor band
        d.rectangle([0, 320, 256, 448], fill=helmet + (46,))
        d.polygon([(96, 320), (160, 320), (196, 448), (60, 448)], fill=hacc + (46,))
        d.rectangle([0, 384, 256, 416], fill=(16, 22, 30, 20))
        d.text((128, 352), str(num), font=font(40), fill=(255, 255, 255, 46), anchor="mm")
        # gloves/boots strip (448-512)
        d.rectangle([0, 448, 128, 512], fill=second + (230,))
        d.rectangle([128, 448, 256, 512], fill=(18, 19, 22, 230))
        for xx in range(8, 256, 16):
            d.line([xx, 452, xx, 508], fill=accent + (230,), width=2)
        img.paste(cell, (x0, y0))
    return img

def save(img, name, quality=88):
    path = os.path.join(ASSETS, name)
    img.save(path, "WEBP", quality=quality, method=6)
    return path, os.path.getsize(path)

def main():
    os.makedirs(ASSETS, exist_ok=True)
    world, pbr = build_world()
    sky = build_sky()
    signage, regions = build_signage()
    rider = build_rider()
    report = {}
    for img, name, q in [(world, "world_albedo.webp", 86), (pbr, "world_pbr.webp", 92),
                         (sky, "sky_atlas.webp", 88), (signage, "signage_atlas.webp", 92),
                         (rider, "rider_atlas.webp", 90)]:
        path, size = save(img, name, q)
        report[name] = {"size": size, "w": img.size[0], "h": img.size[1]}
        print(name, img.size, size)
    # generated Java region table (GL UV, v from bottom)
    lines = ["package com.edrift.mt09gp.gl;",
             "",
             "/** Packaged signage atlas regions (generated by",
             " *  tools/textures/render_packaged_textures.py; do not edit).",
             " *  UV rects {u0,v0,u1,v1}, v from the bottom (GL). */",
             "public final class SignageAtlas {",
             "    public static final String ASSET = \"textures/signage_atlas.webp\";",
             "    private SignageAtlas() {}",
             "    public static float[] region(String key) {",
             "        switch (key) {"]
    for key, (x, y, w, h) in sorted(regions.items()):
        u0, u1 = x / 2048, (x + w) / 2048
        v1, v0 = 1 - y / 2048, 1 - (y + h) / 2048
        lines.append(f'            case "{key}": return new float[]'
                     f'{{{u0:.6f}f, {v0:.6f}f, {u1:.6f}f, {v1:.6f}f}};')
    lines += ["            default: return null;",
              "        }",
              "    }",
              "}"]
    java_path = os.path.join(ROOT, "app/src/main/java/com/edrift/mt09gp/gl/SignageAtlas.java")
    with open(java_path, "w") as fh:
        fh.write("\n".join(lines) + "\n")
    with open(os.path.join(ROOT, "tools/textures/packaged-report.json"), "w") as fh:
        json.dump({"assets": report, "signage_regions": len(regions),
                   "world_tiles": WORLD_NAMES}, fh, indent=1)
    # labelled offline contact sheet
    sheet = Image.new("RGB", (1600, 1200), (18, 20, 26))
    d = ImageDraw.Draw(sheet)
    d.text((24, 16), "MT-09 GP Racing v1.9.16 packaged textures — OFFLINE contact sheet",
           font=font(30), fill=(255, 255, 255))
    d.text((24, 54), "Offline atlas render; does not prove in-game lighting/GL path. Judge on Fold.",
           font=font(20), fill=(180, 190, 205))
    sheet.paste(world.resize((640, 640)), (24, 96))
    d.text((24, 744), "world_albedo 2048 (grass x4 / asphalt kerb gravel concrete / armco tyre line foliage / crowd facade roof)",
           font=font(17), fill=(255, 255, 255))
    sheet.paste(pbr.convert("RGB").resize((320, 320)), (688, 96))
    d.text((688, 424), "world_pbr 1024 normal+rough", font=font(17), fill=(255, 255, 255))
    sheet.paste(sky.resize((320, 320)), (688, 456))
    d.text((688, 784), "sky_atlas sunny/cloudy/rain/dusk", font=font(17), fill=(255, 255, 255))
    sheet.paste(signage.resize((512, 512)), (1032, 96))
    d.text((1032, 616), "signage_atlas 2048 fictional boards/corner/distance/pit", font=font(17), fill=(255, 255, 255))
    d.text((1032, 640), "rider_atlas 8 outfits suit/helmet/glove-boot", font=font(17), fill=(255, 255, 255))
    sheet.paste(rider.convert("RGB").resize((512, 512)), (1032, 664))
    out = os.path.expanduser("~/workspace/your_files/MT09-v1.9.16-texture-contact-sheet-offline.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    sheet.save(out)
    print("contact sheet", out)
    print("signage regions", len(regions))

if __name__ == "__main__":
    main()
