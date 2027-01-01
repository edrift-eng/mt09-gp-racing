package com.edrift.mt09gp.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Tree / hedgerow / horizon-silhouette placement with a hard
 * clearance guarantee (v1.9.6, Justin: "there are trees appearing
 * on the track. Remove them.").
 *
 * Root cause: trees were scattered at a lateral offset from ONE
 * random centreline section with no check against the rest of the
 * circuit, so at hairpins and infield loops another section could
 * pass straight through the tree (simulated: 4-13 trees literally
 * on the road per circuit, 12-52 inside wall + canopy). Horizon
 * silhouettes were placed by distance from the origin, but the
 * circuits reach up to ~960 m from the origin, so those could
 * land on the track too.
 *
 * Every placed item now satisfies, against the nearest centreline
 * SEGMENT of the whole circuit:
 *   distance > wallLateral(width) + canopyRadius + MARGIN
 * i.e. trunk and canopy clear road, kerbs, runoff and wall.
 * Offenders are relocated (fresh random section/side/lateral, up
 * to MAX_ATTEMPTS) and only dropped if no clear spot is found.
 * Pure Java so the headless tests and the offline proof render
 * exercise the exact shipped placement.
 */
public final class TreePlacement {
    /** Extra metres beyond wall + canopy. */
    public static final float MARGIN = 2.0f;
    public static final int MAX_ATTEMPTS = 24;

    private TreePlacement() {}

    /** One scattered tree with every draw parameter pre-rolled. */
    public static final class Tree {
        public float x, z, h, leanX, leanZ, trunkR, canopyR;
        public int species;        // 0 cypress (Mugello), 1 umbrella, 2 blobs
        public boolean trunkDark;
        public int leafIdx;
        public float cypressR;     // species 0 cone radius
        public float umbrellaR;    // species 1 canopy radius
        public int umbrellaLeafIdx;
        public int blobs;          // species 2
        public final float[] blobX = new float[4];
        public final float[] blobZ = new float[4];
        public final float[] blobR = new float[4];
        public final float[] blobH = new float[4];
        public final int[] blobLeafIdx = new int[4];
    }

    /** One hedgerow/scrub cone near the barriers. */
    public static final class Hedge {
        public float x, z, r, h;
        public int leafIdx;
    }

    /** One distant venue silhouette (tree cone or building). */
    public static final class Horizon {
        public static final int CONE = 0, FARMHOUSE = 1, HOUSE = 2,
                CHURCH = 3, TURBINE = 4;
        public int kind;
        public float x, z, r, h;
    }

    /** Clearance rule shared by placement, tests and proof render. */
    public static float requiredDistance(TrackData t, float canopyR) {
        return WallCollision.wallLateral(t.width) + canopyR + MARGIN;
    }

    /** Distance from (x,z) to the nearest centreline segment. */
    public static float distanceToTrack(TrackData t, float x, float z) {
        float[] seg = new float[9];
        t.nearestSegment(x, z, -1, seg);
        return seg[8];
    }

    public static boolean clearOfTrack(TrackData t, float x, float z,
                                       float canopyR) {
        return distanceToTrack(t, x, z) > requiredDistance(t, canopyR);
    }

    /** Point at arc length s, lateral lat (same convention as the
     *  renderer's ribbonPoint: right of travel is (-tz, tx)). */
    private static void pointAt(TrackData t, float s, float lat,
                                float[] smp, float[] out) {
        t.sample(s, smp);
        out[0] = smp[0] + (-smp[4]) * lat;
        out[1] = smp[2] + smp[3] * lat;
    }

    private static boolean inSea(TrackData t, float z) {
        return t.theme == 0 && z > 500f; // Bass Strait, Phillip Island
    }

    /** Scattered venue trees, relocated until clear of every section. */
    public static List<Tree> trees(TrackData t, Random rng) {
        int count = (int) (380 * (0.4f + t.treeDensity)); // v1.9.26 denser foliage
        List<Tree> out = new ArrayList<Tree>(count);
        float[] smp = new float[7];
        float[] p = new float[2];
        for (int i = 0; i < count; i++) {
            Tree tr = new Tree();
            tr.h = 4.5f + rng.nextFloat() * 7.5f;
            tr.leanX = (rng.nextFloat() - 0.5f) * 1.6f;
            tr.leanZ = (rng.nextFloat() - 0.5f) * 1.6f;
            tr.trunkR = 0.16f + rng.nextFloat() * 0.22f;
            tr.trunkDark = rng.nextBoolean();
            tr.leafIdx = rng.nextInt(4);
            tr.species = rng.nextInt(3);
            if (t.theme == 1 && tr.species == 0) {
                tr.cypressR = 0.9f + rng.nextFloat() * 0.5f;
                tr.canopyR = Math.max(tr.cypressR,
                        (float) Math.hypot(tr.leanX, tr.leanZ) * 0.3f
                                + tr.cypressR);
            } else if (tr.species == 1) {
                tr.umbrellaR = 2.6f + rng.nextFloat() * 2.2f;
                tr.umbrellaLeafIdx = rng.nextInt(4);
                tr.canopyR = (float) Math.hypot(tr.leanX, tr.leanZ) * 1.2f
                        + tr.umbrellaR;
            } else {
                tr.species = 2;
                tr.blobs = 2 + rng.nextInt(3);
                tr.canopyR = tr.trunkR;
                for (int k = 0; k < tr.blobs; k++) {
                    tr.blobX[k] = tr.leanX + (rng.nextFloat() - 0.5f) * 2.6f;
                    tr.blobZ[k] = tr.leanZ + (rng.nextFloat() - 0.5f) * 2.6f;
                    tr.blobR[k] = 1.5f + rng.nextFloat() * 1.7f;
                    tr.blobH[k] = tr.h * (0.34f + rng.nextFloat() * 0.18f);
                    tr.blobLeafIdx[k] = rng.nextInt(4);
                    tr.canopyR = Math.max(tr.canopyR,
                            (float) Math.hypot(tr.blobX[k], tr.blobZ[k])
                                    + tr.blobR[k]);
                }
            }
            boolean placed = false;
            for (int attempt = 0; attempt < MAX_ATTEMPTS && !placed; attempt++) {
                float s = rng.nextFloat() * t.length;
                int side = rng.nextBoolean() ? 1 : -1;
                float lat = side * (t.width / 2 + 24f + rng.nextFloat() * 175f);
                pointAt(t, s, lat, smp, p);
                if (inSea(t, p[1])) continue;
                if (!clearOfTrack(t, p[0], p[1], tr.canopyR)) continue;
                tr.x = p[0]; tr.z = p[1];
                placed = true;
            }
            if (placed) out.add(tr);
        }
        return out;
    }

    /** Hedgerow / scrub line nearer the barriers, same clearance. */
    public static List<Hedge> hedges(TrackData t, Random rng) {
        List<Hedge> out = new ArrayList<Hedge>(140);
        float[] smp = new float[7];
        float[] p = new float[2];
        for (int i = 0; i < 190; i++) { // v1.9.26
            Hedge hd = new Hedge();
            hd.r = 1.1f + rng.nextFloat() * 1.3f;
            hd.h = 1.2f + rng.nextFloat() * 1.6f;
            hd.leafIdx = rng.nextInt(4);
            boolean placed = false;
            for (int attempt = 0; attempt < MAX_ATTEMPTS && !placed; attempt++) {
                float s = rng.nextFloat() * t.length;
                int side = rng.nextBoolean() ? 1 : -1;
                float lat = side * (t.width / 2 + 19f + rng.nextFloat() * 14f);
                pointAt(t, s, lat, smp, p);
                if (inSea(t, p[1])) continue;
                if (!clearOfTrack(t, p[0], p[1], hd.r)) continue;
                hd.x = p[0]; hd.z = p[1];
                placed = true;
            }
            if (placed) out.add(hd);
        }
        return out;
    }

    /** Distant venue silhouettes, clearance-checked like the trees:
     *  circuits reach ~960 m from the origin, inside the old
     *  650-1300 m placement ring. */
    public static List<Horizon> horizon(TrackData t, Random rng) {
        List<Horizon> out = new ArrayList<Horizon>(90);
        for (int i = 0; i < 90; i++) {
            Horizon hz = new Horizon();
            switch (t.theme) {
                case 1: // Mugello cypress / farmhouse
                    if (i % 9 == 0) {
                        hz.kind = Horizon.FARMHOUSE; hz.r = 20f;
                    } else {
                        hz.kind = Horizon.CONE;
                        hz.r = 3.2f; hz.h = 26 + rng.nextFloat() * 16;
                    }
                    break;
                case 2: // Silverstone village / church / turbine / trees
                    if (i == 0) {
                        hz.kind = Horizon.TURBINE; hz.r = 16f;
                    } else if (i % 11 == 0) {
                        hz.kind = Horizon.CHURCH; hz.r = 10f;
                    } else if (i % 3 == 0) {
                        hz.kind = Horizon.HOUSE; hz.r = 13f;
                    } else {
                        hz.kind = Horizon.CONE;
                        hz.r = 14 + rng.nextFloat() * 12;
                        hz.h = 18 + rng.nextFloat() * 14;
                    }
                    break;
                case 3: // Laguna dry oaks
                    hz.kind = Horizon.CONE;
                    hz.r = 16 + rng.nextFloat() * 16;
                    hz.h = 16 + rng.nextFloat() * 14;
                    break;
                default: // Phillip Island coastal scrub
                    hz.kind = Horizon.CONE;
                    hz.r = 15 + rng.nextFloat() * 15;
                    hz.h = 14 + rng.nextFloat() * 12;
                    break;
            }
            boolean placed = false;
            for (int attempt = 0; attempt < MAX_ATTEMPTS && !placed; attempt++) {
                double a = rng.nextDouble() * Math.PI * 2;
                float dist = 650 + rng.nextFloat() * 650f;
                float x = (float) Math.cos(a) * dist;
                float z = (float) Math.sin(a) * dist;
                if (inSea(t, z)) continue;
                if (!clearOfTrack(t, x, z, hz.r)) continue;
                hz.x = x; hz.z = z;
                placed = true;
            }
            if (placed) out.add(hz);
        }
        return out;
    }
}
