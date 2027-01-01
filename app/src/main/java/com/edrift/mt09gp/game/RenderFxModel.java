package com.edrift.mt09gp.game;

/**
 * Pure-Java render-effects model: speed-reactive FOV, scenery motion-blur
 * strength and rider IK pose targets. No physics/control state is touched;
 * the renderer only reads these values. Headless-testable.
 */
public final class RenderFxModel {

    private RenderFxModel() {
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static float smooth(float t) {
        t = clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    /**
     * FOV widening in degrees for a speed in m/s. Subtle and bounded:
     * third-person up to +7 degrees, cockpit up to +4 (cluster/mirrors
     * must not warp), nothing below ~40 km/h.
     */
    public static float fovBoostDeg(float speedMs, boolean cockpit) {
        float t = smooth((Math.abs(speedMs) - 11f) / 42f);
        return t * (cockpit ? 4f : 7f);
    }

    /** Ease a current boost toward its target (per-second rate limit). */
    public static float easeFov(float current, float target, float dt) {
        float maxStep = 9f * Math.max(0f, dt); // deg per second, no snap
        return current + clamp(target - current, -maxStep, maxStep);
    }

    /**
     * Scenery motion-blur strength 0..1. Quality 0 disables it entirely
     * (effects degrade before resolution); the bike/rider/HUD are masked
     * out in the composite shader by depth/radial distance.
     */
    public static float motionBlurStrength(float speedMs, int quality) {
        if (quality <= 0) return 0f;
        float t = smooth((Math.abs(speedMs) - 14f) / 38f);
        return t * (quality >= 2 ? 0.85f : 0.5f);
    }

    /** Rider IK pose targets, all bounded to anatomical limits. */
    public static final class RiderPose {
        /** Lateral hip/shoulder hang-off toward the inside, metres. */
        public float hangOff;
        /** Extra torso roll into the corner, radians. */
        public float torsoRoll;
        /** Inside knee pushed out, metres. */
        public float kneeOut;
        /** Head yaw toward apex/exit, radians (+ = look right). */
        public float headYaw;
        /** Head counter-roll stabilisation, radians. */
        public float headCounterRoll;
        /** Arm reach adjustment toward the grips, metres. */
        public float armReach;
    }

    /**
     * Pose from bike lean (rad, + = right), steering (-1..1, + = right)
     * and speed. Rivals use the same model with {@code simplified} scaling.
     */
    public static RiderPose riderPose(float leanRad, float steering,
                                      float speedMs, boolean simplified) {
        RiderPose p = new RiderPose();
        float lean = clamp(leanRad, -1.05f, 1.05f);
        float steer = clamp(steering, -1f, 1f);
        float speedT = smooth(Math.abs(speedMs) / 28f);
        float scale = simplified ? 0.65f : 1f;
        float commit = clamp(Math.abs(lean) / 0.95f, 0f, 1f) * (0.35f + 0.65f * speedT);
        p.hangOff = clamp(Math.signum(lean) * 0.16f * commit * scale, -0.17f, 0.17f);
        p.torsoRoll = clamp(lean * 0.40f * scale, -0.44f, 0.44f);
        // Knee-down: inside knee drives out and down toward the tarmac
        // as lean approaches the 55-60 degree cap.
        p.kneeOut = clamp(0.13f * commit * commit * scale, 0f, 0.14f);
        // Look through the corner: head yaw follows lean + steering,
        // counter-rolled so the horizon stays readable.
        p.headYaw = clamp((lean * 0.42f + steer * 0.16f) * scale, -0.55f, 0.55f);
        p.headCounterRoll = clamp(-lean * 0.46f * scale, -0.48f, 0.48f);
        p.armReach = clamp(0.045f * commit * scale, 0f, 0.05f);
        return p;
    }

    /** Steering estimate from lean/speed when no direct steer angle exists. */
    public static float steeringEstimate(float leanRad, float speedMs) {
        return clamp(leanRad * 0.55f / (0.35f + Math.abs(speedMs) / 30f),
                -1f, 1f);
    }
}
