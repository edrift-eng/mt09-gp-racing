package com.edrift.mt09gp.game;

/** Ground height beside the circuit: bank falls from track level to the
 *  flat infield plane. Single source of truth for terrain mesh, trees,
 *  grandstands and pits so nothing floats. Pure Java, headless-testable.
 *
 *  v1.9.3: terrain is a single-valued heightfield of distance to the
 *  nearest centreline segment (heightAt). The previous outer-terrain
 *  ribbons extended 300 m from every sample at that section's
 *  elevation, so sheets from higher sections overlapped and covered
 *  lower road (measured: 29/445 Phillip Island centreline points had
 *  a distant terrain sheet above road level) — the track
 *  "disappearing" under grass. A heightfield cannot sheet over road. */
public final class TerrainProfile {
    public static final float PLANE_Y = -0.4f;
    public static final float BANK_END = 22f;   // lateral metres
    public static final float BANK_DROP = 2.6f;
    /** Lateral distance where terrain reaches the flat plane. */
    public static final float PLANE_AT = 70f;
    /** v1.9.4 grass patches: the 9 m heightfield grid was coarser
     *  than the 13 m road, so triangles interpolating between
     *  vertices beside/up-slope of the road poked through the
     *  asphalt (simulated worst +0.35 m Phillip Island, +0.76 m
     *  Laguna). Finer grid, deeper clearance under the road, a
     *  height cap near the corridor, and no terrain triangles in
     *  the corridor at all (road/kerb/bank ribbons cover it). */
    public static final float GRID_STEP = 4.5f;
    public static final float ROAD_CLEARANCE = 0.35f;
    /** Skip heightfield triangles with a vertex this close (m
     *  beyond the road edge) to the centreline corridor. */
    public static final float CORRIDOR_SKIP = 5.0f;

    private TerrainProfile() {}

    /** Ground Y at lateral distance latAbs from centreline, track at trackY. */
    public static float groundY(float trackY, float latAbs) {
        return groundY(trackY, latAbs, 6.5f);
    }

    /** Flat across the road, then bank down to BANK_END (matches the
     *  rendered bank ribbon, which starts at the track edge), then
     *  blend to the plane by PLANE_AT. */
    public static float groundY(float trackY, float latAbs, float halfWidth) {
        trackY = Math.max(trackY, PLANE_Y);
        float lat = Math.abs(latAbs);
        if (lat <= halfWidth) return trackY;
        if (lat <= BANK_END) {
            float t = (lat - halfWidth) / Math.max(1f, BANK_END - halfWidth);
            return Math.max(trackY - BANK_DROP * t * t, PLANE_Y);
        }
        float bankY = Math.max(trackY - BANK_DROP, PLANE_Y);
        float t = Math.min(1f, (lat - BANK_END) / (PLANE_AT - BANK_END));
        float smooth = t * t * (3f - 2f * t);
        return bankY + (PLANE_Y - bankY) * smooth;
    }

    /**
     * Terrain height at a world point: profile of distance to the
     * nearest centreline segment, so terrain near any road section is
     * governed by that section and can never cover it. Under the road
     * itself the heightfield sits just below the asphalt.
     */
    public static float heightAt(TrackData t, float px, float pz) {
        float[] seg = new float[9];
        t.nearestSegment(px, pz, -1, seg);
        return heightFor(seg[3], seg[8], t.width * 0.5f);
    }

    /** Heightfield height given nearest road elevation + distance. */
    public static float heightFor(float roadY, float dist, float halfWidth) {
        if (dist <= halfWidth) return roadY - ROAD_CLEARANCE;
        float y = groundY(roadY, dist, halfWidth);
        // Stay below the rendered bank ribbon on the runoff slope.
        float bankStart = halfWidth + 1.1f;
        if (dist > bankStart && dist < BANK_END) {
            float f = (dist - bankStart) / (BANK_END - bankStart);
            float bankY = roadY - BANK_DROP * f - 0.12f;
            y = Math.min(y, bankY);
        }
        // Cap near-corridor heights so interpolation between grid
        // vertices can never reach road level (v1.9.4).
        if (dist < halfWidth + 20f)
            y = Math.min(y, roadY - ROAD_CLEARANCE
                    - Math.max(0f, dist - halfWidth) * 0.04f);
        return y;
    }

    /** Height cap from one road section: below its road/kerb/bank
     *  surface at this distance (bank ribbon profile - margin). */
    public static float capFor(float roadY, float dist, float halfWidth) {
        float bankT = Math.max(0f, Math.min(1f,
                (dist - halfWidth - 1.1f) / (BANK_END - halfWidth - 1.1f)));
        float cap = roadY - BANK_DROP * bankT - 0.15f;
        if (dist <= halfWidth + 1.1f)
            cap = Math.min(cap, roadY - ROAD_CLEARANCE);
        if (dist > BANK_END)
            cap = Math.min(cap, roadY - BANK_DROP - 0.15f
                    - (dist - BANK_END) * 0.05f);
        return cap;
    }

    /**
     * Terrain mesh height at a world point, capped against EVERY
     * centreline section within 45 m, not just the nearest: a grid
     * vertex beside a low section can be governed by a nearby
     * higher section (hairpins/infield), and its triangle then
     * interpolates over the low road/bank as a grass patch
     * (Justin v1.9.3 screenshot, DBG s=834). Min-cap cannot.
     */
    public static float meshHeightAt(TrackData t, float px, float pz) {
        float[] out = new float[2];
        meshHeightAndDist(t, px, pz, out);
        return out[0];
    }

    /**
     * Single-pass mesh height + nearest distance (v1.9.17 crash
     * fix). The terrain grid has 86k-166k points per circuit; the
     * old code ran THREE full-circuit segment scans per point
     * (nearestSegment, heightAt's nearestSegment, then this cap
     * loop) = 100-293M segment evaluations per world rebuild, on
     * the GL thread holding the game lock. One pass computes the
     * nearest segment and the 45 m cap together, with a bounding
     * -box reject so distant segments cost a few compares.
     * out = {meshHeight, nearestDistance}; result is identical to
     * the old meshHeightAt + nearestSegment distance (tested).
     */
    public static void meshHeightAndDist(TrackData t, float px, float pz,
                                         float[] out) {
        float hw = t.width * 0.5f;
        int n = t.count();
        float bestD2 = Float.MAX_VALUE, bestRoadY = 0f;
        float cap = Float.MAX_VALUE;
        // v1.9.43 two-level scan: coarse (original 10 m) segment
        // bounding-box reject, then exact dense spline subsegments
        // only where they can matter. Terrain cap therefore matches
        // the smoothed road exactly (brute-force tested) at ~the
        // old build cost. Box expanded 1 m: spline deviates from
        // the coarse chord by at most 0.61 m (measured, all tracks).
        for (int i = 0; i < n; i += t.coarseStep) {
            int j = (i + t.coarseStep) % n;
            float x0 = t.x[i], z0 = t.z[i], x1 = t.x[j], z1 = t.z[j];
            float bx = px < Math.min(x0, x1) ? Math.min(x0, x1) - px
                    : px > Math.max(x0, x1) ? px - Math.max(x0, x1) : 0f;
            float bz = pz < Math.min(z0, z1) ? Math.min(z0, z1) - pz
                    : pz > Math.max(z0, z1) ? pz - Math.max(z0, z1) : 0f;
            bx = Math.max(0f, bx - 1f); bz = Math.max(0f, bz - 1f);
            float boxD2 = bx * bx + bz * bz;
            if (boxD2 > bestD2 && boxD2 > 45f * 45f) continue;
            for (int k = 0; k < t.coarseStep; k++) {
                int a = (i + k) % n, b = (i + k + 1) % n;
                float ax = t.x[a], az = t.z[a];
                float dx = t.x[b] - ax, dz = t.z[b] - az;
                float ll = dx * dx + dz * dz;
                float f = ll < 1e-6f ? 0f : Math.max(0f, Math.min(1f,
                        ((px - ax) * dx + (pz - az) * dz) / ll));
                float ddx = px - (ax + dx * f), ddz = pz - (az + dz * f);
                float d2 = ddx * ddx + ddz * ddz;
                float roadY = t.y[a] + (t.y[b] - t.y[a]) * f;
                if (d2 < bestD2) { bestD2 = d2; bestRoadY = roadY; }
                if (d2 <= 45f * 45f) {
                    float dist = (float) Math.sqrt(d2);
                    cap = Math.min(cap, capFor(roadY, dist, hw));
                }
            }
        }
        float dist = (float) Math.sqrt(bestD2);
        float y = heightFor(bestRoadY, dist, hw);
        out[0] = Math.min(y, cap);
        out[1] = dist;
    }

    /** True if a heightfield triangle must be skipped because it
     *  reaches into the road corridor (v1.9.4). */
    public static boolean triangleInCorridor(float minVertexDist,
                                             float halfWidth) {
        return minVertexDist < halfWidth + CORRIDOR_SKIP;
    }
}
