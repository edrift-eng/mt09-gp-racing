#!/usr/bin/env python3
"""Generate circuit JSON assets for the MT-09 GP racing game.

Input : osm_centrelines.py  (OpenStreetMap raceway nodes, racing order,
        (c) OpenStreetMap contributors, ODbL 1.0) plus the hand-modelled
        elevation profiles, corner anchors and scenery themes below.
Output: ../../app/src/main/assets/tracks/<id>.json

Method
------
1. Stitch each circuit's OSM ways end-to-start into one closed loop
   (pit lanes / alternate layouts are not in the chain).
2. Project lat/lon to local metres (equirectangular about the centroid):
   +x = east, +z = south (so north is -z; right-handed with +y up).
3. Rotate the loop so point 0 is the start/finish line, resample at
   ~10 m arc-length spacing, apply one light smoothing pass
   (kernel [1,2,1]/4) to remove node jitter without cutting hairpins.
4. Uniformly scale x/z so the polyline length equals the published lap
   length exactly. OSM lengths were already within 0.2% (see README),
   so scale factors are ~1.000-1.005 -- shapes are not distorted.
5. Elevation is a MODELLED profile (not surveyed): control points at
   known features (crests, hairpins, the Corkscrew drop, ...) joined by
   cosine interpolation, in metres above the circuit's lowest point.

Centreline points are [x, z, elevation_m]. The loop is closed: the last
point connects back to the first (no duplicated closing point), so
iterate with (i + 1) % n. start_finish_fraction is therefore 0.0 and
every at_fraction is lap distance from start/finish divided by length.

Usage: python3 generate_tracks.py [--check]
  --check  validate the JSON files already on disk instead of writing.
"""

import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from osm_centrelines import OSM_WAYS

ASSETS = (Path(__file__).resolve().parents[2]
          / "app" / "src" / "main" / "assets" / "tracks")

OSM_ATTR = ("Centreline derived from OpenStreetMap raceway ways "
            "(c) OpenStreetMap contributors, ODbL 1.0, "
            "https://www.openstreetmap.org/copyright. "
            "Elevation is a modelled profile, not surveyed data.")

# ---------------------------------------------------------------- tracks
# sf_offset_m : distance along the stitched OSM chain (from its first
#               node) to the start/finish line.
# corners     : (name, metres from start/finish, direction). Anchors come
#               from OSM named-segment midpoints / curvature peaks,
#               cross-checked against published corner distances.
# elevation   : (at_fraction, metres above lowest point) control points.
TRACKS = {
    "phillip_island": dict(
        name="Phillip Island",
        full_name="Phillip Island Grand Prix Circuit",
        country="Australia",
        target_length_m=4448.0,
        track_width_m=12.0,
        direction="counter_clockwise",
        sf_offset_m=680.0,   # Gardner Straight; Doohan apex ~730 m ahead
        corners=[
            ("Doohan Corner", 730, "right"),
            ("Southern Loop", 1190, "left"),
            ("Stoner Corner", 1720, "left"),
            ("Honda Corner (Miller Corner)", 2030, "right"),
            ("Turn 5", 2180, "right"),
            ("Siberia", 2310, "left"),
            ("Turn 7", 2590, "left"),
            ("Hayshed", 2840, "right"),
            ("Lukey Heights", 3200, "left"),
            ("MG Corner", 3480, "right"),
            ("Turn 11", 3640, "left"),
            ("Turn 12", 4020, "left"),
        ],
        # 26 m range: low near Stoner, peak at Lukey Heights, Gardner
        # Straight falling toward Doohan, steep drop Lukey -> MG.
        elevation=[(0.000, 19.0), (0.164, 13.0), (0.268, 6.0),
                   (0.387, 0.0), (0.456, 4.0), (0.520, 8.0),
                   (0.582, 11.0), (0.639, 13.0), (0.720, 26.0),
                   (0.782, 14.0), (0.820, 16.0), (0.903, 19.0)],
        scenery=dict(
            theme="coastal_headland",
            grass_colour="#6a9a3f", grass_colour_alt="#87b04c",
            sky_colour="#7ec3ee", sky_horizon_colour="#dff2fb",
            fog_colour="#cfe8f5", fog_density=0.00035,
            tree_density_per_km=18, tree_type="windswept_coastal_scrub",
            tree_colour="#3e6b2f", tree_colour_alt="#557f3a",
            sea=dict(present=True, colour="#1d6f9f",
                     colour_alt="#2b8ab5", sides=["south", "west"],
                     note="Bass Strait beyond the Southern Loop / "
                          "Stoner coast (south) and Gardner Straight "
                          "(west); cliff/grass bank between track and sea"),
            grandstands=[
                dict(name="Gardner Straight", at_fraction=0.985,
                     side="right", length_m=220),
                dict(name="Doohan Corner", at_fraction=0.150,
                     side="right", length_m=140),
                dict(name="Southern Loop", at_fraction=0.260,
                     side="left", length_m=120),
                dict(name="Siberia", at_fraction=0.515,
                     side="left", length_m=110),
                dict(name="Lukey Heights", at_fraction=0.715,
                     side="right", length_m=150),
            ],
            pit_building=dict(name="Pit building", side="right",
                              at_fraction=0.990, length_m=260),
            signage=[
                dict(text="PHILLIP ISLAND", at_fraction=0.000,
                     side="right", type="gantry"),
                dict(text="GARDNER STRAIGHT", at_fraction=0.060,
                     side="right", type="hoarding"),
                dict(text="DOOHAN", at_fraction=0.150, side="left",
                     type="hoarding"),
                dict(text="YAMAHA", at_fraction=0.240, side="left",
                     type="hoarding"),
                dict(text="STONER CORNER", at_fraction=0.380,
                     side="left", type="hoarding"),
                dict(text="TORQOIL", at_fraction=0.470, side="right",
                     type="hoarding"),
                dict(text="SIBERIA", at_fraction=0.515, side="left",
                     type="hoarding"),
                dict(text="VELOTYRE", at_fraction=0.620, side="right",
                     type="hoarding"),
                dict(text="LUKEY HEIGHTS", at_fraction=0.710,
                     side="right", type="hoarding"),
                dict(text="MG", at_fraction=0.775, side="left",
                     type="hoarding"),
                dict(text="HONDA", at_fraction=0.900, side="right",
                     type="hoarding"),
            ],
        ),
        attribution=("Layout and coastline orientation derived from "
                     "OpenStreetMap (way 43598473; (c) OpenStreetMap "
                     "contributors, ODbL 1.0, "
                     "https://www.openstreetmap.org/copyright), "
                     "cross-checked against the Mini Skyline Phillip "
                     "Island Grand Prix Circuit page "
                     "(https://miniskyline.com/racetracks/"
                     "phillip-island-grand-prix-circuit), which is drawn "
                     "from OpenStreetMap lines. Elevation is a modelled "
                     "profile, not surveyed data."),
    ),
    "mugello": dict(
        name="Mugello",
        full_name="Autodromo Internazionale del Mugello",
        country="Italy",
        target_length_m=5245.0,
        track_width_m=14.0,
        direction="clockwise",
        sf_offset_m=650.0,   # ~midpoint of the 1,141 m main straight
        corners=[
            ("San Donato", 643, "right"),
            ("Luco", 861, "left"),
            ("Poggio Secco", 1003, "right"),
            ("Materassi", 1402, "left"),
            ("Borgo San Lorenzo", 1520, "right"),
            ("Casanova", 1862, "right"),
            ("Savelli", 2017, "left"),
            ("Arrabbiata 1", 2344, "right"),
            ("Arrabbiata 2", 2596, "right"),
            ("Scarperia", 2951, "right"),
            ("Palagio", 3080, "left"),
            ("Correntaio", 3554, "right"),
            ("Biondetti 1", 3810, "left"),
            ("Biondetti 2", 3877, "right"),
            ("Bucine", 4438, "left"),
        ],
        # 41 m range: Poggio Secco highest, Arrabbiata 1 lowest,
        # main straight climbing toward San Donato.
        elevation=[(0.000, 20.0), (0.110, 24.0), (0.123, 22.0),
                   (0.164, 32.0), (0.191, 41.0), (0.267, 34.0),
                   (0.290, 30.0), (0.355, 21.0), (0.385, 14.0),
                   (0.447, 0.0), (0.495, 9.0), (0.563, 21.0),
                   (0.587, 24.0), (0.678, 27.0), (0.733, 20.0),
                   (0.846, 12.0), (0.930, 16.0)],
        scenery=dict(
            theme="tuscan_hills",
            grass_colour="#5d9440", grass_colour_alt="#7fae4e",
            sky_colour="#6fb7ec", sky_horizon_colour="#e3f3fd",
            fog_colour="#d8ecf7", fog_density=0.00030,
            tree_density_per_km=85, tree_type="cypress_and_oak",
            tree_colour="#2f5d33", tree_colour_alt="#47763c",
            sea=dict(present=False),
            grandstands=[
                dict(name="Main straight", at_fraction=0.985,
                     side="right", length_m=300),
                dict(name="San Donato", at_fraction=0.120,
                     side="left", length_m=180),
                dict(name="Arrabbiata", at_fraction=0.470,
                     side="left", length_m=160),
                dict(name="Correntaio hillside", at_fraction=0.670,
                     side="left", length_m=200),
                dict(name="Bucine", at_fraction=0.840, side="right",
                     length_m=150),
            ],
            pit_building=dict(name="Pit building", side="right",
                              at_fraction=0.990, length_m=320),
            signage=[
                dict(text="MUGELLO", at_fraction=0.000, side="right",
                     type="gantry"),
                dict(text="AUTODROMO DEL MUGELLO", at_fraction=0.050,
                     side="right", type="hoarding"),
                dict(text="SAN DONATO", at_fraction=0.115, side="left",
                     type="hoarding"),
                dict(text="DUCATI", at_fraction=0.270, side="right",
                     type="hoarding"),
                dict(text="TORQOIL", at_fraction=0.380, side="left",
                     type="hoarding"),
                dict(text="ARRABBIATA", at_fraction=0.460, side="left",
                     type="hoarding"),
                dict(text="VELOTYRE", at_fraction=0.560, side="right",
                     type="hoarding"),
                dict(text="YAMAHA", at_fraction=0.675, side="left",
                     type="hoarding"),
                dict(text="BUCINE", at_fraction=0.840, side="right",
                     type="hoarding"),
            ],
        ),
        attribution=OSM_ATTR,
    ),
    "silverstone": dict(
        name="Silverstone",
        full_name="Silverstone Circuit (Grand Prix / Arena layout)",
        country="United Kingdom",
        target_length_m=5891.0,
        track_width_m=15.0,
        direction="clockwise",
        sf_offset_m=180.0,   # Hamilton Straight, before Abbey
        corners=[
            ("Abbey", 336, "right"),
            ("Farm Curve", 533, "left"),
            ("Village", 796, "right"),
            ("The Loop", 948, "left"),
            ("Aintree", 1123, "left"),
            ("Brooklands", 1886, "left"),
            ("Luffield", 2102, "right"),
            ("Woodcote", 2438, "right"),
            ("Copse", 2994, "right"),
            ("Maggotts", 3543, "left"),
            ("Becketts", 3774, "right"),
            ("Chapel Curve", 3986, "left"),
            ("Stowe", 4954, "right"),
            ("Vale", 5426, "left"),
            ("Club", 5581, "right"),
        ],
        # Flat airfield: ~11 m range, high at Becketts, low at Vale.
        elevation=[(0.000, 4.5), (0.057, 5.5), (0.135, 3.5),
                   (0.161, 3.0), (0.191, 3.5), (0.320, 5.5),
                   (0.357, 6.0), (0.414, 7.0), (0.508, 9.0),
                   (0.601, 10.0), (0.640, 11.0), (0.676, 10.0),
                   (0.760, 7.0), (0.841, 5.0), (0.921, 0.0),
                   (0.947, 2.5)],
        scenery=dict(
            theme="flat_airfield",
            grass_colour="#5f9c46", grass_colour_alt="#79b45a",
            sky_colour="#8fc7e8", sky_horizon_colour="#e8f4fa",
            fog_colour="#ddeef6", fog_density=0.00045,
            tree_density_per_km=12, tree_type="sparse_hedgerow",
            tree_colour="#40683a", tree_colour_alt="#5a8148",
            sea=dict(present=False),
            grandstands=[
                dict(name="Hamilton Straight / Wing", at_fraction=0.990,
                     side="left", length_m=320),
                dict(name="Abbey", at_fraction=0.055, side="right",
                     length_m=200),
                dict(name="Village", at_fraction=0.130, side="right",
                     length_m=180),
                dict(name="Wellington Straight", at_fraction=0.250,
                     side="right", length_m=220),
                dict(name="Woodcote", at_fraction=0.410, side="right",
                     length_m=200),
                dict(name="Copse", at_fraction=0.505, side="right",
                     length_m=180),
                dict(name="Becketts", at_fraction=0.635, side="right",
                     length_m=220),
                dict(name="Stowe", at_fraction=0.840, side="right",
                     length_m=200),
                dict(name="Club", at_fraction=0.945, side="right",
                     length_m=200),
            ],
            pit_building=dict(name="Silverstone Wing pits", side="left",
                              at_fraction=0.990, length_m=340),
            signage=[
                dict(text="SILVERSTONE", at_fraction=0.000, side="left",
                     type="gantry"),
                dict(text="VELOTYRE", at_fraction=0.060, side="right",
                     type="hoarding"),
                dict(text="VILLAGE", at_fraction=0.130, side="right",
                     type="hoarding"),
                dict(text="TORQOIL", at_fraction=0.300, side="right",
                     type="hoarding"),
                dict(text="WOODCOTE", at_fraction=0.410, side="right",
                     type="hoarding"),
                dict(text="COPSE", at_fraction=0.500, side="right",
                     type="hoarding"),
                dict(text="MAGGOTTS", at_fraction=0.595, side="right",
                     type="hoarding"),
                dict(text="BECKETTS", at_fraction=0.635, side="right",
                     type="hoarding"),
                dict(text="YAMAHA", at_fraction=0.760, side="right",
                     type="hoarding"),
                dict(text="STOWE", at_fraction=0.835, side="right",
                     type="hoarding"),
                dict(text="CLUB", at_fraction=0.940, side="right",
                     type="hoarding"),
            ],
        ),
        attribution=OSM_ATTR,
    ),
    "laguna_seca": dict(
        name="Laguna Seca",
        full_name="WeatherTech Raceway Laguna Seca",
        country="United States",
        target_length_m=3602.0,
        track_width_m=12.0,
        direction="counter_clockwise",
        sf_offset_m=3030.0,  # front straight, before the Turn 1 crest
        corners=[
            ("Turn 1", 210, "left"),
            ("Andretti Hairpin", 500, "left"),
            ("Turn 3", 771, "right"),
            ("Turn 4", 1041, "right"),
            ("Turn 5", 1531, "left"),
            ("Turn 6", 1931, "left"),
            ("Turn 7", 2351, "right"),
            ("The Corkscrew (Turn 8)", 2421, "left"),
            ("The Corkscrew (Turn 8A)", 2541, "right"),
            ("Rainey Curve", 2731, "left"),
            ("Turn 10", 2981, "right"),
            ("Turn 11", 3271, "left"),
        ],
        # 55 m range: dry-lake infield low, Rahal Straight climb to the
        # Corkscrew crest, 18 m drop through 8/8A, 33 m down to Rainey.
        elevation=[(0.000, 14.0), (0.058, 18.0), (0.139, 2.0),
                   (0.214, 0.0), (0.289, 3.0), (0.425, 10.0),
                   (0.536, 24.0), (0.610, 38.0), (0.653, 52.0),
                   (0.672, 55.0), (0.690, 42.0), (0.705, 37.0),
                   (0.758, 22.0), (0.828, 14.0), (0.908, 9.0)],
        scenery=dict(
            theme="dry_california_hills",
            grass_colour="#a8a05c", grass_colour_alt="#c2b878",
            sky_colour="#79bdef", sky_horizon_colour="#e6f5fc",
            fog_colour="#e2f0f7", fog_density=0.00025,
            tree_density_per_km=45, tree_type="oak_and_pine",
            tree_colour="#4a6b35", tree_colour_alt="#647f42",
            sea=dict(present=False),
            grandstands=[
                dict(name="Turn 4", at_fraction=0.285, side="right",
                     length_m=160),
                dict(name="Turn 11", at_fraction=0.905, side="right",
                     length_m=160),
                dict(name="Andretti Hairpin hillside", at_fraction=0.135,
                     side="right", length_m=180),
                dict(name="Corkscrew hillside", at_fraction=0.685,
                     side="right", length_m=180),
            ],
            pit_building=dict(name="Pit building", side="right",
                              at_fraction=0.985, length_m=240),
            signage=[
                dict(text="LAGUNA SECA", at_fraction=0.000, side="right",
                     type="gantry"),
                dict(text="WEATHERTECH RACEWAY", at_fraction=0.030,
                     side="right", type="hoarding"),
                dict(text="ANDRETTI HAIRPIN", at_fraction=0.130,
                     side="right", type="hoarding"),
                dict(text="YAMAHA", at_fraction=0.280, side="right",
                     type="hoarding"),
                dict(text="TORQOIL", at_fraction=0.420, side="right",
                     type="hoarding"),
                dict(text="RAHAL STRAIGHT", at_fraction=0.600,
                     side="right", type="hoarding"),
                dict(text="CORKSCREW", at_fraction=0.665, side="right",
                     type="hoarding"),
                dict(text="RAINEY CURVE", at_fraction=0.750,
                     side="right", type="hoarding"),
                dict(text="VELOTYRE", at_fraction=0.900, side="right",
                     type="hoarding"),
            ],
        ),
        attribution=OSM_ATTR,
    ),
    # v1.9.41: Bathurst/Sepang/Jerez/Assen rebuilt from OSM centrelines
    # after shape audit found the v1.9.23 original splines generic and
    # Sepang/Jerez/Assen mirrored (counter-clockwise vs official
    # clockwise); Bathurst is anti-clockwise.
    "bathurst": dict(
        name="Bathurst", full_name="Mount Panorama Circuit, Bathurst",
        country="Australia", target_length_m=6213.0, track_width_m=11.0,
        direction="counter_clockwise", sf_offset_m=115.0,
        corners=[("Hell Corner",360,"left"),("Griffins Bend",1550,"right"),
            ("The Cutting",2000,"left"),("Reid Park",2430,"right"),
            ("Sulman Park",2700,"left"),("McPhillamy Park",2970,"left"),
            ("Brock's Skyline",3290,"right"),("The Esses",3430,"left"),
            ("The Dipper",3530,"left"),("Forrest's Elbow",3890,"left"),
            ("The Chase",5280,"right"),("Murray's Corner",6080,"left")],
        elevation=[(0.000,4.0),(0.058,6.0),(0.250,55.0),(0.322,105.0),
            (0.391,150.0),(0.478,170.0),(0.530,174.0),(0.568,150.0),
            (0.626,105.0),(0.850,25.0),(0.979,6.0)],
        scenery=dict(theme="mountain_bush", grass_colour="#7a9a44",
            grass_colour_alt="#93ad55", sky_colour="#7ec3ee",
            sky_horizon_colour="#dff2fb", fog_colour="#cfe8f5",
            fog_density=0.00030, tree_density_per_km=55,
            tree_type="eucalypt", tree_colour="#4a6b35",
            tree_colour_alt="#5f7f42", sea=dict(present=False),
            grandstands=[dict(name="Pit Straight",at_fraction=0.985,side="right",length_m=220),
                dict(name="Hell Corner",at_fraction=0.055,side="right",length_m=120),
                dict(name="McPhillamy Park",at_fraction=0.475,side="left",length_m=140),
                dict(name="The Chase",at_fraction=0.845,side="left",length_m=130)],
            pit_building=dict(name="Pit building",side="right",at_fraction=0.990,length_m=280),
            signage=[dict(text="BATHURST",at_fraction=0.000,side="right",type="gantry"),
                dict(text="HELL CORNER",at_fraction=0.055,side="left",type="hoarding"),
                dict(text="TORQOIL",at_fraction=0.120,side="right",type="hoarding"),
                dict(text="MOUNTAIN STRAIGHT",at_fraction=0.180,side="left",type="hoarding"),
                dict(text="VELOTYRE",at_fraction=0.350,side="right",type="hoarding"),
                dict(text="SKYLINE",at_fraction=0.525,side="left",type="hoarding"),
                dict(text="STOPFORCE",at_fraction=0.650,side="right",type="hoarding"),
                dict(text="CONROD STRAIGHT",at_fraction=0.750,side="left",type="hoarding"),
                dict(text="TITANFLOW",at_fraction=0.900,side="right",type="hoarding")]),
        attribution=OSM_ATTR),
    "sepang": dict(
        name="Sepang", full_name="Sepang International Circuit",
        country="Malaysia", target_length_m=5543.0, track_width_m=16.0,
        direction="clockwise", sf_offset_m=5096.0,
        corners=[("Turn 1",600,"right"),("Turn 2",800,"left"),
            ("Turn 3",1150,"right"),("Langkawi Curve",1570,"right"),
            ("Genting Curve",2000,"left"),("Turn 6",2250,"right"),
            ("KLIA Curve",2600,"right"),("Turn 8",2800,"right"),
            ("Berjaya Tioman Corner",3150,"left"),("Turn 10",3450,"right"),
            ("Turn 11",3700,"right"),("Turn 12",3950,"left"),
            ("Turn 13",4100,"right"),("Sunway Lagoon Corner",4350,"right"),
            ("Turn 15",5050,"left")],
        elevation=[(0.000,8.0),(0.108,6.0),(0.283,12.0),(0.383,18.0),
            (0.568,14.0),(0.785,8.0),(0.911,5.0)],
        scenery=dict(theme="tropical", grass_colour="#4f9440",
            grass_colour_alt="#63a84e", sky_colour="#86c8ee",
            sky_horizon_colour="#e6f4fb", fog_colour="#d8ecf5",
            fog_density=0.00045, tree_density_per_km=70,
            tree_type="palm", tree_colour="#2f6b33",
            tree_colour_alt="#47854a", sea=dict(present=False),
            grandstands=[dict(name="Main Grandstand",at_fraction=0.985,side="left",length_m=300),
                dict(name="Turn 1",at_fraction=0.105,side="left",length_m=160),
                dict(name="Genting Curve",at_fraction=0.375,side="right",length_m=140),
                dict(name="Turn 15",at_fraction=0.905,side="right",length_m=160)],
            pit_building=dict(name="Pit building",side="left",at_fraction=0.990,length_m=300),
            signage=[dict(text="SEPANG",at_fraction=0.000,side="left",type="gantry"),
                dict(text="TURN 1",at_fraction=0.105,side="left",type="hoarding"),
                dict(text="TORQOIL",at_fraction=0.180,side="right",type="hoarding"),
                dict(text="LANGKAWI",at_fraction=0.280,side="left",type="hoarding"),
                dict(text="VELOTYRE",at_fraction=0.450,side="right",type="hoarding"),
                dict(text="KLIA CURVE",at_fraction=0.465,side="left",type="hoarding"),
                dict(text="STOPFORCE",at_fraction=0.650,side="right",type="hoarding"),
                dict(text="SUNWAY LAGOON",at_fraction=0.780,side="left",type="hoarding"),
                dict(text="TITANFLOW",at_fraction=0.900,side="right",type="hoarding")]),
        attribution=OSM_ATTR),
    "jerez": dict(
        name="Jerez", full_name="Circuito de Jerez - Angel Nieto",
        country="Spain", target_length_m=4423.0, track_width_m=11.0,
        direction="clockwise", sf_offset_m=4201.0,
        corners=[("Expo 92",265,"right"),("Michelin",515,"right"),
            ("Ducados",635,"left"),("Turn 4",870,"right"),
            ("Sito Pons",1275,"right"),("Dry Sack",2070,"right"),
            ("Turn 7",2400,"left"),("Aspar",2700,"left"),
            ("Angel Nieto",2995,"right"),("Peluqui",3150,"left"),
            ("Alex Criville",3350,"right"),("Ferrari",3660,"right"),
            ("Jorge Lorenzo",4010,"left")],
        elevation=[(0.000,10.0),(0.060,12.0),(0.288,22.0),(0.468,14.0),
            (0.677,24.0),(0.827,16.0),(0.907,12.0)],
        scenery=dict(theme="andalusian", grass_colour="#8a9a4a",
            grass_colour_alt="#a3ad5c", sky_colour="#7ec3ee",
            sky_horizon_colour="#eaf5fb", fog_colour="#dceef5",
            fog_density=0.00028, tree_density_per_km=35,
            tree_type="olive", tree_colour="#5a7038",
            tree_colour_alt="#71854a", sea=dict(present=False),
            grandstands=[dict(name="Main Straight",at_fraction=0.985,side="right",length_m=220),
                dict(name="Expo 92",at_fraction=0.055,side="left",length_m=130),
                dict(name="Dry Sack",at_fraction=0.465,side="left",length_m=140),
                dict(name="Jorge Lorenzo",at_fraction=0.900,side="right",length_m=150)],
            pit_building=dict(name="Pit building",side="right",at_fraction=0.990,length_m=260),
            signage=[dict(text="JEREZ",at_fraction=0.000,side="right",type="gantry"),
                dict(text="EXPO 92",at_fraction=0.055,side="left",type="hoarding"),
                dict(text="TORQOIL",at_fraction=0.150,side="right",type="hoarding"),
                dict(text="SITO PONS",at_fraction=0.285,side="left",type="hoarding"),
                dict(text="VELOTYRE",at_fraction=0.400,side="right",type="hoarding"),
                dict(text="DRY SACK",at_fraction=0.465,side="left",type="hoarding"),
                dict(text="STOPFORCE",at_fraction=0.650,side="right",type="hoarding"),
                dict(text="ANGEL NIETO",at_fraction=0.675,side="left",type="hoarding"),
                dict(text="TITANFLOW",at_fraction=0.880,side="right",type="hoarding")]),
        attribution=OSM_ATTR),
    "assen": dict(
        name="Assen", full_name="TT Circuit Assen",
        country="Netherlands", target_length_m=4542.0, track_width_m=14.0,
        direction="clockwise", sf_offset_m=0.0,
        corners=[("Haarbocht",250,"right"),("Madijk",450,"right"),
            ("Ossebroeken",750,"right"),("Strubben",1400,"left"),
            ("Veenslang",1600,"right"),("Ruskenhoek",1900,"right"),
            ("Stekkenwal",2200,"right"),("De Bult",2350,"left"),
            ("Mandeveen",2600,"right"),("Duikersloot",2850,"left"),
            ("Meeuwenmeer",3050,"left"),("Hoge Heide",3300,"right"),
            ("Ramshoek",3750,"left"),("Geert Timmer Chicane",4250,"left")],
        elevation=[(0.000,3.0),(0.308,5.0),(0.572,8.0),(0.826,4.0)],
        scenery=dict(theme="dutch_parkland", grass_colour="#5d9a45",
            grass_colour_alt="#74ad58", sky_colour="#84c0e8",
            sky_horizon_colour="#e2f0f8", fog_colour="#d4e6f0",
            fog_density=0.00040, tree_density_per_km=60,
            tree_type="pine", tree_colour="#33582e",
            tree_colour_alt="#47703f", sea=dict(present=False),
            grandstands=[dict(name="Main Straight",at_fraction=0.985,side="right",length_m=240),
                dict(name="Strubben",at_fraction=0.305,side="right",length_m=150),
                dict(name="Ruskenhoek",at_fraction=0.415,side="left",length_m=130),
                dict(name="Geert Timmer",at_fraction=0.930,side="left",length_m=170)],
            pit_building=dict(name="Pit building",side="right",at_fraction=0.990,length_m=280),
            signage=[dict(text="ASSEN",at_fraction=0.000,side="right",type="gantry"),
                dict(text="HAARBOCHT",at_fraction=0.050,side="left",type="hoarding"),
                dict(text="TORQOIL",at_fraction=0.140,side="right",type="hoarding"),
                dict(text="STRUBBEN",at_fraction=0.305,side="left",type="hoarding"),
                dict(text="VELOTYRE",at_fraction=0.450,side="right",type="hoarding"),
                dict(text="MANDEVEEN",at_fraction=0.570,side="left",type="hoarding"),
                dict(text="STOPFORCE",at_fraction=0.720,side="right",type="hoarding"),
                dict(text="RAMSHOEK",at_fraction=0.820,side="left",type="hoarding"),
                dict(text="TITANFLOW",at_fraction=0.940,side="right",type="hoarding")]),
        attribution=OSM_ATTR),
}

# ---------------------------------------------------------------- helpers

def stitch(track_id):
    """Chain OSM ways into one closed lat/lon loop (no closing dup)."""
    pts = []
    for _wid, nodes in OSM_WAYS[track_id]:
        seg = list(nodes)
        if pts and seg and _dist_m(pts[-1], seg[0]) < 2.0:
            seg = seg[1:]
        pts.extend(seg)
    if len(pts) > 1 and _dist_m(pts[0], pts[-1]) < 2.0:
        pts.pop()
    return pts


def _dist_m(a, b):
    r = 6371000.0
    p1, p2 = math.radians(a[0]), math.radians(b[0])
    dp, dl = p2 - p1, math.radians(b[1] - a[1])
    h = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(math.sqrt(h))


def project(pts):
    """lat/lon -> (x east, z south) metres about the centroid."""
    lat0 = sum(p[0] for p in pts) / len(pts)
    lon0 = sum(p[1] for p in pts) / len(pts)
    phi = math.radians(lat0)          # WGS84 metres per degree
    kx = 111412.84 * math.cos(phi) - 93.5 * math.cos(3 * phi)
    ky = (111132.92 - 559.82 * math.cos(2 * phi)
          + 1.175 * math.cos(4 * phi))
    return [((lon - lon0) * kx, -(lat - lat0) * ky) for lat, lon in pts]


def polyline_length(pts):
    return sum(math.hypot(pts[(i + 1) % len(pts)][0] - pts[i][0],
                          pts[(i + 1) % len(pts)][1] - pts[i][1])
               for i in range(len(pts)))


def resample(pts, start_offset_m, n):
    """n points at uniform arc length, starting start_offset_m along pts."""
    cum = [0.0]
    for i in range(len(pts)):
        a, b = pts[i], pts[(i + 1) % len(pts)]
        cum.append(cum[-1] + math.hypot(b[0] - a[0], b[1] - a[1]))
    total = cum[-1]
    out, j = [], 0
    for k in range(n):
        d = (start_offset_m + total * k / n) % total
        while not (cum[j] <= d < cum[j + 1]) or cum[j + 1] == cum[j]:
            j = (j + 1) % len(pts)
            if cum[j] > d:      # wrapped past the end of cum
                j = 0
        seg = cum[j + 1] - cum[j]
        t = 0.0 if seg == 0 else (d - cum[j]) / seg
        a, b = pts[j], pts[(j + 1) % len(pts)]
        out.append((a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1])))
    return out, total


def smooth(pts):
    n = len(pts)
    return [((pts[(i - 1) % n][0] + 2 * pts[i][0] + pts[(i + 1) % n][0]) / 4.0,
             (pts[(i - 1) % n][1] + 2 * pts[i][1] + pts[(i + 1) % n][1]) / 4.0)
            for i in range(n)]


def elevation_at(profile, frac):
    """Cosine interpolation between (fraction, elevation) controls."""
    p = sorted(profile)
    for i in range(len(p)):
        f0, e0 = p[i]
        f1, e1 = p[(i + 1) % len(p)]
        span = (f1 - f0) % 1.0 or 1.0
        d = (frac - f0) % 1.0
        if d <= span:
            t = d / span
            return e0 + (e1 - e0) * (1 - math.cos(math.pi * t)) / 2
    return p[0][1]


def build(track_id, cfg):
    raw = project(stitch(track_id))
    osm_length = polyline_length(raw)
    n = round(cfg["target_length_m"] / 10.0)      # ~10 m spacing
    pts, _ = resample(raw, cfg["sf_offset_m"], n)
    pts = smooth(pts)
    scale = cfg["target_length_m"] / polyline_length(pts)
    # centre on origin, apply scale (x/z only; elevation is modelled)
    cx = sum(p[0] for p in pts) / n
    cz = sum(p[1] for p in pts) / n
    pts = [((x - cx) * scale, (z - cz) * scale) for x, z in pts]

    centreline = []
    for i, (x, z) in enumerate(pts):
        elev = elevation_at(cfg["elevation"], i / n)
        centreline.append([round(x, 2), round(z, 2), round(elev, 2)])
    length = polyline_length([(p[0], p[1]) for p in centreline])

    return dict(
        id=track_id,
        name=cfg["name"],
        full_name=cfg["full_name"],
        country=cfg["country"],
        length_m=round(length, 1),
        published_length_m=cfg["target_length_m"],
        track_width_m=cfg["track_width_m"],
        direction=cfg["direction"],
        coordinate_system=("+x east, +z south, elevation_m up; metres; "
                           "centreline[0] is start/finish and the last "
                           "point connects back to it (closed loop, no "
                           "duplicated closing point)"),
        elevation_reference="metres above the circuit's lowest point "
                            "(modelled profile)",
        elevation_range_m=round(max(p[2] for p in centreline)
                                - min(p[2] for p in centreline), 1),
        start_finish_fraction=0.0,
        pit_side=(-1 if cfg["scenery"]["pit_building"]["side"] == "left"
                  else 1),
        ocean_side=1 if cfg["scenery"]["sea"].get("present") else 0,
        centreline=centreline,
        corners=[dict(name=name,
                      at_fraction=round(m / cfg["target_length_m"], 4),
                      direction=d)
                 for name, m, d in cfg["corners"]],
        scenery=cfg["scenery"],
        osm_way_ids=[wid for wid, _ in OSM_WAYS[track_id]],
        osm_centreline_length_m=round(osm_length, 1),
        scale_factor=round(scale, 5),
        attribution=cfg["attribution"],
    )


def validate(doc):
    pts = doc["centreline"]
    assert 200 <= len(pts) <= 700, f"point count {len(pts)}"
    length = polyline_length([(p[0], p[1]) for p in pts])
    assert abs(length - doc["length_m"]) < 1.0
    assert abs(length / doc["published_length_m"] - 1) < 0.10
    gaps = [math.hypot(pts[(i + 1) % len(pts)][0] - pts[i][0],
                       pts[(i + 1) % len(pts)][1] - pts[i][1])
            for i in range(len(pts))]
    assert min(gaps) > 3.0 and max(gaps) < 25.0, (min(gaps), max(gaps))
    fracs = [c["at_fraction"] for c in doc["corners"]]
    assert fracs == sorted(fracs) and all(0 <= f < 1 for f in fracs)
    return length, min(gaps), max(gaps)


def main():
    check_only = "--check" in sys.argv
    ASSETS.mkdir(parents=True, exist_ok=True)
    for track_id, cfg in TRACKS.items():
        path = ASSETS / f"{track_id}.json"
        if check_only:
            doc = json.loads(path.read_text())
        else:
            doc = build(track_id, cfg)
            # one centreline point per line, rest pretty-printed
            slim = dict(doc, centreline="__CENTRELINE__")
            text = json.dumps(slim, indent=1)
            points = ",\n".join(
                "  [%s]" % ", ".join(repr(v) for v in p)
                for p in doc["centreline"])
            text = text.replace('"__CENTRELINE__"',
                                "[\n%s\n ]" % points)
            path.write_text(text + "\n")
        length, gmin, gmax = validate(doc)
        print(f"{track_id:16s} points={len(doc['centreline']):3d} "
              f"length={length:7.1f} m "
              f"(published {doc['published_length_m']:.0f}, "
              f"OSM {doc['osm_centreline_length_m']:.1f}, "
              f"scale {doc['scale_factor']:.5f}) "
              f"spacing {gmin:.1f}-{gmax:.1f} m "
              f"elev range {doc['elevation_range_m']:.1f} m "
              f"corners={len(doc['corners'])} -> {path.name}")


if __name__ == "__main__":
    main()
