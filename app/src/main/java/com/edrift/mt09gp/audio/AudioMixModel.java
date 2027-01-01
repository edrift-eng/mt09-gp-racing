package com.edrift.mt09gp.audio;

/**
 * v1.9.32 mix rebalance (Justin on-device: "Make the
 * engine/exhaust sound louder as the road or wind noise seems to
 * be drowning it out").
 *
 * Packaged engine/exhaust loops 1.20 -> 1.65 (+2.8 dB); synth
 * fallback engine level x1.35 (+2.6 dB); exhaust preview
 * 1.05 -> 1.35 (+2.2 dB). Wind 0.50 -> 0.30 (-4.4 dB), tyre
 * rolling bases cut ~4.4-5.0 dB (FxAudioModel), rain hiss
 * 0.15 -> 0.10 (-3.5 dB), kerb rumble ~-3.6 dB. Net
 * engine-over-wind/road swing is about 7 dB. Pops/blips, music
 * ducking and E VOL scaling are unchanged; the existing soft
 * clipper still bounds the sum, so no new clipping path.
 */
public final class AudioMixModel {
    private AudioMixModel() {}

    public static final float ENGINE_LOOP_GAIN = 1.65f;
    public static final float SYNTH_ENGINE_MUL = 1.35f;
    public static final float PREVIEW_GAIN = 1.35f;
    public static final float WIND_GAIN = 0.30f;
    public static final float RAIN_GAIN = 0.10f;
    public static final float KERB_BASE = 0.07f;
    public static final float KERB_SPEED = 0.10f;

    /** Wind target gain at a road speed (before E VOL). */
    public static float windGain(float speedKmh) {
        float s = Math.max(0f, Math.min(1f, speedKmh / 240f));
        return WIND_GAIN * s * (0.35f + 0.65f * s);
    }
}
