package com.edrift.mt09gp.game;

/**
 * Track boundary wall collision (Justin, v1.9.0): walls at the runoff
 * edge both sides so the player cannot go too far off track.
 *
 * Rules:
 *  - Impact below 60 km/h: deflect off the wall (heading reflected
 *    about the wall tangent, speed scrubbed to 72%), no crash.
 *  - Impact at/above 60 km/h at a shallow angle (<= 38 degrees
 *    between velocity and wall tangent): deflect, momentary slow to
 *    exactly 1/3 of impact speed.
 *  - Impact at/above 60 km/h steeper than 38 degrees: crash/flip,
 *    2 second penalty, reset to track centre (GameState).
 * Pure Java, headless-tested.
 */
public final class WallCollision {
    /** Wall face lateral offset beyond track edge (m). Visual Armco /
     *  concrete / tyre wall sits at width/2 + 15.5; bike centre stops
     *  0.5 m short of the face. */
    public static final float WALL_OFFSET = 15.0f;
    public static final float LOW_SPEED_MS = 60f / 3.6f;
    public static final float STEEP_DEG = 38f;
    public static final float LOW_SCRUB = 0.72f;
    public static final float CRASH_PENALTY_S = 2.0f;
    public static final float GHOST_S = 2.0f;

    public enum Outcome { NONE, DEFLECT_LOW, DEFLECT_FAST, CRASH }

    public static final class Result {
        public Outcome outcome = Outcome.NONE;
        public float newSpeed;
        public float newHeading;
        public float angleDeg;      // velocity vs wall tangent, 0..90
        public float normalSpeed;   // m/s into the wall
    }

    private WallCollision() {}

    public static float wallLateral(float trackWidth) {
        return trackWidth * 0.5f + WALL_OFFSET;
    }

    /**
     * Evaluate a wall contact. side = +1 right wall, -1 left wall.
     * tangentHeading = heading along track direction at contact.
     * Only counts as a hit if velocity has an outward component.
     */
    public static Result evaluate(float speed, float heading,
                                  float tangentHeading, int side) {
        Result r = new Result();
        r.newSpeed = speed;
        r.newHeading = heading;
        float rel = wrap(heading - tangentHeading);
        // Outward normal component: right wall needs sin(rel) > 0
        // (heading rotated right of tangent), left wall sin(rel) < 0.
        float outward = (float) Math.sin(rel) * side;
        r.normalSpeed = speed * outward;
        r.angleDeg = (float) Math.toDegrees(Math.asin(
                Math.min(1f, Math.abs((float) Math.sin(rel)))));
        if (speed <= 0f || outward <= 0.01f) return r;
        if (speed < LOW_SPEED_MS) {
            r.outcome = Outcome.DEFLECT_LOW;
            r.newSpeed = speed * LOW_SCRUB;
        } else if (r.angleDeg <= STEEP_DEG) {
            r.outcome = Outcome.DEFLECT_FAST;
            r.newSpeed = speed / 3f;
        } else {
            r.outcome = Outcome.CRASH;
            r.newSpeed = 0f;
            return r;
        }
        // Reflect heading about the wall tangent, then bias 6 degrees
        // back toward the track so the bike leaves the wall cleanly.
        float reflected = wrap(2f * tangentHeading - heading);
        r.newHeading = wrap(reflected - side * (float) Math.toRadians(6f));
        return r;
    }

    public static float wrap(float a) {
        while (a > Math.PI) a -= 2f * (float) Math.PI;
        while (a < -Math.PI) a += 2f * (float) Math.PI;
        return a;
    }
}
