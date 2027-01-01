package com.edrift.mt09gp.game;

import java.util.Random;

/** Unlock progression, easy daily/weekly challenges, free season
 *  pass and seasonal events (v1.9.24). Everything is earned by
 *  racing, no payment, no server. Challenges are deliberately easy:
 *  achievable in one casual session, no win/podium required. */
public final class Progression {
    public int xp = 0;
    public int races = 0, finishes = 0, laps = 0, wins = 0, podiums = 0;
    public float distanceKm = 0f;
    public int challengesDone = 0;
    // Daily/weekly counters (reset by date key).
    public String dayKey = "", weekKey = "";
    public int racesToday = 0, lapsToday = 0, ttToday = 0;
    public float kmToday = 0f;
    public int racesWeek = 0, lapsWeek = 0;
    public float kmWeek = 0f;
    public int dailyClaimedMask = 0, weeklyClaimedMask = 0;
    public int assistTier = 2; // 0 off, 1 standard, 2 full (onboarding)
    public static final String[] ASSIST_NAMES =
            {"ASSISTS OFF", "ASSISTS STANDARD", "ASSISTS FULL"};
    public static final String[] LICENCES =
            {"ROOKIE", "CLUB", "NATIONAL", "INTERNATIONAL", "GP LICENCE"};
    public static final int[] LEVEL_XP = {0, 300, 800, 1600, 3000};
    public static final String[] UNLOCKS = {
            "Dark Side suit (Lv2)", "Sprint mode + Pro setup range (Lv2)",
            "Seasonal cups (Lv3)", "Gold result-card frame (Lv4)",
            "Gold Champion suit (Lv5)"};
    public static final String[] PASS_REWARDS = {
            "Rookie badge", "Dark Side suit", "Sprint mode",
            "Wet Cup entry", "Pro setup range", "Night Cup entry",
            "Gold card frame", "Champion title", "Gold Champion suit",
            "Dark Side legend badge"};

    public int level() {
        int lv = 1;
        for (int i = 0; i < LEVEL_XP.length; i++)
            if (xp >= LEVEL_XP[i]) lv = i + 1;
        return lv;
    }
    public String licence() { return LICENCES[level() - 1]; }
    public int xpToNext() {
        int lv = level();
        return lv >= 5 ? 0 : LEVEL_XP[lv] - xp;
    }
    public boolean outfitUnlocked(int idx) {
        return idx < 8 || (idx == 8 && level() >= 2)
                || (idx >= 9 && level() >= 5);
    }
    public int setupRange() { return level() >= 2 ? 3 : 2; }
    public float assistGrip() {
        return assistTier == 2 ? 1.05f : assistTier == 1 ? 1.02f : 1f;
    }
    public int passTier() { return Math.min(10, 1 + xp / 350); }
    public int passProgressPct() {
        return passTier() >= 10 ? 100 : (xp % 350) * 100 / 350;
    }

    public void rollDate(String today, String week) {
        if (!today.equals(dayKey)) {
            dayKey = today; racesToday = 0; lapsToday = 0; ttToday = 0;
            kmToday = 0f; dailyClaimedMask = 0;
        }
        if (!week.equals(weekKey)) {
            weekKey = week; racesWeek = 0; lapsWeek = 0; kmWeek = 0f;
            weeklyClaimedMask = 0;
        }
    }
    /** Easy daily challenges, seeded by date. Targets are generous. */
    public static String[] dailyChallenges(String dayKey) {
        String[][] pool = {
                {"Finish any race (any position)", "1"},
                {"Ride 4 km total", "4"},
                {"Complete 2 laps", "2"},
                {"Do a time-trial lap", "1"},
                {"Finish a sprint or race", "1"},
                {"Ride 6 km total", "6"}};
        Random r = new Random(dayKey.hashCode());
        String[] out = new String[3];
        boolean[] used = new boolean[pool.length];
        for (int i = 0; i < 3; i++) {
            int k;
            do { k = r.nextInt(pool.length); } while (used[k]);
            used[k] = true;
            out[i] = pool[k][0];
        }
        return out;
    }
    public float dailyProgress(int i, String dayKey) {
        String c = dailyChallenges(dayKey)[i];
        if (c.contains("time-trial")) return Math.min(1f, ttToday);
        if (c.contains("4 km")) return Math.min(1f, kmToday / 4f);
        if (c.contains("6 km")) return Math.min(1f, kmToday / 6f);
        if (c.contains("2 laps")) return Math.min(1f, lapsToday / 2f);
        return Math.min(1f, racesToday);
    }
    public static String[] weeklyChallenges() {
        return new String[]{"Finish 3 races this week",
                "Ride 20 km this week", "Complete 9 laps this week"};
    }
    public float weeklyProgress(int i) {
        return i == 0 ? Math.min(1f, racesWeek / 3f)
                : i == 1 ? Math.min(1f, kmWeek / 20f)
                : Math.min(1f, lapsWeek / 9f);
    }
    /** Claim completed challenges; returns XP awarded. */
    public int claimChallenges() {
        int award = 0;
        for (int i = 0; i < 3; i++) {
            if (dailyProgress(i, dayKey) >= 1f
                    && (dailyClaimedMask & (1 << i)) == 0) {
                dailyClaimedMask |= 1 << i;
                challengesDone++; award += 60;
            }
            if (weeklyProgress(i) >= 1f
                    && (weeklyClaimedMask & (1 << i)) == 0) {
                weeklyClaimedMask |= 1 << i;
                challengesDone++; award += 150;
            }
        }
        xp += award;
        return award;
    }
    public void recordLap(float km) {
        laps++; lapsToday++; lapsWeek++;
        distanceKm += km; kmToday += km; kmWeek += km;
    }
    /** Returns XP awarded for the finish. */
    public int recordFinish(int pos, boolean timeTrial, boolean newPb) {
        races++; finishes++; racesToday++; racesWeek++;
        if (timeTrial) ttToday++;
        if (pos == 1) wins++;
        if (pos <= 3) podiums++;
        int award = 100 + Math.max(0, 7 - pos) * 15 + (newPb ? 75 : 0);
        xp += award;
        award += claimChallenges();
        return award;
    }

    // ---- seasonal events (offline rotating calendar) ----
    public static final String[] EVENTS = {
            "DARK SIDE CUP - Phillip Island, cloudy",
            "WET CUP - Assen, rain",
            "SPRINT CUP - Jerez, 1 lap",
            "TT CUP - Bathurst time trial"};
    public static int eventForWeek(String weekKey) {
        return Math.abs(weekKey.hashCode()) % EVENTS.length;
    }
    /** {trackIdx, mode, weatherOrdinal, laps} for an event. */
    public static int[] eventConfig(int event) {
        switch (event % EVENTS.length) {
            case 1: return new int[]{7, 0, 2, 3};   // Assen rain race
            case 2: return new int[]{6, 3, 0, 1};   // Jerez sprint
            case 3: return new int[]{4, 1, 0, 3};   // Bathurst TT
            default: return new int[]{0, 0, 1, 3};  // PI cloudy
        }
    }

    public String careerTitle() {
        return new String[]{"Chapter 1: Club Rookie",
                "Chapter 2: Dark Side Debut",
                "Chapter 3: National Contender",
                "Chapter 4: International Threat",
                "Chapter 5: GP Licence"}[level() - 1];
    }
    public String careerText() {
        return new String[]{
            "Falcon-9: 'Club racing, kid. Earn your stripes.'",
            "Viper-93: 'You brake late. I brake later.'",
            "Comet-20: 'Rain separates riders from passengers.'",
            "Turbo-1: 'Catch my slipstream if you can.'",
            "Storm-33: 'Smooth is fast. See you at the front.'"
        }[level() - 1];
    }
    public String encode() {
        return xp + "," + races + "," + finishes + "," + laps + ","
                + wins + "," + podiums + "," + distanceKm + ","
                + challengesDone + "," + dayKey + "," + weekKey + ","
                + racesToday + "," + lapsToday + "," + ttToday + ","
                + kmToday + "," + racesWeek + "," + lapsWeek + ","
                + kmWeek + "," + dailyClaimedMask + ","
                + weeklyClaimedMask + "," + assistTier;
    }
    public static Progression decode(String s) {
        Progression p = new Progression();
        if (s == null) return p;
        try {
            String[] a = s.split(",", -1);
            if (a.length >= 20) {
                p.xp = Integer.parseInt(a[0]);
                p.races = Integer.parseInt(a[1]);
                p.finishes = Integer.parseInt(a[2]);
                p.laps = Integer.parseInt(a[3]);
                p.wins = Integer.parseInt(a[4]);
                p.podiums = Integer.parseInt(a[5]);
                p.distanceKm = Float.parseFloat(a[6]);
                p.challengesDone = Integer.parseInt(a[7]);
                p.dayKey = a[8]; p.weekKey = a[9];
                p.racesToday = Integer.parseInt(a[10]);
                p.lapsToday = Integer.parseInt(a[11]);
                p.ttToday = Integer.parseInt(a[12]);
                p.kmToday = Float.parseFloat(a[13]);
                p.racesWeek = Integer.parseInt(a[14]);
                p.lapsWeek = Integer.parseInt(a[15]);
                p.kmWeek = Float.parseFloat(a[16]);
                p.dailyClaimedMask = Integer.parseInt(a[17]);
                p.weeklyClaimedMask = Integer.parseInt(a[18]);
                p.assistTier = Math.max(0, Math.min(2,
                        Integer.parseInt(a[19])));
            }
        } catch (Exception ignored) { return new Progression(); }
        return p;
    }
}
