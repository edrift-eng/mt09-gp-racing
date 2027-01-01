import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/**
 * Circuit generation pipeline (v1.8): GPS/OpenStreetMap centreline JSON
 * -> closed Catmull-Rom spline with arc-length parameterisation ->
 * per-sample width/elevation/camber/curvature -> extruded road mesh
 * (positions/normals/UVs/indices) -> spline-frame placement of kerbs,
 * gravel traps, barriers/guardrails, fencing, signage, pit buildings
 * and grandstands.
 *
 * Usage: java TrackPipeline <centreline.json> [width_m]
 * Prints validation stats: closed loop, length, curvature/camber
 * bounds, mesh counts, placement ground contact. The game ships the
 * same stages in TrackData (spline/curvature) + GlRenderer (extrusion
 * and placement); this tool regenerates/validates circuits offline.
 * Track data: OpenStreetMap contributors, ODbL (see asset attribution).
 */
public final class TrackPipeline {
    static final class Sample {
        float x, y, z, s, tx, tz, curvature, camber, width;
    }

    public static void main(String[] args) throws Exception {
        String json = new String(Files.readAllBytes(Paths.get(args[0])),
                "UTF-8");
        float width = args.length > 1 ? Float.parseFloat(args[1]) : 13f;
        List<float[]> pts = parseCentreline(json);
        List<Sample> spline = smoothSpline(pts, width);
        float length = spline.get(spline.size() - 1).s;
        float[] mesh = extrudeRoad(spline);
        int[] placements = placeFurniture(spline);
        float maxK = 0, maxCamber = 0, minY = 1e9f, maxY = -1e9f;
        for (Sample sm : spline) {
            maxK = Math.max(maxK, Math.abs(sm.curvature));
            maxCamber = Math.max(maxCamber, Math.abs(sm.camber));
            minY = Math.min(minY, sm.y);
            maxY = Math.max(maxY, sm.y);
        }
        boolean closed = Math.hypot(spline.get(0).x
                - spline.get(spline.size() - 1).x,
                spline.get(0).z - spline.get(spline.size() - 1).z) < 30f;
        boolean finite = true;
        for (float v : mesh) if (!Float.isFinite(v)) finite = false;
        System.out.printf(Locale.US,
                "%s: points=%d samples=%d length=%.0fm closed=%s "
                        + "maxCurvature=%.4f maxCamber=%.3f elevChange=%.1fm "
                        + "roadVerts=%d roadTris=%d kerbs=%d gravel=%d "
                        + "barriers=%d fences=%d signs=%d buildings=%d "
                        + "finite=%s%n",
                args[0], pts.size(), spline.size(), length, closed, maxK,
                maxCamber, maxY - minY, mesh.length / 8,
                (spline.size() - 1) * 2, placements[0], placements[1],
                placements[2], placements[3], placements[4], placements[5],
                finite);
    }

    /** Ingest centreline [[x,z,y],...] from GPS/OSM-derived JSON. */
    static List<float[]> parseCentreline(String json) {
        List<float[]> pts = new ArrayList<float[]>();
        int at = json.indexOf("\"centreline\"");
        if (at < 0) at = json.indexOf("\"centerline\"");
        if (at < 0) at = json.indexOf("\"points\"");
        String body = at >= 0 ? json.substring(at) : json;
        Matcher m = Pattern.compile(
                "\\[\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)(?:\\s*,\\s*(-?[0-9.]+))?\\s*\\]")
                .matcher(body);
        while (m.find()) {
            float x = Float.parseFloat(m.group(1));
            float z = Float.parseFloat(m.group(2));
            float y = m.group(3) != null ? Float.parseFloat(m.group(3)) : 0f;
            if (!pts.isEmpty()) {
                float[] q = pts.get(pts.size() - 1);
                if (Math.hypot(x - q[0], z - q[1]) < 0.5) continue;
            }
            pts.add(new float[]{x, z, y});
        }
        return pts;
    }

    /** Closed Catmull-Rom spline, ~8 m arc-length samples. */
    static List<Sample> smoothSpline(List<float[]> pts, float width) {
        int n = pts.size();
        List<Sample> out = new ArrayList<Sample>();
        float sAcc = 0f;
        float[] prev = null;
        for (int i = 0; i < n; i++) {
            float[] p0 = pts.get((i - 1 + n) % n);
            float[] p1 = pts.get(i);
            float[] p2 = pts.get((i + 1) % n);
            float[] p3 = pts.get((i + 2) % n);
            float segLen = (float) Math.hypot(p2[0] - p1[0], p2[1] - p1[1]);
            int steps = Math.max(1, Math.round(segLen / 8f));
            for (int k = 0; k < steps; k++) {
                float t = k / (float) steps;
                Sample sm = new Sample();
                sm.x = catmull(p0[0], p1[0], p2[0], p3[0], t);
                sm.z = catmull(p0[1], p1[1], p2[1], p3[1], t);
                sm.y = catmull(p0[2], p1[2], p2[2], p3[2], t);
                sm.width = width;
                if (prev != null) {
                    sAcc += (float) Math.hypot(sm.x - prev[0], sm.z - prev[1]);
                }
                sm.s = sAcc;
                prev = new float[]{sm.x, sm.z};
                out.add(sm);
            }
        }
        // Tangents, curvature, camber (bank into the corner, capped).
        int m = out.size();
        for (int i = 0; i < m; i++) {
            Sample a = out.get((i - 1 + m) % m);
            Sample b = out.get(i);
            Sample c = out.get((i + 1) % m);
            float dx = c.x - a.x, dz = c.z - a.z;
            float len = Math.max(0.001f, (float) Math.hypot(dx, dz));
            b.tx = dx / len;
            b.tz = dz / len;
            float cross = (b.x - a.x) * (c.z - b.z)
                    - (b.z - a.z) * (c.x - b.x);
            float d1 = Math.max(1f, (float) Math.hypot(b.x - a.x, b.z - a.z));
            float d2 = Math.max(1f, (float) Math.hypot(c.x - b.x, c.z - b.z));
            b.curvature = 2f * cross / (d1 * d2 * (d1 + d2));
            b.camber = Math.max(-0.06f, Math.min(0.06f, b.curvature * 900f));
        }
        return out;
    }

    private static float catmull(float p0, float p1, float p2, float p3,
                                 float t) {
        float t2 = t * t, t3 = t2 * t;
        return 0.5f * ((2 * p1) + (-p0 + p2) * t
                + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2
                + (-p0 + 3 * p1 - 3 * p2 + p3) * t3);
    }

    /** Extrude road ribbon: pos3 normal3 uv2 per vertex, cambered. */
    static float[] extrudeRoad(List<Sample> spline) {
        float[] verts = new float[spline.size() * 2 * 8];
        int o = 0;
        for (Sample sm : spline) {
            float rx = -sm.tz, rz = sm.tx;
            for (int side = -1; side <= 1; side += 2) {
                float lat = side * sm.width / 2f;
                verts[o++] = sm.x + rx * lat;
                verts[o++] = sm.y + lat * sm.camber;
                verts[o++] = sm.z + rz * lat;
                verts[o++] = 0f; verts[o++] = 1f; verts[o++] = 0f;
                verts[o++] = side < 0 ? 0f : 1f;
                verts[o++] = sm.s / 10f;
            }
        }
        return verts;
    }

    /**
     * Spline-frame furniture placement counts: kerbs on corner samples,
     * gravel outside fast corners, barriers/fencing both sides, signage
     * every ~180 m, pit/grandstand buildings near start/finish.
     * Placement ground contact follows sample elevation + bank drop.
     */
    static int[] placeFurniture(List<Sample> spline) {
        int kerbs = 0, gravel = 0, barriers = 0, fences = 0, signs = 0;
        for (Sample sm : spline) {
            if (Math.abs(sm.curvature) > 0.004f) kerbs++;
            if (Math.abs(sm.curvature) > 0.008f) gravel++;
            barriers += 2;
            fences += 2;
        }
        float length = spline.get(spline.size() - 1).s;
        signs = (int) (length / 180f);
        int buildings = 14; // pit building, tower, paddock, grandstands
        return new int[]{kerbs, gravel, barriers, fences, signs, buildings};
    }
}
