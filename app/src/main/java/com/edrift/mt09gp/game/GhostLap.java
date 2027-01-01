package com.edrift.mt09gp.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Recorded lap for ghost racing + replay (v1.9.23). Samples at
 *  10 Hz: t, x, y, z, heading, lean, speed, gear. Compact text
 *  encoding for SharedPreferences persistence of personal bests. */
public final class GhostLap {
    public static final float SAMPLE_DT = 0.1f;
    public final List<float[]> samples = new ArrayList<float[]>();
    public float lapTime = 0f;
    public final float[] sectors = new float[3]; // cumulative split times
    private float sinceSample = 1f;

    public void clear() {
        samples.clear(); lapTime = 0f;
        sectors[0] = sectors[1] = sectors[2] = 0f;
        sinceSample = 1f;
    }
    public boolean isEmpty() { return samples.size() < 10; }
    public float duration() {
        return samples.isEmpty() ? 0f : samples.get(samples.size() - 1)[0];
    }
    public void record(float dt, float t, float x, float y, float z,
                       float heading, float lean, float speed, int gear) {
        sinceSample += dt;
        if (sinceSample < SAMPLE_DT && !samples.isEmpty()) return;
        sinceSample = 0f;
        samples.add(new float[]{t, x, y, z, heading, lean, speed, gear});
    }
    /** Interpolated pose at time t into out[8]; false if no data. */
    public boolean poseAt(float t, float[] out) {
        if (samples.isEmpty()) return false;
        if (t <= samples.get(0)[0]) {
            System.arraycopy(samples.get(0), 0, out, 0, 8); return true;
        }
        int lo = 0, hi = samples.size() - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (samples.get(mid)[0] <= t) lo = mid; else hi = mid - 1;
        }
        float[] a = samples.get(lo);
        if (lo >= samples.size() - 1) {
            System.arraycopy(a, 0, out, 0, 8); return true;
        }
        float[] b = samples.get(lo + 1);
        float f = (t - a[0]) / Math.max(0.001f, b[0] - a[0]);
        f = Math.max(0f, Math.min(1f, f));
        for (int i = 0; i < 8; i++) out[i] = a[i] + (b[i] - a[i]) * f;
        // Heading wrap-safe interpolation.
        float dh = b[4] - a[4];
        while (dh > Math.PI) dh -= 2 * Math.PI;
        while (dh < -Math.PI) dh += 2 * Math.PI;
        out[4] = a[4] + dh * f;
        return true;
    }
    public GhostLap copy() {
        GhostLap g = new GhostLap();
        for (float[] s : samples) g.samples.add(s.clone());
        g.lapTime = lapTime;
        System.arraycopy(sectors, 0, g.sectors, 0, 3);
        return g;
    }
    /** "lapTime;s1,s2,s3;t,x,y,z,h,lean,v,g;..." decimetres/centirad. */
    public String encode() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "%.2f;%.2f,%.2f,%.2f",
                lapTime, sectors[0], sectors[1], sectors[2]));
        for (float[] s : samples) {
            sb.append(';').append(String.format(Locale.US,
                    "%.1f,%d,%d,%d,%d,%d,%d,%d", s[0],
                    Math.round(s[1] * 10), Math.round(s[2] * 10),
                    Math.round(s[3] * 10), Math.round(s[4] * 100),
                    Math.round(s[5] * 100), Math.round(s[6] * 10),
                    Math.round(s[7])));
        }
        return sb.toString();
    }
    public static GhostLap decode(String s) {
        GhostLap g = new GhostLap();
        if (s == null || s.length() < 10) return g;
        try {
            String[] parts = s.split(";");
            g.lapTime = Float.parseFloat(parts[0]);
            String[] sec = parts[1].split(",");
            for (int i = 0; i < 3 && i < sec.length; i++)
                g.sectors[i] = Float.parseFloat(sec[i]);
            for (int i = 2; i < parts.length; i++) {
                String[] p = parts[i].split(",");
                if (p.length < 8) continue;
                g.samples.add(new float[]{
                        Float.parseFloat(p[0]),
                        Integer.parseInt(p[1]) / 10f,
                        Integer.parseInt(p[2]) / 10f,
                        Integer.parseInt(p[3]) / 10f,
                        Integer.parseInt(p[4]) / 100f,
                        Integer.parseInt(p[5]) / 100f,
                        Integer.parseInt(p[6]) / 10f,
                        Integer.parseInt(p[7])});
            }
        } catch (Exception ignored) { return new GhostLap(); }
        return g;
    }
}
