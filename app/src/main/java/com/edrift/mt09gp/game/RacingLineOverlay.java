package com.edrift.mt09gp.game;

/**
 * Semi-transparent racing-line overlay model (v1.9.18): the
 * generated racing line coloured by braking demand ahead --
 * blue by default, orange where lighter braking is needed, red
 * where heavy braking is needed. Pure Java, headless-testable;
 * GlRenderer turns it into a ribbon mesh.
 *
 * The speed profile is grip-limited (mu from surface/weather/
 * handling) with a backward braking pass at the selected
 * generation's brake deceleration (weather-scaled), so braking
 * zones lengthen in the wet and shorten on better-braking gens.
 * Zone classification uses the deceleration the profile demands
 * at each sample relative to that brake capacity.
 */
public final class RacingLineOverlay {
    public static final int ZONE_BLUE = 0;
    public static final int ZONE_ORANGE = 1;
    public static final int ZONE_RED = 2;

    /** Ribbon half-width (m): inside the edge lines, kerbs clear. */
    public static final float HALF_WIDTH = 0.85f;
    /** Vertex alpha for the semi-transparent ribbon. */
    public static final float ALPHA = 0.42f;

    public final float[] lat;    // racing-line lateral per sample
    public final float[] speedMs;
    public final byte[] zone;    // ZONE_* per sample
    public final float brakeDecel;

    private RacingLineOverlay(float[] lat, float[] speedMs, byte[] zone,
                              float brakeDecel) {
        this.lat = lat;
        this.speedMs = speedMs;
        this.zone = zone;
        this.brakeDecel = brakeDecel;
    }

    /** sRGB colour per zone (blue / orange / red). */
    public static float[] zoneColour(int zone) {
        switch (zone) {
            case ZONE_RED: return new float[]{0.92f, 0.10f, 0.10f};
            case ZONE_ORANGE: return new float[]{1.00f, 0.52f, 0.05f};
            default: return new float[]{0.10f, 0.42f, 1.00f};
        }
    }

    /**
     * Build from centreline samples.
     *
     * @param cum        cumulative distance per sample
     * @param curvature  signed curvature 1/m per sample
     * @param length     circuit length m
     * @param width      track width m
     * @param mu         effective lateral grip coefficient
     * @param brakeDecel available braking deceleration m/s^2
     *                   (per-gen spec x weather brake factor)
     */
    public static RacingLineOverlay build(float[] cum, float[] curvature,
                                          float length, float width,
                                          float mu, float brakeDecel) {
        int n = curvature.length;
        int ws = Math.max(1, Math.min(8,
                Math.round(10f * n / Math.max(1f, length)))); // v1.9.43 density
        RacingLine line = RacingLine.generate(cum, curvature, length,
                width, mu);
        float[] lat = line.lineLat;
        // Keep the ribbon clear of edge lines/kerbs.
        float maxLat = width * 0.5f - HALF_WIDTH - 0.45f;
        for (int i = 0; i < n; i++) {
            lat[i] = BikeDynamics.clamp(lat[i], -maxLat, maxLat);
        }
        float decel = Math.max(4f, brakeDecel);
        // Grip-limited speed, then braking/acceleration passes at
        // this bike's real brake capacity (drive ~7 m/s^2).
        float[] v = new float[n];
        for (int i = 0; i < n; i++) {
            float k = Math.abs(curvature[i]);
            v[i] = k > 0.0004f
                    ? (float) Math.sqrt(mu * BikeDynamics.G / k) : 68f;
            v[i] = BikeDynamics.clamp(v[i], 10f, 68f);
        }
        for (int pass = 0; pass < 3; pass++) {
            for (int i = n - 1; i >= 0; i--) {
                int j = (i + 1) % n;
                float ds = segment(cum, i, length);
                float vmax = (float) Math.sqrt(
                        v[j] * v[j] + 2f * decel * ds);
                if (v[i] > vmax) v[i] = vmax;
            }
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                float ds = segment(cum, i, length);
                float vmax = (float) Math.sqrt(v[i] * v[i] + 2f * 7f * ds);
                if (v[j] > vmax) v[j] = vmax;
            }
        }
        // Braking demand per sample: a = -v dv/ds where slowing.
        // Smooth over a few samples so zones read as bands, then
        // classify against brake capacity.
        float[] demand = new float[n];
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float ds = segment(cum, i, length);
            float a = -v[i] * (v[j] - v[i]) / ds;
            demand[i] = Math.max(0f, a);
        }
        float[] smooth = new float[n];
        for (int i = 0; i < n; i++) {
            float sum = 0f, wsum = 0f;
            for (int k = -3 * ws; k <= 3 * ws; k++) {
                float w = 1f - Math.abs(k) / (4f * ws);
                sum += demand[(i + k + n) % n] * w;
                wsum += w;
            }
            smooth[i] = sum / wsum;
        }
        byte[] zone = new byte[n];
        for (int i = 0; i < n; i++) {
            float frac = smooth[i] / decel;
            zone[i] = (byte) (frac >= 0.62f ? ZONE_RED
                    : frac >= 0.22f ? ZONE_ORANGE : ZONE_BLUE);
        }
        // Dilate braking zones slightly upstream so the colour
        // change warns before the braking point, not at it.
        byte[] dilated = zone.clone();
        for (int i = 0; i < n; i++) {
            if (zone[i] == ZONE_BLUE) continue;
            for (int k = 1; k <= 2 * ws; k++) {
                int j = (i - k + n) % n;
                if (dilated[j] < zone[i]) dilated[j] = zone[i];
            }
        }
        return new RacingLineOverlay(lat, v, dilated, decel);
    }

    private static float segment(float[] cum, int i, float length) {
        int n = cum.length;
        float ds = (i + 1 < n ? cum[i + 1] : length) - cum[i];
        return Math.max(1f, ds);
    }

    public int countZone(int z) {
        int c = 0;
        for (byte b : zone) if (b == z) c++;
        return c;
    }
}
