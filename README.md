# MT-09 GP Racing — Native Android

A ground-up native Android motorcycle racing game built for Justin Wong.
No WebView, no game-engine export: a custom Java + OpenGL ES 3 engine,
native sensor steering, fully synthesised CP3 engine audio, and a packaged
Eurobeat soundtrack rendered offline as audio files.

## Circuits

- **Phillip Island** (Australia) — OSM-derived centreline/elevation/coastline,
  Gardner Straight, Doohan, Southern Loop, Stoner Corner, Honda, Siberia,
  Hayshed, Lukey Heights, MG; Bass Strait and cliffs to the south.
- **Mugello** (Italy) — Tuscan hills and cypress trees.
- **Silverstone** (United Kingdom) — flat airfield, grandstands, the Wing.
- **Laguna Seca** (USA) — Californian hills, oaks, the Corkscrew.

3 laps against 5 CPU rivals. Randomised sunny/cloudy/rain weather; rain
reduces grip, lengthens braking, and adds wet-road sheen, puddles and spray.

## Bikes

Yamaha MT-09 Gen 1–4 (2014–2026) with selectable factory colours and
generation-accurate styling: headlights, tail lights, indicators, mirrors,
frame, exhaust and instrument cluster shape per generation. The HUD speedo /
RPM bar is styled as the selected generation's cluster.

**Gen 4 (v1.9.0): 2025 Yamaha MT-09 SP V4 by VTX, CC BY-NC-SA**
(https://sketchfab.com/3d-models/2025-yamaha-mt-09-sp-v4-cb5878baf5974167806eb8524d57f0b0),
supplied by Justin as a downloaded GLB and integrated as the Gen4 player
bike, menu showcase and Gen4 rivals (LOD by distance). Modifications:
decimated 371,550 kept source triangles to ~60k/24k/8k LODs, single
2048 texture atlas, recoloured to factory Gen4 colourways (SP gold forks
on the SP variant), re-segmented by the source rig joints for steering /
fork dive / swingarm / wheel animation, animated cluster face overlaid.
Lazy-loaded only when a Gen4 bike is drawn; any load failure falls back
to the procedural Gen4 (v1.8.8) with a visible diagnostic. Licence
implications: CC BY-NC-SA — attribution required, **non-commercial use
only**, and derivatives of the model must be shared under the same
licence (share-alike). The MakerWorld Gen 2 model was used as visual
reference only — its Standard Digital File License prohibits distributing
derivatives, so no geometry was taken from it.

## Controls (same as the web game)

- **Gyro tilt-to-lean steering** using native Android gravity/accelerometer
  sensors, auto-calibrated on the grid (hold phone level at the countdown).
  Invert option in the pause menu.
- **Drag screen** left/right to lean (fallback), drag up/down to shift gears.
- **Throttle + brake buttons** bottom-right (throttle-grip / brake-pedal icons).
- **Shift + / − buttons** bottom-left.
- Auto-shift up after 500 ms sustained redline (≥10,900 rpm); auto-shift down
  after 500 ms lugging (≤3,500 rpm). Manual shift resets the timer.
- Stopped in 1st gear, hold brake to **reverse** at walking pace while the
  rider paddles backwards with their legs (gear shows R).
- **CAM button** cycles cockpit / third-person near / third-person far.
  Live animated mirror reflections in cockpit view only.
- Keyboard/gamepad: WASD/arrows, Q/E shift, C camera.

## Presentation

- Animated splash screen and original Eurobeat soundtrack (packaged audio files).
- Pre-race cinematic: camera pans around the grid/riders, then sweeps in to
  the player's bike before the countdown (tap to skip).
- PBR-approximate lighting, clearcoat paint, sky/sun/clouds, fog, procedural
  asphalt/grass/gravel detail, wet sheen and puddles, headlight beam, brake
  light glow, rain and spray particles, grandstands with crowds, debris
  fencing, kerbs, gravel traps, corner-name boards and sponsor signage using
  real brand/track names in logo-style typography (no logo artwork copied).
- Adaptive quality degrades effects (mirrors/particles) before resolution to
  protect frame rate and sharpness.

## Audio

Engine audio is synthesised in code: CP3 triple engine with uneven firing
pulses, exhaust/induction/mechanical layers, overrun burble and crackle,
quickshifter cut, rev-limiter stutter, wind, rain, kerb rumble, rival
pass-by, crash thud and splash sting. The Eurobeat soundtrack is four
finished audio files rendered offline and packaged as OGG assets
(v1.9.13), streamed with crossfade rotation in the menu and in-race,
ducked under the engine/pops.

## Building

Requirements: JDK 17 and the Android SDK (platform 35, build-tools 35.x).
Point the script at them and run:

```sh
export JAVA_HOME=/path/to/jdk-17
export ANDROID_SDK_ROOT=/path/to/android-sdk
./build-apk.sh
```

This compiles with `javac`, dexes with `d8`, packages with `aapt2`,
zipaligns and debug-signs the APK to `build/outputs/MT09-GP-Racing-v1.4.apk`.
The debug keystore is generated on first build (`debug.keystore`, not
committed). The APK is debug-signed for sideloading — install with
`adb install -r MT09-GP-Racing-v1.4.apk` or by tapping the file on the phone
(allow installs from your file manager/browser when prompted).

Package: `com.edrift.mt09gp` · minSdk 26 · targetSdk 35 · landscape ·
OpenGL ES 3.0.

Engine choice: a custom native Java/OpenGL ES 3 engine was chosen over
Godot/Unity export because it ships a small, fast APK from a constrained
build environment with direct sensor/audio/GPU control and no engine
runtime overhead — prioritising smooth performance on the Pixel 9 Pro Fold.
Graphics are stylised-realistic rather than photoreal; the limiting factor
is procedural modelling, not the renderer.

## Credits & licences

- Phillip Island and other circuit layouts/elevation derived from
  OpenStreetMap data. © OpenStreetMap contributors, ODbL 1.0.
  Phillip Island reference: Mini Skyline
  (https://miniskyline.com/racetracks/phillip-island-grand-prix-circuit).
- 2025 Yamaha MT-09 SP V4 by VTX, CC BY-NC-SA — Gen4 model, modified
  (decimation/recolour/re-rig); see Bikes above. Non-commercial,
  share-alike.
- Gen 2 MakerWorld model by X | REV Designer — visual reference only.
- Yamaha and MT-09 are trademarks of Yamaha Motor Co. Unofficial,
  non-commercial fan game. Sponsor names appear as plain-text signage only.
  The MT emblem/MT-09 logo on the splash screen and launcher icon was
  supplied by Justin; only background keying/trim/scale and a black-to-white
  colourway for the dark icon background were applied
  (`tools/branding/make_logo_assets.py`).

## v1.1 (versionCode 2)

Fixes from Justin's on-device v1 test on a Pixel 9 Pro Fold:

- **Lean/steering sign flipped.** Gyro tilt, drag, keyboard, visual roll,
  heading and camera roll audited as one chain: tilt/drag/key left leans
  and steers left. Headless sign tests in `tools/test/HeadlessTest.java`
  assert input sign -> lean sign -> heading sign for gyro and drag.
- **Cockpit view fixed.** Camera at rider eye height looking over
  bars/cluster/tank; player torso/head/helmet hidden in cockpit only
  (arms/gloves/legs remain); wider FOV, closer near plane; live mirror
  quads aligned to each generation's mirror heads. Third-person and the
  pre-race cinematic still show the full rider.
- **Original per-generation models rebuilt** from Justin's reference
  charts (Gen1-4 views, clusters, mirrors, tail lights) cross-checked
  against public multi-angle references and factory dimensions
  (Gen1/2: 2075mm, 1440mm wheelbase, 847cc; Gen3/4: ~2090mm, 1430mm,
  889cc). No licensed geometry used: Sketchfab VTX Gen4 (CC BY-NC-SA)
  not downloaded, MakerWorld Gen2 reference only.
  - Gen 1: tall rounded tank, silver twin-spar, single headlight +
    flyscreen, asymmetric offset light LCD, diamond LED tail dots, oval
    indicators, silver low silencer. Colours:
    Deep Armour (very dark purple metallic, gold fork legs, black wheels,
    white pinstripe), Blazing Orange (gold forks), Matt Grey (light grey
    forks), Race Blu (dark grey-blue tank, blue wheels/forks), Night
    Fluo, Competition White.
  - Gen 2: sharper knee scallops, twin-eye LED headlights with position
    LEDs, wide LCD, M tail light-pipe, front indicators beside the
    radiator, darker flat-faced silencer, swept mirrors.
  - Gen 3: compact muscular tank, single cyclops projector with vertical
    DRL strips, compact 3.5in TFT, Y tail light, LED blade indicators,
    two-part seat, symmetrical underbody silencer with dual outlets,
    slim SpinForged-style spokes.
  - Gen 4: forward muscular tank with acoustic amplifier grilles on top
    of the tank, single projector in an angular cover flanked by DRL
    winglets (not twin projectors), wide 5in TFT, smoked twin-tier tail
    bars, two-part seat, dual-outlet underbody silencer.
- **Size spent on detail** (Justin: APK size is not a priority): higher
  mesh segment counts (player bike ~26-32k tris), richer cluster faces
  (telltales, RPM segments), Gen1 light-LCD HUD cluster. Still
  procedural/stylised-realistic, not photoreal; no textures/samples.

### CP3 sound model (our own synthesis, no sampled clips)

Informed by publicly available stock MT-09/CP3 clips and reviews used as
reference listening only — nothing sampled or redistributed. Model:
uneven CP3 firing pulses (120-degree crank, 3 pulses/rev) through a
resonant exhaust filter, firing-order harmonics, induction roar,
mechanical whine, overrun burble/crackle on closed throttle,
quickshifter ignition cut (~65 ms + return pop), rev-limiter stutter
above ~11,200 rpm, plus wind/rain/kerb/rival layers. Per-generation
voicing: Gen1 raw/loud with most crackle, Gen2 slightly muted, Gen3
deeper underbody dual-outlet, Gen4 refined with strongest induction
roar (tank acoustic grilles). Inputs: rpm, throttle/load, gear, speed.
Final judgement is on-device listening.

### Track scenery references

Venue detail modelled by us from publicly available track photos and
OpenStreetMap layouts (photos reference only, none embedded):
Phillip Island pit building/race-control tower/gantry, Gardner Straight,
named corners (Doohan, Southern Loop, Stoner, Honda, Siberia, Hayshed,
Lukey Heights, MG), Bass Strait/cliffs, grass banks, debris fencing;
Mugello Tuscan hills, cypress rows, villa above the pits; Silverstone
Wing pit complex with swept roof on flat airfield; Laguna Seca
Corkscrew elevation, oak hills, pedestrian bridge. Physics stays
deliberately simple/generic; personalisation effort goes to bikes,
tracks, scenery and sound.

## v1.2 (versionCode 3)

- **Dark Side of Japan branding** on the animated startup splash (dark
  gradient, rising-sun disc, red slash, letter-spaced lockup sweeping in
  under the MT-09 GP RACING title) and across the menus: main-menu header
  and bike-orbit backdrop panel, pause, finish, credits and pre-race
  cinematic. The words are rendered as original typography/graphic
  treatment in code; no Yamaha campaign artwork or logo assets copied.
  Unofficial non-commercial fan game (see Credits & licences).
- Everything from v1.1 preserved: corrected lean/steering signs, cockpit
  view without rider blockage, original per-generation models including
  Gen 1 Deep Armour, CP3 sound model, track landmarks, no Android
  permissions.

## v1.3 (versionCode 4)

- **Rotating menu bike showcase.** Selecting a generation/colour in the
  menu now shows that generation's actual 3D model (original per-gen
  models, selected factory colour applied live, including Gen 1 Deep
  Armour) on a lit studio turntable in the right-hand menu area: full
  bike, no rider, wheels straight, smooth auto-rotation, drag to orbit
  with auto-rotate resuming after a delay. Selection changes swap the
  model/colour instantly; Dark Side of Japan branding and selection
  controls stay clear of the bike. This replaces the old distant
  grid-orbit menu backdrop.
- **Supplied MT logo on splash + launcher icon.** Justin's MT emblem /
  MT-09 wordmark logo (black on white) is featured on the animated splash
  on a deliberate light badge with red ring, integrated with the Dark
  Side of Japan lockup and menu music. The white background is keyed to
  transparent and trimmed in the asset. Launcher icon is a proper
  adaptive icon (white logo foreground centred in the safe zone on a dark
  background) plus legacy mipmap densities with red ring accent.
- **Shaped cockpit mirror reflections.** Live first-person mirror
  reflections are no longer a generic rectangle: the reflection surface
  is geometry triangulated from each generation's actual mirror-glass
  outline (Gen 1 tall pentagonal, Gen 2 sharper/swept, Gen 3 compact
  sculpted, Gen 4 low/wide), sitting inside the housing/bezel at 0.82
  head scale, UV-mapped across the outline with correct mirror flip and
  upright orientation, both mirrors. Third-person mirrors remain plain
  shaped glass. Mirror render cadence/budget unchanged.
- Headless tests extended: showcase gen/colour selection mapping (all
  generations/colours distinct, Deep Armour included), turntable
  auto-rotate/drag-pause/resume, and mirror glass outline vertex
  counts/bounds/mirroring/inside-housing scale per generation.
- Everything from v1.2 preserved: corrected lean signs, cockpit view,
  CP3 sound, splash/menu music, track landmarks, no Android permissions.


## v1.4 (versionCode 5)

- **Selectable riders.** Eight original MotoGP-inspired outfits
  (Midnight GP #9, Crimson Apex #27, Solar Factory #41, Emerald GP #63,
  Violet Storm #77, Arctic Racer #12, Carbon Orange #88, Rose GP #35),
  each with distinct suit panels/patterns, helmet graphics, visor tint,
  gloves, boots, knee sliders and number-style hump plate. No real
  rider/team sponsor logos or likenesses. Selection in the menu updates
  the rotating showcase bike+rider instantly, persists via
  SharedPreferences (no permissions), applies in third-person/cinematic/
  reverse-paddle views, and cockpit arms/gloves match the suit. The five
  CPU rivals wear five other outfits, so the grid reads as a MotoGP field.
- **Bike realism pass.** Higher segment counts (player bike roughly
  55-64k tris before wheels; rivals LOD, high detail only within 38 m),
  panel gaps/edge highlights, decals-style slashes, frame weld beads and
  pivot plates, engine-case ribs/fasteners, fork seals, caliper pistons,
  disc slots/holes, grip ribs, switchgear buttons, lever adjusters,
  radiator mesh/hose clamps, exhaust weld rings/springs, triple-clamp
  bolts, headlight reflector facets, seat stitching, tyre shoulder sipes
  and sidewall markings. Vehicle surface shader adds paint flake/
  clearcoat, brushed/cast metal, black-plastic grain and rubber/seat
  roughness procedurally (no copied textures). Still procedural and
  stylised-realistic, not photoreal.
- **Recognisability self-test.** `tools/render/ModelRender.java` renders
  unlabelled multi-angle sheets of each bike generation and circuit
  (signage text omitted for tracks) into `docs/model-renders/`. Fresh
  independent guesser agents identify each subject without hints;
  failures drive model/scenery iterations, capped at 50 iterations per
  subject. Results are recorded in `docs/model-renders/RESULTS.md`.
- Pit/landmark buildings (pit complex, Silverstone Wing, Mugello villa,
  Laguna bridge, start gantry) are now oriented along the track tangent
  instead of axis-aligned.
- Everything from v1.3 preserved: corrected lean signs, cockpit view,
  shaped mirror reflections, rotating showcase, Deep Armour, CP3 sound,
  Dark Side of Japan branding, MT logo splash/icon, no permissions.

## v1.5 (versionCode 6)

- **Bike recognisability rework.** Headlights, dash clusters and rear
  ends rebuilt per generation from Justin's reference charts: Gen1
  single angular halogen + flyscreen, asymmetric offset LCD, diamond
  tail; Gen2 twin-eye LED with angry brow DRLs, wide LCD, M tail;
  Gen3 cyclops projector + vertical DRL strips, compact 3.5in TFT,
  Y tail; Gen4 single projector + DRL winglets, wide 5in TFT,
  twin-tier smoked tail. Mirrors scaled down, front mudguard shortened.
- **Painted texture assets** (`app/src/main/assets/textures/`, original
  artwork by us via `tools/textures/make_textures.py`, ~250 KB total):
  cluster faces per generation (512x288), headlight lens/reflector/DRL
  per generation (512x512), tail-light lens internals per generation
  (512x320), YAMAHA wordmark + MT-09 side graphic (light/dark),
  seat grain and foliage. UV-mapped decal quads overlay the geometry
  in-game and in the blind-test renderer.
- **Tank branding per generation/colourway.** Survey of factory studio
  photos: most colourways carry the tuning-fork roundel centred on the
  tank flank; light/graphics colourways (Competition White, Ice/Night/
  Storm Fluo, Ice Storm) carry the YAMAHA wordmark along the tank
  cover. Gen1/Gen2 also get small YAMAHA shroud lettering, Gen3/Gen4
  the MT-09 side graphic. The roundel texture is Justin's supplied
  chrome tuning-fork roundel photo, white background keyed to
  transparent circular alpha, both flanks at tank position. Unofficial
  fan game; Yamaha/MT-09 trademarks belong to Yamaha.
- **Blind profile test v2.** Separate front/rear/side/cockpit
  screenshots per generation (`docs/model-renders/subject-*-*.png`),
  fresh guessers told only "Japanese motorcycle", must name make,
  model and generation per profile. Record in
  `docs/model-renders/RESULTS.md`; cap 50 iterations/subject.
- **Floating trees fixed.** Ground beside the circuit is now a rolling
  terrain ribbon from a single `TerrainProfile` height function;
  trees, hedgerows, grandstands, pits and signs all plant on it
  (v1.4 trees used track elevation over a flat plane and floated).
- **Tree variability.** Venue species mixes (Phillip Island coastal
  ti-tree/pine, Mugello cypress + umbrella pine, Silverstone English
  oak/hedgerow, Laguna California oak), randomised height, canopy
  blobs/layers, trunk, lean and colour per tree.
- **Sponsor signage.** 24 MotoGP-style sponsor boards (Michelin,
  Motul, Tissot, DHL, Liqui Moly, Alpinestars, Shoei, Akrapovic,
  Brembo, NGK, DID, Repsol, Shell, Oakley, Lenovo, Qatar Airways,
  Estrella Galicia, Pertamina, Idemitsu, Singha, Monster Energy,
  BMW M, Yamaha, MT-09) in our own logo-style typography, four layout
  styles, varied sizes, start gantry banner, pit fascia signage,
  corner-name boards retained.
- **Tyres.** Knobbly tread removed: dry = slicks with subtle wear
  sheen bands; rain = recessed wet-weather grooves/sipes, swapped by
  weather state for player and rivals; menu showcase stays dry slick.
- Everything from v1.4 preserved: riders, shaped mirror reflections,
  lean signs, cockpit, showcase, Dark Side of Japan + MT logo
  splash/icon, CP3 sound, performance approach, no permissions.

### v1.5 rendering upgrade (same versionCode 6 / 1.5)

- Sculpted meshes: subdivided Catmull-Rom lofts (tank/seat/tail/
  silencer/belly/shrouds), bevelled extrusions (frame spars, swingarm,
  headlight cowls, mirrors, cluster), rounded superellipsoid castings
  (engine, calipers, clamps), curved Gen1 angular shield headlight +
  flyscreen, sculpted 14L tank side air scoops, underbelly collector,
  upside-down forks with colourway-correct outer tubes (gold Deep
  Armour/Blazing Orange) over chrome stanchions, drilled/slotted discs
  with bobbins/carriers, caliper pistons/pads/hoses, alternating-link
  chain + toothed sprockets, dense radiator fin stack + fan.
  Player tris/gen before wheels: Gen1 82,488 / Gen2 83,138 /
  Gen3 75,172 / Gen4 75,436; rival LOD ~19-20k, high-detail range 24 m.
- Matte rider suit (no specular/env/clearcoat), glossy helmet + visor.
- Decel pops on throttle lift-off (DecelPopModel): irregular pop train
  scaled by rpm/abruptness, Gen1 most aggressive, cancels on reopen,
  none at steady throttle/idle; layered over overrun burble.
- Post pipeline (MRT scene + emissive/mask target, quarter-res bloom):
  ACES tone mapping with per-weather exposure (HUD is a separate view,
  not tone-mapped), capped bloom (hard 0.55 cap) on emissives only
  (headlight/DRL, tail/brake, indicators, dash), depth AO + baked/
  cavity AO, soft gradient contact shadows under bikes/trees/stands/
  pits, distant depth-of-field, per-object scenery motion blur
  (player bike/rider/cluster/mirrors/HUD sharp), wet-road SSR-lite
  masked by road reflectivity, depth/height haze with sun inscatter.
  Quality tiers degrade bloom/AO/blur/DOF/SSR/PBR before resolution;
  direct-render fallback if the MRT framebuffer is incomplete.
- PBR materials via authored atlas `textures/pbr_atlas.png` (256x256,
  116 KB; paint flake / brushed metal / exhaust heat tint / tyre grain
  quadrants, `tools/textures/make_pbr_atlas.py`): clearcoat metallic
  paint with panel-gap roughness variation, brushed aluminium/titanium
  exhaust with straw-blue-purple heat tinting, anisotropic fork/disc/
  guardrail highlights, tyre sidewall micro-grain, cast alloy/frame/
  black plastic/seat/chain roughness. Rim lighting from the low sun.
- Road shader: procedural asphalt aggregate/patching/seams/racing-line
  rubbering, bump/normal perturbation, damp-patch roughness variation
  by weather wetness, puddle sheen + SSR, static skid arcs in braking
  zones + dynamic fading player skid marks, tyre marbles offline,
  weathered kerbing (chipped paint, rubber scuffs, dirt edges),
  galvanised guardrail with posts/bolts/scuffs/wet sheen.
- Late-afternoon hero lighting: low warm sun, long soft shadows,
  warm/cool sky; cloudy softer, rain overcast wet. Populated
  grandstands with crowd bob + DOF. Speed-reactive FOV (+7 deg
  third-person / +4 deg cockpit, eased). Rider IK: hang-off, torso
  roll, knee-out, arm reach, head-look to apex + counter-roll
  (RenderFxModel, vertex deformation; cockpit torso/helmet hidden).
- Physics, controls and rider/bike positions unchanged.
- Blind profile retest after sculpting: make+model 12/12, generation
  7/12; after Gen2 swingarm plate + Gen3 Icon Blue profile colour,
  retest of failing profiles 0/5 generation (see RESULTS.md).
  Honest limit: still stylised-realistic procedural graphics, not
  photoreal; GLSL not validated on-device yet — Fold test needed for
  pipeline compile, fps, bloom cap and colour accuracy.
## v1.5.1 (versionCode 7) — launch crash fix

- Justin's Fold: v1.5 splash showed, then the app crashed as the
  menu/scene and the new MRT/ACES/bloom pipeline initialised. The
  pipeline had never run on-device; shader compile/link failures
  threw `RuntimeException` on the GL thread, so a single
  driver-rejected shader was fatal.
- Shader compile/link now never throws: failures log the driver
  message, scene programs fall back to trivial emergency shaders,
  post programs failing disables the MRT pipeline (direct
  rendering), and any fallback shows a diagnostic banner on screen
  for screenshot reporting.
- `onSurfaceCreated`/`onSurfaceChanged`/`onDrawFrame` are guarded:
  frame errors drop post + quality first, then stop geometry rather
  than crash. World build, texture decode, sign/board textures and
  mesh upload are individually guarded; both bloom targets and GL
  errors are checked before enabling post.
- GLSL hardening: renamed `patch`/`line` identifiers, atlas sampling
  via `textureLod` (no implicit derivatives in divergent branches),
  explicit ternary parentheses, stale vertex attrib arrays disabled
  for sky/post draws.
- All v1.5 features retained when the driver accepts them; physics,
  controls and positions unchanged. Still needs Fold verification.

## v1.6 (versionCode 8) — rear-end shapes

- Rear fender/plate holder shorter, tapered and rounded at the end:
  inverted-trapezoid plate/backing/fender flap with rounded corners,
  trapezoidal reflector, Gen1 tapered support blade, Gen2+ swingarm
  arm retained; rear hugger shortened (-38..24 deg) and width-tapered
  to a rounded rear tip; rear indicators tucked to each tail tip.
- Tail lights less rectangular: housing, bezel, lens geometry and the
  textured lens decal all follow a per-generation inverted-trapezoid
  outline (wide top, narrower bottom, rounded corners) — Gen1 tall
  diamond housing, Gen2 wide M, Gen3 compact deep Y, Gen4 widest/
  shallowest smoked twin-tier. Lens textures repainted inside the
  same outlines; brake brightening/capped bloom unchanged.
- Blind rear+side retest (fresh guessers, only "Japanese
  motorcycle"): make+model 4/4 Yamaha MT-09; generation Gen1 and
  Gen4 correct, Gen2 and Gen3 read as Gen1 in both rounds (round 2
  enlarged the M/Y lenses). Consistent with earlier rounds: Gen2/Gen3
  side/rear generation cues are the weak point at this fidelity.
- Everything else preserved from v1.5.1 incl. fail-soft pipeline.


## v1.8 (versionCode 10) — dynamics, grip, AI, audio, LOD/atlas, audit

- **Animation dynamics:** rider body shift/knee-down to ~58 degrees,
  fork dive, rear squat, suspension travel over kerbs/bumps, chain and
  wheel/disc/sprocket rotation at ground speed.
- **Two-wheeler physics** (`BikeDynamics` + `assets/bike_specs.json`):
  per-generation weight/wheelbase/power/torque curves (Gen1/2 847cc
  115PS/87.5Nm, Gen3/4 889cc 119PS/93Nm, Yamaha published peaks),
  lean dynamics with counter-steering initiation, front/rear grip
  circles, weight transfer, punchy CP3 low/mid torque and a light
  front end under hard acceleration. Control mappings unchanged.
- **Surface grip** (`SurfaceGrip`): rubbered racing line building up
  over the session, off-line dust, kerb/painted-line penalties (worse
  wet), dry/damp/wet states, tyre temperature (HUD readout).
- **Racing line + AI** (`RacingLine`): curvature-generated line with
  braking/apex/pickup points; rivals overtake, defend, make mistakes
  (more in wet); Easy/Normal/Hard difficulty setting, persisted.
- **Engine audio** (`EngineAudioModel`): RPM-layered synthesised loops
  with load crossfades, decel crackle/pops, quickshifter cut and
  downshift auto-blip, Stock/Aftermarket exhaust setting, persisted.
- **Scenery/lighting:** flag marshal posts, fictional sponsor
  billboards only, per-circuit latitude lighting presets
  (`CircuitLighting`, late-afternoon hero).
- **Performance:** LOD0 ~60k / LOD1 ~25k / LOD2 ~8k triangles per
  generation with hysteresis switching; single 2048 texture atlas
  (`docs/ATLAS.md`, `tools/atlas/pack_atlas.py`); profiling script
  `tools/profile/profile.py` (Snapdragon 7-series budget, estimates
  labelled; in-game draw-call counter).
- **Track pipeline:** `tools/track/` documents and validates the
  OSM centreline -> spline -> width/elevation/camber -> road extrusion
  -> furniture placement pipeline. OSM attribution retained.
- **GenerationRegistry:** `bike/GenerationRegistry.java` lists every
  part per generation (headlight, position lights, tank, tail,
  subframe, exhaust, wheels, forks, shock, dash, engine, colours,
  variants SP/Y-AMT selectable in menu). Meshes carry registry part
  IDs; headless tests fail on any cross-generation part leak (only
  user-approved shared: Gen2 mirrors all gens, Gen1→Gen2 engine/frame).
  Visual diff: `ModelRender diff MT09-generation-diff.png` renders all
  four gens side by side, same angle/lighting, labelled.
- **Audit:** `docs/AUDIT.md` — dimensions, lengths within 1%, corner
  order, elevation, corner speeds, per-generation part inventory.
  Standing rule: each generation is a separate bike; shared parts are
  flagged there (Gen2 mirrors on all gens are user-approved), and
  unverified parts are flagged there; Justin's reference charts are
  the authoritative per-generation source.

## v1.7 (versionCode 9) — Gen2 mirrors everywhere, rounded front fender

- Justin confirmed v1.5.1+ runs the new visuals on his Fold (no
  fallback banner). Per his pick, all generations now use the Gen2
  sharper/swept mirror head shape: housing, plain glass and the shaped
  cockpit reflection geometry share the single outline; only the
  per-generation stalk mounting centre differs.
- Front fender/mudguard front end is rounded: the sculpted shell
  tapers smoothly to a narrow nose (30% width) that drops slightly
  toward the tyre, accent stripe tapers with it, per-generation
  fender length and colour accents preserved.
- Headless checks updated (644): mirror head/glass outlines identical
  across generations, fender nose slice narrow on every generation.
- Everything else preserved from v1.6 incl. trapezoidal tails,
  shorter rounded rear fender and the fail-soft pipeline.

## v1.8.2
- Headlights/tail lights rebuilt with real 3D depth: recessed housings,
  reflector bowls, projector barrels/lenses, LED emitters, DRL/light-pipe
  tubes and curved transparent/smoked lens shells per generation
  (Gen1 shield+bulb, Gen2 twin-eye + six position bulbs, Gen3 cyclops,
  Gen4 bi-functional; tails diamond/M/Y/twin-tier).
- Cockpit mirror reflections derived every frame from bike physics
  (lean, pitch/fork dive/squat, steering, suspension, rider hang-off,
  vibration), separate left/right textures, UV tracking between
  cadenced refreshes.
- Animated high-detail clusters per generation from the reference
  chart (Gen1 light asymmetric LCD, Gen2 wide LCD, Gen3 3.5in TFT,
  Gen4 5in TFT): live tacho/speed/gear, telltales, TC/QS/IMU, ride
  modes, odo/trip/clock/fuel/temp, boot sweep, weather brightness.
  Same face on the 3D dash (15 Hz texture) and HUD top-right.

## v1.8.3 (versionCode 13) — taillight height two-thirds, all generations

- Justin: Gen1 taillight to 2/3 current height, then "Actually do
  that for all generations". Housing, bezel rim, smoked lens and
  emitter/pipe cluster heights are exactly 2/3 of v1.8.2 on every
  generation (outline heights Gen1 132->88mm, Gen2 116->77mm,
  Gen3 136->91mm, Gen4 108->72mm); widths, depth and the 0.94m
  centre anchor are unchanged, inverted-trapezoid character and
  brake brightening/bloom preserved.
- Headless tests assert every generation's tail outline, lens shell
  and emissive cluster height ratio is 0.667 vs the recorded
  v1.8.2 heights, widths unchanged, registry part-leak tests pass.

## v1.8.4 (versionCode 14) — Gen2/Gen3 headlight front piece removed, taillights 2/3 again

- Justin: Gen2/Gen3 headlights "seem to have a flat piece in front
  of them. Remove this but leave the rest of the details
  unchanged" — the clear lens shell over the twin-eye (Gen2) and
  cyclops (Gen3) internals is removed; housing, reflector bowls,
  projector barrels/lens caps, LED emitters, DRL/position pipes
  and winglets are untouched (bike mesh triangle counts identical
  to v1.8.3, asserted in tests). Gen1/Gen4 keep their clear shell.
- Justin, on the taillight height image: "Make it 2/3 the height
  again" — taillights on all generations are now 4/9 of v1.8.2
  (2/3 of v1.8.3): outline heights Gen1 88->59mm, Gen2 77->51mm,
  Gen3 91->60mm, Gen4 72->48mm. Widths, depth, 0.94m centre,
  character and brake bloom unchanged.

## v1.8.5 (versionCode 15) — Gen2-4 taillight 2/3 width, black headlight ring removed

- Justin: "Make the gen 2-4 taillight 2/3 the width." Gen2/Gen3/Gen4
  housing, bezel rim, smoked lens and emitter/pipe cluster widths
  are exactly 2/3 of v1.8.4, centred (outline widths Gen2
  248->165mm, Gen3 224->149mm, Gen4 256->171mm); Gen1 width
  (236mm), all heights, depth and the 0.94m centre anchor are
  unchanged, character and brake bloom preserved.
- Justin: "Remove the black ring object from in front of the gen
  2-4 headlights" — the black rim ring tube at the lens plane is
  removed on Gen2/Gen3/Gen4 only (LOD0 triangle counts drop by
  exactly the ring: Gen2 -240, Gen3 -216, Gen4 -216); housing,
  projectors, DRLs, emitters and winglets unchanged, no holes
  exposed. Gen1 keeps its ring, mesh identical to v1.8.4.
- Headless tests assert width ratios 0.667 Gen2-4 / 1.0 Gen1,
  heights unchanged, ring absence/presence, registry part-leak
  tests pass.

## v1.8.6 (versionCode 16) — all headlights 2/3 size

- Justin: "Make all the headlights 2/3 the size" — every
  generation's headlight assembly (housing, reflector bowls,
  projector barrels/lens caps, LED emitters, DRL/position and
  wing pipes, dark pods, clear lens shell on Gen1/Gen4) is
  uniformly scaled to exactly 2/3 in width, height and depth
  about the lamp centre anchor (outline Gen1 270x190->180x127mm,
  Gen2 430x240->287x160mm, Gen3 250x215->167x143mm, Gen4
  400x222->267x148mm); centre height and lens plane unchanged,
  per-generation character preserved (shield / twin-eye /
  cyclops / bi-functional). Cowl cheeks, brow panel, flyscreen,
  indicators, mirrors, dash and forks unchanged; mount brackets
  re-aimed at the smaller housing.
- Headless tests assert outline/emissive-cluster/lens-shell
  ratios 0.667 on all generations, centre anchor unchanged,
  LOD0 triangle counts identical to v1.8.5, registry part-leak
  tests pass (1,712 checks).

## v1.8.7 (versionCode 17) — Gen2 headlight arches/circles removed

- Justin: "On the gen 2 headlight remove the two light grey
  arches above the main headlight assembly. Also remove the 3
  round grey circles below each side of the headlight" — the
  Gen2 brow DRL light-pipe arches and the six position-light
  reflector cups/emitters (three per side) are removed from
  `BikeFactory.headlight()`, the mesh source `GlRenderer`
  uploads via `buildBikeLod` for both menu showcase and race.
  Twin-eye projectors, housing, winglets, indicators, cowl and
  all other generations unchanged. Registry Gen2 position-light
  entry records the removal at user direction.
- Headless tests assert Gen2 tri drops equal exactly the removed
  geometry (LOD0 -2,400, LOD1 -1,272, LOD2 -56), Gen1/3/4 tri
  counts identical at all LODs, emissive cluster shrinks to the
  twin projectors only, registry part-leak tests pass.
- Also Justin: "Above each gen headlight there is a flat
  rectangular box. Make this 2/3 the size" — the painted brow
  panel above every generation's headlight is scaled to exactly
  2/3 in width, height and depth about its centre anchor
  (Gen1 235x42x150->157x28x100mm, Gen2 300x28x120->200x19x80mm,
  Gen3 205x38x135->137x25x90mm, Gen4 315x40x140->210x27x93mm).
  Headlight assembly, dash face/animation, mirrors, indicators
  and cowl cheeks unchanged; tests assert the 0.667 ratio on all
  generations and unchanged tri counts.

## v1.8.8 (versionCode 18) — Gen4 headlight rebuilt from reference photos

- Justin: "Rebuild the gen 4 headlight from scratch using the new
  reference photos here" — screenshots of the VTX 2025 MT-09 SP V4
  used as visual reference only (original geometry authored, no
  mesh/texture copied, no download). New Gen4 assembly in
  `BikeFactory.gen4Headlight()`, the shipped mesh path
  (`buildBikeLod` for menu showcase and race): compact twin round
  projectors side by side in a small black rectangular housing
  (156x68mm) high in the cowl, large sculpted painted cheeks in
  factory colourways wrapping down to a sharp central nose point,
  slim white DRL slashes low on each cheek angled up-outward,
  black upper cowl with small central emblem and bolts, clear
  flyscreen. Recessed housing, projector barrels/bowls/emitters/
  lens caps and thick DRL pipes; small curved clear shell over
  the housing only — no black ring, no flat front piece, no
  decals. Cowl face keeps the v1.8.6 2/3 outline (267x148mm) and
  the brow panel its v1.8.7 2/3 size (210x27x93mm). The reference
  bike's custom elements (orange paint, lower winglet, bar-end
  mirrors) are not modelled. Other generations unchanged.
- Gen4 LOD tris 63,140 / 23,174 / 8,140 (was 61,426 / 22,164 /
  7,862); headless tests assert housing size/height, twin
  projector clusters, low rising DRL slashes, registry entry and
  unchanged Gen1-3 counts (1,732 checks). Blind front-view
  spot-check identified Gen3 and Gen4 correctly. Not yet run on
  Justin's Fold.


## v1.9.13 (versionCode 32) — packaged soundtrack files

Justin request: better music built as audio files packaged with the game,
not generated on the fly programmatically.

- **Offline render pipeline** (`tools/music/render_soundtrack.py`,
  numpy/scipy + ffmpeg): four original Eurobeat tracks, 40 bars each
  (intro/verse/build/chorus/break/chorus/outro), layered drums
  (kick/snare/clap/hats/crash/toms/shaker), octave synth bass with
  sidechain ducking, supersaw chords, arps, Karplus-Strong guitar,
  strings, brass stabs, piano, synth/guitar lead hooks, ping-pong delay,
  convolution reverb, chorus, EQ, bus compression and limiting.
  Mastered to about -14 LUFS, true peak below -0.3 dBTP, no clipping.
  Packaged as `assets/music/track0..3.ogg` (Vorbis q6, ~1.4-1.7 MB each):
  *Midnight CP3 Heartbeat* 158 BPM 62.0 s, *Phillip Island Sunrise*
  146 BPM 67.0 s, *Dark Side Overdrive* 166 BPM 59.0 s,
  *Three Cylinders, One Heart* 140 BPM 69.8 s. Preview MP3s are
  delivered alongside the APK for quality judgement.
- **Vocals:** original Japanese MT-09 lyrics (below, v1.9.11) voiced with
  Japanese text-to-speech (`tools/music/vocals/*.mp3`, a different voice
  per track), segmented and pitch-processed offline (WSOLA) onto each
  chorus melody, with harmony, doubling, delay and reverb, plus an
  "MT-09!" shout. **Honest limit: synthesised TTS voices, not human
  studio singers** -- this is not Initial D production quality, and no
  Initial D songs, melodies, lyrics or samples are used.
- **Playback:** `MusicPlayer` streams the OGG assets via MediaPlayer
  (hardware decode, near-zero CPU), two players crossfading over 2.2 s,
  shuffled rotation with no immediate repeat, now-playing title/toast,
  MUSIC/M VOL/E VOL controls, ducking under engine/decel pops/crash,
  pause duck, fail-soft silence if an asset cannot decode. The realtime
  `EurobeatSynth` is deleted; no music synthesis runs in game, which
  also removes the v1.9.11/12 ANR class entirely. APK grows to ~12 MB.

## v1.9.12 (versionCode 31) — ANR fix + distinct soundtrack

User report on v1.9.11: songs sounded the same / rotation unclear, and
the game slowed down and Android reported it not responding (wait/close).

- **ANR root cause:** the Eurobeat synth ran per-sample at device rate on
  an URGENT_AUDIO thread (6x Math.sin/sample in the formant banks,
  Math.pow/sample in the bus compressor), competing with GL/UI; the GL
  thread holds `synchronized(game)` for whole frames and the main-thread
  audio poll blocked on that lock every 33 ms.
- **Fixes:** formant coefficients precomputed per vowel; compressor gain
  at control rate with sqrt-only math; no Math.floor in oscillators;
  music synth at half device sample rate with linear interpolation;
  audio thread priority AUDIO (not URGENT); allocation-free layer/load
  blends and exhaust-set; lock-free audio poll via volatile snapshot
  fields + cached nearest-rival distance; CPU guard silences music
  (never the engine) if audio blocks repeatedly overrun budget, shown
  in the menu as MUSIC PAUSED (PERFORMANCE).
- **Distinct songs:** tempos now 158/146/166/140 BPM in four keys, with
  per-track drum/bass/arp/riff/stab patterns, style gains, Dark Side
  low-growl vocal, Three Cylinders fifth-harmony vocal, Sunrise major
  half-time arrangement. Pairwise rendered-feature distance is tested.
- **Visible rotation:** now-playing title in the menu and pause screen,
  plus a 4 s track-change toast in race.

## v1.9.11 (versionCode 30)

- **Eurobeat soundtrack + music/volume menu controls (Justin
  request):** four original Eurobeat-style tracks (148–162 BPM,
  four-on-the-floor kick, octave synth bass, supersaw chords, arps,
  guitar-ish leads, formant-synthesised vocal line with vibrato and
  detuned double, ping-pong delay, comb reverb, section dynamics,
  bus compressor + soft limiter, seamless ~24–26 s loops, shuffled
  rotation with no immediate repeat). No Initial D songs, melodies
  or lyrics and no sampled vocals are used: every melody and every
  Japanese lyric was written for this game, about MT-09 motorcycle
  racing. **Honest limit: the vocals are synthesised formants, not
  human studio singers.**
- Music now plays in the menu **and in-race**, ducked under the
  engine (and further under decel pops/crash); pause ducks it to
  40%. Menu right-panel row: **MUSIC: ON/OFF**, **M VOL %**,
  **E VOL %** — tap cycles 0/25/50/75/100, immediate and persisted;
  defaults MUSIC ON, M VOL 75, E VOL 100. Music and engine volumes
  are separate buses.
- Tracks and chorus lyrics (Japanese / romaji / English):
  - *Midnight CP3 Heartbeat* (真夜中のCP3の鼓動, 158 BPM) —
    夜の風を切って走れ / Yoru no kaze wo kitte hashire / Cut through
    the night wind and run · 三つの鼓動が叫ぶ / Mittsu no kodou ga
    sakebu / Three heartbeats are shouting · 星空の下アクセル開け /
    Hoshizora no shita akuseru ake / Open the throttle under the
    stars · 明日へ続く道を掴め / Asu e tsuzuku michi wo tsukame /
    Grab the road that leads to tomorrow.
  - *Phillip Island Sunrise* (フィリップ島の朝日, 152 BPM) —
    海の光が背中を押す / Umi no hikari ga senaka wo osu / Ocean light
    pushes at my back · コーナーの先に夢がある / Koonaa no saki ni
    yume ga aru / A dream waits beyond the corner · 潮風浴びてギアを上げろ /
    Shiokaze abite gia wo agero / Bathed in sea wind, shift up ·
    フィリップ島の朝を駆けろ / Firippu-jima no asa wo kakero / Race
    through the Phillip Island morning.
  - *Dark Side Overdrive* (ダークサイド・オーバードライブ, 162 BPM) —
    闇を裂いてエンジン唸る / Yami wo saite enjin unaru / Tear the
    darkness, engine howling · 黒い影が月を追う / Kuroi kage ga
    tsuki wo ou / A black shadow chases the moon · 限界なんて置いていけ /
    Genkai nante oite ike / Leave limits behind · ダークサイドで燃え上がれ /
    Daaku saido de moeagare / Burn bright on the dark side.
  - *Three Cylinders, One Heart* (三気筒一心, 148 BPM) —
    三気筒の歌が響く / Sankitou no uta ga hibiku / The triple's song
    resounds · 胸の奥で火が灯る / Mune no oku de hi ga tomoru / A
    fire lights deep in my chest · 仲間と共に風になれ / Nakama to
    tomo ni kaze ni nare / Become the wind with my friends ·
    ゴールの先も走り続け / Gooru no saki mo hashiri tsuzuke / Keep
    running beyond the finish.
- Headless tests: track/lyric/vocal-phrase validity, volume
  cycling/gain, shuffle no-repeat, menu hitboxes (centre+corners,
  five aspect ratios incl. Fold-like 2208×1840, buttons win over
  the showcase drag zone), per-track offline renders asserting
  limiter ceiling/no clipping, RMS, crest-factor dynamic range,
  vocal stem presence and seamless loop join. Measured offline
  (22050 Hz, 2 loops/track): peak 0.827–0.837 under the 0.89
  limiter, RMS 0.191–0.203, crest factor 4.07–4.37, vocal stem
  0.238–0.267.

## v1.9.10 (versionCode 29)

- **Aftermarket decel pops turned down (Justin: "a bit too loud
  now"):** Akrapovic/Yoshimura pop level cut ~35% from v1.9.9
  (3.10-&gt;2.02 / 3.60-&gt;2.34, still above v1.9.7's 1.90/2.30)
  and the ~10 ms transient multiplier softened (x2.2-&gt;x1.7 /
  x2.8-&gt;x2.1), so simulated pop peak drops ~35%
  (Akra 10.38-&gt;6.77, Yoshi 11.45-&gt;7.44). Depth character kept:
  thump base 24/30 Hz, thump+sub body, crack/hp, decay 280/230 ms,
  burst echo and engine ducking all unchanged from v1.9.9. Stock
  pops unchanged. Akrapovic deepest, Yoshimura loudest/raspier.

## v1.9.9 (versionCode 28)

- **Violent aftermarket decel pops (Justin: deeper, louder):**
  Akrapovic/Yoshimura pop level 3.10/3.60 (was 1.90/2.30, stock
  0.45), thump base 24/30 Hz (was 34/42) with a much smaller rpm
  lift (redline lift-off still bangs at <=51/63 Hz), thump+sub body
  gains up ~50-90%, bigger transient crack with lower high-pass
  coefficient (deep bang, not tin), decay 280/230 ms (was 160/130),
  occasional double-pop burst echo (38%/48%), ~10 ms transient
  multiplier (x2.2/x2.8), thump pitch-drop as the bang decays, and
  sidechain ducking of the engine note (45%/50%) so each pop sits
  clearly above it. Soft limiter ceiling raised with lower drive,
  so louder without harsh clipping. Stock pops unchanged/modest.
- **Bug fixed en route:** in `AudioEngine.renderEngineSample` the
  local `float exhaust` sample shadowed the exhaust-selection
  field, so the per-exhaust bang branch/decay never selected
  correctly — every bang decayed at the stock 55 ms rate. Now uses
  `this.exhaust`.

## v1.9.8 (versionCode 27)

- **Off-track physics (Justin):** beyond road + kerb, drive
  acceleration is exactly half on-track and braking deceleration
  exactly double; the old grass/gravel drag (`speed x 0.55`) is
  removed, so coasting/engine-braking/drag deceleration is
  unchanged off track and the bike no longer bogs down. A grip
  ellipse (lateral mu vs longitudinal mu) keeps low grass lateral
  grip while letting the exact half/double longitudinal rules hold.
- **Weather physics (Justin), exact multipliers composing
  multiplicatively, cloudy on-track baseline:** handling/steering
  traction sunny 110% / cloudy 100% / wet 80% (lateral mu, roll
  stiffness, lean-rate cap, steer response/rate, lean cap);
  engine acceleration sunny 95% / cloudy 100% / wet 90%; braking
  sunny/cloudy 100% / wet 80%. Longitudinal mu excludes the
  handling factor and surface base mu is weather-neutral, so
  weather is not double-counted (previously wet 0-100 ballooned
  to ~7 s). Kerb/painted-line wet penalties, aquaplaning and tyre
  temperature still apply. AI rivals run the same factors.
- **Simulated (Phillip Island centreline, stock):** cloudy
  0-100 km/h Gen1-4 3.02/3.00/3.00/3.02 s, 100-0 braking
  31.4/30.3/29.5/29.1 m; sunny 3.18/3.17/3.17/3.18 s, braking
  as cloudy; rain 3.38/3.35/3.35/3.37 s, braking
  38.7/37.2/35.6/33.8 m. Off track Gen1 cloudy: 0-100 6.40 s
  (on 3.02), braking 16.2 m (on 31.4), 3 s coast from 30 m/s
  ends 26.59 m/s on and off track (identical).

## v1.9.7 (versionCode 26)

- **Gen2 cluster identical to Gen1, colours inverted (Justin):**
  same irregular housing outline, offset, width, 2/3 height and
  animated layout in HUD and 3D dash; black background with light
  text/graphics instead of Gen1's light face/dark ink. Registry
  records the user-approved shared part
  `shared:gen1-cluster-shape-inverted-gen2` (Gen1+Gen2 only);
  part-leak tests still pass. Gen1/3/4 unchanged.
- **Aftermarket decel pops louder/deeper (Justin: too tinny):**
  per-exhaust pop voicing in `EngineAudioModel.decelPopVoicing` —
  Akrapovic/Yoshimura level up (1.90/2.30 vs stock 0.45), thump
  fundamental down (34/42 Hz base vs 62), sub-octave body added,
  crack gain and high-pass coefficient down (less high-frequency
  tin), decay lengthened (160/130 ms vs 55), bang soft-clipped.
  Akrapovic deepest/longest, Yoshimura raspier/loudest. Stock pops
  unchanged.

## v1.9.6 (versionCode 25)

- **Trees on track removed (Justin):** trees were scattered at a
  lateral offset from one random centreline section with no check
  against the rest of the circuit, so hairpin/infield sections
  could pass straight through them (simulated 4-13 trees literally
  on the road per circuit, 12-52 inside wall + canopy); horizon
  silhouettes were placed by distance from the origin while
  circuits reach ~960 m from it. Placement now lives in pure
  `game/TreePlacement.java`: every tree, hedgerow cone and horizon
  item must clear the nearest centreline segment of the whole
  circuit by wall + canopy radius + 2 m, relocating up to 24
  attempts before dropping (none dropped in tests). Headless
  tests verify every item on all four circuits at three seeds;
  offline top-down proof via `tools/render/TreeClearanceRender.java`.

## v1.9.5 (versionCode 24)

- **Version number** on splash and menu screens (bottom-right, read
  from the APK versionName so future builds update automatically).
- **Exhaust tap fixed (root cause):** the showcase drag-to-orbit zone
  (x > 56% width, y 18-71% height) covered the EXHAUST and AI buttons
  drawn inside it, so taps started a bike-orbit drag and never reached
  the button handler. Menu geometry now lives in pure
  `ui/MenuLayout.java` shared by drawing and touch; buttons (with
  expanded hit areas) win over the drag zone, variant-name tap audited
  the same way. Tapping EXHAUST cycles Stock -> Akrapovic -> Yoshimura
  with immediate label change, persistence, and a short synthesised
  CP3 rev-blip preview in the selected voicing. Headless tests assert
  button centre/corners are reachable (not drag) at five aspect
  ratios incl. Fold-like 2208x1840, showcase centre still drags, and
  the cycle/persistence round-trip.

## v1.9.4 (versionCode 23)

- **Gen1 cluster 2/3 height** (Justin): HUD and 3D dash housing/screen
  height scaled 2/3 (screen 72->48 mm, housing 88->59 mm), width and
  irregular outline kept, layout scales with it. Other gens unchanged.
- **Grass patches on track fixed:** the 9 m terrain heightfield grid
  was coarser than the 13 m road, and vertices beside a low section
  could be governed by a nearby higher section, so triangles
  interpolated over road/bank (simulated worst +0.35 m Phillip Island,
  +0.76 m Laguna above road). Now: 4.5 m grid, 0.35 m clearance under
  road, terrain height capped against every centreline section within
  45 m (`TerrainProfile.meshHeightAt`), no terrain triangles in the
  road corridor (road/kerb/bank ribbons cover it), road ribbon raised
  to +0.06 m. Dense test samples the shipped mesh every 1 m across
  road+kerbs+bank on all four circuits: terrain below surface
  everywhere (worst margin -0.55 m). DBG line kept.
- **Exhaust selection:** menu EXHAUST button cycles Stock / Akrapovic /
  Yoshimura (persisted; old aftermarket save = Akrapovic). Original
  synthesis, no samples: both deeper and louder than stock;
  Akrapovic deepest/smoothest, Yoshimura raspier, louder, more
  crackle. Either gives +3.5% torque.
- **Acceleration physics:** drive force from absolute dyno torque x
  overall gear ratio x 0.88 efficiency / wheel radius / (wet weight
  + 75 kg rider), per-generation torque/power curves in
  `bike_specs.json` (Yamaha published peaks/weights/wheelbases; curve
  shapes modelled anchored to peaks, public CP3 dyno plateau).
  Launch/low-gear calibration fades by 4th gear so stock 0-100 km/h
  = 3.0 s every generation (sim: Gen1 3.02, Gen2 3.00, Gen3 3.00,
  Gen4 3.02; aftermarket 2.90-2.92), while higher-speed acceleration
  follows curve/gearing/mass/drag (0-160 ~6.4-6.5 s stock, top
  212-216 km/h stock, 214-218 aftermarket).
- **Handling per generation:** explicit spec-JSON parameters for
  braking decel (Gen1 11.8, Gen2 12.3, Gen3 12.9, Gen4 13.6 m/s^2
  Brembo radial; SP +0.3), steering responsiveness/angle/rate,
  weight-transfer factor, suspension spring/damping/travel (SP
  damping +15%), grip factor and roll dynamics. Gen4 best tapering
  Gen3>Gen2>Gen1 average-not-poor; tests assert ordering on every
  parameter. Simulated 100-0 km/h braking: Gen1 31.4 m, Gen2 30.3 m,
  Gen3 29.5 m, Gen4 28.9 m. Brake bias follows dynamic front load.

## v1.9.3 (versionCode 22)

- **Track disappearing fixed (root cause measured):** outer-terrain
  ribbons extended 300 m from every centreline sample at that
  section's elevation, so sheets from higher sections overlapped and
  covered lower road (simulation: 29/445 Phillip Island, 28/524
  Mugello, 5/589 Silverstone, 26/360 Laguna centreline points had a
  distant terrain sheet above road level). Terrain is now a
  single-valued heightfield of distance to the nearest centreline
  segment (`TerrainProfile.heightAt`), which cannot sheet over road;
  tests assert terrain below road at every sampled centreline point.
- **Containment hard guarantee:** segment-true nearest centreline
  (not sampled vertices), full search when the hint window misses,
  swept clamp every movement path, ghost/cooldown still steers back
  inward at the wall, watchdog auto-reset to centre (with message)
  if distance exceeds wall+2 m or height anomaly persists >1 s, and
  stopped-facing-outward on runoff resets after 2.5 s. HUD shows
  DBG lat/dist/py/road/s while off track. Fuzz tests on all four
  real circuits x weather/gens: max distance exactly at wall limit.
- **Boundary walls continuous:** Armco/concrete/fence oriented along
  track tangent and grounded on the terrain profile (axis-aligned
  boxes left gaps on east-west sections).
- **Gen1-3 cluster black bar fixed:** pitched screen top edge sat
  behind the vertical housing rear face; screen/bezel offset along
  the normal now clears it. HUD housing matches 640x400 face aspect
  (no squash/clip), bitmap clipped to housing. Gen4 unchanged.
- **Gen1 cluster irregular shape:** face masked to the asymmetric
  housing outline (transparent corners) in HUD and 3D dash, layout
  inside the shape, rectangular screen box removed.
- **Sky/horizon:** three-stop gradient, sun disc/corona, layered
  shaded clouds + wisps by weather, horizon contrast band, reduced
  fog washout, distant field patches, layered ridges and venue
  silhouettes (Bass Strait/headlands/foam, Tuscan cypress/farmhouses,
  Silverstone village/church/turbine, Laguna oaks).
- Colours and Gen4 cluster confirmed good in v1.9.2 are untouched.

## v1.9.2 (versionCode 21)

- **Washed-out colours fixed (Justin screenshot):** root cause was
  menu over-lighting (key 1.55/1.45/1.30, ambient 0.55/0.60/0.68,
  exposure 1.28) plus sRGB albedo used as linear and additive
  specular/env/rim terms not scaled by albedo, so Deep Armour read
  pale lavender and black engine/wheels blew white. New
  `game/ColourModel.java`: menu sun 0.92/0.84/0.72, ambient
  0.16/0.18/0.22, exposure 0.92 (race 0.92-0.96); shaders decode
  sRGB albedo/textures to linear (procedural + Gen4 model + sky +
  decals), F0-scaled specular/env/rim so black stays black and
  gold stays gold, composite ACES then sRGB-encodes (post-ACES
  pow 0.96 removed). Side MT-09 graphic mirroring corrected on
  both flanks (u flips on right flank only).
- **Track still disappearing (Justin v1.9.1 screenshot):** independent
  of the patch shader. Wall clamp used the pre-move centreline
  sample, so along-track travel could carry the bike far from the
  circuit while lateral read small; crash tumble was unclamped.
  Movement is now swept in <=0.4 m substeps recomputing nearest
  sample and hard-clamping lateral at the wall each substep
  (deflect/crash rules unchanged; ghost suppresses outcome, never
  containment). Player height follows TerrainProfile (flat road,
  bank to wall). World/track mesh has no frustum culling.
- Colour-check sheet: `ModelRender colours` renders every
  generation/colourway through ColourModel with registry swatches
  (offline flat render; Fold judgement still needed).

## v1.9.1 (versionCode 20)

- **Gen4 model tyres plain matte black (Justin feedback):** front/rear
  VTX tyre materials no longer sample their atlas textures (the strange
  texture/colour); they carry paint mask 6 with near-black tint
  (0.035), roughness 0.96, metalness 0, and the Gen4 shader bypasses
  texture sampling entirely for mask 6, so only lighting shades the
  sidewalls. Applies at all LODs (player, showcase, rivals); wheel/rim
  colourways and other generations unchanged. Tread geometry from the
  source model remains, now untextured matte black. Tyre atlas tiles
  dropped from the regenerated asset.
- **Track-disappears shader fix (Justin screenshot):** root cause was
  not terrain height — the v1.9.0 grass shader declared `float patch`,
  and `patch` is a reserved keyword in GLSL ES, so the main shader
  failed to compile on the Fold's Mali driver and the game fell back
  to flat emergency rendering (track/walls/materials lost). Renamed
  to `patchNoise`; all GLSL audited, headless reserved-identifier lint
  added. Emergency fallback hardened: full attribute layout with
  lambert shading and single fragment output, stale Gen4 attribute
  arrays disabled, so track/bike stay recognisable if a shader is
  ever rejected again. Wall containment verified (lateral clamped at
  width/2 + 15 m; OFF TRACK on grass inside the runoff is expected).
- **Dash inverted / Gen4 dash not working (Justin screenshots):**
  cluster quad V was inverted for FS_TEX sampling
  (`texture(1.0 - vUv.y)`, bitmap top at t=0), so numbers rendered
  upside-down on every generation despite correct normal/winding;
  quad now v=0 bottom / v=1 top. Gen4 overlay additionally used a
  scale-about-origin transform that dropped it ~90 mm into the cowl;
  overlay quad is now fitted directly to the measured VTX dash face
  (170x78 mm at centre 0.003/1.044/-0.455) with only the steering
  transform applied, animated at 15 Hz in cockpit, third-person and
  showcase, HUD matching.

## v1.9.0 (versionCode 19)

- **VTX Gen4 model integrated** (see Bikes/Licences above): source GLB
  48,662,196 bytes, 185 nodes, 123 meshes, 46 materials, 65 textures /
  42 images, 385,220 triangles total (371,550 kept after removing exact
  duplicate wheel copies). Converted offline by
  `tools/gen4model/convert.py` (sandboxed parse of the untrusted zip; no
  included code executed) to `assets/models/gen4_vtx.bin` +
  single 2048 atlas. LODs 60,007 / 24,255 / 8,288 triangles.
- Animation groups from the source rig's dominant joints: body,
  steering (bars/bar-end mirrors/dash/headlight/cowl), fork lowers,
  front wheel+discs, swingarm+chain, rear wheel. Steering, fork dive,
  swingarm squat and wheel spin follow game physics; chain does not
  scroll (no chain-scroll segmentation in source rig) and the Y-AMT
  clutch lever cannot be removed (merged handlebar meshes) — stated
  limits. Model tyres are treaded road tyres (procedural bikes use
  slicks dry / tread in rain).
- Factory Gen4 colourways recolour PRIMARY/SECONDARY paint masks and
  wheels; SP variant gets gold forks, Standard/Y-AMT dark forks.
  Custom black/orange elements of the source SP are not retained except
  where a colourway dictates. Shaped mirror reflection glass is placed
  at the model's bar-end mirrors and turns with steering; reflections
  remain physics-driven, cockpit only.
- **Dash orientation fix (all generations):** cluster screen is now
  single-sided with its front face toward the rider eye
  (normal rearward/up-tilted, u increasing to the rider's right) and
  backface-culled, so numbers/gauges read correctly left-to-right in
  cockpit and third-person and a mirrored dash never shows from the
  front. HUD top-right cluster unchanged. Headless tests assert the
  normal points at the rider eye and UVs are not mirrored.
- Fail-soft: model load/shader failure shows a diagnostic and falls
  back to procedural Gen4 v1.8.8; no crash path added.
- **Grass + boundary walls (Justin feedback):** grass shader now has
  blade-level hash noise, clump/patch variation, mowing stripes, dry
  straw patches, normal perturbation and roughness variation, venue
  tint from vertex colour, multi-scale so tiling does not read.
  Continuous boundary walls both sides at the runoff edge
  (concrete base + Armco + debris fence, tyre stacks on corner
  outsides; pit lane is not separately modelled, start grid is inside
  the walls). Collision (`game/WallCollision.java`, steep threshold
  **38 degrees** to the wall tangent): below 60 km/h deflect off the
  wall with speed scrubbed to 72%; at/above 60 km/h shallow deflect
  with momentary slow to exactly 1/3 impact speed; at/above 60 km/h
  steep crash/flip animation, 2 s penalty HUD message, reset to
  track centre at the nearest spline point facing track direction
  with 2 s ghost/invulnerability. AI lateral targets are clamped
  inside the walls (no unfair AI resets). Headless tests cover all
  three cases, left/right walls, inward no-hit and containment.

## v1.9.14 (versionCode 33) — drier vocals

Justin feedback: vocals sounded echoy. Packaged tracks re-rendered
offline with substantially reduced vocal echo: vocal ping-pong delay
wet 0.16/feedback 0.30 -> wet 0.05/feedback 0.12; vocal reverb
1.5 s wet 0.20 -> 0.7 s wet 0.06 with 40 ms pre-delay; vocal double
0.30 -> 0.15, harmony 0.34 -> 0.25, dry vocal up 1.15 -> 1.25;
master chorus wet 0.10 -> 0.06, master reverb 1.25 s wet 0.10 ->
0.9 s wet 0.06. Master ceiling lowered for true-peak headroom.
Arrangement, lyrics, rotation and controls unchanged.

## v1.9.15 (versionCode 34) — packaged engine/exhaust audio

Justin feedback: synthesise exhaust/engine sounds beforehand as packaged
sound files for better realism/quality, referencing public MT-09 clips.
Engine audio is now offline-rendered OGG loops in `assets/engine`
(`tools/engine/render_engine.py`): 3 exhausts (Stock/Akrapovic/
Yoshimura, distinct) x 5 RPM layers (1200/3500/6000/8500/11000) x
3 load layers (coast/part/full), phase-locked to the 720-degree CP3
270-180-270 firing cycle, plus decel-pop one-shots (v1.9.10 level),
downshift blips and starter. Original synthesis informed by public
clip character only; no YouTube audio sampled or copied. Loops decode
once in the background (`EngineLoopBank`); playback is bilinear
RPM/load crossfade interpolation at near-zero CPU, with quickshifter
cut, limiter stutter, decel-pop ducking, music/E VOL controls and
ducking preserved. Fail-soft: any decode failure keeps the previous
synth engine. Preview rev sweeps (idle -> redline -> lift-off pops)
delivered as MP3s alongside the APK.

## v1.9.16 (versionCode 35) — packaged texture atlases

Justin feedback: prepare other assets in advance as packaged files —
grass, track, sky, signage, rider outfit texture maps. All five are
offline-rendered original artwork (`tools/textures/
render_packaged_textures.py`, report in `packaged-report.json`) and
packaged as WebP atlases in `assets/textures`, decoded async off the
GL thread and uploaded one per frame; procedural shading / runtime
Canvas signage remain the fail-soft fallback until each atlas arrives.

- `world_albedo.webp` 2048 4x4 tiles: venue grass (Phillip Island /
  Mugello / Silverstone / Laguna dry golden, blades, mowing/dry
  variation, seamless), asphalt, worn kerb paint, gravel, concrete,
  Armco, tyre stack, painted line/rubber, foliage, crowd, building
  facade, roof. `world_pbr.webp` 1024 matching normal + roughness.
  Shader samples by material code with world-space tiling; venue grass
  selected by uniform; wet/damp/rubber logic preserved.
- `sky_atlas.webp` 1024: sunny/cloudy/rain/dusk panoramas with layered
  clouds and horizon silhouette, blended over the procedural sky
  (sun disc/corona kept); menu uses the dusk quadrant.
- `signage_atlas.webp` 2048, 89 regions (`SignageAtlas.java`,
  generated): 24 fictional sponsor boards, every corner-name board
  for all four circuits, braking distance boards 300/200/100/50
  (new, placed before corners), marshal/medical/pit-lane/paddock
  signs (new), start gantry and per-venue pit fascia. Fictional
  brands only.
- `rider_atlas.webp` 1024: 8 outfits, suit panel (seams, stitching,
  accent slash, race number, name) + helmet panel (stripe, visor
  band, number) + glove/boot strip; alpha carries roughness (matte
  suit, gloss helmet). Sampled per outfit in the main shader.

GPU budget: ~11 Mpx of atlases (~44 MB + mipmaps). Other packaged-
asset opportunities not yet done: bike paint/decal atlas refresh
(already packaged 2048), tree/foliage billboards, building/crowd
detail textures (quick-win tiles included above), UI/HUD sprite
atlas, track-specific grandstand/pit facade wraps, wet-surface
variant tiles, and pre-baked lightmaps/shadow maps per circuit.

## v1.9.17 (versionCode 36) — quit/change-map crash fix

Justin feedback: game started crashing after quitting a race and
then trying to change maps. Root cause: quit-to-menu, start-race
and change-circuit all forced a full world rebuild on the GL
thread while holding `synchronized(game)` -- the lock main-thread
touch input needs. Each rebuild ran three full-circuit segment
scans per terrain grid point (86k-166k points = 100-293M segment
evaluations) and allocated millions of boxed `Float`/`Integer`
Builder objects, so quit rebuilt the same circuit, the map tap
blocked behind it (ANR) and then rebuilt again (OOM/GC pressure).

- `WorldBuildGate`: world rebuilds only when (circuit, signage
  atlas ready, GL surface generation) changes. Quit/start on the
  same circuit is free; changing circuit builds exactly once.
- World build runs on the GL thread WITHOUT the game lock; a map
  tap during a build keeps the dirty flag and builds the new
  circuit next frame. `worldStage` breadcrumb records
  building/built/cached/failed for crash screenshots.
- `TerrainProfile.meshHeightAndDist`: single segment pass with
  bounding-box reject (was three full scans); headless-tested
  identical to the brute-force formula on all four circuits.
- Mesh `Builder` uses primitive growable arrays, no boxing.
- Surface recreation drops stale GL ids without deleting them
  (ids may belong to new objects in a fresh context) and the
  packaged-texture decode thread is generation-guarded.
- Headless stress test: 25 cycles x quit/change-map/start across
  all four circuits = exactly 100 builds, no same-circuit rebuild.

## v1.9.18 (versionCode 37) — packaged FX audio + racing-line overlay

Justin feedback: better crash sound assets, braking and
losing-traction sounds, different tyre sounds for track vs grass
vs gravel, and a semi-transparent racing-line overlay (blue
default, orange lighter braking, red heavy braking).

- Packaged FX (`tools/fx/render_fx.py`, original offline
  synthesis, 9 OGG in `assets/fx`, ~215 KB): crash light/medium/
  heavy (impact, metal clatter, scrape, tumble bounces, gravel
  spray on heavy; severity from impact speed + outcome), brake
  squeal loop, tyre slide squeal loop, wheelspin loop, and tyre
  rolling loops for asphalt / grass / gravel. Decoded once by
  EngineLoopBank, mixed by gain/rate curves in `FxAudioModel`
  (brake pressure, slip, surface classification matching the
  rendered gravel traps), E VOL + ducking preserved, synth crash
  fallback kept. Preview montage:
  `MT09-FX-crash-brake-tyre-montage-v1.9.18.mp3`.
- Racing-line overlay (`game/RacingLineOverlay.java`): ribbon on
  the generated racing line, alpha 0.42, clear of edge lines and
  kerbs, coloured by braking demand from a grip-limited speed
  profile with the selected generation's brake deceleration
  (weather-scaled), so zones lengthen in the wet and shorten on
  better-braking generations. Rebuilt only when circuit/weather/
  gen/variant changes. Menu LINE: ON/OFF toggle (persisted,
  default on). Offline proof render:
  `MT09-v1.9.18-racing-line-offline.png`.
- Headless tests: 2,320 PASS (FX assets/gains/severity/surface,
  overlay zones on all four circuits dry + wet, LINE hitboxes).

## v1.9.19 (versionCode 38) — squeal volume, blip exclusivity, music loop

Justin feedback: brake/tyre squeal too loud, programmatic
downshift revs overlaying the packaged asset audio, and songs
should loop so music does not complete before the race is over.

- Squeal gains cut ~9 dB in `FxAudioModel`: brake peak
  0.34 -> 0.12, slide peak 0.42 -> 0.15, wheelspin peak
  0.36 -> 0.20. Still audible cues, no longer dominant.
- Packaged/synth one-shots are now mutually exclusive: the
  packaged downshift blip fires only when the packaged engine
  loops are in charge (`loopBank.ready`), because blips decode
  before the loops and previously layered over the synth
  engine's programmatic blip flare. Packaged pops clear any
  synth bang/crackle residual. Audit: quickshifter, limiter,
  starter, crash and preview were already exclusive by engine
  path; synth remains fail-soft fallback only.
- Music loops: every `MusicPlayer` is `setLooping(true)` as a
  safety net under the shuffled crossfade rotation, a failed
  next-track create no longer latches the soundtrack dead, and
  playback auto-restarts if it ever stops while music is on.
  MUSIC on/off and M VOL/E VOL unchanged.
- Headless tests: 2,323 PASS.

## v1.9.20 (versionCode 39) — semi-auto braking downshift

Justin feedback: improve the semi-auto gear shift — at slower
speeds, downshift automatically when braking to the appropriate
gear. The old low-rev rule required throttle, so closed-throttle
braking never downshifted.

- New pure `game/AutoShift.java`: target gear for a speed puts
  revs closest to the CP3 torque plateau (~7200 rpm), penalising
  over-rev (>9300 rpm) and lugging; monotonic in speed.
- While braking (input > 0.20) with speed falling, GameState
  steps down sequentially after a 0.10 s confirm, 0.22 s shift
  cooldown between gears, blip via the existing onShift path,
  never into revs above 9300. Manual shifts suppress the
  auto-downshift for 1.0 s unless lugging. Redline auto-upshift
  (500 ms) and the low-rev fallback are preserved.
- Simulated heavy braking 200 -> 50 km/h: 132 km/h -> g5,
  118 -> g4, 102 -> g3, 82 -> g2, 61 -> g1, max rpm 9503.
- Headless tests: 2,326 PASS.

## v1.9.21 (versionCode 40) — buildings/crowds behind the fence

Justin feedback: buildings appearing on the track on some
circuits; crowds flat on the ground within the track boundaries.
Both must be behind the fence, crowds in a raised pavilion.

- Root cause: structures were placed at a lateral offset from one
  centreline section with no check against the rest of the
  circuit, and grandstands/towers/paddock blocks were axis-aligned
  boxes. Simulated footprint minimum distance to the centreline:
  Laguna Seca grandstand 0.7 m (on the road), most grandstands
  inside the fence line; marshal huts and every sign board also
  sat inside the fence (lat width/2+10.5..13.5 vs fence
  width/2+15.5).
- New pure `game/SceneryPlacement.java`: every structure is an
  oriented footprint (grandstand pavilions, pit building, tower,
  paddock, Wing/villa, marshal huts, sponsor/corner/distance/
  marshal sign boards, gantry/bridge supports) and must satisfy
  dense footprint sampling against the nearest centreline segment
  of the whole circuit: min distance > fence + 3 m. Failures
  relocate (shift along circuit / push back / flip side) in order
  of increasing displacement; none dropped on the real circuits.
  Gantry/bridge decks span over the track; supports behind fence.
  Distant ridge/headland/cliff bases are clearance-guarded too.
- Grandstands rebuilt as raised pavilions: plinth, six seating
  tiers stepping up away from the track, crowd texture + dots on
  the tiers, roof on posts, side cheeks, stair towers, front
  rail. Crowds exist only in these pavilions.
- Offline proof: `tools/render/SceneryClearanceRender.java`
  (top-down footprints, all four circuits).
- Headless tests: 2,370 PASS. Structures behind fence:
  Phillip Island 154 (min slack 0.44 m), Mugello 174 (0.07 m),
  Silverstone 178 (0.47 m), Laguna Seca 152 (0.50 m).

## v1.9.22 (versionCode 41) — crowd textures outside the fence perimeter

Justin feedback: on Phillip Island people still appeared within
the fence boundaries; move the textures outside the fence
perimeter.

- Audit finding: v1.9.21 pavilions were behind their local fence
  section (footprint > fence + 3 m from the whole centreline)
  but placed on the infield side — all six Phillip Island
  pavilions, five at Laguna Seca and one at Silverstone were
  inside the circuit loop, so crowds read as inside the fence
  perimeter. Also, crowd material 12 was mistakenly used for
  marshal-hut windows (all circuits) and the Silverstone Wing
  glass, painting people textures on buildings.
- `SceneryPlacement.insideTrackLoop` (ray casting on the
  centreline polygon); grandstand placement now requires
  outside-the-loop as well as behind-the-fence clearance, on
  all four circuits. Marshal/Wing glass is material 10 again;
  crowd material 12 exists only on pavilion tier risers and
  crowd dots.
- New `SceneryPlacement.crowdSurfaces` mirrors the renderer's
  crowd geometry (6 risers + 6 dot bounds per pavilion);
  headless tests dense-check all 72 crowd surfaces per circuit
  behind fence + margin and outside the perimeter, plus a
  source audit that material 12 has exactly two uses.
  Crowd min slack beyond fence+3 m: Phillip Island 6.58 m,
  Mugello 3.12 m, Silverstone 7.99 m, Laguna Seca 7.54 m.
- Offline proof: `tools/render/CrowdFenceRender.java`
  (Phillip Island top-down, crowd surfaces marked magenta).
- Headless tests: 2,400 PASS.

## v1.9.23 (versionCode 42) — all eight improvements

Justin: "Implement all of these."

1. **Ghost + time trial**: MODE button cycles Race / Time Trial /
   Championship. TT has no rivals; a translucent personal-best ghost
   (per circuit + generation, persisted) races you, with 3 sector
   splits and live delta vs PB sectors in the HUD and finish screen.
2. **Championship**: 8 rounds across all circuits, MotoGP points
   (25/20/16/13/11/10), standings vs five fictional rivals, trophy
   line at season end, NEXT ROUND from the finish screen, persisted.
3. **Bike setup** (SETUP button, per generation, persisted): tyre
   compound soft/medium/hard (grip vs wear), suspension -2..+2,
   gearing -2..+2 (top speed vs drive), brake bias -2..+2, presets
   Balanced/Grip/Top Speed/Wet/Custom. Factors feed BikeDynamics.
4. **Haptics + gyro settings** (SETTINGS): vibration on shifts,
   kerbs and crashes; gyro sensitivity 0.6-1.6 and deadzone
   0-0.15. Declares the VIBRATE permission (only permission).
5. **Dynamic weather + tyre wear/fuel + pit**: weather can change
   mid-race unless locked; wear (compound/slip/rain dependent) and
   14 L fuel degrade grip/power; PIT button arms a stop, triggered
   slow on the start straight, 6 s box, fresh tyres + fuel.
6. **Photo mode + replay**: pause -> PHOTO (drag orbit/height,
   SAVE PHOTO via PixelCopy to Pictures/MT09GP, no storage
   permission on API 29+, internal fallback) and REPLAY of the last
   recorded lap (play/pause/restart/exit) from pause or finish.
7. **Four new circuits**: Bathurst (6.213 km, 174 m elevation,
   Hell Corner to Murray's), Sepang (5.543 km), Jerez (4.423 km),
   Assen (4.542 km). Original spline layouts modelled on published
   length/corner sequence (tools/track/generate_new_circuits.py),
   fictional signage, same fence/crowd/tree clearance and racing
   line rules, tested. Elevation modelled, not surveyed.
8. **Performance HUD**: PERF HUD toggle shows live FPS + frame ms.

Headless tests: 2,434 PASS. Not yet verified on Justin's Fold.

## v1.9.24 (versionCode 43) — progression layer

Justin: "Add in those missing elements but don't make the daily
challenges too difficult."

- **Easy daily/weekly challenges** (MORE -> Challenges): 3 daily
  (60 XP) seeded by date, 3 weekly (150 XP). Targets like finish
  any race any position, ride 4-6 km, complete 2 laps, do a TT
  lap — one casual session, no win/podium ever required.
- **Unlock progression**: XP from finishes/PBs/challenges, licence
  levels Rookie->GP Licence, Dark Side suit (Lv2), pro setup range
  +-3 (Lv2), seasonal cups (Lv3), gold card frame (Lv4), Gold
  Champion suit (Lv5). No payment; existing content stays unlocked.
- **Leaderboards + ghost sharing** (MORE -> Leaderboards): local
  PB table per circuit/gen, weekly TT ladder vs simulated rivals
  (honestly no server), SHARE GHOST code via any app, IMPORT GHOST
  from clipboard code.
- **Seasonal events** (MORE -> Events): Dark Side Cup (Phillip
  Island cloudy), Wet Cup (Assen rain), Sprint Cup (Jerez 1 lap),
  TT Cup (Bathurst TT), rotating weekly offline calendar.
- **Free season pass**: 10 tiers from XP with named rewards,
  progress in MORE -> Progress. No purchase anywhere.
- **Sprint mode**: MODE cycles Race/TT/Championship/Sprint 1 lap.
- **Onboarding assists**: Full by default (+5% grip, racing line),
  Standard (+2%), Off — cycle in Progress.
- **Shareable result cards**: finish -> SHARE CARD renders a PNG
  card (position, circuit, best lap, licence, XP) to
  Pictures/MT09GP and shares it.
- Persisted progression/challenges/assists; headless tests 2,487.

## v1.9.25 (versionCode 44) — top 3

Justin: "Add the top 3."

1. **Rival personalities / close racing**: Falcon-9 aggressive
   defender, Viper-93 late braker, Comet-20 wet specialist,
   Turbo-1 slipstream charger, Storm-33 smooth metronome. Pack
   factor keeps fields together (capped, no teleport rubber-band),
   slipstream battles, last-lap charge, names shown pre-race.
2. **Forgiveness**: RW rewind/flashback button (3 per race, ~5 s,
   snapshots incl rivals), quick RESTART in pause, generous track
   limits default (off-track physics starts 3 m later; visual wall
   unchanged). Settings toggles persisted.
3. **Corner feedback**: every corner graded S/A/B/C/D vs racing-line
   apex speed + line accuracy, named corner toast with braking
   advice ("brake later/earlier", "tighten the line"), live sector
   delta bar, corner summary on finish screen.

Headless tests: 2,492 PASS.

## v1.9.26 (versionCode 45) — fix everything feasible

Justin: "Fix everything you can."

1. **Gen1-3 sculpt**: generation-separate radiator shrouds, frame
   spars, engine covers, muffler silhouettes. Blind side-view test:
   independent agent identified all four generations correctly
   (Gen3/Gen4 tentative). Ask-photo items documented in
   docs/AUDIT.md, not modelled blind.
2. **Reliability**: random-input fuzz across gens/weather/rewind
   (finite state), existing shader lint + fail-soft retained.
3. **Graphics**: denser foliage/hedgerows; baked contact-shadow
   grounding retained. True lightmaps deferred (dynamic weather).
4. **AI**: rival-rival slipstream added to pack racing.
5. **Controller**: gamepad analogue triggers (throttle/brake),
   left-stick lean with sensitivity, A/B throttle/brake, X rewind,
   Y camera, Start pause, R1/L1 shift.
6. **Instrumental music**: MUSIC button cycles VOCAL -> INST -> OFF;
   four packaged instrumental OGG renders of the same original
   tracks (previews in your_files/music-previews-v1.9.26).
7. **Tabbed menus**: GARAGE / RACE / SETTINGS tabs atop the menu.
8. **Career narrative**: five chapters tied to licence level with
   named-rival quotes (MORE -> Progress).
9. **Elevation**: Assen/Jerez/Sepang rescaled to declared published
   ranges (8/24/18 m); Bathurst 174.9 m. Modelled, not surveyed.
10. **Multiplayer**: real-time online needs a server/accounts/
    anti-cheat — not faked. Async ghost share + local ladders remain.

Headless tests: 2,496 PASS.

## v1.9.27 (versionCode 46) — responsive menus

Justin (Fold inner screen screenshot): menu text/buttons overlapped
everywhere; gameplay fine, menus only.

Root cause: menu text sized from height alone and every control drawn
at once under decorative tabs. On the near-square 2208x1840 inner
screen labels overflowed their buttons.

- `ui/MenuLayout.java` is now one aspect-aware layout engine (font
  unit from design width per breakpoint) driving both drawing and
  touch hitboxes; GARAGE / RACE / SETTINGS are real tabs with separate
  content, MODE + START always in the bottom bar, showcase caption
  clear of controls, drag-to-orbit only on the showcase area.
- Button/heading labels shrink to fit their rect (measured), never
  overflow. Overlays (setup/settings/more/challenges/progress/
  leaderboard/events/credits), pause, finish, photo and replay
  dialogs use the same responsive rects.
- Layouts tested headless for bounds + pairwise overlap + label fit
  at 2208x1840, 2400x1080, 1920x1080, 2560x1600, 1600x1200,
  1080x2400, 800x1280, 1280x800. Offline proof renders:
  your_files/MT09-v1.9.27-menu-fold-offline.png (3 tabs) and
  MT09-v1.9.27-menu-landscape-offline.png (bike placeholder; does
  not prove in-game GL). Race gameplay/HUD unchanged.

Headless tests: 2,578 PASS.

## v1.9.28 (versionCode 47) — Y-AMT auto, SP visuals, crowd-texture ground fix

Justin: "Yes. Also make visual differences to the SP models including
SP decals" (Yes = Y-AMT full auto shifting), plus screenshot of
colourful ground at Phillip Island in rain: "What's the colourful
stuff on the ground. Is that the audience texture?"

- **Gen4 Y-AMT full auto**: upshifts by throttle/RPM (8600 light /
  9400 mid / 10200 hard throttle), downshifts to the appropriate
  gear for the speed braking, coasting or cruising, sequential with
  blips, settles to 1st at a stop, never over-revs. Manual +/- tap
  is a 4 s temporary override like the real Y-AMT (safety redline /
  anti-lug shifts still fire), then auto resumes. Dash shows
  Y-AMT AUTO + AT pill; menu caption explains.
- **SP visuals (Gen3 + Gen4)**: gold KYB forks, Ohlins-style gold
  shock body/spring, gold calipers, readable SP decals on tank
  flank / tail / shroud (both sides, not mirrored), gold+blue slash
  livery stripes and tank-top stripe. Gen3 procedural mesh; Gen4
  VTX model gets gold fork recolour (existing) plus an SP overlay
  mesh (decals/stripes/gold shock spring/caliper accents) in menu,
  race and ghost; alternate Gen3/4 rivals are SP. SP part IDs are
  generation-specific in GenerationRegistry and leak-tested
  (never on Standard/Y-AMT or another generation). Offline proof:
  your_files/MT09-v1.9.28-sp-vs-standard-offline.png (flat-lit,
  Gen4 procedural + overlay; does not prove in-game GL/PBR).
- **Crowd texture on ground — yes, it was the audience texture, on
  grass geometry.** Root cause: the world-atlas shader flipped V
  (`uv.y = 1-uv.y`) but GLUtils.texImage2D uploads the bitmap top
  row at v=0, so atlas rows were inverted: grass (row 0) sampled
  the crowd tile (row 3) and gravel/kerb sampled the painted-line
  splatter (the white/black surface in the screenshot). Removed the
  flip in worldTile/worldPbrTile; grass/asphalt/gravel/kerb/crowd
  now sample their own tiles in all weather. Crowd material 12
  remains only on pavilion tier risers + crowd dots behind the
  fence outside the loop (source-audit + placement tests).

Headless tests: 2,594 PASS.

## v1.9.29 (versionCode 48) — rain lens, sun glare, extra scenery

- **Rain screen water**: sparse droplets/streaks on the lens in rain
  (10 at rest to 34 max at pace, alpha capped 0.30), speed-reactive
  streaking, cycling so the lens keeps clearing. Drawn under the
  HUD/controls so nothing is obscured; cockpit + chase.
- **Sun glare**: sunny only, when facing within ~55 degrees of the
  circuit sun; smooth ramp capped at 0.38 strength (no whiteout),
  warm radial glow + faint lens ghosts positioned by sun azimuth.
- **WEATHER FX toggle** in Settings (default on, persisted).
  Intensity caps in pure `WeatherFxModel`, headless-tested.
- **Extra scenery outside the fence**: 62 items per circuit, all
  8 circuits — 12 marquees/tents, 20 flag poles, 14 parked cars,
  8 campers/caravans, 8 picnic shelters. Placement via
  `SceneryPlacement.extraScenery`: every footprint behind fence +
  margin against the whole circuit and outside the circuit loop,
  grounded on terrain, dense-tested (min slack positive all
  circuits). Offline proof:
  your_files/MT09-v1.9.29-weather-scenery-offline.png (placement
  geometry + FX caps; does not prove in-game GL/lighting).

Headless tests: 2,607 PASS.

## v1.9.30 (versionCode 49) — HUD cleanup, fuel removed

Justin: "Remove it. Also remove that debugging text. Maybe remove
the fuel details and concept as I don't understand how it would
impact anything in a short 3 lap race"

- Sector delta bar removed (numeric S-sector delta kept in HUD line).
- DBG debug text removed from HUD (internal diagnostics retained).
- Fuel concept removed entirely: no HUD litres, consumption,
  engine limp factor or pit-for-fuel. Pit stop remains for fresh
  tyres; tyre wear kept. Authentic cluster fuel gauge retained as
  dash detail only.

Headless tests: 2,608 PASS.

## v1.9.31 (versionCode 50) — intro montage video

Justin: "Add in the video montage I just created in the other chat.
It should display after the splash screen loads and before the menu
displays"

- MT-09 evolution montage (22.6 s, Gen 1-4) plays after the splash
  and before the menu. Source 720x1280/8.4 MB optimised to
  540x960 H.264 + AAC, 2.3 MB, packaged as res/raw.
- Tap anywhere / TAP TO SKIP skips; decode error falls soft to the
  menu; pause/resume follows the activity lifecycle; menu music
  starts only after the intro; version label shown.
- 9:16 picture letterboxed (never stretched) on Fold inner,
  landscape and portrait. Settings toggle INTRO VIDEO (default on,
  persisted).

Headless tests: 2,611 PASS.

## v1.9.32 (versionCode 51) — engine louder, wind/road quieter

Justin: "Make the engine/exhaust sound louder as the road or wind
noise seems to be drowning it out"

- Packaged engine/exhaust loops 1.20 -> 1.65 (+2.8 dB); synth
  fallback engine x1.35 (+2.6 dB); exhaust preview +2.2 dB.
- Wind 0.50 -> 0.30 (-4.4 dB); tyre rolling bases cut
  ~4.4-5.0 dB (asphalt 0.16->0.09, grass 0.30->0.18,
  gravel 0.38->0.23); rain hiss -3.5 dB; kerb rumble -3.6 dB.
- Net engine-over-wind/road swing about 7 dB. Constants in pure
  `AudioMixModel`, headless-tested. Pops/blips, music ducking and
  E VOL unchanged; soft clipper still bounds the sum.
- Before/after preview:
  your_files/MT09-Mix-before-after-v1.9.32.mp3 (old mix, gap,
  new mix; same Akra loop + tyre + wind).

Headless tests: 2,613 PASS.

## v1.9.33 (versionCode 52) — turn arrow + Gen2 headlight rework

Justin: "Add a direction arrow towards the top of the screen
during racing to help the player know which way the upcoming
turn is. Rework the gen 2 headlight so it looks more like the
reference photos attached."

- Top-centre HUD pill during racing: 1-3 chevrons pointing the
  way the upcoming turn goes (more = sharper, teal/amber/red)
  plus metres to the corner (NOW when in it). Pure
  `TurnArrowModel` on centreline curvature (+ right), 450 m
  lookahead, all circuits/modes. Settings toggle TURN ARROW
  (default on, persisted).
- Gen2 headlight rebuilt from the reference photos: wide
  angular black mask covering the forks, slanted trapezoid
  twin eyes (tall at the nose, wedged outer) with recessed
  projectors + outer LED blocks, ribbed DRL strip under each
  eye, bolted central nose/brow panel, lower side winglet
  fins, black brow panel. Prior directions kept: 2/3 size,
  no flat front lens piece, no black ring, grey arches/circles
  stay removed. Blind front check: Yamaha MT-09 Gen 2
  (2017-2020), 85% confidence.
- Proof render (offline, flat-lit):
  your_files/MT09-v1.9.33-gen2-headlight-offline.png

Headless tests: 2,620 PASS.

## v1.9.34 (versionCode 53) — Gen2 eye height + Gen3 eyebrows

Justin: "Adjust the gen 2 headlight so they are the same height
across the length of each side instead of tapered a d taller
towards the centre." and "Remove the eye brows on the gen 3
headlight" and "The turn arrow is appearing too late".

- Gen2 eyes: top/bottom edges parallel, uniform 85 mm
  (pre-scale) height from centre nose to outer corner, no
  taper. Projector/outer LED/slats re-centred, eyebrow ridge
  and ribbed DRL strip parallel to the eye edges. Rest of the
  v1.9.33 rework unchanged (mask, nose panel, winglets, 2/3
  size, no flat lens/ring/arches/circles).
- Gen3 eyebrows removed: upper wing DRL pipes and brow panel
  above the lamp gone; projector, vertical DRL strips and
  cowl cheeks unchanged. Other generations untouched.
- Proof renders (offline, flat-lit):
  your_files/MT09-v1.9.34-gen2-headlight-offline.png and
  your_files/MT09-v1.9.34-gen3-headlight-offline.png
- Turn arrow earlier: speed-scaled lookahead 1000 m at a
  standstill to 1600 m at speed (was 450 m cap), so the next
  turn shows continuously with distance counting down, well
  before the braking zone.

Headless tests: 2,624 PASS.

## v1.9.35 (versionCode 54) — Gen2/Gen3 headlight gentle V

Justin: "Amend the gen 2 headlight so each side of the
headlight tilts in like a gentle v shape. Amend the gen 3
headlight so the side drl tilt in like a v shape"

- Gen2 eyes tilt in like a gentle V: inner ends 19 mm
  (pre-scale) lower than outer ends, uniform 85 mm height
  across each eye kept (v1.9.34). Projector, outer LED,
  slats, eyebrow ridge and ribbed DRL strip follow the
  tilted centreline. Mask, nose panel, winglets, 2/3 size
  and prior removals (flat lens/ring/arches/circles)
  unchanged.
- Gen3 side DRLs tilt in like a gentle V: lower ends
  closer to the centreline than upper ends, converging
  downward either side of the projector. Eyebrows stay
  removed (v1.9.34); projector and cheeks unchanged.
  Other generations untouched.
- Proof renders (offline, flat-lit):
  your_files/MT09-v1.9.35-gen2-headlight-old-vs-new-offline.png
  and MT09-v1.9.35-gen3-headlight-old-vs-new-offline.png

Headless tests: 2,626 PASS.

## v1.9.36 (versionCode 55) — Gen2 headlight 2/3 height

Justin: "Wow this is really good progress. One final tweak.
For the gen 2 headlight make it 2/3 the height"

- Whole Gen2 headlight assembly (mask, uniform-height
  V-tilted eyes, projectors, DRL strips, nose panel,
  winglets) scaled to 2/3 its v1.9.35 height about the
  lamp centre anchor: 287x160mm -> 287x107mm. Width, depth,
  centre height, gentle V tilt and uniform eye height
  kept; normals inverse-scaled for correct lighting.
  Other generations untouched.
- Proof render (offline, flat-lit):
  your_files/MT09-v1.9.36-gen2-headlight-old-vs-new-offline.png

Headless tests: 2,627 PASS.

## v1.9.37 (versionCode 56) — Gen2 headlight stronger V, eyes closer

Justin: "Gen 2 headlight looking better but it lost some of
the v angle. Make it slightly more v shaped and also move
both sides slightly more together"

- Gen2 eye inner-end drop increased 19mm -> 30mm pre-scale
  (restores/strengthens the V after the v1.9.36 height
  squash), each eye moved 12mm pre-scale closer to the
  centreline; projectors, outer LEDs, slats, brow ridges
  and DRL strips follow. 107mm headlight height and
  uniform eye height kept. Other generations untouched.
- Proof render (offline, flat-lit):
  your_files/MT09-v1.9.37-gen2-headlight-old-vs-new-offline.png

Headless tests: 2,628 PASS.

## v1.9.38 (versionCode 57) — Gen2 headlight more V, eyes closer again

Justin: "Make it a bit more v shaped again and slightly
closer together again please"

- Same increment again: Gen2 eye inner-end drop 30mm ->
  41mm pre-scale (V rotation 11deg -> 15deg), each eye a
  further 12mm pre-scale closer to the centreline
  (inner x 0.026 -> 0.014, outer 0.183 -> 0.171);
  projectors, outer LEDs, slats, brow ridges and DRL
  strips follow. 107mm headlight height and uniform
  eye height kept. Other generations untouched.
- Proof render (offline, flat-lit):
  your_files/MT09-v1.9.38-gen2-headlight-old-vs-new-offline.png

Headless tests: 2,628 PASS.

## v1.9.39 (versionCode 58) — finish audio fade + off-track drag

Justin: engine sound stuck after finishing, fade out quickly;
off-track deceleration grass 10%/500ms, gravel/dirt 20%/500ms,
other off-track 15%/500ms, capped at 60 km/h.

- FINISH phase no longer keeps the engine running at frozen
  finish rpm; engine-off fade tau 0.18s -> 0.12s. Results/quit
  transitions already stopped it.
- Off-track surface drag (beyond road edge; kerb/paved runoff
  counts as "other"): multiplicative (1-rate)^(dt/0.5), drag
  alone never forces below 60 km/h and does not apply at or
  under 60 km/h, so accelerating back is unimpeded; braking
  can still go below. Composes with v1.9.8 half drive accel /
  double braking off track. From 180 km/h coasting: grass
  145.8 (1s) / 118.1 (2s), gravel 115.2 / 73.7, other
  130.1 / 94.0 km/h.

Headless tests: 2,631 PASS.

## v1.9.40 (versionCode 59) — sunny sky, headlight beam, night mode

Justin: sunny sky grey/overcast with no sun or cloud detail;
headlight beam wider with a better lighting model; add a night
weather mode with trackside lighting.

- Sunny sky: saturated blue gradient, larger sun disc + corona,
  bright white cloud deck; packaged sky panorama mix cut for
  sunny (0.80 -> 0.22, it was greying the sky). Cloudy/rain
  keep their greyer looks; sun glare cap unchanged.
- Headlight beam: wide elliptical hotspot+spill cone (38 m,
  13.6 m wide at the end) with ring alpha falloff, plus an
  elliptical road illumination pool ahead of the bike; per-gen
  lamp height/offset, player + rivals, alpha by weather
  (night 0.34, rain 0.20, cloudy 0.12, sunny 0.045).
- NIGHT weather: selectable in the menu weather cycle and 15%
  of random rolls; dynamic mid-race changes stay within day
  weathers. Dark blue sky, stars, moon, floodlight poles every
  ~100 m alternating sides on all 8 circuits (36-62 per track,
  behind the fence), emissive lamp heads, light pools on the
  road, illuminated signage, menu preview goes night too.
  Dry night grip/physics = sunny (handling 1.10, engine 0.95,
  brake 1.00, dry surface).
- Proof render (offline): your_files/MT09-v1.9.40-sky-night-offline.png

Headless tests: 2,634 PASS.

## v1.9.41 (versionCode 60) — track shape audit/fix

Justin: check track map shapes against official maps, fix if wrong.
Phillip Island/Mugello/Silverstone/Laguna Seca were already OSM
centrelines and correct. Bathurst/Sepang/Jerez/Assen were generic
v1.9.23 splines; Sepang/Jerez/Assen actually ran counter-clockwise
(mirrored vs official clockwise) and Bathurst was mislabelled.
All four rebuilt from OpenStreetMap centrelines (ODbL) in
tools/tracks/generate_tracks.py, scaled to published lengths
(6.213/5.543/4.423/4.542 km), correct directions, corner
names/directions, pit sides (Sepang left, Assen right), fictional
signage kept, fallback silhouettes updated. Detail + sources in
docs/AUDIT.md. Proof (offline):
your_files/MT09-v1.9.41-track-shapes-offline.png

Headless tests: 2,636 PASS.

## v1.9.42 (versionCode 61) — free soundtrack, beam cone removed, tail glow

Soundtrack replaced with free-licensed racing music, packaged in
APK, loudness-matched (-16 LUFS), silence-trimmed, authors credited
in now-playing, in-game credits and here:
- "Exhilarate" by Kevin MacLeod (incompetech.com), CC BY 4.0
  https://creativecommons.org/licenses/by/4.0/
  source https://incompetech.com/music/royalty-free/index.html?isrc=USUAN1300028
- "Pixel Sprinter" by Zane Little Music, CC0 1.0
  https://creativecommons.org/publicdomain/zero/1.0/
  source https://opengameart.org/node/155943
- "Volatile Reaction" by Kevin MacLeod (incompetech.com), CC BY 4.0
  source https://incompetech.com/music/royalty-free/index.html?isrc=USUAN1400039
- "Technological Messup" by Centurion_of_war, CC0 1.0
  source https://opengameart.org/node/117317
Changes to CC BY tracks: trimmed, loudness-normalised, re-encoded
OGG. All instrumental (VOCAL/INST both play these).

Headlight: artificial volumetric cone removed entirely; road
illumination pool beam pattern kept and slightly strengthened.
Tail light: dim running light, brightens on braking (player +
rivals by deceleration), red glow pool on ground behind bike,
stronger at night/rain, no cone.

## v1.9.43 (versionCode 62) — smooth track render

Justin: turns should look smoother/more rounded, not a series of
many angles. Shipped OSM centrelines are 10 m polylines; now
Catmull-Rom resampled through the original points at ~2 m in
TrackData.smoothResample (road/kerbs/banks/gravel/racing line/
minimap all read the same dense centreline; minimap round joins).
Measured: worst heading step 35.0 -> 8.5 deg, max deviation from
v1.9.41 official shapes 0.61 m, length change <2.5 m per circuit.
Index windows (curvature, racing line, kerb/skid patterns,
nearest-segment hint) scaled to metres; terrain/scenery scans
two-level coarse-reject + dense-exact so world-build cost and
clearance/cap accuracy are unchanged (brute-force tested).

Headless tests: 2,652 PASS.
Proof (offline): your_files/MT09-v1.9.43-smooth-track-offline.png
