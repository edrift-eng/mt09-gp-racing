package com.edrift.mt09gp.audio;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Process;

/**
 * Fully synthesised audio for the MT-09 GP racing game. No audio assets and
 * no external dependencies: one low-latency streaming {@link AudioTrack}
 * (stereo PCM16 at the device-native sample rate) is fed by a single render
 * thread that mixes, per sample:
 *
 * <ul>
 *   <li>a CP3 crossplane-triple engine model (1.5 power strokes/rev over a
 *       720-degree cycle, per-cylinder pulse variation, exhaust pulse train
 *       through a resonant filter, firing-order harmonics, induction roar,
 *       mechanical whine, overrun burble/crackle, distinct deceleration
 *       pops/bangs on throttle lift-off (see {@link DecelPopModel}),
 *       quickshifter cut and a
 *       rev-limiter stutter above ~11,200 rpm),</li>
 *   <li>speed-scaled wind noise, rain hiss/patter, kerb rumble,</li>
 *   <li>a rival bike tone panned by bearing and attenuated/low-passed by
 *       distance, with a crude Doppler pitch shift from closing speed,</li>
 *   <li>an original Eurobeat soundtrack packaged as OGG audio files
 *       (v1.9.13: four tracks rendered offline, streamed by
 *       {@link MusicPlayer} with crossfade rotation; menu + in-race,
 *       ducked under the engine/pops; no music synthesis in game), and</li>
 *   <li>one-shot crash thud and splash sting.</li>
 * </ul>
 *
 * <p>All public methods are thread-safe, idempotent and never throw: if the
 * device cannot provide an AudioTrack every call becomes a silent no-op.
 * The render loop performs no allocation; every buffer, voice and delay
 * line is preallocated in the constructor. Audio focus is deliberately left
 * to the host activity.
 *
 * <p>{@code rivalBearing01} convention: 0.0 = hard left, 0.5 = straight
 * ahead (centre), 1.0 = hard right. A rival distance {@code <= 0} or
 * {@code > 90} metres is inaudible.
 */
public final class AudioEngine {

    // ------------------------------------------------------------------
    // Constants
    // ------------------------------------------------------------------

    private static final int SINE_SIZE = 4096;
    private static final float[] SINE = new float[SINE_SIZE];

    static {
        for (int i = 0; i < SINE_SIZE; i++) {
            SINE[i] = (float) Math.sin(2.0 * Math.PI * i / SINE_SIZE);
        }
    }

    private static final float LIMITER_RPM = 11200f;
    private static final float IDLE_RPM = 1150f;

    /** Per-cylinder exhaust pulse strengths over the 720-degree cycle. */
    private static final float[] CYLINDER_AMP = {1.00f, 0.92f, 1.06f};

    private static final float[] HARMONIC_BASE = {
            0f, 0.55f, 0.38f, 0.30f, 0.20f, 0.13f, 0.10f, 0.06f, 0.045f
    };
    private static final float[] CRASH_METAL_BASE = {317f, 523f, 891f, 1244f};
    private static final int[] STING_NOTES = {76, 83, 88, 92}; // E5 B5 E6 G#6
    private static final int[] STING_CHORD = {52, 59, 64, 68}; // E3 B3 E4 G#4

    // ------------------------------------------------------------------
    // Device / stream configuration (immutable after construction)
    // ------------------------------------------------------------------

    private final int sampleRate;
    private final int chunkFrames;
    private final MusicPlayer musicPlayer;
    // v1.9.15 packaged engine loops (offline-rendered OGG, decoded in
    // background); synth engine below is the fail-soft fallback.
    private final EngineLoopBank loopBank;
    private volatile float musicVolume =
            MusicModel.gainForPercent(MusicModel.DEFAULT_MUSIC_VOLUME);
    private volatile float engineVolume = 1f;

    // Per-sample decay multipliers / smoothing coefficients.
    private final float decayPop;
    private final float decayDecelPop;
    private final float decayDecelPopAkra;
    private final float decayDecelPopYoshi;
    private final float decayKick;
    private final float decaySnare;
    private final float decayHatClosed;
    private final float decayHatOpen;
    private final float decayCrashCymbal;
    private final float decayBass;
    private final float decayChord;
    private final float decayArp;
    private final float decayLeadRelease;
    private final float decayStingLead;
    private final float decayStingChord;
    private final float decayCrashNoise;
    private final float decayCrashThump;
    private final float decayCrashMetal;
    private final float decayDroplet;
    private final float coeffAttackFast;  // ~3 ms
    private final float coeffAttackMed;   // ~12 ms
    private final float coeffGate;        // ~2 ms limiter/shift gate

    // ------------------------------------------------------------------
    // Shared state: written by API threads, read by the render thread
    // ------------------------------------------------------------------

    private final Object lock = new Object();
    private volatile boolean released;
    private volatile boolean audioFailed;
    private volatile boolean musicOn;
    private volatile boolean engineOn;
    private volatile boolean kerbOn;
    private volatile boolean tailActive;   // a fade/one-shot is still audible
    private volatile boolean trackPlaying;

    private volatile float paramRpm = IDLE_RPM;
    private volatile float paramThrottle;
    private volatile int paramGear = 1;
    private volatile float paramSpeedKmh;
    private volatile boolean paramRaining;
    private volatile float paramRivalDistanceM = 999f;
    private volatile float paramRivalBearing01 = 0.5f;

    // One-shot triggers: API bumps the sequence, render thread notices.
    private volatile int engineStartSeq;
    private volatile int shiftSeq;
    private volatile boolean shiftUp = true;
    private volatile int crashSeq;
    private volatile int crashSeverity = 1;
    // v1.9.18 packaged FX state (brake/traction/tyre surface).
    private volatile float paramBrake;
    private volatile float paramSlip;
    private volatile float paramRearSlip;
    private volatile int paramSurface;
    private volatile int stingSeq;
    private volatile int previewSeq;

    private AudioTrack track;   // guarded by lock, except render-thread writes
    private Thread thread;      // guarded by lock

    // ------------------------------------------------------------------
    // Render-thread-only state (no synchronisation needed)
    // ------------------------------------------------------------------

    private int rngState = 0x2545F491;

    private int seenEngineStartSeq;
    private int seenShiftSeq;
    private int seenCrashSeq;
    private int seenStingSeq;
    private int seenPreviewSeq;
    private int previewRemaining;
    private int previewTotal;
    private float previewPhase;
    private float previewLp;

    // Smoothed game parameters.
    private float rpmS = IDLE_RPM;
    private float prevRpmS = IDLE_RPM;
    private float rpmDerivS;
    private float throttleS;
    private float speedS;
    private float rivalDistS = 999f;
    private float prevRivalDistS = 999f;
    private float rivalClosingS;        // m/s, positive = approaching
    private float bearingS = 0.5f;
    private float overrunS;
    private float stopPitchS = 1f;

    /** Engine-off fade time constant (s), v1.9.39 quick fade. */
    static final float ENGINE_FADE_TAU_S = 0.12f;

    // Mix gains (block start values; ends are computed per block).
    private float engineGain;
    private float engineLevelS = 0.4f;
    private float windGain;
    private float rainGain;
    private float kerbGain;
    private float rivalGain;
    private float rivalPanL = 0.7071f;
    private float rivalPanR = 0.7071f;
    private float duckGain = 1f;

    // Engine voices.
    private float crankPhase;           // 0..1 per revolution
    private float cyclePhase;           // 0..2 revolutions (720 degrees)
    private float firePhase;            // 0..1 per power stroke
    private float whinePhase;
    private float pulseEnv;
    private float engineDcState;
    private float popEnv;
    private float popHpState;
    // Decel pops on lift-off: irregular bangs over the overrun burble.
    private final DecelPopModel decelPops = new DecelPopModel();
    private volatile int paramGeneration = 1;
    private float decelPopEnv;
    private float decelPopHpState;
    private float decelThumpPhase;
    private float decelThumpFreq = 90f;
    // v1.9.9 violent aftermarket pops: burst echo scheduling,
    // transient age, and sidechain duck of the engine note.
    private float decelEchoIn = -1f;   // seconds until burst echo
    private float decelEchoEnv;        // echo envelope target
    private int decelBangAge;          // samples since bang start
    private float decelDuck;           // 0..~0.5 engine-note duck
    private final float decayDecelDuck;
    // v1.9.7 decel-pop voicing for the selected exhaust (see
    // EngineAudioModel.decelPopVoicing): aftermarket pops louder,
    // deeper, longer, less tinny; stock unchanged. v1.9.9 makes the
    // aftermarket bangs violent (see EngineAudioModel).
    private volatile float[] decelPopVoice =
            EngineAudioModel.decelPopVoicing(EngineAudioModel.EXHAUST_STOCK);
    private final float[] harmonicAmp = new float[9];
    // Exhaust resonant filter (Chamberlin state-variable, low-pass out).
    private float exhLow;
    private float exhBand;
    // Induction roar band-pass.
    private float indLow;
    private float indBand;
    // Quickshifter / limiter gates.
    private float shiftGain = 1f;
    private float blipEnv = 0f; // downshift auto-blip flare
    private int shiftRemaining;
    private boolean shiftIsUp = true;
    private float limiterGain = 1f;
    private int limiterCounter;
    private boolean limiterGateOn = true;
    // Starter motor.
    private int starterRemaining;
    private int starterTotal;
    private float starterPhase;

    // Wind / rain / kerb.
    private float windLpL;
    private float windLpR;
    private float windLfoPhase;
    private float rainLp;
    private float dropletEnv;
    private float dropletPanL = 0.5f;
    private float dropletPanR = 0.5f;
    private float dropletHpState;
    private float kerbPhase;
    private float kerbLp;

    // Rival bike.
    private float rivalFirePhase;
    private float rivalLp;

    // Crash one-shot.
    private int crashRemaining;
    private float crashThumpPhase;
    private float crashThumpFreq;
    private float crashThumpEnv;
    private float crashNoiseEnv;
    private float crashNoiseLp;
    private float crashMetalEnv;
    private final float[] crashMetalPhase = new float[4];
    private final float[] crashMetalFreq = new float[4];

    // Splash sting one-shot.
    private int stingPos;
    private int stingStep;
    private boolean stingActive;
    private float stingLeadPhase;
    private float stingLeadFreq;
    private float stingLeadEnv;
    private final float[] stingChordPhase = new float[4];
    private final float[] stingChordFreq = new float[4];
    private float stingChordEnv;
    private float stingKickPhase;
    private float stingKickFreq;
    private float stingKickEnv;
    private float stingWhooshLp;

    // v1.9.13: packaged soundtrack files via MusicPlayer (hardware
    // decode). The render thread only publishes a duck factor.
    private volatile float musicDuck = 1f;
    private final float[] layerWBuf = new float[6];
    private final float[] packagedWBuf = new float[15];
    private double loopPhaseCycles;   // absolute 720-degree cycles
    private float loopOutL;
    private float loopOutR;
    // One-shot packaged voices (pops/blip/starter), render-thread only.
    private final float[][] voiceData = new float[6][];
    private final float[] voicePos = new float[6];
    private final float[] voiceGain = new float[6];
    private int popVariant;
    private final float[] loadBlendBuf = new float[3];
    // Packaged FX loops (brake/slide/spin/tyre surfaces), render
    // thread only: position + smoothed gain per loop.
    private final float[] fxPos = new float[FxAudioModel.LOOP_COUNT];
    private final float[] fxGain = new float[FxAudioModel.LOOP_COUNT];
    private final float[] fxTargetBuf = new float[FxAudioModel.LOOP_COUNT];
    private final float[] fxGainEndBuf = new float[FxAudioModel.LOOP_COUNT];
    private float crashDuckRemaining;

    // ------------------------------------------------------------------
    // Construction
    // ------------------------------------------------------------------

    public AudioEngine(Context ctx) {
        int sr = 44100;
        int nativeFrames = 512;
        try {
            if (ctx != null) {
                Context app = ctx.getApplicationContext();
                if (app == null) {
                    app = ctx;
                }
                AudioManager am =
                        (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    String s = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);
                    if (s != null) {
                        sr = Integer.parseInt(s);
                    }
                    String f = am.getProperty(
                            AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER);
                    if (f != null) {
                        nativeFrames = Integer.parseInt(f);
                    }
                }
            }
        } catch (Throwable ignored) {
            // Fall through with defaults; audio must never crash the game.
            sr = 44100;
            nativeFrames = 512;
        }
        if (sr < 8000 || sr > 96000) {
            sr = 44100;
        }
        sampleRate = sr;
        chunkFrames = clampInt(nativeFrames, 256, 512);
        musicPlayer = new MusicPlayer(ctx);
        loopBank = new EngineLoopBank(ctx);

        decayPop = decayFor(0.035f);
        decayDecelPop = decayFor(EngineAudioModel.decelPopVoicing(
                EngineAudioModel.EXHAUST_STOCK)[6]);
        decayDecelPopAkra = decayFor(EngineAudioModel.decelPopVoicing(
                EngineAudioModel.EXHAUST_AKRAPOVIC)[6]);
        decayDecelPopYoshi = decayFor(EngineAudioModel.decelPopVoicing(
                EngineAudioModel.EXHAUST_YOSHIMURA)[6]);
        decayDecelDuck = decayFor(0.120f);
        decayKick = decayFor(0.110f);
        decaySnare = decayFor(0.090f);
        decayHatClosed = decayFor(0.030f);
        decayHatOpen = decayFor(0.180f);
        decayCrashCymbal = decayFor(0.700f);
        decayBass = decayFor(0.180f);
        decayChord = decayFor(0.140f);
        decayArp = decayFor(0.110f);
        decayLeadRelease = decayFor(0.090f);
        decayStingLead = decayFor(0.220f);
        decayStingChord = decayFor(1.100f);
        decayCrashNoise = decayFor(0.280f);
        decayCrashThump = decayFor(0.320f);
        decayCrashMetal = decayFor(0.450f);
        decayDroplet = decayFor(0.018f);
        coeffAttackFast = coeffFor(0.003f);
        coeffAttackMed = coeffFor(0.012f);
        coeffGate = coeffFor(0.002f);

    }

    private float decayFor(float tauSeconds) {
        return (float) Math.exp(-1.0 / (sampleRate * tauSeconds));
    }

    private float coeffFor(float tauSeconds) {
        return (float) (1.0 - Math.exp(-1.0 / (sampleRate * tauSeconds)));
    }

    // ------------------------------------------------------------------
    // Public API
    // ------------------------------------------------------------------

    /** Music volume gain 0..1 (menu MUSIC VOL; separate from engine). */
    public void setMusicVolume(float gain01) {
        musicVolume = clamp(sane(gain01, 0f), 0f, 1f);
        refreshMusicVolume();
    }

    /** Recompute packaged-music gain: volume x engine/duck factors. */
    public void refreshMusicVolume() {
        float factor = engineOn ? 0.42f : 0.85f;
        musicPlayer.setTargetGain(musicVolume * factor * musicDuck);
    }

    /** Engine-bus volume gain 0..1 (menu ENGINE VOL). */
    public void setEngineVolume(float gain01) {
        engineVolume = clamp(sane(gain01, 1f), 0f, 1f);
    }

    /** Current soundtrack track index (for now-playing UI). */
    public int currentMusicTrack() { return musicPlayer.currentTrack(); }
    public void setInstrumental(boolean v) { musicPlayer.instrumental = v; }
    public boolean isInstrumental() { return musicPlayer.instrumental; }

    /** Packaged playback needs no CPU guard; kept for UI compatibility. */
    public boolean isMusicGuardTripped() { return false; }

    /** Starts the packaged Eurobeat soundtrack. Idempotent. */
    public void startMusic() {
        synchronized (lock) {
            if (released || musicOn) return;
            musicOn = true;
        }
        refreshMusicVolume();
        musicPlayer.start();
    }

    /** Back-compat alias. */
    public void startMenuMusic() { startMusic(); }

    /** Fades the music out and pauses it. Idempotent. */
    public void stopMusic() {
        synchronized (lock) { musicOn = false; }
        musicPlayer.stop();
    }

    /** Back-compat alias. */
    public void stopMenuMusic() { stopMusic(); }

    /** Starts the engine (starter whir, then idle/load following update()). */
    public void startEngine() {
        synchronized (lock) {
            if (released || engineOn) {
                return;
            }
            engineOn = true;
            engineStartSeq++;
            ensureRunningLocked();
            lock.notifyAll();
        }
    }

    /** Fades the engine out with a slight pitch droop. Idempotent. */
    public void stopEngine() {
        synchronized (lock) {
            engineOn = false;
        }
    }

    /**
     * Feeds the latest game state. Cheap and allocation-free; call it every
     * frame (or whenever values change). Values are clamped and NaN-safe.
     *
     * @param rpm                  engine speed, roughly 0..12000
     * @param throttle01           0 = closed, 1 = wide open
     * @param gear                 current gear (0/negative = neutral)
     * @param speedKmh             road speed
     * @param raining              whether rain noise should fade in
     * @param nearestRivalDistanceM metres to nearest rival; {@code <= 0}
     *                             or {@code > 90} means inaudible
     * @param rivalBearing01       0 = left, 0.5 = ahead, 1 = right
     */
    // Per-generation exhaust voicing for our own CP3 synthesis model,
    // informed by publicly available stock MT-09 clips/reviews (reference
    // listening only; no sampled audio): Gen1 raw/loud low silencer,
    // Gen2 slightly muted, Gen3 deeper underbody dual-outlet, Gen4
    // refined with stronger induction roar (tank acoustic grilles).
    private volatile float genLevelMul = 1f, genInductionMul = 1f,
            genCrackleMul = 1f;
    // Stock vs aftermarket exhaust setting (EngineAudioModel voicing).
    private volatile int exhaust = EngineAudioModel.EXHAUST_STOCK;
    private volatile float exhLevelMul = 0.82f, exhCrackleMul = 0.45f,
            exhInductionMul = 0.90f, exhBrightMul = 0.80f,
            exhBassMul = 0.70f, exhRaspMul = 0.30f;

    public void setExhaust(int exhaustSel) {
        int sel = EngineAudioModel.clampExhaust(exhaustSel);
        if (sel == exhaust && decelPopVoice != null) return; // no allocs
        exhaust = sel;
        float[] v = EngineAudioModel.exhaustVoicing(exhaust);
        exhLevelMul = v[0]; exhCrackleMul = v[1];
        exhInductionMul = v[2]; exhBrightMul = v[3];
        exhBassMul = v[4]; exhRaspMul = v[5];
        decelPopVoice = EngineAudioModel.decelPopVoicing(exhaust);
    }

    public void setGeneration(int gen) {
        paramGeneration = gen < 1 ? 1 : (gen > 4 ? 4 : gen);
        switch (gen) {
            case 1: genLevelMul = 1.08f; genInductionMul = 0.85f; genCrackleMul = 1.25f; break;
            case 2: genLevelMul = 1.00f; genInductionMul = 0.90f; genCrackleMul = 1.05f; break;
            case 3: genLevelMul = 0.96f; genInductionMul = 1.05f; genCrackleMul = 0.90f; break;
            default: genLevelMul = 0.94f; genInductionMul = 1.25f; genCrackleMul = 0.80f; break;
        }
    }

    public void update(float rpm, float throttle01, int gear, float speedKmh,
                       boolean raining, float nearestRivalDistanceM,
                       float rivalBearing01) {
        paramRpm = clamp(sane(rpm, IDLE_RPM), 0f, 16000f);
        paramThrottle = clamp(sane(throttle01, 0f), 0f, 1f);
        paramGear = clampInt(gear, -1, 8);
        paramSpeedKmh = clamp(sane(speedKmh, 0f), 0f, 400f);
        paramRaining = raining;
        float d = sane(nearestRivalDistanceM, 999f);
        paramRivalDistanceM = (d <= 0f) ? 999f : Math.min(d, 999f);
        paramRivalBearing01 = clamp(sane(rivalBearing01, 0.5f), 0f, 1f);
    }

    /**
     * Quickshifter ignition cut. Up-shift: ~65 ms near-silence then a pop as
     * power returns. Down-shift: shorter, shallower dip (auto-blip feel).
     * No-op while the engine is off.
     */
    public void shiftCut(boolean up) {
        synchronized (lock) {
            if (released || !engineOn) {
                return;
            }
            shiftUp = up;
            shiftSeq++;
            tailActive = true;
            ensureRunningLocked();
            lock.notifyAll();
        }
    }

    /**
     * Packaged FX state (v1.9.18): brake pressure, combined slip,
     * rear slip (all 0..1) and surface code (FxAudioModel).
     * Cheap, allocation-free, call with update().
     */
    public void updateFx(float brake01, float slip01, float rearSlip01,
                         int surface) {
        paramBrake = clamp(sane(brake01, 0f), 0f, 1f);
        paramSlip = clamp(sane(slip01, 0f), 0f, 1f);
        paramRearSlip = clamp(sane(rearSlip01, 0f), 0f, 1f);
        paramSurface = Math.max(0, Math.min(2, surface));
    }

    /** One-shot crash at severity 0 light / 1 medium / 2 heavy:
     *  packaged asset when decoded, synth thump as fallback. */
    public void crashThud(int severity) {
        synchronized (lock) {
            if (released) {
                return;
            }
            crashSeverity = Math.max(0, Math.min(2, severity));
            crashSeq++;
            tailActive = true;
            ensureRunningLocked();
            lock.notifyAll();
        }
    }

    public void crashThud() { crashThud(1); }

    /** Kerb/strip rumble while {@code on} (audible with the engine running). */
    public void kerbRumble(boolean on) {
        synchronized (lock) {
            if (released) {
                return;
            }
            kerbOn = on;
            if (on) {
                ensureRunningLocked();
                lock.notifyAll();
            }
        }
    }

    /**
     * Short original splash sting (~1.9 s): rising E-major arpeggio over a
     * whoosh and kick, resolving into a power chord. Works standalone.
     */
    public void splashSting() {
        synchronized (lock) {
            if (released) {
                return;
            }
            stingSeq++;
            tailActive = true;
            ensureRunningLocked();
            lock.notifyAll();
        }
    }

    /** Short CP3 rev blip previewing the selected exhaust voicing. */
    public void exhaustPreview() {
        synchronized (lock) {
            if (released) return;
            previewSeq++;
            tailActive = true;
            ensureRunningLocked();
            lock.notifyAll();
        }
    }

    /**
     * Terminal shutdown: stops the render thread and releases the
     * AudioTrack. Idempotent; every other method is a no-op afterwards.
     */
    public void release() {
        Thread t;
        AudioTrack at;
        synchronized (lock) {
            if (released) {
                return;
            }
            released = true;
            musicOn = false;
            musicPlayer.release();
            loopBank.release();
            engineOn = false;
            kerbOn = false;
            t = thread;
            at = track;
            thread = null;
            track = null;
            lock.notifyAll();
        }
        if (at != null) {
            try {
                at.pause();
                at.flush();
                at.stop();
            } catch (Throwable ignored) {
                // Already stopped/released by the device; nothing to do.
            }
        }
        if (t != null && t != Thread.currentThread()) {
            t.interrupt();
            try {
                t.join(700);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (at != null) {
            try {
                at.release();
            } catch (Throwable ignored) {
                // Nothing sensible left to do.
            }
        }
    }

    // ------------------------------------------------------------------
    // Stream / thread lifecycle
    // ------------------------------------------------------------------

    /** Caller must hold {@link #lock}. */
    private void ensureRunningLocked() {
        if (released || audioFailed) {
            return;
        }
        try {
            if (track == null) {
                track = createTrack();
                if (track == null) {
                    audioFailed = true;
                    return;
                }
            }
            if (thread == null || !thread.isAlive()) {
                Thread t = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        renderLoop();
                    }
                }, "mt09-audio");
                t.setDaemon(true);
                thread = t;
                t.start();
            }
        } catch (Throwable ignored) {
            audioFailed = true;
        }
    }

    private AudioTrack createTrack() {
        try {
            int minBuf = AudioTrack.getMinBufferSize(sampleRate,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minBuf <= 0) {
                return null;
            }
            // ~4 chunks of headroom: low latency without underrun risk.
            int bufferBytes = Math.max(minBuf, chunkFrames * 2 * 2 * 4);
            AudioTrack at;
            if (Build.VERSION.SDK_INT >= 23) {
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build();
                AudioFormat format = new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build();
                AudioTrack.Builder builder = new AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setBufferSizeInBytes(bufferBytes)
                        .setTransferMode(AudioTrack.MODE_STREAM);
                if (Build.VERSION.SDK_INT >= 26) {
                    builder.setPerformanceMode(
                            AudioTrack.PERFORMANCE_MODE_LOW_LATENCY);
                }
                at = builder.build();
            } else {
                at = new AudioTrack(AudioManager.STREAM_MUSIC, sampleRate,
                        AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT, bufferBytes,
                        AudioTrack.MODE_STREAM);
            }
            if (at.getState() != AudioTrack.STATE_INITIALIZED) {
                try {
                    at.release();
                } catch (Throwable ignored) {
                    // Ignore: we are already on the failure path.
                }
                return null;
            }
            return at;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean isAudibleLocked() {
        return engineOn || tailActive;
    }

    private void renderLoop() {
        try {
            // v1.9.12: AUDIO, not URGENT_AUDIO -- urgent priority let the
            // synth starve UI/GL threads on little cores (ANR report).
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        } catch (Throwable ignored) {
            // Priority is a hint only.
        }
        short[] buffer = new short[chunkFrames * 2];
        try {
            while (true) {
                AudioTrack at;
                synchronized (lock) {
                    while (!released && !isAudibleLocked()) {
                        if (track != null && trackPlaying) {
                            try {
                                track.pause();
                                track.flush();
                            } catch (Throwable ignored) {
                                // Keep waiting; release() will clean up.
                            }
                            trackPlaying = false;
                        }
                        lock.wait();
                    }
                    if (released) {
                        return;
                    }
                    at = track;
                    if (at == null) {
                        return;
                    }
                    if (!trackPlaying) {
                        at.play();
                        trackPlaying = true;
                    }
                }
                renderBlock(buffer);
                int offset = 0;
                while (offset < buffer.length && !released) {
                    int written = at.write(buffer, offset, buffer.length - offset);
                    if (written <= 0) {
                        // Device error (route change, release race, ...).
                        // Fail silent rather than crash or spin.
                        audioFailed = true;
                        return;
                    }
                    offset += written;
                }
            }
        } catch (InterruptedException e) {
            // release() interrupted us while idle.
        } catch (Throwable ignored) {
            // Never take the game down because of audio.
            audioFailed = true;
        }
    }

    // ------------------------------------------------------------------
    // Rendering: block preparation
    // ------------------------------------------------------------------

    private void renderBlock(short[] out) {
        handleTriggers();

        float dt = chunkFrames / (float) sampleRate;
        boolean eng = engineOn;
        boolean mus = musicOn; // rain hiss follows music too

        // --- Smooth game parameters (per block) ---
        float rpmTarget = Math.max(paramRpm, eng ? IDLE_RPM : 0f);
        rpmS += (rpmTarget - rpmS) * blockAlpha(dt, 0.045f);
        float deriv = (rpmS - prevRpmS) / dt;
        prevRpmS = rpmS;
        rpmDerivS += (deriv - rpmDerivS) * blockAlpha(dt, 0.120f);
        throttleS += (paramThrottle - throttleS) * blockAlpha(dt, 0.030f);
        speedS += (paramSpeedKmh - speedS) * blockAlpha(dt, 0.150f);
        bearingS += (paramRivalBearing01 - bearingS) * blockAlpha(dt, 0.080f);
        float distTarget = paramRivalDistanceM;
        if (distTarget > 200f) {
            rivalDistS = distTarget;
            prevRivalDistS = distTarget;
        } else if (rivalDistS > 200f) {
            // Rival just appeared: snap in instead of sweeping from "far".
            rivalDistS = distTarget;
            prevRivalDistS = distTarget;
            rivalClosingS = 0f;
        } else {
            rivalDistS += (distTarget - rivalDistS) * blockAlpha(dt, 0.100f);
        }
        float closing = (prevRivalDistS - rivalDistS) / dt;
        prevRivalDistS = rivalDistS;
        if (closing > 60f) {
            closing = 60f;
        } else if (closing < -60f) {
            closing = -60f;
        }
        rivalClosingS += (closing - rivalClosingS) * blockAlpha(dt, 0.200f);

        stopPitchS += ((eng ? 1f : 0.55f) - stopPitchS) * blockAlpha(dt, 0.180f);
        float effRpm = Math.max(rpmS * stopPitchS, eng ? 700f : 0f);

        // Overrun (closed throttle, revs falling): burble/crackle amount.
        float overrunTarget = 0f;
        if (eng && throttleS < 0.12f && rpmS > 3000f) {
            overrunTarget = clamp((0.12f - throttleS) / 0.12f, 0f, 1f)
                    * clamp((rpmS - 3000f) / 2500f, 0f, 1f)
                    * (rpmDerivS < -100f ? 1f : 0.55f);
        }
        overrunS += (overrunTarget - overrunS) * blockAlpha(dt, 0.120f);

        // Decel pops: distinct bangs when the rider lifts off at rpm.
        // The model only fires on the lift-off transition/train, never at
        // steady throttle or idle; quickshifter/limiter pops are separate.
        if (eng) {
            float popIntensity = decelPops.update(dt, paramThrottle, rpmS,
                    paramGeneration);
            if (popIntensity > 0f) {
                float[] pv = decelPopVoice;
                if (!startPopVoice(popIntensity)) {
                    decelPopEnv = Math.max(decelPopEnv,
                            popIntensity * pv[0]);
                }
                decelThumpFreq = EngineAudioModel.decelPopThumpHz(
                        exhaust, rpmS, next01());
                decelThumpPhase = 0f;
                decelBangAge = 0;
                decelDuck = Math.max(decelDuck, pv[9]);
                // v1.9.9 burst variation: aftermarket pops sometimes
                // double up with a slightly weaker, deeper echo bang
                // 45-95 ms later. Stock burstChance is 0.
                if (pv[7] > 0f && next01() < pv[7]) {
                    decelEchoIn = 0.045f + 0.05f * next01();
                    decelEchoEnv = popIntensity * pv[0]
                            * (0.50f + 0.35f * next01());
                }
            }
            if (decelEchoIn > 0f) {
                decelEchoIn -= dt;
                if (decelEchoIn <= 0f) {
                    float[] pv = decelPopVoice;
                    if (!startPopVoice(decelEchoEnv
                            / Math.max(0.01f, pv[0]))) {
                        decelPopEnv = Math.max(decelPopEnv, decelEchoEnv);
                    }
                    decelThumpFreq *= 0.92f; // echo bangs deeper
                    decelThumpPhase = 0f;
                    decelBangAge = 0;
                    decelDuck = Math.max(decelDuck, pv[9]);
                    decelEchoIn = -1f;
                }
            }
        } else {
            decelPops.reset();
            decelPopEnv = 0f;
            decelEchoIn = -1f;
            decelDuck = 0f;
        }

        // --- Mix gain targets, interpolated across the block ---
        // v1.9.39: engine-off fade tau 0.12 s (was 0.18) so the
        // note dies quickly after finish/quit, no stuck loop.
        float engineGainEnd = engineGain
                + ((eng ? engineVolume : 0f) - engineGain)
                * blockAlpha(dt, eng ? 0.25f : ENGINE_FADE_TAU_S);

        float rpmFactor = clamp((effRpm - IDLE_RPM) / 9000f, 0f, 1f);
        float levelTarget = (0.34f + 0.42f * throttleS + 0.18f * rpmFactor)
                * (1f - 0.35f * overrunS) * genLevelMul * exhLevelMul
                * AudioMixModel.SYNTH_ENGINE_MUL;
        float engineLevelEnd = engineLevelS
                + (levelTarget - engineLevelS) * blockAlpha(dt, 0.060f);

        float windTarget = 0f;
        if (eng) {
            windTarget = AudioMixModel.windGain(speedS) * engineVolume;
        }
        float windGainEnd = windGain
                + (windTarget - windGain) * blockAlpha(dt, 0.250f);

        float rainTarget = (paramRaining && (eng || mus))
                ? AudioMixModel.RAIN_GAIN * engineVolume : 0f;
        float rainGainEnd = rainGain
                + (rainTarget - rainGain) * blockAlpha(dt, 0.800f);

        float kerbTarget = (kerbOn && eng)
                ? (AudioMixModel.KERB_BASE + AudioMixModel.KERB_SPEED
                        * clamp(speedS / 120f, 0f, 1f))
                        * engineVolume : 0f;
        float kerbGainEnd = kerbGain
                + (kerbTarget - kerbGain) * blockAlpha(dt, 0.040f);

        float rivalTarget = 0f;
        if (eng && rivalDistS <= 90f) {
            double d = rivalDistS / 7.0;
            rivalTarget = (float) Math.min(0.50, 0.70 / (1.0 + Math.pow(d, 1.3)))
                    * engineVolume;
        }
        float rivalGainEnd = rivalGain
                + (rivalTarget - rivalGain) * blockAlpha(dt, 0.070f);
        double panAngle = bearingS * Math.PI * 0.5;
        float panLEnd = (float) Math.cos(panAngle);
        float panREnd = (float) Math.sin(panAngle);

        if (crashDuckRemaining > 0f) crashDuckRemaining -= dt;
        float duckTarget = (crashRemaining > 0
                || crashDuckRemaining > 0f) ? 0.55f : 1f;
        float duckEnd = duckGain
                + (duckTarget - duckGain) * blockAlpha(dt, 0.080f);

        // --- Engine coefficients for this block ---
        float crankInc = effRpm / 60f / sampleRate;
        float fireInc = crankInc * 1.5f;
        float whineOrder = (paramGear > 0) ? 10f + 0.7f * paramGear : 9f;
        float whineInc = crankInc * whineOrder;
        float[] loadBlend = EngineAudioModel.loadBlendInto(throttleS, effRpm, loadBlendBuf);
        float whineAmp = eng ? (0.012f + 0.020f * rpmFactor)
                * loadBlend[2] : 0f;

        // RPM-layered loops: layer weights crossfade by rev band and
        // set harmonic brightness; load blend drives induction/exhaust/
        // whine balance. Weights sum to 1, continuous (no clicks).
        float[] layerW = EngineAudioModel.layerWeightsInto(effRpm, layerWBuf);
        float layerBright = 0f;
        for (int li = 0; li < layerW.length; li++)
            layerBright += layerW[li] * EngineAudioModel.layerBrightness(li);
        float brightness = clamp((0.35f + 0.65f * throttleS)
                * layerBright * exhBrightMul
                * (0.80f + 0.25f * exhRaspMul), 0.05f, 1.6f);
        float bPow = 1f;
        for (int k = 1; k <= 8; k++) {
            harmonicAmp[k] = HARMONIC_BASE[k] * bPow;
            bPow *= brightness;
        }
        float subAmp = 0.20f * (1f - 0.55f * rpmFactor) * exhBassMul;
        float order1Amp = 0.16f + 0.10f * throttleS;
        float inductionAmp = genInductionMul * exhInductionMul
                * loadBlend[0] * 0.22f * (0.35f + 0.65f * rpmFactor);

        float pulseTau = clamp(0.020f - 0.0012f * effRpm / 1000f, 0.006f, 0.020f);
        float pulseDecay = (float) Math.exp(-1.0 / (sampleRate * pulseTau));
        float exhF = svfF((450f + 1600f * throttleS + 0.14f * effRpm)
                * (1.15f - 0.25f * exhBassMul)); // deeper = lower cutoff
        float indF = svfF(650f + 900f * throttleS + 0.08f * effRpm);
        boolean limiterActive = eng && rpmS > LIMITER_RPM;
        int limiterPeriod = Math.max(64, sampleRate / 15);
        float crackleProb = overrunS * genCrackleMul * exhCrackleMul * (6f + effRpm / 500f) / sampleRate;

        // --- Noise-source coefficients ---
        float windCoeff = onePoleCoeff(280f + 4.5f * speedS);
        float rainCoeff = onePoleCoeff(1400f);
        float kerbFreq = clamp(speedS / 3.6f / 0.35f, 18f, 85f);
        float kerbInc = kerbFreq / sampleRate;
        float kerbCoeff = onePoleCoeff(220f);

        // --- Rival coefficients ---
        float rivalEstRpm = clamp(Math.max(rpmS * 0.95f, 2500f + speedS * 28f),
                1800f, 11500f);
        float doppler = clamp(1f + rivalClosingS * 0.004f, 0.90f, 1.12f);
        float rivalFireInc = rivalEstRpm * doppler / 60f * 1.5f / sampleRate;
        float rivalCoeff = onePoleCoeff(500f + 3800f / (1f + rivalDistS * 0.08f));

        
        // Packaged FX loop gain targets (v1.9.18): brake squeal,
        // traction loss, tyre surface. E VOL scales all of them.
        float[] fxTarget = fxTargetBuf;
        java.util.Arrays.fill(fxTarget, 0f);
        if (eng) {
            fxTarget[FxAudioModel.LOOP_BRAKE] = FxAudioModel.brakeGain(
                    paramBrake, speedS, paramSurface);
            fxTarget[FxAudioModel.LOOP_SLIDE] = FxAudioModel.slideGain(
                    paramSlip, speedS, paramSurface);
            fxTarget[FxAudioModel.LOOP_SPIN] = FxAudioModel.spinGain(
                    paramRearSlip, throttleS, paramSurface);
            for (int sIdx = 0; sIdx < 3; sIdx++) {
                fxTarget[FxAudioModel.LOOP_TYRE_ASPHALT + sIdx] =
                        FxAudioModel.tyreGain(sIdx, paramSurface, speedS);
            }
        }
        float[] fxGainEnd = fxGainEndBuf;
        for (int l = 0; l < FxAudioModel.LOOP_COUNT; l++) {
            float target = fxTarget[l] * engineVolume;
            fxGainEnd[l] = fxGain[l] + (target - fxGain[l])
                    * blockAlpha(dt, target > fxGain[l] ? 0.05f : 0.14f);
        }

        boolean engineActive = eng || engineGain > 0.002f || engineGainEnd > 0.002f;
        boolean packaged = loopBank.ready(exhaust);
        float[] packagedW = packaged
                ? EngineAudioModel.packagedWeightsInto(effRpm, throttleS,
                        packagedWBuf)
                : packagedWBuf;
        float loopGain = AudioMixModel.ENGINE_LOOP_GAIN * genLevelMul * (1f - 0.35f * overrunS);

        // --- Per-sample mix ---
        for (int i = 0; i < chunkFrames; i++) {
            float t = (i + 1) / (float) chunkFrames;
            float eGain = engineGain + (engineGainEnd - engineGain) * t;
            float eLevel = engineLevelS + (engineLevelEnd - engineLevelS) * t;
            float wGain = windGain + (windGainEnd - windGain) * t;
            float rGain = rainGain + (rainGainEnd - rainGain) * t;
            float kGain = kerbGain + (kerbGainEnd - kerbGain) * t;
            float rvGain = rivalGain + (rivalGainEnd - rivalGain) * t;
            float rvPanL = rivalPanL + (panLEnd - rivalPanL) * t;
            float rvPanR = rivalPanR + (panREnd - rivalPanR) * t;
            float duck = duckGain + (duckEnd - duckGain) * t;

            float left = 0f;
            float right = 0f;

            if (engineActive && packaged) {
                renderLoopSample(packagedW, effRpm, limiterActive,
                        limiterPeriod);
                float g = eGain * loopGain * duck;
                left += loopOutL * g;
                right += loopOutR * g;
                decelDuck *= decayDecelDuck;
            } else if (engineActive) {
                float engine = renderEngineSample(crankInc, fireInc, whineInc,
                        whineAmp, subAmp, order1Amp, inductionAmp, pulseDecay,
                        exhF, indF, limiterActive, limiterPeriod, crackleProb);
                float g = eGain * eLevel * duck;
                left += engine * g;
                right += engine * g;
            }
            if (starterRemaining > 0 && loopBank.starter() != null) {
                starterRemaining--;
            }
            // Packaged one-shots (pops/blip/starter) over either engine.
            float voice = renderVoices();
            if (voice != 0f) {
                float vg = engineVolume * duck;
                left += voice * vg;
                right += voice * vg;
            }

            if (starterRemaining > 0 && loopBank.starter() == null) {
                float starter = renderStarterSample();
                left += starter;
                right += starter;
            }

            if (wGain > 0.001f) {
                windLfoPhase += 0.11f / sampleRate;
                if (windLfoPhase >= 1f) {
                    windLfoPhase -= 1f;
                }
                float buffet = 0.78f + 0.22f * sinTable(windLfoPhase);
                windLpL += (nextNoise() - windLpL) * windCoeff;
                windLpR += (nextNoise() - windLpR) * windCoeff;
                float g = wGain * buffet;
                left += windLpL * g;
                right += windLpR * g;
            }

            if (rGain > 0.001f) {
                float n = nextNoise();
                rainLp += (n - rainLp) * rainCoeff;
                float hiss = (n - rainLp) * rGain;
                left += hiss * 0.9f;
                right += hiss * 0.9f;
                if (next01() < 0.0006f) {
                    dropletEnv = 0.4f + 0.6f * next01();
                    float pan = next01();
                    dropletPanL = 1f - pan;
                    dropletPanR = pan;
                }
                if (dropletEnv > 0.001f) {
                    float dn = nextNoise();
                    float hp = dn - dropletHpState;
                    dropletHpState += (dn - dropletHpState) * 0.25f;
                    float drop = hp * dropletEnv * rGain * 1.6f;
                    left += drop * dropletPanL;
                    right += drop * dropletPanR;
                    dropletEnv *= decayDroplet;
                }
            }

            if (kGain > 0.001f) {
                kerbPhase += kerbInc;
                if (kerbPhase >= 1f) {
                    kerbPhase -= 1f;
                }
                float sq = softClip(sinTable(kerbPhase) * 2.6f);
                kerbLp += (nextNoise() - kerbLp) * kerbCoeff;
                float kerb = (sq * 0.75f + kerbLp * 0.45f) * kGain;
                left += kerb;
                right += kerb;
            }

            // Packaged FX loops (v1.9.18): brake/traction/tyre.
            for (int l = 0; l < FxAudioModel.LOOP_COUNT; l++) {
                float g = fxGain[l] + (fxGainEnd[l] - fxGain[l]) * t;
                if (g < 0.0015f) continue;
                float[] data = loopBank.fxLoop(l);
                if (data == null || data.length < 2) continue;
                float pos = fxPos[l];
                int i0 = (int) pos;
                float frac = pos - i0;
                int i1 = i0 + 1 < data.length ? i0 + 1 : 0;
                float s = (data[i0] * (1f - frac) + data[i1] * frac) * g;
                left += s;
                right += s;
                pos += FxAudioModel.loopRate(l, speedS)
                        * EngineLoopBank.FILE_SAMPLE_RATE / sampleRate;
                if (pos >= data.length) pos -= data.length;
                fxPos[l] = pos;
            }

            if (rvGain > 0.001f) {
                rivalFirePhase += rivalFireInc;
                if (rivalFirePhase >= 1f) {
                    rivalFirePhase -= 1f;
                }
                float tone = sinTable(rivalFirePhase) * 0.55f
                        + sinTable(rivalFirePhase * 2f) * 0.32f
                        + sinTable(rivalFirePhase * 3f) * 0.22f
                        + sinTable(rivalFirePhase * 4f) * 0.13f
                        + sinTable(rivalFirePhase * 6f) * 0.07f;
                rivalLp += (tone - rivalLp) * rivalCoeff;
                float rival = rivalLp * rvGain;
                left += rival * rvPanL;
                right += rival * rvPanR;
            }

            if (crashRemaining > 0) {
                float crash = renderCrashSample();
                left += crash;
                right += crash;
            }

            if (previewRemaining > 0 && packaged) {
                float f = 1f - previewRemaining / (float) previewTotal;
                previewRemaining--;
                float pRpm = f < 0.45f
                        ? 1800f + 5000f * (f / 0.45f)
                        : 6800f - 4400f * ((f - 0.45f) / 0.55f);
                float[] pw = EngineAudioModel.packagedWeightsInto(
                        pRpm, 0.85f, packagedWBuf);
                renderLoopSample(pw, pRpm, false, limiterPeriod);
                float env = Math.min(1f, f * 14f)
                        * Math.min(1f, (1f - f) * 5f);
                float g = env * AudioMixModel.PREVIEW_GAIN * genLevelMul;
                left += loopOutL * g;
                right += loopOutR * g;
            } else if (previewRemaining > 0) {
                float preview = renderPreviewSample();
                left += preview;
                right += preview;
            }

            if (stingActive) {
                // renderStingSample writes into stingOutL/R via fields to
                // avoid allocating a return array.
                renderStingSample();
                left += stingOutL;
                right += stingOutR;
            }

            out[i * 2] = toPcm16(softClip(left) * 0.92f);
            out[i * 2 + 1] = toPcm16(softClip(right) * 0.92f);
        }

        engineGain = engineGainEnd;
        engineLevelS = engineLevelEnd;
        windGain = windGainEnd;
        rainGain = rainGainEnd;
        kerbGain = kerbGainEnd;
        rivalGain = rivalGainEnd;
        rivalPanL = panLEnd;
        rivalPanR = panREnd;
        duckGain = duckEnd;
        System.arraycopy(fxGainEnd, 0, fxGain, 0, fxGain.length);
        // Publish ducking for the packaged music player (crash + pops).
        musicDuck = duckEnd * (1f - 0.55f * decelDuck);

        // Pending one-shot triggers count as audible: a trigger that landed
        // mid-block must not be overwritten here before handleTriggers()
        // sees it at the top of the next block.
        tailActive = eng
                || engineGain > 0.002f
                || rainGain > 0.002f || kerbGain > 0.002f
                || starterRemaining > 0 || crashRemaining > 0 || stingActive
                || seenShiftSeq != shiftSeq
                || seenCrashSeq != crashSeq
                || seenStingSeq != stingSeq
                || previewRemaining > 0
                || seenPreviewSeq != previewSeq;
    }

    /**
     * One packaged-loop sample (stereo via small phase offset):
     * bilinear RPM/load crossfade of phase-locked loops, quickshifter
     * cut + limiter stutter gates, decel-pop sidechain duck. Writes
     * loopOutL/R. Pure interpolation: near-zero CPU.
     */
    private void renderLoopSample(float[] w, float effRpm,
                                  boolean limiterActive, int limiterPeriod) {
        if (shiftRemaining > 0) {
            shiftRemaining--;
            float dip = shiftIsUp ? 0.04f : 0.22f;
            shiftGain += (dip - shiftGain) * coeffAttackFast;
            if (shiftRemaining == 0 && shiftIsUp) {
                startPopVoice(0.35f);
            }
        } else {
            shiftGain += (1f - shiftGain) * coeffAttackMed;
        }
        if (limiterActive) {
            limiterCounter++;
            boolean gateOn = (limiterCounter % limiterPeriod)
                    < (int) (limiterPeriod * 0.58f);
            limiterGateOn = gateOn;
            limiterGain += ((gateOn ? 1f : 0.08f) - limiterGain) * coeffGate;
        } else {
            limiterCounter = 0;
            limiterGateOn = true;
            limiterGain += (1f - limiterGain) * coeffAttackMed;
        }
        float gate = shiftGain * limiterGain * (1f - decelDuck);
        loopPhaseCycles += effRpm / 120.0 / sampleRate;
        if (loopPhaseCycles > 1e9) loopPhaseCycles -= 1e9;
        float sumL = 0f;
        float sumR = 0f;
        for (int layer = 0; layer < 5; layer++) {
            for (int load = 0; load < 3; load++) {
                float weight = w[layer * 3 + load];
                if (weight < 0.001f) continue;
                float[] data = loopBank.loop(exhaust, layer, load);
                if (data == null || data.length == 0) continue;
                double pos = loopPhaseCycles
                        * (data.length
                                / (double) EngineAudioModel
                                        .packagedCycles(layer));
                sumL += weight * sampleLoop(data, pos);
                sumR += weight * sampleLoop(data, pos + 37.0);
            }
        }
        loopOutL = sumL * gate;
        loopOutR = sumR * gate;
    }

    private float sampleLoop(float[] data, double pos) {
        double wrapped = pos % data.length;
        if (wrapped < 0) wrapped += data.length;
        int i0 = (int) wrapped;
        float frac = (float) (wrapped - i0);
        int i1 = i0 + 1 < data.length ? i0 + 1 : 0;
        return data[i0] * (1f - frac) + data[i1] * frac;
    }

    private void startVoice(float[] data, float gain) {
        if (data == null) return;
        int slot = 0;
        float furthest = -1f;
        for (int i = 0; i < voiceData.length; i++) {
            if (voiceData[i] == null) { slot = i; furthest = -2f; break; }
            float done = voicePos[i] / Math.max(1, voiceData[i].length);
            if (done > furthest) { furthest = done; slot = i; }
        }
        voiceData[slot] = data;
        voicePos[slot] = 0f;
        voiceGain[slot] = gain;
    }

    /** Packaged decel pop at v1.9.10 level; false => synth fallback. */
    private boolean startPopVoice(float intensity) {
        float[] data = loopBank.pop(exhaust, popVariant);
        if (data == null) return false;
        // Packaged pop takes over: kill any synth bang/crackle
        // residual so the two never layer (v1.9.19 audit).
        decelPopEnv = 0f;
        popEnv = 0f;
        popVariant = (popVariant + 1) % 3;
        startVoice(data, clamp(intensity, 0f, 1.4f));
        return true;
    }

    private float renderVoices() {
        float sum = 0f;
        float rate = EngineLoopBank.FILE_SAMPLE_RATE / (float) sampleRate;
        for (int i = 0; i < voiceData.length; i++) {
            float[] data = voiceData[i];
            if (data == null) continue;
            float pos = voicePos[i];
            if (pos >= data.length - 1) {
                voiceData[i] = null;
                continue;
            }
            int i0 = (int) pos;
            float frac = pos - i0;
            sum += (data[i0] * (1f - frac) + data[i0 + 1] * frac)
                    * voiceGain[i];
            voicePos[i] = pos + rate;
        }
        return sum;
    }

    /** One preview sample: rev sweep through the exhaust voicing. */
    private float renderPreviewSample() {
        float f = 1f - previewRemaining / (float) previewTotal; // 0..1
        previewRemaining--;
        // Rev up fast, then fall: 1800 -> 6800 -> 2400 rpm.
        float rpm = f < 0.45f ? 1800f + (6800f - 1800f) * (f / 0.45f)
                : 6800f - (6800f - 2400f) * ((f - 0.45f) / 0.55f);
        float fireHz = rpm / 60f * 1.5f; // CP3: 3 firings per 2 revs
        previewPhase += fireHz / sampleRate;
        if (previewPhase >= 1f) previewPhase -= 1f;
        float tone = sinTable(previewPhase) * (0.55f + 0.45f * exhBassMul)
                + sinTable(previewPhase * 2f) * 0.34f
                + sinTable(previewPhase * 3f) * 0.20f * exhBrightMul
                + sinTable(previewPhase * 5f) * 0.10f * exhRaspMul;
        previewLp += (tone - previewLp) * 0.35f;
        float env = Math.min(1f, f * 14f) * Math.min(1f, (1f - f) * 5f);
        return previewLp * env * 0.42f * exhLevelMul * genLevelMul;
    }

    private float stingOutL;
    private float stingOutR;

    private void handleTriggers() {
        if (seenEngineStartSeq != engineStartSeq) {
            seenEngineStartSeq = engineStartSeq;
            starterTotal = Math.max(1, (int) (sampleRate * 0.42f));
            starterRemaining = starterTotal;
            if (loopBank.starter() != null) {
                startVoice(loopBank.starter(), 0.85f);
            }
            starterPhase = 0f;
            rpmS = clamp(Math.max(paramRpm, IDLE_RPM), IDLE_RPM, 12000f);
            prevRpmS = rpmS;
            rpmDerivS = 0f;
            shiftGain = 1f;
            shiftRemaining = 0;
            limiterGain = 1f;
        }
        if (seenShiftSeq != shiftSeq) {
            seenShiftSeq = shiftSeq;
            shiftIsUp = shiftUp;
            shiftRemaining = (int) (sampleRate * (shiftIsUp ? 0.065f : 0.045f));
            // v1.9.19: packaged blip ONLY when the packaged engine
            // loops are actually in charge. Blips decode before the
            // loops, so firing the asset while the synth engine is
            // still running layered the programmatic downshift flare
            // (blipEnv in renderEngineSample) over the asset audio.
            // Synth fallback keeps its own blip; never both.
            if (!shiftIsUp && loopBank.ready(exhaust)
                    && loopBank.blip(exhaust) != null) {
                blipEnv = 0f;
                startVoice(loopBank.blip(exhaust), 0.8f);
            }
        }
        if (seenCrashSeq != crashSeq) {
            seenCrashSeq = crashSeq;
            float[] packagedCrash = loopBank.crash(crashSeverity);
            if (packagedCrash != null) {
                startVoice(packagedCrash, 0.95f);
                crashDuckRemaining = 0.9f + 0.5f * crashSeverity;
            } else {
                startCrash(); // synth fallback
            }
        }
        if (seenPreviewSeq != previewSeq) {
            seenPreviewSeq = previewSeq;
            previewTotal = Math.max(1, (int) (sampleRate * 0.75f));
            previewRemaining = previewTotal;
            previewPhase = 0f;
            previewLp = 0f;
        }
        if (seenStingSeq != stingSeq) {
            seenStingSeq = stingSeq;
            stingActive = true;
            stingPos = 0;
            stingStep = 0;
            stingLeadEnv = 0f;
            stingChordEnv = 0f;
            stingKickEnv = 0f;
        }
    }

    // ------------------------------------------------------------------
    // Engine synthesis (one sample, mono)
    // ------------------------------------------------------------------

    private float renderEngineSample(float crankInc, float fireInc,
                                     float whineInc, float whineAmp,
                                     float subAmp, float order1Amp,
                                     float inductionAmp, float pulseDecay,
                                     float exhF, float indF,
                                     boolean limiterActive, int limiterPeriod,
                                     float crackleProb) {
        // Advance crank / 720-degree cycle; fire a pulse per cylinder.
        float prevCycle = cyclePhase;
        cyclePhase += crankInc;
        if (cyclePhase >= 2f) {
            cyclePhase -= 2f;
            firePulse(0);
        } else if (prevCycle < 0.6667f && cyclePhase >= 0.6667f) {
            firePulse(1);
        } else if (prevCycle < 1.3333f && cyclePhase >= 1.3333f) {
            firePulse(2);
        }
        crankPhase += crankInc;
        if (crankPhase >= 1f) {
            crankPhase -= 1f;
        }
        firePhase += fireInc;
        if (firePhase >= 1f) {
            firePhase -= 1f;
        }
        whinePhase += whineInc;
        if (whinePhase >= 1f) {
            whinePhase -= 1f;
        }

        // Quickshifter cut envelope.
        if (shiftRemaining > 0) {
            shiftRemaining--;
            float dip = shiftIsUp ? 0.04f : 0.22f;
            shiftGain += (dip - shiftGain) * coeffAttackFast;
            if (shiftRemaining == 0 && shiftIsUp) {
                popEnv = Math.max(popEnv, 0.45f * exhCrackleMul);
            }
            if (!shiftIsUp) blipEnv = Math.max(blipEnv, 0.8f);
        } else {
            shiftGain += (1f - shiftGain) * coeffAttackMed;
        }

        // Rev-limiter stutter: periodic ignition cut above ~11,200 rpm.
        if (limiterActive) {
            limiterCounter++;
            boolean gateOn = (limiterCounter % limiterPeriod)
                    < (int) (limiterPeriod * 0.58f);
            if (gateOn && !limiterGateOn) {
                popEnv = Math.max(popEnv, 0.30f);
            }
            limiterGateOn = gateOn;
            limiterGain += ((gateOn ? 1f : 0.08f) - limiterGain) * coeffGate;
        } else {
            limiterCounter = 0;
            limiterGateOn = true;
            limiterGain += (1f - limiterGain) * coeffAttackMed;
        }
        float gate = shiftGain * limiterGain;

        // Exhaust pulse train through a resonant low-pass: the CP3 thump.
        float pulseNoise = nextNoise();
        float exhIn = pulseEnv * (0.55f + 0.45f * pulseNoise) * gate;
        pulseEnv *= pulseDecay;
        exhLow += exhF * exhBand;
        float exhHigh = exhIn - exhLow - 0.75f * exhBand;
        exhBand += exhF * exhHigh;
        float exhaust = exhLow * 0.95f;

        // Firing-order harmonics (1.5 orders per rev and multiples) plus
        // half-order growl and first-order crank component.
        float harmonics = 0f;
        for (int k = 1; k <= 8; k++) {
            harmonics += sinTable(firePhase * k) * harmonicAmp[k];
        }
        float tone = harmonics * 0.50f
                + sinTable(cyclePhase * 0.5f) * subAmp
                + sinTable(crankPhase) * order1Amp;
        tone *= gate;

        // Induction roar: band-passed noise that opens with the throttle.
        float indIn = nextNoise() * inductionAmp * gate;
        indLow += indF * indBand;
        float indHigh = indIn - indLow - 1.05f * indBand;
        indBand += indF * indHigh;
        float induction = indBand;

        float whine = sinTable(whinePhase) * whineAmp;

        // Overrun crackle: random exhaust pops on closed-throttle decel.
        if (crackleProb > 0f && next01() < crackleProb) {
            popEnv = Math.max(popEnv,
                    (0.25f + 0.75f * next01()) * overrunS);
        }
        float pop = 0f;
        if (popEnv > 0.001f) {
            float n = nextNoise();
            float hp = n - popHpState;
            popHpState += (n - popHpState) * 0.30f;
            pop = hp * popEnv * 0.55f;
            popEnv *= decayPop;
        }

        // Decel bang: crack plus low exhaust thump (+ sub-octave body
        // on aftermarket), louder and longer than background crackle.
        // v1.9.7: aftermarket voicing lowers the thump fundamental,
        // cuts crack gain/hp coeff (less tinny), lengthens decay and
        // soft-clips the bang so the extra level doesn't hard-clip;
        // stock values reproduce the pre-v1.9.7 bang exactly.
        // v1.9.9 (violent pops): bigger transient crack for the first
        // ~10 ms, thump pitch-drops as the envelope decays, and the
        // soft limiter ceiling is raised (drive 0.55, output x1.9 vs
        // 0.75/x1.3333) so bangs are louder with less saturation
        // harshness. NOTE: this.exhaust, not the local exhaust sample
        // above — the local float shadowed the field, so the stock/
        // Akra/Yoshi branch and per-exhaust decay never selected
        // correctly (every bang decayed at the stock 55 ms rate).
        float decelBang = 0f;
        if (decelPopEnv > 0.001f) {
            float[] pv = decelPopVoice;
            boolean aftermarket =
                    this.exhaust != EngineAudioModel.EXHAUST_STOCK;
            float n = nextNoise();
            float hp = n - decelPopHpState;
            decelPopHpState += (n - decelPopHpState) * pv[5];
            float pitchDrop = aftermarket
                    ? 0.72f + 0.55f * Math.min(1f, decelPopEnv / pv[0])
                    : 1f;
            decelThumpPhase += decelThumpFreq * pitchDrop / sampleRate;
            if (decelThumpPhase >= 1f) decelThumpPhase -= 1f;
            float transientMul = 1f + (pv[8] - 1f)
                    * (float) Math.exp(-decelBangAge
                            / (0.010f * sampleRate));
            decelBangAge++;
            float raw = (hp * pv[4] * transientMul
                    + sinTable(decelThumpPhase) * pv[2]
                    + sinTable(decelThumpPhase * 0.5f) * pv[3])
                    * decelPopEnv;
            decelBang = aftermarket
                    ? softClip(raw * 0.55f) * 1.9f : raw;
            decelPopEnv *= this.exhaust == EngineAudioModel.EXHAUST_AKRAPOVIC
                    ? decayDecelPopAkra
                    : this.exhaust == EngineAudioModel.EXHAUST_YOSHIMURA
                    ? decayDecelPopYoshi : decayDecelPop;
        }

        // Downshift auto-blip: brief induction/exhaust flare.
        float blip = blipEnv * (induction * 1.6f + exhaust * 0.7f);
        blipEnv *= decayPop;
        // v1.9.9 sidechain: aftermarket bangs duck the engine note
        // (not the bang itself) so each pop sits clearly above it.
        // Stock duck is 0, leaving the stock mix unchanged.
        float engine = (exhaust + tone + induction + whine + pop + blip)
                * (1f - decelDuck) + decelBang;
        decelDuck *= decayDecelDuck;
        // Gentle DC blocker: the unipolar exhaust pulses would otherwise
        // offset the waveform and waste headroom.
        engineDcState += (engine - engineDcState) * 0.001f;
        engine -= engineDcState;
        if (starterRemaining > 0) {
            // Engine coughs into life while the starter spins.
            float progress = 1f - starterRemaining / (float) starterTotal;
            engine *= 0.25f + 0.75f * progress;
        }
        return engine;
    }

    private void firePulse(int cylinder) {
        float amp = CYLINDER_AMP[cylinder];
        if (overrunS > 0.05f) {
            // Irregular, sometimes weak pulses: overrun burble.
            amp *= (0.25f + 0.95f * next01()) * (1f - 0.55f * overrunS)
                    + 0.15f * overrunS;
        }
        float scaled = amp * (0.55f + 0.45f * throttleS);
        if (scaled > pulseEnv) {
            pulseEnv = scaled;
        }
    }

    private float renderStarterSample() {
        starterRemaining--;
        float progress = 1f - starterRemaining / (float) starterTotal;
        float freq = 130f + 190f * progress;
        starterPhase += freq / sampleRate;
        if (starterPhase >= 1f) {
            starterPhase -= 1f;
        }
        float window = (float) Math.sin(Math.PI * clamp(progress, 0f, 1f));
        float whir = sinTable(starterPhase) * 0.6f
                + sinTable(starterPhase * 2f) * 0.25f
                + nextNoise() * 0.12f;
        return whir * window * 0.10f;
    }

    // ------------------------------------------------------------------
    // Crash / sting one-shots
    // ------------------------------------------------------------------

    private void startCrash() {
        crashRemaining = (int) (sampleRate * 0.95f);
        crashThumpPhase = 0f;
        crashThumpFreq = 95f;
        crashThumpEnv = 1f;
        crashNoiseEnv = 1f;
        crashMetalEnv = 1f;
        for (int i = 0; i < 4; i++) {
            crashMetalPhase[i] = 0f;
            crashMetalFreq[i] = CRASH_METAL_BASE[i] * (0.94f + 0.12f * next01());
        }
    }

    private float renderCrashSample() {
        crashRemaining--;
        crashThumpPhase += crashThumpFreq / sampleRate;
        if (crashThumpPhase >= 1f) {
            crashThumpPhase -= 1f;
        }
        crashThumpFreq += (34f - crashThumpFreq) * 0.00035f;
        float thump = sinTable(crashThumpPhase) * crashThumpEnv * 0.85f;
        crashThumpEnv *= decayCrashThump;

        float n = nextNoise();
        crashNoiseLp += (n - crashNoiseLp) * 0.16f;
        float burst = crashNoiseLp * crashNoiseEnv * 0.9f
                + n * crashNoiseEnv * 0.18f;
        crashNoiseEnv *= decayCrashNoise;

        float metal = 0f;
        for (int i = 0; i < 4; i++) {
            crashMetalPhase[i] += crashMetalFreq[i] / sampleRate;
            if (crashMetalPhase[i] >= 1f) {
                crashMetalPhase[i] -= 1f;
            }
            metal += sinTable(crashMetalPhase[i]) * (0.16f - 0.03f * i);
        }
        metal *= crashMetalEnv;
        crashMetalEnv *= decayCrashMetal;

        return thump + burst + metal;
    }

    private void renderStingSample() {
        // Schedule: arpeggio at 0/110/220/330 ms, chord + kick at 480 ms,
        // done by ~1.9 s.
        while (stingStep < 5) {
            int atMs = (stingStep < 4) ? stingStep * 110 : 480;
            if (stingPos < atMs * sampleRate / 1000) {
                break;
            }
            if (stingStep < 4) {
                stingLeadFreq = midiHz(STING_NOTES[stingStep]);
                stingLeadEnv = 1f;
                stingLeadPhase = 0f;
                if (stingStep == 0) {
                    stingKickFreq = 150f;
                    stingKickEnv = 1f;
                    stingKickPhase = 0f;
                }
            } else {
                for (int i = 0; i < 4; i++) {
                    stingChordFreq[i] = midiHz(STING_CHORD[i]);
                    stingChordPhase[i] = 0.5f; // saw zero-crossing: no click
                }
                stingChordEnv = 1f;
                stingKickFreq = 150f;
                stingKickEnv = 1f;
                stingKickPhase = 0f;
            }
            stingStep++;
        }
        stingPos++;
        if (stingPos > sampleRate * 19 / 10) {
            stingActive = false;
            stingOutL = 0f;
            stingOutR = 0f;
            return;
        }

        float left = 0f;
        float right = 0f;

        if (stingLeadEnv > 0.001f) {
            stingLeadPhase += stingLeadFreq / sampleRate;
            if (stingLeadPhase >= 1f) {
                stingLeadPhase -= 1f;
            }
            float lead = (sinTable(stingLeadPhase)
                    + 0.35f * sinTable(stingLeadPhase * 2f))
                    * stingLeadEnv * 0.20f;
            left += lead;
            right += lead;
            stingLeadEnv *= decayStingLead;
        }

        if (stingChordEnv > 0.001f) {
            for (int i = 0; i < 4; i++) {
                stingChordPhase[i] += stingChordFreq[i] / sampleRate;
                if (stingChordPhase[i] >= 1f) {
                    stingChordPhase[i] -= 1f;
                }
                float v = saw(stingChordPhase[i]) * 0.10f * stingChordEnv;
                left += v * (i % 2 == 0 ? 0.9f : 0.6f);
                right += v * (i % 2 == 0 ? 0.6f : 0.9f);
            }
            stingChordEnv *= decayStingChord;
        }

        if (stingKickEnv > 0.001f) {
            stingKickPhase += stingKickFreq / sampleRate;
            if (stingKickPhase >= 1f) {
                stingKickPhase -= 1f;
            }
            stingKickFreq += (46f - stingKickFreq) * 0.0012f;
            float kick = sinTable(stingKickPhase) * stingKickEnv * 0.55f;
            left += kick;
            right += kick;
            stingKickEnv *= decayKick;
        }

        // Rising whoosh under the arpeggio.
        float whooshLen = sampleRate * 0.48f;
        if (stingPos < whooshLen) {
            float x = stingPos / whooshLen;
            float n = nextNoise();
            float coeff = 0.05f + 0.35f * x;
            stingWhooshLp += (n - stingWhooshLp) * coeff;
            float whoosh = (n - stingWhooshLp)
                    * (float) Math.sin(Math.PI * x) * 0.16f;
            left += whoosh;
            right += whoosh;
        }

        stingOutL = left;
        stingOutR = right;
    }

    // ------------------------------------------------------------------
    // Small DSP / maths helpers (allocation-free)
    // ------------------------------------------------------------------

    private float nextNoise() {
        int x = rngState;
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        rngState = x;
        return ((x >>> 9) & 0x7FFFFF) * (1f / 4194304f) - 1f;
    }

    private float next01() {
        int x = rngState;
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        rngState = x;
        return ((x >>> 9) & 0x7FFFFF) * (1f / 8388608f);
    }

    /** Sine via table lookup; phase is in cycles, any real value. */
    private static float sinTable(float phase) {
        float p = phase - (float) Math.floor(phase);
        float idx = p * SINE_SIZE;
        int i = (int) idx;
        float frac = idx - i;
        float a = SINE[i & (SINE_SIZE - 1)];
        float b = SINE[(i + 1) & (SINE_SIZE - 1)];
        return a + (b - a) * frac;
    }

    /** Naive sawtooth, phase in cycles. Low-passed by callers. */
    private static float saw(float phase) {
        float p = phase - (float) Math.floor(phase);
        return 2f * p - 1f;
    }

    /** Pade-approximated tanh soft clipper. */
    private static float softClip(float x) {
        if (x > 3f) {
            return 1f;
        }
        if (x < -3f) {
            return -1f;
        }
        float x2 = x * x;
        return x * (27f + x2) / (27f + 9f * x2);
    }

    private static short toPcm16(float x) {
        int v = (int) (x * 32767f);
        if (v > 32767) {
            v = 32767;
        } else if (v < -32768) {
            v = -32768;
        }
        return (short) v;
    }

    private float onePoleCoeff(float cutoffHz) {
        float fc = clamp(cutoffHz, 20f, sampleRate * 0.45f);
        return (float) (1.0 - Math.exp(-2.0 * Math.PI * fc / sampleRate));
    }

    /** Chamberlin SVF frequency coefficient, clamped for stability. */
    private float svfF(float cutoffHz) {
        float fc = clamp(cutoffHz, 40f, sampleRate * 0.18f);
        return (float) (2.0 * Math.sin(Math.PI * fc / sampleRate));
    }

    private static float blockAlpha(float dt, float tauSeconds) {
        return (float) (1.0 - Math.exp(-dt / tauSeconds));
    }

    private static float midiHz(int midi) {
        return (float) (440.0 * Math.pow(2.0, (midi - 69) / 12.0));
    }

    private static float sane(float v, float fallback) {
        return (Float.isNaN(v) || Float.isInfinite(v)) ? fallback : v;
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    private static int clampInt(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
