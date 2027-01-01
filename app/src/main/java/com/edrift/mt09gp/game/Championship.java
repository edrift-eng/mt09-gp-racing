package com.edrift.mt09gp.game;

/** Championship across all circuits (v1.9.23): MotoGP-style points,
 *  standings for player + five rivals, trophy at season end. */
public final class Championship {
    public static final int[] POINTS = {25, 20, 16, 13, 11, 10};
    public static final String[] RIVAL_NAMES =
            {"Falcon-9", "Viper-93", "Comet-20", "Turbo-1", "Storm-33"};
    public final int[] points = new int[6]; // [0]=player
    public final int[] wins = new int[6];
    public int round = 0;          // next round index = circuit index
    public boolean active = false;
    public boolean complete = false;
    public int lastPlayerPos = 0;

    public void start() {
        for (int i = 0; i < 6; i++) { points[i] = 0; wins[i] = 0; }
        round = 0; active = true; complete = false; lastPlayerPos = 0;
    }
    public int roundsTotal() { return TrackData.IDS.length; }
    public int nextCircuit() {
        return Math.min(round, roundsTotal() - 1);
    }
    /** Record a finished round. rivalOrder = rival indices 0..4 in
     *  finishing order excluding player; playerPos 1..6. */
    public void recordResult(int playerPos, int[] rivalOrder) {
        if (!active || complete) return;
        playerPos = Math.max(1, Math.min(6, playerPos));
        lastPlayerPos = playerPos;
        points[0] += POINTS[playerPos - 1];
        if (playerPos == 1) wins[0]++;
        int pos = 1;
        for (int r : rivalOrder) {
            if (pos == playerPos) pos++;
            if (pos > 6) break;
            int idx = Math.max(0, Math.min(4, r)) + 1;
            points[idx] += POINTS[pos - 1];
            if (pos == 1) wins[idx]++;
            pos++;
        }
        round++;
        if (round >= roundsTotal()) { complete = true; active = false; }
    }
    /** Standings order indices 0..5, points then wins. */
    public int[] standings() {
        int[] order = {0, 1, 2, 3, 4, 5};
        for (int i = 0; i < 6; i++)
            for (int j = i + 1; j < 6; j++) {
                int a = order[i], b = order[j];
                if (points[b] > points[a]
                        || (points[b] == points[a] && wins[b] > wins[a])) {
                    order[i] = b; order[j] = a;
                }
            }
        return order;
    }
    public int playerStanding() {
        int[] o = standings();
        for (int i = 0; i < 6; i++) if (o[i] == 0) return i + 1;
        return 6;
    }
    public String name(int idx) {
        return idx == 0 ? "YOU (Justin)" : RIVAL_NAMES[idx - 1];
    }
    public String trophyLine() {
        if (!complete) return "";
        int p = playerStanding();
        return p == 1 ? "CHAMPION! Trophy is yours"
                : p <= 3 ? "Podium in the championship"
                : "Championship finished P" + p;
    }
    public String encode() {
        StringBuilder sb = new StringBuilder();
        sb.append(round).append(',').append(active ? 1 : 0).append(',')
                .append(complete ? 1 : 0).append(',').append(lastPlayerPos);
        for (int i = 0; i < 6; i++)
            sb.append(',').append(points[i]).append(',').append(wins[i]);
        return sb.toString();
    }
    public static Championship decode(String s) {
        Championship c = new Championship();
        if (s == null) return c;
        try {
            String[] p = s.split(",");
            if (p.length >= 16) {
                c.round = Integer.parseInt(p[0]);
                c.active = "1".equals(p[1]);
                c.complete = "1".equals(p[2]);
                c.lastPlayerPos = Integer.parseInt(p[3]);
                for (int i = 0; i < 6; i++) {
                    c.points[i] = Integer.parseInt(p[4 + i * 2]);
                    c.wins[i] = Integer.parseInt(p[5 + i * 2]);
                }
            }
        } catch (Exception ignored) { return new Championship(); }
        return c;
    }
}
