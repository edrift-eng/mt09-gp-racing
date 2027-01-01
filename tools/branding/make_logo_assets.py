#!/usr/bin/env python3
"""Generate splash + launcher assets from Justin's supplied MT-09 logo.

The supplied file is a black emblem/wordmark on white (JPEG data despite the
.png name). We key the white background to alpha using luminance, trim it,
and derive: black-on-transparent (splash badge), white-on-transparent
(adaptive-icon foreground / legacy icons on dark), and legacy mipmaps.
No logo geometry is redrawn; only background keying, trim, scale and the
black->white colourway needed for a dark launcher background.
"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw

SRC = Path(sys.argv[1]) if len(sys.argv) > 1 else Path.home() / "workspace/user/files/1798724050763_59_trkk.png"
ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"

def keyed_logo():
    im = Image.open(SRC).convert("RGB")
    px = im.load()
    out = Image.new("RGBA", im.size, (0, 0, 0, 0))
    op = out.load()
    for y in range(im.height):
        for x in range(im.width):
            r, g, b = px[x, y]
            lum = (r * 299 + g * 587 + b * 114) // 1000
            # White -> transparent, black -> opaque, smooth JPEG edges.
            a = max(0, min(255, int((248 - lum) * 255 / 210)))
            op[x, y] = (12, 12, 14, a)
    bbox = out.getchannel("A").getbbox()
    pad = 10
    bbox = (max(0, bbox[0]-pad), max(0, bbox[1]-pad),
            min(out.width, bbox[2]+pad), min(out.height, bbox[3]+pad))
    return out.crop(bbox)

def recolour(logo, rgb):
    out = Image.new("RGBA", logo.size, rgb + (0,))
    out.putalpha(logo.getchannel("A"))
    return out

def fit(logo, box_w, box_h):
    s = min(box_w / logo.width, box_h / logo.height)
    return logo.resize((max(1, round(logo.width*s)), max(1, round(logo.height*s))),
                       Image.LANCZOS)

def paste_centred(canvas, logo):
    canvas.alpha_composite(logo, ((canvas.width-logo.width)//2,
                                  (canvas.height-logo.height)//2))

logo = keyed_logo()
white = recolour(logo, (245, 246, 248))

# Splash: high-res black logo for a deliberate light badge, white variant too.
for name, img in (("mt09_logo.png", logo), ("mt09_logo_white.png", white)):
    big = img.resize((img.width*3, img.height*3), Image.LANCZOS)
    big.save(RES / "drawable-nodpi" / name, optimize=True)

# Adaptive foreground: 432px, logo inside the ~66dp safe zone of 108dp.
fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
paste_centred(fg, fit(white, 252, 252))
fg.save(RES / "drawable-nodpi/ic_launcher_foreground.png", optimize=True)

# Legacy mipmaps: dark background, red ring/slash accent, white logo.
for folder, size in (("mipmap-mdpi",48),("mipmap-hdpi",72),("mipmap-xhdpi",96),
                     ("mipmap-xxhdpi",144),("mipmap-xxxhdpi",192)):
    d = RES / folder
    d.mkdir(parents=True, exist_ok=True)
    icon = Image.new("RGBA", (size, size), (5, 7, 12, 255))
    dr = ImageDraw.Draw(icon)
    m = size * 0.055
    dr.ellipse([m, m, size-m, size-m], outline=(213, 0, 28, 255),
               width=max(2, round(size*0.035)))
    paste_centred(icon, fit(white, size*0.66, size*0.66))
    icon.save(d / "ic_launcher.png", optimize=True)
    icon.save(d / "ic_launcher_round.png", optimize=True)

print("logo trimmed", logo.size, "assets written under", RES)
