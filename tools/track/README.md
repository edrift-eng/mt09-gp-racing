# Circuit generation pipeline

Stages, as shipped in the game (`TrackData` + `GlRenderer.buildWorld`)
and mirrored offline by `TrackPipeline.java` for regeneration and
validation:

1. **Ingest** GPS/OpenStreetMap centreline JSON
   (`app/src/main/assets/tracks/<id>.json`, OSM contributors, ODbL;
   Mini Skyline reference credited in-game). Points are `[x, z, y]`
   metres, de-duplicated and closed.
2. **Smooth** into a closed Catmull-Rom spline, arc-length
   parameterised (~8 m samples offline; game samples by cumulative
   distance with tangent/curvature per point).
3. **Generate** per-sample track width, elevation (modelled profile),
   camber (bank into corner, capped ±0.06) and signed curvature.
   Curvature feeds the racing line, AI speed profile, surface grip
   and lean model.
4. **Extrude** the road mesh ribbon with normals/UVs and road-shader
   attributes (rubbered line, damp patches, wet reflection, skid
   decals, tyre marbles offline).
5. **Place** along spline frames: kerbs on corner sections, gravel
   traps outside fast corners, guardrail barriers + debris fencing,
   fictional sponsor billboards and corner boards, flag marshal
   posts, pit buildings/grandstands/landmarks (Phillip Island pit
   tower, Mugello villa, Silverstone Wing, Laguna bridge), grounded
   venue-varied trees and surrounding terrain (coast/headlands,
   Tuscan hills, airfield flatlands, oak hills).

## Validate

```sh
javac -d /tmp/track tools/track/TrackPipeline.java
for t in phillip_island mugello silverstone laguna_seca; do
  java -cp /tmp/track TrackPipeline app/src/main/assets/tracks/$t.json 13
done
```

Reports closed loop, length, curvature/camber bounds, elevation
change, road mesh size, furniture placement counts and finite checks.
See `docs/AUDIT.md` for lengths vs official figures.
