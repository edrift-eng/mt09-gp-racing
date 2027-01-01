package com.edrift.mt09gp.game;

import java.util.ArrayList;
import java.util.List;

/**
 * Racing line generated from centreline curvature (v1.8): a
 * minimum-curvature-ish lateral offset within the track width, a
 * grip-limited speed profile, and per-corner braking / apex /
 * throttle-pickup points. Used by AI riders, the rubber build-up line
 * and surface grip. Pure Java, headless-testable.
 */
public final class RacingLine {
    public final float[] lineLat;    // lateral offset per centreline sample
    public final float[] speedMs;    // grip-limited target speed per sample
    public final float length;
    public final float width;
    public final Corner[] corners;

    public static final class Corner {
        public float brakeS, apexS, pickupS;
        public float apexSpeed, approachSpeed;
        public int direction; // +1 right, -1 left
    }

    private RacingLine(float[] lineLat, float[] speedMs, float length,
                       float width, Corner[] corners) {
        this.lineLat = lineLat;
        this.speedMs = speedMs;
        this.length = length;
        this.width = width;
        this.corners = corners;
    }

    /**
     * Generate from sampled curvature. {@code cum} is cumulative distance
     * per sample, {@code curvature} signed 1/m (+ right).
     */
    public static RacingLine generate(float[] cum, float[] curvature,
                                      float length, float width, float mu) {
        int n = curvature.length;
        // v1.9.43: windows were tuned in 10 m samples; scale by
        // sample density so AI line/corners are unchanged at 2 m.
        int ws = Math.max(1, Math.min(8,
                Math.round(10f * n / Math.max(1f, length))));
        float[] lat = new float[n];
        // Minimum-curvature-ish: sit inside the upcoming corner, smoothed
        // over a window so the line flows wide-in, apex, wide-out.
        for (int i = 0; i < n; i++) {
            float sum = 0f, wsum = 0f;
            for (int k = -14 * ws; k <= 14 * ws; k++) {
                float w = 1f - Math.abs(k) / (15f * ws);
                sum += curvature[(i + k + n) % n] * w;
                wsum += w;
            }
            float smoothed = sum / wsum;
            lat[i] = BikeDynamics.clamp(smoothed * 300f, -1f, 1f)
                    * width * 0.34f;
        }
        // Grip-limited speed profile with braking/acceleration passes.
        float[] v = new float[n];
        for (int i = 0; i < n; i++) {
            float k = Math.abs(curvature[i]);
            v[i] = k > 0.0004f
                    ? (float) Math.sqrt(mu * BikeDynamics.G / k) : 68f;
            v[i] = BikeDynamics.clamp(v[i], 10f, 68f);
        }
        // Backward pass: braking at ~11 m/s^2. Forward: drive ~7 m/s^2.
        for (int pass = 0; pass < 2; pass++) {
            for (int i = n - 1; i >= 0; i--) {
                int j = (i + 1) % n;
                float ds = segment(cum, i, length);
                float vmax = (float) Math.sqrt(v[j] * v[j] + 2f * 11f * ds);
                if (v[i] > vmax) v[i] = vmax;
            }
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float ds = segment(cum, i, length);
                float vmax = (float) Math.sqrt(v[i] * v[i] + 2f * 7f * ds);
                if (v[j] > vmax) v[j] = vmax;
            }
        }
        // Corners: local curvature peaks above threshold, merged.
        List<Corner> corners = new ArrayList<Corner>();
        int lastApex = -1000;
        for (int i = 0; i < n; i++) {
            float k = Math.abs(curvature[i]);
            if (k < 0.006f) continue;
            boolean peak = true;
            for (int d = -6 * ws; d <= 6 * ws; d++) {
                if (Math.abs(curvature[(i + d + n) % n]) > k) { peak = false; break; }
            }
            if (!peak || i - lastApex < 18 * ws) continue;
            lastApex = i;
            Corner c = new Corner();
            c.apexS = cum[i];
            c.apexSpeed = v[i];
            c.direction = curvature[i] >= 0 ? 1 : -1;
            // Approach speed: fastest in the 400 m before the apex.
            float approach = c.apexSpeed;
            for (int d = 1; d <= 60 * ws; d++) {
                approach = Math.max(approach, v[(i - d + n) % n]);
            }
            c.approachSpeed = approach;
            float brakeDist = Math.max(12f,
                    (approach * approach - c.apexSpeed * c.apexSpeed)
                            / (2f * 11f));
            c.brakeS = wrap(c.apexS - brakeDist, length);
            float pickupDist = 25f + c.apexSpeed * 1.1f;
            c.pickupS = wrap(c.apexS + pickupDist, length);
            corners.add(c);
        }
        return new RacingLine(lat, v, length, width,
                corners.toArray(new Corner[0]));
    }

    private static float segment(float[] cum, int i, float length) {
        int n = cum.length;
        float ds = (i + 1 < n ? cum[i + 1] : length) - cum[i];
        return Math.max(1f, ds);
    }

    private static float wrap(float s, float length) {
        s %= length;
        return s < 0 ? s + length : s;
    }

    private int indexAt(float s, float[] cum) {
        float w = wrap(s, length);
        int lo = 0, hi = cum.length - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (cum[mid] <= w) lo = mid; else hi = mid - 1;
        }
        return lo;
    }

    /** Racing-line lateral offset at distance s. */
    public float latAt(float s, float[] cum) {
        return lineLat[indexAt(s, cum)];
    }

    /** Grip-limited target speed at distance s. */
    public float speedAt(float s, float[] cum) {
        return speedMs[indexAt(s, cum)];
    }
}
