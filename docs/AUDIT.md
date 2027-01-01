# Build audit vs checklist (v1.8)

Measured from the shipped meshes/data (headless) vs factory/official
figures. Severity: H = visible/gameplay, M = noticeable, L = minor.

## Bike dimensions

Body mesh bounds exclude wheels; overall length adds wheel radius at
both axles (wheelbase 1.44 m + 2 x 0.31 m tyre = 2.06 m).

| Item | Measured (Gen1/2/3/4) | Factory | Verdict |
|---|---|---|---|
| Overall length | ~2.06 m all gens | 2.075 m (Gen1/2), 2.090 m (Gen3/4) | -0.7% / -1.4% (L) |
| Wheelbase | 1.44 m all gens | 1.440 m (Gen1/2), 1.430 m (Gen3/4) | Gen3/4 +10 mm (L) |
| Width (mirrors) | 0.834 / 0.854 / 0.824 / 0.874 m | ~0.815-0.83 m | Gen4 +~45 mm (M) |
| Height (body) | 1.166 / 1.156 / 1.145 / 1.130 m | ~1.12-1.19 m by gen | in range |
| Wheel diameter | 0.620 m | 17in rim + tyre ~0.62 m | ok |
| Wheelbase/length | 0.70 | 0.69 | ok |
| Front weight bias | 47% / 47% / 47.5% / 47.5% (spec) | ~47-48% typical | ok |

Seat height is modelled in the sculpted seat profile (~0.82 m) but
not separately measured headless — flagged unverified below.

## Circuits

Centreline lengths from `tools/track/TrackPipeline.java` validation
(spline length vs published):

| Circuit | Modelled | Official | Error | Corners (modelled order) | Elevation change |
|---|---|---|---|---|---|
| Phillip Island | 4438 m | 4448 m | -0.22% | 12 named, correct order (Doohan, Southern Loop, Stoner, Honda, Siberia, Hayshed, Lukey Heights, MG...) | 26 m modelled |
| Mugello | 5235 m | 5245 m | -0.19% | 15 named, correct order (San Donato ... Bucine) | 41 m modelled |
| Silverstone | 5881 m | 5891 m | -0.17% | 15 named (Abbey ... Club); Hangar Straight has no named corner entry | 11 m modelled |
| Laguna Seca | 3592 m | 3602 m | -0.28% | 11 turns + Corkscrew 8/8A, correct order | 55 m modelled |

All lengths within 1%. Elevation is a modelled profile, not surveyed:
Phillip Island and Mugello undulation reads flatter than reality
(M), Laguna total is plausible with the Corkscrew drop compressed
into the profile (M).

Corner speeds from the racing-line grip profile (dry, mu 1.45):
slowest apexes ~55-75 km/h (MG, Andretti Hairpin, Vale), fast
sweepers 170-230 km/h (Arrabbiata, Stoner, Copse/Maggotts-Becketts).
Plausible for an MT-09 on slicks; MotoGP apex speeds run higher at
the fast end, so AI pace reads club-racer rather than GP (M,
gameplay feel, partly offset by difficulty setting).

## Per-generation part inventory (standing modelling rule)

Each generation is a separate bike. Generation-specific today:
tank/seat/tail lofts and shrouds, headlight shape + lens texture,
cluster housing + face texture, tail-light outline + lens texture,
indicators, exhaust silencer finish/routing, frame/swingarm/engine
finishes, fork outer colour by colourway, tank badge vs wordmark by
colourway, wheel spoke style (Gen1/2 chunky, Gen3/4 slim), front
fender length, number-plate support (Gen1 blade, Gen2+ swingarm arm).

Shared across generations — flagged, not assumed correct:

| Shared part | Justification |
|---|---|
| Gen2 mirror head shape on all gens | **User-approved** ("Make all the gens use this shape mirror") |
| Chassis/engine/chain/disc/calipers/radiator geometry (finishes vary) | Same CP3 platform family; exact castings unverified per year |
| Handlebar, grips, levers, switchgear, pegs | Unverified per year |
| Front fork internals, triple clamps | Unverified per year |
| Seat base shape under per-gen cover profile | Unverified per year |
| Rider model/outfits | Not bike parts |

LOD0/1/2 are tessellation/decimation of each generation's own mesh;
no part is substituted across generations at any LOD.

### Reference source and unverified parts

Justin directed: "Use the charts I already gave you as the reference"
— Gen1-4 left/right/front/rear chart, cluster/cockpit chart,
mirror/handlebar chart, tail-light/indicator chart. These are the
authoritative per-generation reference, cross-checked against factory
dimensions/specs. Chart artefacts (gold forks on every gen, wheel
colours, dimension labels) are not copied where they conflict with
factory data.

Parts not verifiable from the charts + factory sources, therefore
not remodelled blind: engine case cover sculpting per gen, radiator
shroud vent internals Gen3/4, seat stitching pattern, exhaust header
routing under the Gen3/4 underbody silencer, rear shock/linkage
detail, Gen4 acoustic grille mesh pattern, exact seat heights.
Handlebar/mirror and cluster/switchgear shapes are chart-verified;
Gen2 mirror shape on all generations remains user-approved shared.

## Fixes ordered by visual + gameplay impact

Fixed in v1.8: fictional sponsor brands (was real brands), marshal
posts, per-circuit lighting, LODs/atlas (performance), physics/grip/
AI feel. Deferred, in order:

1. (H, visual) Surveyed elevation profiles, esp. Phillip Island
   Lukey Heights drop and Mugello climb.
2. (H, gameplay) Fast-corner AI speed ceiling toward MotoGP pace on
   Hard difficulty.
3. (M, visual) Gen4 mirror width trim to factory width.
4. (M, visual) Gen3/4 wheelbase -10 mm (axle positions + chain run).
5. (M, visual) Silverstone Hangar Straight corner naming/signage.
6. (L) Overall length +15-30 mm via tail/plate overhang per gen.

## GenerationRegistry and per-generation briefs (v1.8)

`GenerationRegistry.java` is the single source of truth: per generation
(MT09_Gen1_2014, Gen2_2017, Gen3_2021, Gen4_2024) it lists headlight,
position lights, tank, tail, subframe, exhaust, wheels, forks, shock,
dash, engine capacity/bore-stroke, colours, frame, swingarm, brakes,
tyres, electronics and variants. BikeFactory tags every built mesh
with registry part IDs (`MeshData.partIds`, preserved through LOD2
decimation); factory colour names read from the registry; spec JSON
carries the same brief fields. Headless tests fail if any generation's
build (any LOD) contains another generation's part — Gen1↔Gen4
included — allowing only registry-marked shared parts.

Shared parts, user-approved only: Gen2 mirror shape on all
generations; Gen1→Gen2 847cc engine and frame (Gen2 brief: variant of
Gen1 with new front end, subframe trimmed 30mm, shorter tail).

Brief/chart conflicts: Gen1 brief said "analog-and-LCD dash"; charts
and factory show the offset LCD cluster. Resolved by Justin: chart
offset LCD stands. Justin also confirmed charts cover tank, exhaust,
panels and Gen3 cowl — modelled from charts, no extra photos needed.
Remaining unverifiable-from-charts items stay listed above.

Variants: SP (Gen3, Gen4) and Y-AMT (Gen4) are registered in the
registry + spec JSON and selectable in the menu (tap the bike name;
persisted). Deferred visual deltas: SP gold KYB forks/Ohlins shock/
Icon Performance livery and Y-AMT clutch-lever deletion are documented
here, not yet separate meshes — no part is modelled blind.

Visual diff tool: `ModelRender diff <out.png>` renders all four
generations side by side at the same side/front/rear angles and
lighting, labelled, factory blue colourways.

## v1.8.3 taillight height

Taillight outline heights scaled to exactly 2/3 of v1.8.2 on all
generations at Justin's direction (Gen1 first, then all):
Gen1 132->88mm, Gen2 116->77mm, Gen3 136->91mm, Gen4 108->72mm.
Housing (1.10x outline), bezel rim, smoked lens (0.97x outline)
and emitter/pipe clusters scale vertically by the same factor;
widths, depth and 0.94m centre height unchanged. Registry tail
entries record the new heights.

## v1.8.4 headlight front piece + taillight height again

Gen2/Gen3 clear headlight lens shell removed at Justin's direction
("flat piece in front of them"); lamp internals unchanged, bike
LOD0 triangle counts identical to v1.8.3. Gen1/Gen4 clear shell and
all smoked tail shells retained. Taillight heights scaled another
2/3: 4/9 of v1.8.2 — Gen1 59mm, Gen2 51mm, Gen3 60mm, Gen4 48mm
outline height; widths/depth/centre unchanged. Registry updated.

## v1.8.5 taillight width + headlight ring

Gen2/Gen3/Gen4 taillight widths scaled to exactly 2/3 of v1.8.4
at Justin's direction (outline Gen2 248->165mm, Gen3 224->149mm,
Gen4 256->171mm; housing/bezel/smoked lens/emitter cluster follow,
centred); Gen1 width 236mm, all heights (59/51/60/48mm), depth and
0.94m centre unchanged. Black rim ring tube in front of the
headlight internals removed on Gen2/Gen3/Gen4 only; Gen1 retains
it. Registry tail/headlight entries record the new dimensions.

## v1.8.6 headlights 2/3 size

All generations' headlight assemblies scaled to exactly 2/3 of
v1.8.5 at Justin's direction ("Make all the headlights 2/3 the
size"): housing outline Gen1 270x190->180x127mm, Gen2
430x240->287x160mm, Gen3 250x215->167x143mm, Gen4
400x222->267x148mm, with reflector bowls, projectors, emitters,
DRL/position/wing pipes, pods and Gen1/Gen4 clear lens shell
following uniformly (width/height/depth) about the centre
anchor; centre height and lens plane unchanged. Cowl cheeks,
brow, flyscreen, indicators, mirrors, dash and forks unchanged;
mount brackets re-aimed. Registry headlight entries record the
new dimensions. LOD0 triangle counts identical to v1.8.5.

## v1.8.7 Gen2 headlight cleanup

Gen2 brow DRL arches and six position-light circles (three per
side) removed at Justin's direction; twin projectors, housing,
winglets, indicators, cowl and other generations unchanged.
Gen2 LOD0 67,256->64,856 tris (LOD1 -1,272, LOD2 -56); Gen1/3/4
identical at all LODs. Registry Gen2 position-light entry
records the removal.
Flat brow panel above each headlight also scaled to 2/3 in all
axes about its centre at Justin's direction (Gen1
235x42x150->157x28x100mm, Gen2 300x28x120->200x19x80mm, Gen3
205x38x135->137x25x90mm, Gen4 315x40x140->210x27x93mm); dash,
mirrors, indicators, cowl cheeks and lamp assemblies unchanged.

## v1.8.8 Gen4 headlight rebuild

Gen4 headlight rebuilt from scratch from Justin's reference
screenshots (VTX 2025 MT-09 SP V4, visual reference only; original
geometry, factory colourways). Compact twin round projectors in a
156x68mm black rectangular housing at 0.952m, painted cowl cheeks
to a sharp centre nose, low DRL slashes angled up-outward, black
upper cowl with emblem/bolts, clear flyscreen, small curved lens
shell over the housing only. Cowl face 267x148mm (v1.8.6 2/3
outline) and brow panel 210x27x93mm (v1.8.7) retained. Custom
reference elements (orange paint, winglet, bar-end mirrors) not
modelled. Gen4 LOD 63,140/23,174/8,140 tris; Gen1-3 unchanged.
Registry Gen4 headlight/position-light entries updated.

## v1.9.26 fix-everything pass

- Gen1-3 sculpt detail added (generation-separate shrouds, frame
  spars, engine covers, muffler silhouettes). Blind side-view test:
  independent agent identified all four as Yamaha MT-09 with correct
  generations (Gen3/Gen4 tentative, 55-60% confidence).
- Ask-photo items NOT modelled blind: engine-case internals,
  radiator vent internals, seat stitching, header routing, switchgear
  legends. Need exact-model-year photos from Justin.
- Elevation: Assen/Jerez/Sepang centreline elevation rescaled to
  declared published ranges (8/24/18 m); Bathurst 174.9 m. Still
  modelled, not surveyed.
- Multiplayer: real-time online racing needs a server, accounts,
  matchmaking and anti-cheat — not feasible offline and NOT faked.
  Async ghost share/import + local/simulated ladders are the honest
  substitute already shipped.
- Graphics: denser foliage/hedgerows, existing baked contact-shadow
  lightmap-style grounding retained; true baked lightmaps deferred
  (dynamic weather/time would fight them).

## Track shape audit (v1.9.41, 2027-01-01)

Justin asked for track map shapes checked against official maps.
Method: signed-area direction on a north-up map (+x east, +z south;
positive shoelace = clockwise), bounding-box proportions, corner
sequence/direction, start/finish position, length vs published.

| Circuit | Official | Before | Verdict / fix |
|---|---|---|---|
| Phillip Island | 4.448 km, CCW, 7L/5R (MotoGP) | OSM centreline | OK, unchanged |
| Mugello | 5.245 km, CW, 9R/6L (MotoGP) | OSM centreline | OK, unchanged |
| Silverstone | 5.891 km, CW, 18 turns | OSM centreline | OK, unchanged |
| Laguna Seca | 3.602 km, CCW, 11 turns | OSM centreline | OK, unchanged |
| Bathurst | 6.213 km, anti-clockwise, 23 turns | generic spline, labelled clockwise, near-square bbox | REBUILT from OSM named road segments (Pit/Mountain/Conrod Straights, Cutting, Esses, Chase...); tall N-S loop 1341x2169 m, CCW |
| Sepang | 5.543 km, clockwise, 15 turns, twin straights + T15 hairpin | generic spline running counter-clockwise (mirrored) | REBUILT from OSM raceway ways; CW, 1161x947 m, twin straights present |
| Jerez | 4.423 km (motorcycle), clockwise, 13 turns 8R/5L (MotoGP) | generic spline running counter-clockwise (mirrored) | REBUILT from OSM raceway ways (motorcycle layout, no Senna chicane); CW |
| Assen | 4.542 km, clockwise, 18 corners 12R/6L (MotoGP) | generic spline running counter-clockwise (mirrored) | REBUILT from OSM TT Circuit way 359172905; CW |

OSM raw chain lengths vs published: Bathurst 6190.8/6213 (-0.36%),
Sepang 5541.7/5543, Jerez 4425.5/4423, Assen 4556.2/4542 (+0.31%);
uniform scale to published length, shapes undistorted. Elevation
remains a modelled profile. Corner anchors are named-segment /
published-distance approximations (+-100 m). Pit sides corrected:
Sepang left, Assen right. Fallback silhouettes in TrackData updated
to downsampled real shapes. Fictional sponsor signage retained.

Sources: MotoGP circuit specs (Phillip Island
https://resources.motogp.com/files/results/2024/AUS/CircuitInformation.pdf,
Mugello https://resources.motogp.com/files/results/2026/ITA/CircuitInformation.pdf,
Jerez https://www.motogp.com/en/calendar/2027/event/espana/a86a970e-bcb1-4f61-a401-6a1d440537a3,
Assen https://www.motogp.com/en/calendar/2026/event/netherlands/47c25c37-d307-4d45-b1ed-b1cb5e811975?tab=overview);
Silverstone https://gridpedia.org/circuits/silverstone/ ;
Laguna Seca https://racetrackwiki.com/tracks/weathertech-raceway-laguna-seca/ ;
Bathurst http://contourmaps.app/circuits/mount-panorama ;
Sepang https://en.wikipedia.org/wiki/Petronas_Sepang_International_Circuit .
Geometry: OpenStreetMap contributors, ODbL 1.0.
Proof (offline): your_files/MT09-v1.9.41-track-shapes-offline.png
