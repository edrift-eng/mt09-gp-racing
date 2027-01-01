package com.edrift.mt09gp.audio;

/**
 * CP3 engine-audio layer model (v1.8): RPM-layered synthesised loops
 * crossfaded by rev band, load-dependent blends (induction / exhaust /
 * whine), and stock vs aftermarket exhaust voicing. Pure Java so layer
 * continuity and setting mapping are headless-testable; AudioEngine
 * renders the actual samples with its uneven-firing pulse train.
 */
public final class EngineAudioModel {
    /** Rev-band layer centres, rpm. */
    public static final float[] LAYER_CENTRES =
            {1400f, 3200f, 5200f, 7200f, 9200f, 11000f};
    public static final int LAYERS = LAYER_CENTRES.length;

    private EngineAudioModel() {}

    /**
     * Crossfade weights per RPM layer: triangular windows, always
     * summing to 1, continuous everywhere (no clicks at band edges).
     */
    public static float[] layerWeights(float rpm) {
        return layerWeightsInto(rpm, new float[LAYERS]);
    }

    /** Allocation-free variant for the audio render thread (v1.9.12). */
    public static float[] layerWeightsInto(float rpm, float[] w) {
        for (int i = 0; i < LAYERS; i++) w[i] = 0f;
        if (rpm <= LAYER_CENTRES[0]) { w[0] = 1f; return w; }
        if (rpm >= LAYER_CENTRES[LAYERS - 1]) { w[LAYERS - 1] = 1f; return w; }
        for (int i = 1; i < LAYERS; i++) {
            if (rpm <= LAYER_CENTRES[i]) {
                float t = (rpm - LAYER_CENTRES[i - 1])
                        / (LAYER_CENTRES[i] - LAYER_CENTRES[i - 1]);
                // Smoothstep crossfade: derivative zero at band centres.
                float s = t * t * (3f - 2f * t);
                w[i - 1] = 1f - s;
                w[i] = s;
                return w;
            }
        }
        w[LAYERS - 1] = 1f;
        return w;
    }

    /** Per-layer harmonic brightness: higher bands bark harder. */
    public static float layerBrightness(int layer) {
        return 0.55f + 0.09f * layer;
    }

    /** Load blend gains {induction, exhaust, whine} for throttle/load. */
    public static float[] loadBlend(float throttle, float rpm) {
        return loadBlendInto(throttle, rpm, new float[3]);
    }

    /** Allocation-free variant for the audio render thread (v1.9.12). */
    public static float[] loadBlendInto(float throttle, float rpm,
                                        float[] out) {
        float t = Math.max(0f, Math.min(1f, throttle));
        float revT = Math.max(0f, Math.min(1f, (rpm - 2000f) / 8000f));
        float induction = 0.25f + 1.15f * t * t;
        float exhaust = 0.55f + 0.75f * t;
        float whine = 0.15f + 0.85f * revT * (0.35f + 0.65f * t);
        out[0] = induction; out[1] = exhaust; out[2] = whine;
        return out;
    }

    // Exhaust selection (v1.9.4, user-requested menu labels; all
    // sound is original synthesis, no sampled clips): stock, plus
    // two distinct aftermarket characters, both deeper and louder.
    public static final int EXHAUST_STOCK = 0;
    public static final int EXHAUST_AKRAPOVIC = 1;
    public static final int EXHAUST_YOSHIMURA = 2;
    public static final String[] EXHAUST_NAMES =
            {"STOCK", "AKRAPOVIC", "YOSHIMURA"};
    /** Slight torque/power gain with either aftermarket system. */
    public static final float AFTERMARKET_TORQUE_BOOST = 1.035f;

    public static int clampExhaust(int v) {
        return Math.max(0, Math.min(2, v));
    }

    public static float torqueBoost(int exhaust) {
        return clampExhaust(exhaust) == EXHAUST_STOCK
                ? 1f : AFTERMARKET_TORQUE_BOOST;
    }

    /**
     * Exhaust voicing multipliers {level, crackle, induction,
     * brightness, bass, rasp}. Akrapovic: smoother, deepest bass,
     * moderate rasp. Yoshimura: louder, raspier high bark, most
     * crackle, less bass than the Akrapovic. Both deeper (bass)
     * and louder (level) than stock.
     */
    public static float[] exhaustVoicing(int exhaust) {
        switch (clampExhaust(exhaust)) {
            case EXHAUST_AKRAPOVIC:
                return new float[]{1.28f, 1.50f, 1.05f, 1.05f, 1.45f, 0.55f};
            case EXHAUST_YOSHIMURA:
                return new float[]{1.34f, 2.10f, 1.12f, 1.35f, 1.15f, 1.50f};
            default:
                return new float[]{0.82f, 0.45f, 0.90f, 0.80f, 0.70f, 0.30f};
        }
    }

    /**
     * Decel-pop voicing per exhaust (v1.9.7 louder/deeper/less tinny;
     * v1.9.9 Justin: "deeper and louder — violent sounding pops";
     * v1.9.10 Justin: "a bit too loud now" — level cut ~35% and
     * transient softened, depth/thump/decay/burst/ducking kept):
     * {level, thumpBaseHz, thumpGain, subGain, crackGain, hpCoeff,
     *  decaySeconds, burstChance, transientGain, duck}.
     * Stock keeps the pre-v1.9.7 values exactly (level = old crackle
     * multiplier, 62 Hz base, 0.85 crack, 0.22 hp coeff, 55 ms decay,
     * no burst/transient/duck). Aftermarket v1.9.10 level sits
     * between v1.9.7 and v1.9.9 (Akra 1.90-&gt;3.10-&gt;2.02, Yoshi
     * 2.30-&gt;3.60-&gt;2.34; transient x2.2-&gt;x1.7 / x2.8-&gt;x2.1),
     * keeping the v1.9.9 character: thump
     * fundamental down again (34-&gt;24 / 42-&gt;30 Hz base, with a
     * much smaller rpm lift — see {@link #decelPopThumpHz}), thump and
     * sub-octave body gains up ~50-90%, crack gain up for a bigger
     * transient bang but hpCoeff down further so the bang stays deep
     * rather than tinny, decay lengthened (160-&gt;280 / 130-&gt;230
     * ms), occasional double-pop burst echo, a short transient
     * multiplier on the crack, and sidechain ducking of the engine
     * note so each bang sits clearly above it. The bang is soft-
     * limited in AudioEngine, so the extra level does not hard-clip.
     * Akrapovic deepest/longest; Yoshimura slightly higher, raspier
     * crack, loudest level — characters stay distinct.
     */
    public static float[] decelPopVoicing(int exhaust) {
        switch (clampExhaust(exhaust)) {
            case EXHAUST_AKRAPOVIC:
                return new float[]{2.02f, 24f, 1.75f, 1.05f, 0.55f,
                        0.035f, 0.280f, 0.38f, 1.7f, 0.45f};
            case EXHAUST_YOSHIMURA:
                return new float[]{2.34f, 30f, 1.55f, 0.85f, 0.78f,
                        0.050f, 0.230f, 0.48f, 2.1f, 0.50f};
            default:
                return new float[]{0.45f, 62f, 0.55f, 0.00f, 0.85f,
                        0.22f, 0.055f, 0f, 1f, 0f};
        }
    }

    /**
     * Thump fundamental for a decel pop at lift-off rpm. Stock keeps
     * the original 62 + 55*rpmFactor + 18*rand formula exactly.
     * Aftermarket (v1.9.9) starts far lower and lifts much less with
     * rpm, so even a redline lift-off bangs at chest-thump pitch
     * (Akra 24-51 Hz, Yoshi 30-63 Hz) instead of climbing toward
     * stock pitch; AudioEngine additionally pitch-drops the thump as
     * the bang envelope decays.
     */
    public static float decelPopThumpHz(int exhaust, float rpm,
                                        float rand01) {
        float rpmFactor = Math.max(0f, Math.min(1f, rpm / 10000f));
        float r = Math.max(0f, Math.min(1f, rand01));
        switch (clampExhaust(exhaust)) {
            case EXHAUST_AKRAPOVIC:
                return 24f + 20f * rpmFactor + 7f * r;
            case EXHAUST_YOSHIMURA:
                return 30f + 24f * rpmFactor + 9f * r;
            default:
                return 62f + 55f * rpmFactor + 18f * r;
        }
    }

    // --- Packaged engine loops (v1.9.15) ---
    // Offline-rendered OGG loops in assets/engine, phase-locked to the
    // 720-degree cycle: 3 exhausts x 5 RPM layers x 3 load layers.
    // Original synthesis informed by public MT-09 clip character;
    // no sampled/copied audio. Synth remains fail-soft fallback.
    public static final float[] PACKAGED_CENTRES =
            {1200f, 3500f, 6000f, 8500f, 11000f};
    public static final float[] PACKAGED_LOADS = {0.05f, 0.50f, 1.00f};
    public static final String[] PACKAGED_EXHAUST_DIRS =
            {"stock", "akra", "yoshi"};

    /** 720-degree cycles per loop (~2 s); must match render script. */
    public static int packagedCycles(int layer) {
        return Math.max(8, Math.round(2.0f * PACKAGED_CENTRES[layer] / 120f));
    }

    public static String packagedLoopPath(int exhaust, int layer, int load) {
        return "engine/" + PACKAGED_EXHAUST_DIRS[clampExhaust(exhaust)]
                + "_r" + layer + "_l" + load + ".ogg";
    }

    public static String packagedPopPath(int exhaust, int variant) {
        return "engine/" + PACKAGED_EXHAUST_DIRS[clampExhaust(exhaust)]
                + "_pop" + variant + ".ogg";
    }

    public static String packagedBlipPath(int exhaust) {
        return "engine/" + PACKAGED_EXHAUST_DIRS[clampExhaust(exhaust)]
                + "_blip.ogg";
    }

    /**
     * Bilinear crossfade weights over packaged RPM x load layers,
     * flattened [layer*3+load], summing to 1, smoothstep-continuous.
     * Allocation-free variant for the render thread.
     */
    public static float[] packagedWeightsInto(float rpm, float load,
                                              float[] w) {
        for (int i = 0; i < 15; i++) w[i] = 0f;
        int r0 = 0, r1 = 0;
        float rt = 0f;
        if (rpm >= PACKAGED_CENTRES[4]) {
            r0 = r1 = 4;
        } else if (rpm > PACKAGED_CENTRES[0]) {
            for (int i = 1; i < 5; i++) {
                if (rpm <= PACKAGED_CENTRES[i]) {
                    r0 = i - 1; r1 = i;
                    float t = (rpm - PACKAGED_CENTRES[i - 1])
                            / (PACKAGED_CENTRES[i] - PACKAGED_CENTRES[i - 1]);
                    rt = t * t * (3f - 2f * t);
                    break;
                }
            }
        }
        int l0 = 0, l1 = 0;
        float lt = 0f;
        float ld = Math.max(0f, Math.min(1f, load));
        if (ld >= PACKAGED_LOADS[2]) {
            l0 = l1 = 2;
        } else if (ld > PACKAGED_LOADS[0]) {
            for (int i = 1; i < 3; i++) {
                if (ld <= PACKAGED_LOADS[i]) {
                    l0 = i - 1; l1 = i;
                    float t = (ld - PACKAGED_LOADS[i - 1])
                            / (PACKAGED_LOADS[i] - PACKAGED_LOADS[i - 1]);
                    lt = t * t * (3f - 2f * t);
                    break;
                }
            }
        }
        w[r0 * 3 + l0] += (1f - rt) * (1f - lt);
        w[r0 * 3 + l1] += (1f - rt) * lt;
        w[r1 * 3 + l0] += rt * (1f - lt);
        w[r1 * 3 + l1] += rt * lt;
        return w;
    }

    /** Legacy boolean voicing (true = Akrapovic character). */
    public static float[] exhaustVoicing(boolean aftermarket) {
        return exhaustVoicing(aftermarket ? EXHAUST_AKRAPOVIC : EXHAUST_STOCK);
    }

    /** Persisted setting: 0 stock, 1 Akrapovic, 2 Yoshimura.
     *  (Pre-v1.9.4 saves stored 1 = aftermarket, now Akrapovic.) */
    public static int settingToInt(int exhaust) { return clampExhaust(exhaust); }
    public static int settingFromInt(int v) { return clampExhaust(v); }

    /** Quickshifter character: up = cut+pop, down = auto-blip flare. */
    public static float shiftCutSeconds(boolean up) { return up ? 0.065f : 0.045f; }
    public static float shiftDipGain(boolean up) { return up ? 0.04f : 0.22f; }
    public static float downshiftBlipRpm(float rpm) {
        return Math.min(11200f, rpm * 1.18f + 650f);
    }
}
