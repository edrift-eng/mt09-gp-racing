package com.edrift.mt09gp.game;

/**
 * Per-circuit lighting presets (v1.8): sun angle through the day from
 * each track's latitude, hemisphere/sky tint and haze character for its
 * typical weather. The game defaults to the late-afternoon hero look
 * (17:00 local); weather randomisation adapts within the preset.
 * Pure Java, headless-testable.
 */
public final class CircuitLighting {
    public final String name;
    public final float latitudeDeg;
    public final float[] skyTop, skyHorizon, sunColour, fogColour;
    public final float haze;       // 0..1 distant haze strength
    public final float sunWarmth;  // extra warm tint at low sun

    private CircuitLighting(String name, float lat, float[] top, float[] hor,
                            float[] sun, float[] fog, float haze, float warmth) {
        this.name = name;
        this.latitudeDeg = lat;
        this.skyTop = top;
        this.skyHorizon = hor;
        this.sunColour = sun;
        this.fogColour = fog;
        this.haze = haze;
        this.sunWarmth = warmth;
    }

    private static float[] rgb(float r, float g, float b) {
        return new float[]{r, g, b};
    }

    /** Presets by theme index: 0 Phillip Island, 1 Mugello, 2 Silverstone, 3 Laguna. */
    public static CircuitLighting forTheme(int theme) {
        switch (theme) {
            case 1: // Mugello 43.96N: warm Tuscan haze, golden hills
                return new CircuitLighting("Mugello", 43.96f,
                        rgb(0.30f, 0.48f, 0.78f), rgb(0.92f, 0.80f, 0.62f),
                        rgb(1.60f, 1.18f, 0.76f), rgb(0.84f, 0.76f, 0.66f),
                        0.55f, 1.10f);
            case 2: // Silverstone 52.07N: high latitude, pale light, grey-green
                return new CircuitLighting("Silverstone", 52.07f,
                        rgb(0.36f, 0.50f, 0.72f), rgb(0.84f, 0.84f, 0.80f),
                        rgb(1.38f, 1.16f, 0.88f), rgb(0.78f, 0.80f, 0.78f),
                        0.45f, 0.92f);
            case 3: // Laguna Seca 36.58N: dry Californian clarity, oak gold
                return new CircuitLighting("Laguna Seca", 36.58f,
                        rgb(0.24f, 0.46f, 0.82f), rgb(0.94f, 0.82f, 0.64f),
                        rgb(1.65f, 1.22f, 0.80f), rgb(0.86f, 0.78f, 0.68f),
                        0.35f, 1.05f);
            default: // Phillip Island -38.50: southern hemisphere, sea glare
                return new CircuitLighting("Phillip Island", -38.50f,
                        rgb(0.26f, 0.50f, 0.84f), rgb(0.90f, 0.84f, 0.72f),
                        rgb(1.58f, 1.20f, 0.82f), rgb(0.82f, 0.80f, 0.74f),
                        0.50f, 1.0f);
        }
    }

    /**
     * Sun direction (unit, pointing from scene toward sun) for a local
     * hour. Southern-hemisphere tracks get the sun through the north,
     * so shadows fall the other way; higher latitude = lower sun.
     */
    public float[] sunDirection(float hour) {
        float dayT = BikeDynamics.clamp((hour - 6f) / 13f, 0f, 1f); // 06-19
        float azimuth = (float) Math.PI * (0.15f + 0.85f * dayT);
        float maxElev = (float) Math.toRadians(
                72f - Math.abs(latitudeDeg) * 0.55f);
        float elev = (float) Math.sin(dayT * Math.PI) * maxElev;
        elev = Math.max(elev, 0.10f);
        float hemi = latitudeDeg < 0 ? -1f : 1f;
        float x = (float) (Math.cos(azimuth) * Math.cos(elev)) * hemi;
        float y = (float) Math.sin(elev);
        float z = (float) (Math.sin(azimuth) * Math.cos(elev)) * -hemi;
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / len, y / len, z / len};
    }

    /** Hero late-afternoon sun used in game. */
    public float[] heroSunDirection() { return sunDirection(17.1f); }
}
