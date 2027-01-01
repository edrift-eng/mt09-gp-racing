package com.edrift.mt09gp.game;

/**
 * Cockpit mirror reflection viewpoint derived every frame from the
 * bike's actual physics state: lean roll, suspension pitch (fork
 * dive / rear squat), steering angle, suspension travel, rider
 * hang-off/head shift and speed vibration. Pure Java, headless
 * testable. Local bike space: +X right, +Y up, -Z forward.
 */
public final class MirrorReflection {
    private MirrorReflection() {}

    public static final class View {
        public final float[] eye = new float[3];
        public final float[] look = new float[3];
        public final float[] up = new float[3];
        /** Reflected view direction in bike-local space (for UV shift). */
        public final float[] localDir = new float[3];
    }

    public static View compute(float px, float py, float pz,
                               float heading, float lean, float pitch,
                               float steerAngle, float forkTravel,
                               float rearTravel, float hangOff,
                               float headYaw, float speed, float time,
                               int side, float mirrorCx, float mirrorCy) {
        float speedT = clamp(Math.abs(speed) / 30f, 0f, 1f);
        float vib = (float) Math.sin(time * 47f + side * 1.7f)
                * 0.0016f * speedT;
        // Mirror head local position: steering rotates it about the
        // steering axis, fork dive drops it, vibration shakes it.
        float mx = side * mirrorCx, my = mirrorCy - forkTravel * 0.55f + vib;
        float mz = -0.370f;
        float[] steered = rotY(mx, mz + 0.42f, steerAngle);
        mx = steered[0];
        mz = steered[1] - 0.42f;
        // Rider eye: hang-off + head look shift the viewpoint, rear
        // squat drops it slightly.
        float ex = hangOff * 0.85f + (float) Math.sin(headYaw) * 0.05f;
        float ey = 1.42f - rearTravel * 0.30f - vib * 0.6f;
        float ez = 0.12f;
        // Reflect eye->mirror ray about the mirror normal (angled
        // outboard, steering-rotated with the bars).
        float[] n = norm(new float[]{side * 0.38f, 0.10f, 1f});
        float[] nr = rotY(n[0], n[2], steerAngle * 1.8f);
        n = norm(new float[]{nr[0], n[1], nr[1]});
        float[] incident = norm(new float[]{mx - ex, my - ey, mz - ez});
        float d = incident[0] * n[0] + incident[1] * n[1] + incident[2] * n[2];
        float[] dir = norm(new float[]{
                incident[0] - 2f * d * n[0],
                incident[1] - 2f * d * n[1],
                incident[2] - 2f * d * n[2]});
        View v = new View();
        System.arraycopy(dir, 0, v.localDir, 0, 3);
        float[] eyeW = localToWorld(px, py, pz, heading, lean, pitch,
                mx, my, mz);
        float[] dirW = dirToWorld(heading, lean, pitch, dir);
        float[] upW = dirToWorld(heading, lean, pitch,
                new float[]{0f, 1f, 0f});
        System.arraycopy(eyeW, 0, v.eye, 0, 3);
        v.look[0] = eyeW[0] + dirW[0] * 12f;
        v.look[1] = eyeW[1] + dirW[1] * 12f;
        v.look[2] = eyeW[2] + dirW[2] * 12f;
        System.arraycopy(upW, 0, v.up, 0, 3);
        return v;
    }

    /** UV shift so a cadenced reflection texture still tracks physics
     *  between refreshes: direction change since render, in UV units. */
    public static float[] uvShift(View rendered, View current) {
        if (rendered == null || current == null) return new float[]{0f, 0f};
        float dx = current.localDir[0] - rendered.localDir[0];
        float dy = current.localDir[1] - rendered.localDir[1];
        return new float[]{clamp(dx * 0.55f, -0.16f, 0.16f),
                clamp(-dy * 0.55f, -0.16f, 0.16f)};
    }

    private static float[] rotY(float x, float z, float ang) {
        float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
        return new float[]{x * c + z * s, -x * s + z * c};
    }

    private static float[] localToWorld(float px, float py, float pz,
                                        float heading, float lean,
                                        float pitch,
                                        float lx, float ly, float lz) {
        float[] r = pitchRoll(lx, ly, lz, lean, pitch);
        float ch = (float) Math.cos(heading), sh = (float) Math.sin(heading);
        return new float[]{
                px + r[0] * ch - r[2] * sh,
                py + r[1],
                pz + r[0] * sh + r[2] * ch};
    }

    private static float[] dirToWorld(float heading, float lean, float pitch,
                                      float[] d) {
        float[] r = pitchRoll(d[0], d[1], d[2], lean, pitch, true);
        float ch = (float) Math.cos(heading), sh = (float) Math.sin(heading);
        return norm(new float[]{
                r[0] * ch - r[2] * sh, r[1], r[0] * sh + r[2] * ch});
    }

    private static float[] pitchRoll(float lx, float ly, float lz,
                                     float lean, float pitch) {
        return pitchRoll(lx, ly, lz, lean, pitch, false);
    }

    /** Suspension pitch about contact patch, then lean roll (-lean Z),
     *  matching GlRenderer.bikeMatrix / bikeLocalToWorld conventions. */
    private static float[] pitchRoll(float lx, float ly, float lz,
                                     float lean, float pitch, boolean dir) {
        float y = dir ? ly : ly - 0.31f;
        float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        float py = y * cp - lz * sp;
        float pz = y * sp + lz * cp;
        if (!dir) py += 0.31f;
        float cl = (float) Math.cos(lean), sl = (float) Math.sin(lean);
        return new float[]{lx * cl + py * sl, -lx * sl + py * cl, pz};
    }

    private static float[] norm(float[] a) {
        float l = (float) Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
        if (l < 1e-8f) return new float[]{0f, 0f, 1f};
        return new float[]{a[0] / l, a[1] / l, a[2] / l};
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
