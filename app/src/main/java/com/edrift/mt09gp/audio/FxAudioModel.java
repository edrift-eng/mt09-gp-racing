package com.edrift.mt09gp.audio;

/**
 * Packaged crash/brake/traction/tyre FX (v1.9.18): offline-rendered
 * OGG assets in assets/fx (tools/fx/render_fx.py, original
 * synthesis), decoded once by EngineLoopBank and mixed by
 * AudioEngine at near-zero CPU. This class is the pure gain/path
 * model so headless tests can assert the curves. Synth crash/kerb
 * remain the fail-soft fallback if an asset fails to decode.
 */
public final class FxAudioModel {
    private FxAudioModel() {}

    // Surface codes shared with GameState.audioSurface.
    public static final int SURFACE_ASPHALT = 0;
    public static final int SURFACE_GRASS = 1;
    public static final int SURFACE_GRAVEL = 2;

    // Loop indices in the FX bank.
    public static final int LOOP_BRAKE = 0;
    public static final int LOOP_SLIDE = 1;
    public static final int LOOP_SPIN = 2;
    public static final int LOOP_TYRE_ASPHALT = 3;
    public static final int LOOP_TYRE_GRASS = 4;
    public static final int LOOP_TYRE_GRAVEL = 5;
    public static final int LOOP_COUNT = 6;

    private static final String[] LOOP_PATHS = {
            "fx/brake_squeal.ogg", "fx/slide_squeal.ogg",
            "fx/wheelspin.ogg", "fx/tyre_asphalt.ogg",
            "fx/tyre_grass.ogg", "fx/tyre_gravel.ogg"};
    private static final String[] CRASH_PATHS = {
            "fx/crash_light.ogg", "fx/crash_medium.ogg",
            "fx/crash_heavy.ogg"};

    public static String loopPath(int loop) {
        return LOOP_PATHS[Math.max(0, Math.min(LOOP_COUNT - 1, loop))];
    }

    public static String crashPath(int severity) {
        return CRASH_PATHS[Math.max(0, Math.min(2, severity))];
    }

    /**
     * Crash severity 0 light / 1 medium / 2 heavy from impact speed
     * and outcome: a full wall crash is at least medium, a fast
     * deflect is light/medium by speed.
     */
    public static int crashSeverity(float speedMs, boolean fullCrash) {
        float kmh = Math.abs(speedMs) * 3.6f;
        if (fullCrash) return kmh >= 110f ? 2 : 1;
        return kmh >= 130f ? 1 : 0;
    }

    /**
     * Surface classification matching the rendered world: road +
     * kerb = asphalt; beyond the kerb, the outside of a real corner
     * (|curvature| >= 0.006, GlRenderer.buildGravel) is a gravel
     * trap, everything else grass.
     */
    public static int surfaceAt(float lateral, float halfWidth,
                                float curvature) {
        float a = Math.abs(lateral);
        if (a <= halfWidth + 1.2f) return SURFACE_ASPHALT;
        int outside = curvature > 0 ? -1 : 1;
        if (Math.abs(curvature) >= 0.006f
                && (lateral > 0 ? 1 : -1) == outside) {
            return SURFACE_GRAVEL;
        }
        return SURFACE_GRASS;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    // v1.9.19: squeal peaks cut ~9 dB after on-device report that
    // brake/tyre squeal was too loud (brake 0.34 -> 0.12, slide
    // 0.42 -> 0.15, spin 0.36 -> 0.20). Still an audible cue.
    public static final float BRAKE_GAIN_PEAK = 0.12f;
    public static final float SLIDE_GAIN_PEAK = 0.15f;
    public static final float SPIN_GAIN_PEAK = 0.20f;

    /** Brake squeal gain: needs real brake pressure and speed;
     *  loudest mid-speed, fades as the bike stops. */
    public static float brakeGain(float brake01, float speedKmh,
                                  int surface) {
        float b = clamp01((brake01 - 0.25f) / 0.75f);
        float s = clamp01(speedKmh / 90f)
                * (0.35f + 0.65f * clamp01(speedKmh / 25f));
        float surf = surface == SURFACE_ASPHALT ? 1f : 0.35f;
        return BRAKE_GAIN_PEAK * b * b * s * surf;
    }

    /** Tyre slide squeal gain from combined slip/grip saturation. */
    public static float slideGain(float slip01, float speedKmh,
                                  int surface) {
        float s = clamp01((slip01 - 0.25f) / 0.75f);
        float surf = surface == SURFACE_ASPHALT ? 1f
                : surface == SURFACE_GRAVEL ? 0.45f : 0.25f;
        return SLIDE_GAIN_PEAK * s * clamp01(speedKmh / 45f) * surf;
    }

    /** Wheelspin gain from rear slip under power. */
    public static float spinGain(float rearSlip01, float throttle01,
                                 int surface) {
        float s = clamp01((rearSlip01 - 0.15f) / 0.85f);
        float surf = surface == SURFACE_ASPHALT ? 0.8f
                : surface == SURFACE_GRAVEL ? 1f : 0.7f;
        return SPIN_GAIN_PEAK * s * clamp01(throttle01) * surf;
    }

    /**
     * Tyre rolling gain for one surface loop: only the current
     * surface sounds (crossfaded in the mixer by gain smoothing),
     * rising with speed; gravel/grass louder than asphalt.
     */
    public static float tyreGain(int loopSurface, int surface,
                                 float speedKmh) {
        if (loopSurface != surface) return 0f;
        float s = clamp01(speedKmh / 130f);
        // v1.9.32: road/tyre noise cut ~4.4-5.0 dB so it no
        // longer drowns the engine (was 0.16 / 0.30 / 0.38).
        float base = surface == SURFACE_ASPHALT ? 0.09f
                : surface == SURFACE_GRASS ? 0.18f : 0.23f;
        return base * s * (0.4f + 0.6f * s);
    }

    /** Loop playback rate by speed (pitch rises with road speed). */
    public static float loopRate(int loop, float speedKmh) {
        float s = clamp01(speedKmh / 200f);
        if (loop == LOOP_BRAKE) return 0.92f + 0.18f * s;
        if (loop == LOOP_SLIDE || loop == LOOP_SPIN) {
            return 0.90f + 0.30f * s;
        }
        return 0.72f + 0.65f * s; // tyre rolling
    }
}
