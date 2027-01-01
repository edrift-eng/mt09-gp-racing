package com.edrift.mt09gp.game;

/**
 * Upcoming-turn direction for the HUD arrow (v1.9.33, Justin:
 * "Add a direction arrow towards the top of the screen during
 * racing to help the player know which way the upcoming turn
 * is"). Pure function of the centreline curvature profile
 * (signed 1/m, + right — see RacingLine) so it is headless
 * testable and identical on every circuit/mode.
 *
 * The scan looks ahead from the player's lap distance for the
 * next corner: the first sustained curvature above a gentle
 * threshold, then the peak of that same-sign corner. Severity
 * is 1-3 chevrons from the peak curvature (corner radius).
 * If the player is already in a corner, that corner is
 * reported at distance 0 so the arrow keeps pointing through
 * it instead of jumping to the next one.
 *
 * v1.9.34 (Justin: "The turn arrow is appearing too late"):
 * lookahead is speed-scaled, 1000 m at a standstill rising to
 * 1600 m at speed — well beyond braking distance for the
 * sharpest corner (e.g. Phillip Island Honda) — so the next
 * turn is shown continuously with its distance counting down,
 * not only once it is near.
 */
public final class TurnArrowModel {
    /** Curvature (1/m) that counts as a turn: radius under 400 m. */
    public static final float TURN_THRESHOLD = 0.0025f;
    /** Minimum lookahead (m): next turn shown from at least
     *  this far out, even at a standstill. */
    public static final float LOOKAHEAD_MIN_M = 1000f;
    /** Maximum lookahead (m) at full speed. */
    public static final float LOOKAHEAD_MAX_M = 1600f;

    /** Speed-scaled lookahead: braking distance plus a large
     *  margin, so the arrow is up long before the braking
     *  zone at any speed. */
    public static float lookaheadForSpeed(float speedMps) {
        float v = Math.abs(speedMps);
        return Math.min(LOOKAHEAD_MAX_M,
                LOOKAHEAD_MIN_M + 8f * v);
    }
    /** Peak search window (m) past the corner entry. */
    public static final float PEAK_WINDOW_M = 180f;

    public static final class Turn {
        /** -1 left, +1 right, 0 none found in lookahead. */
        public int direction = 0;
        /** 1 gentle, 2 medium, 3 sharp/hairpin. */
        public int chevrons = 0;
        /** Metres to the corner entry (0 = in it now). */
        public float distanceM = 0f;
        /** Peak signed curvature of the corner (1/m). */
        public float peakCurvature = 0f;
    }

    private TurnArrowModel() {}

    /** Chevron count for a peak curvature magnitude. */
    public static int chevronsFor(float peakAbs) {
        if (peakAbs < TURN_THRESHOLD) return 0;
        if (peakAbs < 0.0045f) return 1;   // radius > ~220 m
        if (peakAbs < 0.009f) return 2;    // radius ~110-220 m
        return 3;                          // radius < ~110 m
    }

    /**
     * Next turn at or ahead of lap distance {@code s} (metres,
     * wraps). {@code cum}/{@code curvature} are the TrackData
     * centreline arrays; {@code length} the lap length.
     */
    public static Turn nextTurn(float[] cum, float[] curvature,
                                float length, float s) {
        return nextTurn(cum, curvature, length, s, 0f);
    }

    /** As above, with speed-scaled lookahead (m/s, sign ignored). */
    public static Turn nextTurn(float[] cum, float[] curvature,
                                float length, float s,
                                float speedMps) {
        float lookahead = lookaheadForSpeed(speedMps);
        Turn out = new Turn();
        if (cum == null || curvature == null || cum.length < 4
                || curvature.length != cum.length || length <= 0f)
            return out;
        int n = cum.length;
        float ss = ((s % length) + length) % length;
        // Index of the sample at/behind ss.
        int start = 0;
        for (int i = 0; i < n; i++) {
            if (cum[i] <= ss) start = i;
            else break;
        }
        // Scan ahead sample by sample (wrapping), tracking the
        // first corner entry and its same-sign peak.
        int dir = 0;
        float entryDist = -1f;
        float peak = 0f;
        for (int k = 0; k < n; k++) {
            int i = (start + k) % n;
            float dist = cum[i] - ss;
            if (dist < 0f) dist += length;
            if (dist > lookahead && dir == 0) break;
            float curv = curvature[i];
            if (dir == 0) {
                if (Math.abs(curv) >= TURN_THRESHOLD) {
                    dir = curv > 0f ? 1 : -1;
                    entryDist = dist;
                    peak = curv;
                }
            } else {
                if (dist > entryDist + PEAK_WINDOW_M) break;
                if (curv * dir > 0f
                        && Math.abs(curv) > Math.abs(peak))
                    peak = curv;
                // Corner clearly over (sign flip) — stop.
                if (curv * dir < -TURN_THRESHOLD) break;
            }
        }
        if (dir == 0) return out;
        out.direction = dir;
        out.distanceM = entryDist;
        out.peakCurvature = peak;
        out.chevrons = Math.max(1, chevronsFor(Math.abs(peak)));
        return out;
    }
}
