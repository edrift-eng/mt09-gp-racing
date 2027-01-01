package com.edrift.mt09gp.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import com.edrift.mt09gp.R;
import com.edrift.mt09gp.bike.BikeFactory;
import com.edrift.mt09gp.game.GameState;
import com.edrift.mt09gp.game.TrackData;
import java.util.Locale;

/** Canvas overlay: splash, menus, HUD, clusters, touch controls. */
public final class HudView extends View {
    public interface Listener {
        void onStartRace();
        void onTrackChanged();
        void onBikeChanged();
        void onRiderChanged();
        void onBackToMenu();
        void onCalibrateGyro();
        void onExhaustChanged();
        void onMusicChanged();
        void onSettingsChanged();
        void onSavePhoto();
        void onShareGhost();
        void onImportGhost();
        void onShareResultCard();
        void onEventSelected();
    }

    private final GameState game;
    public Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float w, h, u; // unit = h/100
    private final Bitmap mtLogo; // Justin's supplied MT emblem + MT-09 wordmark
    private int showcasePointer = -1;
    private float showcaseLastX, showcaseLastMs;
    private long startMs = System.currentTimeMillis();
    private int menuTab = MenuLayout.TAB_RACE;
    private boolean showSetup = false, showSettings = false,
            showChampionship = false, showMore = false,
            showChallenges = false, showProgress = false,
            showLeaderboard = false, showEvents = false;
    private final String versionLabel;

    // touch state
    private int throttlePointer = -1, brakePointer = -1, dragPointer = -1;
    private float dragStartX, dragStartY, dragLastY;
    private boolean dragMoved;
    private final java.util.Map<Integer, String> buttonPointers = new java.util.HashMap<Integer, String>();

    public HudView(Context ctx, GameState game) {
        super(ctx);
        this.game = game;
        setFocusable(true);
        Bitmap logo = null;
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inScaled = false;
            logo = BitmapFactory.decodeResource(ctx.getResources(),
                    R.drawable.mt09_logo, opts);
        } catch (Exception ignored) {}
        mtLogo = logo;
        String v = "";
        try {
            v = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (Exception ignored) {}
        versionLabel = (v == null || v.length() == 0) ? "" : "v" + v;
    }

    private void drawVersion(Canvas c) {
        if (versionLabel.length() == 0) return;
        text(c, versionLabel, w - 2.5f * u, h - 2.2f * u, 3.0f * u,
                0xCCFFFFFF, Paint.Align.RIGHT, true, false);
    }

    @Override protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        w = nw; h = nh; u = h / 100f;
    }

    // --------------------------------------------------------------- drawing
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (w == 0) { w = getWidth(); h = getHeight(); u = h / 100f; }
        float t = (System.currentTimeMillis() - startMs) / 1000f;
        synchronized (game) {
            switch (game.phase) {
                case SPLASH: drawSplash(c, t); break;
                case INTRO: drawIntro(c); break;
                case MENU: drawMenu(c, t); break;
                case CINEMATIC: drawWeatherFx(c, t); drawCinematic(c); drawControls(c); break;
                case COUNTDOWN: drawWeatherFx(c, t); drawHud(c); drawCountdown(c); drawControls(c); break;
                case RACE: drawWeatherFx(c, t); drawHud(c); drawControls(c); break;
                case PAUSED: drawHud(c); drawPause(c); break;
                case FINISH: drawHud(c); drawFinish(c); break;
                case PHOTO: drawPhoto(c); break;
                case REPLAY: drawWeatherFx(c, t); drawHud(c); drawReplay(c); break;
            }
        }
        if (game.penaltyMessageTimer > 0 && game.penaltyMessage.length() > 0
                && w > 0) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xB3000000);
            c.drawRect(w * 0.28f, h * 0.30f, w * 0.72f, h * 0.42f, paint);
            text(c, game.penaltyMessage, w / 2, h * 0.375f, 5.2f * u,
                    0xFFFF5544, Paint.Align.CENTER, true, false);
            if (game.crashTimer > 0)
                text(c, String.format(java.util.Locale.US, "%.1f",
                        game.crashTimer), w / 2, h * 0.415f, 3.6f * u,
                        0xFFFFFFFF, Paint.Align.CENTER, true, false);
        }
        String diag = game.renderDiag;
        if (diag != null && diag.length() > 0 && w > 0) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xCC000000);
            c.drawRect(0, 0, w, u * 12f, paint);
            String d = diag.length() > 220 ? diag.substring(0, 220) : diag;
            int split = Math.min(d.length(), 105);
            text(c, d.substring(0, split), u * 2f, u * 3.6f, u * 2.4f,
                    0xFFFFCC66, Paint.Align.LEFT, false, false);
            if (d.length() > split)
                text(c, d.substring(split), u * 2f, u * 6.8f, u * 2.4f,
                        0xFFFFCC66, Paint.Align.LEFT, false, false);
            text(c, "Screenshot this if the game looks wrong",
                    u * 2f, u * 10.2f, u * 2.4f, 0xFFFFFFFF,
                    Paint.Align.LEFT, false, false);
        }
        postInvalidateDelayed(16);
    }


    /**
     * v1.9.29 screen weather (Justin): sparse rain droplets/streaks
     * on the lens in rain, subtle sun glare facing the sun when
     * sunny. Drawn UNDER the HUD/controls so nothing is obscured;
     * intensity caps live in WeatherFxModel. Deterministic drop
     * field (hash of index) animated by time + speed: drops drift
     * down at rest, streak sideways as airflow rises, and cycle so
     * the lens keeps clearing. ~34 tiny ovals max: negligible cost.
     */
    private void drawWeatherFx(Canvas c, float t) {
        if (!game.weatherFxEnabled || w <= 0) return;
        if (game.weather == GameState.Weather.RAIN) {
            int n = com.edrift.mt09gp.game.WeatherFxModel
                    .dropletCount(game.speed);
            float alpha = com.edrift.mt09gp.game.WeatherFxModel
                    .dropletAlpha(game.speed);
            float streak = com.edrift.mt09gp.game.WeatherFxModel
                    .streakFactor(game.speed);
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < n; i++) {
                float h1 = frac((float) Math.sin(i * 127.1f) * 43758.5453f);
                float h2 = frac((float) Math.sin(i * 311.7f + 74.7f) * 28001.8384f);
                float life = frac(h2 + t * (0.05f + 0.10f * streak)
                        + i * 0.037f);
                float fade = (float) Math.sin(life * Math.PI);
                float x = (h1 + streak * life * 0.10f) % 1f;
                float y = 0.06f + 0.86f * frac(h2 + life
                        * (0.10f + 0.25f * (1f - streak)));
                float r = u * (0.55f + h1 * 0.75f);
                int a = Math.round(255f * alpha * fade);
                if (a < 4) continue;
                paint.setColor(Color.argb(a, 205, 225, 245));
                rect.set(x * w - r * (1f + streak * 2.2f), y * h - r,
                        x * w + r * (1f + streak * 2.2f), y * h + r);
                c.drawOval(rect, paint);
                paint.setColor(Color.argb(a / 2, 255, 255, 255));
                rect.set(x * w - r * 0.35f, y * h - r * 0.55f,
                        x * w + r * 0.35f, y * h - r * 0.05f);
                c.drawOval(rect, paint);
            }
        } else if (game.weather == GameState.Weather.SUNNY
                && game.track != null) {
            float[] sun = com.edrift.mt09gp.game.CircuitLighting
                    .forTheme(game.track.theme).heroSunDirection();
            float fx = (float) Math.sin(game.heading);
            float fz = -(float) Math.cos(game.heading);
            float g = com.edrift.mt09gp.game.WeatherFxModel
                    .glareStrength(fx, fz, sun[0], sun[2]);
            if (g < 0.01f) return;
            float gx = com.edrift.mt09gp.game.WeatherFxModel
                    .glareScreenX(fx, fz, sun[0], sun[2]) * w;
            float gy = h * 0.30f;
            float rad = Math.max(w, h) * 0.55f;
            int a = Math.round(255f * g);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(gx, gy, rad,
                    new int[]{Color.argb(a, 255, 240, 205),
                            Color.argb(a / 3, 255, 214, 150),
                            Color.argb(0, 255, 214, 150)},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            // small lens ghosts along the sun-centre axis, capped faint
            for (int i = 1; i <= 3; i++) {
                float f = i * 0.28f;
                float lx = gx + (w / 2f - gx) * f;
                float ly = gy + (h / 2f - gy) * f;
                float lr = u * (2.2f + i * 1.6f);
                paint.setColor(Color.argb(Math.round(a * 0.20f),
                        180, 220, 255));
                c.drawCircle(lx, ly, lr, paint);
            }
        }
    }

    private static float frac(float v) { return v - (float) Math.floor(v); }

    private void text(Canvas c, String s, float x, float y, float size, int colour,
                      Paint.Align align, boolean bold, boolean italic) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colour);
        paint.setTextSize(size);
        paint.setTextAlign(align);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF,
                bold && italic ? Typeface.BOLD_ITALIC : bold ? Typeface.BOLD
                        : italic ? Typeface.ITALIC : Typeface.NORMAL));
        paint.setShadowLayer(size * 0.08f, 0, size * 0.05f, 0xAA000000);
        c.drawText(s, x, y, paint);
        paint.setShadowLayer(0, 0, 0, 0);
    }

    // ------------------------------------------------- Dark Side of Japan
    // Original typographic treatment of the words (no Yamaha campaign
    // artwork copied): letter-spaced bold-italic type, a red slash and
    // rule lines, dark moody palette.
    private int withAlpha(int colour, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(Color.alpha(colour) * alpha)));
        return Color.argb(a, Color.red(colour), Color.green(colour), Color.blue(colour));
    }

    private float fitTextSize(String s, float size, float maxWidth, float letterSpacing) {
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
        paint.setTextSize(size);
        paint.setLetterSpacing(letterSpacing);
        float measured = paint.measureText(s);
        paint.setLetterSpacing(0f);
        return measured > maxWidth && measured > 0 ? size * maxWidth / measured : size;
    }

    private void brandedText(Canvas c, String s, float x, float y, float size, int colour,
                             Paint.Align align, float letterSpacing) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colour);
        paint.setTextSize(size);
        paint.setTextAlign(align);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
        paint.setLetterSpacing(letterSpacing);
        paint.setShadowLayer(size * 0.10f, 0, size * 0.05f, 0xAA000000);
        c.drawText(s, x, y, paint);
        paint.setShadowLayer(0, 0, 0, 0);
        paint.setLetterSpacing(0f);
    }

    private void redSlash(Canvas c, float x, float y, float len, float thick, float alpha) {
        Path slash = new Path();
        slash.moveTo(x, y);
        slash.lineTo(x + len, y);
        slash.lineTo(x + len - thick * 1.6f, y + thick);
        slash.lineTo(x - thick * 1.6f, y + thick);
        slash.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFD5001C, alpha));
        c.drawPath(slash, paint);
    }

    /**
     * Centred Dark Side of Japan lockup. {@code width} is the lockup width;
     * total height is roughly 0.34 * width. cy is the vertical centre.
     */
    private void drawDarkSideLogo(Canvas c, float cx, float cy, float width, float alpha) {
        float mainSize = fitTextSize("DARK SIDE", width * 0.185f, width * 0.94f, 0.08f);
        float subSize = mainSize * 0.52f;
        float top = cy - width * 0.17f;
        redSlash(c, cx - width * 0.47f, top, width * 0.20f, width * 0.035f, alpha);
        brandedText(c, "DARK SIDE", cx, top + mainSize * 1.05f, mainSize,
                withAlpha(Color.WHITE, alpha), Paint.Align.CENTER, 0.08f);
        float ruleY = top + mainSize * 1.32f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFD5001C, alpha));
        c.drawRect(cx - width * 0.47f, ruleY, cx - width * 0.24f, ruleY + width * 0.012f, paint);
        c.drawRect(cx + width * 0.24f, ruleY, cx + width * 0.47f, ruleY + width * 0.012f, paint);
        brandedText(c, "OF JAPAN", cx, ruleY + subSize * 1.25f, subSize,
                withAlpha(0xFFFF2A3C, alpha), Paint.Align.CENTER, 0.42f);
    }

    /** One-line left-aligned lockup for menu headers. Returns drawn width. */
    private float drawDarkSideLogoLine(Canvas c, float x, float baselineY, float maxWidth,
                                       float size, float alpha) {
        float slashLen = size * 1.15f;
        float fitted = fitTextSize("DARK SIDE OF JAPAN", size, maxWidth - slashLen - size * 0.55f, 0.16f);
        redSlash(c, x + fitted * 0.42f, baselineY - fitted * 0.82f, slashLen, fitted * 0.30f, alpha);
        brandedText(c, "DARK SIDE OF JAPAN", x + slashLen + fitted * 0.55f, baselineY, fitted,
                withAlpha(0xFFFF2A3C, alpha), Paint.Align.LEFT, 0.16f);
        paint.setTextSize(fitted);
        paint.setLetterSpacing(0.16f);
        float drawn = slashLen + fitted * 0.55f + paint.measureText("DARK SIDE OF JAPAN");
        paint.setLetterSpacing(0f);
        return drawn;
    }

    private void panel(Canvas c, float x, float y, float pw, float ph, int colour, float alpha) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colour);
        paint.setAlpha((int) (alpha * 255));
        rect.set(x, y, x + pw, y + ph);
        c.drawRoundRect(rect, 2.2f * u, 2.2f * u, paint);
        paint.setAlpha(255);
    }

    private void button(Canvas c, float x, float y, float bw, float bh, String label,
                        boolean primary, boolean selected) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(primary ? 0xFFD5001C : selected ? 0xFF1446A0 : 0xCC14181F);
        rect.set(x, y, x + bw, y + bh);
        float rad = Math.min(1.6f * u, bh * 0.28f);
        c.drawRoundRect(rect, rad, rad, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, 0.22f * u));
        paint.setColor(selected ? 0xFFFFFFFF : 0x88FFFFFF);
        c.drawRoundRect(rect, rad, rad, paint);
        // v1.9.27: label always fits its button (shrink, never overflow).
        float size = Math.min(3.4f * MenuLayout.unit(w, h), bh * 0.52f);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        paint.setTextSize(size);
        float measured = paint.measureText(label);
        float avail = Math.max(8f, bw - 1.6f * MenuLayout.unit(w, h));
        if (measured > avail && measured > 0) size *= avail / measured;
        text(c, label, x + bw / 2, y + bh / 2 + size * 0.36f, size,
                Color.WHITE, Paint.Align.CENTER, true, false);
    }

    private void button(Canvas c, float[] r, String label,
                        boolean primary, boolean selected) {
        button(c, r[0], r[1], r[2], r[3], label, primary, selected);
    }

    /** Text shrunk to fit maxWidth (menus; HUD keeps fixed sizes). */
    private void textFit(Canvas c, String s, float x, float y, float size,
                         float maxWidth, int colour, Paint.Align align,
                         boolean bold, boolean italic) {
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF,
                bold && italic ? Typeface.BOLD_ITALIC : bold ? Typeface.BOLD
                        : italic ? Typeface.ITALIC : Typeface.NORMAL));
        paint.setTextSize(size);
        float measured = paint.measureText(s);
        if (measured > maxWidth && measured > 0)
            size *= maxWidth / measured;
        text(c, s, x, y, size, colour, align, bold, italic);
    }

    private void label(Canvas c, String s, float[] r, float mu) {
        textFit(c, s, r[0], r[1] + r[3] * 0.78f, 2.9f * mu, r[2],
                0xFF9FB4CC, Paint.Align.LEFT, true, false);
    }

    // ---------------------------------------------------------------- splash
    /** Intro montage runs in a VideoView above the HUD (MainActivity);
     *  this is only the fail-soft backdrop if it never appears. */
    private void drawIntro(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF000000);
        c.drawRect(0, 0, w, h, paint);
        text(c, "TAP TO SKIP", w - 4f * u, h - 6f * u, 3.6f * u,
                0xCCFFFFFF, Paint.Align.RIGHT, true, false);
        drawVersion(c);
    }

    private void drawSplash(Canvas c, float t) {
        // dark moody gradient + rising-sun disc + speed lines
        for (int i = 0; i < 24; i++) {
            float f = i / 24f;
            paint.setColor(Color.rgb((int) (3 + 9 * f), (int) (4 + 10 * f), (int) (10 + 26 * f)));
            c.drawRect(0, h * f, w, h * (f + 1f / 24f) + 1, paint);
        }
        float sunIn = Math.min(1f, t / 1.2f);
        float sunEase = 1 - (1 - sunIn) * (1 - sunIn);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFF8F0013, 0.55f * sunEase));
        c.drawCircle(w * 0.5f, h * (0.34f - 0.025f * sunEase), 27f * u, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.45f * u);
        paint.setColor(withAlpha(0xFFD5001C, 0.8f * sunEase));
        c.drawCircle(w * 0.5f, h * (0.34f - 0.025f * sunEase), 29.5f * u, paint);
        paint.setStrokeWidth(0.35f * u);
        for (int i = 0; i < 26; i++) {
            float speed = 0.35f + (i % 5) * 0.13f;
            float x = ((i * 173 + t * speed * w) % (w * 1.3f)) - w * 0.15f;
            float y = h * (0.12f + (i * 37 % 70) / 100f);
            paint.setColor(i % 4 == 0 ? 0xFFD5001C : 0x66FFFFFF);
            c.drawLine(x, y, x + w * 0.09f, y, paint);
        }
        float sweep = Math.min(1f, t / 1.6f);
        float ease = 1 - (1 - sweep) * (1 - sweep);
        float titleX = w * (0.5f - 0.5f * (1 - ease));
        // Supplied MT emblem + MT-09 wordmark, featured on a deliberate
        // light badge (white background keyed to transparent in the asset)
        // so the black logo reads cleanly on the dark splash.
        float badgeH = 47f * u * (0.92f + 0.08f * ease);
        float badgeW = badgeH * 0.78f;
        float badgeCx = titleX, badgeCy = h * 0.315f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFFF4F5F7, ease));
        rect.set(badgeCx - badgeW / 2, badgeCy - badgeH / 2,
                badgeCx + badgeW / 2, badgeCy + badgeH / 2);
        c.drawRoundRect(rect, 4.5f * u, 4.5f * u, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.55f * u);
        paint.setColor(withAlpha(0xFFD5001C, ease));
        c.drawRoundRect(rect, 4.5f * u, 4.5f * u, paint);
        if (mtLogo != null) {
            float lh = badgeH * 0.88f;
            float lw = lh * mtLogo.getWidth() / (float) mtLogo.getHeight();
            paint.setStyle(Paint.Style.FILL);
            paint.setAlpha((int) (ease * 255));
            paint.setFilterBitmap(true);
            rect.set(badgeCx - lw / 2, badgeCy - lh / 2,
                    badgeCx + lw / 2, badgeCy + lh / 2);
            c.drawBitmap(mtLogo, null, rect, paint);
            paint.setAlpha(255);
        } else {
            text(c, "MT-09", badgeCx, badgeCy + 4f * u, 13f * u,
                    withAlpha(0xFF111111, ease), Paint.Align.CENTER, true, true);
        }
        text(c, "GP RACING", titleX, h * 0.615f, 8.5f * u, withAlpha(0xFFD5001C, ease),
                Paint.Align.CENTER, true, true);
        // Dark Side of Japan lockup sweeps in under the logo
        float logoIn = Math.max(0f, Math.min(1f, (t - 0.45f) / 1.1f));
        float logoEase = 1 - (1 - logoIn) * (1 - logoIn);
        if (logoIn > 0f) {
            float logoW = Math.min(w * 0.60f, 64f * u);
            float logoCx = w * 0.5f + (1f - logoEase) * w * 0.22f;
            drawDarkSideLogo(c, logoCx, h * 0.715f, logoW, logoEase);
        }
        if (t > 1.1f) {
            float pulse = 0.65f + 0.35f * (float) Math.sin(t * 4f);
            paint.setAlpha((int) (pulse * 255));
            text(c, "TAP TO START", w / 2, h * 0.865f, 4.2f * u, Color.WHITE, Paint.Align.CENTER, true, false);
            paint.setAlpha(255);
        }
        text(c, "Phillip Island  •  Mugello  •  Silverstone  •  Laguna Seca",
                w / 2, h * 0.945f, 3f * u, 0xCCFFFFFF, Paint.Align.CENTER, false, false);
        drawVersion(c);
        if (t > 4.5f) { game.phase = com.edrift.mt09gp.game.IntroModel.afterSplash(game.introEnabled); game.phaseTime = 0; }
    }

    // ------------------------------------------------------------------ menu
    // v1.9.27 responsive menu: one MenuLayout drives drawing + touch,
    // GARAGE/RACE/SETTINGS are real tabs, text fits its rect at any
    // aspect (Fold inner near-square, landscape phone, portrait).
    private void drawMenu(Canvas c, float t) {
        MenuLayout.Layout L = MenuLayout.compute(w, h);
        float mu = L.mu;
        textFit(c, "MT-09 GP RACING", L.title[0], L.title[1] + L.title[3] * 0.52f,
                5.6f * mu, L.title[2], Color.WHITE, Paint.Align.LEFT, true, true);
        drawDarkSideLogoLine(c, L.title[0], L.title[1] + L.title[3] * 0.94f,
                L.title[2], 2.7f * mu, 1f);
        String[] tabs = {"GARAGE", "RACE", "SETTINGS"};
        for (int i = 0; i < 3; i++)
            button(c, L.tabs[i], tabs[i], false, menuTab == i);
        panel(c, L.leftPanel[0], L.leftPanel[1], L.leftPanel[2],
                L.leftPanel[3], 0xFF0B0F16, 0.84f);
        if (menuTab == MenuLayout.TAB_GARAGE) drawGarageTab(c, L);
        else if (menuTab == MenuLayout.TAB_RACE) drawRaceTab(c, L);
        else drawSettingsTab(c, L);
        if (!L.portrait)
            panel(c, L.darkSide[0], L.darkSide[1], L.darkSide[2],
                    L.darkSide[3], 0xFF05070C, 0.66f);
        drawDarkSideLogo(c, L.darkSide[0] + L.darkSide[2] / 2,
                L.darkSide[1] + L.darkSide[3] / 2,
                Math.min(L.darkSide[2] * 0.92f, 32f * mu), 0.96f);
        String[] selColours = safeColourNames(game.gen);
        String selColour = game.colourIdx < selColours.length
                ? selColours[game.colourIdx] : "";
        String[] variants = com.edrift.mt09gp.bike.GenerationRegistry
                .entry(game.gen).variants;
        String variant = variants[Math.min(game.variant, variants.length - 1)];
        float capCx = L.variantCaption[0] + L.variantCaption[2] / 2;
        textFit(c, "GEN " + game.gen + " MT-09 "
                        + variant.toUpperCase(Locale.US) + " \u2014 "
                        + selColour.toUpperCase(Locale.US),
                capCx, L.variantCaption[1] + L.variantCaption[3] * 0.42f,
                3.4f * mu, L.variantCaption[2], Color.WHITE,
                Paint.Align.CENTER, true, true);
        String variantNote = variant.equals("Y-AMT")
                ? "Y-AMT: FULL AUTO SHIFT (tap = override)"
                : variant.equals("SP")
                ? "SP: GOLD KYB/OHLINS + SP DECALS"
                : "#" + BikeFactory.riderNumber(game.riderIdx) + " "
                        + BikeFactory.riderName(game.riderIdx)
                        .toUpperCase(Locale.US);
        textFit(c, variantNote + "  \u25B8 variant",
                capCx, L.variantCaption[1] + L.variantCaption[3] * 0.82f,
                3.0f * mu, L.variantCaption[2], 0xFFBFE3FF,
                Paint.Align.CENTER, true, false);
        if (!L.portrait && game.musicEnabled && game.musicTrackIdx >= 0) {
            String np = game.musicGuardTripped ? "MUSIC UNAVAILABLE"
                    : "\u266A " + com.edrift.mt09gp.audio.MusicModel
                            .TRACKS[game.musicTrackIdx].title
                            .toUpperCase(Locale.US);
            textFit(c, np, capCx,
                    L.nowPlaying[1] + L.nowPlaying[3] * 0.72f, 2.7f * mu,
                    L.nowPlaying[2], 0xFF8FE3FF, Paint.Align.CENTER,
                    true, false);
        }
        if (!L.portrait) {
            panel(c, L.hint[0], L.hint[1], L.hint[2], L.hint[3],
                    0xFF0B0F16, 0.72f);
            textFit(c, "Drag bike to orbit. Tilt/drag to lean,",
                    L.hint[0] + 2f * mu, L.hint[1] + L.hint[3] * 0.38f,
                    2.6f * mu, L.hint[2] - 4f * mu, 0xFFDCE8F5,
                    Paint.Align.LEFT, false, false);
            textFit(c, "throttle/brake right, +/- left.",
                    L.hint[0] + 2f * mu, L.hint[1] + L.hint[3] * 0.68f,
                    2.6f * mu, L.hint[2] - 4f * mu, 0xFF9FB4CC,
                    Paint.Align.LEFT, false, false);
        }
        button(c, L.mode, "MODE: " + GameState.MODE_NAMES[game.mode]
                + (game.mode == GameState.MODE_CHAMPIONSHIP
                ? " R" + Math.min(game.championship.round + 1, 8) + "/8"
                : "") + " \u25B8", false, game.mode != 0);
        button(c, L.start,
                game.mode == GameState.MODE_TIME_TRIAL
                        ? "START TIME TRIAL \u2014 3 LAPS vs GHOST"
                        : game.mode == GameState.MODE_CHAMPIONSHIP
                        ? "START CHAMPIONSHIP ROUND"
                        : game.mode == GameState.MODE_SPRINT
                        ? "START SPRINT \u2014 1 LAP"
                        : "START RACE \u2014 3 LAPS vs 5 RIVALS",
                true, false);
        if (versionLabel.length() > 0)
            text(c, versionLabel, w - 1.6f * mu, h - 0.9f * mu, 2.4f * mu,
                    0xCCFFFFFF, Paint.Align.RIGHT, true, false);
        if (game.showCredits) drawCredits(c);
        if (showSetup) drawSetup(c);
        if (showSettings) drawSettings(c);
        if (showChampionship) drawChampionship(c);
        if (showMore) drawMore(c);
        if (showChallenges) drawChallenges(c);
        if (showProgress) drawProgress(c);
        if (showLeaderboard) drawLeaderboard(c);
        if (showEvents) drawEvents(c);
    }

    private void drawGarageTab(Canvas c, MenuLayout.Layout L) {
        float mu = L.mu;
        label(c, "BIKE GENERATION", L.genLabel, mu);
        String[] gens = {"GEN 1", "GEN 2", "GEN 3", "GEN 4"};
        String[] years = {"2014-16", "2017-20", "2021-23", "2024-26"};
        for (int i = 0; i < 4; i++) {
            button(c, L.gens[i], gens[i], false, game.gen == i + 1);
            textFit(c, years[i], L.gens[i][0] + L.gens[i][2] / 2,
                    L.gens[i][1] + L.gens[i][3] - 0.7f * mu, 2.3f * mu,
                    L.gens[i][2] * 0.92f, 0xFFBFE3FF,
                    Paint.Align.CENTER, false, false);
        }
        label(c, "FACTORY COLOUR", L.colourLabel, mu);
        String[] colours = safeColourNames(game.gen);
        int[] argbs = safeColourArgbs(game.gen);
        for (int i = 0; i < colours.length; i++) {
            float[] cell = L.colourCell(i, colours.length);
            float cx = cell[0] + cell[2] / 2, cy = cell[1] + cell[3] / 2;
            float rad = Math.min(cell[2], cell[3]) * 0.36f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(argbs[i]);
            c.drawCircle(cx, cy, rad, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(game.colourIdx == i ? 0.5f * mu : 0.22f * mu);
            paint.setColor(game.colourIdx == i ? Color.WHITE : 0x88FFFFFF);
            c.drawCircle(cx, cy, rad, paint);
        }
        if (game.colourIdx < colours.length)
            textFit(c, colours[game.colourIdx], L.colourName[0],
                    L.colourName[1] + L.colourName[3] * 0.78f, 3.1f * mu,
                    L.colourName[2], Color.WHITE, Paint.Align.LEFT, true, false);
        label(c, "RIDER \u2014 #" + BikeFactory.riderNumber(game.riderIdx)
                + " " + BikeFactory.riderName(game.riderIdx)
                .toUpperCase(Locale.US), L.riderLabel, mu);
        for (int i = 0; i < BikeFactory.riderCount() && i < L.riders.length; i++) {
            float[] cell = L.riders[i];
            float rx0 = cell[0], ry0 = cell[1], rw = cell[2], rh = cell[3];
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(BikeFactory.riderSuitArgb(i));
            rect.set(rx0, ry0, rx0 + rw, ry0 + rh);
            c.drawRoundRect(rect, 1.0f * mu, 1.0f * mu, paint);
            paint.setColor(BikeFactory.riderSecondaryArgb(i));
            rect.set(rx0, ry0 + rh * 0.64f, rx0 + rw, ry0 + rh);
            c.drawRoundRect(rect, 1.0f * mu, 1.0f * mu, paint);
            paint.setColor(BikeFactory.riderAccentArgb(i));
            c.drawRect(rx0, ry0 + rh * 0.58f, rx0 + rw, ry0 + rh * 0.66f, paint);
            paint.setColor(BikeFactory.riderHelmetArgb(i));
            c.drawCircle(rx0 + rw / 2, ry0 + rh * 0.30f,
                    Math.min(rw, rh) * 0.26f, paint);
            paint.setColor(BikeFactory.riderVisorArgb(i));
            rect.set(rx0 + rw * 0.28f, ry0 + rh * 0.24f,
                    rx0 + rw * 0.72f, ry0 + rh * 0.37f);
            c.drawRoundRect(rect, 0.6f * mu, 0.6f * mu, paint);
            textFit(c, String.valueOf(BikeFactory.riderNumber(i)),
                    rx0 + rw / 2, ry0 + rh * 0.94f, 2.6f * mu, rw * 0.92f,
                    Color.WHITE, Paint.Align.CENTER, true, true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(game.riderIdx == i ? 0.5f * mu : 0.16f * mu);
            paint.setColor(game.riderIdx == i ? Color.WHITE : 0x66FFFFFF);
            rect.set(rx0, ry0, rx0 + rw, ry0 + rh);
            c.drawRoundRect(rect, 1.0f * mu, 1.0f * mu, paint);
        }
        button(c, L.exhaust, "EXHAUST: " + com.edrift.mt09gp.audio
                .EngineAudioModel.EXHAUST_NAMES[game.exhaust] + " \u25B8",
                false, game.exhaust != 0);
        button(c, L.setup, "SETUP GEN" + game.gen + ": "
                + com.edrift.mt09gp.game.BikeSetup.PRESETS[game.setup().preset],
                false, false);
        String[] variants = com.edrift.mt09gp.bike.GenerationRegistry
                .entry(game.gen).variants;
        button(c, L.variantBtn, "VARIANT: " + variants[Math.min(
                game.variant, variants.length - 1)].toUpperCase(Locale.US)
                + " \u25B8", false, game.variant != 0);
    }

    private void drawRaceTab(Canvas c, MenuLayout.Layout L) {
        float mu = L.mu;
        label(c, "CIRCUIT", L.circuitLabel, mu);
        for (int i = 0; i < TrackData.NAMES.length && i < L.circuits.length; i++)
            button(c, L.circuits[i], TrackData.NAMES[i], false,
                    game.trackIdx == i);
        textFit(c, TrackData.NAMES[game.trackIdx] + " \u2014 "
                        + TrackData.COUNTRIES[game.trackIdx]
                        + (game.track != null ? String.format(Locale.US,
                        " \u2022 %.2f km", game.track.length / 1000f) : "")
                        + (game.pbLapTime > 0
                        ? "  PB " + fmtTime(game.pbLapTime) : ""),
                L.circuitInfo[0],
                L.circuitInfo[1] + L.circuitInfo[3] * 0.78f, 3.0f * mu,
                L.circuitInfo[2], 0xFFDCE8F5, Paint.Align.LEFT, false, false);
        button(c, L.weather, game.weatherLocked
                ? "WEATHER: " + game.weather.name()
                : "WEATHER: RANDOM (" + game.weather.name() + ")",
                false, game.weatherLocked);
        button(c, L.ai, "AI: " + new String[]{"EASY", "NORMAL", "HARD"}
                [game.difficulty] + " \u25B8", false, game.difficulty == 2);
        button(c, L.championship, "CHAMPIONSHIP", false,
                game.championship.active);
        button(c, L.more, "MORE \u25B8", false, showMore);
    }

    private void drawSettingsTab(Canvas c, MenuLayout.Layout L) {
        float mu = L.mu;
        button(c, L.music, !game.musicEnabled ? "MUSIC: OFF"
                : game.musicInstrumental ? "MUSIC: INST" : "MUSIC: VOCAL",
                false, game.musicEnabled);
        button(c, L.musicVol, "M VOL " + game.musicVolume + "%", false,
                game.musicEnabled && game.musicVolume > 0);
        button(c, L.engineVol, "E VOL " + game.engineVolume + "%", false,
                game.engineVolume > 0);
        button(c, L.line, game.racingLineEnabled ? "LINE: ON" : "LINE: OFF",
                false, game.racingLineEnabled);
        button(c, L.gyro, game.gyroEnabled ? "GYRO: ON" : "GYRO: OFF",
                false, game.gyroEnabled);
        button(c, L.perf, game.perfHudEnabled ? "PERF HUD: ON" : "PERF HUD: OFF",
                false, game.perfHudEnabled);
        button(c, L.settingsBtn, "ALL SETTINGS \u25B8", false, false);
        String np = game.musicEnabled && game.musicTrackIdx >= 0
                ? "\u266A " + com.edrift.mt09gp.audio.MusicModel
                        .TRACKS[game.musicTrackIdx].title
                        .toUpperCase(Locale.US) : "";
        textFit(c, np, L.settingsHint[0],
                L.settingsHint[1] + 3.4f * mu, 2.8f * mu,
                L.settingsHint[2], 0xFF8FE3FF, Paint.Align.LEFT, true, false);
        textFit(c, "Haptics, gyro sensitivity, rewind, track limits",
                L.settingsHint[0], L.settingsHint[1] + 7.2f * mu, 2.7f * mu,
                L.settingsHint[2], 0xFF9FB4CC, Paint.Align.LEFT, false, false);
        textFit(c, "and corner grades are under ALL SETTINGS.",
                L.settingsHint[0], L.settingsHint[1] + 10.6f * mu, 2.7f * mu,
                L.settingsHint[2], 0xFF9FB4CC, Paint.Align.LEFT, false, false);
    }

    private String[] safeColourNames(int gen) {
        try { return BikeFactory.colourNames(gen); }
        catch (Exception e) { return new String[]{"Race Blu", "Tech Black", "Storm Fluo", "Cyan Storm"}; }
    }

    private int[] safeColourArgbs(int gen) {
        try { return BikeFactory.colourArgb(gen); }
        catch (Exception e) { return new int[]{0xFF1446A0, 0xFF1A1A1E, 0xFFD8E021, 0xFF35B6C9}; }
    }

    private float[] overlayPanel(Canvas c, String title) {
        float[] o = MenuLayout.overlayRect(w, h);
        float mu = MenuLayout.unit(w, h);
        panel(c, o[0], o[1], o[2], o[3], 0xFF0B0F16, 0.97f);
        textFit(c, title, w / 2, o[1] + o[3] * 0.105f, 4.6f * mu,
                o[2] * 0.92f, Color.WHITE, Paint.Align.CENTER, true, true);
        button(c, MenuLayout.overlayClose(w, h), "CLOSE", true, false);
        return o;
    }

    private void overlayText(Canvas c, String s, float[] o, float yFrac,
                             float sizeMu, int colour, boolean bold) {
        float mu = MenuLayout.unit(w, h);
        textFit(c, s, o[0] + 3f * mu, o[1] + o[3] * yFrac, sizeMu * mu,
                o[2] - 6f * mu, colour, Paint.Align.LEFT, bold, false);
    }

    private void overlayTextC(Canvas c, String s, float[] o, float yFrac,
                              float sizeMu, int colour, boolean bold) {
        float mu = MenuLayout.unit(w, h);
        textFit(c, s, w / 2, o[1] + o[3] * yFrac, sizeMu * mu,
                o[2] * 0.92f, colour, Paint.Align.CENTER, bold, false);
    }

    private void drawSetup(Canvas c) {
        float[] o = overlayPanel(c, "BIKE SETUP \u2014 GEN " + game.gen);
        com.edrift.mt09gp.game.BikeSetup su = game.setup();
        String[] rows = {
            "PRESET: " + com.edrift.mt09gp.game.BikeSetup.PRESETS[su.preset],
            "TYRE: " + com.edrift.mt09gp.game.BikeSetup.COMPOUNDS[su.compound],
            "SUSPENSION: " + su.suspension + "  (-2 soft .. +2 stiff)",
            "GEARING: " + su.gearing + "  (-2 short .. +2 tall)",
            "BRAKE BIAS: " + su.brakeBias + "  (-2 rear .. +2 front)"};
        for (int i = 0; i < rows.length; i++)
            button(c, MenuLayout.overlayRow(w, h, i, 5),
                    rows[i] + "  \u25B8", false, i == 0);
        overlayTextC(c, "Saved per generation. Soft = grip + wear, "
                + "tall gearing = top speed", o, 0.845f, 2.7f, 0xFF9FB4CC, false);
    }

    private void drawSettings(Canvas c) {
        overlayPanel(c, "SETTINGS");
        String[] rows = {
            game.hapticsEnabled ? "HAPTICS: ON" : "HAPTICS: OFF",
            String.format(Locale.US, "GYRO SENSITIVITY: %.2f",
                    game.gyroSensitivity),
            String.format(Locale.US, "GYRO DEADZONE: %.2f",
                    game.gyroDeadzone),
            game.rewindEnabled ? "REWIND: ON (3/race)" : "REWIND: OFF",
            (game.generousLimits ? "TRACK LIMITS: GENEROUS"
                    : "TRACK LIMITS: STRICT")
                    + (game.cornerFeedbackEnabled ? " + GRADES" : ""),
            game.weatherFxEnabled ? "WEATHER FX (RAIN/GLARE): ON"
                    : "WEATHER FX (RAIN/GLARE): OFF",
            game.introEnabled ? "INTRO VIDEO: ON"
                    : "INTRO VIDEO: OFF",
            game.turnArrowEnabled ? "TURN ARROW: ON"
                    : "TURN ARROW: OFF"};
        for (int i = 0; i < rows.length; i++)
            button(c, MenuLayout.overlayRow(w, h, i, 8),
                    rows[i] + "  \u25B8", false, false);
    }

    private void drawChampionship(Canvas c) {
        float[] o = overlayPanel(c, "CHAMPIONSHIP");
        com.edrift.mt09gp.game.Championship ch = game.championship;
        overlayTextC(c, ch.complete ? ch.trophyLine()
                : ch.active ? "Round " + (ch.round + 1) + " of 8 \u2014 next: "
                        + TrackData.NAMES[ch.nextCircuit()]
                : "8 rounds, all circuits. Start via MODE: CHAMPIONSHIP",
                o, 0.185f, 3.3f, 0xFFFFC400, true);
        int[] order = ch.standings();
        for (int i = 0; i < 6; i++) {
            int idx = order[i];
            overlayText(c, (i + 1) + ".  " + ch.name(idx) + "   "
                            + ch.points[idx] + " pts   " + ch.wins[idx]
                            + " wins",
                    o, 0.26f + i * 0.072f, 3.6f,
                    idx == 0 ? 0xFF8FE388 : Color.WHITE, idx == 0);
        }
        button(c, MenuLayout.overlayRow(w, h, 4, 5),
                "RESET CHAMPIONSHIP", false, false);
    }

    private float[][] bottomButtons(int n) {
        float mu = MenuLayout.unit(w, h);
        float bw = Math.min(w * 0.30f, 34f * mu);
        float total = n * bw + (n - 1) * 2f * mu;
        float x = (w - total) / 2f;
        float[][] out = new float[n][];
        for (int i = 0; i < n; i++)
            out[i] = new float[]{x + i * (bw + 2f * mu), h * 0.855f,
                    bw, h * 0.095f};
        return out;
    }

    private void drawPhoto(Canvas c) {
        float mu = MenuLayout.unit(w, h);
        textFit(c, "PHOTO MODE \u2014 drag to orbit", w / 2, h * 0.09f,
                4.4f * mu, w * 0.92f, Color.WHITE, Paint.Align.CENTER,
                true, true);
        float[][] b = bottomButtons(2);
        button(c, b[0], "SAVE PHOTO", true, false);
        button(c, b[1], "BACK", false, false);
    }

    private void drawReplay(Canvas c) {
        float mu = MenuLayout.unit(w, h);
        textFit(c, "REPLAY \u2014 last lap  " + fmtTime(game.replayTime)
                        + " / " + fmtTime(game.lastLapRecording.duration()),
                w / 2, h * 0.09f, 4.2f * mu, w * 0.92f, Color.WHITE,
                Paint.Align.CENTER, true, true);
        float[][] b = bottomButtons(3);
        button(c, b[0], game.replayPlaying ? "PAUSE" : "PLAY", false, false);
        button(c, b[1], "RESTART", false, false);
        button(c, b[2], "EXIT", true, false);
    }

    private void drawMore(Canvas c) {
        float[] o = overlayPanel(c, "MORE");
        String[] rows = {"DAILY / WEEKLY CHALLENGES (easy)",
                "PROGRESS + FREE SEASON PASS", "LEADERBOARDS + GHOST SHARE",
                "SEASONAL EVENTS", "CREDITS"};
        for (int i = 0; i < rows.length; i++)
            button(c, MenuLayout.overlayRow(w, h, i, 5),
                    rows[i] + "  \u25B8", false, false);
        overlayTextC(c, "Lv" + game.progression.level() + " "
                        + game.progression.licence() + " \u2014 "
                        + game.progression.xp + " XP",
                o, 0.845f, 3.0f, 0xFFFFC400, true);
    }

    private void drawChallenges(Canvas c) {
        float[] o = overlayPanel(c, "CHALLENGES \u2014 EASY");
        com.edrift.mt09gp.game.Progression pr = game.progression;
        String[] daily = com.edrift.mt09gp.game.Progression
                .dailyChallenges(pr.dayKey);
        overlayTextC(c, "TODAY (60 XP each, no win needed)", o, 0.185f,
                3.2f, 0xFF8FE388, true);
        for (int i = 0; i < 3; i++)
            overlayText(c, daily[i] + "   "
                            + Math.round(pr.dailyProgress(i, pr.dayKey) * 100)
                            + "%" + ((pr.dailyClaimedMask & (1 << i)) != 0
                            ? " DONE" : ""),
                    o, 0.25f + i * 0.065f, 3.3f, Color.WHITE, false);
        overlayTextC(c, "THIS WEEK (150 XP each)", o, 0.49f, 3.2f,
                0xFF8FE388, true);
        String[] weekly = com.edrift.mt09gp.game.Progression
                .weeklyChallenges();
        for (int i = 0; i < 3; i++)
            overlayText(c, weekly[i] + "   "
                            + Math.round(pr.weeklyProgress(i) * 100) + "%"
                            + ((pr.weeklyClaimedMask & (1 << i)) != 0
                            ? " DONE" : ""),
                    o, 0.555f + i * 0.065f, 3.3f, Color.WHITE, false);
        overlayTextC(c, "Designed for one casual session \u2014 just ride",
                o, 0.845f, 2.8f, 0xFF9FB4CC, false);
    }

    private void drawProgress(Canvas c) {
        float[] o = overlayPanel(c, "PROGRESS + SEASON PASS (FREE)");
        com.edrift.mt09gp.game.Progression pr = game.progression;
        overlayTextC(c, "Lv" + pr.level() + " " + pr.licence() + " \u2014 "
                        + pr.xp + " XP" + (pr.xpToNext() > 0
                        ? " (" + pr.xpToNext() + " to next)" : " MAX"),
                o, 0.19f, 3.7f, 0xFFFFC400, true);
        overlayTextC(c, pr.finishes + " finishes, " + pr.laps + " laps, "
                        + String.format(Locale.US, "%.0f km", pr.distanceKm)
                        + ", " + pr.wins + " wins, " + pr.podiums + " podiums",
                o, 0.245f, 3.1f, Color.WHITE, false);
        overlayTextC(c, pr.careerTitle() + ": " + pr.careerText(),
                o, 0.29f, 2.9f, 0xFFBFE3FF, false);
        overlayTextC(c, "Season pass tier " + pr.passTier() + "/10 ("
                        + pr.passProgressPct() + "%) \u2014 next: "
                        + com.edrift.mt09gp.game.Progression.PASS_REWARDS[
                        Math.min(9, pr.passTier())],
                o, 0.335f, 3.1f, 0xFF8FE388, true);
        for (int i = 0; i < com.edrift.mt09gp.game.Progression.UNLOCKS.length; i++)
            overlayText(c, com.edrift.mt09gp.game.Progression.UNLOCKS[i],
                    o, 0.41f + i * 0.058f, 3.1f, 0xFFDCE8F5, false);
        button(c, MenuLayout.overlayRow(w, h, 4, 5),
                com.edrift.mt09gp.game.Progression.ASSIST_NAMES[pr.assistTier]
                        + "  \u25B8", false, pr.assistTier == 2);
    }

    private void drawLeaderboard(Canvas c) {
        float[] o = overlayPanel(c, "LEADERBOARDS (LOCAL)");
        overlayTextC(c, "Your PBs \u2014 " + TrackData.NAMES[game.trackIdx]
                        + " (no server; weekly ladder is simulated rivals)",
                o, 0.185f, 2.9f, 0xFF9FB4CC, false);
        for (int g = 1; g <= 4; g++) {
            float pb = game.pbTable[game.trackIdx][g - 1];
            overlayText(c, "Gen " + g + " PB: "
                            + (pb > 0 ? fmtTime(pb) : "--"),
                    o, 0.24f + g * 0.055f, 3.3f,
                    g == game.gen ? 0xFF8FE388 : Color.WHITE, g == game.gen);
        }
        float base = game.pbLapTime > 0 ? game.pbLapTime
                : (game.track != null ? game.track.length / 38f : 120f);
        String[] names = {"Falcon-9", "Viper-93", "YOU", "Comet-20",
                "Turbo-1"};
        float[] offs = {-2.4f, -1.1f, 0f, 1.6f, 3.2f};
        float mu = MenuLayout.unit(w, h);
        for (int i = 0; i < 5; i++)
            textFit(c, (i + 1) + ". " + names[i] + "  "
                            + fmtTime(base + offs[i]),
                    o[0] + o[2] * 0.56f, o[1] + o[3] * (0.295f + i * 0.055f),
                    3.1f * mu, o[2] * 0.40f,
                    i == 2 ? 0xFFFFC400 : Color.WHITE, Paint.Align.LEFT,
                    i == 2, false);
        float[] row = MenuLayout.overlayRow(w, h, 3, 5);
        float half = (row[2] - 2f * mu) / 2f;
        button(c, row[0], row[1], half, row[3], "SHARE GHOST", false, false);
        button(c, row[0] + half + 2f * mu, row[1], half, row[3],
                "IMPORT GHOST", false, false);
        overlayTextC(c, "Share code via any app; import reads clipboard code",
                o, 0.845f, 2.8f, 0xFF9FB4CC, false);
    }

    private void drawEvents(Canvas c) {
        float[] o = overlayPanel(c, "SEASONAL EVENTS");
        int cur = com.edrift.mt09gp.game.Progression.eventForWeek(
                game.progression.weekKey);
        for (int i = 0; i < com.edrift.mt09gp.game.Progression.EVENTS.length; i++)
            button(c, MenuLayout.overlayRow(w, h, i, 5),
                    com.edrift.mt09gp.game.Progression.EVENTS[i]
                            + (i == cur ? "  *THIS WEEK*" : ""),
                    i == cur, false);
        overlayTextC(c, "Offline rotating calendar \u2014 tap to set up the event",
                o, 0.845f, 2.8f, 0xFF9FB4CC, false);
    }

    private void drawCredits(Canvas c) {
        float[] o = MenuLayout.overlayRect(w, h);
        float mu = MenuLayout.unit(w, h);
        panel(c, o[0], o[1], o[2], o[3], 0xFF0B0F16, 0.97f);
        textFit(c, "CREDITS & LICENCES", o[0] + 3f * mu,
                o[1] + o[3] * 0.085f, 4.4f * mu, o[2] * 0.62f,
                Color.WHITE, Paint.Align.LEFT, true, false);
        drawDarkSideLogo(c, o[0] + o[2] * 0.82f, o[1] + o[3] * 0.065f,
                Math.min(o[2] * 0.32f, 26f * mu), 0.95f);
        String[] lines = {
                "MT-09 GP Racing \u2014 native Android build for Justin Wong.",
                "Phillip Island layout/elevation/coastline derived from",
                "OpenStreetMap data (via Mini Skyline reference).",
                "(c) OpenStreetMap contributors, ODbL.",
                "",
                "2025 Yamaha MT-09 SP V4 by VTX, CC BY-NC-SA",
                "sketchfab.com/3d-models/2025-yamaha-mt-09-sp-v4-",
                "cb5878baf5974167806eb8524d57f0b0",
                "Gen 4 model modified: decimated to LODs, recoloured",
                "to factory colourways, re-rigged for game animation.",
                "Non-commercial, share-alike: derivatives of the model",
                "must stay CC BY-NC-SA and non-commercial.",
                "",
                "Gen 2 MakerWorld model used as visual reference only",
                "(Standard Digital File License \u2014 no geometry used).",
                "",
                "Track signage uses fictional sponsor brands only.",
                "\"Dark Side of Japan\" is rendered as original",
                "typography; no Yamaha campaign artwork copied.",
                "Yamaha and MT-09 are trademarks of Yamaha Motor Co.",
                "Unofficial fan game, non-commercial.",
                "",
                "Rider suits/helmets are original MotoGP-inspired",
                "designs; no real rider/team logos or likenesses.",
                "Soundtrack (free licences, authors credited):",
                "\"Exhilarate\" Kevin MacLeod (incompetech.com)",
                "CC BY 4.0 creativecommons.org/licenses/by/4.0/",
                "\"Pixel Sprinter\" Zane Little Music, CC0 1.0",
                "opengameart.org/node/155943",
                "\"Volatile Reaction\" Kevin MacLeod",
                "(incompetech.com), CC BY 4.0",
                "\"Technological Messup\" Centurion_of_war, CC0",
                "opengameart.org/node/117317"};
        float lineH = o[3] * 0.755f / lines.length;
        for (int i = 0; i < lines.length; i++)
            textFit(c, lines[i], o[0] + 3f * mu,
                    o[1] + o[3] * 0.145f + i * lineH, 2.7f * mu,
                    o[2] - 6f * mu, 0xFFDCE8F5, Paint.Align.LEFT,
                    false, false);
        overlayTextC(c, "Tap anywhere to close", o, 0.945f, 3.0f,
                0xFF9FB4CC, false);
    }

    /**
     * Upcoming-turn arrow (v1.9.33; v1.9.34 speed-scaled
     * 1000-1600 m lookahead after Justin reported it appearing
     * too late): top-centre pill below the position stack,
     * 1-3 chevrons pointing the way the next turn goes (more
     * = sharper) plus metres to the corner, counting down.
     * Direction/severity from TurnArrowModel on the centreline
     * curvature; colour teal/amber/red by severity.
     */
    private void drawTurnArrow(Canvas c) {
        if (!game.turnArrowEnabled || game.track == null) return;
        com.edrift.mt09gp.game.TurnArrowModel.Turn turn =
                com.edrift.mt09gp.game.TurnArrowModel.nextTurn(
                        game.track.cum, game.track.curvature,
                        game.track.length, game.progress,
                        game.speed);
        if (turn.direction == 0) return;
        float pw = 34f * u, ph = 8f * u;
        float px = w / 2 - pw / 2, py = 33.5f * u;
        panel(c, px, py, pw, ph, 0xFF0B0F16, 0.62f);
        int colour = turn.chevrons >= 3 ? 0xFFFF5544
                : turn.chevrons == 2 ? 0xFFFFC400 : 0xFF35E0C8;
        // Chevrons on the side the turn goes, distance beside them.
        float cy = py + ph / 2;
        float chevW = 3.2f * u, chevH = 2.6f * u, gap = 1.1f * u;
        float groupW = turn.chevrons * chevW
                + (turn.chevrons - 1) * gap;
        float gx = turn.direction < 0
                ? px + 3f * u : px + pw - 3f * u - groupW;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.85f * u);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(colour);
        for (int i = 0; i < turn.chevrons; i++) {
            float cx = gx + i * (chevW + gap);
            Path p = new Path();
            if (turn.direction > 0) {
                p.moveTo(cx, cy - chevH);
                p.lineTo(cx + chevW, cy);
                p.lineTo(cx, cy + chevH);
            } else {
                p.moveTo(cx + chevW, cy - chevH);
                p.lineTo(cx, cy);
                p.lineTo(cx + chevW, cy + chevH);
            }
            c.drawPath(p, paint);
        }
        String dist = turn.distanceM < 15f ? "NOW"
                : Math.round(turn.distanceM / 10f) * 10 + "m";
        float tx = turn.direction < 0
                ? px + pw - 3f * u : px + 3f * u;
        text(c, dist, tx, cy + 1.35f * u, 3.8f * u, Color.WHITE,
                turn.direction < 0 ? Paint.Align.RIGHT
                        : Paint.Align.LEFT, true, false);
    }

    // ------------------------------------------------------------------- HUD
    private void drawHud(Canvas c) {
        drawMap(c);
        // position top-centre
        String pos = game.mode == GameState.MODE_TIME_TRIAL ? "TT" : ordinal(game.position) + " / 6";
        panel(c, w / 2 - 11f * u, 1.6f * u, 22f * u, 9.5f * u, 0xFF0B0F16, 0.62f);
        text(c, pos, w / 2, 8.6f * u, 6.2f * u, Color.WHITE, Paint.Align.CENTER, true, true);
        text(c, "LAP " + Math.min(game.lap, game.lapsTotal) + "/" + game.lapsTotal + "   " + fmtTime(game.raceTime),
                w / 2, 14.6f * u, 3.4f * u, Color.WHITE, Paint.Align.CENTER, true, false);
        if (game.bestLap > 0)
            text(c, "BEST " + fmtTime(game.bestLap), w / 2, 18.6f * u, 3f * u, 0xFFBFE3FF,
                    Paint.Align.CENTER, false, false);
        if (game.phase == GameState.Phase.RACE) {
            float tt = game.surface.tyreTempC;
            int tc = tt < 65f ? 0xFF7FC4FF : tt > 112f ? 0xFFFF7043 : 0xFF8FE388;
            text(c, "TYRE " + Math.round(tt) + "\u00B0C", w / 2, 22.5f * u,
                    2.9f * u, tc, Paint.Align.CENTER, true, false);
        }
        if (game.phase == GameState.Phase.RACE) {
            text(c, String.format(Locale.US,
                    "%s  WEAR %d%%  S%d %+.2f",
                    game.weather.name(),
                    Math.round(game.conditions.tyreWear * 100f),
                    game.currentSector + 1,
                    game.sectorDelta),
                    w / 2, 26.5f * u, 2.8f * u,
                    game.conditions.needsPit() ? 0xFFFF7043 : 0xFFDCE8F5,
                    Paint.Align.CENTER, true, false);
            if (game.conditions.messageTimer > 0)
                text(c, game.conditions.message, w / 2, 31f * u, 3.2f * u,
                        0xFFFFC400, Paint.Align.CENTER, true, false);
            drawTurnArrow(c);
            button(c, w - 13.5f * u, 51f * u, 11f * u, 7.5f * u,
                    "RW " + game.rewindUses, false, game.rewindUses > 0);
            if (game.cornerFeedbackEnabled
                    && game.cornerFeedback.messageTimer > 0) {
                panel(c, w * 0.36f, h * 0.62f, w * 0.28f, 11f * u,
                        0xFF0B0F16, 0.78f);
                text(c, game.cornerFeedback.lastCorner + "  "
                                + game.cornerFeedback.lastGrade,
                        w / 2, h * 0.62f + 5f * u, 4f * u, 0xFFFFC400,
                        Paint.Align.CENTER, true, true);
                text(c, game.cornerFeedback.lastAdvice, w / 2,
                        h * 0.62f + 9.5f * u, 2.9f * u, Color.WHITE,
                        Paint.Align.CENTER, false, false);
            }
            button(c, w - 13.5f * u, 42f * u, 11f * u, 7.5f * u,
                    game.conditions.pitTimer > 0 ? "PIT..."
                    : game.conditions.pitArmed ? "PIT ON" : "PIT",
                    false, game.conditions.pitArmed);
        }
        if (game.perfHudEnabled) {
            panel(c, w * 0.40f, h - 12f * u, w * 0.20f, 9f * u,
                    0xFF0B0F16, 0.7f);
            text(c, String.format(Locale.US, "%.0f FPS  %.1f ms",
                    game.perfFps, game.perfFrameMs),
                    w / 2, h - 5.5f * u, 3.6f * u, 0xFF8FE388,
                    Paint.Align.CENTER, true, false);
        }
        if (game.offTrack && game.phase == GameState.Phase.RACE) {
            text(c, "OFF TRACK", w / 2, 24f * u, 4f * u, 0xFFFFC400, Paint.Align.CENTER, true, false);
        }
        // Track-change toast (v1.9.12).
        if (game.musicEnabled && game.musicTitleTimer > 0f
                && game.musicTrackIdx >= 0
                && game.phase == GameState.Phase.RACE) {
            panel(c, w / 2 - 30f * u, h * 0.80f, 60f * u, 8f * u,
                    0xFF0B0F16, 0.66f);
            text(c, "\u266A " + com.edrift.mt09gp.audio.MusicModel
                            .TRACKS[game.musicTrackIdx].title.toUpperCase(Locale.US),
                    w / 2, h * 0.80f + 5.4f * u, 3.4f * u,
                    0xFF8FE3FF, Paint.Align.CENTER, true, false);
        }
        drawCluster(c);
        // camera + pause buttons top-right below cluster handled in touch zones
        button(c, w - 13.5f * u, 24f * u, 11f * u, 7.5f * u, "CAM", false, false);
        button(c, w - 13.5f * u, 33f * u, 11f * u, 7.5f * u, "II", false, false);
        if (game.shiftFlash > 0) {
            paint.setAlpha((int) (Math.min(1f, game.shiftFlash * 2.2f) * 255));
            text(c, game.reversing ? "R" : String.valueOf(game.gear), w / 2, h * 0.42f,
                    13f * u, Color.WHITE, Paint.Align.CENTER, true, true);
            paint.setAlpha(255);
        }
    }

    private String ordinal(int p) {
        return p == 1 ? "1st" : p == 2 ? "2nd" : p == 3 ? "3rd" : p + "th";
    }

    private String fmtTime(float s) {
        int m = (int) (s / 60), sec = (int) (s % 60), tenth = (int) ((s * 10) % 10);
        return String.format(Locale.US, "%d:%02d.%d", m, sec, tenth);
    }

    private void drawMap(Canvas c) {
        if (game.track == null) return;
        float mw = 30f * u, mh = 30f * u, mx = 2f * u, my = 2f * u;
        panel(c, mx, my, mw, mh, 0xFF0B0F16, 0.55f);
        TrackData t = game.track;
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int i = 0; i < t.count(); i += 4) {
            minX = Math.min(minX, t.x[i]); maxX = Math.max(maxX, t.x[i]);
            minZ = Math.min(minZ, t.z[i]); maxZ = Math.max(maxZ, t.z[i]);
        }
        float scale = Math.min((mw - 3 * u) / Math.max(1, maxX - minX), (mh - 3 * u) / Math.max(1, maxZ - minZ));
        float ox = mx + mw / 2 - (minX + maxX) / 2 * scale;
        float oy = my + mh / 2 - (minZ + maxZ) / 2 * scale;
        Path path = new Path();
        // v1.9.43: dense spline centreline + round joins so the
        // minimap corners read rounded, not faceted.
        for (int i = 0; i < t.count(); i += 3) {
            float px = ox + t.x[i] * scale, py = oy + t.z[i] * scale;
            if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
        }
        path.close();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.85f * u);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xFFFFFFFF);
        c.drawPath(path, paint);
        // rivals
        paint.setStyle(Paint.Style.FILL);
        for (GameState.Rival r : game.rivals) {
            paint.setColor(0xFFFFC400);
            c.drawCircle(ox + r.px * scale, oy + r.pz * scale, 0.85f * u, paint);
        }
        paint.setColor(0xFFD5001C);
        c.drawCircle(ox + game.px * scale, oy + game.pz * scale, 1.25f * u, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.35f * u);
        paint.setColor(Color.WHITE);
        c.drawCircle(ox + game.px * scale, oy + game.pz * scale, 1.25f * u, paint);
        text(c, t.name.toUpperCase(), mx + mw / 2, my + mh + 4.2f * u, 2.8f * u,
                Color.WHITE, Paint.Align.CENTER, true, false);
    }

    /** Speedo/RPM styled per generation cluster. */
    private void drawCluster(Canvas c) {
        float cw = game.gen == 4 ? 34f * u : game.gen == 3 ? 27f * u : 31f * u;
        // Gen1-3: housing matches the 640x400 face aspect so the bitmap
        // is not vertically squashed/clipped (black-bar report).
        // v1.9.4: Gen1 cluster 2/3 the height, layout scales with it.
        // v1.9.7: Gen2 identical to Gen1, colours inverted (Justin).
        float ch = game.gen == 4 ? 17f * u
                : game.gen <= 2 ? cw * 0.625f * (2f / 3f) : cw * 0.625f;
        float x = w - cw - 2f * u, y = 1.6f * u;
        // housing shape per gen
        paint.setStyle(Paint.Style.FILL);
        // Gen1 light mono LCD; Gen2 same housing, black (inverted).
        paint.setColor(game.gen == 1 ? 0xF2C8CFC4
                : game.gen == 2 ? 0xF205070A : 0xE60A0E14);
        Path housing = new Path();
        if (game.gen <= 2) { // irregular housing outline, face masked to it
            float[][] o = ClusterPainter.GEN1_OUTLINE;
            for (int i = 0; i < o.length; i++) {
                float px2 = x + o[i][0] * cw, py2 = y + o[i][1] * ch;
                if (i == 0) housing.moveTo(px2, py2); else housing.lineTo(px2, py2);
            }
            housing.close();
        } else {
            rect.set(x, y, x + cw, y + ch);
            housing.addRoundRect(rect, 2.4f * u, 2.4f * u, Path.Direction.CW);
        }
        c.drawPath(housing, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.3f * u);
        paint.setColor(game.gen >= 3 ? 0xFF35B6C9 : 0xFF5A6A7E);
        c.drawPath(housing, paint);

        if (ClusterPainter.bitmap != null) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            rect.set(x + 0.8f * u, y + 0.8f * u, x + cw - 0.8f * u,
                    y + ch - 0.8f * u);
            c.save();
            c.clipPath(housing);
            c.drawBitmap(ClusterPainter.bitmap, null, rect, paint);
            c.restore();
            if (game.limiterActive)
                text(c, "SHIFT!", x + cw / 2, y - 0.6f * u, 3.6f * u,
                        0xFFFF2015, Paint.Align.CENTER, true, false);
            return;
        }
        float rpmFrac = Math.min(1f, game.rpm / 12000f);
        // RPM bar with colour zones
        float barX = x + 2.2f * u, barY = y + 2.0f * u, barW = cw - 4.4f * u, barH = 3.1f * u;
        int segs = 28;
        for (int i = 0; i < segs; i++) {
            float f = i / (float) segs;
            boolean lit = f <= rpmFrac;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(!lit ? (game.gen == 1 ? 0xFF9AA39A : 0xFF232B36) : f > 0.88f ? 0xFFFF2015 : f > 0.72f ? 0xFFFFC400 : 0xFF35E0C8);
            float sx = barX + i * barW / segs;
            c.drawRect(sx, barY + (1 - f) * 0.8f * u, sx + barW / segs - 0.18f * u, barY + barH, paint);
        }
        // speed big, gear, mode
        int kmh = Math.round(game.speedKmh());
        text(c, String.valueOf(kmh), x + cw * 0.42f, y + ch - 2.6f * u, 9.5f * u,
                game.gen == 1 ? 0xFF14181E : Color.WHITE, Paint.Align.CENTER, true, false);
        text(c, "km/h", x + cw * 0.42f, y + ch - 0.4f * u, 2.6f * u, 0xFF9FB4CC,
                Paint.Align.CENTER, false, false);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(game.reversing ? 0xFFFFC400 : 0xFF1446A0);
        rect.set(x + cw * 0.74f, y + ch * 0.42f, x + cw * 0.94f, y + ch * 0.88f);
        c.drawRoundRect(rect, 1.2f * u, 1.2f * u, paint);
        text(c, game.reversing ? "R" : String.valueOf(game.gear),
                x + cw * 0.84f, y + ch * 0.80f, 7.5f * u, Color.WHITE, Paint.Align.CENTER, true, false);
        text(c, "STD", x + cw * 0.13f, y + ch - 2.8f * u, 3f * u, 0xFF35E0C8, Paint.Align.CENTER, true, false);
        text(c, String.format(Locale.US, "%.0f", game.rpm), x + cw * 0.13f, y + ch - 6.2f * u,
                2.7f * u, 0xFF9FB4CC, Paint.Align.CENTER, false, false);
        if (game.limiterActive)
            text(c, "SHIFT!", x + cw / 2, y - 0.6f * u, 3.6f * u, 0xFFFF2015, Paint.Align.CENTER, true, false);
    }

    private void drawCountdown(Canvas c) {
        int n = (int) Math.ceil(game.countdown);
        if (n >= 1 && n <= 3) {
            // start lights
            for (int i = 0; i < 5; i++) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(i < (4 - n) * 2 ? 0xFFFF2015 : 0xFF2A0E10);
                c.drawCircle(w / 2 + (i - 2) * 7f * u, h * 0.24f, 2.6f * u, paint);
            }
            text(c, String.valueOf(n), w / 2, h * 0.52f, 20f * u, Color.WHITE,
                    Paint.Align.CENTER, true, true);
        }
        text(c, "Hold phone level — gyro calibrating", w / 2, h * 0.66f, 3.6f * u,
                Color.WHITE, Paint.Align.CENTER, true, false);
    }

    private void drawCinematic(Canvas c) {
        float mu = MenuLayout.unit(w, h);
        textFit(c, TrackData.NAMES[game.trackIdx].toUpperCase(), w / 2, h * 0.13f, 7f * mu, w * 0.92f,
                Color.WHITE, Paint.Align.CENTER, true, true);
        textFit(c, game.weather.name() + "  \u2022  " + game.lapsTotal + " LAPS  \u2022  GEN " + game.gen + " MT-09",
                w / 2, h * 0.20f, 3.6f * mu, w * 0.92f, 0xFFDCE8F5, Paint.Align.CENTER, true, false);
        if (game.mode != GameState.MODE_TIME_TRIAL)
            text(c, "Rivals: Falcon-9 defender - Viper-93 late braker - "
                            + "Comet-20 wet - Turbo-1 charger - Storm-33 smooth",
                    w / 2, h * 0.245f, 2.7f * u, 0xFFBFE3FF,
                    Paint.Align.CENTER, false, false);
        drawDarkSideLogoLine(c, w / 2 - Math.min(w * 0.17f, 20f * u), h * 0.275f,
                Math.min(w * 0.34f, 40f * u), 3.0f * u, 0.92f);
        button(c, w - 24f * u, h - 13f * u, 20f * u, 8f * u, "SKIP ▸", false, false);
    }

    private float[][] pauseButtons() {
        float[] d = MenuLayout.dialogRect(w, h);
        float mu = MenuLayout.unit(w, h);
        float ix = d[0] + 3f * mu, iw = d[2] - 6f * mu;
        float half = (iw - 2f * mu) / 2f;
        float y0 = d[1] + d[3] * 0.40f, rh = d[3] * 0.115f, step = d[3] * 0.14f;
        return new float[][]{
            {ix, y0, iw, rh},
            {ix, y0 + step, half, rh},
            {ix + half + 2f * mu, y0 + step, half, rh},
            {ix, y0 + 2 * step, half, rh},
            {ix + half + 2f * mu, y0 + 2 * step, half, rh},
            {ix, y0 + 3 * step, iw, rh}};
    }

    private void drawPause(Canvas c) {
        float[] d = MenuLayout.dialogRect(w, h);
        float mu = MenuLayout.unit(w, h);
        panel(c, d[0], d[1], d[2], d[3], 0xFF0B0F16, 0.92f);
        drawDarkSideLogo(c, w / 2, d[1] + d[3] * 0.13f,
                Math.min(d[2] * 0.62f, 30f * mu), 0.95f);
        textFit(c, "PAUSED", w / 2, d[1] + d[3] * 0.345f, 6.2f * mu,
                d[2] * 0.92f, Color.WHITE, Paint.Align.CENTER, true, true);
        float[][] b = pauseButtons();
        button(c, b[0], "RESUME", true, false);
        button(c, b[1], "PHOTO", false, false);
        button(c, b[2], "REPLAY", false, !game.lastLapRecording.isEmpty());
        button(c, b[3], "REWIND", false, game.rewindUses > 0);
        button(c, b[4], "RESTART", false, false);
        button(c, b[5], "QUIT TO MENU", false, false);
        if (game.musicEnabled && game.musicTrackIdx >= 0)
            textFit(c, "\u266A " + com.edrift.mt09gp.audio.MusicModel
                            .TRACKS[game.musicTrackIdx].title
                            .toUpperCase(Locale.US),
                    w / 2, d[1] + d[3] * 0.965f, 2.8f * mu, d[2] * 0.92f,
                    0xFF8FE3FF, Paint.Align.CENTER, true, false);
    }

    private float[][] finishButtons() {
        float[] d = MenuLayout.dialogRect(w, h);
        float mu = MenuLayout.unit(w, h);
        float ix = d[0] + 3f * mu, iw = d[2] - 6f * mu;
        float bw = (iw - 4f * mu) / 3f;
        float y = d[1] + d[3] * 0.84f;
        return new float[][]{
            {ix, y, bw, d[3] * 0.115f},
            {ix + bw + 2f * mu, y, bw, d[3] * 0.115f},
            {ix + 2 * (bw + 2f * mu), y, bw, d[3] * 0.115f}};
    }

    private void drawFinish(Canvas c) {
        float[] d = MenuLayout.dialogRect(w, h);
        float mu = MenuLayout.unit(w, h);
        panel(c, d[0], d[1], d[2], d[3], 0xFF0B0F16, 0.92f);
        drawDarkSideLogo(c, w / 2, d[1] + d[3] * 0.11f,
                Math.min(d[2] * 0.62f, 30f * mu), 0.95f);
        textFit(c, "FINISH", w / 2, d[1] + d[3] * 0.29f, 7f * mu,
                d[2] * 0.92f, Color.WHITE, Paint.Align.CENTER, true, true);
        textFit(c, ordinal(game.finishPosition), w / 2,
                d[1] + d[3] * 0.50f, 14f * mu, d[2] * 0.92f,
                game.finishPosition == 1 ? 0xFFFFC400 : Color.WHITE,
                Paint.Align.CENTER, true, true);
        overlayTextC(c, "Race time  " + fmtTime(game.raceTime), d, 0.585f,
                3.9f, 0xFFDCE8F5, false);
        if (game.bestLap > 0)
            overlayTextC(c, "Best lap  " + fmtTime(game.bestLap)
                    + (game.newPersonalBest ? "  NEW PB!" : "")
                    + "   Sectors " + fmtTime(game.lastSectors[0])
                    + " / " + fmtTime(game.lastSectors[1])
                    + " / " + fmtTime(game.lastSectors[2]),
                    d, 0.64f, 3.3f, 0xFFBFE3FF, false);
        if (game.mode == GameState.MODE_CHAMPIONSHIP)
            overlayTextC(c, game.championship.complete
                    ? game.championship.trophyLine()
                    : "Championship P" + game.championship.playerStanding()
                    + " \u2014 " + game.championship.points[0] + " pts",
                    d, 0.695f, 3.6f, 0xFFFFC400, true);
        overlayTextC(c, game.cornerFeedback.summary(), d, 0.745f, 3.0f,
                0xFFBFE3FF, false);
        overlayTextC(c, "+" + game.lastXpAward + " XP \u2014 Lv"
                + game.progression.level() + " " + game.progression.licence(),
                d, 0.795f, 3.1f, 0xFF8FE388, true);
        float[][] b = finishButtons();
        button(c, b[0], "SHARE CARD", false, false);
        button(c, b[1], "REPLAY", false, !game.lastLapRecording.isEmpty());
        button(c, b[2], game.mode == GameState.MODE_CHAMPIONSHIP
                && !game.championship.complete
                ? "NEXT ROUND" : "BACK TO MENU", true, false);
    }

    // -------------------------------------------------------------- controls
    private RectF throttleRect() { return new RectF(w - 21f * u, h - 30f * u, w - 2.5f * u, h - 3f * u); }
    private RectF brakeRect() { return new RectF(w - 40f * u, h - 24f * u, w - 23f * u, h - 3f * u); }
    private RectF shiftUpRect() { return new RectF(2.5f * u, h - 30f * u, 15f * u, h - 17f * u); }
    private RectF shiftDnRect() { return new RectF(2.5f * u, h - 15f * u, 15f * u, h - 3f * u); }

    private void drawControls(Canvas c) {
        if (game.phase == GameState.Phase.CINEMATIC) return;
        // throttle (grip icon) + brake (pedal icon) bottom-right
        drawPedalButton(c, throttleRect(), true, game.throttle > 0.05f);
        drawPedalButton(c, brakeRect(), false, game.brake > 0.05f);
        drawShiftButton(c, shiftUpRect(), "+");
        drawShiftButton(c, shiftDnRect(), "−");
        // lean indicator
        float lx = w / 2, ly = h - 6f * u;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.5f * u);
        paint.setColor(0x88FFFFFF);
        c.drawLine(lx - 12f * u, ly, lx + 12f * u, ly, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF35E0C8);
        float leanFrac = GameState.clamp(game.lean / 0.96f, -1, 1);
        c.drawCircle(lx + leanFrac * 12f * u, ly, 1.5f * u, paint);
    }

    private void drawPedalButton(Canvas c, RectF r, boolean throttleBtn, boolean active) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(active ? (throttleBtn ? 0xE6D5001C : 0xE61446A0) : 0x9914181F);
        c.drawRoundRect(r, 2.4f * u, 2.4f * u, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.35f * u);
        paint.setColor(0xCCFFFFFF);
        c.drawRoundRect(r, 2.4f * u, 2.4f * u, paint);
        float cx = r.centerX(), cy = r.centerY();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.85f * u);
        paint.setColor(Color.WHITE);
        if (throttleBtn) {
            // throttle grip: angled cylinder with grip ribs + cable arc
            float gx0 = cx - 3.6f * u, gy0 = cy + 4.6f * u, gx1 = cx + 3.8f * u, gy1 = cy - 4.8f * u;
            c.drawLine(gx0, gy0, gx1, gy1, paint);
            paint.setStrokeWidth(0.55f * u);
            for (int i = 1; i <= 4; i++) {
                float f = i / 5f;
                float px = gx0 + (gx1 - gx0) * f, py = gy0 + (gy1 - gy0) * f;
                c.drawLine(px - 1.7f * u, py - 1.35f * u, px + 1.7f * u, py + 1.35f * u, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            c.drawCircle(gx1, gy1, 1.15f * u, paint);
            text(c, "THROTTLE", cx, r.bottom - 1.6f * u, 2.7f * u, Color.WHITE, Paint.Align.CENTER, true, false);
        } else {
            // brake pedal: lever arm + pedal pad
            c.drawLine(cx + 3.4f * u, cy - 5.2f * u, cx - 0.6f * u, cy + 1.2f * u, paint);
            paint.setStyle(Paint.Style.FILL);
            rect.set(cx - 4.4f * u, cy + 1.2f * u, cx + 2.8f * u, cy + 4.4f * u);
            c.drawRoundRect(rect, 0.9f * u, 0.9f * u, paint);
            paint.setColor(0xFF14181F);
            for (int i = 0; i < 3; i++)
                c.drawRect(cx - 3.6f * u + i * 2.2f * u, cy + 1.9f * u,
                        cx - 2.5f * u + i * 2.2f * u, cy + 3.7f * u, paint);
            text(c, game.reversing ? "REVERSE" : "BRAKE", cx, r.bottom - 1.6f * u, 2.7f * u,
                    Color.WHITE, Paint.Align.CENTER, true, false);
        }
    }

    private void drawShiftButton(Canvas c, RectF r, String label) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x9914181F);
        c.drawRoundRect(r, 2.2f * u, 2.2f * u, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.35f * u);
        paint.setColor(0xCCFFFFFF);
        c.drawRoundRect(r, 2.2f * u, 2.2f * u, paint);
        text(c, label, r.centerX(), r.centerY() + 3.4f * u, 9f * u, Color.WHITE,
                Paint.Align.CENTER, true, false);
    }

    // ----------------------------------------------------------------- touch
    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int idx = e.getActionIndex();
        int pid = e.getPointerId(idx);
        float x = e.getX(idx), y = e.getY(idx);
        synchronized (game) {
            switch (game.phase) {
                case SPLASH:
                    if (action == MotionEvent.ACTION_DOWN) {
                        game.phase = com.edrift.mt09gp.game.IntroModel
                                .afterSplash(game.introEnabled);
                        game.phaseTime = 0;
                    }
                    return true;
                case INTRO:
                    if (action == MotionEvent.ACTION_DOWN) {
                        game.phase = GameState.Phase.MENU;
                        game.phaseTime = 0;
                    }
                    return true;
                case MENU:
                    return menuTouch(e, action, idx, pid, x, y);
                case CINEMATIC:
                    if (action == MotionEvent.ACTION_DOWN) game.skipCinematic();
                    return true;
                case PAUSED:
                    if (action == MotionEvent.ACTION_DOWN) pauseTap(x, y);
                    return true;
                case FINISH:
                    if (action == MotionEvent.ACTION_DOWN) {
                        float[][] fb = finishButtons();
                        if (MenuLayout.in(x, y, fb[0])) {
                            if (listener != null) listener.onShareResultCard();
                        } else if (MenuLayout.in(x, y, fb[1]))
                            game.startReplay();
                        else if (MenuLayout.in(x, y, fb[2])) {
                            if (game.mode == GameState.MODE_CHAMPIONSHIP
                                    && !game.championship.complete) {
                                game.trackIdx = game.championship.nextCircuit();
                                if (listener != null) listener.onStartRace();
                            } else if (listener != null)
                                listener.onBackToMenu();
                        }
                    }
                    return true;
                case PHOTO:
                    if (action == MotionEvent.ACTION_DOWN) {
                        float[][] pb = bottomButtons(2);
                        if (MenuLayout.in(x, y, pb[0])) {
                            if (listener != null) listener.onSavePhoto();
                        } else if (MenuLayout.in(x, y, pb[1])) {
                            game.phase = game.phaseBeforePhoto;
                        } else { dragStartX = x; dragStartY = y; }
                    } else if (action == MotionEvent.ACTION_MOVE) {
                        game.photoAngle += (x - dragStartX) * 0.008f;
                        game.photoHeight = GameState.clamp(
                                game.photoHeight - (y - dragStartY) * 0.01f,
                                0.5f, 4f);
                        dragStartX = x; dragStartY = y;
                    }
                    return true;
                case REPLAY:
                    if (action == MotionEvent.ACTION_DOWN) {
                        float[][] rb = bottomButtons(3);
                        if (MenuLayout.in(x, y, rb[0]))
                            game.replayPlaying = !game.replayPlaying;
                        else if (MenuLayout.in(x, y, rb[1])) {
                            game.replayTime = 0f; game.replayPlaying = true;
                        } else if (MenuLayout.in(x, y, rb[2])) {
                            if (listener != null) listener.onBackToMenu();
                        }
                    }
                    return true;
                default:
                    return raceTouch(e, action, idx, pid, x, y);
            }
        }
    }


    /** Menu touch: selection taps on the left panel, drag-to-orbit on the
     *  showcase bike (right side). Auto-rotate resumes after a delay. */
    private boolean menuTouch(MotionEvent e, int action, int idx, int pid,
                              float x, float y) {
        // Buttons win over the drag zone: EXHAUST/AI/variant sit inside
        // the showcase area and were unreachable before v1.9.5.
        boolean inShowcase = !game.showCredits && !showMore && !showSetup && !showSettings && !showChampionship && !showChallenges && !showProgress && !showLeaderboard && !showEvents
                && MenuLayout.showcaseDrag(x, y, w, h);
        if (action == MotionEvent.ACTION_DOWN) {
            if (inShowcase) {
                showcasePointer = pid;
                showcaseLastX = x;
                showcaseLastMs = e.getEventTime();
                game.showcaseDragging = true;
                game.showcaseVelocity = 0f;
            } else {
                menuTap(x, y);
            }
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE && showcasePointer >= 0) {
            for (int i = 0; i < e.getPointerCount(); i++) {
                if (e.getPointerId(i) != showcasePointer) continue;
                float nx = e.getX(i);
                float dx = nx - showcaseLastX;
                float dt = Math.max(1f, e.getEventTime() - showcaseLastMs) / 1000f;
                float dAngle = dx * 0.011f;
                game.showcaseAngle += dAngle;
                game.showcaseVelocity = GameState.clamp(dAngle / dt, -3.5f, 3.5f);
                showcaseLastX = nx;
                showcaseLastMs = e.getEventTime();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP
                || action == MotionEvent.ACTION_POINTER_UP
                || action == MotionEvent.ACTION_CANCEL) {
            if (pid == showcasePointer || action == MotionEvent.ACTION_CANCEL) {
                showcasePointer = -1;
                game.showcaseDragging = false;
                game.showcaseResumeDelay = 2.5f;
            }
            return true;
        }
        return true;
    }

    private boolean inRect(float x, float y, float rx, float ry, float rw, float rh) {
        return x >= rx && x <= rx + rw && y >= ry && y <= ry + rh;
    }

    private void menuTap(float x, float y) {
        if (game.showCredits) { game.showCredits = false; return; }
        MenuLayout.Layout L = MenuLayout.compute(w, h);
        boolean overlay = showSetup || showSettings || showChampionship
                || showMore || showChallenges || showProgress
                || showLeaderboard || showEvents;
        if (!overlay) {
            for (int i = 0; i < 3; i++)
                if (MenuLayout.in(x, y, L.tabs[i])) { menuTab = i; return; }
        }
        if (overlay) {
            if (MenuLayout.in(x, y, MenuLayout.overlayClose(w, h))) {
                showSetup = showSettings = showChampionship = showMore
                        = showChallenges = showProgress = showLeaderboard
                        = showEvents = false;
                return;
            }
            if (showMore) {
                for (int i = 0; i < 5; i++) {
                    if (!MenuLayout.in(x, y,
                            MenuLayout.overlayRow(w, h, i, 5))) continue;
                    showMore = false;
                    if (i == 0) showChallenges = true;
                    else if (i == 1) showProgress = true;
                    else if (i == 2) showLeaderboard = true;
                    else if (i == 3) showEvents = true;
                    else game.showCredits = true;
                    return;
                }
                return;
            }
            if (showProgress && MenuLayout.in(x, y,
                    MenuLayout.overlayRow(w, h, 4, 5))) {
                game.progression.assistTier =
                        (game.progression.assistTier + 1) % 3;
                if (game.progression.assistTier == 2)
                    game.racingLineEnabled = true;
                if (listener != null) listener.onSettingsChanged();
                return;
            }
            if (showLeaderboard) {
                float[] row = MenuLayout.overlayRow(w, h, 3, 5);
                float mu = MenuLayout.unit(w, h);
                float half = (row[2] - 2f * mu) / 2f;
                if (inRect(x, y, row[0], row[1], half, row[3])
                        && listener != null) listener.onShareGhost();
                else if (inRect(x, y, row[0] + half + 2f * mu, row[1],
                        half, row[3]) && listener != null)
                    listener.onImportGhost();
                return;
            }
            if (showEvents) {
                for (int i = 0; i < 4; i++) {
                    if (!MenuLayout.in(x, y,
                            MenuLayout.overlayRow(w, h, i, 5))) continue;
                    game.applyEvent(i);
                    showEvents = false;
                    if (listener != null) listener.onEventSelected();
                    return;
                }
                return;
            }
            if (showChallenges) return;
            if (showChampionship && MenuLayout.in(x, y,
                    MenuLayout.overlayRow(w, h, 4, 5))) {
                game.championship.start();
                game.championship.active = false;
                game.championship.round = 0;
                if (listener != null) listener.onSettingsChanged();
                return;
            }
            int rowCount = showSettings ? 8 : 5;
            for (int i = 0; i < rowCount; i++) {
                if (!MenuLayout.in(x, y,
                        MenuLayout.overlayRow(w, h, i, rowCount))) continue;
                if (showSetup) {
                    com.edrift.mt09gp.game.BikeSetup su = game.setup();
                    if (i == 0) su.cyclePreset();
                    else if (i == 1) su.cycleCompound();
                    else if (i == 2) su.cycleSuspension(game.progression.setupRange());
                    else if (i == 3) su.cycleGearing(game.progression.setupRange());
                    else su.cycleBrakeBias(game.progression.setupRange());
                } else if (showSettings) {
                    if (i == 0) game.hapticsEnabled = !game.hapticsEnabled;
                    else if (i == 1) game.gyroSensitivity =
                            game.gyroSensitivity >= 1.6f ? 0.6f
                                    : game.gyroSensitivity + 0.2f;
                    else if (i == 2) game.gyroDeadzone =
                            game.gyroDeadzone >= 0.15f ? 0f
                                    : game.gyroDeadzone + 0.03f;
                    else if (i == 3) game.rewindEnabled = !game.rewindEnabled;
                    else if (i == 5) game.weatherFxEnabled =
                            !game.weatherFxEnabled;
                    else if (i == 6) game.introEnabled =
                            !game.introEnabled;
                    else if (i == 7) game.turnArrowEnabled =
                            !game.turnArrowEnabled;
                    else {
                        if (game.generousLimits && game.cornerFeedbackEnabled)
                            game.cornerFeedbackEnabled = false;
                        else if (game.generousLimits)
                            game.generousLimits = false;
                        else {
                            game.generousLimits = true;
                            game.cornerFeedbackEnabled = true;
                        }
                    }
                } else return;
                if (listener != null) listener.onSettingsChanged();
                return;
            }
            return;
        }
        if (MenuLayout.in(x, y, L.mode)) {
            game.cycleMode();
            if (listener != null) listener.onSettingsChanged();
            return;
        }
        if (MenuLayout.in(x, y, L.start)) {
            if (game.mode == GameState.MODE_CHAMPIONSHIP) {
                if (!game.championship.active
                        && !game.championship.complete
                        && game.championship.round == 0)
                    game.championship.start();
                else if (game.championship.complete)
                    game.championship.start();
                game.trackIdx = game.championship.nextCircuit();
            }
            if (listener != null) listener.onStartRace();
            return;
        }
        if (MenuLayout.in(x, y, L.variantCaption)
                || (menuTab == MenuLayout.TAB_GARAGE
                && MenuLayout.in(x, y, L.variantBtn))) {
            int n = com.edrift.mt09gp.bike.GenerationRegistry
                    .entry(game.gen).variants.length;
            game.variant = (game.variant + 1) % n;
            if (listener != null) listener.onRiderChanged();
            return;
        }
        if (menuTab == MenuLayout.TAB_GARAGE) {
            for (int i = 0; i < 4; i++) {
                if (MenuLayout.in(x, y, L.gens[i])) {
                    game.selectGeneration(i + 1);
                    game.selectColour(game.colourIdx,
                            safeColourNames(game.gen).length);
                    if (listener != null) listener.onBikeChanged();
                    return;
                }
            }
            String[] colours = safeColourNames(game.gen);
            for (int i = 0; i < colours.length; i++) {
                if (MenuLayout.in(x, y, L.colourCell(i, colours.length))) {
                    game.selectColour(i, colours.length);
                    if (listener != null) listener.onBikeChanged();
                    return;
                }
            }
            for (int i = 0; i < BikeFactory.riderCount()
                    && i < L.riders.length; i++) {
                if (MenuLayout.in(x, y, L.riders[i])) {
                    if (!game.progression.outfitUnlocked(i)) {
                        game.conditions.say(i == 8
                                ? "Dark Side suit unlocks at Lv2"
                                : "Gold Champion suit unlocks at Lv5");
                        return;
                    }
                    game.selectRider(i, BikeFactory.riderCount());
                    if (listener != null) listener.onRiderChanged();
                    return;
                }
            }
            if (MenuLayout.in(x, y, L.exhaust)) {
                game.cycleExhaust();
                if (listener != null) listener.onExhaustChanged();
                invalidate();
                return;
            }
            if (MenuLayout.in(x, y, L.setup)) { showSetup = true; return; }
        } else if (menuTab == MenuLayout.TAB_RACE) {
            for (int i = 0; i < TrackData.NAMES.length
                    && i < L.circuits.length; i++) {
                if (MenuLayout.in(x, y, L.circuits[i])) {
                    if (game.trackIdx != i) {
                        game.trackIdx = i;
                        if (listener != null) listener.onTrackChanged();
                    }
                    return;
                }
            }
            if (MenuLayout.in(x, y, L.weather)) {
                if (!game.weatherLocked) { game.weatherLocked = true; }
                else {
                    GameState.Weather[] ws = GameState.Weather.values();
                    int ni = game.weather.ordinal() + 1;
                    if (ni >= ws.length) {
                        game.weatherLocked = false; game.rollWeather();
                    } else game.weather = ws[ni];
                }
                return;
            }
            if (MenuLayout.in(x, y, L.ai)) {
                game.difficulty = (game.difficulty + 1) % 3;
                if (listener != null) listener.onRiderChanged();
                return;
            }
            if (MenuLayout.in(x, y, L.championship)) {
                showChampionship = true; return;
            }
            if (MenuLayout.in(x, y, L.more)) { showMore = true; return; }
        } else {
            if (MenuLayout.in(x, y, L.music)) {
                if (!game.musicEnabled) {
                    game.musicEnabled = true; game.musicInstrumental = false;
                } else if (!game.musicInstrumental)
                    game.musicInstrumental = true;
                else game.musicEnabled = false;
                if (listener != null) listener.onMusicChanged();
                invalidate();
                return;
            }
            if (MenuLayout.in(x, y, L.musicVol)) {
                game.cycleMusicVolume();
                if (game.musicVolume > 0) game.musicEnabled = true;
                if (listener != null) listener.onMusicChanged();
                invalidate();
                return;
            }
            if (MenuLayout.in(x, y, L.engineVol)) {
                game.cycleEngineVolume();
                if (listener != null) listener.onMusicChanged();
                invalidate();
                return;
            }
            if (MenuLayout.in(x, y, L.line)) {
                game.racingLineEnabled = !game.racingLineEnabled;
                if (listener != null) listener.onRiderChanged();
                invalidate();
                return;
            }
            if (MenuLayout.in(x, y, L.gyro)) {
                game.gyroEnabled = !game.gyroEnabled;
                if (game.gyroEnabled && listener != null)
                    listener.onCalibrateGyro();
                return;
            }
            if (MenuLayout.in(x, y, L.perf)) {
                game.perfHudEnabled = !game.perfHudEnabled;
                if (listener != null) listener.onSettingsChanged();
                return;
            }
            if (MenuLayout.in(x, y, L.settingsBtn)) {
                showSettings = true; return;
            }
        }
    }

    private void pauseTap(float x, float y) {
        float[][] b = pauseButtons();
        if (MenuLayout.in(x, y, b[0])) {
            game.phase = GameState.Phase.RACE;
        } else if (MenuLayout.in(x, y, b[1])) {
            game.phaseBeforePhoto = GameState.Phase.PAUSED;
            game.phase = GameState.Phase.PHOTO;
        } else if (MenuLayout.in(x, y, b[2])) {
            game.startReplay();
        } else if (MenuLayout.in(x, y, b[3])) {
            game.phase = GameState.Phase.RACE;
            game.rewind();
        } else if (MenuLayout.in(x, y, b[4])) {
            if (listener != null) listener.onStartRace();
        } else if (MenuLayout.in(x, y, b[5])) {
            if (listener != null) listener.onBackToMenu();
        }
    }

    private boolean raceTouch(MotionEvent e, int action, int idx, int pid, float x, float y) {
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (throttleRect().contains(x, y)) {
                throttlePointer = pid; game.throttle = 1f; return true;
            }
            if (brakeRect().contains(x, y)) {
                brakePointer = pid; game.brake = 1f; return true;
            }
            if (shiftUpRect().contains(x, y)) { game.shift(true); return true; }
            if (shiftDnRect().contains(x, y)) { game.shift(false); return true; }
            if (inRect(x, y, w - 13.5f * u, 24f * u, 11f * u, 7.5f * u)) {
                game.cameraMode = (game.cameraMode + 1) % 3; return true;
            }
            if (inRect(x, y, w - 13.5f * u, 33f * u, 11f * u, 7.5f * u)) {
                if (game.phase == GameState.Phase.RACE) game.phase = GameState.Phase.PAUSED;
                return true;
            }
            if (inRect(x, y, w - 13.5f * u, 42f * u, 11f * u, 7.5f * u)) {
                game.requestPit(); return true;
            }
            if (inRect(x, y, w - 13.5f * u, 51f * u, 11f * u, 7.5f * u)) {
                game.rewind(); return true;
            }
            if (dragPointer == -1) {
                dragPointer = pid; dragStartX = x; dragStartY = y; dragLastY = y; dragMoved = false;
            }
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < e.getPointerCount(); i++) {
                if (e.getPointerId(i) == dragPointer) {
                    float dx = e.getX(i) - dragStartX;
                    float dy = e.getY(i) - dragLastY;
                    if (Math.abs(dx) > 8 || Math.abs(e.getY(i) - dragStartY) > 8) dragMoved = true;
                    game.dragLean = GameState.clamp(dx / (w * 0.16f), -1f, 1f);
                    // drag up/down shifts, ~54dp per gear
                    float shiftPx = 54f * getResources().getDisplayMetrics().density;
                    if (dy < -shiftPx * 0.5f) { game.shift(true); dragLastY = e.getY(i); }
                    else if (dy > shiftPx * 0.5f) { game.shift(false); dragLastY = e.getY(i); }
                    else if (Math.abs(e.getY(i) - dragLastY) > shiftPx) dragLastY = e.getY(i);
                }
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP
                || action == MotionEvent.ACTION_CANCEL) {
            if (pid == throttlePointer) { throttlePointer = -1; game.throttle = 0f; }
            if (pid == brakePointer) { brakePointer = -1; game.brake = 0f; }
            if (pid == dragPointer) { dragPointer = -1; game.dragLean = 0f; }
            if (action == MotionEvent.ACTION_CANCEL) {
                throttlePointer = brakePointer = dragPointer = -1;
                game.throttle = 0; game.brake = 0; game.dragLean = 0;
            }
            return true;
        }
        return true;
    }
}
