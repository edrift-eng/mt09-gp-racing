package com.edrift.mt09gp.game;

/**
 * Semi-auto gear selection (v1.9.20, Justin): while braking with
 * speed falling, downshift promptly and sequentially to the gear
 * that puts the CP3 back in its punchy band for the corner, so the
 * bike is already in the right gear at turn-in/exit instead of
 * lugging in a tall gear until the old low-rev rule fired (which
 * also required throttle, so closed-throttle braking never
 * downshifted at all).
 *
 * Pure logic, headless-tested. Gear top speeds are the shared
 * MT-09 gearing already used by GameState (all generations use the
 * same GEAR_TOP table; per-generation differences live in the
 * torque/handling spec, not gearing).
 */
public final class AutoShift {
    private AutoShift() {}

    /** Gear top speeds m/s, index 1..6 (matches GameState). */
    public static final float[] GEAR_TOP =
            {0, 26.5f, 36f, 46f, 54f, 61f, 67f};
    public static final float IDLE = 1400f, REDLINE = 11200f;

    /** Corner-exit target: middle of the CP3 torque plateau. */
    public static final float TARGET_RPM = 7200f;
    /** Never downshift into revs above this (no over-rev / limiter). */
    public static final float MAX_DOWNSHIFT_RPM = 9300f;
    /** Below this the current gear is lugging; downshift regardless. */
    public static final float LUG_RPM = 3200f;
    /** Brake input needed to count as braking for auto-downshift. */
    public static final float BRAKE_THRESHOLD = 0.20f;
    /** Confirm time before a braking downshift fires (hysteresis). */
    public static final float CONFIRM_S = 0.10f;
    /** Manual shift suppresses auto-downshift for this long. */
    public static final float MANUAL_OVERRIDE_S = 1.0f;
    /** Y-AMT manual tap override window (real Y-AMT behaviour). */
    public static final float YAMT_OVERRIDE_S = 4.0f;

    /** Gen4 Y-AMT variant (registry index 2): full auto shifting. */
    public static boolean isYamt(int gen, int variant) {
        return gen == 4 && variant == 2;
    }

    /** Y-AMT upshift: earlier at light throttle (economy cruise),
     *  held to near redline under hard throttle. During a manual
     *  override only the redline safety upshift fires. */
    public static boolean yamtUpshiftDue(int gear, float rpm,
            float throttle, boolean manualOverride) {
        if (gear >= 6) return false;
        if (rpm >= 10900f) return true; // safety, even in override
        if (manualOverride) return false;
        float threshold = throttle > 0.65f ? 10200f
                : throttle > 0.35f ? 9400f : 8600f;
        return rpm >= threshold;
    }

    /** Y-AMT downshift: to the appropriate gear for the speed
     *  whether braking, coasting or cruising (no brake needed),
     *  sequential and never into over-rev. During manual override
     *  only anti-lug safety downshifts fire. */
    public static boolean yamtDownshiftDue(int gear, float speedMs,
            float rpm, boolean manualOverride) {
        if (gear <= 1) return false;
        if (speedMs < 2f) return true; // settle to 1st at a stop
        if (rpmAt(speedMs, gear - 1) > MAX_DOWNSHIFT_RPM) return false;
        if (manualOverride) return rpm < 3000f;
        return gear > targetGear(speedMs) || rpm < 3800f;
    }

    /** Steady-state rpm at a speed in a gear (GameState's model). */
    public static float rpmAt(float speedMs, int gear) {
        if (gear < 1) gear = 1;
        if (gear > 6) gear = 6;
        float frac = Math.abs(speedMs) / GEAR_TOP[gear];
        if (frac > 1.05f) frac = 1.05f;
        return IDLE + frac * (REDLINE - IDLE);
    }

    /**
     * Appropriate gear for a speed: revs closest to the torque
     * plateau, heavily penalising gears that would over-rev or lug.
     * Monotonic in speed, which (with the confirm timer and shift
     * cooldown) prevents hunting between adjacent gears.
     */
    public static int targetGear(float speedMs) {
        float v = Math.abs(speedMs);
        if (v < 2f) return 1;
        int best = 1;
        float bestCost = Float.MAX_VALUE;
        for (int g = 1; g <= 6; g++) {
            float rpm = rpmAt(v, g);
            float cost = Math.abs(rpm - TARGET_RPM);
            if (rpm > MAX_DOWNSHIFT_RPM)
                cost += (rpm - MAX_DOWNSHIFT_RPM) * 4f;
            if (rpm < 4800f) cost += (4800f - rpm) * 1.5f;
            if (cost < bestCost) { bestCost = cost; best = g; }
        }
        return best;
    }

    /**
     * One sequential braking downshift is due: braking, speed
     * falling (or brake hard enough that it must be), current gear
     * taller than appropriate, and the next gear down will not
     * over-rev. Manual override suppresses it unless lugging.
     */
    public static boolean brakingDownshiftDue(int gear, float speedMs,
            float brake, float decelMs2, boolean manualOverride) {
        if (gear <= 1 || speedMs < 3f) return false;
        if (brake < BRAKE_THRESHOLD) return false;
        if (decelMs2 < 0.5f && brake < 0.6f) return false;
        if (gear <= targetGear(speedMs)) return false;
        if (rpmAt(speedMs, gear - 1) > MAX_DOWNSHIFT_RPM) return false;
        if (manualOverride && rpmAt(speedMs, gear) > LUG_RPM) return false;
        return true;
    }
}
