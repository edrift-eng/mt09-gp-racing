package com.edrift.mt09gp.game;

/**
 * Two-wheeler dynamics model (v1.8): lean dynamics with counter-steering
 * initiation, front/rear tyre grip circles, longitudinal weight transfer,
 * suspension travel and wheel/chain rotation state. Pure Java and
 * headless-testable; GameState feeds it the same control mappings as
 * before (gyro/drag lean input, throttle, brake, gears) and reads back
 * lean, longitudinal acceleration and animation state.
 *
 * Sign conventions match GameState: lean + = right, steer + = bars
 * turned right, speed + = forward.
 */
public final class BikeDynamics {
    public static final float G = 9.81f;
    public static final float WHEEL_RADIUS = 0.31f;
    /** Knee-down lean cap, dry: ~58 degrees. */
    public static final float MAX_LEAN_DRY = 1.012f;
    /** Wet cap: ~44 degrees. */
    public static final float MAX_LEAN_WET = 0.768f;

    // --- state ---
    public float lean;            // rad, + right
    public float leanRate;        // rad/s
    public float steerAngle;      // rad, + bars right (counter-steer shows here)
    public float frontLoadFrac;   // 0..1 of total weight on the front tyre
    public float forkTravel;      // m compression from static, + = dived
    public float rearTravel;      // m compression from static, + = squatted
    public float pitch;           // rad, + = nose down
    public float frontSpin;       // rad, wheel rotation
    public float rearSpin;
    public float chainPhase;      // metres of chain travel
    public float frontGripUse;    // 0..>1 grip-circle utilisation
    public float rearGripUse;
    public float frontSlip;       // longitudinal slip ratio, + wheelspin
    public float rearSlip;
    public float accel;           // m/s^2 longitudinal, after grip limits
    public float driveAccel;      // engine-only accel before brake/drag
    public float frontLift;       // 0..1 how light the front end is

    private float forkVel, rearVel;
    private float prevLeanTarget;

    public void reset() {
        lean = leanRate = steerAngle = 0f;
        frontLoadFrac = 0.47f;
        forkTravel = rearTravel = pitch = 0f;
        frontSpin = rearSpin = chainPhase = 0f;
        frontGripUse = rearGripUse = frontSlip = rearSlip = 0f;
        accel = driveAccel = frontLift = 0f;
        forkVel = rearVel = prevLeanTarget = 0f;
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    /** Lean needed to hold radius r at speed v: atan(v^2 / (g r)). */
    public static float leanForSpeedRadius(float speedMs, float radiusM) {
        if (radiusM <= 1f) return MAX_LEAN_DRY;
        return (float) Math.atan(speedMs * speedMs / (G * radiusM));
    }

    /** Corner radius implied by speed and lean (inverse of the above). */
    public static float radiusForSpeedLean(float speedMs, float leanRad) {
        float t = (float) Math.tan(Math.abs(leanRad));
        if (t < 0.01f) return 1e6f;
        return speedMs * speedMs / (G * t);
    }

    /**
     * Maximum usable lean: grip-limited cap, reduced in rain, and less
     * available at walking pace (the bike cannot hold knee-down lean
     * without speed), rising smoothly to the cap by ~90 km/h.
     */
    public static float maxLean(float speedMs, boolean rain) {
        float cap = rain ? MAX_LEAN_WET : MAX_LEAN_DRY;
        float speedT = clamp((Math.abs(speedMs) - 3f) / 22f, 0f, 1f);
        speedT = speedT * speedT * (3f - 2f * speedT);
        return cap * (0.30f + 0.70f * speedT);
    }

    /**
     * Grip-circle utilisation for one tyre: combined longitudinal and
     * lateral force over mu * vertical load. > 1 means saturated.
     */
    public static float gripCircleUse(float fx, float fy, float fz, float mu) {
        float limit = Math.max(1f, mu * fz);
        return (float) Math.hypot(fx, fy) / limit;
    }

    /** Longitudinal scale so (fx, fy) fits the grip ellipse with
     *  longitudinal muLong and lateral muLat; 1 when inside. When
     *  lateral force alone exceeds its limit, longitudinal force
     *  is cut to zero (tyre fully saturated sideways). */
    public static float ellipseScale(float fx, float fy, float fz,
                                     float muLong, float muLat) {
        float latUse = fy / Math.max(1f, muLat * fz);
        float rem = 1f - latUse * latUse;
        if (rem <= 0f) return 0f;
        float fxMax = muLong * fz * (float) Math.sqrt(rem);
        float a = Math.abs(fx);
        return a <= fxMax ? 1f : fxMax / a;
    }

    /**
     * Longitudinal weight transfer: front load fraction under accel a
     * (positive = accelerating, load moves rearward).
     */
    public static float frontLoadFraction(BikeSpec spec, float accelMs2) {
        float transfer = accelMs2 * spec.cgHeightM / (G * spec.wheelbaseM)
                * spec.weightTransferFactor;
        return clamp(spec.frontLoadFrac - transfer, 0.02f, 0.92f);
    }

    /** Overall gear ratios (primary x gearbox x final drive),
     *  derived from the gear top speeds at the 11200 rpm redline
     *  and 0.31 m wheel radius: ratio = 363.6 / topSpeedMs. */
    public static final float[] GEAR_RATIO =
            {0, 13.72f, 10.10f, 7.90f, 6.73f, 5.96f, 5.43f};
    /** Drivetrain efficiency, crank to contact patch. */
    public static final float DRIVE_EFFICIENCY = 0.88f;
    public static final float RIDER_KG = 75f;
    /** Aftermarket exhaust torque multiplier (set by GameState). */
    public float exhaustBoost = 1f;
    /** Weather/off-track physics factors (v1.9.8, set by GameState
     *  from GameState's exact multiplier tables). handlingFactor
     *  scales steering traction/responsiveness and the lean cap;
     *  engineFactor scales drive acceleration; brakeFactor scales
     *  braking deceleration. offTrack (beyond road + kerb) halves
     *  drive acceleration and doubles braking deceleration;
     *  coasting deceleration is untouched (GameState drag). */
    public float handlingFactor = 1f;
    public float engineFactor = 1f;
    public float brakeFactor = 1f;
    public boolean offTrack = false;
    /** v1.9.23 bike setup factors (set by GameState per generation). */
    public float setupGrip = 1f, setupBrake = 1f, setupDrive = 1f;
    public float setupBiasShift = 0f, setupDamping = 1f;
    /** Braking deceleration demand after factors, before grip. */
    public float brakeAccelDemand = 0f;

    /**
     * Engine drive acceleration from absolute dyno torque:
     * wheel force = torque(rpm) x overall ratio x efficiency /
     * wheel radius, over bike + rider mass, times the per-gen
     * 0-100 calibration and any exhaust boost. Higher-speed
     * acceleration therefore follows each generation's published
     * torque/power curve shape, gearing, mass and (in GameState)
     * aerodynamic drag. Throttle shaped so small openings bite.
     */
    public static float engineAccel(BikeSpec spec, float rpm, int gear,
                                    float throttle) {
        return engineAccel(spec, rpm, gear, throttle, 1f);
    }

    public static float engineAccel(BikeSpec spec, float rpm, int gear,
                                    float throttle, float exhaustBoost) {
        if (throttle <= 0f) return 0f;
        int g = Math.max(1, Math.min(6, gear));
        float shaped = (float) Math.pow(throttle, 0.82f);
        float wheelForce = spec.torqueNm(rpm) * GEAR_RATIO[g]
                * DRIVE_EFFICIENCY / WHEEL_RADIUS;
        // Calibration is a launch/low-gear traction+wheelie limit,
        // fading out by 4th so higher-speed acceleration follows
        // the dyno curve, gearing, mass and drag unscaled.
        float launchW = g == 1 ? 1f : g == 2 ? 0.7f : g == 3 ? 0.35f : 0f;
        float cal = 1f - (1f - spec.accelCalibration) * launchW;
        return shaped * wheelForce / (spec.wetWeightKg + RIDER_KG)
                * cal * exhaustBoost;
    }

    /**
     * Per-generation handling (Justin v1.9.4): Gen4 best, tapering
     * to average-but-not-poor Gen1. {rollStiffness 1/s^2,
     * rollDamping, leanRateCap rad/s, steerResponse 1/s,
     * gripFactor}. Newer frame/suspension/IMU generations turn
     * in quicker, settle faster and use slightly more grip.
     */
    public static float[] handling(int gen) {
        return BikeSpec.handlingDefaults(gen);
    }

    /** SP variant (Gen3/4): better suspension damping + brakes. */
    public boolean spVariant = false;

    /**
     * Advance the model one step.
     *
     * @param leanInput  -1..1 rider lean demand (+ right), gyro or drag
     * @param throttle   0..1
     * @param brake      0..1
     * @param speed      m/s, signed
     * @param rpm        engine rpm (for the torque curve)
     * @param gear       1..6
     * @param curvature  signed track curvature 1/m at the bike (+ right)
     * @param bump       vertical road input -1..1 (kerb/undulation)
     * @param mu         tyre friction coefficient (dry ~1.45, rain ~0.85)
     * @param rain       wet weather flag for the lean cap
     * @param dt         seconds
     * @return longitudinal acceleration m/s^2 (engine - brake, grip-limited;
     *         drag/slope/off-track remain GameState's job)
     */
    public float step(BikeSpec spec, float leanInput, float throttle,
                      float brake, float speed, float rpm, int gear,
                      float curvature, float bump, float mu, boolean rain,
                      float dt) {
        if (dt <= 0f) return accel;
        if (dt > 0.05f) dt = 0.05f;
        float v = Math.abs(speed);

        // --- lean dynamics with counter-steering initiation ---
        // Target lean from rider demand, capped by grip/speed. The roll
        // is a damped second-order system; to roll right the bars first
        // flick left (counter-steer), visible in steerAngle, then settle
        // to the steady-state steer for the corner radius.
        // Weather lean cap is the handling factor alone (v1.9.8):
        // dry cap x 1.10 sunny / 1.00 cloudy / 0.80 wet, no extra
        // rain cap double-counting.
        float leanCap = maxLean(speed, false) * handlingFactor;
        float target = clamp(leanInput, -1f, 1f) * leanCap;
        float rollStiffness = spec.rollStiffness * handlingFactor;
        float rollDamping = spec.rollDamping;
        float leanAccel = (target - lean) * rollStiffness
                - leanRate * rollDamping;
        leanRate += leanAccel * dt;
        float leanRateCap = spec.leanRateCap * handlingFactor;
        leanRate = clamp(leanRate, -leanRateCap, leanRateCap);
        lean += leanRate * dt;
        float cap = leanCap + 0.05f;
        if (lean > cap) { lean = cap; leanRate = Math.min(leanRate, 0f); }
        if (lean < -cap) { lean = -cap; leanRate = Math.max(leanRate, 0f); }
        float radius = radiusForSpeedLean(v, lean);
        float steadySteer = clamp(spec.wheelbaseM / radius, 0f,
                spec.maxSteerAngle) * Math.signum(lean);
        float counterSteer = -leanRate * 0.055f * clamp(v / 18f, 0f, 1f);
        float steerTarget = clamp(steadySteer + counterSteer,
                -spec.maxSteerAngle, spec.maxSteerAngle);
        float steerDelta = (steerTarget - steerAngle)
                * Math.min(1f, dt * spec.steerResponse * handlingFactor);
        float steerRate = spec.steerRate * handlingFactor;
        steerAngle += clamp(steerDelta,
                -steerRate * dt, steerRate * dt);
        prevLeanTarget = target;

        // --- longitudinal forces through the grip circles ---
        driveAccel = engineAccel(spec, rpm, gear, throttle, exhaustBoost)
                * engineFactor * setupDrive * (offTrack ? 0.5f : 1f);
        // Handling factor is steering/lateral traction only;
        // longitudinal mu excludes it so the weather engine/brake
        // factors are the exact longitudinal weather effect
        // (sunny braking = cloudy braking, wet = 80%).
        float muLat = mu * spec.gripFactor * handlingFactor * setupGrip;
        float muLongBase = mu * spec.gripFactor * setupGrip;
        float brakeAccel = brake * (spec.brakeDecel
                + (spVariant ? 0.3f : 0f))
                * brakeFactor * setupBrake * (offTrack ? 2f : 1f);
        brakeAccelDemand = brakeAccel;
        float netDemand = driveAccel - (speed > 0.1f ? brakeAccel : 0f);

        // Weight transfer from last step's accel (explicit, stable).
        frontLoadFrac = frontLoadFraction(spec, accel);
        float totalWeight = (spec.wetWeightKg + 75f) * G; // + rider
        float fzF = frontLoadFrac * totalWeight;
        float fzR = (1f - frontLoadFrac) * totalWeight;

        // Lateral force to hold the lean, split by load.
        float fyTotal = (spec.wetWeightKg + 75f) * G
                * (float) Math.tan(clamp(lean, -1.05f, 1.05f));
        float fyF = fyTotal * frontLoadFrac;
        float fyR = fyTotal * (1f - frontLoadFrac);

        // Longitudinal split: drive at the rear; brake bias follows
        // dynamic front load (weight transfer), so the rear does
        // not lock-limit total braking as load moves forward.
        float brakeBiasF = clamp(frontLoadFrac + setupBiasShift, 0.48f, 0.94f);
        float fxR = driveAccel * (spec.wetWeightKg + 75f)
                - brakeAccel * (1f - brakeBiasF) * (spec.wetWeightKg + 75f);
        float fxF = -brakeAccel * brakeBiasF * (spec.wetWeightKg + 75f);

        frontGripUse = gripCircleUse(fxF, fyF, fzF, muLat);
        rearGripUse = gripCircleUse(fxR, fyR, fzR, muLat);

        // Saturate longitudinal force on a grip ellipse: lateral
        // limit is mu (steering traction), longitudinal limit is mu
        // on track. Off track the longitudinal limit is raised so
        // the exact v1.9.8 rules hold (half drive acceleration,
        // double braking deceleration in grass/gravel) instead of
        // the low grass mu re-imposing the old bog-down; lateral
        // grip off track stays low, so cornering still washes out.
        // Driving (no brake) the longitudinal limit is half the
        // on-track baseline mu, so delivered drive acceleration is
        // half the on-track delivered value including saturation.
        float muLong = !offTrack ? muLongBase
                : brake > 0.05f ? Math.max(muLongBase, 4f)
                : Math.max(muLongBase, 0.725f * spec.gripFactor);
        float scaleF = ellipseScale(fxF, fyF, fzF, muLong, muLat);
        float scaleR = ellipseScale(fxR, fyR, fzR, muLong, muLat);
        float fx = fxF * scaleF + fxR * scaleR;
        accel = fx / (spec.wetWeightKg + 75f);
        // Keep the validated feel envelope: never exceed demand.
        if (netDemand >= 0f) accel = Math.min(accel, netDemand);
        else accel = Math.max(accel, netDemand);

        // Slip: rear spins up when drive saturates its circle, front
        // pushes/locks toward saturation under braking.
        rearSlip = clamp((rearGripUse - 0.92f) * 0.55f
                * (driveAccel > 0.5f ? 1f : 0f), 0f, 0.35f);
        frontSlip = clamp((frontGripUse - 0.95f) * -0.4f
                * (brake > 0.2f ? 1f : 0f), -0.25f, 0f);

        // Front end light under hard acceleration: load fraction falls,
        // and at full throttle in low gears the front goes properly
        // light (slight lift tendency, controllable, no loop-out).
        frontLift = clamp((0.34f - frontLoadFrac) / 0.20f, 0f, 1f)
                * clamp(throttle, 0f, 1f);

        // --- suspension: fork dive, rear squat, bump travel ---
        // Targets from load transfer; spring/damper integration.
        float dampMul = (spVariant ? 1.15f : 1f) * setupDamping;
        float forkTarget = clamp(-accel * 0.011f
                * spec.weightTransferFactor, -0.035f, spec.forkTravelMax)
                + bump * 0.020f * clamp(v / 20f, 0f, 1f);
        float rearTarget = clamp(accel * 0.0095f
                * spec.weightTransferFactor, -0.045f, spec.rearTravelMax)
                + bump * 0.016f * clamp(v / 20f, 0f, 1f);
        forkVel += ((forkTarget - forkTravel) * spec.forkSpring
                - forkVel * spec.forkDamping * dampMul) * dt;
        rearVel += ((rearTarget - rearTravel) * spec.rearSpring
                - rearVel * spec.rearDamping * dampMul) * dt;
        forkTravel = clamp(forkTravel + forkVel * dt,
                -0.05f, spec.forkTravelMax);
        rearTravel = clamp(rearTravel + rearVel * dt,
                -0.06f, spec.rearTravelMax);
        pitch = (float) Math.atan2(forkTravel - rearTravel, spec.wheelbaseM)
                + frontLift * -0.028f; // slight nose-up when front is light

        // --- wheel + chain rotation at ground speed (+ slip) ---
        float omegaF = speed / WHEEL_RADIUS * (1f + frontSlip);
        float omegaR = speed / WHEEL_RADIUS * (1f + rearSlip);
        frontSpin += omegaF * dt;
        rearSpin += omegaR * dt;
        chainPhase += omegaR * 0.108f * dt; // rear sprocket pitch radius
        return accel;
    }

    /** Yaw rate the lean produces at speed (bicycle model). */
    public float yawRate(float speed) {
        if (Math.abs(speed) <= 0.5f) return 0f;
        float yaw = G * (float) Math.tan(lean) / Math.max(6f, Math.abs(speed));
        return clamp(yaw, -1.15f, 1.15f) * (speed >= 0 ? 1f : -1f);
    }
}
