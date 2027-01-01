#!/usr/bin/env python3
"""Original texture assets painted by us for MT-09 GP Racing v1.5.
Informed by reference charts/photos; no copied photos or logo files.
Outputs PNGs to app/src/main/assets/textures/."""
from PIL import Image, ImageDraw, ImageFont
import math, os
OUT = os.path.join(os.path.dirname(__file__), "..", "..", "app", "src", "main", "assets", "textures")
os.makedirs(OUT, exist_ok=True)
def font(sz, bold=True):
    for p in ["/usr/share/fonts/truetype/dejavu/DejaVuSans-BoldOblique.ttf",
              "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
              "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"]:
        if os.path.exists(p):
            try: return ImageFont.truetype(p, sz)
            except Exception: pass
    return ImageFont.load_default()
def save(im, name):
    im.save(os.path.join(OUT, name), optimize=True)
    print(name, im.size, os.path.getsize(os.path.join(OUT, name)))

# ---- cluster faces -------------------------------------------------------
def cluster(gen):
    W,H=512,288
    lcd = gen<=2
    im=Image.new("RGBA",(W,H),(185,196,188,255) if lcd else (10,16,24,255))
    d=ImageDraw.Draw(im)
    ink=(25,32,38,255) if lcd else (225,238,248,255)
    accent=(11,61,145,255) if lcd else (53,224,200,255)
    # telltales
    for i,c in enumerate([(245,154,22),(53,224,101),(53,182,201),(255,32,21),(245,154,22)]):
        x=90+i*82; d.ellipse([x,18,x+34,52],fill=c+(255,),outline=ink,width=3)
    if gen==1:
        for i in range(12):
            x=36+i*38; h=26+i*3
            d.rectangle([x,128-h,x+24,128],fill=(255,32,21,255) if i>9 else ink)
        d.text((52,150),"128",font=font(92),fill=ink)
        d.rectangle([368,150,468,252],fill=accent); d.text((398,162),"3",font=font(78),fill=(255,255,255,255))
        d.text((52,252),"km/h",font=font(30),fill=ink)
    elif gen==2:
        for i in range(14):
            x=28+i*34
            d.rectangle([x,92,x+20,126],fill=(255,32,21,255) if i>11 else ink)
        d.rectangle([52,150,140,256],fill=accent); d.text((78,162),"3",font=font(78),fill=(255,255,255,255))
        d.text((190,140),"128",font=font(104),fill=ink)
        d.text((392,238),"km/h",font=font(30),fill=ink)
    elif gen==3:
        for i in range(13):
            a=math.radians(210-i*20); x=256+math.cos(a)*190; y=170+math.sin(a)*105
            d.ellipse([x-13,y-13,x+13,y+13],fill=(255,32,21,255) if i>10 else accent)
        d.text((176,108),"128",font=font(96),fill=ink)
        d.rectangle([36,238,476,272],fill=(25,184,201,255))
        d.text((52,242),"STREET  TCS 2",font=font(28),fill=(8,16,24,255))
    else:
        for i in range(16):
            x=24+i*30; h=20+i*2
            d.rectangle([x,104-h,x+18,104],fill=(255,32,21,255) if i>12 else (255,196,0,255) if i>9 else accent)
        d.rectangle([28,132,150,258],fill=(29,58,82,255)); d.text((44,146),"3",font=font(72),fill=ink)
        d.text((196,124),"128",font=font(100),fill=ink)
        d.rectangle([376,132,484,258],fill=(29,58,82,255))
        d.text((392,150),"SPORT",font=font(30),fill=accent); d.text((392,196),"TCS 2",font=font(30),fill=ink)
    save(im,f"cluster_gen{gen}.png")
for g in range(1,5): cluster(g)

# ---- headlight lenses (transparent surround) -----------------------------
def headlight(gen):
    W=H=512
    im=Image.new("RGBA",(W,H),(0,0,0,0)); d=ImageDraw.Draw(im)
    lens=(205,228,238,235); chrome=(190,200,208,255); dark=(22,26,32,255); drl=(240,250,255,255)
    if gen==1:
        d.polygon([(70,360),(52,170),(140,80),(372,80),(460,170),(442,360),(340,420),(172,420)],fill=lens,outline=dark,width=10)
        for i in range(7):
            x=110+i*48; d.line([(x,110),(x-24,390)],fill=chrome,width=10)
        d.ellipse([176,150,336,330],fill=chrome,outline=dark,width=8)
        d.ellipse([222,196,290,284],fill=(255,242,204,255))
        d.ellipse([238,96,274,132],fill=drl)
    elif gen==2:
        for side in (-1,1):
            cx=256+side*128
            d.polygon([(cx-118,300),(cx-96,150),(cx+70,118),(cx+122,190),(cx+92,322),(cx-40,348)],fill=dark)
            d.ellipse([cx-92,158,cx+92,318],fill=lens)
            d.ellipse([cx-52,188,cx+52,292],fill=dark)
            d.ellipse([cx-34,206,cx+34,274],fill=(255,246,216,255))
            # angry brow DRL
            d.line([(cx-side*118,128),(cx+side*112,86)],fill=drl,width=26)
            for i in range(3):
                x=cx-56+i*56; d.ellipse([x-13,352,x+13,378],fill=drl)
        d.polygon([(226,210),(286,210),(268,390),(256,412),(244,390)],fill=dark)
    elif gen==3:
        d.polygon([(150,390),(118,160),(196,74),(316,74),(394,160),(362,390),(292,436),(220,436)],fill=dark)
        d.ellipse([166,140,346,350],fill=chrome)
        d.ellipse([196,170,316,320],fill=(255,246,216,255))
        d.ellipse([232,206,280,284],fill=drl)
        for side in (-1,1):
            x=256+side*150; d.rounded_rectangle([x-17,120,x+17,380],16,fill=drl)
            d.line([(256+side*120,96),(256+side*238,44)],fill=drl,width=24)
    else:
        d.polygon([(24,372),(36,150),(120,64),(392,64),(476,150),(488,372),(356,436),(156,436)],fill=dark)
        d.ellipse([182,190,330,356],fill=chrome)
        d.ellipse([208,216,304,330],fill=(255,246,216,255))
        d.ellipse([238,242,274,304],fill=drl)
        for side in (-1,1):
            d.line([(256+side*118,104),(256+side*240,78)],fill=drl,width=44)
            for i in range(3): d.line([(256+side*(150+i*26),150),(256+side*(150+i*26),196)],fill=(70,80,90,255),width=10)
            d.rounded_rectangle([256+side*168-34,300,256+side*168+34,386],14,fill=(52,58,66,255))
    save(im,f"headlight_gen{gen}.png")
for g in range(1,5): headlight(g)

# ---- tail-light lenses ----------------------------------------------------
# Housing is an inverted trapezoid (wide top, narrower bottom, rounded
# corners) whose proportions vary by generation, matching
# BikeFactory.tailOutline; internals stay inside that outline.
def trapezoid(d, cx, cy, top_half, bot_half, half_h, r, fill):
    pts=[]
    for (ccx,ccy,start) in [(cx+top_half-r,cy-half_h+r,270),
                            (cx+bot_half-r,cy+half_h-r,0),
                            (cx-bot_half+r,cy+half_h-r,90),
                            (cx-top_half+r,cy-half_h+r,180)]:
        for i in range(4):
            a=math.radians(start+i*30)
            pts.append((ccx+r*math.cos(a), ccy+r*math.sin(a)))
    d.polygon(pts, fill=fill)
def tail(gen):
    W,H=512,320
    im=Image.new("RGBA",(W,H),(0,0,0,0)); d=ImageDraw.Draw(im)
    red=(224,24,32,255); bright=(255,92,72,255); dark=(18,20,24,255)
    # top/bottom half-widths + half-height mirror the 3D outline ratios
    dims={1:(238,162,140),2:(248,172,122),3:(228,134,144),4:(252,178,114)}[gen]
    trapezoid(d,256,160,dims[0],dims[1],dims[2],34,dark)
    if gen==1:
        d.polygon([(256,52),(438,148),(380,226),(256,268),(132,226),(74,148)],fill=red)
        for row in (-1,0,1):
            for col in range(-2,3):
                if abs(col)+abs(row)>2: continue
                x=256+col*62; y=160+row*56
                d.ellipse([x-17,y-17,x+17,y+17],fill=bright)
    elif gen==2:
        pts=[(86,238),(62,82),(150,196),(256,82),(362,196),(450,82),(426,238),(362,238),(256,150),(150,238)]
        d.polygon(pts,fill=red)
        d.polygon([(150,150),(214,214),(256,172),(298,214),(362,150),(350,224),(162,224)],fill=dark)
        d.line([(82,104),(430,104)],fill=bright,width=12)
    elif gen==3:
        d.polygon([(58,66),(150,58),(226,150),(222,272),(290,272),(286,150),(362,58),(454,66),(306,196),(206,196)],fill=red)
        d.line([(84,84),(428,84)],fill=bright,width=12)
    else:
        smoked=(154,20,32,255)
        d.polygon([(62,118),(450,118),(468,58),(44,58)],fill=smoked)
        d.polygon([(104,262),(408,262),(432,202),(80,202)],fill=smoked)
        d.line([(84,88),(428,88)],fill=bright,width=16)
        d.line([(110,232),(402,232)],fill=bright,width=16)
        d.rectangle([238,44,274,276],fill=dark)  # centre divider, twin-tier
    save(im,f"tail_gen{gen}.png")
for g in range(1,5): tail(g)

# ---- tank badges / wordmarks ----------------------------------------------
def roundel(name, fg, ring):
    S=384; im=Image.new("RGBA",(S,S),(0,0,0,0)); d=ImageDraw.Draw(im)
    d.ellipse([18,18,S-18,S-18],fill=ring,outline=fg,width=14)
    d.ellipse([52,52,S-52,S-52],outline=fg,width=8)
    for i,dx in enumerate((-72,0,72)):
        top=92 if i==1 else 74
        d.rounded_rectangle([S/2+dx-17,top,S/2+dx+17,196],14,fill=fg)
    d.rectangle([S/2-92,182,S/2+92,214],fill=fg)
    d.rounded_rectangle([S/2-19,196,S/2+19,308],14,fill=fg)
    save(im,name)
# Tank roundel: Justin supplied a chrome tuning-fork roundel photo
# (workspace/user/files/17987487339725504769639368963087_60_8tfc.jpg);
# processed asset badge_roundel.png (white keyed, circular alpha) is
# committed directly and NOT regenerated here. Painted fallback:
roundel("badge_roundel_painted_fallback.png",(242,244,246,255),(20,24,31,235))
def word(name, fg):
    im=Image.new("RGBA",(1024,192),(0,0,0,0)); d=ImageDraw.Draw(im)
    d.text((512,96),"YAMAHA",font=font(138),fill=fg,anchor="mm")
    save(im,name)
word("badge_wordmark_light.png",(242,244,246,255))
word("badge_wordmark_dark.png",(20,24,31,255))
def mt09(name, fg):
    im=Image.new("RGBA",(768,192),(0,0,0,0)); d=ImageDraw.Draw(im)
    d.text((384,96),"MT-09",font=font(132),fill=fg,anchor="mm")
    save(im,name)
mt09("graphic_mt09_light.png",(242,244,246,255))
mt09("graphic_mt09_dark.png",(20,24,31,255))

# ---- seat / foliage --------------------------------------------------------
im=Image.new("RGBA",(512,512),(26,27,29,255)); d=ImageDraw.Draw(im)
for y in range(0,512,8):
    for x in range(0,512,8):
        v=22+((x*7+y*13)%18); d.rectangle([x,y,x+6,y+6],fill=(v,v+1,v+3,255))
for i in range(6): d.line([(0,60+i*76),(512,40+i*76)],fill=(70,74,80,255),width=5)
save(im,"seat_grain.png")
im=Image.new("RGBA",(512,512),(0,0,0,0)); d=ImageDraw.Draw(im)
import random; rng=random.Random(7)
for i in range(900):
    x,y=rng.uniform(40,472),rng.uniform(40,472)
    if ((x-256)/220)**2+((y-256)/220)**2>1: continue
    g=rng.randint(70,150); d.ellipse([x-16,y-7,x+16,y+7],fill=(g//2,g,g//3,235))
save(im,"foliage.png")
