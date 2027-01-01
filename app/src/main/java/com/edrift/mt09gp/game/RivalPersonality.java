package com.edrift.mt09gp.game;

/** Named rival personalities + close racing (v1.9.25). */
public final class RivalPersonality {
    public final String name, trait;
    public final float paceMul, brakeMul, defendMul, mistakeMul,
            wetMul, slipMul, lastLapMul;
    private RivalPersonality(String n, String t, float pace, float brake,
                             float defend, float mistake, float wet,
                             float slip, float lastLap) {
        name = n; trait = t; paceMul = pace; brakeMul = brake;
        defendMul = defend; mistakeMul = mistake; wetMul = wet;
        slipMul = slip; lastLapMul = lastLap;
    }
    public static final RivalPersonality[] ALL = {
        new RivalPersonality("Falcon-9", "Aggressive defender",
                1.0f, 1.0f, 1.8f, 1.1f, 0.99f, 1.0f, 1.01f),
        new RivalPersonality("Viper-93", "Late braker",
                1.005f, 1.06f, 1.1f, 1.5f, 0.98f, 1.02f, 1.015f),
        new RivalPersonality("Comet-20", "Wet specialist",
                0.995f, 1.0f, 0.9f, 0.7f, 1.045f, 1.0f, 1.005f),
        new RivalPersonality("Turbo-1", "Slipstream charger",
                0.998f, 0.99f, 0.8f, 1.0f, 1.0f, 1.9f, 1.03f),
        new RivalPersonality("Storm-33", "Smooth metronome",
                1.002f, 0.98f, 1.2f, 0.35f, 1.01f, 0.9f, 1.0f),
    };
    public static RivalPersonality of(int i) {
        return ALL[Math.max(0, Math.min(ALL.length - 1, i))];
    }
    /** Close-racing pace adjustment: mild, capped, keeps packs
     *  together without rubber-band teleporting. gap = rival-player. */
    public static float packFactor(float gapM, boolean lastLap,
                                   RivalPersonality p) {
        float f = 1f;
        if (gapM < -60f) f += Math.min(0.025f, (-gapM - 60f) * 0.0002f);
        else if (gapM > 90f) f -= Math.min(0.018f, (gapM - 90f) * 0.00012f);
        if (lastLap && gapM < 0 && gapM > -45f) f *= p.lastLapMul;
        return f;
    }
}
