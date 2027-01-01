# Track data — sources, schema, accuracy

Circuit JSON assets live in `app/src/main/assets/tracks/`. They are
generated, not hand-edited:

```
python3 tools/tracks/generate_tracks.py           # regenerate assets
python3 tools/tracks/generate_tracks.py --check   # validate assets on disk
```

- `generate_tracks.py` — stitching/projection/resampling/elevation/scenery
  definitions and validation.
- `osm_centrelines.py` — the OpenStreetMap raceway nodes used as input
  (fetched 2027-01-01 via the Overpass API, racing order, way IDs kept),
  so regeneration works offline. © OpenStreetMap contributors, ODbL 1.0:
  https://www.openstreetmap.org/copyright

## Schema (per circuit JSON)

| field | meaning |
|---|---|
| `id`, `name` (short, HUD), `full_name`, `country` | identity |
| `pit_side`, `ocean_side` | +1 right / −1 left of travel for pits; 1 if sea present (Phillip Island) |
| `length_m` | actual polyline length of `centreline` (x/z) |
| `published_length_m` | official lap length it was scaled to |
| `track_width_m` | nominal racing-surface width |
| `direction` | `clockwise` / `counter_clockwise` (north-up map) |
| `centreline` | `[[x, z, elevation_m], …]`, metres, ~10 m spacing. **+x east, +z south** (north = −z), elevation up, relative to the circuit's lowest point. Point 0 is start/finish; the loop is closed — the last point connects back to point 0, with **no duplicated closing point** (iterate `(i+1) % n`). Points are in racing direction. |
| `start_finish_fraction` | 0.0 (point 0), by construction |
| `corners` | `[{name, at_fraction, direction}]`, `at_fraction` = lap distance from start/finish ÷ length, `direction` = `left`/`right` |
| `scenery` | `theme`, grass/sky/fog colours (hex), `fog_density`, `tree_density_per_km`, `tree_type`, tree colours, `sea` (Phillip Island: Bass Strait south + west), `grandstands` `[{name, at_fraction, side, length_m}]`, `pit_building` `{name, side, at_fraction, length_m}`, `signage` `[{text, at_fraction, side, type}]` — plain text only, no logo artwork. `side` is left/right relative to racing direction. |
| `osm_way_ids`, `osm_centreline_length_m`, `scale_factor` | provenance of the geometry |
| `attribution` | credit string to surface in-game (credits screen) |

## Validation (2027-01-01 run)

| circuit | points | length_m | published | OSM raw | scale | spacing | elevation range |
|---|---|---|---|---|---|---|---|
| Phillip Island | 445 | 4448.0 | 4448 | 4451.9 | 1.00152 | 9.5–10.0 m | 26.0 m |
| Mugello | 524 | 5245.0 | 5245 | 5246.7 | 1.00175 | 9.9–10.0 m | 41.0 m |
| Silverstone | 589 | 5891.0 | 5891 | 5891.1 | 1.00270 | 9.3–10.0 m | 11.0 m |
| Laguna Seca | 360 | 3602.0 | 3602 | 3599.2 | 1.00505 | 8.9–10.1 m | 55.0 m |

All JSON parses; loops close (last→first gap is one normal ~10 m step);
corner fractions are sorted and within [0, 1); signed-area check confirms
Phillip Island/Laguna Seca counter-clockwise and Mugello/Silverstone
clockwise in the +x-east/+z-south frame.

Scale note: raw OSM centrelines already matched published lengths within
0.1%; the small `scale_factor` (>1) mostly undoes the slight shortening
from the light smoothing pass, applied uniformly to x/z so shapes are
not distorted.

## Sources

- **Geometry (all four):** OpenStreetMap `highway=raceway` ways, chained
  end-to-end in racing order, pit lanes and alternate layouts excluded
  (Silverstone = modern Grand Prix/Arena layout via Abbey–Farm–Village–
  Loop–Aintree–Wellington–Brooklands–Luffield–Woodcote–Copse–Maggotts–
  Becketts–Chapel–Hangar–Stowe–Vale–Club). Way IDs are in each JSON.
- **Phillip Island cross-check:** Mini Skyline, "Phillip Island Grand
  Prix Circuit" (https://miniskyline.com/racetracks/phillip-island-grand-prix-circuit)
  — 4.448 km, 12 turns, drawn from OpenStreetMap lines, 1×1.9 km print
  footprint (matches the generated 658×1492 m bounding box plus margin).
  Corner distances from start/finish cross-checked against Contour's
  Phillip Island lap breakdown (Doohan 0.73 km … Turn 12 4.05 km) and
  OSM curvature peaks, which agreed within ~80 m; start/finish was
  anchored 680 m along the OSM way so Doohan falls at 730 m, which also
  puts Southern Loop/Honda/MG/Turn 11 on their published distances.
  Bass Strait lies south (Southern Loop/Stoner coast) and west
  (Gardner Straight) — encoded in `scenery.sea`.
- **Lengths/corner names/directions:** published circuit data
  (Phillip Island 4.448 km/12 turns CCW, Gardner Straight falling to
  Doohan, climb Siberia→Hayshed→Lukey Heights, drop to MG; Mugello
  5.245 km/15 turns CW, 1,141 m main straight, Poggio Secco highest,
  Arrabbiata 1 lowest; Silverstone 5.891 km/18 turns CW, ~11 m elevation
  change, flat airfield; Laguna Seca 3.602 km/11 turns CCW, ~55 m
  elevation change, Corkscrew dropping ~18 m through Turns 8/8A and
  ~33 m from Turn 8 to Rainey Curve). Honda Corner is listed as
  "Honda Corner (Miller Corner)" — renamed for Jack Miller in 2022.

## Accuracy limits (honest)

- **Plan shape:** as good as OSM mapping — typically within a few metres
  of the real centreline; not survey-grade. One light smoothing pass
  ([1,2,1]/4 at 10 m spacing) removes node jitter and rounds the
  tightest hairpin apexes by roughly a metre.
- **Elevation is modelled, not measured.** Control points sit at known
  features with published total ranges (PI 26 m, Mugello 41 m,
  Silverstone 11 m, Laguna Seca 55 m) and the Corkscrew's 18 m/33 m
  drops; gradients between controls are cosine-interpolated, so local
  grades (e.g. the exact Lukey Heights crest, San Donato dip) are
  plausible, not exact. Elevation is relative (lowest point = 0), not
  altitude above sea level.
- **Start/finish placement** is approximate (±50–100 m): Phillip Island
  anchored via Doohan distance, Mugello at the main-straight midpoint,
  Silverstone on Hamilton Straight before Abbey, Laguna Seca on the
  front straight before the Turn 1 crest. Corner `at_fraction` values
  inherit that offset and are apex approximations (±80 m on broad
  corners like Lukey Heights/Turn 12, tighter on hairpins).
- **Scenery** (grandstand/pit positions, tree density, colours, signage
  placement) is thematic placement at the right corners/straights, not
  a surveyed site plan. Signage is plain text using real circuit/sponsor
  names; no logo artwork is included.
- Track width is a single nominal value per circuit; real width varies
  (e.g. Phillip Island ~10–13 m, Silverstone ~12–17 m).

## v1.9.41 shape audit

Bathurst/Sepang/Jerez/Assen added to the OSM generator after an
audit found their v1.9.23 splines generic and Sepang/Jerez/Assen
mirrored (counter-clockwise vs official clockwise). All eight
circuits are now OSM centrelines scaled to published length.
See docs/AUDIT.md for per-track verdicts and sources.
