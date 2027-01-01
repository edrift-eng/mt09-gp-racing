package com.edrift.mt09gp.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure responsive menu geometry shared by drawing and touch (no Android
 * deps, so headless tests can assert bounds/overlap/hitboxes).
 *
 * v1.9.27: the old menu sized text from height alone (u = h/100) and
 * placed every control at once under decorative tabs. On the Fold's
 * near-square inner screen (2208x1840, aspect 1.2) that made text far
 * too wide for its buttons and everything overlapped. Now:
 *  - the font unit mu is aspect-aware (design width per breakpoint),
 *  - GARAGE / RACE / SETTINGS are real tabs showing separate content,
 *  - every rect comes from this one layout, drawn and hit-tested alike,
 *  - button labels are fitted to their rect (see HudView.button).
 * Race gameplay/HUD geometry is untouched.
 */
public final class MenuLayout {
    private MenuLayout() {}

    public static final int TAB_GARAGE = 0;
    public static final int TAB_RACE = 1;
    public static final int TAB_SETTINGS = 2;

    /** One computed menu layout for a view size. Rects {x,y,w,h} px. */
    public static final class Layout {
        public float w, h, aspect, mu;
        public boolean portrait;
        public float[] title, leftPanel, rightPanel, darkSide,
                variantCaption, nowPlaying, hint, mode, start;
        public final float[][] tabs = new float[3][];
        // GARAGE
        public final float[][] gens = new float[4][];
        public float[] genLabel, colourLabel, colourArea, colourName,
                riderLabel, exhaust, setup, variantBtn;
        public final float[][] riders = new float[10][];
        // RACE
        public final float[][] circuits = new float[8][];
        public float[] circuitLabel, circuitInfo, weather, ai,
                championship, more;
        // SETTINGS
        public float[] music, musicVol, engineVol, line, gyro, perf,
                settingsBtn, settingsHint;

        public float[] colourCell(int i, int n) {
            float cw = colourArea[2] / Math.max(1, n);
            return new float[]{colourArea[0] + i * cw, colourArea[1],
                    cw, colourArea[3]};
        }

        /** Interactive rects visible on a tab (for overlap tests). */
        public List<float[]> visibleRects(int tab) {
            List<float[]> out = new ArrayList<float[]>();
            for (float[] t : tabs) out.add(t);
            out.add(mode); out.add(start); out.add(variantCaption);
            if (tab == TAB_GARAGE) {
                for (float[] r : gens) out.add(r);
                for (float[] r : riders) out.add(r);
                out.add(exhaust); out.add(setup); out.add(variantBtn);
            } else if (tab == TAB_RACE) {
                for (float[] r : circuits) out.add(r);
                out.add(weather); out.add(ai);
                out.add(championship); out.add(more);
            } else {
                out.add(music); out.add(musicVol); out.add(engineVol);
                out.add(line); out.add(gyro); out.add(perf);
                out.add(settingsBtn);
            }
            return out;
        }
    }

    private static float[] r(float x, float y, float w, float h) {
        return new float[]{x, y, w, h};
    }

    /** Aspect-aware font unit: text must fit width, not just height. */
    public static float unit(float w, float h) {
        float aspect = w / Math.max(1f, h);
        float designW = aspect >= 1.7f ? 185f
                : aspect >= 1.25f ? 160f
                : aspect >= 1.0f ? 148f : 112f;
        return Math.min(h / 100f, w / designW);
    }

    public static Layout compute(float w, float h) {
        Layout L = new Layout();
        L.w = w; L.h = h;
        L.aspect = w / Math.max(1f, h);
        L.mu = unit(w, h);
        L.portrait = L.aspect < 1.0f;
        float mu = L.mu;
        float mx = Math.max(10f, w * 0.02f);
        float gap = 1.4f * mu;

        // Header: title left, tabs right (stacked in portrait).
        float headerH = L.portrait ? h * 0.155f : h * 0.115f;
        if (L.portrait) {
            L.title = r(mx, h * 0.015f, w - 2 * mx, h * 0.075f);
            float tw = (w - 2 * mx - 2 * gap) / 3f;
            for (int i = 0; i < 3; i++)
                L.tabs[i] = r(mx + i * (tw + gap), h * 0.095f, tw, h * 0.052f);
        } else {
            float titleW = w * (L.aspect >= 1.7f ? 0.44f : 0.40f);
            L.title = r(mx, h * 0.018f, titleW, headerH - h * 0.03f);
            float tabsX = mx + titleW + gap;
            float tw = (w - mx - tabsX - 2 * gap) / 3f;
            for (int i = 0; i < 3; i++)
                L.tabs[i] = r(tabsX + i * (tw + gap), h * 0.028f, tw,
                        h * 0.062f);
        }

        // Panels. Portrait: showcase strip above a full-width panel.
        float contentTop = headerH + h * 0.012f;
        float bottomY = h * 0.852f, bottomH = h * 0.112f;
        float panelBottom = bottomY - h * 0.014f;
        float leftW;
        if (L.portrait) {
            leftW = w - 2 * mx;
            float showTop = contentTop;
            contentTop = h * 0.345f;
            L.rightPanel = r(mx, showTop, leftW, contentTop - showTop - h * 0.01f);
            L.darkSide = r(mx + leftW * 0.30f, showTop,
                    leftW * 0.40f, h * 0.085f);
            L.variantCaption = r(mx, showTop + h * 0.092f, leftW, h * 0.062f);
            L.nowPlaying = r(mx, panelBottom - h * 0.001f, leftW, 1f);
            L.hint = r(mx, bottomY + bottomH + h * 0.004f, leftW, h * 0.026f);
        } else {
            float frac = L.aspect >= 1.7f ? 0.545f
                    : L.aspect >= 1.25f ? 0.575f : 0.60f;
            leftW = w * frac;
            float rx = mx + leftW + gap * 1.5f;
            float rw = w - mx - rx;
            L.rightPanel = r(rx, contentTop, rw, panelBottom - contentTop);
            L.darkSide = r(rx, contentTop, rw, h * 0.125f);
            L.variantCaption = r(rx, contentTop + h * 0.132f, rw, h * 0.075f);
            L.nowPlaying = r(rx, panelBottom - h * 0.038f, rw, h * 0.034f);
            L.hint = r(rx, bottomY, rw, bottomH);
        }
        L.leftPanel = r(mx, contentTop, leftW, panelBottom - contentTop);

        // Bottom bar: MODE + START always reachable on every tab.
        float modeW = leftW * 0.36f;
        L.mode = r(mx, bottomY, modeW, bottomH);
        L.start = r(mx + modeW + gap, bottomY, leftW - modeW - gap, bottomH);

        // Inner content grid.
        float ix = mx + 2.2f * mu;
        float iw = leftW - 4.4f * mu;
        float iy = contentTop + 1.6f * mu;
        float ih = panelBottom - contentTop - 3.2f * mu;
        // Row cursor in fractions of inner height; rows never overlap.
        // GARAGE ------------------------------------------------------------
        float y = 0f;
        L.genLabel = r(ix, iy + y * ih, iw, ih * 0.055f); y += 0.062f;
        grid(L.gens, ix, iy + y * ih, iw, ih * 0.135f, 4, gap); y += 0.152f;
        L.colourLabel = r(ix, iy + y * ih, iw, ih * 0.055f); y += 0.062f;
        L.colourArea = r(ix, iy + y * ih, iw, ih * 0.115f); y += 0.128f;
        L.colourName = r(ix, iy + y * ih, iw, ih * 0.058f); y += 0.072f;
        L.riderLabel = r(ix, iy + y * ih, iw, ih * 0.055f); y += 0.062f;
        grid(L.riders, ix, iy + y * ih, iw, ih * 0.150f, 10, gap * 0.6f);
        y += 0.168f;
        L.exhaust = r(ix, iy + y * ih, iw, ih * 0.105f); y += 0.122f;
        float half = (iw - gap) / 2f;
        L.setup = r(ix, iy + y * ih, half, ih * 0.105f);
        L.variantBtn = r(ix + half + gap, iy + y * ih, half, ih * 0.105f);

        // RACE --------------------------------------------------------------
        y = 0f;
        L.circuitLabel = r(ix, iy + y * ih, iw, ih * 0.055f); y += 0.062f;
        for (int i = 0; i < 8; i++) {
            float cw = (iw - 3 * gap) / 4f;
            L.circuits[i] = r(ix + (i % 4) * (cw + gap),
                    iy + (y + (i / 4) * 0.135f) * ih, cw, ih * 0.120f);
        }
        y += 0.285f;
        L.circuitInfo = r(ix, iy + y * ih, iw, ih * 0.058f); y += 0.075f;
        L.weather = r(ix, iy + y * ih, half, ih * 0.115f);
        L.ai = r(ix + half + gap, iy + y * ih, half, ih * 0.115f);
        y += 0.135f;
        L.championship = r(ix, iy + y * ih, half, ih * 0.115f);
        L.more = r(ix + half + gap, iy + y * ih, half, ih * 0.115f);
        y += 0.135f;
        // (remaining space is breathing room above MODE/START)

        // SETTINGS ----------------------------------------------------------
        y = 0f;
        L.music = r(ix, iy + y * ih, half, ih * 0.115f);
        L.musicVol = r(ix + half + gap, iy + y * ih, half, ih * 0.115f);
        y += 0.135f;
        L.engineVol = r(ix, iy + y * ih, half, ih * 0.115f);
        L.line = r(ix + half + gap, iy + y * ih, half, ih * 0.115f);
        y += 0.135f;
        L.gyro = r(ix, iy + y * ih, half, ih * 0.115f);
        L.perf = r(ix + half + gap, iy + y * ih, half, ih * 0.115f);
        y += 0.135f;
        L.settingsBtn = r(ix, iy + y * ih, iw, ih * 0.115f);
        y += 0.145f;
        L.settingsHint = r(ix, iy + y * ih, iw, ih * (1f - y));
        return L;
    }

    private static void grid(float[][] out, float x, float y, float w,
                             float h, int cols, float gap) {
        float cw = (w - (cols - 1) * gap) / cols;
        for (int i = 0; i < out.length; i++)
            out[i] = r(x + i * (cw + gap), y, cw, h);
    }

    // ------------------------------------------------------------ overlays
    /** Centred overlay panel (setup/settings/more/...), aspect-aware. */
    public static float[] overlayRect(float w, float h) {
        float aspect = w / Math.max(1f, h);
        float ow = aspect >= 1.7f ? w * 0.56f
                : aspect >= 1.0f ? w * 0.68f : w * 0.92f;
        return r((w - ow) / 2f, h * 0.09f, ow, h * 0.82f);
    }

    public static float[] overlayRow(float w, float h, int i, int rows) {
        float[] o = overlayRect(w, h);
        float mu = unit(w, h);
        float top = o[1] + o[3] * 0.20f;
        float avail = o[3] * 0.58f;
        float rh = avail / Math.max(1, rows);
        return r(o[0] + 3f * mu, top + i * rh, o[2] - 6f * mu,
                rh * 0.82f);
    }

    public static float[] overlayClose(float w, float h) {
        float[] o = overlayRect(w, h);
        float cw = Math.min(o[2] * 0.44f, unit(w, h) * 34f);
        return r((w - cw) / 2f, o[1] + o[3] * 0.875f, cw, o[3] * 0.095f);
    }

    /** Pause/finish/photo/replay panels: wider on square/portrait. */
    public static float[] dialogRect(float w, float h) {
        float aspect = w / Math.max(1f, h);
        float ow = aspect >= 1.7f ? w * 0.42f
                : aspect >= 1.0f ? w * 0.58f : w * 0.92f;
        return r((w - ow) / 2f, h * 0.14f, ow, h * 0.72f);
    }

    // ------------------------------------------------------------- hit test
    public static boolean in(float x, float y, float[] rect) {
        return rect != null && x >= rect[0] && x <= rect[0] + rect[2]
                && y >= rect[1] && y <= rect[1] + rect[3];
    }

    private static boolean inHit(float x, float y, float[] rect, float w,
                                 float h) {
        float px = Math.min(14f, w * 0.008f), py = Math.min(10f, h * 0.006f);
        return x >= rect[0] - px && x <= rect[0] + rect[2] + px
                && y >= rect[1] - py && y <= rect[1] + rect[3] + py;
    }

    // Legacy accessors (kept for existing callers/tests; new positions).
    public static float[] exhaustRect(float w, float h) {
        return compute(w, h).exhaust;
    }
    public static float[] aiRect(float w, float h) { return compute(w, h).ai; }
    public static float[] musicRect(float w, float h) {
        return compute(w, h).music;
    }
    public static float[] musicVolRect(float w, float h) {
        return compute(w, h).musicVol;
    }
    public static float[] engineVolRect(float w, float h) {
        return compute(w, h).engineVol;
    }
    public static float[] lineRect(float w, float h) {
        return compute(w, h).line;
    }
    public static float[] variantRect(float w, float h) {
        return compute(w, h).variantCaption;
    }
    public static boolean exhaustHit(float x, float y, float w, float h) {
        return inHit(x, y, exhaustRect(w, h), w, h);
    }
    public static boolean aiHit(float x, float y, float w, float h) {
        return inHit(x, y, aiRect(w, h), w, h);
    }
    public static boolean musicHit(float x, float y, float w, float h) {
        return inHit(x, y, musicRect(w, h), w, h);
    }
    public static boolean musicVolHit(float x, float y, float w, float h) {
        return inHit(x, y, musicVolRect(w, h), w, h);
    }
    public static boolean engineVolHit(float x, float y, float w, float h) {
        return inHit(x, y, engineVolRect(w, h), w, h);
    }
    public static boolean lineHit(float x, float y, float w, float h) {
        return inHit(x, y, lineRect(w, h), w, h);
    }
    public static boolean variantHit(float x, float y, float w, float h) {
        return inHit(x, y, variantRect(w, h), w, h);
    }

    /** Drag-to-orbit zone on the showcase bike, buttons excluded. */
    public static boolean showcaseDrag(float x, float y, float w, float h) {
        Layout L = compute(w, h);
        if (in(x, y, L.variantCaption) || in(x, y, L.darkSide)) return false;
        if (L.portrait)
            return in(x, y, L.rightPanel);
        return x > L.leftPanel[0] + L.leftPanel[2]
                && y > L.leftPanel[1] && y < L.mode[1];
    }

    /** Approx bold text width for tests/proof renders (px). */
    public static float estTextWidth(String s, float size) {
        return s.length() * size * 0.60f;
    }

    /** Font size that fits label into rect width at base size. */
    public static float fitSize(String s, float base, float rectW) {
        float est = estTextWidth(s, base);
        float avail = Math.max(10f, rectW * 0.92f);
        return est > avail ? base * avail / est : base;
    }
}
