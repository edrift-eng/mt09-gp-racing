package com.edrift.mt09gp.game;

/**
 * Surface + tyre grip model (v1.8), feeding the BikeDynamics grip
 * circles: rubbered-in racing line that builds up over a session,
 * off-line dust/marbles, slippery kerbs and painted lines (worse wet),
 * dry/damp/wet states, and temperature-dependent tyre grip.
 * Pure Java, headless-testable. All multipliers are relative to a dry
 * racing-line slick at optimal temperature (= 1.0).
 */
public final class SurfaceGrip {
    public enum State { DRY, DAMP, WET }

    /** Rubber laid on the racing line this session, 0..1. */
    public float rubberBuild = 0f;
    /** Tyre temperature, degrees C. Starts cold, warms with load. */
    public float tyreTempC = 38f;
    public State state = State.DRY;

    public void reset(State s) {
        rubberBuild = 0f;
        tyreTempC = s == State.WET ? 30f : 38f;
        state = s;
    }

    public static State stateFor(GameState.Weather w) {
        switch (w) {
            case RAIN: return State.WET;
            case CLOUDY: return State.DAMP;
            default: return State.DRY;
        }
    }

    /** Base friction coefficient. v1.9.8: weather traction is the
     *  exact GameState handling factor (sunny 1.10 / cloudy 1.00 /
     *  wet 0.80) applied in BikeDynamics, so base mu no longer
     *  varies by weather state (that double-counted weather: wet
     *  0-100 ballooned to ~7 s against Justin's -10% engine /
     *  80% handling spec). Cloudy on-track is the baseline.
     *  Surface state still drives kerb/painted-line penalties,
     *  aquaplaning, tyre temperature and road wetness visuals. */
    public static float baseMu(State s) {
        return 1.45f;
    }

    /** Road-shader wetness 0..1 matching the grip state. */
    public static float wetness(State s) {
        switch (s) {
            case WET: return 1f;
            case DAMP: return 0.45f;
            default: return 0f;
        }
    }

    /**
     * Temperature grip factor: cold tyres are greasy, peak grip in the
     * 85-105 C window, overheating from sustained slip falls away.
     */
    public static float tempFactor(float tempC) {
        if (tempC < 85f) {
            float t = BikeDynamics.clamp((tempC - 25f) / 60f, 0f, 1f);
            return 0.78f + 0.22f * t * t * (3f - 2f * t);
        }
        if (tempC <= 105f) return 1f;
        float t = BikeDynamics.clamp((tempC - 105f) / 35f, 0f, 1f);
        return 1f - 0.18f * t;
    }

    /**
     * Surface multiplier at a lateral position.
     *
     * @param lateral   metres right of centreline
     * @param lineLat   racing-line lateral offset at this point
     * @param halfWidth half the track width
     */
    public float surfaceFactor(float lateral, float lineLat, float halfWidth) {
        float a = Math.abs(lateral);
        // Gravel/grass beyond the kerb: severe penalty.
        if (a > halfWidth + 1.2f) return state == State.WET ? 0.30f : 0.38f;
        // Kerb: slippery, much worse wet (painted kerb tops).
        if (a > halfWidth) {
            switch (state) {
                case WET: return 0.52f;
                case DAMP: return 0.72f;
                default: return 0.88f;
            }
        }
        // Painted edge lines: fine dry, treacherous wet.
        if (a > halfWidth - 0.45f) {
            switch (state) {
                case WET: return 0.58f;
                case DAMP: return 0.80f;
                default: return 0.97f;
            }
        }
        // On the rubbered line vs off-line dust/marbles. In damp
        // conditions a drying line emerges: the line gains more.
        float offLine = BikeDynamics.clamp(
                Math.abs(lateral - lineLat) / 3.2f, 0f, 1f);
        float lineBonus = 0.05f + 0.07f * rubberBuild
                + (state == State.DAMP ? 0.06f * rubberBuild : 0f);
        float dustPenalty = state == State.WET ? 0.10f : 0.07f;
        return 1f + lineBonus * (1f - offLine) - dustPenalty * offLine;
    }

    /** Effective mu at a position, including tyre temperature. */
    public float muAt(float lateral, float lineLat, float halfWidth,
                      float speedMs) {
        float mu = baseMu(state) * surfaceFactor(lateral, lineLat, halfWidth)
                * tempFactor(tyreTempC);
        // Aquaplaning-lite: standing water at speed in the wet.
        if (state == State.WET && speedMs > 38f) {
            float t = BikeDynamics.clamp((speedMs - 38f) / 25f, 0f, 1f);
            mu *= 1f - 0.22f * t;
        }
        return Math.max(0.18f, mu);
    }

    /**
     * Advance session state: rubber builds where bikes run on the line,
     * tyre temperature follows load/slip toward an equilibrium.
     *
     * @param onLine     0..1 how close to the racing line
     * @param load       0..1 combined grip utilisation
     * @param slip       0..1 wheel slip amount
     * @param speedMs    ground speed
     */
    public void update(float dt, float onLine, float load, float slip,
                       float speedMs) {
        if (dt <= 0f) return;
        // Rubbering-in: minutes of running to fully build, capped.
        rubberBuild = Math.min(1f, rubberBuild
                + dt * 0.006f * onLine * BikeDynamics.clamp(speedMs / 25f, 0f, 1f));
        float ambient = state == State.WET ? 18f : state == State.DAMP ? 22f : 30f;
        float equilibrium = ambient + 62f * BikeDynamics.clamp(load, 0f, 1f)
                + 55f * BikeDynamics.clamp(slip, 0f, 1f)
                - (state == State.WET ? 16f : 0f);
        float rate = equilibrium > tyreTempC ? 0.045f : 0.030f;
        tyreTempC += (equilibrium - tyreTempC) * Math.min(1f, dt * rate * 4f);
        tyreTempC = BikeDynamics.clamp(tyreTempC, 15f, 145f);
    }

    /** 0..1 closeness to the racing line, for rubber build + visuals. */
    public static float onLineFactor(float lateral, float lineLat) {
        return 1f - BikeDynamics.clamp(Math.abs(lateral - lineLat) / 3.2f, 0f, 1f);
    }

    /** Racing-line lateral offset from curvature (inside of the corner). */
    public static float racingLineLat(float curvature, float trackWidth) {
        return BikeDynamics.clamp(curvature * 260f, -1f, 1f) * trackWidth * 0.30f;
    }
}
