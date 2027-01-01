package com.edrift.mt09gp.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Building / grandstand / crowd / signage placement with a hard
 * behind-the-fence guarantee (v1.9.21, Justin: "On some tracks
 * the buildings are appearing on the track. Make sure they are
 * behind the fence. Also some visual assets look like crowds of
 * people. Make sure they are behind the fence in a raised
 * pavilion rather than flat on the ground within the track
 * boundaries").
 *
 * Root cause: structures were placed at a lateral offset from ONE
 * centreline section with no check against the rest of the
 * circuit, and grandstands/towers/paddock blocks were axis-aligned
 * boxes. At hairpins and infield loops another section passed
 * through them (simulated footprint minimum distance to the
 * centreline: Laguna Seca grandstand at 0.7 m — literally on the
 * road — and most grandstands inside the fence line). Marshal
 * huts and every sign board also sat inside the fence
 * (lat width/2+10.5..13.5 vs fence at width/2+15.5).
 *
 * Every placed item is an oriented footprint (halfLen along the
 * track tangent, halfDepth across) and must satisfy, sampled
 * densely over the whole footprint against the nearest centreline
 * segment of the WHOLE circuit:
 *   minDistance > fenceDistance(width) + MARGIN
 * i.e. the entire footprint is behind the debris fence.
 * Candidates that fail are relocated (shift along the circuit,
 * push further back, flip side where that makes sense) in order
 * of increasing displacement; an item is only dropped if no clear
 * spot exists (tests assert none are dropped on the real
 * circuits). Gantry/bridge decks span OVER the track by design;
 * their supports are placed behind the fence like everything
 * else. Crowds live only in the raised grandstand pavilions.
 *
 * Pure Java so the headless tests and the offline proof render
 * exercise the exact shipped placement.
 */
public final class SceneryPlacement {
    /** Debris fence / Armco line, metres beyond the road edge. */
    public static final float FENCE_OFFSET = 15.5f;
    /** Extra metres behind the fence for every footprint. */
    public static final float MARGIN = 3.0f;

    public static final int GRANDSTAND = 0, PIT_BUILDING = 1, TOWER = 2,
            PADDOCK = 3, WING = 4, VILLA = 5, MARSHAL = 6,
            SIGN_SPONSOR = 7, SIGN_CORNER = 8, SIGN_DISTANCE = 9,
            SIGN_MARSHAL = 10, GANTRY_SUPPORT = 11, BRIDGE_SUPPORT = 12,
            FLOODLIGHT = 19,
            CROWD_SURFACE = 13, TENT = 14, FLAG_POLE = 15,
            PARKED_VEHICLE = 16, CAMPER = 17, PICNIC_SHELTER = 18;

    private SceneryPlacement() {}

    /** One placed structure: oriented footprint + draw parameters. */
    public static final class Item {
        public int kind;
        public int index;       // slot within its kind
        public float s;         // arc length of the placement section
        public int side;        // +1 right of travel, -1 left
        public float lat;       // signed lateral of the centre
        public float cx, cz;    // centre, world metres
        public float tx, tz;    // unit tangent (length axis)
        public float halfLen;   // footprint half-length along tangent
        public float halfDepth; // footprint half-depth across
        public float aux1;      // sign width / paddock length
        public float aux2;      // sign height / distance-board metres
        public float minDist;   // footprint min distance to centreline

        /** Right-of-travel unit vector. */
        public float rx() { return -tz; }
        public float rz() { return tx; }

        /** World point at (along, across) in footprint space;
         *  across is signed right-of-travel metres. */
        public float wx(float along, float across) {
            return cx + tx * along + rx() * across;
        }
        public float wz(float along, float across) {
            return cz + tz * along + rz() * across;
        }
    }

    /** Fence line distance from the centreline. */
    public static float fenceDistance(TrackData t) {
        return t.width * 0.5f + FENCE_OFFSET;
    }

    /** Every footprint point must be further than this. */
    public static float requiredDistance(TrackData t) {
        return fenceDistance(t) + MARGIN;
    }

    /** Distance from (x,z) to the nearest centreline segment,
     *  with a bounding-box reject so dense footprint sampling
     *  stays cheap during world build. */
    public static float distanceToTrack(TrackData t, float x, float z) {
        int n = t.count();
        float best2 = Float.MAX_VALUE;
        // v1.9.43 two-level: coarse bbox reject (expanded 1 m for
        // spline deviation), exact dense subsegments near best.
        for (int i = 0; i < n; i += t.coarseStep) {
            int j = (i + t.coarseStep) % n;
            float ax = t.x[i], az = t.z[i], bx = t.x[j], bz = t.z[j];
            float best = (float) Math.sqrt(best2) + 1f;
            if (x < Math.min(ax, bx) - best || x > Math.max(ax, bx) + best
                    || z < Math.min(az, bz) - best
                    || z > Math.max(az, bz) + best) continue;
            for (int k = 0; k < t.coarseStep; k++) {
                int a = (i + k) % n, b = (i + k + 1) % n;
                float px0 = t.x[a], pz0 = t.z[a];
                float vx = t.x[b] - px0, vz = t.z[b] - pz0;
                float len2 = vx * vx + vz * vz;
                float f = len2 < 1e-6f ? 0f
                        : ((x - px0) * vx + (z - pz0) * vz) / len2;
                f = Math.max(0f, Math.min(1f, f));
                float dx = x - (px0 + vx * f), dz = z - (pz0 + vz * f);
                float d2 = dx * dx + dz * dz;
                if (d2 < best2) best2 = d2;
            }
        }
        return (float) Math.sqrt(best2);
    }

    /** Minimum centreline distance over a dense footprint grid
     *  (step <= ~2.5 m, edges included). */
    public static float footprintMinDistance(TrackData t, float cx, float cz,
                                             float tx, float tz,
                                             float halfLen, float halfDepth) {
        float rx = -tz, rz = tx;
        int nl = Math.max(1, (int) Math.ceil(halfLen * 2f / 2.5f));
        int nd = Math.max(1, (int) Math.ceil(halfDepth * 2f / 2.5f));
        float min = Float.MAX_VALUE;
        for (int i = 0; i <= nl; i++) {
            float along = -halfLen + 2f * halfLen * i / nl;
            for (int j = 0; j <= nd; j++) {
                float across = -halfDepth + 2f * halfDepth * j / nd;
                float d = distanceToTrack(t,
                        cx + tx * along + rx * across,
                        cz + tz * along + rz * across);
                if (d < min) min = d;
                if (min <= requiredDistance(t)) return min; // early out
            }
        }
        return min;
    }

    public static boolean clearOfTrack(TrackData t, Item it) {
        return footprintMinDistance(t, it.cx, it.cz, it.tx, it.tz,
                it.halfLen, it.halfDepth) > requiredDistance(t);
    }

    /** Point/tangent at arc length s, signed lateral lat
     *  (right of travel is (-tz, tx), as in the renderer). */
    private static void pointAt(TrackData t, float s, float lat,
                                float[] smp, float[] out) {
        t.sample(s, smp);
        out[0] = smp[0] + (-smp[4]) * lat;
        out[1] = smp[2] + smp[3] * lat;
        out[2] = smp[3];
        out[3] = smp[4];
    }

    private static boolean inSea(TrackData t, float z) {
        return t.theme == 0 && z > 500f; // Bass Strait, Phillip Island
    }

    /** True when (x,z) is inside the circuit loop (infield).
     *  Crowd pavilions must be outside this perimeter as well as
     *  behind the fence: an infield stand is behind its local
     *  fence section but still reads as people inside the fence
     *  boundary (Justin, Phillip Island v1.9.21). Ray casting on
     *  the centreline polygon. */
    public static boolean insideTrackLoop(TrackData t, float x, float z) {
        boolean inside = false;
        int n = t.count();
        for (int i = 0, j = n - 1; i < n; j = i++) {
            float xi = t.x[i], zi = t.z[i], xj = t.x[j], zj = t.z[j];
            if ((zi > z) != (zj > z)) {
                float xAt = xi + (z - zi) * (xj - xi) / (zj - zi);
                if (x < xAt) inside = !inside;
            }
        }
        return inside;
    }

    /**
     * Place one footprint at the preferred (s, side, lat), relocating
     * in order of increasing displacement until the whole footprint
     * is behind the fence. Returns null only if nothing clears.
     */
    private static Item place(TrackData t, int kind, int index,
                              float s, int side, float lat,
                              float halfLen, float halfDepth,
                              boolean allowFlip, float aux1, float aux2) {
        return place(t, kind, index, s, side, lat, halfLen, halfDepth,
                allowFlip, aux1, aux2, false);
    }

    private static Item place(TrackData t, int kind, int index,
                              float s, int side, float lat,
                              float halfLen, float halfDepth,
                              boolean allowFlip, float aux1, float aux2,
                              boolean requireOutsideLoop) {
        float[] smp = new float[7];
        float[] p = new float[4];
        float[] boosts = {0, 4, 8, 12, 18, 26, 36, 50, 70, 95, 125, 160};
        float[] shifts = {0, 15, -15, 35, -35, 70, -70, 120, -120,
                200, -200, 320, -320};
        // Candidate list sorted by displacement cost.
        float[][] cand = new float[boosts.length * shifts.length * 2][4];
        int nc = 0;
        for (int flip = 0; flip < 2; flip++) {
            if (flip == 1 && !allowFlip) continue;
            for (float boost : boosts) {
                for (float shift : shifts) {
                    cand[nc][0] = boost * 1.2f + Math.abs(shift)
                            + (flip == 1 ? 80f : 0f);
                    cand[nc][1] = flip;
                    cand[nc][2] = boost;
                    cand[nc][3] = shift;
                    nc++;
                }
            }
        }
        java.util.Arrays.sort(cand, 0, nc,
                (a, b) -> Float.compare(a[0], b[0]));
        for (int c = 0; c < nc; c++) {
            int sd = cand[c][1] == 1 ? -side : side;
            float ss = s + cand[c][3];
            float ll = sd * (lat + cand[c][2]);
            pointAt(t, ss, ll, smp, p);
            if (inSea(t, p[1])) continue;
            if (requireOutsideLoop && insideTrackLoop(t, p[0], p[1]))
                continue;
            float min = footprintMinDistance(t, p[0], p[1], p[2], p[3],
                    halfLen, halfDepth);
            if (min <= requiredDistance(t)) continue;
            Item it = new Item();
            it.kind = kind; it.index = index;
            it.s = ss; it.side = sd; it.lat = ll;
            it.cx = p[0]; it.cz = p[1]; it.tx = p[2]; it.tz = p[3];
            it.halfLen = halfLen; it.halfDepth = halfDepth;
            it.aux1 = aux1; it.aux2 = aux2;
            it.minDist = min;
            return it;
        }
        return null;
    }

    private static void add(List<Item> out, Item it) {
        if (it != null) out.add(it);
    }

    /** Raised crowd pavilions (grandstands) around the circuit. */
    public static List<Item> grandstands(TrackData t) {
        List<Item> out = new ArrayList<Item>();
        float[] fracs = {0.02f, 0.18f, 0.38f, 0.58f, 0.78f, 0.93f};
        for (int i = 0; i < fracs.length; i++) {
            float frac = fracs[i];
            int side = (frac * 10 % 2 < 1) ? 1 : -1;
            if (frac < 0.05f) side = (int) -t.pitSide;
            // Roof is 47 x 16 m; footprint covers roof + stairs.
            // Crowds outside the fence PERIMETER: no infield stands.
            add(out, place(t, GRANDSTAND, i, frac * t.length, side,
                    t.width / 2 + 34f, 23.5f, 8f, true, 0, 0, true));
        }
        return out;
    }

    /** Every surface the renderer paints with the crowd material
     *  (material 12): the six tier risers and the bounding box of
     *  the crowd dots on each tier, per pavilion. Geometry here
     *  mirrors GlRenderer.buildGrandstands exactly so tests can
     *  dense-check crowd triangles, not just the stand footprint.
     *  Crowd material must not be used anywhere else (v1.9.22:
     *  marshal-hut windows and the Silverstone Wing glass were
     *  mistakenly material 12 and showed people textures). */
    public static List<Item> crowdSurfaces(TrackData t) {
        List<Item> out = new ArrayList<Item>();
        for (Item stand : grandstands(t)) {
            float front = -stand.side; // toward the track
            for (int tier = 0; tier < 6; tier++) {
                float across = front * (5.6f - tier * 2.05f);
                // tier riser: 43 x 0.35 m at across + front*0.9
                Item riser = new Item();
                riser.kind = CROWD_SURFACE;
                riser.index = stand.index * 12 + tier * 2;
                riser.s = stand.s; riser.side = stand.side;
                riser.cx = stand.wx(0, across + front * 0.9f);
                riser.cz = stand.wz(0, across + front * 0.9f);
                riser.tx = stand.tx; riser.tz = stand.tz;
                riser.halfLen = 21.5f; riser.halfDepth = 0.175f;
                riser.minDist = footprintMinDistance(t, riser.cx,
                        riser.cz, riser.tx, riser.tz,
                        riser.halfLen, riser.halfDepth);
                out.add(riser);
                // crowd dots bounding box: along +-20.5 (+0.21 dot),
                // 0.42 m deep centred on the tier
                Item dots = new Item();
                dots.kind = CROWD_SURFACE;
                dots.index = stand.index * 12 + tier * 2 + 1;
                dots.s = stand.s; dots.side = stand.side;
                dots.cx = stand.wx(0, across);
                dots.cz = stand.wz(0, across);
                dots.tx = stand.tx; dots.tz = stand.tz;
                dots.halfLen = 20.71f; dots.halfDepth = 0.21f;
                dots.minDist = footprintMinDistance(t, dots.cx,
                        dots.cz, dots.tx, dots.tz,
                        dots.halfLen, dots.halfDepth);
                out.add(dots);
            }
        }
        return out;
    }

    /** Pit building, control tower, paddock blocks and the venue
     *  landmark building (Wing / villa). Pit side is fixed. */
    public static List<Item> pits(TrackData t) {
        List<Item> out = new ArrayList<Item>();
        int side = (int) t.pitSide;
        // Footprint covers the 158 x 22 m roofline variant too.
        add(out, place(t, PIT_BUILDING, 0, 40f, side,
                t.width / 2 + 26f, 79f, 11f, false, 0, 0));
        add(out, place(t, TOWER, 0, -30f, side,
                t.width / 2 + 24f, 7f, 7f, false, 0, 0));
        Random rng = new Random(99); // same sizes/laterals as before
        for (int i = 0; i < 12; i++) {
            float lat = t.width / 2 + 58f + rng.nextFloat() * 30f;
            float len = 22f + rng.nextFloat() * 14f;
            add(out, place(t, PADDOCK, i, -140f + i * 34f, side,
                    lat, len / 2, 7f, false, len, 0));
        }
        if (t.theme == 2) { // Silverstone Wing, 210 m, roof depth 30
            add(out, place(t, WING, 0, 180f, side,
                    t.width / 2 + 34f, 105f, 15f, false, 0, 0));
        } else if (t.theme == 1) { // Mugello villa + tower
            add(out, place(t, VILLA, 0, -220f, side,
                    t.width / 2 + 95f, 25f, 14f, false, 0, 0));
        }
        return out;
    }

    /** Flag marshal huts, behind the fence. */
    /** Trackside floodlight poles (v1.9.40 night mode): every
     *  ~100 m alternating sides, behind the fence with the same
     *  whole-circuit clearance guarantee as other scenery. */
    public static List<Item> floodlights(TrackData t) {
        List<Item> out = new ArrayList<Item>();
        int count = Math.max(24, (int) (t.length / 100f));
        for (int i = 0; i < count; i++) {
            float s = t.length * i / count;
            int side = (i % 2 == 0) ? 1 : -1;
            Item it = place(t, FLOODLIGHT, i, s, side,
                    side * (t.width / 2 + 19f), 1.2f, 1.2f,
                    true, 0, 0);
            if (it != null) out.add(it);
        }
        return out;
    }

    public static List<Item> marshalPosts(TrackData t) {
        List<Item> out = new ArrayList<Item>();
        float[] smp = new float[7];
        int post = 0;
        for (float s = 220f; s < t.length; s += 430f, post++) {
            t.sample(s, smp);
            int side = smp[5] >= 0 ? -1 : 1; // outside of the corner
            if (post % 3 == 2) side = -side;
            add(out, place(t, MARSHAL, post, s, side,
                    t.width / 2 + 18f, 2.6f, 1.7f, true, 0, 0));
        }
        return out;
    }

    /** Sponsor / corner / distance / marshal sign boards, all
     *  behind the fence. aux1 = board width, aux2 = board height
     *  (distance boards: aux2 = metres). */
    public static List<Item> signs(TrackData t) {
        List<Item> out = new ArrayList<Item>();
        int boards = 52;
        for (int i = 0; i < boards; i++) {
            float s = i / (float) boards * t.length + 24f;
            int side = i % 2 == 0 ? 1 : -1;
            boolean big = i % 6 == 0;
            float w = big ? 16f : 10f + (i % 3) * 1.5f;
            float h = big ? 2.8f : 1.9f;
            add(out, place(t, SIGN_SPONSOR, i, s, side,
                    t.width / 2 + 18f, w / 2, 0.4f, true, w, h));
        }
        for (int i = 0; i < t.cornerFrac.length; i++) {
            float s = t.cornerFrac[i] * t.length;
            add(out, place(t, SIGN_CORNER, i, s, 1,
                    t.width / 2 + 18f, 4.5f, 0.4f, true, 9f, 1.5f));
            int[] dists = {300, 200, 100, 50};
            for (int d = 0; d < dists.length; d++) {
                add(out, place(t, SIGN_DISTANCE, i * 4 + d,
                        s - dists[d], 1, t.width / 2 + 17.5f,
                        1.2f, 0.4f, true, 2.4f, dists[d]));
            }
        }
        int post = 0;
        for (float s = 220f; s < t.length; s += 430f, post++) {
            add(out, place(t, SIGN_MARSHAL, post, s, -1,
                    t.width / 2 + 18f, 2.5f, 0.4f, true, 5f, 1.1f));
        }
        return out;
    }

    /** Start-gantry supports (deck spans over the track). */
    public static List<Item> gantrySupports(TrackData t) {
        List<Item> out = new ArrayList<Item>();
        for (int side = -1; side <= 1; side += 2) {
            add(out, place(t, GANTRY_SUPPORT, side < 0 ? 0 : 1, 2f, side,
                    t.width / 2 + 18f, 0.6f, 0.6f, false, 0, 0));
        }
        return out;
    }

    /** Laguna Seca bridge supports (deck spans over the track). */
    public static List<Item> bridgeSupports(TrackData t) {
        List<Item> out = new ArrayList<Item>();
        if (t.theme != 3) return out;
        float bs = t.length * 0.55f;
        for (int side = -1; side <= 1; side += 2) {
            add(out, place(t, BRIDGE_SUPPORT, side < 0 ? 0 : 1, bs, side,
                    t.width / 2 + 18f, 0.9f, 0.9f, false, 0, 0));
        }
        return out;
    }


    /**
     * Extra spectator-area scenery (v1.9.29, Justin: "more scenery
     * assets outside of the fence so it's more visually
     * appealing"): marquees/tents, flag poles, parked cars,
     * campers/caravans and picnic shelters. Every footprint must
     * clear the whole circuit behind fence + margin AND sit
     * outside the circuit loop, same hard rule as crowd pavilions.
     */
    public static List<Item> extraScenery(TrackData t) {
        List<Item> out = new ArrayList<Item>();
        // marquees / tents in spectator areas
        for (int i = 0; i < 12; i++) {
            float frac = (i + 0.5f) / 12f;
            int side = i % 2 == 0 ? 1 : -1;
            add(out, placeExtra(t, TENT, i, frac * t.length, side,
                    t.width / 2 + 38f + (i % 3) * 9f,
                    6f, 4f, true, 0, 0, true));
        }
        // tall flag poles lining spectator banks
        for (int i = 0; i < 20; i++) {
            float frac = i / 20f + 0.013f;
            int side = i % 2 == 0 ? -1 : 1;
            add(out, placeExtra(t, FLAG_POLE, i, frac * t.length, side,
                    t.width / 2 + 26f, 0.4f, 0.4f, true, 0, 0, true));
        }
        // parked cars in outer car parks
        for (int i = 0; i < 14; i++) {
            float frac = (i + 0.25f) / 14f;
            int side = i % 2 == 0 ? 1 : -1;
            add(out, placeExtra(t, PARKED_VEHICLE, i, frac * t.length, side,
                    t.width / 2 + 48f + (i % 4) * 7f,
                    2.3f, 1.0f, true, 0, 0, true));
        }
        // campers / caravans further out
        for (int i = 0; i < 8; i++) {
            float frac = (i + 0.7f) / 8f;
            int side = i % 2 == 0 ? -1 : 1;
            add(out, placeExtra(t, CAMPER, i, frac * t.length, side,
                    t.width / 2 + 62f + (i % 3) * 11f,
                    3.6f, 1.3f, true, 0, 0, true));
        }
        // picnic shelters
        for (int i = 0; i < 8; i++) {
            float frac = (i + 0.1f) / 8f;
            int side = i % 2 == 0 ? 1 : -1;
            add(out, placeExtra(t, PICNIC_SHELTER, i, frac * t.length, side,
                    t.width / 2 + 33f + (i % 2) * 8f,
                    3.2f, 2.2f, true, 0, 0, true));
        }
        return out;
    }


    /** Extra-scenery placement with a circuit-wide retry: if the
     *  preferred spot cannot clear fence + outside-loop (tight
     *  infield geometry, e.g. Silverstone), scan other fractions
     *  around the lap before giving up, so counts stay full. */
    private static Item placeExtra(TrackData t, int kind, int index,
                                   float s, int side, float lat,
                                   float halfLen, float halfDepth,
                                   boolean allowFlip, float aux1,
                                   float aux2, boolean outside) {
        Item it = place(t, kind, index, s, side, lat, halfLen,
                halfDepth, allowFlip, aux1, aux2, outside);
        if (it != null) return it;
        for (int k = 1; k <= 24 && it == null; k++) {
            float ss = s + k * t.length / 24f;
            it = place(t, kind, index, ss, side, lat + 20f, halfLen,
                    halfDepth, allowFlip, aux1, aux2, outside);
        }
        return it;
    }

    /** Every structure the renderer places, for tests/proof. */
    public static List<Item> all(TrackData t) {
        List<Item> out = new ArrayList<Item>();
        out.addAll(grandstands(t));
        out.addAll(pits(t));
        out.addAll(marshalPosts(t));
        out.addAll(signs(t));
        out.addAll(gantrySupports(t));
        out.addAll(bridgeSupports(t));
        out.addAll(extraScenery(t));
        return out;
    }

    public static String kindName(int kind) {
        switch (kind) {
            case GRANDSTAND: return "grandstand";
            case PIT_BUILDING: return "pit-building";
            case TOWER: return "tower";
            case PADDOCK: return "paddock";
            case WING: return "wing";
            case VILLA: return "villa";
            case MARSHAL: return "marshal";
            case SIGN_SPONSOR: return "sponsor-sign";
            case SIGN_CORNER: return "corner-sign";
            case SIGN_DISTANCE: return "distance-sign";
            case SIGN_MARSHAL: return "marshal-sign";
            case GANTRY_SUPPORT: return "gantry-support";
            case BRIDGE_SUPPORT: return "bridge-support";
            case CROWD_SURFACE: return "crowd-surface";
            case TENT: return "tent";
            case FLAG_POLE: return "flag-pole";
            case PARKED_VEHICLE: return "parked-vehicle";
            case CAMPER: return "camper";
            case PICNIC_SHELTER: return "picnic-shelter";
            default: return "kind" + kind;
        }
    }
}
