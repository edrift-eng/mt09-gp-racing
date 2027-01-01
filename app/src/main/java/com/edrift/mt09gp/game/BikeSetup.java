package com.edrift.mt09gp.game;

/** Per-generation bike setup (v1.9.23): tyre compound, suspension,
 *  gearing and brake bias, with named presets. Pure Java. */
public final class BikeSetup {
    public static final String[] COMPOUNDS = {"SOFT", "MEDIUM", "HARD"};
    public static final String[] PRESETS =
            {"BALANCED", "GRIP", "TOP SPEED", "WET", "CUSTOM"};
    public int compound = 1;      // 0 soft 1 medium 2 hard
    public int suspension = 0;    // -2 soft .. +2 stiff
    public int gearing = 0;       // -2 short .. +2 tall
    public int brakeBias = 0;     // -2 rear .. +2 front
    public int preset = 0;

    public void applyPreset(int p) {
        preset = clamp(p, 0, PRESETS.length - 1);
        switch (preset) {
            case 1: compound = 0; suspension = 1; gearing = -1; brakeBias = 1; break;
            case 2: compound = 2; suspension = 0; gearing = 2; brakeBias = 0; break;
            case 3: compound = 0; suspension = -2; gearing = -1; brakeBias = -1; break;
            case 4: break; // custom keeps current values
            default: compound = 1; suspension = 0; gearing = 0; brakeBias = 0;
        }
    }
    public void cyclePreset() { applyPreset((preset + 1) % PRESETS.length); }
    public void cycleCompound() { compound = (compound + 1) % 3; preset = 4; }
    public void cycleSuspension() { cycleSuspension(2); }
    public void cycleGearing() { cycleGearing(2); }
    public void cycleBrakeBias() { cycleBrakeBias(2); }
    public void cycleSuspension(int max) { suspension = wrap(suspension, max); preset = 4; }
    public void cycleGearing(int max) { gearing = wrap(gearing, max); preset = 4; }
    public void cycleBrakeBias(int max) { brakeBias = wrap(brakeBias, max); preset = 4; }
    private static int wrap(int v) { return wrap(v, 2); }
    private static int wrap(int v, int max) { return v >= max ? -max : v + 1; }
    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : Math.min(v, hi);
    }
    /** Compound grip: soft fastest, hard slowest but durable. */
    public float gripFactor() {
        return compound == 0 ? 1.045f : compound == 2 ? 0.975f : 1.0f;
    }
    public float wearRate() {
        return compound == 0 ? 1.55f : compound == 2 ? 0.55f : 1.0f;
    }
    /** Stiffer suspension: quicker response, slightly less bump grip. */
    public float suspensionDampingScale() { return 1f + suspension * 0.14f; }
    public float suspensionGripFactor() { return 1f - Math.abs(suspension) * 0.006f
            + suspension * 0.004f; }
    /** Tall gearing raises each gear top speed, short gearing lowers. */
    public float gearTopScale() { return 1f + gearing * 0.035f; }
    public float driveFactor() { return 1f - gearing * 0.028f; }
    /** Front bias brakes harder until the rear gets too light. */
    public float brakeFactor() { return 1f + brakeBias * 0.018f
            - (brakeBias == 2 ? 0.02f : 0f); }
    public float frontBiasShift() { return brakeBias * 0.035f; }

    public String encode() {
        return compound + "," + suspension + "," + gearing + ","
                + brakeBias + "," + preset;
    }
    public static BikeSetup decode(String s) {
        BikeSetup b = new BikeSetup();
        if (s == null) return b;
        try {
            String[] p = s.split(",");
            if (p.length >= 5) {
                b.compound = clamp(Integer.parseInt(p[0]), 0, 2);
                b.suspension = clamp(Integer.parseInt(p[1]), -3, 3);
                b.gearing = clamp(Integer.parseInt(p[2]), -3, 3);
                b.brakeBias = clamp(Integer.parseInt(p[3]), -3, 3);
                b.preset = clamp(Integer.parseInt(p[4]), 0, 4);
            }
        } catch (Exception ignored) { return new BikeSetup(); }
        return b;
    }
    public String summary() {
        return PRESETS[preset] + " " + COMPOUNDS[compound]
                + " SUSP" + signed(suspension) + " GEAR" + signed(gearing)
                + " BIAS" + signed(brakeBias);
    }
    private static String signed(int v) { return v > 0 ? "+" + v : "" + v; }
}
