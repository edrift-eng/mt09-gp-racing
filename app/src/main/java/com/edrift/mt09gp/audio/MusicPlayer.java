package com.edrift.mt09gp.audio;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import java.util.Random;

/**
 * Packaged Eurobeat soundtrack playback (v1.9.13).
 *
 * The four tracks are finished audio files rendered offline
 * (tools/music/render_soundtrack.py) and shipped as OGG assets; this
 * player streams them with {@link MediaPlayer} (hardware decode, near
 * zero CPU) instead of synthesising music on the fly. Two players
 * crossfade at track boundaries, rotation is shuffled with no immediate
 * repeat, and every failure is silent (fail-soft: engine audio and the
 * game keep running if an asset is missing or decode fails).
 *
 * v1.9.19: every player is setLooping(true) as a safety net, so a
 * song can never simply complete and leave silence mid-race -- if a
 * crossfade tick is ever missed (stall, duration query failure), the
 * current track loops seamlessly until rotation resumes.
 */
public final class MusicPlayer {
    public volatile boolean instrumental = false;
    private static final long TICK_MS = 50;
    private static final int CROSSFADE_MS = 2200;

    private final Context appContext;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private MediaPlayer current;
    private MediaPlayer next;
    private int currentTrack = -1;
    private int nextTrack = -1;
    private boolean wantPlay;
    private boolean released;
    private boolean failed;
    private float targetGain = 0.7f;
    private float gain;          // smoothed gain applied to current
    private float fade;          // 0..1 crossfade progress, <0 = none
    private boolean ticking;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            ticking = false;
            if (released) return;
            step();
            if (wantPlay || gain > 0.001f || fade >= 0f) {
                ticking = true;
                handler.postDelayed(this, TICK_MS);
            }
        }
    };

    public MusicPlayer(Context ctx) {
        appContext = ctx == null ? null : ctx.getApplicationContext();
    }

    public synchronized int currentTrack() { return currentTrack; }
    public synchronized boolean isFailed() { return failed; }

    /** Target linear gain 0..1 (volume x ducking, computed by caller). */
    public synchronized void setTargetGain(float g) {
        if (Float.isNaN(g) || Float.isInfinite(g)) g = 0f;
        targetGain = Math.max(0f, Math.min(1f, g));
        ensureTicking();
    }

    public synchronized void start() {
        if (released || failed || appContext == null) return;
        wantPlay = true;
        if (current == null) {
            int first = MusicModel.nextTrack(currentTrack, random.nextFloat());
            current = createPlayer(first);
            if (current != null) currentTrack = first;
        } else {
            try { if (!current.isPlaying()) current.start(); }
            catch (Throwable ignored) { fail(); }
        }
        ensureTicking();
    }

    /** Fade out and pause (resume keeps the same track). */
    public synchronized void stop() {
        wantPlay = false;
        ensureTicking();
    }

    public synchronized void release() {
        released = true;
        wantPlay = false;
        handler.removeCallbacks(tick);
        ticking = false;
        releasePlayer(current); current = null;
        releasePlayer(next); next = null;
    }

    // ------------------------------------------------------------ internals
    private void ensureTicking() {
        if (!ticking && !released) {
            ticking = true;
            handler.postDelayed(tick, TICK_MS);
        }
    }

    private void fail() {
        failed = true;
        releasePlayer(current); current = null;
        releasePlayer(next); next = null;
    }

    private MediaPlayer createPlayer(final int trackIdx) {
        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            AssetFileDescriptor afd = appContext.getAssets()
                    .openFd(instrumental
                            ? "music/track" + trackIdx + "_inst.ogg"
                            : MusicModel.TRACKS[trackIdx].assetPath);
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(),
                    afd.getLength());
            afd.close();
            mp.setLooping(true); // v1.9.19: never end mid-race
            mp.setVolume(0f, 0f);
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer p, int what, int extra) {
                    synchronized (MusicPlayer.this) { fail(); }
                    return true;
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer p) {
                    synchronized (MusicPlayer.this) {
                        // Crossfade normally starts before completion; if
                        // we still get here, rotate immediately.
                        if (p == current && wantPlay && fade < 0f) beginCrossfade();
                    }
                }
            });
            mp.prepareAsync();
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) {
                    synchronized (MusicPlayer.this) {
                        if (released || failed) return;
                        if (wantPlay || p == next) {
                            try { p.start(); } catch (Throwable ignored) { fail(); }
                        }
                        ensureTicking();
                    }
                }
            });
            return mp;
        } catch (Throwable t) {
            try { mp.release(); } catch (Throwable ignored) {}
            failed = true;
            return null;
        }
    }

    private void beginCrossfade() {
        if (next != null || current == null) return;
        nextTrack = MusicModel.nextTrack(currentTrack, random.nextFloat());
        next = createPlayer(nextTrack);
        if (next == null) {
            // v1.9.19: a failed next-track create must not kill the
            // soundtrack -- the current track is looping, so clear
            // the failure latch and retry rotation next loop.
            failed = false;
            nextTrack = -1;
            return;
        }
        fade = 0f;
        ensureTicking();
    }

    private synchronized void step() {
        if (failed || current == null) return;
        float goal = wantPlay ? targetGain : 0f;
        gain += (goal - gain) * 0.18f;
        if (!wantPlay && gain < 0.002f) {
            gain = 0f;
            try { if (current.isPlaying()) current.pause(); }
            catch (Throwable ignored) {}
            if (next != null) { releasePlayer(next); next = null; fade = -1f; }
            applyVolumes();
            return;
        }
        // Start crossfade near the end of the current track.
        if (wantPlay && fade < 0f) {
            try {
                // Safety net: if playback ever stops while music is
                // wanted (completion without looping, decoder hiccup),
                // restart instead of leaving silence.
                if (!current.isPlaying()) current.start();
                int dur = current.getDuration();
                int pos = current.getCurrentPosition();
                if (dur > 0 && pos > 0 && dur - pos <= CROSSFADE_MS)
                    beginCrossfade();
            } catch (Throwable ignored) {}
        }
        if (fade >= 0f && next != null) {
            fade += TICK_MS / (float) CROSSFADE_MS;
            if (fade >= 1f) {
                releasePlayer(current);
                current = next; next = null;
                currentTrack = nextTrack; nextTrack = -1;
                fade = -1f;
            }
        }
        applyVolumes();
    }

    private void applyVolumes() {
        try {
            if (current != null) {
                float g = fade >= 0f ? gain * (1f - fade) : gain;
                current.setVolume(g, g);
            }
            if (next != null && fade >= 0f) {
                float g = gain * fade;
                next.setVolume(g, g);
            }
        } catch (Throwable ignored) {}
    }

    private static void releasePlayer(MediaPlayer mp) {
        if (mp == null) return;
        try { mp.stop(); } catch (Throwable ignored) {}
        try { mp.release(); } catch (Throwable ignored) {}
    }
}
