package com.edrift.mt09gp.audio;

/**
 * Original Eurobeat soundtrack data (pure Java, headless-testable).
 *
 * Four original tracks in the Eurobeat genre style. Since v1.9.13 they are
 * finished audio files rendered offline (tools/music/render_soundtrack.py:
 * layered drums/bass/supersaw/guitar/strings/brass, mixing and mastering)
 * and packaged as OGG assets, streamed by MusicPlayer -- no music is
 * synthesised on the fly in game. Vocals are original Japanese lyrics about
 * MT-09 racing voiced with Japanese text-to-speech and pitch-processed onto
 * each chorus melody offline; synthesised voices, not human studio singers.
 * No Initial D songs, melodies, lyrics or samples are used.
 *
 * Vocal phrases are 32 sixteenth steps (2 bars). Notes are semitone offsets
 * from root+24; -99 = rest, -98 = sustain. Vowels: 0=a 1=i 2=u 3=e 4=o,
 * -1 = no new syllable. The vowel sequence follows the romaji chorus.
 */
public final class MusicModel {
    private MusicModel() {}

    public static final int TRACK_COUNT = 4;
    public static final int BARS = 16;
    public static final int STEPS = BARS * 16;
    public static final int[] VOLUME_STEPS = {0, 25, 50, 75, 100};
    public static final int DEFAULT_MUSIC_VOLUME = 75;
    public static final int DEFAULT_ENGINE_VOLUME = 100;

    public static final class Track {
        public final String title;
        public final String titleJp;
        public final int bpm;
        public final int rootMidi;          // bass root
        public final int[] chordOff;        // 16 bars, semitones from root
        public final boolean[] chordMinor;  // 16 bars
        public final int[][] vocalNotes;    // 3 phrases x 32 steps
        public final int[][] vocalVowels;   // 3 phrases x 32 steps
        public final String[] lyricsJp;
        public final String[] lyricsRomaji;
        public final String[] lyricsEnglish;
        /** Packaged OGG asset played by MusicPlayer (v1.9.13). */
        public String assetPath;
        /** Rendered duration in seconds (tools/music/soundtrack-report.json). */
        public double durationSeconds;

        Track(String title, String titleJp, int bpm, int rootMidi,
              int[] chordOff, boolean[] chordMinor,
              int[][] vocalNotes, int[][] vocalVowels,
              String[] lyricsJp, String[] lyricsRomaji,
              String[] lyricsEnglish) {
            this.title = title;
            this.titleJp = titleJp;
            this.bpm = bpm;
            this.rootMidi = rootMidi;
            this.chordOff = chordOff;
            this.chordMinor = chordMinor;
            this.vocalNotes = vocalNotes;
            this.vocalVowels = vocalVowels;
            this.lyricsJp = lyricsJp;
            this.lyricsRomaji = lyricsRomaji;
            this.lyricsEnglish = lyricsEnglish;
        }

        public double loopSeconds() {
            return STEPS * 60.0 / (bpm * 4.0);
        }
    }

    private static boolean[] minor(String pattern) {
        boolean[] out = new boolean[pattern.length()];
        for (int i = 0; i < pattern.length(); i++)
            out[i] = pattern.charAt(i) == 'm';
        return out;
    }

    public static final Track[] TRACKS = {
        new Track("Midnight CP3 Heartbeat", "真夜中のCP3の鼓動", 158, 42,
            new int[]{0, -4, 3, 5, 0, -4, 5, 7, 0, -4, 3, 5, -2, 7, 0, 7},
            minor("m..mm.mm.m..m.m."),
            new int[][]{
                {7,-98,-99,7, 10,-98,7,-99, 5,-98,7,-99, 10,-98,-98,-99,
                 12,-98,10,7, 10,-98,7,5, 7,-98,-99,5, 3,-98,-98,-99},
                {10,-98,-99,10, 12,-98,10,-99, 7,-98,10,-99, 12,-98,-98,-99,
                 15,-98,12,10, 12,-98,10,7, 10,-98,-99,7, 7,-98,-98,-99},
                {12,-98,10,7, 10,-98,7,5, 7,-98,-99,5, 10,-98,-98,-99,
                 12,-98,15,12, 10,-98,7,10, 7,-98,-99,5, 7,-98,-98,-98}},
            new int[][]{
                {4,-1,-1,4, 2,-1,4,-1, 0,-1,2,-1, 4,-1,-1,-1,
                 4,-1,3,2, 0,-1,4,3, 2,-1,-1,0, 3,-1,-1,-1},
                {1,-1,-1,1, 0,-1,1,-1, 4,-1,0,-1, 1,-1,-1,-1,
                 0,-1,3,1, 0,-1,4,2, 1,-1,-1,0, 0,-1,-1,-1},
                {4,-1,2,0, 0,-1,3,1, 4,-1,-1,2, 0,-1,-1,-1,
                 0,-1,1,4, 3,-1,4,1, 2,-1,-1,0, 3,-1,-1,-1}},
            new String[]{"夜の風を切って走れ", "三つの鼓動が叫ぶ",
                    "星空の下アクセル開け", "明日へ続く道を掴め"},
            new String[]{"Yoru no kaze wo kitte hashire",
                    "Mittsu no kodou ga sakebu",
                    "Hoshizora no shita akuseru ake",
                    "Asu e tsuzuku michi wo tsukame"},
            new String[]{"Cut through the night wind and run",
                    "Three heartbeats are shouting",
                    "Open the throttle under the stars",
                    "Grab the road that leads to tomorrow"}),
        new Track("Phillip Island Sunrise", "フィリップ島の朝日", 146, 47,
            new int[]{0, 5, 7, 9, 0, 5, 7, 4, 0, 5, 7, 9, 5, 7, 0, 7},
            minor("................"),
            new int[][]{
                {3,-98,-99,3, 7,-98,5,-99, 3,-98,5,-99, 7,-98,-98,-99,
                 10,-98,7,5, 7,-98,5,3, 5,-98,-99,3, 0,-98,-98,-99},
                {7,-98,-99,7, 10,-98,7,-99, 5,-98,7,-99, 10,-98,-98,-99,
                 12,-98,10,7, 10,-98,7,5, 7,-98,-99,5, 3,-98,-98,-99},
                {10,-98,7,5, 7,-98,10,-99, 12,-98,10,7, 10,-98,-98,-99,
                 15,-98,12,10, 12,-98,10,7, 10,-98,-99,7, 7,-98,-98,-98}},
            new int[][]{
                {2,-1,-1,2, 1,-1,0,-1, 3,-1,0,-1, 2,-1,-1,-1,
                 4,-1,2,0, 1,-1,0,3, 2,-1,-1,0, 1,-1,-1,-1},
                {4,-1,-1,4, 0,-1,0,-1, 1,-1,1,-1, 4,-1,-1,-1,
                 0,-1,2,0, 1,-1,0,2, 3,-1,-1,1, 0,-1,-1,-1},
                {1,-1,4,0, 0,-1,3,1, 4,-1,2,0, 1,-1,-1,-1,
                 3,-1,0,1, 0,-1,4,2, 3,-1,-1,0, 0,-1,-1,-1}},
            new String[]{"海の光が背中を押す", "コーナーの先に夢がある",
                    "潮風浴びてギアを上げろ", "フィリップ島の朝を駆けろ"},
            new String[]{"Umi no hikari ga senaka wo osu",
                    "Koonaa no saki ni yume ga aru",
                    "Shiokaze abite gia wo agero",
                    "Firippu-jima no asa wo kakero"},
            new String[]{"Ocean light pushes at my back",
                    "A dream waits beyond the corner",
                    "Bathed in sea wind, shift up",
                    "Race through the Phillip Island morning"}),
        new Track("Dark Side Overdrive", "ダークサイド・オーバードライブ", 166, 38,
            new int[]{0, -2, -4, -5, 0, -2, -4, -5, 0, -2, -4, 3, -7, -5, 0, -5},
            minor("m...m...m...m.m."),
            new int[][]{
                {12,-98,-99,12, 10,-98,12,-99, 15,-98,12,-99, 10,-98,-98,-99,
                 12,-98,10,8, 10,-98,12,10, 8,-98,-99,10, 12,-98,-98,-99},
                {15,-98,-99,15, 12,-98,15,-99, 17,-98,15,-99, 12,-98,-98,-99,
                 15,-98,12,10, 12,-98,10,8, 10,-98,-99,8, 12,-98,-98,-99},
                {17,-98,15,12, 15,-98,12,-99, 12,-98,10,8, 10,-98,-98,-99,
                 15,-98,17,15, 12,-98,15,12, 10,-98,-99,12, 12,-98,-98,-98}},
            new int[][]{
                {0,-1,-1,0, 2,-1,0,-1, 3,-1,1,-1, 0,-1,-1,-1,
                 1,-1,3,1, 0,-1,4,1, 2,-1,-1,0, 1,-1,-1,-1},
                {2,-1,-1,2, 1,-1,4,-1, 0,-1,1,-1, 2,-1,-1,-1,
                 1,-1,2,4, 0,-1,2,1, 0,-1,-1,3, 1,-1,-1,-1},
                {3,-1,0,1, 0,-1,1,-1, 4,-1,3,0, 1,-1,-1,-1,
                 0,-1,1,3, 2,-1,0,4, 1,-1,-1,0, 3,-1,-1,-1}},
            new String[]{"闇を裂いてエンジン唸る", "黒い影が月を追う",
                    "限界なんて置いていけ", "ダークサイドで燃え上がれ"},
            new String[]{"Yami wo saite enjin unaru",
                    "Kuroi kage ga tsuki wo ou",
                    "Genkai nante oite ike",
                    "Daaku saido de moeagare"},
            new String[]{"Tear the darkness, engine howling",
                    "A black shadow chases the moon",
                    "Leave limits behind",
                    "Burn bright on the dark side"}),
        new Track("Three Cylinders, One Heart", "三気筒一心", 140, 43,
            new int[]{0, -4, 7, 5, 0, -4, 5, 7, 0, -4, 7, 5, 5, 7, 0, 7},
            minor("m.m.m.m.m.m.m.m."),
            new int[][]{
                {7,-98,-99,5, 7,-98,10,-99, 7,-98,5,-99, 3,-98,-98,-99,
                 5,-98,7,10, 12,-98,10,7, 10,-98,-99,7, 5,-98,-98,-99},
                {10,-98,-99,7, 10,-98,12,-99, 10,-98,7,-99, 5,-98,-98,-99,
                 7,-98,10,12, 15,-98,12,10, 12,-98,-99,10, 7,-98,-98,-99},
                {12,-98,10,7, 10,-98,12,-99, 15,-98,12,10, 12,-98,-98,-99,
                 10,-98,12,15, 17,-98,15,12, 15,-98,-99,12, 12,-98,-98,-98}},
            new int[][]{
                {0,-1,-1,1, 2,-1,4,-1, 0,-1,3,-1, 1,-1,-1,-1,
                 2,-1,3,4, 1,-1,0,1, 0,-1,-1,3, 1,-1,-1,-1},
                {2,-1,-1,3, 4,-1,1,-1, 0,-1,1,-1, 3,-1,-1,-1,
                 1,-1,3,4, 0,-1,1,2, 4,-1,-1,0, 1,-1,-1,-1},
                {3,-1,0,1, 2,-1,3,-1, 0,-1,1,4, 2,-1,-1,-1,
                 4,-1,1,2, 3,-1,4,1, 0,-1,-1,3, 1,-1,-1,-1}},
            new String[]{"三気筒の歌が響く", "胸の奥で火が灯る",
                    "仲間と共に風になれ", "ゴールの先も走り続け"},
            new String[]{"Sankitou no uta ga hibiku",
                    "Mune no oku de hi ga tomoru",
                    "Nakama to tomo ni kaze ni nare",
                    "Gooru no saki mo hashiri tsuzuke"},
            new String[]{"The triple's song resounds",
                    "A fire lights deep in my chest",
                    "Become the wind with my friends",
                    "Keep running beyond the finish"}),
    };

    static {
        double[] durations = {61.96, 66.95, 59.03, 69.77};
        for (int i = 0; i < TRACKS.length; i++) {
            TRACKS[i].assetPath = "music/track" + i + ".ogg";
            TRACKS[i].durationSeconds = durations[i];
        }
    }

    public static int clampVolumePercent(int pct) {
        int best = VOLUME_STEPS[0];
        for (int s : VOLUME_STEPS)
            if (Math.abs(s - pct) < Math.abs(best - pct)) best = s;
        return best;
    }

    /** Next volume step up, wrapping 100 -> 0. */
    public static int cycleVolumePercent(int pct) {
        int cur = clampVolumePercent(pct);
        for (int i = 0; i < VOLUME_STEPS.length; i++)
            if (VOLUME_STEPS[i] == cur)
                return VOLUME_STEPS[(i + 1) % VOLUME_STEPS.length];
        return DEFAULT_MUSIC_VOLUME;
    }

    /** Perceptual gain for a volume percent: 0->0, 75->0.65, 100->1. */
    public static float gainForPercent(int pct) {
        float p = clampVolumePercent(pct) / 100f;
        return (float) Math.pow(p, 1.5);
    }

    /** Shuffle choice: any track except the current one. */
    public static int nextTrack(int current, float random01) {
        int cur = ((current % TRACK_COUNT) + TRACK_COUNT) % TRACK_COUNT;
        float r = random01;
        if (Float.isNaN(r) || r < 0f) r = 0f;
        if (r >= 1f) r = 0.999f;
        int pick = (int) (r * (TRACK_COUNT - 1));
        if (pick >= cur) pick++;
        return pick;
    }
}
