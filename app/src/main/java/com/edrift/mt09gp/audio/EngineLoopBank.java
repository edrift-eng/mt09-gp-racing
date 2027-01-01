package com.edrift.mt09gp.audio;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Process;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;

/**
 * Packaged engine/exhaust loops (v1.9.15): offline-rendered OGG files
 * in assets/engine (3 exhausts x 5 RPM layers x 3 load layers, decel
 * pops, downshift blips, starter), decoded once on a background
 * thread into float arrays. Playback is then pure interpolation +
 * crossfade in AudioEngine's render thread (near-zero CPU, no
 * on-the-fly engine synthesis). Any decode failure leaves the bank
 * not-ready and AudioEngine falls back to its synth engine.
 * Original synthesis; no sampled/copied audio.
 */
public final class EngineLoopBank {

    public static final int FILE_SAMPLE_RATE = 44100;

    // [exhaust][layer][load] mono float loops, null until decoded.
    private final float[][][][] loops = new float[3][5][3][];
    private final float[][][] pops = new float[3][3][];
    private final float[][] blips = new float[3][];
    // v1.9.18 packaged FX: crash variants + brake/traction/tyre loops.
    private final float[][] crashes = new float[3][];
    private final float[][] fxLoops = new float[FxAudioModel.LOOP_COUNT][];
    private volatile float[] starter;
    private volatile boolean released;
    private volatile boolean failed;

    public EngineLoopBank(Context ctx) {
        if (ctx == null) {
            failed = true;
            return;
        }
        final Context app = ctx.getApplicationContext() != null
                ? ctx.getApplicationContext() : ctx;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                decodeAll(app);
            }
        }, "mt09-engine-loops");
        t.setDaemon(true);
        t.start();
    }

    public boolean ready(int exhaust) {
        if (failed) return false;
        int e = EngineAudioModel.clampExhaust(exhaust);
        for (int r = 0; r < 5; r++)
            for (int l = 0; l < 3; l++)
                if (loops[e][r][l] == null) return false;
        return true;
    }

    public float[] loop(int exhaust, int layer, int load) {
        return loops[EngineAudioModel.clampExhaust(exhaust)][layer][load];
    }

    public float[] pop(int exhaust, int variant) {
        return pops[EngineAudioModel.clampExhaust(exhaust)][variant % 3];
    }

    public float[] blip(int exhaust) {
        return blips[EngineAudioModel.clampExhaust(exhaust)];
    }

    public float[] starter() {
        return starter;
    }

    /** Packaged crash one-shot by severity 0..2, or null. */
    public float[] crash(int severity) {
        return crashes[Math.max(0, Math.min(2, severity))];
    }

    /** Packaged FX loop (FxAudioModel.LOOP_*), or null. */
    public float[] fxLoop(int loop) {
        return fxLoops[Math.max(0,
                Math.min(FxAudioModel.LOOP_COUNT - 1, loop))];
    }

    public void release() {
        released = true;
    }

    private void decodeAll(Context app) {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
        } catch (Throwable ignored) {
        }
        try {
            // Starter + pops/blips first (small, audible early), then loops.
            starter = decode(app, "engine/starter.ogg");
            for (int s = 0; s < 3 && !released; s++) {
                crashes[s] = decode(app, FxAudioModel.crashPath(s));
            }
            for (int l = 0; l < FxAudioModel.LOOP_COUNT && !released; l++) {
                fxLoops[l] = decode(app, FxAudioModel.loopPath(l));
            }
            for (int e = 0; e < 3 && !released; e++) {
                for (int v = 0; v < 3; v++) {
                    pops[e][v] = decode(app,
                            EngineAudioModel.packagedPopPath(e, v));
                }
                blips[e] = decode(app, EngineAudioModel.packagedBlipPath(e));
            }
            for (int e = 0; e < 3 && !released; e++) {
                for (int r = 0; r < 5 && !released; r++) {
                    for (int l = 0; l < 3 && !released; l++) {
                        loops[e][r][l] = decode(app,
                                EngineAudioModel.packagedLoopPath(e, r, l));
                    }
                }
            }
        } catch (Throwable ignored) {
            failed = true; // synth fallback stays in charge
        }
    }

    /** Decode one OGG asset to mono float samples, or null on failure. */
    private float[] decode(Context app, String assetPath) {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        File tmp = null;
        try {
            try {
                AssetFileDescriptor afd = app.getAssets().openFd(assetPath);
                extractor.setDataSource(afd.getFileDescriptor(),
                        afd.getStartOffset(), afd.getLength());
                afd.close();
            } catch (Throwable compressed) {
                // Asset stored compressed: copy to cache and decode file.
                tmp = new File(app.getCacheDir(),
                        assetPath.replace('/', '_'));
                if (!tmp.isFile() || tmp.length() == 0) {
                    InputStream in = app.getAssets().open(assetPath);
                    FileOutputStream out = new FileOutputStream(tmp);
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.close();
                    in.close();
                }
                extractor.setDataSource(tmp.getAbsolutePath());
            }
            int track = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    format = f;
                    break;
                }
            }
            if (track < 0 || format == null) return null;
            extractor.selectTrack(track);
            int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                    ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
            codec = MediaCodec.createDecoderByType(
                    format.getString(MediaFormat.KEY_MIME));
            codec.configure(format, null, null, 0);
            codec.start();
            ArrayList<float[]> chunks = new ArrayList<float[]>();
            int total = 0;
            boolean inputDone = false;
            boolean outputDone = false;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long deadline = System.currentTimeMillis() + 15000;
            while (!outputDone && !released
                    && System.currentTimeMillis() < deadline) {
                if (!inputDone) {
                    int inIdx = codec.dequeueInputBuffer(10000);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = codec.getInputBuffer(inIdx);
                        int size = extractor.readSampleData(inBuf, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size,
                                    extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int outIdx = codec.dequeueOutputBuffer(info, 10000);
                if (outIdx >= 0) {
                    ByteBuffer outBuf = codec.getOutputBuffer(outIdx);
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset);
                        outBuf.limit(info.offset + info.size);
                        int frames = info.size / (2 * channels);
                        float[] chunk = new float[frames];
                        for (int i = 0; i < frames; i++) {
                            int sum = 0;
                            for (int c = 0; c < channels; c++) {
                                sum += outBuf.getShort();
                            }
                            chunk[i] = sum / (32768f * channels);
                        }
                        chunks.add(chunk);
                        total += frames;
                    }
                    codec.releaseOutputBuffer(outIdx, false);
                    if ((info.flags
                            & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                }
            }
            if (total == 0) return null;
            float[] out = new float[total];
            int pos = 0;
            for (float[] chunk : chunks) {
                System.arraycopy(chunk, 0, out, pos, chunk.length);
                pos += chunk.length;
            }
            return out;
        } catch (Throwable ignored) {
            return null;
        } finally {
            try {
                if (codec != null) {
                    codec.stop();
                    codec.release();
                }
            } catch (Throwable ignored) {
            }
            try {
                extractor.release();
            } catch (Throwable ignored) {
            }
        }
    }
}
