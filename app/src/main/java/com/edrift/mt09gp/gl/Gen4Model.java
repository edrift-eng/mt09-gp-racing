package com.edrift.mt09gp.gl;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES30;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import com.edrift.mt09gp.bike.BikeFactory;
import com.edrift.mt09gp.bike.Gen4ModelData;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * VTX Gen4 model renderer (CC BY-NC-SA, see Gen4ModelData). Lazy-loaded
 * only when a Gen4 bike is drawn; any failure leaves {@link #failed} set
 * and the caller falls back to the procedural Gen4 (v1.8.8).
 * Groups are drawn with caller-supplied matrices so steering, fork dive,
 * swingarm squat and wheel spin follow the game physics.
 */
final class Gen4Model {
    boolean failed = false;
    String failReason = "";
    private boolean tried = false;
    private int prog = 0, atlasTex = 0;
    private int aPos, aNorm, aUv, aTint, aData, aAlpha;
    private int uMvp, uModel, uCamPos, uSunDir, uSunCol, uAmb, uFogCol,
            uFogDen, uHaze, uTime, uTex, uPrimary, uSecondary, uWheel,
            uFork, uBrake;
    private static final class GlGroup {
        int vbo, ibo, count, groupId;
        boolean transparent;
    }
    private GlGroup[][] groups; // [lod][group]

    /** Steering axis point / rake, swingarm pivot (bike-local, metres). */
    static final float STEER_PIVOT_Y = 1.00f, STEER_PIVOT_Z = -0.50f;
    static final float STEER_RAKE_DEG = 25f;
    static final float SWING_PIVOT_Y = 0.42f, SWING_PIVOT_Z = 0.16f;
    static final float FRONT_CENTRE_Y = 0.307f, REAR_CENTRE_Y = 0.321f;
    /** Model bar-end mirror centre (x magnitude, y, z), bike-local. */
    static final float[] MIRROR_CENTRE = {0.475f, 1.015f, -0.235f};

    boolean ensureLoaded(Context ctx) {
        if (groups != null) return true;
        if (tried) return false;
        tried = true;
        try {
            InputStream in = ctx.getAssets().open(Gen4ModelData.ASSET_BIN);
            Gen4ModelData data = Gen4ModelData.parse(in);
            in.close();
            in = ctx.getAssets().open(Gen4ModelData.ASSET_ATLAS);
            Bitmap bmp = BitmapFactory.decodeStream(in);
            in.close();
            if (bmp == null) throw new IllegalStateException("atlas decode");
            int[] t = new int[1];
            GLES30.glGenTextures(1, t, 0);
            atlasTex = t[0];
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlasTex);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0);
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
            bmp.recycle();
            prog = compile(VS, FS);
            if (prog == 0) throw new IllegalStateException("model shader");
            aPos = GLES30.glGetAttribLocation(prog, "aPos");
            aNorm = GLES30.glGetAttribLocation(prog, "aNorm");
            aUv = GLES30.glGetAttribLocation(prog, "aUv");
            aTint = GLES30.glGetAttribLocation(prog, "aTint");
            aData = GLES30.glGetAttribLocation(prog, "aData");
            aAlpha = GLES30.glGetAttribLocation(prog, "aAlpha");
            uMvp = u("uMvp"); uModel = u("uModel"); uCamPos = u("uCamPos");
            uSunDir = u("uSunDir"); uSunCol = u("uSunCol"); uAmb = u("uAmb");
            uFogCol = u("uFogCol"); uFogDen = u("uFogDen");
            uHaze = u("uHaze"); uTime = u("uTime"); uTex = u("uTex");
            uPrimary = u("uPrimary"); uSecondary = u("uSecondary");
            uWheel = u("uWheel"); uFork = u("uFork"); uBrake = u("uBrake");
            groups = new GlGroup[data.groups.length][];
            for (int lod = 0; lod < data.groups.length; lod++) {
                groups[lod] = new GlGroup[data.groups[lod].length];
                for (int i = 0; i < data.groups[lod].length; i++) {
                    Gen4ModelData.Group src = data.groups[lod][i];
                    GlGroup g = new GlGroup();
                    g.groupId = src.groupId;
                    g.transparent = src.transparent;
                    int[] bufs = new int[2];
                    GLES30.glGenBuffers(2, bufs, 0);
                    g.vbo = bufs[0]; g.ibo = bufs[1];
                    FloatBuffer fb = ByteBuffer
                            .allocateDirect(src.vertices.length * 4)
                            .order(ByteOrder.nativeOrder()).asFloatBuffer();
                    fb.put(src.vertices); fb.position(0);
                    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo);
                    GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER,
                            src.vertices.length * 4, fb, GLES30.GL_STATIC_DRAW);
                    IntBuffer ib = ByteBuffer
                            .allocateDirect(src.indices.length * 4)
                            .order(ByteOrder.nativeOrder()).asIntBuffer();
                    ib.put(src.indices); ib.position(0);
                    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo);
                    GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER,
                            src.indices.length * 4, ib, GLES30.GL_STATIC_DRAW);
                    g.count = src.indices.length;
                    groups[lod][i] = g;
                }
            }
            return true;
        } catch (Throwable e) {
            failed = true;
            failReason = String.valueOf(e);
            groups = null;
            return false;
        }
    }

    void invalidate() { // GL context recreated
        groups = null; prog = 0; atlasTex = 0; tried = false;
    }

    private int u(String name) { return GLES30.glGetUniformLocation(prog, name); }

    private static int compile(String vs, String fs) {
        int v = shader(GLES30.GL_VERTEX_SHADER, vs);
        int f = shader(GLES30.GL_FRAGMENT_SHADER, fs);
        if (v == 0 || f == 0) return 0;
        int p = GLES30.glCreateProgram();
        GLES30.glAttachShader(p, v);
        GLES30.glAttachShader(p, f);
        GLES30.glLinkProgram(p);
        int[] ok = new int[1];
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0);
        return ok[0] != 0 ? p : 0;
    }

    private static int shader(int type, String src) {
        int s = GLES30.glCreateShader(type);
        GLES30.glShaderSource(s, src);
        GLES30.glCompileShader(s);
        int[] ok = new int[1];
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0);
        return ok[0] != 0 ? s : 0;
    }

    /** Lighting state mirrored from the main pipeline each draw. */
    static final class Light {
        float[] vp, camPos, sunDir, sunCol, amb, fogCol;
        float fogDen, haze, time;
    }

    /**
     * Draw one Gen4 bike. groupMats[groupId] is the bike-local transform
     * for each animation group; base is the world bike matrix.
     * Returns draw calls issued.
     */
    int draw(Light light, float[] base, float[][] groupMats, int lod,
             int colourIdx, int variant, boolean brakeLight) {
        if (groups == null) return 0;
        lod = Math.max(0, Math.min(groups.length - 1, lod));
        int[] colours = BikeFactory.colourArgb(4);
        int idx = Math.max(0, Math.min(colours.length - 1, colourIdx));
        int primary = colours[idx];
        int secondary = BikeFactory.accentArgb(4, idx);
        int wheel = BikeFactory.wheelArgb(4, idx);
        // SP: gold KYB forks; Standard/Y-AMT: dark forks. Model is the SP.
        int fork = variant == 1 ? 0xFFC9A227 : 0xFF2A2D30;
        GLES30.glUseProgram(prog);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, atlasTex);
        GLES30.glUniform1i(uTex, 0);
        GLES30.glUniform3f(uCamPos, light.camPos[0], light.camPos[1], light.camPos[2]);
        GLES30.glUniform3f(uSunDir, light.sunDir[0], light.sunDir[1], light.sunDir[2]);
        GLES30.glUniform3f(uSunCol, light.sunCol[0], light.sunCol[1], light.sunCol[2]);
        GLES30.glUniform3f(uAmb, light.amb[0], light.amb[1], light.amb[2]);
        GLES30.glUniform3f(uFogCol, light.fogCol[0], light.fogCol[1], light.fogCol[2]);
        GLES30.glUniform1f(uFogDen, light.fogDen);
        GLES30.glUniform1f(uHaze, light.haze);
        GLES30.glUniform1f(uTime, light.time);
        setColour(uPrimary, primary);
        setColour(uSecondary, secondary);
        setColour(uWheel, wheel);
        setColour(uFork, fork);
        GLES30.glUniform1f(uBrake, brakeLight ? 1f : 0f);
        int calls = 0;
        float[] model = new float[16], mvp = new float[16];
        for (int pass = 0; pass < 2; pass++) {
            boolean transparent = pass == 1;
            if (transparent) {
                GLES30.glEnable(GLES30.GL_BLEND);
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA,
                        GLES30.GL_ONE_MINUS_SRC_ALPHA);
                GLES30.glDepthMask(false);
                GLES30.glDisable(GLES30.GL_CULL_FACE);
            }
            for (GlGroup g : groups[lod]) {
                if (g.transparent != transparent || g.count == 0) continue;
                Matrix.multiplyMM(model, 0, base, 0, groupMats[g.groupId], 0);
                Matrix.multiplyMM(mvp, 0, light.vp, 0, model, 0);
                GLES30.glUniformMatrix4fv(uMvp, 1, false, mvp, 0);
                GLES30.glUniformMatrix4fv(uModel, 1, false, model, 0);
                GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.vbo);
                GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.ibo);
                int stride = Gen4ModelData.VERTEX_FLOATS * 4;
                attrib(aPos, 3, stride, 0);
                attrib(aNorm, 3, stride, 12);
                attrib(aUv, 2, stride, 24);
                attrib(aTint, 3, stride, 32);
                attrib(aData, 4, stride, 44);
                attrib(aAlpha, 1, stride, 60);
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count,
                        GLES30.GL_UNSIGNED_INT, 0);
                calls++;
            }
            if (transparent) {
                GLES30.glDepthMask(true);
                GLES30.glEnable(GLES30.GL_CULL_FACE);
                GLES30.glDisable(GLES30.GL_BLEND);
            }
        }
        return calls;
    }

    private void attrib(int loc, int size, int stride, int offset) {
        if (loc < 0) return;
        GLES30.glEnableVertexAttribArray(loc);
        GLES30.glVertexAttribPointer(loc, size, GLES30.GL_FLOAT, false,
                stride, offset);
    }

    private void setColour(int loc, int argb) {
        GLES30.glUniform3f(loc, ((argb >> 16) & 0xFF) / 255f,
                ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f);
    }

    private static final String VS =
            "#version 300 es\n" +
            "layout(location=0) in vec3 aPos;\n" +
            "layout(location=1) in vec3 aNorm;\n" +
            "layout(location=2) in vec2 aUv;\n" +
            "layout(location=3) in vec3 aTint;\n" +
            "layout(location=4) in vec4 aData;\n" + // mask,emis,rough,metal (+alpha via aData2 packed in tint? no)
            "layout(location=5) in float aAlpha;\n" +
            "uniform mat4 uMvp; uniform mat4 uModel;\n" +
            "out vec3 vWorld; out vec3 vNorm; out vec2 vUv;\n" +
            "out vec3 vTint; out vec4 vData; out float vAlpha;\n" +
            "void main(){ vec4 w = uModel * vec4(aPos,1.0); vWorld = w.xyz;\n" +
            " vNorm = normalize(mat3(uModel) * aNorm); vUv = aUv;\n" +
            " vTint = aTint; vData = aData; vAlpha = aAlpha;\n" +
            " gl_Position = uMvp * vec4(aPos,1.0); }\n";
    private static final String FS =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "in vec3 vWorld; in vec3 vNorm; in vec2 vUv;\n" +
            "in vec3 vTint; in vec4 vData; in float vAlpha;\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec3 uCamPos; uniform vec3 uSunDir; uniform vec3 uSunCol;\n" +
            "uniform vec3 uAmb; uniform vec3 uFogCol; uniform float uFogDen;\n" +
            "uniform float uHaze; uniform float uTime; uniform float uBrake;\n" +
            "uniform vec3 uPrimary; uniform vec3 uSecondary;\n" +
            "uniform vec3 uWheel; uniform vec3 uFork;\n" +
            "layout(location=0) out vec4 frag;\n" +
            "layout(location=1) out vec4 fragEmissive;\n" +
            "void main(){\n" +
            " float mask = vData.x;\n" +
            " bool tyre = mask > 5.5; // plain matte black, no texture\n" +
            " vec4 tex = tyre ? vec4(1.0)\n" +
            "   : texture(uTex, vec2(vUv.x, 1.0 - vUv.y));\n" +
            " vec3 paint = mask > 4.5 && !tyre ? uFork : mask > 2.5 && !tyre ? uWheel\n" +
            "   : mask > 1.5 && !tyre ? uSecondary : mask > 0.5 && !tyre ? uPrimary : vec3(1.0);\n" +
            " vec3 base = pow(max(tyre ? vTint : tex.rgb * vTint * paint, vec3(0.0)), vec3(2.2)); // sRGB -> linear\n" +
            " float rough = tyre ? max(clamp(vData.z, 0.05, 1.0), 0.95)\n" +
            "   : clamp(vData.z, 0.05, 1.0);\n" +
            " float metal = tyre ? 0.0 : clamp(vData.w, 0.0, 1.0);\n" +
            " vec3 N = normalize(vNorm);\n" +
            " if (!gl_FrontFacing) N = -N;\n" +
            " vec3 V = normalize(uCamPos - vWorld);\n" +
            " vec3 L = normalize(uSunDir);\n" +
            " float ndl = max(dot(N, L), 0.0);\n" +
            " float wrap = clamp((dot(N, L) + 0.35) / 1.35, 0.0, 1.0);\n" +
            " vec3 H = normalize(L + V);\n" +
            " float shin = mix(120.0, 8.0, rough);\n" +
            " float spec = pow(max(dot(N, H), 0.0), shin) * (1.0 - rough) * 0.9;\n" +
            " float clearSpec = (mask > 0.5 && mask < 2.5)\n" +
            "   ? pow(max(dot(N, H), 0.0), 260.0) * 0.85 : 0.0;\n" +
            " float fres = pow(1.0 - max(dot(N, V), 0.0), 5.0);\n" +
            " vec3 skyRef = uAmb * (0.6 + fres * 0.55);\n" +
            " float ao = 0.72 + 0.28 * clamp(N.y * 0.5 + 0.5, 0.0, 1.0);\n" +
            " vec3 diffuse = base * (uAmb + uSunCol * mix(ndl, wrap, 0.28)) * ao;\n" +
            " vec3 f0 = mix(vec3(0.04), base, metal);\n" +
            " vec3 col = diffuse + uSunCol * (spec * f0 * 6.0 + clearSpec * 0.10)\n" +
            "   + skyRef * f0 * (0.35 + metal * 1.4);\n" +
            " float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0)\n" +
            "   * clamp(dot(N, L) * 0.5 + 0.5, 0.0, 1.0);\n" +
            " col += pow(vec3(1.0, 0.62, 0.34), vec3(2.2)) * rim * 0.018 * (0.25 + base);\n" +
            " float emis = vData.y;\n" +
            " if (emis > 0.01 && base.r > base.g * 1.8 && base.r > base.b * 1.8)\n" +
            "   emis *= 1.0 + uBrake * 1.6; // tail/brake brightening\n" +
            " vec3 emissive = base * emis;\n" +
            " col += emissive;\n" +
            " float dist = length(uCamPos - vWorld);\n" +
            " float fogF = 1.0 - exp(-uFogDen * uFogDen * dist * dist * 220.0 * uHaze);\n" +
            " fogF = clamp(fogF, 0.0, 0.92);\n" +
            " float sunScatter = pow(max(dot(normalize(vWorld - uCamPos), L), 0.0), 6.0);\n" +
            " vec3 hazeCol = pow(max(uFogCol, vec3(0.0)), vec3(2.2)) + uSunCol * sunScatter * 0.05 * uHaze;\n" +
            " col = mix(col, hazeCol, fogF);\n" +
            " frag = vec4(col, tyre ? vAlpha : tex.a * vAlpha);\n" +
            " fragEmissive = vec4(emissive, 0.0);\n" +
            "}\n";
}
