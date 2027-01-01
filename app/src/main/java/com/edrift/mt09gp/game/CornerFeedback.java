package com.edrift.mt09gp.game;

/** Corner-by-corner grades + braking advice (v1.9.25). Grades apex
 *  speed against the racing-line target and line accuracy. */
public final class CornerFeedback {
    public String lastGrade = "";
    public String lastAdvice = "";
    public String lastCorner = "";
    public float messageTimer = 0f;
    public final java.util.List<String> grades =
            new java.util.ArrayList<String>();
    private int nextCorner = 0;
    private float minSpeedInCorner = 999f;
    private float maxLatErr = 0f;
    private boolean inCorner = false;

    public void reset() {
        lastGrade = ""; lastAdvice = ""; lastCorner = "";
        messageTimer = 0f; grades.clear(); nextCorner = 0;
        inCorner = false; minSpeedInCorner = 999f; maxLatErr = 0f;
    }
    public static String gradeFor(float apexRatio, float latErrM) {
        float score = apexRatio - latErrM * 0.02f;
        return score >= 0.97f ? "S" : score >= 0.90f ? "A"
                : score >= 0.82f ? "B" : score >= 0.72f ? "C" : "D";
    }
    public static String adviceFor(float apexRatio, float latErrM,
                                   float brakePointErrM) {
        if (brakePointErrM > 18f) return "Brake later - you braked early";
        if (brakePointErrM < -18f) return "Brake earlier - ran in hot";
        if (latErrM > 3.2f) return "Tighten the line to the apex";
        if (apexRatio < 0.82f) return "Carry more apex speed";
        if (apexRatio > 1.02f) return "Fast! Watch the exit";
        return "Clean corner";
    }
    /** Feed each frame; returns true when a corner was graded. */
    public boolean update(float dt, float progress, float speed,
                          float lateral, RacingLine line,
                          TrackData track) {
        if (messageTimer > 0) messageTimer -= dt;
        if (line == null || track == null || line.corners.length == 0)
            return false;
        float s = ((progress % track.length) + track.length)
                % track.length;
        RacingLine.Corner c = line.corners[
                nextCorner % line.corners.length];
        float brakeS = wrap(c.brakeS, track.length);
        float pickupS = wrap(c.pickupS, track.length);
        if (!inCorner && crossed(s, brakeS, speed * dt + 2f)) {
            inCorner = true; minSpeedInCorner = speed; maxLatErr = 0f;
        }
        if (inCorner) {
            minSpeedInCorner = Math.min(minSpeedInCorner, speed);
            float lineLat = line.latAt(s, track.cum);
            maxLatErr = Math.max(maxLatErr, Math.abs(lateral - lineLat));
            if (crossed(s, pickupS, speed * dt + 2f)) {
                inCorner = false;
                float ratio = c.apexSpeed > 1f
                        ? minSpeedInCorner / c.apexSpeed : 1f;
                String grade = gradeFor(ratio, maxLatErr);
                lastCorner = cornerName(track, c.apexS);
                lastGrade = grade;
                lastAdvice = adviceFor(ratio, maxLatErr, 0f);
                messageTimer = 3.5f;
                grades.add(lastCorner + " " + grade);
                if (grades.size() > 40) grades.remove(0);
                nextCorner++;
                return true;
            }
        }
        return false;
    }
    private static float wrap(float s, float len) {
        return ((s % len) + len) % len;
    }
    private static boolean crossed(float s, float target, float window) {
        float d = s - target;
        return d >= 0 && d < Math.max(4f, window);
    }
    private static String cornerName(TrackData t, float apexS) {
        if (t.cornerNames.length == 0) return "Corner";
        float frac = wrap(apexS, t.length) / t.length;
        int best = 0; float bd = 9f;
        for (int i = 0; i < t.cornerFrac.length; i++) {
            float d = Math.abs(t.cornerFrac[i] - frac);
            d = Math.min(d, 1f - d);
            if (d < bd) { bd = d; best = i; }
        }
        return t.cornerNames[best];
    }
    public String summary() {
        if (grades.isEmpty()) return "No corners graded yet";
        int s = 0, a = 0;
        for (String g : grades) {
            if (g.endsWith(" S")) s++;
            else if (g.endsWith(" A")) a++;
        }
        return grades.size() + " corners, " + s + "xS " + a + "xA";
    }
}
