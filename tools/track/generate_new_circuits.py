#!/usr/bin/env python3
"""SUPERSEDED v1.9.41: shapes rebuilt from OSM in tools/tracks/.
Do not run - would overwrite accurate centrelines with generic splines.

Generate Bathurst/Sepang/Jerez/Assen centreline assets (v1.9.23).

Original spline layouts modelled on each circuit's published length,
corner sequence and elevation character (not surveyed/OSM data).
Catmull-Rom through control points, scaled to published length.
Signage fictional brands only.
"""
import json, math, os

OUT = os.path.join(os.path.dirname(__file__), "..", "..",
                   "app/src/main/assets/tracks")

# control points (x, z, elevation m), start/finish first
CIRCUITS = {
 "bathurst": dict(
   name="Bathurst", full="Mount Panorama Circuit, Bathurst",
   country="Australia", length=6213, width=11, pit=1, elev=174,
   ctrl=[(0,0,0),(520,-30,2),(760,-160,6),(700,-420,28),(760,-700,72),
         (620,-980,128),(380,-1120,168),(80,-1080,174),(-180,-940,158),
         (-300,-700,120),(-240,-470,74),(-420,-260,30),(-380,-60,8),
         (-180,60,2)],
   corners=[("Hell Corner",.09),("Griffins Bend",.20),("The Cutting",.30),
            ("Reid Park",.40),("Sulman Park",.47),("McPhillamy Park",.54),
            ("Skyline",.60),("The Esses",.66),("The Dipper",.71),
            ("Forrest's Elbow",.78),("The Chase",.93),("Murray's Corner",.97)],
   theme="mountain_bush", trees=55),
 "sepang": dict(
   name="Sepang", full="Sepang International Circuit",
   country="Malaysia", length=5543, width=16, pit=1, elev=18,
   ctrl=[(0,0,4),(640,-40,5),(980,-220,7),(900,-520,10),(560,-560,12),
         (420,-820,14),(700,-1080,12),(420,-1320,9),(0,-1240,7),
         (-360,-1020,6),(-300,-700,5),(-560,-430,4),(-420,-160,4),
         (-180,40,4)],
   corners=[("Turn 1",.10),("Turn 2",.14),("Turn 3",.22),("Turn 4",.30),
            ("Turn 5",.38),("Turn 6",.44),("Turn 7",.52),("Turn 8",.58),
            ("Turn 9",.65),("Turn 10",.72),("Turn 11",.78),("Turn 12",.84),
            ("Turn 13",.89),("Turn 14",.93),("Turn 15",.97)],
   theme="tropical", trees=70),
 "jerez": dict(
   name="Jerez", full="Circuito de Jerez - Angel Nieto",
   country="Spain", length=4423, width=11, pit=1, elev=24,
   ctrl=[(0,0,6),(460,-60,8),(700,-300,12),(560,-560,18),(260,-520,20),
         (80,-760,16),(340,-1020,12),(80,-1220,9),(-300,-1080,8),
         (-460,-760,10),(-300,-500,14),(-520,-260,10),(-340,-40,7),
         (-140,50,6)],
   corners=[("Expo 92",.08),("Michelin",.16),("Ducados",.26),
            ("Sito Pons",.36),("Dani Pedrosa",.46),("Dry Sack",.56),
            ("Ferrari",.66),("Angel Nieto",.76),("Peluqui",.84),
            ("Alex Criville",.90),("Jorge Lorenzo",.96)],
   theme="andalusian", trees=35),
 "assen": dict(
   name="Assen", full="TT Circuit Assen",
   country="Netherlands", length=4542, width=14, pit=-1, elev=8,
   ctrl=[(0,0,2),(520,-80,2),(820,-340,3),(680,-620,3),(360,-560,4),
         (220,-860,4),(520,-1120,3),(180,-1300,2),(-220,-1160,2),
         (-420,-860,3),(-240,-580,3),(-500,-320,2),(-360,-60,2),
         (-150,60,2)],
   corners=[("Haarbocht",.07),("Madijk",.14),("Ossebroeken",.22),
            ("Strubben",.30),("Veenslang",.40),("Ruskenhoek",.50),
            ("De Bult",.60),("Mandeveen",.68),("Duikersloot",.76),
            ("Meijersbocht",.83),("Hoge Heide",.90),("Ramshoek",.95),
            ("Geert Timmer Chicane",.98)],
   theme="dutch_parkland", trees=60),
}
SPONSORS = ["TORQOIL", "VELOTYRE", "STOPFORCE", "TITANFLOW",
            "HELMETIX", "CHAINWORKS", "SPARKLINE", "DARK SIDE"]

def spline(ctrl, per=30):
    m = len(ctrl); pts = []
    for i in range(m):
        p0, p1, p2, p3 = (ctrl[(i-1) % m], ctrl[i],
                          ctrl[(i+1) % m], ctrl[(i+2) % m])
        for k in range(per):
            t = k / per; t2, t3 = t*t, t*t*t
            pts.append([0.5*((2*p1[a]) + (-p0[a]+p2[a])*t
                        + (2*p0[a]-5*p1[a]+4*p2[a]-p3[a])*t2
                        + (-p0[a]+3*p1[a]-3*p2[a]+p3[a])*t3)
                        for a in range(3)])
    return pts

def length(pts):
    return sum(math.hypot(pts[(i+1) % len(pts)][0]-pts[i][0],
                          pts[(i+1) % len(pts)][1]-pts[i][1])
               for i in range(len(pts)))

for cid, c in CIRCUITS.items():
    pts = spline(c["ctrl"])
    scale = c["length"] / length(pts)
    miny = min(p[2] for p in pts)
    centre = [[round(p[0]*scale, 2), round(p[1]*scale, 2),
               round(max(0.0, p[2]-miny), 2)] for p in pts]
    signs = [{"text": c["name"].upper(), "at_fraction": 0.0,
              "side": "right", "type": "gantry"}]
    for i, (n, f) in enumerate(c["corners"]):
        signs.append({"text": n.upper(), "at_fraction": f,
                      "side": "right" if i % 2 else "left",
                      "type": "hoarding"})
        signs.append({"text": SPONSORS[i % len(SPONSORS)],
                      "at_fraction": round(min(0.99, f + 0.03), 3),
                      "side": "left" if i % 2 else "right",
                      "type": "hoarding"})
    data = {
      "id": cid, "name": c["name"], "full_name": c["full"],
      "country": c["country"], "length_m": float(c["length"]),
      "published_length_m": float(c["length"]),
      "track_width_m": float(c["width"]), "direction": "clockwise",
      "coordinate_system": "+x east, +z south, elevation_m up; metres; "
        "centreline[0] is start/finish, closed loop",
      "elevation_reference": "metres above lowest point (modelled)",
      "elevation_range_m": float(c["elev"]),
      "start_finish_fraction": 0.0, "pit_side": c["pit"],
      "ocean_side": 0, "centreline": centre,
      "corners": [{"name": n, "at_fraction": f} for n, f in c["corners"]],
      "scenery": {"theme": c["theme"],
                  "tree_density_per_km": c["trees"],
                  "pit_building": {"name": "Pit building",
                    "side": "right" if c["pit"] > 0 else "left",
                    "at_fraction": 0.99, "length_m": 280},
                  "signage": signs},
      "attribution": "Original spline layout modelled on published "
        "length/corner sequence; elevation modelled, not surveyed. "
        "Fictional sponsor signage only.",
    }
    path = os.path.join(OUT, cid + ".json")
    with open(path, "w") as fh:
        json.dump(data, fh, indent=1)
    print(cid, "points", len(centre), "length",
          round(length([[p[0], p[1]] for p in centre]), 1),
          "elev", round(max(p[2] for p in centre), 1))
