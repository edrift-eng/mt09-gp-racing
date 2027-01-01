package com.edrift.mt09gp.game;

/**
 * Screen-space weather effects model (v1.9.29, Justin: rain water
 * across the screen "but not enough to make it annoying", sunny
 * sun glare). Pure Java so intensity caps are headless-testable:
 * droplets stay sparse and faint at every speed, glare only when
 * actually facing the sun and never whites out the view.
 */
public final class WeatherFxModel {
    private WeatherFxModel() {}

    /** Hard caps: the whole point is subtle. */
    public static final int MAX_DROPLETS = 34;
    public static final float MAX_DROP_ALPHA = 0.30f;
    public static final float MAX_GLARE = 0.38f;

    private static float clamp01(float v) {
        return v < 0f ? 0f : v > 1f ? 1f : v;
    }

    /** Droplets visible at speed (m/s): a few at rest, sparse
     *  streaking drops at pace, capped well below annoyance. */
    public static int dropletCount(float speedMs) {
        float f = clamp01(Math.abs(speedMs) / 55f);
        return 10 + Math.round((MAX_DROPLETS - 10) * f);
    }

    /** Per-droplet alpha: faint at rest, slightly clearer streaks
     *  at speed, never opaque. */
    public static float dropletAlpha(float speedMs) {
        float f = clamp01(Math.abs(speedMs) / 55f);
        return 0.14f + (MAX_DROP_ALPHA - 0.14f) * f;
    }

    /** Streak length factor: drops sit round at rest and stretch
     *  sideways/up-screen as airflow rises. */
    public static float streakFactor(float speedMs) {
        return clamp01(Math.abs(speedMs) / 55f);
    }

    /**
     * Glare strength 0..MAX_GLARE from the dot product of camera
     * forward (xz) with the horizontal sun direction. Zero unless
     * facing within ~55 degrees of the sun; smooth ramp, capped.
     */
    public static float glareStrength(float forwardX, float forwardZ,
                                      float sunX, float sunZ) {
        float fl = (float) Math.hypot(forwardX, forwardZ);
        float sl = (float) Math.hypot(sunX, sunZ);
        if (fl < 1e-6f || sl < 1e-6f) return 0f;
        float dot = (forwardX * sunX + forwardZ * sunZ) / (fl * sl);
        float f = clamp01((dot - 0.55f) / 0.45f);
        return MAX_GLARE * f * f * (3f - 2f * f); // smoothstep
    }

    /** Screen x (0..1) where the sun sits relative to view centre,
     *  from the signed angle between forward and sun azimuth.
     *  Positive = sun to the right. Clamped to the frame edges. */
    public static float glareScreenX(float forwardX, float forwardZ,
                                     float sunX, float sunZ) {
        float cross = forwardX * sunZ - forwardZ * sunX;
        float dot = forwardX * sunX + forwardZ * sunZ;
        float ang = (float) Math.atan2(cross, dot); // +ve: sun right
        float f = ang / 1.05f; // ~60 degree half-FOV
        if (f < -1f) f = -1f;
        if (f > 1f) f = 1f;
        return 0.5f + 0.5f * f;
    }
}
