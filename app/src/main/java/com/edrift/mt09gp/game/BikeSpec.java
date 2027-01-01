package com.edrift.mt09gp.game;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Per-generation MT-09 specification: wet weight, wheelbase, CG height,
 * static front load fraction and modelled power/torque curves anchored to
 * Yamaha's published peaks (see assets/bike_specs.json for sources).
 * Pure Java; the JSON is parsed with a small tolerant reader so the same
 * code runs headless in tests. Built-in defaults mirror the JSON exactly
 * and are used if the asset cannot be read.
 */
public final class BikeSpec {
    public final int gen;
    public final float wetWeightKg;
    public final float wheelbaseM;
    public final float cgHeightM;
    public final float frontLoadFrac;
    /** Drive-force calibration so stock 0-100 km/h = 3.0 s for
     *  every generation (Justin v1.9.4), absorbing launch/grip/
     *  gearing differences; higher-speed shape still follows the
     *  per-generation torque curve, mass and drag. */
    public final float accelCalibration;
    // --- Handling (v1.9.4): Gen4 best, tapering to average Gen1.
    /** Full-brake deceleration demand m/s^2 (calipers/master cyl;
     *  Gen4 Brembo radial master cylinder best). */
    public final float brakeDecel;
    /** Steering responsiveness: roll stiffness/damping, lean-rate
     *  cap, steer response, max steer angle + steer rate. */
    public final float rollStiffness, rollDamping, leanRateCap;
    public final float steerResponse, maxSteerAngle, steerRate;
    /** Grip factor multiplier and weight-transfer control
     *  (lower = better controlled pitch under accel/brake). */
    public final float gripFactor, weightTransferFactor;
    /** Suspension spring/damping and usable travel, fork + shock. */
    public final float forkSpring, forkDamping, forkTravelMax;
    public final float rearSpring, rearDamping, rearTravelMax;
    private final float[][] torqueCurve; // {rpm, Nm}
    private final float[][] powerCurve;  // {rpm, PS}

    public BikeSpec(int gen, float wetWeightKg, float wheelbaseM,
                    float cgHeightM, float frontLoadFrac,
                    float[][] torqueCurve, float[][] powerCurve) {
        this(gen, wetWeightKg, wheelbaseM, cgHeightM, frontLoadFrac,
                torqueCurve, powerCurve, 1f);
    }

    public BikeSpec(int gen, float wetWeightKg, float wheelbaseM,
                    float cgHeightM, float frontLoadFrac,
                    float[][] torqueCurve, float[][] powerCurve,
                    float accelCalibration) {
        this(gen, wetWeightKg, wheelbaseM, cgHeightM, frontLoadFrac,
                torqueCurve, powerCurve, accelCalibration,
                handlingDefaults(gen));
    }

    public BikeSpec(int gen, float wetWeightKg, float wheelbaseM,
                    float cgHeightM, float frontLoadFrac,
                    float[][] torqueCurve, float[][] powerCurve,
                    float accelCalibration, float[] hd) {
        this.gen = gen;
        this.wetWeightKg = wetWeightKg;
        this.wheelbaseM = wheelbaseM;
        this.cgHeightM = cgHeightM;
        this.frontLoadFrac = frontLoadFrac;
        this.torqueCurve = torqueCurve;
        this.powerCurve = powerCurve;
        this.accelCalibration = accelCalibration;
        brakeDecel = hd[0]; rollStiffness = hd[1]; rollDamping = hd[2];
        leanRateCap = hd[3]; steerResponse = hd[4]; maxSteerAngle = hd[5];
        steerRate = hd[6]; gripFactor = hd[7]; weightTransferFactor = hd[8];
        forkSpring = hd[9]; forkDamping = hd[10]; forkTravelMax = hd[11];
        rearSpring = hd[12]; rearDamping = hd[13]; rearTravelMax = hd[14];
    }

    /**
     * Handling defaults per generation {brakeDecel, rollStiffness,
     * rollDamping, leanRateCap, steerResponse, maxSteerAngle,
     * steerRate, gripFactor, weightTransferFactor, forkSpring,
     * forkDamping, forkTravelMax, rearSpring, rearDamping,
     * rearTravelMax}. Gen4 (Brembo radial, stiffest frame, IMU)
     * best; Gen1 average, not poor. Mirrored in bike_specs.json.
     */
    public static float[] handlingDefaults(int gen) {
        switch (Math.max(1, Math.min(4, gen))) {
            case 4: return new float[]{13.6f, 18.0f, 6.0f, 2.80f, 18f,
                    0.48f, 2.20f, 1.030f, 0.94f, 98f, 12.5f, 0.130f,
                    88f, 11.5f, 0.115f};
            case 3: return new float[]{12.9f, 16.0f, 5.6f, 2.60f, 16f,
                    0.46f, 2.00f, 1.015f, 0.98f, 92f, 11.5f, 0.125f,
                    82f, 10.5f, 0.110f};
            case 2: return new float[]{12.3f, 14.5f, 5.3f, 2.45f, 14.5f,
                    0.44f, 1.80f, 1.000f, 1.04f, 86f, 10.5f, 0.120f,
                    76f, 9.5f, 0.105f};
            default: return new float[]{11.8f, 13.0f, 5.0f, 2.30f, 13f,
                    0.42f, 1.60f, 0.985f, 1.08f, 82f, 10.0f, 0.115f,
                    72f, 9.0f, 0.100f};
        }
    }

    private static float[][] curve(float... rpmValue) {
        float[][] c = new float[rpmValue.length / 2][2];
        for (int i = 0; i < c.length; i++) {
            c[i][0] = rpmValue[i * 2];
            c[i][1] = rpmValue[i * 2 + 1];
        }
        return c;
    }

    private static float[][] torque847() {
        return curve(2000, 52, 3000, 66, 4000, 76, 5000, 82, 6000, 85,
                7000, 86.5f, 8500, 87.5f, 10000, 80, 11200, 70);
    }

    private static float[][] power847() {
        return curve(2000, 15, 3000, 28, 4000, 43, 5000, 58, 6000, 73,
                7000, 86, 8500, 104, 10000, 115, 11200, 110);
    }

    private static float[][] torque889() {
        return curve(2000, 58, 3000, 74, 4000, 84, 5000, 89, 6000, 92,
                7000, 93, 8500, 90, 10000, 83, 11200, 72);
    }

    private static float[][] power889() {
        return curve(2000, 17, 3000, 32, 4000, 48, 5000, 64, 6000, 79,
                7000, 93, 8500, 109, 10000, 119, 11200, 113);
    }

    // Stock 0-100 km/h calibration (target 3.0 s, sim-verified).
    static final float CAL1 = 0.815f, CAL2 = 0.835f,
            CAL3 = 0.770f, CAL4 = 0.780f;

    /** Built-in defaults, identical to assets/bike_specs.json. */
    public static BikeSpec[] defaults() {
        return new BikeSpec[]{
                new BikeSpec(1, 188f, 1.44f, 0.55f, 0.47f, torque847(), power847(), CAL1),
                new BikeSpec(2, 193f, 1.44f, 0.55f, 0.47f, torque847(), power847(), CAL2),
                new BikeSpec(3, 189f, 1.43f, 0.54f, 0.475f, torque889(), power889(), CAL3),
                new BikeSpec(4, 193f, 1.43f, 0.54f, 0.475f, torque889(), power889(), CAL4),
        };
    }

    public static BikeSpec forGen(BikeSpec[] specs, int gen) {
        if (specs != null) {
            for (BikeSpec s : specs) if (s != null && s.gen == gen) return s;
        }
        return defaults()[Math.max(1, Math.min(4, gen)) - 1];
    }

    private static float sample(float[][] c, float rpm) {
        if (rpm <= c[0][0]) return c[0][1];
        for (int i = 1; i < c.length; i++) {
            if (rpm <= c[i][0]) {
                float t = (rpm - c[i - 1][0]) / (c[i][0] - c[i - 1][0]);
                return c[i - 1][1] + t * (c[i][1] - c[i - 1][1]);
            }
        }
        return c[c.length - 1][1];
    }

    /** Full-throttle engine torque at rpm, Nm (punchy CP3 low/mid). */
    public float torqueNm(float rpm) { return sample(torqueCurve, rpm); }

    /** Full-throttle power at rpm, PS. */
    public float powerPs(float rpm) { return sample(powerCurve, rpm); }

    public float peakTorqueNm() {
        float p = 0;
        for (float[] pt : torqueCurve) p = Math.max(p, pt[1]);
        return p;
    }

    public float peakPowerPs() {
        float p = 0;
        for (float[] pt : powerCurve) p = Math.max(p, pt[1]);
        return p;
    }

    private static float[] handlingFrom(String block, BikeSpec d) {
        return new float[]{
                num(block, "brake_decel_ms2", d.brakeDecel),
                num(block, "roll_stiffness", d.rollStiffness),
                num(block, "roll_damping", d.rollDamping),
                num(block, "lean_rate_cap", d.leanRateCap),
                num(block, "steer_response", d.steerResponse),
                num(block, "max_steer_angle_rad", d.maxSteerAngle),
                num(block, "steer_rate_rad_s", d.steerRate),
                num(block, "grip_factor", d.gripFactor),
                num(block, "weight_transfer_factor", d.weightTransferFactor),
                num(block, "fork_spring", d.forkSpring),
                num(block, "fork_damping", d.forkDamping),
                num(block, "fork_travel_max_m", d.forkTravelMax),
                num(block, "rear_spring", d.rearSpring),
                num(block, "rear_damping", d.rearDamping),
                num(block, "rear_travel_max_m", d.rearTravelMax)};
    }

    // ------------------------------------------------------------ JSON load

    private static float num(String block, String key, float fallback) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*([0-9.]+)").matcher(block);
        return m.find() ? Float.parseFloat(m.group(1)) : fallback;
    }

    private static float[][] curveFrom(String block, String key, float[][] fallback) {
        int at = block.indexOf("\"" + key + "\"");
        if (at < 0) return fallback;
        int open = block.indexOf('[', at);
        int close = block.indexOf("]]", open);
        if (open < 0 || close < 0) return fallback;
        String body = block.substring(open, close + 1);
        Matcher m = Pattern.compile("\\[\\s*([0-9.]+)\\s*,\\s*([0-9.]+)\\s*\\]").matcher(body);
        List<float[]> pts = new ArrayList<float[]>();
        while (m.find()) {
            pts.add(new float[]{Float.parseFloat(m.group(1)),
                    Float.parseFloat(m.group(2))});
        }
        return pts.size() >= 2 ? pts.toArray(new float[0][]) : fallback;
    }

    /**
     * Parse assets/bike_specs.json content. Any missing/invalid field falls
     * back to the built-in default for that generation, so a bad asset can
     * never break the game.
     */
    public static BikeSpec[] parse(String json) {
        BikeSpec[] out = defaults();
        if (json == null) return out;
        try {
            // Split into per-bike blocks on "gen": occurrences.
            Matcher gm = Pattern.compile("\"gen\"\\s*:\\s*([1-4])").matcher(json);
            List<Integer> starts = new ArrayList<Integer>();
            List<Integer> gens = new ArrayList<Integer>();
            while (gm.find()) {
                starts.add(gm.start());
                gens.add(Integer.parseInt(gm.group(1)));
            }
            for (int i = 0; i < starts.size(); i++) {
                int end = i + 1 < starts.size() ? starts.get(i + 1) : json.length();
                String block = json.substring(starts.get(i), end);
                int gen = gens.get(i);
                BikeSpec d = out[gen - 1];
                out[gen - 1] = new BikeSpec(gen,
                        num(block, "wet_weight_kg", d.wetWeightKg),
                        num(block, "wheelbase_m", d.wheelbaseM),
                        num(block, "cg_height_m", d.cgHeightM),
                        num(block, "front_load_frac", d.frontLoadFrac),
                        curveFrom(block, "torque_curve_nm", d.torqueCurve),
                        curveFrom(block, "power_curve_ps", d.powerCurve),
                        num(block, "accel_calibration", d.accelCalibration),
                        handlingFrom(block, d));
            }
        } catch (Exception ignored) {
            return defaults();
        }
        return out;
    }
}
