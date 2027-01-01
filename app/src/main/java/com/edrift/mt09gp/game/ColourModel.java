package com.edrift.mt09gp.game;

/** Colour pipeline constants/formulas (v1.9.2 washed-out fix).
 * Authored colours are sRGB; shaders decode albedo to linear,
 * light in linear, ACES tone-map, then sRGB-encode for display. */
public final class ColourModel {
    public static final float[] MENU_SUN = {0.92f, 0.84f, 0.72f};
    public static final float[] MENU_AMB = {0.16f, 0.18f, 0.22f};
    public static final float MENU_EXPOSURE = 0.92f;
    public static final float RACE_EXPOSURE_SUNNY = 0.92f;
    public static final float RACE_EXPOSURE_CLOUDY = 0.94f;
    public static final float RACE_EXPOSURE_RAIN = 0.96f;
    public static final float RACE_AMB_SUNNY = 0.30f;
    public static final float RACE_AMB_RAIN = 0.42f;
    public static final float RACE_EXPOSURE_NIGHT = 1.05f;
    public static final float RACE_AMB_NIGHT = 0.55f;

    private ColourModel() {}

    public static float srgbToLinear(float c) {
        c = Math.max(0f, Math.min(1f, c));
        return c <= 0.04045f ? c / 12.92f
                : (float) Math.pow((c + 0.055f) / 1.055f, 2.4f);
    }

    public static float linearToSrgb(float c) {
        c = Math.max(0f, c);
        return c <= 0.0031308f ? c * 12.92f
                : 1.055f * (float) Math.pow(c, 1f / 2.4f) - 0.055f;
    }

    public static float aces(float x) {
        float v = (x * (2.51f * x + 0.03f))
                / (x * (2.43f * x + 0.59f) + 0.14f);
        return Math.max(0f, Math.min(1f, v));
    }

    /** Display value for an sRGB albedo under a linear light sum. */
    public static float display(float srgbAlbedo, float light,
                                float exposure) {
        return linearToSrgb(aces(
                srgbToLinear(srgbAlbedo) * light * exposure));
    }
}
