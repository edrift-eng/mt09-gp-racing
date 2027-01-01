package com.edrift.mt09gp.game;

import java.util.Random;

/** All mutable race state + motorcycle physics. Pure Java, fixed-step friendly. */
public final class GameState {
    public enum Phase { SPLASH, INTRO, MENU, CINEMATIC, COUNTDOWN, RACE, FINISH, PAUSED, PHOTO, REPLAY }
    public enum Weather { SUNNY, CLOUDY, RAIN, NIGHT }

    public volatile Phase phase = Phase.SPLASH;
    public float phaseTime = 0f;
    public int trackIdx = 0;
    public volatile int gen = 1;              // Justin's own bike is Gen 1
    public int colourIdx = 0;
    public int riderIdx = 0;         // selectable MotoGP-style outfit
    public volatile Weather weather = Weather.SUNNY;
    public boolean weatherLocked = false;
    public int cameraMode = 1;       // 0 cockpit, 1 chase near, 2 chase far
    public boolean gyroEnabled = true;
    public boolean gyroInvert = false;
    public boolean gyroCalibrated = false;
    public float gyroLean = 0f;      // -1..1 from sensors
    public float dragLean = 0f;      // -1..1 fallback
    public boolean showCredits = false;
    /** Exhaust selection: 0 stock, 1 Akrapovic, 2 Yoshimura
     *  (EngineAudioModel constants; persisted, menu button cycles). */
    public volatile int exhaust = 0;

    public void cycleExhaust() { exhaust = (exhaust + 1) % 3; }
    /** Eurobeat soundtrack on/off + volumes (percent, persisted,
     *  menu buttons; music and engine volumes are separate). */
    public boolean musicEnabled = true;
    public volatile boolean musicInstrumental = false;
    public volatile float controllerSensitivity = 1.0f;
    /** Semi-transparent racing-line overlay (v1.9.18, persisted,
     *  menu LINE button; default on). */
    public volatile boolean racingLineEnabled = true;
    // --- v1.9.23 features ---
    public static final int MODE_RACE = 0, MODE_TIME_TRIAL = 1,
            MODE_CHAMPIONSHIP = 2, MODE_SPRINT = 3;
    public static final String[] MODE_NAMES =
            {"RACE", "TIME TRIAL", "CHAMPIONSHIP", "SPRINT 1 LAP"};
    public int lapsTotal = 3;
    public final Progression progression = new Progression();
    /** Local PB leaderboard table [circuit][gen], host-loaded. */
    public final float[][] pbTable = new float[8][4];
    public int lastXpAward = 0;
    // v1.9.25 forgiveness + feedback
    public final CornerFeedback cornerFeedback = new CornerFeedback();
    public volatile boolean rewindEnabled = true;
    public volatile int rewindUses = 3;
    public volatile boolean generousLimits = true;
    public volatile boolean cornerFeedbackEnabled = true;
    private final java.util.ArrayDeque<float[]> snapshots =
            new java.util.ArrayDeque<float[]>();
    private float snapshotTimer = 0f;
    public float wallLimit() {
        // Visual wall stays put; generous limits widen the
        // off-track physics threshold instead (no riding through
        // the Armco).
        return WallCollision.wallLateral(track.width);
    }
    public boolean rewind() {
        if (!rewindEnabled || rewindUses <= 0 || snapshots.size() < 4
                || phase != Phase.RACE) return false;
        float[] snap = null;
        int target = Math.min(10, snapshots.size() - 1);
        java.util.Iterator<float[]> it = snapshots.iterator();
        for (int i = 0; i <= target && it.hasNext(); i++) snap = it.next();
        if (snap == null) return false;
        px = snap[0]; py = snap[1]; pz = snap[2]; heading = snap[3];
        speed = snap[4]; gear = Math.max(1, Math.round(snap[5]));
        progress = snap[6]; raceTime = snap[7]; lapStart = snap[8];
        lap = Math.max(1, Math.round(snap[9])); lean = snap[10];
        for (int i = 0; i < RIVALS; i++) {
            rivals[i].s = snap[11 + i * 3];
            rivals[i].progress = snap[11 + i * 3];
            rivals[i].lateral = snap[12 + i * 3];
            rivals[i].speed = snap[13 + i * 3];
        }
        crashTimer = 0f; crashFlip = 0f; ghostTimer = 1.5f;
        rewindUses--;
        snapshots.clear();
        conditions.say("REWOUND - " + rewindUses + " left");
        return true;
    }
    private void takeSnapshot() {
        float[] snap = new float[11 + RIVALS * 3];
        snap[0] = px; snap[1] = py; snap[2] = pz; snap[3] = heading;
        snap[4] = speed; snap[5] = gear; snap[6] = progress;
        snap[7] = raceTime; snap[8] = lapStart; snap[9] = lap;
        snap[10] = lean;
        for (int i = 0; i < RIVALS; i++) {
            snap[11 + i * 3] = rivals[i].progress;
            snap[12 + i * 3] = rivals[i].lateral;
            snap[13 + i * 3] = rivals[i].speed;
        }
        snapshots.addFirst(snap);
        while (snapshots.size() > 24) snapshots.removeLast();
    }
    private boolean progressionRecorded = false;
    public volatile int mode = MODE_RACE;
    public final BikeSetup[] setups = {new BikeSetup(), new BikeSetup(),
            new BikeSetup(), new BikeSetup()};
    public BikeSetup setup() { return setups[Math.max(0, Math.min(3, gen - 1))]; }
    public final Championship championship = new Championship();
    public final RaceConditions conditions = new RaceConditions();
    /** Personal-best ghost for current circuit/gen (loaded by host). */
    public GhostLap pbGhost = new GhostLap();
    public float pbLapTime = 0f;
    public final GhostLap currentLap = new GhostLap();
    public GhostLap lastLapRecording = new GhostLap();
    public final float[] ghostPose = new float[8];
    public volatile boolean ghostVisible = false;
    public final float[] sectorTimes = new float[3];
    public final float[] lastSectors = new float[3];
    public int currentSector = 0;
    public volatile float sectorDelta = 0f;
    public boolean newPersonalBest = false;
    private boolean championshipRecorded = false;
    public float replayTime = 0f;
    public boolean replayPlaying = true;
    public Phase phaseBeforePhoto = Phase.PAUSED;
    public float photoAngle = 0.7f, photoHeight = 1.6f, photoDist = 5.2f;
    public volatile boolean hapticsEnabled = true;
    public volatile float gyroSensitivity = 1f;   // 0.6..1.6
    public volatile float gyroDeadzone = 0.04f;   // 0..0.15
    public volatile boolean perfHudEnabled = false;
    /** v1.9.29 screen rain droplets + sun glare (Settings toggle). */
    public volatile boolean weatherFxEnabled = true;
    /** v1.9.31 intro montage after splash (Settings toggle). */
    public volatile boolean introEnabled = true;
    /** v1.9.33 upcoming-turn direction arrow (Settings toggle). */
    public volatile boolean turnArrowEnabled = true;
    public volatile float perfFps = 0f, perfFrameMs = 0f;
    /** Haptic event queue: 1 shift, 2 crash, 3 kerb (host consumes). */
    public volatile int hapticEvent = 0;
    public interface FeatureListener {
        void onPersonalBest(int trackIdx, int gen, GhostLap ghost);
        void onChampionshipChanged();
    }
    public FeatureListener featureListener;
    public void cycleMode() { mode = (mode + 1) % 4; }
    /** Apply a seasonal event config (track/mode/weather/laps). */
    public void applyEvent(int event) {
        int[] cfg = Progression.eventConfig(event);
        trackIdx = cfg[0]; mode = cfg[1];
        weather = Weather.values()[cfg[2]];
        weatherLocked = true; lapsTotal = cfg[3];
    }
    public void requestPit() {
        conditions.pitArmed = !conditions.pitArmed;
        conditions.say(conditions.pitArmed
                ? "PIT ARMED - slow on start straight"
                : "PIT CANCELLED");
    }
    public boolean startReplay() {
        if (lastLapRecording.isEmpty()) return false;
        replayTime = 0f; replayPlaying = true;
        phase = Phase.REPLAY; phaseTime = 0f;
        return true;
    }
    /** Lock-free audio state (v1.9.18 packaged FX): brake pressure,
     *  combined slip 0..1, rear slip 0..1, surface code
     *  (FxAudioModel.SURFACE_*). Written in updatePlayer, read by
     *  the main-thread audio poll without the game lock. */
    public volatile float audioBrake = 0f;
    public volatile float audioSlip = 0f;
    public volatile float audioRearSlip = 0f;
    public volatile int audioSurface = 0;
    /** Now-playing soundtrack state (v1.9.12), written by the audio
     *  poll on the main thread, read by HUD: current track index,
     *  title-toast countdown, CPU-guard flag. Volatile so neither
     *  side needs the game lock (ANR: GL holds it for whole frames). */
    public volatile int musicTrackIdx = -1;
    public volatile float musicTitleTimer = 0f;
    public volatile boolean musicGuardTripped = false;
    /** Nearest rival distance cached in update() for lock-free audio. */
    public volatile float nearestRivalCached = 999f;
    public int musicVolume = 75;
    public int engineVolume = 100;
    public void cycleMusicVolume() {
        musicVolume = com.edrift.mt09gp.audio.MusicModel
                .cycleVolumePercent(musicVolume);
    }
    public void cycleEngineVolume() {
        engineVolume = com.edrift.mt09gp.audio.MusicModel
                .cycleVolumePercent(engineVolume);
    }
    /** AI difficulty: 0 Easy, 1 Normal, 2 Hard (persisted). */
    public int difficulty = 1;
    /** Variant index into GenerationRegistry variants for the selected
     *  gen (Standard/SP/Y-AMT where offered; persisted). Visual deltas
     *  beyond spec/label are documented deferred in docs/AUDIT.md. */
    public int variant = 0;
    public RacingLine racingLine;
    /** Per-generation specs (assets/bike_specs.json, defaults built in). */
    public BikeSpec[] specs = BikeSpec.defaults();
    /** Two-wheeler dynamics state for the player. */
    public final BikeDynamics dyn = new BikeDynamics();
    /** Surface/tyre grip session state (rubber line, tyre temp). */
    public final SurfaceGrip surface = new SurfaceGrip();
    /** Renderer fallback diagnostic (v1.5.1), shown on screen if set. */
    public volatile String renderDiag = "";

    // Menu bike showcase (turntable): angle/velocity in radians(/s).
    public float showcaseAngle = -0.65f;
    public float showcaseVelocity = 0f;
    public boolean showcaseDragging = false;
    public float showcaseResumeDelay = 0f;
    public static final float SHOWCASE_AUTO_SPEED = 0.45f; // rad/s

    /** Selection mapping used by the menu showcase: gen + colour -> model. */
    public int showcaseSelectionKey() { return gen * 100 + colourIdx; }

    public void selectGeneration(int newGen) {
        gen = Math.max(1, Math.min(4, newGen));
        if (colourIdx < 0) colourIdx = 0;
        // colour count differs per gen; HudView clamps against BikeFactory,
        // renderer also clamps in BikeFactory.buildBike.
    }

    public void selectRider(int newRider, int riderCount) {
        riderIdx = riderCount <= 0 ? 0
                : Math.max(0, Math.min(riderCount - 1, newRider));
    }

    public void selectColour(int newColour, int colourCount) {
        colourIdx = colourCount <= 0 ? 0
                : Math.max(0, Math.min(colourCount - 1, newColour));
    }

    /** Advance turntable: drag pauses, auto-rotate resumes after a delay. */
    public void updateShowcase(float dt) {
        if (dt <= 0f) return;
        if (dt > 0.05f) dt = 0.05f;
        if (showcaseDragging) {
            showcaseResumeDelay = 2.5f;
            return;
        }
        if (showcaseResumeDelay > 0f) {
            showcaseResumeDelay -= dt;
            showcaseAngle += showcaseVelocity * dt;
            showcaseVelocity *= Math.max(0f, 1f - 2.2f * dt);
        } else {
            showcaseAngle += (SHOWCASE_AUTO_SPEED + showcaseVelocity) * dt;
            showcaseVelocity *= Math.max(0f, 1f - 1.4f * dt);
            if (Math.abs(showcaseVelocity) < 0.001f) showcaseVelocity = 0f;
        }
        while (showcaseAngle > Math.PI) showcaseAngle -= 2 * Math.PI;
        while (showcaseAngle < -Math.PI) showcaseAngle += 2 * Math.PI;
    }

    public TrackData track;
    public final Random rng = new Random();

    // player
    public float px, pz, py, heading;
    public volatile float speed;   // m, rad, m/s (negative = reversing)
    public float lean;                          // rad, + = leaning right
    public float steerVis;
    public volatile int gear = 1;
    public volatile float rpm = 1400f;
    public volatile float throttle;
    public float brake;               // 0..1 inputs
    public boolean reversing = false;
    public float progress;                      // unwrapped metres along track
    public float lateral;                       // metres right of centreline
    public int nearIdx = 0;
    public int lap = 1;
    public float odoKm = 12847f, tripKm = 0f;
    public float raceTime = 0f, bestLap = 0f, lastLap = 0f, lapStart = 0f;
    public int position = 6;
    public volatile boolean offTrack = false;
    /** Diagnostics (v1.9.3): segment-true lateral/euclidean distance
     *  to centreline, nearest road elevation and spline s. Shown in
     *  HUD when off track / anomalous so a screenshot carries data. */
    public float debugDist = 0f, debugRoadY = 0f, debugS = 0f;
    private float anomalyTimer = 0f, stuckTimer = 0f;
    public float wheelSpin = 0f;
    public float countdown = 0f;
    public int finishPosition = 0;

    private float redlineTimer = 0f, lugTimer = 0f, shiftCooldown = 0f;
    /** v1.9.20 semi-auto braking downshift: confirm timer, manual
     *  override window and previous speed for deceleration. */
    private float brakeShiftTimer = 0f, manualShiftTimer = 0f;
    private float prevSpeed = 0f;
    public float shiftFlash = 0f;
    public boolean limiterActive = false;
    public float crashCooldown = 0f;
    /** Wall crash state (v1.9.0): penalty timer, flip animation
     *  progress 0..1, post-reset ghost/invulnerability, HUD message. */
    public float crashTimer = 0f;
    public float crashFlip = 0f;
    public float ghostTimer = 0f;
    public String penaltyMessage = "";
    public float penaltyMessageTimer = 0f;

    public static final int RIVALS = 5;
    public static final int LAPS = 3;
    public final Rival[] rivals = new Rival[RIVALS];

    public static final class Rival {
        public float s, lateral, speed, lean, heading, px, pz, py, progress;
        public int gen, colour, skill, rider;
        public float pace;        // 0.90..1.0
        public float spin, accel, forkTravel, rearTravel, pitch;
        public float mistakeTimer, mistakeLat, overtakeLat;
        public float phaseSeed;
        public boolean finished;
        public float finishTime;
    }

    // gear top speeds m/s (MT-09-ish), index 1..6
    private static final float[] GEAR_TOP = {0, 26.5f, 36f, 46f, 54f, 61f, 67f};
    public static final float REDLINE = 11200f, IDLE = 1400f;

    public GameState() {
        for (int i = 0; i < RIVALS; i++) rivals[i] = new Rival();
    }

    public void rollWeather() {
        if (weatherLocked) return;
        float r = rng.nextFloat();
        // v1.9.40: night joins the random pool (15%).
        weather = r < 0.40f ? Weather.SUNNY : (r < 0.65f ? Weather.CLOUDY
                : (r < 0.85f ? Weather.RAIN : Weather.NIGHT));
    }

    public float grip() {
        float g = weatherHandlingFactor(weather);
        if (offTrack) g *= 0.55f;
        return g;
    }

    // --- v1.9.8 weather / off-track physics multipliers (Justin) ---
    // Exact factors, composing multiplicatively with the existing
    // surface-mu model. Cloudy on-track is the baseline (all 1.00,
    // stock 0-100 km/h = 3.0 s). Handling = steering traction /
    // responsiveness + lean cap; engine = drive acceleration;
    // brake = braking deceleration.
    public static float weatherHandlingFactor(Weather w) {
        switch (w) {
            case SUNNY: return 1.10f;
            case NIGHT: return 1.10f; // dry night = sunny grip
            case RAIN: return 0.80f;
            default: return 1.00f; // CLOUDY
        }
    }

    public static float weatherEngineFactor(Weather w) {
        switch (w) {
            case SUNNY: return 0.95f;
            case NIGHT: return 0.95f;
            case RAIN: return 0.90f;
            default: return 1.00f; // CLOUDY
        }
    }

    public static float weatherBrakeFactor(Weather w) {
        return w == Weather.RAIN ? 0.80f : 1.00f;
    }

    /** Off track = beyond road + kerb (kerb is 1.2 m, matching
     *  SurfaceGrip's gravel/grass threshold). Drive acceleration
     *  halves, braking deceleration doubles, coasting unchanged. */
    public static final float OFF_TRACK_ACCEL_FACTOR = 0.5f;
    public static final float OFF_TRACK_BRAKE_FACTOR = 2.0f;
    public static final float KERB_WIDTH = 1.2f;

    public boolean offTrackPhysics(float lat, float trackWidth) {
        return Math.abs(lat) > trackWidth * 0.5f + KERB_WIDTH
                + (generousLimits ? 3f : 0f);
    }

    // --- v1.9.39 off-track surface drag (Justin) ---
    // Beyond the road edge, speed decays multiplicatively:
    // grass -10% per 500 ms, gravel/dirt -20% per 500 ms, all
    // other off-track areas (kerb / paved runoff) -15% per
    // 500 ms. The drag alone never forces speed below 60 km/h:
    // at or under 60 km/h it does not apply at all, so the rider
    // can accelerate back; braking/crashing can still go below.
    // This composes with the v1.9.8 rules (drive accel halves,
    // braking doubles off track); coasting off track now also
    // gets this surface drag (supersedes "coasting unchanged"
    // for off-track only).
    public static final float OFF_TRACK_GRASS_DRAG = 0.10f;
    public static final float OFF_TRACK_GRAVEL_DRAG = 0.20f;
    public static final float OFF_TRACK_OTHER_DRAG = 0.15f;
    public static final float OFF_TRACK_DRAG_FLOOR_MS = 60f / 3.6f;

    /** Drag fraction per 500 ms for an FxAudioModel surface code. */
    public static float offTrackDragRate(int surface) {
        if (surface == com.edrift.mt09gp.audio.FxAudioModel.SURFACE_GRASS)
            return OFF_TRACK_GRASS_DRAG;
        if (surface == com.edrift.mt09gp.audio.FxAudioModel.SURFACE_GRAVEL)
            return OFF_TRACK_GRAVEL_DRAG;
        return OFF_TRACK_OTHER_DRAG;
    }

    /**
     * Apply off-track surface drag for one step.
     *
     * @param speedBefore speed at step start (m/s)
     * @param speedAfter  speed after engine/brake/drag accel (m/s)
     * @param dt          step seconds
     * @param surface     FxAudioModel surface code at the bike
     * @param offRoad     beyond the road edge (kerb counts)
     * @return speed after surface drag; drag caps speed at
     *         max(60 km/h, speedBefore * (1-rate)^(dt/0.5)) but
     *         never raises speed or undoes braking below that.
     */
    public static float applyOffTrackDrag(float speedBefore,
                                          float speedAfter, float dt,
                                          int surface, boolean offRoad) {
        if (!offRoad || dt <= 0f
                || speedBefore <= OFF_TRACK_DRAG_FLOOR_MS)
            return speedAfter;
        double factor = Math.pow(1.0 - offTrackDragRate(surface),
                dt / 0.5);
        float cap = Math.max(OFF_TRACK_DRAG_FLOOR_MS,
                (float) (speedBefore * factor));
        return Math.min(speedAfter, cap);
    }

    public void startRace(TrackData t) {
        track = t;
        rollWeather();
        phase = Phase.CINEMATIC;
        phaseTime = 0f;
        gear = 1; speed = 0; rpm = IDLE; throttle = 0; brake = 0;
        lap = 1; raceTime = 0; bestLap = 0; lastLap = 0; lapStart = 0;
        reversing = false; redlineTimer = 0; lugTimer = 0;
        brakeShiftTimer = 0; manualShiftTimer = 0; prevSpeed = 0;
        float[] smp = new float[7];
        // grid: player 6th, staggered behind start line (s=0)
        placeOnGrid(-26f, 2.2f, smp);
        progress = -26f;
        int[] gens = {4, 3, 2, 4, 3};
        for (int i = 0; i < RIVALS; i++) {
            Rival r = rivals[i];
            float gs = -6f - i * 4.2f;
            float lat = (i % 2 == 0 ? -2.2f : 2.2f);
            track.sample(gs, smp);
            r.s = gs; r.progress = gs; r.lateral = lat;
            r.px = smp[0] - smp[4] * lat;   // right vector = (-tz, tx)
            r.pz = smp[2] + smp[3] * lat;
            r.py = smp[1];
            r.heading = (float) Math.atan2(smp[3], -smp[4]);
            r.speed = 0; r.lean = 0; r.spin = 0; r.accel = 0;
            r.forkTravel = 0; r.rearTravel = 0; r.pitch = 0;
            r.gen = gens[i]; r.colour = i % 4; r.skill = i;
            // Varied MotoGP-style field: five outfits, none matching player.
            r.rider = (riderIdx + 1 + i) % 8;
            float diffPace = difficulty == 0 ? 0.90f : difficulty == 2 ? 1.0f : 0.955f;
            r.pace = diffPace + i * 0.008f + rng.nextFloat() * 0.008f;
            r.mistakeTimer = 6f + rng.nextFloat() * 14f;
            r.mistakeLat = 0; r.overtakeLat = 0;
            r.phaseSeed = rng.nextFloat() * 100f;
            r.finished = false; r.finishTime = 0;
        }
        position = mode == MODE_TIME_TRIAL ? 1 : 6;
        conditions.reset(weather, weatherLocked);
        currentLap.clear(); lastLapRecording = new GhostLap();
        sectorTimes[0] = sectorTimes[1] = sectorTimes[2] = 0f;
        lastSectors[0] = lastSectors[1] = lastSectors[2] = 0f;
        currentSector = 0; sectorDelta = 0f; newPersonalBest = false;
        ghostVisible = false; championshipRecorded = false;
        progressionRecorded = false; rewindUses = 3; snapshots.clear();
        cornerFeedback.reset();
        if (mode == MODE_SPRINT) lapsTotal = 1;
        else lapsTotal = 3; // event sprint uses MODE_SPRINT
        anomalyTimer = 0f; stuckTimer = 0f;
        crashTimer = 0f; crashFlip = 0f; ghostTimer = 0f;
        penaltyMessage = ""; penaltyMessageTimer = 0f;
        gyroCalibrated = false;
        dyn.reset();
        racingLine = RacingLine.generate(track.cum, track.curvature,
                track.length, track.width,
                SurfaceGrip.baseMu(SurfaceGrip.stateFor(weather)));
        surface.reset(SurfaceGrip.stateFor(weather));
        lean = 0; wheelSpin = 0;
    }

    private void placeOnGrid(float s, float lat, float[] smp) {
        track.sample(s, smp);
        px = smp[0] - smp[4] * lat;
        pz = smp[2] + smp[3] * lat;
        py = smp[1];
        heading = (float) Math.atan2(smp[3], -smp[4]);
        lateral = lat;
        nearIdx = track.nearestIndex(px, pz, 0);
        lean = 0;
    }

    public void skipCinematic() {
        if (phase == Phase.CINEMATIC) { phase = Phase.COUNTDOWN; phaseTime = 0; countdown = 3.999f; }
    }

    /** Manual shift (buttons / drag / keys): respected by the
     *  semi-auto downshift for MANUAL_OVERRIDE_S afterwards. */
    /** Gen4 Y-AMT: full automatic shifting (v1.9.28). */
    public boolean yamt() { return AutoShift.isYamt(gen, variant); }

    public void shift(boolean up) {
        // Y-AMT: a manual tap is a temporary override (4 s), then
        // full auto resumes, like the real Y-AMT.
        if (doShift(up)) manualShiftTimer = yamt()
                ? AutoShift.YAMT_OVERRIDE_S
                : AutoShift.MANUAL_OVERRIDE_S;
    }

    private boolean doShift(boolean up) {
        if (phase != Phase.RACE && phase != Phase.COUNTDOWN) return false;
        if (shiftCooldown > 0) return false;
        int ng = gear + (up ? 1 : -1);
        if (ng < 1 || ng > 6) return false;
        gear = ng;
        shiftCooldown = 0.22f;
        shiftFlash = 0.45f;
        redlineTimer = 0; lugTimer = 0; brakeShiftTimer = 0;
        hapticEvent = 1;
        if (audioListener != null) audioListener.onShift(up);
        return true;
    }

    public interface AudioListener {
        void onShift(boolean up);
        /** severity 0 light / 1 medium / 2 heavy (FxAudioModel). */
        void onCrash(int severity);
    }
    public AudioListener audioListener;

    public float speedKmh() { return Math.abs(speed) * 3.6f; }

    public void update(float dt) {
        if (dt > 0.05f) dt = 0.05f;
        nearestRivalCached = nearestRivalDistance();
        phaseTime += dt;
        if (shiftFlash > 0) shiftFlash -= dt;
        if (shiftCooldown > 0) shiftCooldown -= dt;
        if (crashCooldown > 0) crashCooldown -= dt;
        if (ghostTimer > 0) ghostTimer -= dt;
        if (penaltyMessageTimer > 0) penaltyMessageTimer -= dt;

        switch (phase) {
            case PHOTO:
                return;
            case REPLAY:
                if (replayPlaying) replayTime += dt;
                float[] pose = new float[8];
                if (lastLapRecording.poseAt(replayTime, pose)) {
                    px = pose[1]; py = pose[2]; pz = pose[3];
                    heading = pose[4]; lean = pose[5];
                    speed = pose[6]; gear = Math.max(1, Math.round(pose[7]));
                    wheelSpin += speed * dt / BikeDynamics.WHEEL_RADIUS;
                }
                if (replayTime > lastLapRecording.duration() + 0.5f)
                    replayPlaying = false;
                return;
            case CINEMATIC:
                if (phaseTime > 7.5f) skipCinematic();
                idleRev(dt);
                return;
            case COUNTDOWN:
                countdown -= dt;
                idleRev(dt);
                if (countdown <= 0) { phase = Phase.RACE; phaseTime = 0; lapStart = 0; }
                return;
            case RACE:
                break;
            default:
                return;
        }

        raceTime += dt;
        snapshotTimer -= dt;
        if (snapshotTimer <= 0f) { snapshotTimer = 0.5f; takeSnapshot(); }
        if (cornerFeedbackEnabled)
            cornerFeedback.update(dt, progress, Math.abs(speed),
                    lateral, racingLine, track);
        odoKm += Math.abs(speed) * dt / 1000f;
        tripKm += Math.abs(speed) * dt / 1000f;
        updatePlayer(dt);
        if (mode != MODE_TIME_TRIAL) updateRivals(dt);
        updatePosition();
        // finish
        if (progress >= lapsTotal * track.length && phase == Phase.RACE) {
            phase = Phase.FINISH; phaseTime = 0;
            finishPosition = mode == MODE_TIME_TRIAL ? 1 : position;
            if (!progressionRecorded) {
                progressionRecorded = true;
                lastXpAward = progression.recordFinish(finishPosition,
                        mode == MODE_TIME_TRIAL, newPersonalBest);
                if (featureListener != null)
                    featureListener.onChampionshipChanged();
            }
            if (mode == MODE_CHAMPIONSHIP && !championshipRecorded) {
                championshipRecorded = true;
                // Rivals in finishing order by progress.
                int[] order = new int[RIVALS];
                boolean[] used = new boolean[RIVALS];
                for (int k = 0; k < RIVALS; k++) {
                    int bestI = -1;
                    for (int i = 0; i < RIVALS; i++)
                        if (!used[i] && (bestI < 0
                                || rivals[i].progress
                                        > rivals[bestI].progress))
                            bestI = i;
                    order[k] = bestI; used[bestI] = true;
                }
                championship.recordResult(finishPosition, order);
                if (featureListener != null)
                    featureListener.onChampionshipChanged();
            }
        }
    }

    private void idleRev(float dt) {
        float target = IDLE + throttle * 6500f;
        rpm += (target - rpm) * Math.min(1f, dt * 6f);
    }

    private void updatePlayer(float dt) {
        if (crashTimer > 0f) {
            // Flipping/crashed: controls dead, bike tumbles to a stop,
            // then resets to track centre after the 2 s penalty.
            crashTimer -= dt;
            crashFlip = Math.min(1f, crashFlip + dt / 0.9f);
            speed = Math.max(0f, speed - 26f * dt);
            float cfx = (float) Math.sin(heading);
            float cfz = -(float) Math.cos(heading);
            moveSwept(cfx, cfz, speed * dt, false);
            lean = (float) Math.sin(crashFlip * Math.PI * 2f) * 1.15f;
            if (crashTimer <= 0f) resetToCentre();
            return;
        }
        float[] smp = new float[7];
        float[] seg = new float[9];
        track.nearestSegment(px, pz, nearIdx, seg);
        nearIdx = (int) seg[0];
        track.sample(seg[1], smp);
        lateral = seg[7];
        debugDist = seg[8]; debugRoadY = seg[3]; debugS = seg[1];
        float cand = seg[1];
        float base = progress - ((progress % track.length) + track.length) % track.length;
        float best = cand + base, bd = Math.abs(best - progress);
        for (int k = -1; k <= 1; k++) {
            float c = cand + base + k * track.length;
            if (Math.abs(c - progress) < bd) { bd = Math.abs(c - progress); best = c; }
        }
        if (best > progress - 30f && best < progress + 30f) progress = best;
        py = TerrainProfile.groundY(seg[3], lateral, track.width * 0.5f);
        offTrack = Math.abs(lateral) > track.width * 0.5f;

        // --- containment watchdog (v1.9.3): hard guarantee the player
        // can never be lost off-circuit or under terrain. Segment-true
        // distance beyond the wall, or height anomaly vs road, resets
        // to centre; stopped facing outward on the runoff also resets
        // (track behind the camera reads as "disappeared").
        float wallLimit = wallLimit();
        boolean anomaly = debugDist > wallLimit + 2f
                || Math.abs(lateral) > wallLimit + 2f
                || py < debugRoadY - 3.4f || py > debugRoadY + 0.6f;
        if (debugDist > wallLimit + 10f) {
            resetToCentre("RESET TO TRACK CENTRE");
            return;
        }
        anomalyTimer = anomaly ? anomalyTimer + dt : 0f;
        if (anomalyTimer > 1f) {
            anomalyTimer = 0f;
            resetToCentre("RESET TO TRACK CENTRE");
            return;
        }
        float tangentHeading0 = (float) Math.atan2(seg[5], -seg[6]);
        float outward = (float) Math.sin(heading - tangentHeading0)
                * (lateral >= 0 ? 1f : -1f);
        boolean stuckOut = Math.abs(speed) < 0.5f && offTrack
                && Math.abs(lateral) > track.width * 0.5f + 3f
                && outward > 0.35f;
        stuckTimer = stuckOut ? stuckTimer + dt : 0f;
        if (stuckTimer > 2.5f) {
            stuckTimer = 0f;
            resetToCentre("RESET TO TRACK CENTRE");
            return;
        }

        // --- lean / steering input (mapping unchanged, Fold-validated) ---
        float gyroIn = gyroInvert ? -gyroLean : gyroLean; // invert gyro only
        float leanInput = gyroEnabled && Math.abs(gyroLean) > 0.02f ? gyroIn : dragLean;

        // --- reverse paddling ---
        reversing = gear == 1 && speed <= 0.15f && brake > 0.3f && throttle < 0.1f;
        if (reversing) {
            speed = Math.max(speed - 1.6f * dt, -1.4f); // walking pace
        }

        // --- engine / gears ---
        float top = GEAR_TOP[gear] * setup().gearTopScale();
        float speedFrac = clamp(Math.abs(speed) / top, 0f, 1.05f);
        float rpmTarget = IDLE + speedFrac * (REDLINE - IDLE);
        if (speed < 3f && throttle > 0.05f && !reversing)
            rpmTarget = Math.max(rpmTarget, IDLE + throttle * 5200f); // clutch slip launch
        rpm += (rpmTarget - rpm) * Math.min(1f, dt * 10f);
        limiterActive = rpm >= 10900f && throttle > 0.5f;

        if (manualShiftTimer > 0) manualShiftTimer -= dt;
        if (yamt() && !reversing) {
            // v1.9.28 Y-AMT full auto: upshift by throttle/RPM,
            // downshift to the appropriate gear for the speed
            // (braking, coasting or cruising), sequential via the
            // 0.22 s shift cooldown, blip via onShift. Manual taps
            // override for YAMT_OVERRIDE_S except safety shifts.
            boolean override = manualShiftTimer > 0;
            if (AutoShift.yamtUpshiftDue(gear, rpm, throttle, override)
                    && speed > 5f) {
                redlineTimer += dt;
                if (redlineTimer >= (rpm >= 10900f ? 0.5f : 0.12f))
                    doShift(true);
            } else redlineTimer = 0;
            if (AutoShift.yamtDownshiftDue(gear, speed, rpm, override)) {
                brakeShiftTimer += dt;
                if (brakeShiftTimer >= AutoShift.CONFIRM_S)
                    doShift(false);
            } else brakeShiftTimer = 0;
            lugTimer = 0;
        } else {
        // auto shift after 500ms sustained at redline
        if (rpm >= 10900f && gear < 6 && speed > 5f) {
            redlineTimer += dt;
            if (redlineTimer >= 0.5f) doShift(true);
        } else redlineTimer = 0;
        // v1.9.20 semi-auto braking downshift (Justin): braking with
        // speed falling steps down sequentially (blip via onShift,
        // 0.22 s shift cooldown between gears) to the gear that puts
        // revs back in the CP3 band for the corner. The old lug rule
        // needed throttle, so closed-throttle braking never
        // downshifted; it remains as the coasting/low-rev fallback.
        float decel = dt > 0 ? (prevSpeed - speed) / dt : 0f;
        prevSpeed = speed;
        if (!reversing && AutoShift.brakingDownshiftDue(gear, speed,
                brake, decel, manualShiftTimer > 0)) {
            brakeShiftTimer += dt;
            if (brakeShiftTimer >= AutoShift.CONFIRM_S) doShift(false);
        } else brakeShiftTimer = 0;
        if (rpm <= 3500f && gear > 1 && speed > 4f
                && (throttle > 0.15f || brake > 0.2f)) {
            lugTimer += dt;
            if (lugTimer >= 0.5f) doShift(false);
        } else lugTimer = 0;
        } // end semi-auto (non Y-AMT)

        // --- two-wheeler dynamics: torque curve, grip circles, weight
        // transfer, lean/counter-steer, suspension, wheel/chain spin ---
        surface.state = SurfaceGrip.stateFor(weather);
        float lineLat = racingLine != null
                ? racingLine.latAt(progress, track.cum)
                : SurfaceGrip.racingLineLat(smp[5], track.width);
        float mu = surface.muAt(lateral, lineLat, track.width * 0.5f,
                Math.abs(speed))
                * setup().gripFactor() * setup().suspensionGripFactor()
                * conditions.wearGripFactor() * progression.assistGrip();
        surface.update(dt, SurfaceGrip.onLineFactor(lateral, lineLat),
                Math.max(dyn.frontGripUse, dyn.rearGripUse),
                Math.abs(dyn.rearSlip) + Math.abs(dyn.frontSlip),
                Math.abs(speed));
        float bump = (float) Math.sin(progress * 0.11f) * 0.30f;
        if (Math.abs(lateral) > track.width * 0.5f
                && Math.abs(lateral) < track.width * 0.5f + 1.2f
                && Math.abs(smp[5]) > 0.004f) {
            bump = (float) Math.sin(progress * 2.6f); // kerb rumble
            if (Math.abs(speed) > 8f) hapticEvent = 3;
        }
        dyn.spVariant = variant == 1 && gen >= 3;
        dyn.handlingFactor = weatherHandlingFactor(weather);
        dyn.engineFactor = weatherEngineFactor(weather);
        dyn.brakeFactor = weatherBrakeFactor(weather);
        dyn.offTrack = offTrackPhysics(lateral, track.width);
        dyn.exhaustBoost = com.edrift.mt09gp.audio.EngineAudioModel.torqueBoost(exhaust);
        dyn.setupGrip = 1f; // compound/wear already in mu above
        dyn.setupBrake = setup().brakeFactor();
        dyn.setupDrive = setup().driveFactor();
        dyn.setupBiasShift = setup().frontBiasShift();
        dyn.setupDamping = setup().suspensionDampingScale();
        if (conditions.pitTimer > 0) { throttle = 0f; }
        float dynAccel = dyn.step(BikeSpec.forGen(specs, gen), leanInput,
                reversing ? 0f : throttle, reversing ? 0f : brake,
                speed, rpm, gear, smp[5], bump, mu,
                weather == Weather.RAIN, dt);
        lean = dyn.lean;
        steerVis = dyn.steerAngle;
        // Packaged FX state (v1.9.18): brake squeal, traction loss
        // and tyre surface for the audio poll (lock-free volatiles).
        audioBrake = reversing ? 0f : brake;
        float gripSat = Math.max(dyn.frontGripUse, dyn.rearGripUse);
        audioSlip = clamp(Math.max(gripSat - 0.82f, 0f) / 0.35f
                + Math.abs(dyn.frontSlip) * 1.6f, 0f, 1f);
        audioRearSlip = clamp(dyn.rearSlip / 0.30f, 0f, 1f);
        audioSurface = com.edrift.mt09gp.audio.FxAudioModel.surfaceAt(
                lateral, track.width * 0.5f, smp[5]);
        float drag = 0.0013f * speed * Math.abs(speed) + 0.10f;
        float gravity = -9.81f * smp[6];
        float accel = dynAccel - drag + gravity;
        if (reversing) accel = 0;
        else if (speed <= 0.1f && brake > 0.3f) accel = Math.min(accel, 0);
        // v1.9.8: off track, drive acceleration halves and braking
        // deceleration doubles (BikeDynamics). v1.9.39 adds the
        // surface drag below (grass/gravel/other, 60 km/h floor).
        float speedBefore = speed;
        speed += accel * dt;
        if (!reversing) {
            speed = applyOffTrackDrag(speedBefore, speed, dt,
                    audioSurface,
                    Math.abs(lateral) > track.width * 0.5f);
        }
        if (!reversing && speed < 0) speed = 0;
        if (speed > 70f) speed = 70f;

        // --- yaw from lean (bicycle model, direction Fold-validated) ---
        heading += dyn.yawRate(speed) * dt;
        // heading: forward vector = (sin(heading), -cos(heading)) in xz.
        // Swept movement in <=0.4 m substeps, recomputing the nearest
        // centreline sample and hard-clamping lateral at the wall each
        // substep: the old code clamped against the pre-move sample, so
        // along-track travel could carry the bike far from the circuit
        // while lateral still read small (track "disappearing", Justin
        // v1.9.1 screenshot), and crash tumble was not clamped at all.
        float fx = (float) Math.sin(heading), fz = -(float) Math.cos(heading);
        moveSwept(fx, fz, speed * dt, true);
        wheelSpin = dyn.rearSpin;

        // v1.9.23 dynamic conditions, ghost recording, sectors.
        Weather changed = conditions.update(dt, weather, weatherLocked,
                speed, throttle,
                Math.max(Math.abs(dyn.rearSlip), Math.abs(dyn.frontSlip)),
                setup().wearRate());
        if (changed != null) {
            weather = changed;
            surface.state = SurfaceGrip.stateFor(weather);
            racingLine = RacingLine.generate(track.cum, track.curvature,
                    track.length, track.width,
                    SurfaceGrip.baseMu(SurfaceGrip.stateFor(weather)));
        }
        float frac = ((progress % track.length) + track.length)
                % track.length / track.length;
        conditions.tryPit(frac, speed);
        float lapElapsed = raceTime - lapStart;
        if (progress > 0) {
            currentLap.record(dt, lapElapsed, px, py, pz, heading,
                    lean, speed, gear);
            ghostVisible = pbGhost.poseAt(lapElapsed, ghostPose);
            int sector = Math.min(2, (int) (frac * 3f));
            if (sector > currentSector) {
                sectorTimes[currentSector] = lapElapsed;
                if (pbGhost.sectors[currentSector] > 0)
                    sectorDelta = lapElapsed
                            - pbGhost.sectors[currentSector];
                currentSector = sector;
            }
        }
        // lap timing
        int curLap = (int) Math.floor(progress / track.length) + 1;
        if (curLap > lap && curLap <= lapsTotal + 1) {
            lastLap = raceTime - lapStart;
            sectorTimes[2] = lastLap;
            System.arraycopy(sectorTimes, 0, lastSectors, 0, 3);
            if (!currentLap.isEmpty()) {
                currentLap.lapTime = lastLap;
                System.arraycopy(sectorTimes, 0, currentLap.sectors, 0, 3);
                lastLapRecording = currentLap.copy();
                if (pbLapTime == 0 || lastLap < pbLapTime) {
                    pbLapTime = lastLap;
                    pbGhost = currentLap.copy();
                    newPersonalBest = true;
                    conditions.say("NEW PERSONAL BEST!");
                    if (featureListener != null)
                        featureListener.onPersonalBest(trackIdx, gen, pbGhost);
                }
            }
            if (bestLap == 0 || lastLap < bestLap) bestLap = lastLap;
            lapStart = raceTime;
            lap = Math.min(curLap, lapsTotal);
            progression.recordLap(track.length / 1000f);
            currentLap.clear();
            sectorTimes[0] = sectorTimes[1] = sectorTimes[2] = 0f;
            currentSector = 0;
        }
    }


    /** Move along (fx,fz) by dist metres in small substeps, hard
     *  clamping at the boundary wall after each. When evaluate is
     *  true the first wall contact applies WallCollision rules
     *  (deflect/crash); crash tumble passes false (clamp only). */
    private void moveSwept(float fx, float fz, float dist, boolean evaluate) {
        float limit = wallLimit();
        int steps = Math.max(1, (int) Math.ceil(Math.abs(dist) / 0.4f));
        float step = dist / steps;
        float[] seg = new float[9];
        for (int i = 0; i < steps; i++) {
            px += fx * step;
            pz += fz * step;
            track.nearestSegment(px, pz, nearIdx, seg);
            nearIdx = (int) seg[0];
            lateral = seg[7];
            debugDist = seg[8]; debugRoadY = seg[3]; debugS = seg[1];
            py = TerrainProfile.groundY(seg[3], lateral, track.width * 0.5f);
            if (Math.abs(lateral) <= limit) continue;
            int side = lateral > 0 ? 1 : -1;
            float rx = -seg[6], rz = seg[5];
            float excess = Math.abs(lateral) - limit;
            px -= rx * side * excess;
            pz -= rz * side * excess;
            lateral = side * limit;
            debugDist = limit;
            py = TerrainProfile.groundY(seg[3], lateral, track.width * 0.5f);
            float tangentHeading = (float) Math.atan2(seg[5], -seg[6]);
            if (!evaluate) continue; // crash tumble: clamp only
            if (ghostTimer > 0f || crashCooldown > 0f || speed <= 0f) {
                // Containment still turns the bike back along/inward:
                // ghost suppresses the penalty outcome, never steering
                // recovery, so the player cannot sit at the wall facing
                // away from the circuit.
                heading = WallCollision.wrap(2f * tangentHeading - heading
                        - side * (float) Math.toRadians(10f));
                return;
            }
            float impactSpeed = speed;
            WallCollision.Result hit = WallCollision.evaluate(
                    speed, heading, tangentHeading, side);
            if (hit.outcome == WallCollision.Outcome.CRASH) {
                crashTimer = WallCollision.CRASH_PENALTY_S;
                crashFlip = 0f;
                crashCooldown = 3f;
                penaltyMessage = "CRASH! +2s PENALTY";
                penaltyMessageTimer = 2.6f;
                hapticEvent = 2;
                if (audioListener != null) audioListener.onCrash(
                        com.edrift.mt09gp.audio.FxAudioModel
                                .crashSeverity(impactSpeed, true));
                return;
            } else if (hit.outcome != WallCollision.Outcome.NONE) {
                speed = hit.newSpeed;
                heading = hit.newHeading;
                lean *= 0.35f;
                crashCooldown = 0.45f;
                if (hit.outcome == WallCollision.Outcome.DEFLECT_FAST) {
                    penaltyMessage = "WALL! SPEED CUT";
                    penaltyMessageTimer = 1.4f;
                }
                hapticEvent = 2;
                hapticEvent = 2;
                if (audioListener != null) audioListener.onCrash(
                        com.edrift.mt09gp.audio.FxAudioModel
                                .crashSeverity(impactSpeed, false));
                return; // heading changed; next frame moves afresh
            } else {
                // At the wall but heading tangent/inward (curve pushed
                // lateral out): bias inward so we leave the wall.
                heading = WallCollision.wrap(heading
                        - side * (float) Math.toRadians(12f));
                return;
            }
        }
    }

    /** After crash penalty: centre of track at nearest spline point,
     *  facing track direction, brief ghost to avoid instant re-crash. */
    private void resetToCentre() { resetToCentre("RESET TO TRACK CENTRE"); }

    private void resetToCentre(String message) {
        float[] seg = new float[9];
        track.nearestSegment(px, pz, -1, seg); // full search: never lost
        nearIdx = (int) seg[0];
        px = seg[2]; py = seg[3]; pz = seg[4];
        heading = (float) Math.atan2(seg[5], -seg[6]);
        lateral = 0f;
        debugDist = 0f; debugRoadY = seg[3]; debugS = seg[1];
        offTrack = false;
        // Keep lap/progress continuous with the reset point.
        float base = progress - ((progress % track.length) + track.length) % track.length;
        float best = seg[1] + base, bd = Math.abs(best - progress);
        for (int k = -1; k <= 1; k++) {
            float c = seg[1] + base + k * track.length;
            if (Math.abs(c - progress) < bd) { bd = Math.abs(c - progress); best = c; }
        }
        progress = best;
        lean = 0f;
        speed = 8f;
        gear = 1;
        crashFlip = 0f;
        anomalyTimer = 0f; stuckTimer = 0f;
        ghostTimer = WallCollision.GHOST_S;
        penaltyMessage = message;
        penaltyMessageTimer = 1.6f;
    }

    private void updateRivals(float dt) {
        float[] smp = new float[7];
        for (Rival r : rivals) {
            if (r.finished) continue;
            track.sample(r.s + 55f, smp);
            float profile = racingLine != null
                    ? racingLine.speedAt(r.s + 30f, track.cum) : 55f;
            RivalPersonality pers = RivalPersonality.of(r.skill);
            boolean lastLap = lap >= lapsTotal;
            float target = Math.min(62f, Math.max(11f, profile)) * r.pace
                    * pers.paceMul
                    * (weather == Weather.RAIN ? pers.wetMul : 1f)
                    * RivalPersonality.packFactor(r.progress - progress,
                            lastLap, pers)
                    * (float) Math.sqrt(weatherHandlingFactor(weather));
            // Slipstream: close behind the player gains a little pace.
            float gap = r.progress - progress;
            if (gap < -4f && gap > -28f
                    && Math.abs(r.lateral - lateral) < 2.0f) target *= 1f + 0.025f * pers.slipMul;
            for (Rival o : rivals) {
                float og = o.progress - r.progress;
                if (o != r && og > 4f && og < 26f
                        && Math.abs(o.lateral - r.lateral) < 2.0f) {
                    target *= 1f + 0.02f * pers.slipMul; break;
                }
            }
            // Mistakes: occasionally brake late / run wide, more often
            // in the wet and on Easy; Hard riders are metronomic.
            r.mistakeTimer -= dt;
            if (r.mistakeTimer <= 0f) {
                float mistakeRate = difficulty == 0 ? 0.55f
                        : difficulty == 2 ? 0.14f : 0.30f;
                if (weather == Weather.RAIN) mistakeRate *= 1.8f;
                if (rng.nextFloat() < mistakeRate * pers.mistakeMul) {
                    r.mistakeLat = (rng.nextFloat() < 0.5f ? -1f : 1f)
                            * (2.2f + rng.nextFloat() * 2.4f);
                    target *= 0.90f; // late brake, runs wide, loses time
                } else {
                    r.mistakeLat = 0f;
                }
                r.mistakeTimer = 7f + rng.nextFloat() * 13f;
            }
            r.mistakeLat *= Math.max(0f, 1f - dt * 0.55f);
            // Rivals run the same v1.9.8 weather/off-track factors:
            // engine factor on acceleration, brake factor on
            // deceleration, off-track half/double if ever wide.
            boolean rOff = offTrackPhysics(r.lateral, track.width);
            float accel = r.speed < target
                    ? 7.5f * (1f - r.speed / 78f)
                            * weatherEngineFactor(weather)
                            * (rOff ? OFF_TRACK_ACCEL_FACTOR : 1f)
                    : -13f * pers.brakeMul * weatherBrakeFactor(weather)
                            * (rOff ? OFF_TRACK_BRAKE_FACTOR : 1f);
            r.speed += clamp(target - r.speed, accel * dt * (accel < 0 ? 1.6f : 1f), Math.abs(accel) * dt);
            if (r.speed < 0) r.speed = 0;
            r.s += r.speed * dt;
            r.progress = r.s;
            // Follow the generated racing line, deviating to overtake
            // (inside/outside), defend lightly, or run wide on a mistake.
            float lineLat = racingLine != null
                    ? racingLine.latAt(r.s + 42f, track.cum)
                    : clamp(smp[5] * 260f, -1f, 1f) * (track.width * 0.30f);
            float weave = (float) Math.sin(raceTime * 0.35f + r.phaseSeed) * 0.5f;
            float latTarget = lineLat + weave + r.mistakeLat;
            if (Math.abs(r.progress - progress) < 14f
                    && Math.abs(r.lateral - lateral) < 2.6f) {
                // Overtake/defend: pick the side with more room.
                float side = lateral >= 0 ? -1f : 1f;
                if ((difficulty == 2 || pers.defendMul > 1.4f)
                        && gap > 0 && gap < 10f) side = -side;
                latTarget = lateral + side * 2.6f
                        * Math.min(1.3f, pers.defendMul);
            }
            float aiLimit = WallCollision.wallLateral(track.width) - 3f;
            latTarget = clamp(latTarget, -aiLimit, aiLimit);
            latTarget = clamp(latTarget,
                    -track.width * 0.42f, track.width * 0.42f);
            float latRate = 2.2f * weatherHandlingFactor(weather);
            r.lateral += clamp(latTarget - r.lateral, -latRate * dt, latRate * dt);
            track.sample(r.s, smp);
            float rx = -smp[4], rz = smp[3];
            r.px = smp[0] + rx * r.lateral;
            r.pz = smp[2] + rz * r.lateral;
            r.py = smp[1];
            r.heading = (float) Math.atan2(smp[3], -smp[4]);
            float rCap = BikeDynamics.maxLean(r.speed, false)
                    * weatherHandlingFactor(weather);
            r.lean = clamp((float) Math.atan(r.speed * r.speed * smp[5] / 9.81f), -rCap, rCap);
            r.accel = clamp(target - r.speed, -13f, 8f);
            r.spin += r.speed * dt / BikeDynamics.WHEEL_RADIUS;
            r.forkTravel += (clamp(-r.accel * 0.011f, -0.035f, 0.105f) - r.forkTravel) * Math.min(1f, dt * 7f);
            r.rearTravel += (clamp(r.accel * 0.0095f, -0.045f, 0.085f) - r.rearTravel) * Math.min(1f, dt * 7f);
            r.pitch = (float) Math.atan2(r.forkTravel - r.rearTravel, 1.44f);
            if (r.progress >= lapsTotal * track.length) {
                r.finished = true; r.finishTime = raceTime;
            }
        }
    }

    private float gripBase() {
        // Rivals respect the same surface state (wet/damp slower).
        return weatherHandlingFactor(weather)
                * (0.92f + 0.08f * surface.rubberBuild);
    }

    private void updatePosition() {
        if (mode == MODE_TIME_TRIAL) { position = 1; return; }
        int pos = 1;
        for (Rival r : rivals) if (r.progress > progress) pos++;
        position = pos;
    }

    public float nearestRivalDistance() {
        float best = 999f;
        for (Rival r : rivals) {
            if (r == null) continue;
            float d = (float) Math.hypot(r.px - px, r.pz - pz);
            if (d < best) best = d;
        }
        return best;
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
