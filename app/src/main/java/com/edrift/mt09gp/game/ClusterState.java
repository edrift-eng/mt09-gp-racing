package com.edrift.mt09gp.game;

/** Animated instrument-cluster state mapping (pure Java, testable).
 *  Layouts follow Justin's Gen1-4 cluster reference chart. */
public final class ClusterState {
    public float rpmFrac, speedKmh, leanDeg, fuelFrac, tempC;
    public float odoKm, tripKm, brightness, bootFrac;
    public int gear, clockMin, rideMode;
    public boolean neutral, shiftLight, shiftFlash, indL, indR;
    /** Gen4 Y-AMT full-auto indicator (v1.9.28). */
    public boolean yamt;
    public boolean highBeam, tc, abs, oil, engine, qs, imulink;
    public String gearText = "1";

    public static ClusterState compute(float rpm, float speedMs, int gear,
            boolean reversing, float leanRad, float throttle, float brake,
            float time, float bootT, float odoKm, float tripKm,
            int weatherOrd, int gen) {
        return compute(rpm, speedMs, gear, reversing, leanRad, throttle,
                brake, time, bootT, odoKm, tripKm, weatherOrd, gen, 0);
    }

    public static ClusterState compute(float rpm, float speedMs, int gear,
            boolean reversing, float leanRad, float throttle, float brake,
            float time, float bootT, float odoKm, float tripKm,
            int weatherOrd, int gen, int variant) {
        ClusterState s = new ClusterState();
        s.yamt = AutoShift.isYamt(gen, variant);
        float boot = clamp(bootT / 1.6f, 0f, 1f);
        s.bootFrac = boot;
        // Startup sweep: tacho sweeps full then settles (self-test).
        float sweep = boot < 0.55f ? boot / 0.55f
                : 1f - (boot - 0.55f) / 0.45f;
        float live = clamp(rpm / 11500f, 0f, 1f);
        s.rpmFrac = boot < 1f ? Math.max(live, sweep) : live;
        s.speedKmh = Math.abs(speedMs) * 3.6f;
        s.gear = gear;
        s.neutral = gear == 0;
        s.gearText = reversing ? "R" : s.neutral ? "N" : String.valueOf(gear);
        s.leanDeg = (float) Math.toDegrees(leanRad);
        s.shiftLight = rpm > 9800f;
        s.shiftFlash = rpm > 10800f && ((int) (time * 8f) % 2 == 0);
        boolean blink = (int) (time * 1.6f) % 2 == 0;
        s.indL = leanRad < -0.28f && blink;
        s.indR = leanRad > 0.28f && blink;
        s.highBeam = true;
        s.tc = gen >= 2 && throttle > 0.75f && Math.abs(leanRad) > 0.55f;
        s.abs = brake > 0.85f && Math.abs(speedMs) > 8f;
        s.oil = boot < 1f;
        s.engine = boot < 0.8f;
        s.qs = gen >= 2;
        s.imulink = gen >= 3;
        s.odoKm = odoKm; s.tripKm = tripKm;
        s.fuelFrac = clamp(0.82f - tripKm / 220f, 0.05f, 1f);
        s.tempC = 78f + clamp(Math.abs(speedMs) / 60f, 0f, 1f) * 14f
                + throttle * 6f;
        s.clockMin = 17 * 60 + (int) (time / 60f) % 60;
        s.rideMode = weatherOrd == 2 ? 2 : throttle > 0.6f ? 0 : 1;
        s.brightness = weatherOrd == 2 ? 1f : weatherOrd == 1 ? 0.9f : 0.78f;
        return s;
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
