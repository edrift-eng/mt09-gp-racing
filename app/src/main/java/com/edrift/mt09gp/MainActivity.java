package com.edrift.mt09gp;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import com.edrift.mt09gp.audio.AudioEngine;
import com.edrift.mt09gp.bike.BikeFactory;
import com.edrift.mt09gp.audio.EngineAudioModel;
import com.edrift.mt09gp.audio.MusicModel;
import com.edrift.mt09gp.game.BikeSpec;
import com.edrift.mt09gp.game.GameState;
import com.edrift.mt09gp.game.TrackData;
import com.edrift.mt09gp.game.BikeSetup;
import com.edrift.mt09gp.game.Championship;
import com.edrift.mt09gp.game.GhostLap;
import com.edrift.mt09gp.game.Progression;
import com.edrift.mt09gp.gl.GlRenderer;
import com.edrift.mt09gp.ui.HudView;

/** Native Android entry point: OpenGL ES 3 game + Canvas HUD + sensors + audio. */
public final class MainActivity extends Activity implements SensorEventListener, HudView.Listener {
    private GameState game;
    private GLSurfaceView glView;
    private GlRenderer renderer;
    private HudView hud;
    private AudioEngine audio;
    private SensorManager sensorManager;
    private Sensor gravitySensor;
    private float gravX, gravY, gravZ;
    private boolean haveGravity = false;
    private float calibAngle = 0f;
    private boolean calibPending = true;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private GameState.Phase lastPhase = GameState.Phase.SPLASH;
    private boolean musicOn = false, engineOn = false;
    // v1.9.31 intro montage (splash -> video -> menu, tap to skip).
    private FrameLayout introBox;
    private com.edrift.mt09gp.ui.IntroVideoView introVideo;
    private boolean introPlaying = false, introDone = false;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUi();

        game = new GameState();
        game.selectRider(getSharedPreferences("mt09gp", MODE_PRIVATE)
                .getInt("riderIdx", 0), BikeFactory.riderCount());
        game.exhaust = EngineAudioModel.settingFromInt(
                getSharedPreferences("mt09gp", MODE_PRIVATE)
                        .getInt("exhaust", 0));
        game.variant = Math.max(0, Math.min(2,
                getSharedPreferences("mt09gp", MODE_PRIVATE)
                        .getInt("variant", 0)));
        game.difficulty = Math.max(0, Math.min(2,
                getSharedPreferences("mt09gp", MODE_PRIVATE)
                        .getInt("difficulty", 1)));
        game.musicEnabled = getSharedPreferences("mt09gp", MODE_PRIVATE)
                .getBoolean("musicEnabled", true);
        game.musicInstrumental = getSharedPreferences("mt09gp", MODE_PRIVATE)
                .getBoolean("musicInstrumental", false);
        game.controllerSensitivity = getSharedPreferences("mt09gp",
                MODE_PRIVATE).getFloat("controllerSensitivity", 1.0f);
        game.racingLineEnabled = getSharedPreferences("mt09gp", MODE_PRIVATE)
                .getBoolean("racingLineEnabled", true);
        // v1.9.23 persisted features.
        android.content.SharedPreferences prefs =
                getSharedPreferences("mt09gp", MODE_PRIVATE);
        game.mode = Math.max(0, Math.min(2, prefs.getInt("mode", 0)));
        for (int g = 1; g <= 4; g++)
            game.setups[g - 1] = BikeSetup.decode(
                    prefs.getString("setup" + g, null));
        Championship champ = Championship.decode(
                prefs.getString("championship", null));
        game.championship.round = champ.round;
        game.championship.active = champ.active;
        game.championship.complete = champ.complete;
        game.championship.lastPlayerPos = champ.lastPlayerPos;
        System.arraycopy(champ.points, 0, game.championship.points, 0, 6);
        System.arraycopy(champ.wins, 0, game.championship.wins, 0, 6);
        game.hapticsEnabled = prefs.getBoolean("haptics", true);
        game.gyroSensitivity = prefs.getFloat("gyroSens", 1f);
        game.gyroDeadzone = prefs.getFloat("gyroDead", 0.04f);
        game.perfHudEnabled = prefs.getBoolean("perfHud", false);
        game.weatherFxEnabled = prefs.getBoolean("weatherFx", true);
        game.introEnabled = prefs.getBoolean("introVideo", true);
        game.turnArrowEnabled = prefs.getBoolean("turnArrow", true);
        game.rewindEnabled = prefs.getBoolean("rewind", true);
        game.generousLimits = prefs.getBoolean("generousLimits", true);
        game.cornerFeedbackEnabled = prefs.getBoolean("cornerFeedback", true);
        Progression prog = Progression.decode(
                prefs.getString("progression", null));
        copyProgression(prog, game.progression);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        String today = cal.get(java.util.Calendar.YEAR) + "-"
                + cal.get(java.util.Calendar.DAY_OF_YEAR);
        String week = cal.get(java.util.Calendar.YEAR) + "-W"
                + cal.get(java.util.Calendar.WEEK_OF_YEAR);
        game.progression.rollDate(today, week);
        for (int t = 0; t < 8; t++)
            for (int g = 1; g <= 4; g++) {
                GhostLap pb = GhostLap.decode(prefs.getString(
                        "pb_" + t + "_" + g, null));
                game.pbTable[t][g - 1] = pb.lapTime;
            }
        game.featureListener = new GameState.FeatureListener() {
            public void onPersonalBest(int trackIdx, int gen, GhostLap ghost) {
                getSharedPreferences("mt09gp", MODE_PRIVATE).edit()
                        .putString("pb_" + trackIdx + "_" + gen,
                                ghost.encode()).apply();
                game.pbTable[trackIdx][gen - 1] = ghost.lapTime;
            }
            public void onChampionshipChanged() { persistFeatures(); }
        };
        game.musicVolume = MusicModel.clampVolumePercent(
                getSharedPreferences("mt09gp", MODE_PRIVATE)
                        .getInt("musicVolume",
                                MusicModel.DEFAULT_MUSIC_VOLUME));
        game.engineVolume = MusicModel.clampVolumePercent(
                getSharedPreferences("mt09gp", MODE_PRIVATE)
                        .getInt("engineVolume",
                                MusicModel.DEFAULT_ENGINE_VOLUME));
        try {
            java.io.InputStream in = getAssets().open("bike_specs.json");
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            game.specs = BikeSpec.parse(bos.toString("UTF-8"));
        } catch (Exception ignored) { /* built-in defaults */ }
        loadPersonalBest();
        TrackData track = TrackData.load(this, game.trackIdx);
        game.startRace(track);                 // places grid for menu backdrop
        game.phase = GameState.Phase.SPLASH;   // animated splash first
        game.phaseTime = 0;

        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(3);
        glView.setPreserveEGLContextOnPause(true);
        renderer = new GlRenderer(this, game);
        glView.setRenderer(renderer);
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        hud = new HudView(this, game);
        hud.listener = this;
        FrameLayout root = new FrameLayout(this);
        root.addView(glView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(hud, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        introBox = buildIntroBox();
        introBox.setVisibility(View.GONE);
        root.addView(introBox, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        audio = new AudioEngine(this);
        applyAudioVolumes();
        try { audio.splashSting(); } catch (Exception ignored) {}
        game.audioListener = new GameState.AudioListener() {
            public void onShift(boolean up) { if (audio != null) audio.shiftCut(up); }
            public void onCrash(int severity) {
                if (audio != null) audio.crashThud(severity);
            }
        };

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            gravitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY);
            if (gravitySensor == null)
                gravitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
        handler.post(audioLoop);
    }

    /** Black letterbox box + centred 9:16 video + SKIP/version labels.
     *  Tap anywhere skips; any decode error falls through to menu. */
    private FrameLayout buildIntroBox() {
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundColor(0xFF000000);
        introVideo = new com.edrift.mt09gp.ui.IntroVideoView(this);
        FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        vp.gravity = android.view.Gravity.CENTER;
        box.addView(introVideo, vp);
        android.widget.TextView skip = new android.widget.TextView(this);
        skip.setText("TAP TO SKIP \u25B8");
        skip.setTextColor(0xCCFFFFFF);
        skip.setTextSize(15f);
        skip.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        skip.setPadding(28, 18, 28, 18);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        sp.gravity = android.view.Gravity.BOTTOM
                | android.view.Gravity.END;
        box.addView(skip, sp);
        android.widget.TextView ver = new android.widget.TextView(this);
        try {
            ver.setText("v" + getPackageManager().getPackageInfo(
                    getPackageName(), 0).versionName);
        } catch (Exception ignored) { ver.setText(""); }
        ver.setTextColor(0xCCFFFFFF);
        ver.setTextSize(13f);
        ver.setPadding(28, 18, 28, 18);
        FrameLayout.LayoutParams vpp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        vpp.gravity = android.view.Gravity.BOTTOM
                | android.view.Gravity.START;
        box.addView(ver, vpp);
        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finishIntro(); }
        });
        return box;
    }

    private void startIntro() {
        if (introPlaying || introDone) return;
        introPlaying = true;
        try {
            introBox.setVisibility(View.VISIBLE);
            introVideo.setVideoURI(android.net.Uri.parse(
                    "android.resource://" + getPackageName()
                            + "/" + R.raw.mt09_evolution));
            introVideo.setOnCompletionListener(
                    new android.media.MediaPlayer.OnCompletionListener() {
                        public void onCompletion(
                                android.media.MediaPlayer mp) {
                            finishIntro();
                        }
                    });
            introVideo.setOnErrorListener(
                    new android.media.MediaPlayer.OnErrorListener() {
                        public boolean onError(
                                android.media.MediaPlayer mp,
                                int what, int extra) {
                            finishIntro(); // fail soft to menu
                            return true;
                        }
                    });
            introVideo.start();
        } catch (Exception e) {
            finishIntro();
        }
    }

    private void finishIntro() {
        introDone = true;
        introPlaying = false;
        try {
            if (introVideo != null) introVideo.stopPlayback();
        } catch (Exception ignored) {}
        if (introBox != null) introBox.setVisibility(View.GONE);
        synchronized (game) {
            if (game.phase == GameState.Phase.INTRO) {
                game.phase = GameState.Phase.MENU;
                game.phaseTime = 0;
            }
        }
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    // ------------------------------------------------------------ HudView.Listener
    public void onStartRace() {
        persistFeatures();
        loadPersonalBest();
        synchronized (game) {
            TrackData track = TrackData.load(this, game.trackIdx);
            game.startRace(track);
            renderer.trackDirty = true;
            calibPending = true;
        }
    }

    public void onTrackChanged() {
        loadPersonalBest();
        synchronized (game) {
            TrackData track = TrackData.load(this, game.trackIdx);
            game.startRace(track);
            game.phase = GameState.Phase.MENU;
            renderer.trackDirty = true;
        }
    }

    public void onBikeChanged() { loadPersonalBest(); }

    public void onRiderChanged() {
        getSharedPreferences("mt09gp", MODE_PRIVATE).edit()
                .putInt("riderIdx", game.riderIdx)
                .putInt("exhaust", EngineAudioModel.settingToInt(game.exhaust))
                .putInt("difficulty", game.difficulty)
                        .putBoolean("racingLineEnabled",
                                game.racingLineEnabled)
                        .putInt("variant", game.variant).apply();
    }

    public void onBackToMenu() {
        synchronized (game) {
            TrackData track = TrackData.load(this, game.trackIdx);
            game.startRace(track);
            game.phase = GameState.Phase.MENU;
            renderer.trackDirty = true;
        }
    }

    public void onCalibrateGyro() { calibPending = true; }

    private void loadPersonalBest() {
        try {
            String enc = getSharedPreferences("mt09gp", MODE_PRIVATE)
                    .getString("pb_" + game.trackIdx + "_" + game.gen, null);
            game.pbGhost = GhostLap.decode(enc);
            game.pbLapTime = game.pbGhost.lapTime;
        } catch (Exception ignored) {
            game.pbGhost = new GhostLap(); game.pbLapTime = 0f;
        }
    }
    private void persistFeatures() {
        try {
            android.content.SharedPreferences.Editor e =
                    getSharedPreferences("mt09gp", MODE_PRIVATE).edit();
            e.putInt("mode", game.mode)
                    .putString("championship", game.championship.encode())
                    .putBoolean("haptics", game.hapticsEnabled)
                    .putFloat("gyroSens", game.gyroSensitivity)
                    .putFloat("gyroDead", game.gyroDeadzone)
                    .putBoolean("perfHud", game.perfHudEnabled)
                    .putBoolean("weatherFx", game.weatherFxEnabled)
                    .putBoolean("introVideo", game.introEnabled)
                    .putBoolean("turnArrow", game.turnArrowEnabled)
                    .putString("progression", game.progression.encode())
                    .putBoolean("rewind", game.rewindEnabled)
                    .putBoolean("generousLimits", game.generousLimits)
                    .putBoolean("cornerFeedback",
                            game.cornerFeedbackEnabled);
            for (int g = 1; g <= 4; g++)
                e.putString("setup" + g, game.setups[g - 1].encode());
            e.apply();
        } catch (Exception ignored) {}
    }
    public void onSettingsChanged() { persistFeatures(); }
    private static void copyProgression(Progression a, Progression b) {
        b.xp = a.xp; b.races = a.races; b.finishes = a.finishes;
        b.laps = a.laps; b.wins = a.wins; b.podiums = a.podiums;
        b.distanceKm = a.distanceKm; b.challengesDone = a.challengesDone;
        b.dayKey = a.dayKey; b.weekKey = a.weekKey;
        b.racesToday = a.racesToday; b.lapsToday = a.lapsToday;
        b.ttToday = a.ttToday; b.kmToday = a.kmToday;
        b.racesWeek = a.racesWeek; b.lapsWeek = a.lapsWeek;
        b.kmWeek = a.kmWeek; b.dailyClaimedMask = a.dailyClaimedMask;
        b.weeklyClaimedMask = a.weeklyClaimedMask;
        b.assistTier = a.assistTier;
    }
    public void onEventSelected() {
        persistFeatures();
        loadPersonalBest();
        synchronized (game) {
            TrackData track = TrackData.load(this, game.trackIdx);
            int laps = game.lapsTotal;
            game.startRace(track);
            game.lapsTotal = laps;
            game.phase = GameState.Phase.MENU;
            renderer.trackDirty = true;
        }
    }
    public void onShareGhost() {
        try {
            if (game.pbGhost.isEmpty()) {
                android.widget.Toast.makeText(this,
                        "No PB ghost yet - set one in Time Trial",
                        android.widget.Toast.LENGTH_LONG).show();
                return;
            }
            String code = "MT09GHOST1:" + game.trackIdx + ":" + game.gen
                    + ":" + game.pbGhost.encode();
            android.content.Intent send = new android.content.Intent(
                    android.content.Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(android.content.Intent.EXTRA_SUBJECT,
                    "MT-09 GP ghost - " + TrackData.NAMES[game.trackIdx]);
            send.putExtra(android.content.Intent.EXTRA_TEXT, code);
            startActivity(android.content.Intent.createChooser(send,
                    "Share ghost code"));
        } catch (Exception ignored) {}
    }
    public void onImportGhost() {
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);
            CharSequence txt = cm != null && cm.hasPrimaryClip()
                    ? cm.getPrimaryClip().getItemAt(0).coerceToText(this)
                    : null;
            String msg = "No ghost code on clipboard";
            if (txt != null && txt.toString().startsWith("MT09GHOST1:")) {
                String[] parts = txt.toString().split(":", 4);
                int t = Integer.parseInt(parts[1]);
                int g = Integer.parseInt(parts[2]);
                GhostLap ghost = GhostLap.decode(parts[3]);
                if (!ghost.isEmpty() && t >= 0 && t < 8 && g >= 1 && g <= 4) {
                    getSharedPreferences("mt09gp", MODE_PRIVATE).edit()
                            .putString("pb_" + t + "_" + g,
                                    ghost.encode()).apply();
                    game.pbTable[t][g - 1] = ghost.lapTime;
                    if (t == game.trackIdx && g == game.gen)
                        loadPersonalBest();
                    msg = "Ghost imported for " + TrackData.NAMES[t]
                            + " Gen " + g;
                }
            }
            android.widget.Toast.makeText(this, msg,
                    android.widget.Toast.LENGTH_LONG).show();
        } catch (Exception ignored) {}
    }
    public void onShareResultCard() {
        try {
            android.graphics.Bitmap bmp = android.graphics.Bitmap
                    .createBitmap(1200, 630,
                            android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(bmp);
            android.graphics.Paint paint = new android.graphics.Paint(
                    android.graphics.Paint.ANTI_ALIAS_FLAG);
            paint.setColor(game.progression.level() >= 4
                    ? 0xFF2A2008 : 0xFF0B0F16);
            cv.drawRect(0, 0, 1200, 630, paint);
            paint.setColor(0xFFD5001C);
            cv.drawRect(0, 0, 1200, 18, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize(72f);
            paint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            cv.drawText("MT-09 GP RACING", 60, 130, paint);
            paint.setTextSize(54f);
            String pos = game.mode == GameState.MODE_TIME_TRIAL
                    ? "TIME TRIAL" : "P" + game.finishPosition + " / 6";
            cv.drawText(pos + " - " + TrackData.NAMES[game.trackIdx],
                    60, 240, paint);
            paint.setTextSize(44f);
            cv.drawText("Gen " + game.gen + " MT-09 - best lap "
                    + String.format(java.util.Locale.US, "%.1fs",
                            game.bestLap), 60, 330, paint);
            cv.drawText("Lv" + game.progression.level() + " "
                    + game.progression.licence() + " - +"
                    + game.lastXpAward + " XP", 60, 410, paint);
            paint.setTextSize(36f);
            paint.setColor(0xFF9FB4CC);
            cv.drawText("Dark Side of Japan", 60, 540, paint);
            String name = "MT09GP-result-" + System.currentTimeMillis()
                    + ".png";
            android.net.Uri uri = null;
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues values =
                        new android.content.ContentValues();
                values.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name);
                values.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
                values.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                        "Pictures/MT09GP");
                uri = getContentResolver().insert(
                        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        values);
                if (uri != null) {
                    java.io.OutputStream out = getContentResolver()
                            .openOutputStream(uri);
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG,
                            100, out);
                    out.close();
                }
            }
            android.content.Intent send = new android.content.Intent(
                    android.content.Intent.ACTION_SEND);
            send.setType(uri != null ? "image/png" : "text/plain");
            send.putExtra(android.content.Intent.EXTRA_TEXT,
                    "MT-09 GP Racing: " + pos + " at "
                            + TrackData.NAMES[game.trackIdx]
                            + ", best lap " + game.bestLap + "s");
            if (uri != null) {
                send.putExtra(android.content.Intent.EXTRA_STREAM, uri);
                send.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
            startActivity(android.content.Intent.createChooser(send,
                    "Share result card"));
        } catch (Exception ignored) {}
    }
    /** Photo mode save: PixelCopy of GL view to MediaStore (no
     *  storage permission on API 29+; internal file fallback). */
    public void onSavePhoto() {
        try {
            final android.graphics.Bitmap bmp = android.graphics.Bitmap
                    .createBitmap(glView.getWidth(), glView.getHeight(),
                            android.graphics.Bitmap.Config.ARGB_8888);
            android.view.PixelCopy.request(glView, bmp,
                    new android.view.PixelCopy.OnPixelCopyFinishedListener() {
                        public void onPixelCopyFinished(int result) {
                            String msg = "Photo save failed";
                            try {
                                if (result == android.view.PixelCopy.SUCCESS) {
                                    String name = "MT09GP-"
                                            + System.currentTimeMillis()
                                            + ".png";
                                    boolean saved = false;
                                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                                        android.content.ContentValues cv =
                                                new android.content.ContentValues();
                                        cv.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name);
                                        cv.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png");
                                        cv.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                                                "Pictures/MT09GP");
                                        android.net.Uri uri = getContentResolver()
                                                .insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                                        if (uri != null) {
                                            java.io.OutputStream out =
                                                    getContentResolver()
                                                            .openOutputStream(uri);
                                            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
                                            out.close(); saved = true;
                                        }
                                    }
                                    if (!saved) {
                                        java.io.File f = new java.io.File(
                                                getFilesDir(), name);
                                        java.io.FileOutputStream out =
                                                new java.io.FileOutputStream(f);
                                        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
                                        out.close(); saved = true;
                                    }
                                    msg = saved ? "Photo saved: " + name
                                            : msg;
                                }
                            } catch (Exception ignored) {}
                            synchronized (game) {
                                game.conditions.say(msg);
                            }
                            android.widget.Toast.makeText(MainActivity.this,
                                    msg, android.widget.Toast.LENGTH_LONG)
                                    .show();
                        }
                    }, handler);
        } catch (Exception ignored) {}
    }
    private void vibrate(long ms, int amp) {
        if (!game.hapticsEnabled) return;
        try {
            android.os.Vibrator v = (android.os.Vibrator)
                    getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator())
                v.vibrate(android.os.VibrationEffect.createOneShot(ms, amp));
        } catch (Exception ignored) {}
    }

    private void applyAudioVolumes() {
        if (audio == null) return;
        try {
            audio.setMusicVolume(MusicModel.gainForPercent(game.musicVolume));
            audio.setEngineVolume(
                    MusicModel.gainForPercent(game.engineVolume));
        } catch (Exception ignored) {}
    }

    public void onMusicChanged() {
        getSharedPreferences("mt09gp", MODE_PRIVATE).edit()
                .putBoolean("musicEnabled", game.musicEnabled)
                    .putBoolean("musicInstrumental", game.musicInstrumental)
                    .putFloat("controllerSensitivity",
                            game.controllerSensitivity)
                .putInt("musicVolume", game.musicVolume)
                .putInt("engineVolume", game.engineVolume).apply();
        applyAudioVolumes(); // immediate, menu music included
    }

    public void onExhaustChanged() {
        onRiderChanged(); // persists exhaust/difficulty/variant/rider
        if (audio != null) {
            try {
                audio.setGeneration(game.gen);
                audio.setExhaust(game.exhaust);
                audio.exhaustPreview();
            } catch (Exception ignored) {}
        }
    }

    // ------------------------------------------------------------------ audio
    private final Runnable audioLoop = new Runnable() {
        public void run() {
            try {
                // Lock-free snapshot (v1.9.12 ANR fix): GL thread
                // holds synchronized(game) for whole frames; the
                // main-thread audio poll must never block on it.
                int hap = game.hapticEvent;
                if (hap != 0) {
                    game.hapticEvent = 0;
                    if (hap == 1) vibrate(18, 90);
                    else if (hap == 2) vibrate(220, 255);
                    else vibrate(30, 140);
                }
                GameState.Phase phase = game.phase;
                if (phase == GameState.Phase.INTRO) startIntro();
                else if (introPlaying) finishIntro();
                if (phase != lastPhase) {
                    if (phase == GameState.Phase.COUNTDOWN) calibPending = true;
                    lastPhase = phase;
                }
                boolean wantMusic = game.musicEnabled
                        && phase != GameState.Phase.SPLASH
                        && phase != GameState.Phase.INTRO;
                // v1.9.39: FINISH excluded — engine fades out quickly
                // on crossing the line instead of looping at the
                // frozen finish rpm (Justin: sound stuck after race).
                // Results/quit/menu transitions already stop it.
                boolean wantEngine = phase != GameState.Phase.PHOTO
                        && phase != GameState.Phase.REPLAY
                        && (phase == GameState.Phase.CINEMATIC
                        || phase == GameState.Phase.COUNTDOWN
                        || phase == GameState.Phase.RACE);
                if (audio.isInstrumental() != game.musicInstrumental) {
                    audio.setInstrumental(game.musicInstrumental);
                    if (musicOn) { audio.stopMusic(); musicOn = false; }
                }
                if (wantMusic && !musicOn) { audio.startMusic(); musicOn = true; }
                // Pause menu: music continues, ducked.
                audio.setMusicVolume(MusicModel.gainForPercent(
                        game.musicVolume)
                        * (phase == GameState.Phase.PAUSED ? 0.4f : 1f));
                if (!wantMusic && musicOn) { audio.stopMusic(); musicOn = false; }
                if (wantEngine && !engineOn) { audio.startEngine(); engineOn = true; }
                if (!wantEngine && engineOn) { audio.stopEngine(); engineOn = false; }
                // Now-playing: surface rotation visibly (v1.9.12).
                int mt = audio.currentMusicTrack();
                if (wantMusic && mt != game.musicTrackIdx) {
                    game.musicTrackIdx = mt;
                    game.musicTitleTimer = 4f;
                }
                if (game.musicTitleTimer > 0f)
                    game.musicTitleTimer -= 0.033f;
                game.musicGuardTripped = audio.isMusicGuardTripped();
                if (engineOn) {
                    audio.setGeneration(game.gen);
                    audio.setExhaust(game.exhaust);
                    audio.update(game.rpm, game.throttle, game.gear,
                            game.speedKmh(),
                            game.weather == GameState.Weather.RAIN,
                            game.nearestRivalCached, 0.5f);
                    audio.kerbRumble(game.offTrack
                            && Math.abs(game.speed) > 8f);
                    audio.updateFx(game.audioBrake, game.audioSlip,
                            game.audioRearSlip, game.audioSurface);
                }
            } catch (Exception ignored) {}
            handler.postDelayed(this, 33);
        }
    };

    // ---------------------------------------------------------------- sensors
    @Override protected void onResume() {
        super.onResume();
        glView.onResume();
        if (introPlaying && introVideo != null) {
            try { introVideo.start(); } catch (Exception ignored) {}
        }
        hideSystemUi();
        if (sensorManager != null && gravitySensor != null) {
            sensorManager.registerListener(this, gravitySensor, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    @Override protected void onPause() {
        super.onPause();
        glView.onPause();
        if (introPlaying && introVideo != null) {
            try { introVideo.pause(); } catch (Exception ignored) {}
        }
        if (sensorManager != null) sensorManager.unregisterListener(this);
        synchronized (game) {
            if (game.phase == GameState.Phase.RACE) game.phase = GameState.Phase.PAUSED;
        }
        if (audio != null) {
            audio.stopMenuMusic(); musicOn = false;
            audio.stopEngine(); engineOn = false;
        }
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(audioLoop);
        try {
            if (introVideo != null) introVideo.stopPlayback();
        } catch (Exception ignored) {}
        if (audio != null) audio.release();
        super.onDestroy();
    }

    public void onSensorChanged(SensorEvent e) {
        float a = 0.22f; // low-pass
        if (!haveGravity) {
            gravX = e.values[0]; gravY = e.values[1]; gravZ = e.values[2];
            haveGravity = true;
        } else {
            gravX += (e.values[0] - gravX) * a;
            gravY += (e.values[1] - gravY) * a;
            gravZ += (e.values[2] - gravZ) * a;
        }
        // Gravity direction in device xy-plane; steering tilt rotates it.
        float angle = (float) Math.atan2(gravY, gravX);
        if (calibPending) {
            calibAngle = angle;
            calibPending = false;
            synchronized (game) { game.gyroCalibrated = true; }
        }
        float diff = angle - calibAngle;
        while (diff > Math.PI) diff -= 2 * Math.PI;
        while (diff < -Math.PI) diff += 2 * Math.PI;
        // ~34 degrees of phone tilt = full lean. Sign verified on Justin's
        // Pixel 9 Pro Fold (v1 was backwards): diff positive when the phone
        // is tilted right in landscape, and GameState lean positive = right,
        // so no negation here. Drag-right and D/right key also give +lean.
        float lean = GameState.clamp(
                diff / 0.60f * game.gyroSensitivity, -1f, 1f);
        if (Math.abs(lean) < game.gyroDeadzone) lean = 0f;
        synchronized (game) {
            if (game.gyroEnabled) game.gyroLean = lean;
            else game.gyroLean = 0f;
        }
    }

    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    // --------------------------------------------------------------- keyboard
    @Override public boolean onKeyDown(int keyCode, KeyEvent e) {
        synchronized (game) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_W:
                    game.throttle = 1f; return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_S:
                    game.brake = 1f; return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_A:
                    game.dragLean = -1f; return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_D:
                    game.dragLean = 1f; return true;
                case KeyEvent.KEYCODE_E: case KeyEvent.KEYCODE_BUTTON_R1:
                    game.shift(true); return true;
                case KeyEvent.KEYCODE_Q: case KeyEvent.KEYCODE_BUTTON_L1:
                    game.shift(false); return true;
                case KeyEvent.KEYCODE_C:
                case KeyEvent.KEYCODE_BUTTON_Y:
                    game.cameraMode = (game.cameraMode + 1) % 3; return true;
                case KeyEvent.KEYCODE_BUTTON_X:
                    game.rewind(); return true;
                case KeyEvent.KEYCODE_BUTTON_START:
                    if (game.phase == GameState.Phase.RACE)
                        game.phase = GameState.Phase.PAUSED;
                    else if (game.phase == GameState.Phase.PAUSED)
                        game.phase = GameState.Phase.RACE;
                    return true;
                case KeyEvent.KEYCODE_BUTTON_A:
                    game.throttle = 1f; return true;
                case KeyEvent.KEYCODE_BUTTON_B:
                    game.brake = 1f; return true;
                case KeyEvent.KEYCODE_BACK:
                    if (game.phase == GameState.Phase.RACE) { game.phase = GameState.Phase.PAUSED; return true; }
                    if (game.phase == GameState.Phase.PAUSED) { onBackToMenu(); return true; }
                    break;
            }
        }
        return super.onKeyDown(keyCode, e);
    }

    @Override public boolean dispatchGenericMotionEvent(
            android.view.MotionEvent e) {
        if ((e.getSource() & android.view.InputDevice.SOURCE_JOYSTICK)
                == android.view.InputDevice.SOURCE_JOYSTICK
                && e.getAction()
                        == android.view.MotionEvent.ACTION_MOVE) {
            float stick = e.getAxisValue(
                    android.view.MotionEvent.AXIS_X);
            float rt = Math.max(e.getAxisValue(
                    android.view.MotionEvent.AXIS_RTRIGGER),
                    e.getAxisValue(android.view.MotionEvent.AXIS_GAS));
            float lt = Math.max(e.getAxisValue(
                    android.view.MotionEvent.AXIS_LTRIGGER),
                    e.getAxisValue(android.view.MotionEvent.AXIS_BRAKE));
            synchronized (game) {
                game.dragLean = Math.abs(stick) < 0.12f ? 0f
                        : GameState.clamp(stick
                                * game.controllerSensitivity, -1f, 1f);
                if (rt > 0.02f || lt > 0.02f) {
                    game.throttle = GameState.clamp(rt, 0f, 1f);
                    game.brake = GameState.clamp(lt, 0f, 1f);
                }
            }
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent e) {
        synchronized (game) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_W:
                    game.throttle = 0f; return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_S:
                    game.brake = 0f; return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_A:
                case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_D:
                    game.dragLean = 0f; return true;
            }
        }
        return super.onKeyUp(keyCode, e);
    }
}
