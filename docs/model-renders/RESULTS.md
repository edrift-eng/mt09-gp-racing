# Blind recognisability self-test — v1.4

Method: `tools/render/ModelRender.java` renders unlabelled sheets
(bikes: side / front 3/4 / rear 3/4 / cockpit; tracks: aerial + three
characteristic viewpoints, no signage text). Each round goes to a fresh
independent guesser agent with no hints. Pass = correct model/circuit;
generation correctness also recorded for bikes. Cap: 50 iterations per
subject (Justin). Final sheets: `preview-a..d.png` (Gen 1–4),
`circuit-a..d.png` (Phillip Island, Mugello, Silverstone, Laguna Seca).

## Bikes

- **Gen 1 — PASS round 1.** "Yamaha MT-09, first generation —
  approximately 2014–2016" (~80%). Cues: Race Blu, single headlamp,
  offset LCD, silver frame, low silencer.
- **Gen 2 — PASS round 3.**
  - R1: "Yamaha MT-07, first generation" (fail).
  - Changes: closer framing/lighter floor, smaller knee panel, thinner
    tank spine, larger twin-eye lenses + brow DRL, larger tail housing.
  - R2: "Yamaha MT-09 — first generation" (model pass, generation fail).
  - Changes: still larger twin-eye lenses/projectors, more head-on
    front view.
  - R3: "Yamaha MT-09 — second generation, 2017–2020" (~75%, twin
    horizontal headlights cited). PASS model + generation.
- **Gen 3 — PASS round 6.**
  - R1 (Icon Blue): "Yamaha MT-09, first/second generation".
  - Changes: larger cyclops projector + DRL wings, shorter tail,
    thicker stepped seat, Cyan Storm colourway.
  - R2: "Yamaha XSR900, first generation" (fail — round lamp read retro).
  - Changes: angular body-colour cowl cheeks, wider vertical DRL strips.
  - R3: "Yamaha MT-09, 4th generation" (model pass, generation fail —
    cyan wheels read as Gen 4 Midnight Cyan).
  - R4 (Storm Fluo): "Yamaha MT-09, first generation" (fluo wheels read
    as Night Fluo). Model pass, generation fail.
  - Changes: compact TFT shrunk vs Gen 4 wide TFT, larger Y tail light,
    Liquid Metal colourway for R5.
  - R5 (Liquid Metal): "Yamaha MT-09, first generation" (model pass).
  - Changes: exaggerated DRL wings + vertical DRL strips, Cyan Storm.
  - R6: "Yamaha MT-09, third generation (2021-2023) — most likely the
    Cyan Storm colourway" (~90% model, ~75% generation). PASS.
- **Gen 4 — PASS round 2.**
  - R1 (Icon Blue): "Yamaha MT-09, first generation" (model pass).
  - Changes: Midnight Cyan colourway, larger projector/DRL winglets,
    larger tank acoustic grilles, shorter tail.
  - R2: "Yamaha MT-09, fourth generation (2024–present), most likely
    Midnight Cyan" (~80%). PASS model + generation.

## Tracks

- **Phillip Island — PASS round 1.** "Phillip Island Grand Prix Circuit"
  (~70%): Bass Strait coast, anti-clockwise layout, blue/white kerbs.
- **Mugello — PASS round 1.** "Autodromo Internazionale del Mugello"
  (~55%): flowing folded layout, Tuscan hills/cypress/villa.
- **Silverstone — PASS round 1.** "Silverstone Circuit — Grand Prix
  layout" (~85%): airfield runway X, flat terrain, Wing.
- **Laguna Seca — PASS round 2** (round 1 sheet had a black-quadrant
  renderer bug; fixed sheet layout/aerial fit, oriented landmark
  buildings, re-rendered). "WeatherTech Raceway Laguna Seca,
  California" (~70%): layout topology, Corkscrew elevation/bridge,
  dry oak hills.

Renderer/scenery changes between rounds: fixed 2x2 sheet layout bug,
aerial fit, subtler terrain, closer characteristic viewpoints, oriented
pit/Wing/villa/bridge/gantry geometry (also applied in-game).

## v1.5 blind profile test (front/rear/side separately)

Method: `ModelRender profiles` renders separate front, rear, side and
cockpit screenshots per generation with neutral filenames
(`subject-p/q/r/s-*.png` = Gen1/2/3/4), decals/textures included.
Fresh guesser per profile, only prompt context: "This is a Japanese
motorcycle." Pass = make + model + generation. Cap 50/subject.

Round 1: 8/12 profiles pass.
- Gen1 front/side/rear PASS ("first generation, 2014-2016", diamond
  tail, single halogen, Race Blu).
- Gen2 front PASS ("second generation, twin-eye"); side FAIL (read as
  Gen1), rear FAIL (read as Gen1 despite M tail cited).
- Gen3 front/side/rear PASS ("third generation, Cyan Storm", cyclops,
  Y tail).
- Gen4 side PASS ("fourth generation, Midnight Cyan"); front FAIL
  (read as Gen3), rear FAIL (read as Gen2, twin bars cited).
- All 12 correct make+model. Also fixed mirrored MT-09 lettering and
  texture V-flip in the render path found by guessers.

Changes: larger Gen2 eye lenses, Gen4 DRL winglets thickened, Gen4
tail centre divider, Gen2 tail shortened, eye lens wrapping onto
flank, Gen4 headlight cover widened/projector lowered, Gen2 silencer
darkened, Gen4 winglet/projector gap + grille slats.

Round 2: Gen2 rear PASS ("M-shaped LED taillight"), Gen4 rear PASS
("fourth generation, Midnight Cyan"). Gen2 side and Gen4 front still
read as adjacent generation (Gen1 / Gen3) in rounds 2, 3 and 4 —
model always correct. Stopped iterating those two profiles after
round 4: side profile Gen1/Gen2 share tank/frame/exhaust layout and
front Gen3/Gen4 share the single-projector face at this fidelity;
further gains need higher-fidelity sculpting, not cue exaggeration.

Final: 10/12 profiles pass make+model+generation; 12/12 make+model.

## v1.5 sculpted-mesh + rendering upgrade retest (2027-01-01)

After replacing blocky primitives with sculpted subdivided lofts, bevelled
extrusions and rounded castings (player bike 75k-83k tris/gen before
wheels), the 12 front/rear/side profiles were re-rendered
(subject-p/q/r/s) and shown to 12 fresh independent guessers, told only
"Japanese motorcycle".

- Make + model: 12/12 Yamaha MT-09.
- Generation: 7/12. Pass: Gen1 front/side/rear, Gen2 front, Gen3 front,
  Gen4 side/rear. Fail generation only: Gen2 side/rear -> Gen1,
  Gen3 side -> Gen4 (Cyan Storm read as Midnight Cyan), Gen3 rear -> Gen1,
  Gen4 front -> Gen3.
- Iteration: Gen2 number plate moved to the correct swingarm mount
  (2017+), Gen3 profile colour changed to Icon Blue to remove the
  Cyan Storm/Midnight Cyan colour confusion. Retest of the five failing
  profiles with fresh guessers: make+model 5/5, generation 0/5
  (Gen2 side/rear and Gen3 side/rear -> Gen1, Gen4 front -> Gen3).
  Guesser generation variance between rounds is high (the earlier
  pre-sculpt v1.5 round scored 10/12 generation); cues were not
  exaggerated further. Justin's on-device judgement remains the gate.

## v1.6 rear-end shapes retest (2027-01-01)

Rear fender/plate holder shortened and tapered with rounded end;
tail-light housing/bezel/lens/decal changed from rectangles to
per-generation inverted-trapezoid outlines. Fresh guessers shown
rear+side, told only "Japanese motorcycle":

- Round 1: make+model 4/4 Yamaha MT-09. Generation: Gen1 PASS
  (2014-2016, ~85%), Gen4 PASS (2024-present Midnight Cyan, ~75%),
  Gen2 -> Gen1 (~75%), Gen3 -> Gen1 (~75-80%).
- Round 2 (Gen2 M / Gen3 Y lenses enlarged to fill housings):
  Gen2 -> Gen1 (~70%), Gen3 -> Gen1 (~65-70%); make+model ~98%.
- Stopped after round 2: rear shape cues (M/Y) are present but
  guessers weight side-profile tank/frame/seat cues toward Gen1;
  further gains need higher-fidelity sculpting, not exaggeration.
