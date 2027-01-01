package com.edrift.mt09gp.audio;

/**
 * Deceleration exhaust-pop state machine for the CP3 sound model.
 *
 * <p>Pure Java, no Android APIs, so it can be headless-tested. The model
 * watches throttle and rpm: when the rider lifts off abruptly at rpm
 * (closed throttle, engine braking) it arms an irregular train of
 * exhaust pops/bangs layered over the existing overrun burble. Pop
 * intensity scales with rpm at lift-off, how abruptly the throttle
 * closed, and per-generation voicing (Gen1 most aggressive), and decays
 * as revs fall. No pops at steady throttle, at idle, or while the
 * throttle is reopened.
 *
 * <p>{@link #update} returns the intensity of a pop event that starts in
 * this step (0 = no pop). The caller renders the actual bang.
 */
public final class DecelPopModel {

    /** Throttle at/above this counts as "on the gas" before a lift-off. */
    static final float ARM_THROTTLE = 0.30f;
    /** Throttle at/below this counts as closed. */
    static final float CLOSED_THROTTLE = 0.12f;
    /** Reopening past this cancels the pop train. */
    static final float REOPEN_THROTTLE = 0.20f;
    /** Minimum rpm for pops (engine braking, not idle). */
    static final float MIN_RPM = 3200f;

    private float prevThrottle;
    private float peakThrottle;     // highest recent throttle before lift
    private float peakDecay;        // seconds since peak was seen
    private boolean armed;          // was on the gas recently
    private boolean popping;        // pop train active
    private float trainTime;        // seconds since lift-off
    private float trainDuration;    // planned train length
    private float nextPopIn;        // seconds until next pop
    private float liftIntensity;    // 0..1 strength of this lift-off
    private int rngState = 0x1F123BB5;
    private int popCount;

    /** Per-generation aggressiveness: Gen1 rawest, Gen4 most refined. */
    public static float generationAggressiveness(int gen) {
        switch (gen) {
            case 1: return 1.30f;
            case 2: return 1.10f;
            case 3: return 0.92f;
            default: return 0.80f;
        }
    }

    public void reset() {
        prevThrottle = 0f;
        peakThrottle = 0f;
        peakDecay = 0f;
        armed = false;
        popping = false;
        trainTime = 0f;
        trainDuration = 0f;
        nextPopIn = 0f;
        liftIntensity = 0f;
        popCount = 0;
    }

    public boolean isPopping() {
        return popping;
    }

    public int popCount() {
        return popCount;
    }

    private float next01() {
        rngState ^= rngState << 13;
        rngState ^= rngState >>> 17;
        rngState ^= rngState << 5;
        return ((rngState >>> 8) & 0xFFFF) / 65535f;
    }

    /**
     * Advance the model.
     *
     * @param dtSeconds step length
     * @param throttle01 0 = closed, 1 = wide open
     * @param rpm engine speed
     * @param generation MT-09 generation 1..4 (voicing)
     * @return pop intensity 0..~1.3 if a pop starts this step, else 0
     */
    public float update(float dtSeconds, float throttle01, float rpm,
                        int generation) {
        if (dtSeconds <= 0f || dtSeconds > 0.25f) dtSeconds = 0.016f;
        float throttle = clamp(throttle01, 0f, 1f);
        float revs = Math.max(0f, rpm);

        // Track how hard the rider was on the gas just before lifting.
        if (throttle >= peakThrottle) {
            peakThrottle = throttle;
            peakDecay = 0f;
        } else {
            peakDecay += dtSeconds;
            if (peakDecay > 0.45f) peakThrottle = throttle;
        }
        if (throttle >= ARM_THROTTLE) armed = true;

        float dropRate = (prevThrottle - throttle) / dtSeconds; // per second
        prevThrottle = throttle;

        // Lift-off transition: was on the gas, throttle now closed at rpm.
        if (!popping && armed && throttle <= CLOSED_THROTTLE
                && revs >= MIN_RPM) {
            float abruptness = clamp(
                    0.35f + dropRate / 6f + (peakThrottle - throttle) * 0.55f,
                    0.25f, 1.15f);
            float rpmFactor = clamp((revs - MIN_RPM) / 6500f, 0.15f, 1f);
            liftIntensity = abruptness * (0.35f + 0.65f * rpmFactor)
                    * generationAggressiveness(generation);
            popping = true;
            armed = false;
            trainTime = 0f;
            // Longer, denser trains from high rpm / abrupt lifts.
            trainDuration = 0.55f + 1.35f * rpmFactor * abruptness;
            nextPopIn = 0.015f + 0.05f * next01(); // first bang almost at once
        }

        if (!popping) return 0f;

        // Cancel conditions: throttle reopened or revs fell to near idle.
        if (throttle >= REOPEN_THROTTLE || revs < MIN_RPM * 0.82f) {
            popping = false;
            return 0f;
        }

        trainTime += dtSeconds;
        if (trainTime >= trainDuration) {
            popping = false;
            return 0f;
        }

        nextPopIn -= dtSeconds;
        if (nextPopIn > 0f) return 0f;

        // Irregular spacing: clusters and gaps, tightening at high rpm.
        float rpmFactor = clamp((revs - MIN_RPM) / 6500f, 0f, 1f);
        float baseGap = 0.16f - 0.085f * rpmFactor;
        nextPopIn = baseGap * (0.35f + 1.5f * next01() * next01());
        if (next01() < 0.22f) nextPopIn *= 0.38f; // double-pop cluster

        // Intensity decays through the train and as revs fall; individual
        // pops vary, with occasional bigger bangs.
        float decay = 1f - 0.72f * (trainTime / trainDuration);
        float vary = 0.45f + 0.75f * next01();
        if (next01() < 0.16f) vary *= 1.45f;
        float intensity = liftIntensity * decay
                * (0.30f + 0.70f * rpmFactor) * vary;
        popCount++;
        return clamp(intensity, 0f, 1.35f);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
