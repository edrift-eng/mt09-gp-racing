package com.edrift.mt09gp.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import com.edrift.mt09gp.game.ClusterState;
import java.util.Locale;

/** High-detail animated cluster faces per generation, drawn from
 *  Justin's Gen1-4 cluster reference chart. One shared bitmap feeds
 *  both the 3D dash texture and the HUD top-right cluster. */
public final class ClusterPainter {
    public static final int W = 640, H = 400;
    public static Bitmap bitmap;
    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG);

    private ClusterPainter() {}

    public static synchronized Bitmap ensure() {
        if (bitmap == null)
            bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        return bitmap;
    }

    public static synchronized void paint(int gen, ClusterState s) {
        Canvas c = new Canvas(ensure());
        float b = s.brightness;
        if (gen == 1) gen1(c, s, b, false);
        else if (gen == 2) gen1(c, s, b, true); // v1.9.7: identical
        // to Gen1, colours inverted (Justin)
        else if (gen == 3) gen3(c, s, b);
        else gen4(c, s, b);
        // glass reflection sweep
        P.setStyle(Paint.Style.FILL);
        P.setColor(Color.argb(26, 255, 255, 255));
        android.graphics.Path gl = new android.graphics.Path();
        gl.moveTo(W * 0.55f, 0); gl.lineTo(W * 0.78f, 0);
        gl.lineTo(W * 0.45f, H); gl.lineTo(W * 0.30f, H); gl.close();
        c.drawPath(gl, P);
        if (s.shiftFlash) {
            P.setColor(Color.argb(70, 255, 40, 30));
            c.drawRect(0, 0, W, H, P);
        }
    }

    private static int dim(int argb, float b) {
        return Color.argb(Color.alpha(argb),
                (int) (Color.red(argb) * b), (int) (Color.green(argb) * b),
                (int) (Color.blue(argb) * b));
    }

    private static void text(Canvas c, String t, float x, float y,
                             float size, int col, Paint.Align a, boolean bold) {
        P.setStyle(Paint.Style.FILL);
        P.setColor(col); P.setTextSize(size); P.setTextAlign(a);
        P.setFakeBoldText(bold);
        c.drawText(t, x, y, P);
        P.setFakeBoldText(false);
    }

    private static void telltales(Canvas c, ClusterState s, float x,
                                  float y, float dy, float r, boolean left) {
        // columns of round telltales like the chart housings
        int[] cols = {0xFF35E065, 0xFFF59A16, 0xFF35B6C9, 0xFFFF2015,
                0xFFF59A16};
        boolean[] on = left
                ? new boolean[]{s.neutral, s.indL, s.highBeam, s.oil, s.tc}
                : new boolean[]{s.neutral, s.indR, s.abs, s.engine, s.qs};
        for (int i = 0; i < 5; i++) {
            P.setStyle(Paint.Style.FILL);
            P.setColor(on[i] ? cols[i] : 0xFF2A3138);
            c.drawCircle(x, y + i * dy, r, P);
        }
    }

    private static void arcTacho(Canvas c, ClusterState s, float cx,
                                 float cy, float rx, float ry, int lit,
                                 int dimCol, boolean numbers) {
        int n = 28;
        for (int i = 0; i < n; i++) {
            float f = i / (float) (n - 1);
            double a = Math.toRadians(180 - f * 180);
            float x = cx + (float) Math.cos(a) * rx;
            float y = cy - (float) Math.sin(a) * ry;
            P.setStyle(Paint.Style.FILL);
            P.setColor(f <= s.rpmFrac
                    ? (f > 0.85f ? 0xFFFF2015 : f > 0.7f ? 0xFFFFC400 : lit)
                    : dimCol);
            c.drawRect(x - 5, y - 9, x + 5, y + 9, P);
        }
        if (numbers) for (int i = 0; i <= 12; i += 2) {
            float f = i / 12f;
            double a = Math.toRadians(180 - f * 180);
            text(c, String.valueOf(i),
                    cx + (float) Math.cos(a) * (rx - 34),
                    cy - (float) Math.sin(a) * (ry - 26) + 8,
                    24, 0xFF9FB4C4, Paint.Align.CENTER, false);
        }
    }

    private static String clock(ClusterState s) {
        return String.format(Locale.US, "%d:%02d",
                s.clockMin / 60, s.clockMin % 60);
    }

    private static void fuelBar(Canvas c, ClusterState s, float x, float y,
                                float w, int col) {
        text(c, "E", x - 6, y + 8, 22, col, Paint.Align.RIGHT, false);
        for (int i = 0; i < 8; i++) {
            P.setStyle(Paint.Style.FILL);
            P.setColor(i / 8f < s.fuelFrac ? col : 0xFF39424C);
            c.drawRect(x + i * (w / 8f), y - 8, x + (i + 1) * (w / 8f) - 4,
                    y + 8, P);
        }
        text(c, "F", x + w + 8, y + 8, 22, col, Paint.Align.LEFT, false);
    }

    /** Gen1 housing outline (normalised), shared shape with the 3D
     *  housing/bezel: asymmetric offset LCD, slanted right edge. */
    public static final float[][] GEN1_OUTLINE = {
            {0.02f, 0.80f}, {0.10f, 0.03f}, {0.71f, 0.03f},
            {0.98f, 0.34f}, {0.90f, 0.97f}, {0.29f, 0.97f}};

    /** Gen1 asymmetric offset monochrome LCD, light face, bar tacho.
     *  Face is masked to the irregular housing outline (transparent
     *  corners), not a rectangle, in HUD and 3D dash alike.
     *  v1.9.7 (Justin): Gen2 uses this identical face/layout with
     *  colours inverted — black background, light text/graphics. */
    private static void gen1(Canvas c, ClusterState s, float b,
                             boolean inverted) {
        int bg = inverted ? 0xFF05070A : 0xFFD8DEDA;
        int ink = inverted ? 0xFFF2F7FA : 0xFF14181C;      // main text
        int ink2 = inverted ? 0xFFD7E4EE : 0xFF22282E;     // secondary
        int ink3 = inverted ? 0xFF9FB4C4 : 0xFF3A444C;     // labels
        int tachoLit = inverted ? 0xFFF2F7FA : 0xFF22282E;
        int tachoDim = inverted ? 0xFF39424C : 0xFFAEB8B2;
        int redline = inverted ? 0xFFFF2015 : 0xFFC81E14;
        int neutral = inverted ? 0xFF35E065 : 0xFF1E9E4A;
        c.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR);
        Path clip = new Path();
        for (int i = 0; i < GEN1_OUTLINE.length; i++) {
            float x = GEN1_OUTLINE[i][0] * W, y = GEN1_OUTLINE[i][1] * H;
            if (i == 0) clip.moveTo(x, y); else clip.lineTo(x, y);
        }
        clip.close();
        c.save();
        c.clipPath(clip);
        c.drawColor(dim(bg, b));
        telltales(c, s, 62, 74, 56, 16, true);
        telltales(c, s, W - 70, 74, 56, 16, false);
        // diagonal bar tacho across the top
        for (int i = 0; i < 24; i++) {
            float f = i / 23f;
            float x = 104 + i * 17.5f, y = 100 - i * 1.4f;
            P.setStyle(Paint.Style.FILL);
            P.setColor(f <= s.rpmFrac
                    ? (f > 0.85f ? redline : tachoLit) : tachoDim);
            c.drawRect(x, y - 14 - i * 0.7f, x + 14, y + 14, P);
        }
        text(c, "x1000r/min", 112, 146, 24, ink3, Paint.Align.LEFT, false);
        text(c, String.format(Locale.US, "%.0f", s.speedKmh), 330, 262, 128,
                ink, Paint.Align.CENTER, true);
        text(c, "km/h", 430, 262, 28, ink3, Paint.Align.LEFT, false);
        // gear box right
        P.setStyle(Paint.Style.STROKE); P.setStrokeWidth(5);
        P.setColor(ink2);
        c.drawRect(472, 152, 548, 264, P);
        text(c, s.gearText, 510, 244, 92,
                s.neutral ? neutral : ink, Paint.Align.CENTER, true);
        fuelBar(c, s, 110, 322, 170, ink2);
        text(c, String.format(Locale.US, "ODO %.0f", s.odoKm), 330, 330, 30,
                ink2, Paint.Align.CENTER, false);
        text(c, clock(s), 520, 330, 34, ink2, Paint.Align.CENTER, true);
        text(c, String.format(Locale.US, "TRIP %.1f  %.0f°C", s.tripKm, s.tempC),
                330, 372, 27, ink3, Paint.Align.CENTER, false);
        c.restore();
    }

    /** Gen3 compact 3.5in TFT, mode/IMU row. */
    private static void gen3(Canvas c, ClusterState s, float b) {
        c.drawColor(dim(0xFF0A1018, b));
        telltales(c, s, 40, 70, 58, 16, true);
        telltales(c, s, W - 40, 70, 58, 16, false);
        arcTacho(c, s, 320, 212, 225, 145, 0xFF35E0C8, 0xFF22303E, true);
        text(c, String.format(Locale.US, "%.0f", s.speedKmh), 292, 256, 118,
                0xFFF2F7FA, Paint.Align.CENTER, true);
        text(c, "km/h", 404, 256, 26, 0xFF9FB4C4, Paint.Align.LEFT, false);
        text(c, s.gearText, 512, 252, 104,
                s.neutral ? 0xFF35E065 : 0xFFF2F7FA, Paint.Align.CENTER, true);
        String[] modes = {"D-MODE", "TCS", "SCS", "LIF"};
        for (int i = 0; i < 4; i++) {
            float x = 92 + i * 118f;
            P.setStyle(Paint.Style.FILL);
            P.setColor(i == s.rideMode ? 0xFF1D5FA8 : 0xFF16222E);
            c.drawRoundRect(new RectF(x - 52, 292, x + 52, 336), 8, 8, P);
            text(c, modes[i], x, 324, 27, 0xFFEAF3FA, Paint.Align.CENTER, true);
        }
        text(c, String.format(Locale.US, "LEAN %.0f°", Math.abs(s.leanDeg)),
                150, 378, 28, 0xFF35E0C8, Paint.Align.CENTER, false);
        fuelBar(c, s, 270, 370, 210, 0xFFD7E4EE);
        text(c, clock(s), 552, 378, 30, 0xFFD7E4EE, Paint.Align.CENTER, true);
    }

    /** Gen4 5in TFT, status bar + ride-mode row. */
    private static void gen4(Canvas c, ClusterState s, float b) {
        c.drawColor(dim(0xFF0A1018, b));
        telltales(c, s, 32, 84, 56, 16, true);
        telltales(c, s, W - 32, 84, 56, 16, false);
        text(c, clock(s), 86, 40, 28, 0xFFD7E4EE, Paint.Align.LEFT, true);
        text(c, s.yamt ? "Y-AMT AUTO" : "YRC", 320, 40, 28,
                s.yamt ? 0xFFFFC400 : 0xFF35E0C8,
                Paint.Align.CENTER, true);
        if (s.yamt) {
            P.setStyle(Paint.Style.FILL); P.setColor(0xFF1D5FA8);
            c.drawRoundRect(new RectF(468, 262, 556, 292), 8, 8, P);
            text(c, "AT", 512, 286, 26, 0xFFFFFFFF,
                    Paint.Align.CENTER, true);
        }
        text(c, "▂▄▆  ▭", 470, 40, 26, 0xFF9FB4C4, Paint.Align.LEFT, false);
        arcTacho(c, s, 320, 215, 235, 140, 0xFF35E0C8, 0xFF22303E, true);
        text(c, String.format(Locale.US, "%.0f", s.speedKmh), 292, 262, 116,
                0xFFF2F7FA, Paint.Align.CENTER, true);
        text(c, "km/h", 404, 262, 26, 0xFF9FB4C4, Paint.Align.LEFT, false);
        text(c, s.gearText, 512, 258, 102,
                s.neutral ? 0xFF35E065 : 0xFFF2F7FA, Paint.Align.CENTER, true);
        String[] modes = {"SPORT", "STREET", "RAIN", "CUSTOM"};
        for (int i = 0; i < 4; i++) {
            float x = 92 + i * 118f;
            P.setStyle(Paint.Style.FILL);
            P.setColor(i == s.rideMode ? 0xFF1D5FA8 : 0xFF16222E);
            c.drawRoundRect(new RectF(x - 54, 296, x + 54, 340), 8, 8, P);
            text(c, modes[i], x, 328, 26, 0xFFEAF3FA, Paint.Align.CENTER, true);
        }
        text(c, String.format(Locale.US, "IMU LEAN %.0f°  TC %s",
                Math.abs(s.leanDeg), s.tc ? "!" : "OK"),
                190, 382, 27, 0xFF35E0C8, Paint.Align.CENTER, false);
        fuelBar(c, s, 380, 374, 170, 0xFFD7E4EE);
    }
}
