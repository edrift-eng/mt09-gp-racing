package com.edrift.mt09gp.game;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** Circuit centreline data loaded from assets/tracks/<id>.json with built-in fallbacks. */
public final class TrackData {
    public static final String[] IDS = {"phillip_island", "mugello",
            "silverstone", "laguna_seca", "bathurst", "sepang",
            "jerez", "assen"};
    public static final String[] NAMES = {"Phillip Island", "Mugello",
            "Silverstone", "Laguna Seca", "Bathurst", "Sepang",
            "Jerez", "Assen"};
    public static final String[] COUNTRIES = {"Australia", "Italy",
            "United Kingdom", "USA", "Australia", "Malaysia",
            "Spain", "Netherlands"};
    /** Renderer theme per circuit (0 coastal PI only, 1 hills/bush,
     *  2 flat/airfield, 3 dry/golden). */
    public static final int[] THEMES = {0, 1, 2, 3, 1, 1, 3, 2};
    public static final float[] PUBLISHED_LENGTH_M =
            {4448, 5245, 5891, 3602, 6213, 5543, 4423, 4542};

    public String id, name, country, attribution = "";
    public float width = 13f;
    public float[] x, z, y;          // centreline points, metres, closed loop
    public float[] cum;              // cumulative distance at each point
    public float length;
    public float[] curvature;        // signed 1/m at each point
    public String[] cornerNames = new String[0];
    public float[] cornerFrac = new float[0];
    public String[] signTexts = new String[0];
    public float pitSide = 1f;       // +1 right of travel, -1 left
    public float oceanSide = 0f;     // Phillip Island: sea to the south
    public int theme = 0;            // 0 coastal, 1 tuscan, 2 airfield, 3 california
    public float treeDensity = 0.5f;

    public int count() { return x.length; }

    public static TrackData load(Context ctx, int idx) {
        TrackData t = new TrackData();
        idx = Math.max(0, Math.min(IDS.length - 1, idx));
        t.id = IDS[idx]; t.name = NAMES[idx]; t.country = COUNTRIES[idx]; t.theme = THEMES[idx];
        boolean ok = false;
        try {
            InputStream in = ctx.getAssets().open("tracks/" + t.id + ".json");
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder(); String line;
            while ((line = r.readLine()) != null) sb.append(line);
            r.close();
            JSONObject o = new JSONObject(sb.toString());
            t.name = o.optString("name", t.name);
            t.country = o.optString("country", t.country);
            t.width = (float) o.optDouble("width_m", o.optDouble("track_width_m", 13));
            t.attribution = o.optString("attribution", "");
            t.pitSide = (float) o.optDouble("pit_side", 1);
            t.oceanSide = (float) o.optDouble("ocean_side", idx == 0 ? 1 : 0);
            JSONArray pts = o.has("centreline") ? o.getJSONArray("centreline")
                    : o.has("centerline") ? o.getJSONArray("centerline") : o.getJSONArray("points");
            int n = pts.length();
            List<float[]> list = new ArrayList<float[]>();
            for (int i = 0; i < n; i++) {
                JSONArray p = pts.getJSONArray(i);
                float px = (float) p.getDouble(0), pz = (float) p.getDouble(1);
                float py = p.length() > 2 ? (float) p.getDouble(2) : 0f;
                if (!list.isEmpty()) {
                    float[] q = list.get(list.size() - 1);
                    if (Math.hypot(px - q[0], pz - q[1]) < 0.5) continue;
                }
                list.add(new float[]{px, pz, py});
            }
            // drop closing duplicate
            if (list.size() > 2) {
                float[] a = list.get(0), b = list.get(list.size() - 1);
                if (Math.hypot(a[0] - b[0], a[1] - b[1]) < 2.0) list.remove(list.size() - 1);
            }
            n = list.size();
            t.x = new float[n]; t.z = new float[n]; t.y = new float[n];
            for (int i = 0; i < n; i++) { t.x[i] = list.get(i)[0]; t.z[i] = list.get(i)[1]; t.y[i] = list.get(i)[2]; }
            JSONArray corners = o.optJSONArray("corners");
            if (corners != null) {
                t.cornerNames = new String[corners.length()];
                t.cornerFrac = new float[corners.length()];
                for (int i = 0; i < corners.length(); i++) {
                    JSONObject c = corners.getJSONObject(i);
                    t.cornerNames[i] = c.optString("name", "");
                    t.cornerFrac[i] = (float) c.optDouble("at_fraction", c.optDouble("fraction", 0));
                }
            }
            JSONObject scenery = o.optJSONObject("scenery");
            if (scenery != null) {
                JSONArray signs = scenery.optJSONArray("signage");
                if (signs == null) signs = scenery.optJSONArray("signs");
                if (signs != null) {
                    t.signTexts = new String[signs.length()];
                    for (int i = 0; i < signs.length(); i++) {
                        Object s = signs.get(i);
                        t.signTexts[i] = s instanceof JSONObject
                                ? ((JSONObject) s).optString("text", "") : String.valueOf(s);
                    }
                }
                t.treeDensity = (float) scenery.optDouble("tree_density",
                        Math.min(1.0, scenery.optDouble("tree_density_per_km", 40) / 85.0));
                JSONObject pit = scenery.optJSONObject("pit_building");
                if (pit != null) t.pitSide = "left".equals(pit.optString("side", "right")) ? -1f : 1f;
            }
            ok = n > 20;
        } catch (Exception e) {
            ok = false;
        }
        if (!ok) t.buildFallback(idx);
        t.finish();
        return t;
    }

    private void finish() {
        int n = x.length;
        // normalise elevation so minimum is ~0 and smooth it
        float minY = Float.MAX_VALUE;
        for (float v : y) minY = Math.min(minY, v);
        for (int i = 0; i < n; i++) y[i] -= minY;
        for (int pass = 0; pass < 3; pass++) {
            float[] ny = new float[n];
            for (int i = 0; i < n; i++)
                ny[i] = (y[(i - 1 + n) % n] + 2 * y[i] + y[(i + 1) % n]) * 0.25f;
            y = ny;
        }
        cum = new float[n];
        float total = 0;
        for (int i = 0; i < n; i++) {
            cum[i] = total;
            int j = (i + 1) % n;
            total += (float) Math.hypot(x[j] - x[i], z[j] - z[i]);
        }
        length = total;
        curvature = new float[n];
        for (int i = 0; i < n; i++) {
            int a = (i - 2 + n) % n, b = (i + 2) % n;
            float ax = x[i] - x[a], az = z[i] - z[a];
            float bx = x[b] - x[i], bz = z[b] - z[i];
            float la = (float) Math.hypot(ax, az), lb = (float) Math.hypot(bx, bz);
            if (la < 0.01f || lb < 0.01f) { curvature[i] = 0; continue; }
            float cross = (ax * bz - az * bx) / (la * lb);
            float dot = (ax * bx + az * bz) / (la * lb);
            float ang = (float) Math.atan2(cross, dot);
            curvature[i] = ang / Math.max(4f, (la + lb) * 0.5f);
        }
        // smooth curvature
        for (int pass = 0; pass < 2; pass++) {
            float[] nc = new float[n];
            for (int i = 0; i < n; i++)
                nc[i] = (curvature[(i - 1 + n) % n] + 2 * curvature[i] + curvature[(i + 1) % n]) * 0.25f;
            curvature = nc;
        }
        if (signTexts.length == 0) {
            signTexts = new String[]{name.toUpperCase(), "DARK SIDE", "CP3", "TORQOIL", "VELOTYRE",
                    "STOPFORCE", "TITANFLOW", "HELMETIX", "CHAINWORKS", "SPARKLINE"};
        }
    }

    /** Sample centreline at distance s (wraps). out = {x,y,z, tx,tz, curvature, slope} */
    public void sample(float s, float[] out) {
        float ss = ((s % length) + length) % length;
        int lo = 0, hi = cum.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (cum[mid] <= ss) lo = mid; else hi = mid - 1;
        }
        int i = lo, j = (i + 1) % x.length;
        float segLen = (j == 0 ? length : cum[j]) - cum[i];
        if (segLen < 0.001f) segLen = 0.001f;
        float f = (ss - cum[i]) / segLen;
        out[0] = x[i] + (x[j] - x[i]) * f;
        out[1] = y[i] + (y[j] - y[i]) * f;
        out[2] = z[i] + (z[j] - z[i]) * f;
        float dx = x[j] - x[i], dz = z[j] - z[i];
        float dl = (float) Math.hypot(dx, dz); if (dl < 0.001f) dl = 0.001f;
        out[3] = dx / dl; out[4] = dz / dl;
        out[5] = curvature[i] + (curvature[j] - curvature[i]) * f;
        out[6] = (y[j] - y[i]) / segLen;
    }

    /** Index of nearest centreline point to (px,pz), searching around hint. */
    public int nearestIndex(float px, float pz, int hint) {
        float[] seg = new float[9];
        nearestSegment(px, pz, hint, seg);
        return (int) seg[0];
    }

    /**
     * Closest point on the centreline *segments* (not just sampled
     * vertices). out = {segmentIndex, s, cx, cy, cz, tx, tz, lateral,
     * euclideanDistance}. Lateral is signed metres right of travel.
     * hint < 0 forces a full search; a windowed search that lands
     * implausibly far away also falls back to a full search, so a
     * stale/wrong-loop hint can never make lateral read small while
     * the bike is actually far from the circuit (v1.9.3).
     */
    public void nearestSegment(float px, float pz, int hint, float[] out) {
        int n = x.length;
        int best = 0;
        float bestD2 = Float.MAX_VALUE, bestF = 0f;
        int k0 = hint < 0 ? 0 : -10, k1 = hint < 0 ? n - 1 : 14;
        for (int pass = 0; pass < 2; pass++) {
            for (int k = k0; k <= k1; k++) {
                int i = hint < 0 ? k : ((hint + k) % n + n) % n;
                int j = (i + 1) % n;
                float vx = x[j] - x[i], vz = z[j] - z[i];
                float len2 = vx * vx + vz * vz;
                float f = len2 < 1e-6f ? 0f
                        : ((px - x[i]) * vx + (pz - z[i]) * vz) / len2;
                f = Math.max(0f, Math.min(1f, f));
                float cx = x[i] + vx * f, cz = z[i] + vz * f;
                float dx = px - cx, dz = pz - cz;
                float d2 = dx * dx + dz * dz;
                if (d2 < bestD2) { bestD2 = d2; best = i; bestF = f; }
            }
            if (hint < 0 || bestD2 <= 35f * 35f) break;
            // Window missed the real nearest section: full search.
            hint = -1; k0 = 0; k1 = n - 1;
            bestD2 = Float.MAX_VALUE;
        }
        int j = (best + 1) % n;
        float vx = x[j] - x[best], vz = z[j] - z[best];
        float segLen = (float) Math.hypot(vx, vz);
        if (segLen < 0.001f) segLen = 0.001f;
        float tx = vx / segLen, tz = vz / segLen;
        float cx = x[best] + vx * bestF;
        float cz = z[best] + vz * bestF;
        out[0] = best;
        out[1] = cum[best] + segLen * bestF;
        out[2] = cx;
        out[3] = y[best] + (y[j] - y[best]) * bestF;
        out[4] = cz;
        out[5] = tx;
        out[6] = tz;
        out[7] = (px - cx) * (-tz) + (pz - cz) * tx;
        out[8] = (float) Math.sqrt(bestD2);
    }

    // ---- Fallback layouts (recognisable silhouettes) if asset data is absent ----
    private void buildFallback(int idx) {
        float[][] ctrl;
        float targetLen; float elevAmp;
        switch (idx) {
            case 1: // Mugello-ish
                ctrl = new float[][]{{0,0},{420,-60},{760,-220},{900,-520},{760,-760},{430,-820},{260,-620},{-60,-700},{-420,-560},{-560,-260},{-420,40},{-160,120}};
                targetLen = 5245; elevAmp = 42; width = 14; pitSide = 1; break;
            case 2: // Silverstone-ish
                ctrl = new float[][]{{0,0},{520,40},{900,-160},{980,-520},{700,-760},{760,-1080},{420,-1240},{40,-1080},{-180,-760},{-520,-620},{-560,-260},{-300,60}};
                targetLen = 5891; elevAmp = 8; width = 15; pitSide = -1; break;
            case 3: // Laguna Seca-ish
                ctrl = new float[][]{{0,0},{380,-40},{640,-260},{560,-560},{760,-820},{520,-1080},{120,-980},{-60,-700},{-380,-760},{-560,-420},{-380,-80},{-140,80}};
                targetLen = 3602; elevAmp = 55; width = 11; pitSide = 1; break;
            case 4: // Bathurst-ish mountain loop
                ctrl = new float[][]{{0,0},{520,-30},{760,-160},{700,-420},{760,-700},{620,-980},{380,-1120},{80,-1080},{-180,-940},{-300,-700},{-240,-470},{-420,-260},{-380,-60},{-180,60}};
                targetLen = 6213; elevAmp = 174; width = 11; pitSide = 1; break;
            case 5: // Sepang-ish
                ctrl = new float[][]{{0,0},{640,-40},{980,-220},{900,-520},{560,-560},{420,-820},{700,-1080},{420,-1320},{0,-1240},{-360,-1020},{-300,-700},{-560,-430},{-420,-160},{-180,40}};
                targetLen = 5543; elevAmp = 18; width = 16; pitSide = 1; break;
            case 6: // Jerez-ish
                ctrl = new float[][]{{0,0},{460,-60},{700,-300},{560,-560},{260,-520},{80,-760},{340,-1020},{80,-1220},{-300,-1080},{-460,-760},{-300,-500},{-520,-260},{-340,-40},{-140,50}};
                targetLen = 4423; elevAmp = 24; width = 11; pitSide = 1; break;
            case 7: // Assen-ish
                ctrl = new float[][]{{0,0},{520,-80},{820,-340},{680,-620},{360,-560},{220,-860},{520,-1120},{180,-1300},{-220,-1160},{-420,-860},{-240,-580},{-500,-320},{-360,-60},{-150,60}};
                targetLen = 4542; elevAmp = 8; width = 14; pitSide = -1; break;
            default: // Phillip Island-ish
                ctrl = new float[][]{{0,0},{560,-30},{920,-260},{1010,-620},{760,-900},{380,-860},{300,-560},{-40,-640},{-420,-520},{-620,-200},{-430,90},{-150,130}};
                targetLen = 4448; elevAmp = 30; width = 13; pitSide = 1; oceanSide = 1; break;
        }
        int per = 28, m = ctrl.length, n = m * per;
        x = new float[n]; z = new float[n]; y = new float[n];
        for (int i = 0; i < m; i++) {
            float[] p0 = ctrl[(i - 1 + m) % m], p1 = ctrl[i], p2 = ctrl[(i + 1) % m], p3 = ctrl[(i + 2) % m];
            for (int k = 0; k < per; k++) {
                float t = k / (float) per, t2 = t * t, t3 = t2 * t;
                int o = i * per + k;
                x[o] = 0.5f * ((2 * p1[0]) + (-p0[0] + p2[0]) * t + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2 + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3);
                z[o] = 0.5f * ((2 * p1[1]) + (-p0[1] + p2[1]) * t + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2 + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3);
                float frac = o / (float) n;
                y[o] = elevAmp * (0.5f + 0.5f * (float) Math.sin(frac * Math.PI * 4 + idx));
            }
        }
        float raw = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            raw += (float) Math.hypot(x[j] - x[i], z[j] - z[i]);
        }
        float scale = targetLen / raw;
        for (int i = 0; i < n; i++) { x[i] *= scale; z[i] *= scale; }
        if (idx == 0) {
            cornerNames = new String[]{"Doohan Corner","Southern Loop","Stoner Corner","Honda Corner","Siberia","Hayshed","Lukey Heights","MG Corner"};
            cornerFrac = new float[]{0.06f,0.16f,0.30f,0.42f,0.52f,0.64f,0.76f,0.84f};
            attribution = "Phillip Island layout inspired by OpenStreetMap data via Mini Skyline. (c) OpenStreetMap contributors, ODbL.";
        }
    }
}
