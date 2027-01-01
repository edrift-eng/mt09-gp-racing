package com.edrift.mt09gp.game;

/** v1.9.31 intro montage flow + letterbox maths (pure, tested). */
public final class IntroModel {
    public static final int VIDEO_W = 540, VIDEO_H = 960;
    public static final float DURATION_S = 22.6f;

    private IntroModel() {}

    /** Phase after the splash: intro montage, or straight to menu
     *  when the player disabled it in Settings. */
    public static GameState.Phase afterSplash(boolean introEnabled) {
        return introEnabled ? GameState.Phase.INTRO
                : GameState.Phase.MENU;
    }

    /** Largest centred rect with the video aspect inside the screen
     *  (letterbox, never stretched). Returns {x, y, w, h}. */
    public static float[] fitRect(float screenW, float screenH) {
        float scale = Math.min(screenW / VIDEO_W, screenH / VIDEO_H);
        float w = VIDEO_W * scale, h = VIDEO_H * scale;
        return new float[]{(screenW - w) / 2f, (screenH - h) / 2f, w, h};
    }
}
