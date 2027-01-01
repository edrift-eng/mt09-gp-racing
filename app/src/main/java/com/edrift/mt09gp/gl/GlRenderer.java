package com.edrift.mt09gp.gl;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.BitmapFactory;
import android.graphics.Paint;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import com.edrift.mt09gp.bike.BikeFactory;
import com.edrift.mt09gp.bike.MeshData;
import com.edrift.mt09gp.game.CircuitLighting;
import com.edrift.mt09gp.game.ColourModel;
import com.edrift.mt09gp.game.GameState;
import com.edrift.mt09gp.game.ClusterState;
import com.edrift.mt09gp.game.MirrorReflection;
import com.edrift.mt09gp.ui.ClusterPainter;
import com.edrift.mt09gp.game.BikeSpec;
import com.edrift.mt09gp.game.RacingLineOverlay;
import com.edrift.mt09gp.game.SceneryPlacement;
import com.edrift.mt09gp.game.RenderFxModel;
import com.edrift.mt09gp.game.SurfaceGrip;
import com.edrift.mt09gp.game.Sponsors;
import com.edrift.mt09gp.game.TerrainProfile;
import com.edrift.mt09gp.game.TrackData;
import com.edrift.mt09gp.game.TreePlacement;
import com.edrift.mt09gp.game.WorldBuildGate;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Native OpenGL ES 3 renderer. Pipeline: scene renders to an MRT framebuffer
 * (colour + emissive/wet-road mask + depth), emissive-only bloom is blurred
 * at quarter resolution, then a composite pass applies depth-based ambient
 * occlusion, scenery-only radial motion blur, distant depth-of-field,
 * wet-road screen-space reflection and ACES filmic tone mapping. HUD/UI is
 * a separate Android view and is never tone-mapped. Bike materials are PBR
 * (clearcoat paint, heat-tinted exhaust, anisotropic fork/disc, tyre grain)
 * driven by per-vertex material codes in UV.y plus textures/pbr_atlas.png.
 * Late-afternoon sun, volumetric-style layered haze, soft contact shadows.
 * Physics, controls and rider/bike positions are untouched by all of this.
 * Vertex format everywhere: pos3 normal3 colour4 uv2 (12 floats).
 */
public final class GlRenderer implements GLSurfaceView.Renderer {
    private final Context ctx;
    private final GameState game;
    private int width = 1, height = 1;
    private long lastNs = 0;
    private float time = 0f;
    private int frame = 0;
    public volatile boolean trackDirty = true;
    /** v1.9.17: rebuild the world only when circuit/signage/
     *  surface actually changes (quit/start same circuit is free). */
    private final WorldBuildGate worldGate = new WorldBuildGate();
    /** Last world-build breadcrumb for crash screenshots. */
    public volatile String worldStage = "init";
    public volatile int quality = 2; // 2 high, 1 med, 0 low (effects degrade before resolution)
    private float frameMsEma = 16f;
    /** Profiling counters (tools/profile): draw calls last frame. */
    public volatile int drawCallsLastFrame = 0;
    private int drawCallsThisFrame = 0;

    // programs
    private int progMain, progSky, progTex, progPoints, progBlur, progComposite;
    private int aPos, aNorm, aCol, aUv;
    private int uMvp, uModel, uCamPos, uSunDir, uSunCol, uAmb, uFogCol, uFogDen, uWet, uClear, uTime, uAlpha, uVehicle;
    private int uPbrTex, uPbrOn, uRiderPose, uHeadPose, uHaze, uWetness, uSusp;
    private int texEmissive;
    private int blurTex, blurDir;
    private int compScene, compBloom, compDepth, compMask, compExposure,
            compAo, compBlur, compDof, compSsr, compTexel, compNearFar;
    private int skyMvp, skySun, skyTop, skyHor, skyTime, skyCloud;
    private int skyTexU, skyOnU, skyWeatherU;
    private int uWorldTex, uWorldPbr, uWorldOn, uVenue, uRiderTex, uOutfit;
    private int texMvp, texSampler, texAlpha, texUvRect, uPbrRect;
    private int ptMvp, ptSize, ptCol;

    private final float[] proj = new float[16], view = new float[16], vp = new float[16];
    private final float[] model = new float[16], mvp = new float[16], tmpM = new float[16];

    private static final class GlMesh {
        int vbo, ibo, count;
        boolean transparent;
    }
    private final List<GlMesh> worldMeshes = new ArrayList<GlMesh>();
    private final List<GlMesh> signMeshes = new ArrayList<GlMesh>();
    private final List<Integer> signTextures = new ArrayList<Integer>();
    private final List<float[]> signRegions = new ArrayList<float[]>();
    private final Map<String, GlMesh> bikeCache = new HashMap<String, GlMesh>();
    private final Map<String, Integer> decalTextures = new HashMap<String, Integer>();
    private final Map<String, List<GlMesh>> decalMeshes = new HashMap<String, List<GlMesh>>();
    private final Map<String, List<String>> decalTexPaths = new HashMap<String, List<String>>();
    private GlMesh skyMesh, blobShadow, beamMesh, beamPoolMesh, glowMesh;
    private final List<GlMesh> nightMeshes = new ArrayList<GlMesh>();
    // v1.9.18 racing-line overlay ribbon, rebuilt only when
    // circuit/weather/gen/variant changes (braking zones depend on
    // all four); drawn semi-transparent over the road.
    private GlMesh racingLineMesh;
    private int racingLineKey = -1;
    private GlMesh showcaseFloor, showcaseRing;
    private int mirrorFbo = 0, mirrorDepth = 0;
    private final int[] mirrorTex = new int[2]; // left, right
    private final MirrorReflection.View[] mirrorView =
            new MirrorReflection.View[2];
    private final MirrorReflection.View[] mirrorRendered =
            new MirrorReflection.View[2];
    private MirrorReflection.View activeMirrorView;
    private int clusterTex = 0;
    private float clusterTimer = 0f;
    // Post pipeline targets (recreated on surface resize).
    private int sceneFbo = 0, sceneTex = 0, emissiveTex = 0, depthTex = 0;
    private int bloomFboA = 0, bloomTexA = 0, bloomFboB = 0, bloomTexB = 0;
    private int postW = 0, postH = 0;
    private boolean postOk = false;
    private int pbrTex = 0;
    // Packaged texture atlases (v1.9.16): decoded async off the GL
    // thread, uploaded one per frame; procedural shading is the
    // fallback until each atlas arrives (fail-soft, no ANR hitch).
    private static final String[] PACKAGED = {
            "textures/world_albedo.webp", "textures/world_pbr.webp",
            "textures/sky_atlas.webp", "textures/signage_atlas.webp",
            "textures/rider_atlas.webp"};
    private final Bitmap[] packagedBmp = new Bitmap[PACKAGED.length];
    private final boolean[] packagedDone = new boolean[PACKAGED.length];
    private int worldTex = 0, worldPbrTex = 0, skyTex = 0,
            signageTex = 0, riderTex = 0;
    private int quadVbo = 0;
    private float fovBoost = 0f;
    private float lastSpeed = 0f;
    // Dynamic skid-mark trail (player, hard braking/wheelspin), fading.
    private static final int SKID_MAX = 220;
    private final float[] skidX = new float[SKID_MAX];
    private final float[] skidY = new float[SKID_MAX];
    private final float[] skidZ = new float[SKID_MAX];
    private final float[] skidH = new float[SKID_MAX];
    private final float[] skidAge = new float[SKID_MAX];
    private int skidHead = 0;
    private float skidTimer = 0f;
    private static final int MIRROR_W = 256, MIRROR_H = 160;
    // Shaped cockpit mirror glass cached per gen/side in bikeCache.

    private float camX, camY, camZ, lookX, lookY, lookZ, camRoll;
    // VTX Gen4 model (v1.9.0, CC BY-NC-SA): lazy-loaded on first Gen4
    // draw, fail-soft to procedural Gen4 with a visible diagnostic.
    private final Gen4Model gen4Model = new Gen4Model();
    private final Gen4Model.Light gen4Light = new Gen4Model.Light();
    private boolean gen4DiagShown = false;
    private float dynSteer = 0f;
    private int dynVariant = 0;
    // Crash hardening (v1.5.1): every new pipeline stage fails soft.
    private boolean postDisabled = false;
    private boolean emergencyClearOnly = false;
    private int frameErrors = 0;
    private String stage = "init";

    private void diag(String msg) {
        try { android.util.Log.e("MT09GP", msg); } catch (Throwable ignored) {}
        if (game.renderDiag == null || game.renderDiag.length() == 0)
            game.renderDiag = msg;
    }
    private final float[] smp = new float[7];

    public GlRenderer(Context ctx, GameState game) { this.ctx = ctx; this.game = game; }

    // ------------------------------------------------------------------ setup
    public void onSurfaceCreated(GL10 gl, EGLConfig cfg) {
      try {
        stage = "surface created";
        worldGate.surfaceCreated();
        // v1.9.17: drop stale GL ids from any previous context
        // WITHOUT deleting them -- in a fresh context those ids may
        // already belong to new objects, and deleting them corrupts
        // live buffers/textures. Leaking the old context's objects
        // is safe; the driver reclaims them with the context.
        worldMeshes.clear();
        racingLineMesh = null;
        racingLineKey = -1;
        signMeshes.clear();
        signTextures.clear();
        signRegions.clear();
        clusterTex = 0;
        mirrorFbo = 0; mirrorDepth = 0;
        mirrorTex[0] = 0; mirrorTex[1] = 0;
        sceneFbo = bloomFboA = bloomFboB = 0;
        sceneTex = emissiveTex = depthTex = bloomTexA = bloomTexB = 0;
        postOk = false;
        gen4Model.invalidate();
        GLES30.glClearColor(0.55f, 0.72f, 0.9f, 1f);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glEnable(GLES30.GL_CULL_FACE);
        GLES30.glCullFace(GLES30.GL_BACK);
        progMain = programOrFallback("main", VS_MAIN, FS_MAIN, VS_EMERG, FS_EMERG);
        aPos = GLES30.glGetAttribLocation(progMain, "aPos");
        aNorm = GLES30.glGetAttribLocation(progMain, "aNorm");
        aCol = GLES30.glGetAttribLocation(progMain, "aCol");
        aUv = GLES30.glGetAttribLocation(progMain, "aUv");
        uMvp = u(progMain, "uMvp"); uModel = u(progMain, "uModel");
        uCamPos = u(progMain, "uCamPos"); uSunDir = u(progMain, "uSunDir");
        uSunCol = u(progMain, "uSunCol"); uAmb = u(progMain, "uAmb");
        uFogCol = u(progMain, "uFogCol"); uFogDen = u(progMain, "uFogDen");
        uWet = u(progMain, "uWet"); uClear = u(progMain, "uClear");
        uTime = u(progMain, "uTime"); uAlpha = u(progMain, "uAlpha");
        uVehicle = u(progMain, "uVehicle");
        progSky = programOrFallback("sky", VS_SKY, FS_SKY, VS_EMERG_SKY, FS_EMERG_SKY);
        skyMvp = u(progSky, "uMvp"); skySun = u(progSky, "uSunDir");
        skyTop = u(progSky, "uTop"); skyHor = u(progSky, "uHor");
        skyTime = u(progSky, "uTime"); skyCloud = u(progSky, "uCloud");
        skyTexU = u(progSky, "uSkyTex"); skyOnU = u(progSky, "uSkyOn");
        skyWeatherU = u(progSky, "uWeatherIdx");
        uWorldTex = u(progMain, "uWorldTex"); uWorldPbr = u(progMain, "uWorldPbr");
        uWorldOn = u(progMain, "uWorldOn"); uVenue = u(progMain, "uVenue");
        uRiderTex = u(progMain, "uRiderTex"); uOutfit = u(progMain, "uOutfit");
        progTex = programOrFallback("tex", VS_TEX, FS_TEX, VS_TEX, FS_EMERG_TEX);
        texMvp = u(progTex, "uMvp"); texSampler = u(progTex, "uTex"); texAlpha = u(progTex, "uAlpha");
        texUvRect = u(progTex, "uUvRect"); uPbrRect = u(progMain, "uPbrRect");
        progPoints = programOrFallback("points", VS_PT, FS_PT, VS_PT, FS_EMERG_PT);
        ptMvp = u(progPoints, "uMvp"); ptSize = u(progPoints, "uSize"); ptCol = u(progPoints, "uCol");
        uPbrTex = u(progMain, "uPbrTex"); uPbrOn = u(progMain, "uPbrOn");
        uRiderPose = u(progMain, "uRiderPose"); uHeadPose = u(progMain, "uHeadPose");
        uHaze = u(progMain, "uHaze"); uWetness = u(progMain, "uWetness");
        uSusp = u(progMain, "uSusp");
        texEmissive = u(progTex, "uEmissive");
        progBlur = program("blur", VS_POST, FS_BLUR);
        blurTex = u(progBlur, "uTex"); blurDir = u(progBlur, "uDir");
        progComposite = program("composite", VS_POST, FS_COMPOSITE);
        compScene = u(progComposite, "uScene"); compBloom = u(progComposite, "uBloom");
        compDepth = u(progComposite, "uDepth"); compMask = u(progComposite, "uMask");
        compExposure = u(progComposite, "uExposure"); compAo = u(progComposite, "uAo");
        compBlur = u(progComposite, "uBlur"); compDof = u(progComposite, "uDof");
        compSsr = u(progComposite, "uSsr"); compTexel = u(progComposite, "uTexel");
        compNearFar = u(progComposite, "uNearFar");
        if (progBlur == 0 || progComposite == 0) {
            postDisabled = true;
            diag("Post pipeline unavailable (shader) - direct rendering");
        }
        stage = "pbr texture";
        pbrTex = loadAssetTexture(BikeAtlas.ASSET); // single 2048 bike atlas
        worldTex = worldPbrTex = skyTex = signageTex = riderTex = 0;
        startPackagedDecode();
        createQuad();

        skyMesh = upload(sphere(900f, 24, 14, 1f, 1f, 1f));
        blobShadow = upload(disc(1.15f, 0.55f));
        glowMesh = upload(quad(0.16f, 0.07f));
        beamMesh = upload(coneBeam());
        beamPoolMesh = upload(beamPool());
        showcaseFloor = upload(discColoured(2.85f, 0xFF59636E, 1f, 56));
        showcaseRing = upload(annulus(2.85f, 3.02f, 0xFFD5001C, 56));
        createMirrorFbo();
        trackDirty = true;
        bikeCache.clear();
        decalTextures.clear();
        decalMeshes.clear();
        decalTexPaths.clear();
        stage = "surface ready";
      } catch (Throwable t) {
        diag("Renderer init fallback at " + stage + ": " + t);
        postDisabled = true; postOk = false;
      }
    }

    public void onSurfaceChanged(GL10 gl, int w, int h) {
        width = w; height = h;
        try {
            stage = "post targets";
            if (!postDisabled) createPostTargets(w, h);
        } catch (Throwable t) {
            postOk = false; postDisabled = true;
            diag("Post targets failed - direct rendering: " + t);
        }
    }

    private int loadAssetTexture(String path) {
        try {
            java.io.InputStream in = ctx.getAssets().open(path);
            Bitmap bmp = BitmapFactory.decodeStream(in);
            in.close();
            if (bmp == null) return 0;
            int[] t = new int[1];
            GLES30.glGenTextures(1, t, 0);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0]);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT);
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0);
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
            bmp.recycle();
            return t[0];
        } catch (Throwable e) {
            diag("Texture failed " + path + ": " + e);
            return 0;
        }
    }

    private volatile int packagedGen = 0;

    private void startPackagedDecode() {
        final int gen = ++packagedGen;
        for (int i = 0; i < PACKAGED.length; i++) {
            packagedBmp[i] = null; packagedDone[i] = false;
        }
        Thread th = new Thread(new Runnable() {
            public void run() {
                for (int i = 0; i < PACKAGED.length; i++) {
                    Bitmap bmp = null;
                    try {
                        java.io.InputStream in = ctx.getAssets().open(PACKAGED[i]);
                        bmp = BitmapFactory.decodeStream(in);
                        in.close();
                    } catch (Throwable e) {
                        bmp = null;
                    }
                    // v1.9.17: a recreated surface starts a new
                    // decode; the stale thread must not overwrite
                    // slots the new decode/poll already owns.
                    if (gen != packagedGen) {
                        if (bmp != null) bmp.recycle();
                        return;
                    }
                    packagedBmp[i] = bmp;
                    packagedDone[i] = true;
                }
            }
        }, "texture-pack-decode");
        th.setDaemon(true);
        th.start();
    }

    /** Upload at most one decoded atlas per frame (GL thread). */
    private void pollPackagedTextures() {
        for (int i = 0; i < PACKAGED.length; i++) {
            if (!packagedDone[i] || packagedBmp[i] == null) continue;
            Bitmap bmp = packagedBmp[i];
            packagedBmp[i] = null;
            int id = uploadBitmapTextureWrap(bmp,
                    i <= 1 ? GLES30.GL_REPEAT : GLES30.GL_CLAMP_TO_EDGE,
                    i <= 1 ? GLES30.GL_REPEAT : GLES30.GL_CLAMP_TO_EDGE);
            if (i == 0) worldTex = id;
            else if (i == 1) worldPbrTex = id;
            else if (i == 2) skyTex = id;
            else if (i == 3) { signageTex = id; trackDirty = true; }
            else riderTex = id;
            return;
        }
    }

    private int uploadBitmapTextureWrap(Bitmap bmp, int wrapS, int wrapT) {
        int[] tex = new int[1];
        GLES30.glGenTextures(1, tex, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER,
                GLES30.GL_LINEAR_MIPMAP_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER,
                GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrapS);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrapT);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0);
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        bmp.recycle();
        return tex[0];
    }

    /** Bind packaged atlases on units 2-4 for progMain. */
    private void bindPackagedTextures() {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, worldTex);
        GLES30.glUniform1i(uWorldTex, 2);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, worldPbrTex);
        GLES30.glUniform1i(uWorldPbr, 3);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE4);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, riderTex);
        GLES30.glUniform1i(uRiderTex, 4);
        GLES30.glUniform1f(uWorldOn, worldTex != 0 ? 1f : 0f);
        GLES30.glUniform1f(uVenue,
                game.track != null ? game.track.theme : 0);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
    }

    private void createQuad() {
        float[] quad = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
        FloatBuffer fb = ByteBuffer.allocateDirect(quad.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(quad); fb.position(0);
        int[] bufs = new int[1];
        GLES30.glGenBuffers(1, bufs, 0);
        quadVbo = bufs[0];
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, quad.length * 4, fb,
                GLES30.GL_STATIC_DRAW);
    }

    private int makeTexture(int w, int h, int internal, int format, int type) {
        int[] t = new int[1];
        GLES30.glGenTextures(1, t, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0]);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internal, w, h, 0,
                format, type, null);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        return t[0];
    }

    private void deleteTexture(int tex) {
        if (tex != 0) GLES30.glDeleteTextures(1, new int[]{tex}, 0);
    }

    private void deleteFbo(int fbo) {
        if (fbo != 0) GLES30.glDeleteFramebuffers(1, new int[]{fbo}, 0);
    }

    /** MRT scene target + quarter-res bloom ping-pong. Falls back to direct
     *  rendering (postOk=false) if the device rejects the targets. */
    private void createPostTargets(int w, int h) {
        deleteFbo(sceneFbo); deleteFbo(bloomFboA); deleteFbo(bloomFboB);
        deleteTexture(sceneTex); deleteTexture(emissiveTex); deleteTexture(depthTex);
        deleteTexture(bloomTexA); deleteTexture(bloomTexB);
        sceneFbo = bloomFboA = bloomFboB = 0;
        sceneTex = emissiveTex = depthTex = bloomTexA = bloomTexB = 0;
        postOk = false;
        if (w < 16 || h < 16) return;
        postW = w; postH = h;
        sceneTex = makeTexture(w, h, GLES30.GL_RGBA8, GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE);
        emissiveTex = makeTexture(w, h, GLES30.GL_RGBA8, GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE);
        depthTex = makeTexture(w, h, GLES30.GL_DEPTH_COMPONENT24,
                GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTex);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_NONE);
        int[] fb = new int[1];
        GLES30.glGenFramebuffers(1, fb, 0);
        sceneFbo = fb[0];
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, sceneTex, 0);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT1, GLES30.GL_TEXTURE_2D, emissiveTex, 0);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,
                GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, depthTex, 0);
        GLES30.glDrawBuffers(2, new int[]{GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_COLOR_ATTACHMENT1}, 0);
        int status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            diag("Scene MRT incomplete (status=" + status + ") - direct rendering");
            return;
        }
        int bw = Math.max(16, w / 4), bh = Math.max(16, h / 4);
        bloomTexA = makeTexture(bw, bh, GLES30.GL_RGBA8, GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE);
        bloomTexB = makeTexture(bw, bh, GLES30.GL_RGBA8, GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE);
        GLES30.glGenFramebuffers(1, fb, 0); bloomFboA = fb[0];
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboA);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, bloomTexA, 0);
        if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
                != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
            diag("Bloom target A incomplete - direct rendering");
            return;
        }
        GLES30.glGenFramebuffers(1, fb, 0); bloomFboB = fb[0];
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboB);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, bloomTexB, 0);
        status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        int glErr = GLES30.glGetError();
        postOk = status == GLES30.GL_FRAMEBUFFER_COMPLETE && glErr == GLES30.GL_NO_ERROR;
        if (!postOk) diag("Post targets incomplete (status=" + status
                + " glError=" + glErr + ") - direct rendering");
    }

    private void drawFullscreenQuad() {
        GLES30.glDisableVertexAttribArray(1);
        GLES30.glDisableVertexAttribArray(2);
        GLES30.glDisableVertexAttribArray(3);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, quadVbo);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
        GLES30.glDisableVertexAttribArray(0);
    }

    /** Bloom (emissive mask only) + composite: AO, scenery motion blur,
     *  distant DOF, wet-road SSR-lite, ACES tone mapping. Quality tiers
     *  degrade blur/DOF/AO/bloom before ever touching resolution. */
    private void compositePost(boolean menu) {
        int bw = Math.max(16, postW / 4), bh = Math.max(16, postH / 4);
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        GLES30.glDisable(GLES30.GL_BLEND);
        if (quality > 0) {
            // Downsample emissive mask into bloom A, then separable blur.
            GLES30.glUseProgram(progBlur);
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
            GLES30.glUniform1i(blurTex, 0);
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboA);
            GLES30.glViewport(0, 0, bw, bh);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, emissiveTex);
            GLES30.glUniform2f(blurDir, 0f, 0f);
            drawFullscreenQuad();
            int iterations = quality >= 2 ? 2 : 1;
            for (int i = 0; i < iterations; i++) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboB);
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexA);
                GLES30.glUniform2f(blurDir, 1.6f / bw, 0f);
                drawFullscreenQuad();
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, bloomFboA);
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexB);
                GLES30.glUniform2f(blurDir, 0f, 1.6f / bh);
                drawFullscreenQuad();
            }
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glViewport(0, 0, width, height);
        GLES30.glUseProgram(progComposite);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneTex);
        GLES30.glUniform1i(compScene, 0);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomTexA);
        GLES30.glUniform1i(compBloom, 1);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTex);
        GLES30.glUniform1i(compDepth, 2);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, emissiveTex);
        GLES30.glUniform1i(compMask, 3);
        float exposure = menu ? ColourModel.MENU_EXPOSURE
                : game.weather == GameState.Weather.RAIN
                        ? ColourModel.RACE_EXPOSURE_RAIN
                : game.weather == GameState.Weather.CLOUDY
                        ? ColourModel.RACE_EXPOSURE_CLOUDY
                : game.weather == GameState.Weather.NIGHT
                        ? ColourModel.RACE_EXPOSURE_NIGHT
                        : ColourModel.RACE_EXPOSURE_SUNNY;
        GLES30.glUniform1f(compExposure, exposure);
        GLES30.glUniform1f(compAo, quality >= 2 ? 0.55f : quality == 1 ? 0.35f : 0f);
        float blur = menu ? 0f
                : RenderFxModel.motionBlurStrength(game.speed, quality);
        GLES30.glUniform1f(compBlur, blur);
        GLES30.glUniform1f(compDof, menu ? 0f
                : quality >= 2 ? 0.65f : quality == 1 ? 0.35f : 0f);
        GLES30.glUniform1f(compSsr, menu || quality == 0 ? 0f
                : game.weather == GameState.Weather.RAIN ? 0.55f
                : game.weather == GameState.Weather.CLOUDY ? 0.22f : 0f);
        GLES30.glUniform2f(compTexel, 1f / Math.max(1, postW),
                1f / Math.max(1, postH));
        GLES30.glUniform2f(compNearFar, playerCockpit() ? 0.04f : 0.08f, 2600f);
        drawFullscreenQuad();
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glEnable(GLES30.GL_CULL_FACE);
    }

    private int u(int p, String n) { return GLES30.glGetUniformLocation(p, n); }

    /** Never throws: returns 0 and records the driver log on failure.
     *  v1.5 threw here, so one driver-rejected shader killed the app
     *  just after the splash appeared. */
    private int program(String name, String vs, String fs) {
        try {
            int v = shader(name, GLES30.GL_VERTEX_SHADER, vs);
            int f = shader(name, GLES30.GL_FRAGMENT_SHADER, fs);
            if (v == 0 || f == 0) return 0;
            int p = GLES30.glCreateProgram();
            if (p == 0) { diag(name + " program create failed"); return 0; }
            GLES30.glAttachShader(p, v); GLES30.glAttachShader(p, f);
            GLES30.glLinkProgram(p);
            int[] st = new int[1];
            GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, st, 0);
            if (st[0] == 0) {
                diag(name + " shader link failed: "
                        + trimLog(GLES30.glGetProgramInfoLog(p)));
                GLES30.glDeleteProgram(p);
                return 0;
            }
            return p;
        } catch (Throwable t) {
            diag(name + " shader setup failed: " + t);
            return 0;
        }
    }

    private int programOrFallback(String name, String vs, String fs,
                                  String fbVs, String fbFs) {
        int p = program(name, vs, fs);
        if (p != 0) return p;
        postDisabled = true; // scene fallback -> direct rendering, no MRT
        diag(name + " shader fallback engaged - direct rendering");
        return program(name + "-fallback", fbVs, fbFs);
    }

    private static String trimLog(String log) {
        if (log == null) return "";
        log = log.replace('\n', ' ').trim();
        return log.length() > 180 ? log.substring(0, 180) : log;
    }

    private int shader(String name, int type, String src) {
        int s = GLES30.glCreateShader(type);
        if (s == 0) { diag(name + " shader create failed"); return 0; }
        GLES30.glShaderSource(s, src);
        GLES30.glCompileShader(s);
        int[] st = new int[1];
        GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, st, 0);
        if (st[0] == 0) {
            diag(name + " shader compile failed: "
                    + trimLog(GLES30.glGetShaderInfoLog(s)));
            GLES30.glDeleteShader(s);
            return 0;
        }
        return s;
    }

    private void createMirrorFbo() {
        GLES30.glGenTextures(2, mirrorTex, 0);
        for (int i = 0; i < 2; i++) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mirrorTex[i]);
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, MIRROR_W, MIRROR_H, 0,
                    GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        }
        int[] rb = new int[1];
        GLES30.glGenRenderbuffers(1, rb, 0);
        mirrorDepth = rb[0];
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, mirrorDepth);
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT16, MIRROR_W, MIRROR_H);
        int[] fb = new int[1];
        GLES30.glGenFramebuffers(1, fb, 0);
        mirrorFbo = fb[0];
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, mirrorFbo);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D, mirrorTex[0], 0);
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
                GLES30.GL_RENDERBUFFER, mirrorDepth);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
    }

    // ------------------------------------------------------------- mesh upload
    private GlMesh upload(MeshData md) {
        GlMesh m = new GlMesh();
        if (md == null || md.vertices == null || md.indices == null
                || md.vertices.length == 0 || md.indices.length == 0) {
            m.count = 0;
            return m;
        }
        int[] bufs = new int[2];
        GLES30.glGenBuffers(2, bufs, 0);
        m.vbo = bufs[0]; m.ibo = bufs[1];
        FloatBuffer fb = ByteBuffer.allocateDirect(md.vertices.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(md.vertices); fb.position(0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, m.vbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, md.vertices.length * 4, fb, GLES30.GL_STATIC_DRAW);
        IntBuffer ib = ByteBuffer.allocateDirect(md.indices.length * 4)
                .order(ByteOrder.nativeOrder()).asIntBuffer();
        ib.put(md.indices); ib.position(0);
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.ibo);
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, md.indices.length * 4, ib, GLES30.GL_STATIC_DRAW);
        m.count = md.indices.length;
        return m;
    }

    private void deleteMesh(GlMesh m) {
        if (m == null) return;
        GLES30.glDeleteBuffers(2, new int[]{m.vbo, m.ibo}, 0);
    }

    private GlMesh bikeMesh(int gen, int colour, boolean high) {
        return bikeMeshLod(gen, colour, high ? dynLod : 1);
    }

    private GlMesh bikeMeshLod(int gen, int colour, int lod) {
        // Variant in key (v1.9.28): SP mesh differs from Standard.
        String key = gen + ":" + colour + ":v" + dynVariant + ":lod" + lod;
        GlMesh m = bikeCache.get(key);
        if (m == null) {
            m = upload(BikeFactory.buildBikeLod(gen, colour, lod,
                    dynVariant));
            bikeCache.put(key, m);
        }
        return m;
    }

    // LOD state with hysteresis: LOD0 <38m, LOD1 <110m, LOD2 beyond.
    private int dynLod = 0;
    private final int[] rivalLod = new int[5];

    private int lodForDistance(int current, float distM) {
        int lod = current;
        if (lod == 0 && distM > 44f) lod = 1;
        else if (lod == 1 && distM < 36f) lod = 0;
        else if (lod == 1 && distM > 125f) lod = 2;
        else if (lod == 2 && distM < 105f) lod = 1;
        if (quality == 0) lod = Math.min(2, lod + 1);
        return lod;
    }

    private GlMesh wheelMesh(boolean front, int colourArgb, int gen) {
        // Dry slicks; rain tread only when racing in rain (menu = dry).
        boolean wet = game.weather == GameState.Weather.RAIN
                && game.phase != GameState.Phase.MENU;
        String key = "w" + gen + (front ? "f" : "r") + colourArgb + (wet ? "wet" : "dry");
        GlMesh m = bikeCache.get(key);
        if (m == null) {
            m = upload(BikeFactory.buildWheel(front, colourArgb, gen, wet));
            bikeCache.put(key, m);
        }
        return m;
    }

    private int decalTexture(String path) {
        // All bike decals live in the single 2048 atlas (BikeAtlas).
        return pbrTex;
    }

    private void bindPbrTexture() {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, pbrTex);
        GLES30.glUniform1i(uPbrTex, 1);
        float[] pr = BikeAtlas.region("pbr_atlas.png");
        GLES30.glUniform4f(uPbrRect, pr[0], pr[1], pr[2], pr[3]);
        GLES30.glUniform1f(uPbrOn, pbrTex != 0 && quality > 0 ? 1f : 0f);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
    }

    /** Painted texture decals (cluster/headlight/tail/badges) over the bike. */
    private void drawDecals(int gen, int colour, float[] bm) {
        drawDecals(gen, colour, bm, false);
    }

    /** clusterOnly: Gen4 VTX model carries its own badges/lenses; only
     *  the animated cluster face is overlaid (steering matrix in bm). */
    private void drawDecals(int gen, int colour, float[] bm,
                            boolean clusterOnly) {
        // Gen4 VTX model: cluster overlay quad is fitted to the
        // model dash face (gen4ModelClusterScreen), not the larger
        // procedural housing quad.
        String key = clusterOnly ? "gen4model-cluster" : gen + ":" + colour;
        List<GlMesh> meshes = decalMeshes.get(key);
        List<String> paths = decalTexPaths.get(key);
        if (meshes == null) {
            meshes = new ArrayList<GlMesh>();
            paths = new ArrayList<String>();
            if (clusterOnly) {
                BikeFactory.Decal dec = BikeFactory.gen4ModelClusterDecal();
                meshes.add(upload(dec.mesh));
                paths.add(dec.texture);
            } else {
                for (BikeFactory.Decal dec : BikeFactory.decals(gen, colour)) {
                    meshes.add(upload(dec.mesh));
                    paths.add(dec.texture);
                }
            }
            decalMeshes.put(key, meshes);
            decalTexPaths.put(key, paths);
        }
        GLES30.glUseProgram(progTex);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glUniform1i(texSampler, 0);
        GLES30.glUniform1f(texAlpha, 1f);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        Matrix.multiplyMM(mvp, 0, vp, 0, bm, 0);
        GLES30.glUniformMatrix4fv(texMvp, 1, false, mvp, 0);
        int p = GLES30.glGetAttribLocation(progTex, "aPos");
        int t = GLES30.glGetAttribLocation(progTex, "aUv");
        for (int i = 0; i < meshes.size(); i++) {
            boolean isCluster = paths.get(i).contains("cluster");
            if (clusterOnly && !isCluster) continue;
            // Cluster face is single-sided toward the rider: cull its
            // back face so a mirrored dash never shows from the front.
            if (isCluster) GLES30.glEnable(GLES30.GL_CULL_FACE);
            else GLES30.glDisable(GLES30.GL_CULL_FACE);
            int tex = isCluster && clusterTex != 0 ? clusterTex
                    : decalTexture(paths.get(i));
            if (tex == 0) continue;
            // Only headlight/tail/cluster decals feed capped bloom;
            // badges/graphics/signage never bloom.
            String path = paths.get(i);
            float emissive = path.contains("headlight") ? 0.55f
                    : path.contains("tail") ? 0.65f
                    : path.contains("cluster") ? 0.35f : 0f;
            GLES30.glUniform1f(texEmissive, emissive);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex);
            float[] uvRect = isCluster && clusterTex != 0
                    ? new float[]{0f, 0f, 1f, 1f} : BikeAtlas.region(path);
            GLES30.glUniform4f(texUvRect, uvRect[0], uvRect[1], uvRect[2], uvRect[3]);
            GlMesh m = meshes.get(i);
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, m.vbo);
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.ibo);
            GLES30.glDisableVertexAttribArray(1);
            GLES30.glDisableVertexAttribArray(2);
            GLES30.glDisableVertexAttribArray(4);
            GLES30.glDisableVertexAttribArray(5);
            attrib(p, 3, 48, 0);
            attrib(t, 2, 48, 40);
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.count,
                    GLES30.GL_UNSIGNED_INT, 0);
        }
        GLES30.glEnable(GLES30.GL_CULL_FACE);
        GLES30.glDisable(GLES30.GL_BLEND);
        GLES30.glUseProgram(progMain);
    }

    /** Animated cluster face: repaint bitmap at 15 Hz from live
     *  rpm/speed/gear/telltales and upload to the dash texture. */
    private void updateClusterTexture() {
        float bootT = game.phase == GameState.Phase.COUNTDOWN
                || game.phase == GameState.Phase.RACE
                ? Math.min(game.phaseTime + game.raceTime, 2f) : 2f;
        ClusterState cs = ClusterState.compute(game.rpm, game.speed,
                game.gear, game.reversing, game.lean, game.throttle,
                game.brake, time, bootT, game.odoKm, game.tripKm,
                game.weather.ordinal(), game.gen, game.variant);
        ClusterPainter.paint(game.gen, cs);
        if (clusterTex == 0) {
            int[] t = new int[1];
            GLES30.glGenTextures(1, t, 0);
            clusterTex = t[0];
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, clusterTex);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        } else {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, clusterTex);
        }
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0,
                ClusterPainter.ensure(), 0);
    }

    /** Transparent curved lamp lens shells over recessed internals. */
    private void drawLensShells(int gen, float[] bm) {
        String key = "lens" + gen;
        GlMesh m = bikeCache.get(key);
        if (m == null) {
            m = upload(BikeFactory.lensShells(gen));
            bikeCache.put(key, m);
        }
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDepthMask(false);
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        GLES30.glUniform1f(uVehicle, 1f);
        drawMesh(m, bm);
        GLES30.glEnable(GLES30.GL_CULL_FACE);
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    private GlMesh riderMesh(int outfitIdx, boolean cockpit) {
        int idx = BikeFactory.clampRider(outfitIdx);
        String key = "rider" + (cockpit ? "C" : "") + idx;
        GlMesh m = bikeCache.get(key);
        if (m == null) {
            m = upload(BikeFactory.buildRiderOutfit(idx, cockpit));
            bikeCache.put(key, m);
        }
        return m;
    }

    /** True when the player should be drawn without torso/helmet. */
    private boolean playerCockpit() {
        return game.cameraMode == 0
                && (game.phase == GameState.Phase.RACE
                || game.phase == GameState.Phase.COUNTDOWN
                || game.phase == GameState.Phase.FINISH
                || game.phase == GameState.Phase.PAUSED);
    }

    // ------------------------------------------------------------------ frame
    public void onDrawFrame(GL10 gl) {
      try {
        if (emergencyClearOnly || progMain == 0) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
            GLES30.glViewport(0, 0, width, height);
            GLES30.glClearColor(0.02f, 0.03f, 0.05f, 1f);
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
            return;
        }
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0.016f : (now - lastNs) / 1e9f;
        lastNs = now;
        if (dt > 0.1f) dt = 0.1f;
        time += dt;
        frame++;
        drawCallsLastFrame = drawCallsThisFrame;
        drawCallsThisFrame = 0;
        frameMsEma = frameMsEma * 0.95f + dt * 1000f * 0.05f;
        game.perfFrameMs = frameMsEma;
        game.perfFps = frameMsEma > 0.1f ? 1000f / frameMsEma : 0f;
        if (frame % 90 == 0) {
            if (frameMsEma > 21f && quality > 0) quality--;
            else if (frameMsEma < 12.5f && quality < 2) quality++;
        }
        // v1.9.17 crash fix: decide the world build under the lock,
        // run it WITHOUT the lock (GL thread only), then render
        // under the lock. Previously buildWorld ran inside
        // synchronized(game), so main-thread touch (quit/map taps)
        // blocked behind a multi-hundred-ms rebuild -> ANR, and
        // quit + map-change each forced a full rebuild.
        TrackData buildTrack = null;
        int buildIdx = -1;
        boolean buildSignage = false;
        synchronized (game) {
            pollPackagedTextures();
            stage = "game update";
            game.update(dt);
            if (trackDirty && game.track != null) {
                buildSignage = signageTex != 0;
                if (worldGate.shouldBuild(game.trackIdx, buildSignage)) {
                    buildTrack = game.track;
                    buildIdx = game.trackIdx;
                } else {
                    // Same circuit/signage/surface: world already
                    // built (quit-to-menu / start-race path).
                    trackDirty = false;
                    worldStage = "cached track=" + game.trackIdx;
                }
            }
        }
        if (buildTrack != null) {
            stage = "world build";
            worldStage = "building track=" + buildIdx
                    + " signage=" + buildSignage;
            try {
                buildWorld(buildTrack, buildIdx);
                worldGate.markBuilt(buildIdx, buildSignage);
                worldStage = "built track=" + buildIdx
                        + " builds=" + worldGate.buildCount();
            } catch (Throwable t) {
                worldGate.markFailed();
                worldStage = "build failed track=" + buildIdx + ": " + t;
                diag("World build fallback at " + worldStage);
            }
            synchronized (game) {
                // Only clear dirty if the request still matches;
                // a map tap during the build keeps dirty set and
                // the next frame builds the newly selected circuit.
                if (game.trackIdx == buildIdx
                        && (signageTex != 0) == buildSignage)
                    trackDirty = false;
            }
        }
        synchronized (game) {
            updateCamera(dt);
            clusterTimer -= dt;
            if (clusterTimer <= 0f) { clusterTimer = 1f / 15f; updateClusterTexture(); }
            boolean cockpit = game.cameraMode == 0
                    && (game.phase == GameState.Phase.RACE || game.phase == GameState.Phase.COUNTDOWN);
            // Speed-reactive FOV, eased and bounded (RenderFxModel).
            float fovTarget = game.phase == GameState.Phase.MENU ? 0f
                    : RenderFxModel.fovBoostDeg(game.speed, cockpit);
            fovBoost = RenderFxModel.easeFov(fovBoost, fovTarget, dt);
            updateSkidTrail(dt);
            stage = "mirror";
            if (cockpit && quality > 0) {
                // Reflection transform from live physics every frame;
                // texture refresh cadenced (alternate sides).
                updateMirrorViews();
                int sideIdx = frame % 2;
                if (quality >= 2 || frame % 4 < 2) renderMirror(sideIdx);
            }
            boolean menu = game.phase == GameState.Phase.MENU;
            if (postOk) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo);
                GLES30.glDrawBuffers(2, new int[]{GLES30.GL_COLOR_ATTACHMENT0,
                        GLES30.GL_COLOR_ATTACHMENT1}, 0);
            }
            stage = menu ? "menu showcase" : "scene";
            if (menu) renderMenuShowcase(dt);
            else renderScene(width, height, false);
            stage = "composite";
            if (postOk) compositePost(menu);
            stage = "frame ok";
        }
      } catch (Throwable t) {
        // Fail soft: drop the post pipeline first, then quality, then
        // stop drawing geometry rather than crash the app.
        frameErrors++;
        diag("Frame fallback at " + stage + ": " + t);
        try { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); } catch (Throwable ignored) {}
        postOk = false; postDisabled = true; quality = 0;
        if (frameErrors > 3) emergencyClearOnly = true;
      }
    }

    private void weatherColours(float[] top, float[] hor, float[] sun, float[] fog) {
        switch (game.weather) {
            case NIGHT: // deep blue night, moonlight + floodlights
                set3(top, 0.015f, 0.035f, 0.10f); set3(hor, 0.10f, 0.14f, 0.24f);
                set3(sun, 0.55f, 0.62f, 0.80f); set3(fog, 0.05f, 0.07f, 0.12f); break;
            case RAIN: // overcast late afternoon, cool grey, wet sheen
                set3(top, 0.30f, 0.36f, 0.45f); set3(hor, 0.58f, 0.60f, 0.64f);
                set3(sun, 0.42f, 0.44f, 0.48f); set3(fog, 0.54f, 0.58f, 0.63f); break;
            case CLOUDY: // softer, greyer golden hour
                set3(top, 0.38f, 0.52f, 0.74f); set3(hor, 0.84f, 0.78f, 0.72f);
                set3(sun, 0.92f, 0.82f, 0.68f); set3(fog, 0.74f, 0.74f, 0.76f); break;
            default: { // per-circuit latitude/typical-weather preset, 17:00 hero
                CircuitLighting preset = CircuitLighting.forTheme(
                        game.track != null ? game.track.theme : 0);
                // v1.9.40 sunny fix (Justin: grey/overcast, no sun or
                // cloud detail): saturated blue zenith, pale horizon,
                // not the washed preset/panorama mix.
                set3(top, preset.skyTop[0] * 0.55f, preset.skyTop[1] * 0.85f,
                        Math.min(1f, preset.skyTop[2] * 1.18f));
                set3(hor, 0.72f, 0.84f, 0.96f);
                set3(sun, preset.sunColour[0], preset.sunColour[1], preset.sunColour[2]);
                set3(fog, 0.68f, 0.79f, 0.92f);
                break;
            }
        }
    }

    private void set3(float[] a, float x, float y, float z) { a[0] = x; a[1] = y; a[2] = z; }

    private void renderScene(int w, int h, boolean mirrorPass) {
        float[] top = new float[3], hor = new float[3], sun = new float[3], fog = new float[3];
        weatherColours(top, hor, sun, fog);
        GLES30.glViewport(0, 0, w, h);
        GLES30.glClearColor(fog[0], fog[1], fog[2], 1f);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        if (postOk && !mirrorPass)
            GLES30.glClearBufferfv(GLES30.GL_COLOR, 1, new float[]{0f, 0f, 0f, 0f}, 0);
        float aspect = w / (float) Math.max(1, h);
        float vFov = mirrorPass ? 55f : playerCockpit()
                ? Math.max(68f, Math.min(76f,
                        (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(38)) / Math.max(0.5f, aspect)))))
                : 62f;
        if (!mirrorPass) vFov += fovBoost;
        Matrix.perspectiveM(proj, 0, vFov, aspect, playerCockpit() && !mirrorPass ? 0.04f : 0.08f, 2600f);
        if (mirrorPass && activeMirrorView != null) {
            MirrorReflection.View mv = activeMirrorView;
            Matrix.setLookAtM(view, 0, mv.eye[0], mv.eye[1], mv.eye[2],
                    mv.look[0], mv.look[1], mv.look[2],
                    mv.up[0], mv.up[1], mv.up[2]);
        } else {
            // camera up with roll (lean) for immersion
            float fx = lookX - camX, fy = lookY - camY, fz = lookZ - camZ;
            float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz); if (fl < 0.001f) fl = 1;
            fx /= fl; fy /= fl; fz /= fl;
            float rx = -fz, rz = fx; // right approx (y-up)
            float rl = (float) Math.hypot(rx, rz); if (rl < 0.001f) { rx = 1; rz = 0; rl = 1; }
            rx /= rl; rz /= rl;
            float upx = rx * (float) Math.sin(camRoll);
            float upy = (float) Math.cos(camRoll);
            float upz = rz * (float) Math.sin(camRoll);
            Matrix.setLookAtM(view, 0, camX, camY, camZ, lookX, lookY, lookZ, upx, upy, upz);
        }
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        // sky
        GLES30.glDepthMask(false);
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        GLES30.glUseProgram(progSky);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, camX, camY, camZ);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES30.glUniformMatrix4fv(skyMvp, 1, false, mvp, 0);
        float[] sunDir = heroSun();
        GLES30.glUniform3f(skySun, sunDir[0], sunDir[1], sunDir[2]);
        GLES30.glUniform3fv(skyTop, 1, top, 0);
        GLES30.glUniform3fv(skyHor, 1, hor, 0);
        GLES30.glUniform1f(skyTime, time);
        GLES30.glUniform1f(skyCloud, game.weather == GameState.Weather.SUNNY ? 0.32f
                : game.weather == GameState.Weather.CLOUDY ? 0.65f
                : game.weather == GameState.Weather.NIGHT ? 0.10f : 0.95f);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, skyTex);
        GLES30.glUniform1i(skyTexU, 0);
        // Panorama was greying sunny skies: shader mixes it far
        // less for SUNNY and not at all at night.
        GLES30.glUniform1f(skyOnU, skyTex != 0
                && game.weather != GameState.Weather.NIGHT ? 1f : 0f);
        GLES30.glUniform1f(skyWeatherU, game.weather.ordinal());
        bindMesh(skyMesh, true);
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, skyMesh.count, GLES30.GL_UNSIGNED_INT, 0);
        GLES30.glDepthMask(true);
        GLES30.glEnable(GLES30.GL_CULL_FACE);

        // main pass uniforms
        GLES30.glUseProgram(progMain);
        GLES30.glUniform3f(uCamPos, camX, camY, camZ);
        GLES30.glUniform3f(uSunDir, sunDir[0], sunDir[1], sunDir[2]);
        GLES30.glUniform3fv(uSunCol, 1, sun, 0);
        float amb = game.weather == GameState.Weather.RAIN
                ? ColourModel.RACE_AMB_RAIN
                : game.weather == GameState.Weather.NIGHT
                        ? ColourModel.RACE_AMB_NIGHT
                        : ColourModel.RACE_AMB_SUNNY;
        GLES30.glUniform3f(uAmb, amb * hor[0], amb * hor[1], amb * hor[2]);
        GLES30.glUniform3fv(uFogCol, 1, fog, 0);
        GLES30.glUniform1f(uFogDen, game.weather == GameState.Weather.RAIN ? 0.00125f
                : game.weather == GameState.Weather.NIGHT ? 0.00085f : 0.00052f);
        GLES30.glUniform1f(uWet, game.weather == GameState.Weather.RAIN ? 1f : 0f);
        GLES30.glUniform1f(uWetness, game.weather == GameState.Weather.RAIN ? 1f
                : game.weather == GameState.Weather.CLOUDY ? 0.45f : 0.08f);
        GLES30.glUniform1f(uHaze, (quality == 0 ? 0.55f : 1f)
                * (0.7f + 0.6f * CircuitLighting.forTheme(game.track != null ? game.track.theme : 0).haze));
        bindPbrTexture();
        bindPackagedTextures();
        gen4Light.vp = vp;
        gen4Light.camPos = new float[]{camX, camY, camZ};
        gen4Light.sunDir = sunDir;
        gen4Light.sunCol = sun;
        gen4Light.amb = new float[]{amb * hor[0], amb * hor[1], amb * hor[2]};
        gen4Light.fogCol = fog;
        gen4Light.fogDen = game.weather == GameState.Weather.RAIN ? 0.00125f
                : game.weather == GameState.Weather.NIGHT ? 0.00085f : 0.00052f;
        gen4Light.haze = (quality == 0 ? 0.55f : 1f)
                * (0.7f + 0.6f * CircuitLighting.forTheme(
                        game.track != null ? game.track.theme : 0).haze);
        gen4Light.time = time;
        GLES30.glUniform1f(uTime, time);
        GLES30.glUniform1f(uAlpha, 1f);
        GLES30.glUniform1f(uClear, 0f);
        GLES30.glUniform4f(uRiderPose, 0f, 0f, 0f, 0f);
        GLES30.glUniform4f(uHeadPose, 0f, 0f, 0f, 0f);
        GLES30.glUniform4f(uSusp, 0f, 0f, 0f, 0f);

        for (GlMesh m : worldMeshes) {
            if (m.transparent) continue;
            drawMesh(m, IDENTITY);
        }
        drawSigns();
        drawBikes(mirrorPass);
        // transparent world (fences, ocean handled opaque; beams/glows)
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDepthMask(false);
        for (GlMesh m : worldMeshes) if (m.transparent) drawMesh(m, IDENTITY);
        if (game.weather == GameState.Weather.NIGHT) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
            for (GlMesh m : nightMeshes) drawMesh(m, IDENTITY);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA,
                    GLES30.GL_ONE_MINUS_SRC_ALPHA);
        }
        drawRacingLineOverlay();
        drawBlobShadows();
        if (!mirrorPass) drawSkidTrail();
        drawBeamsAndGlows();
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);

        if (!mirrorPass) {
            if (game.weather == GameState.Weather.RAIN) drawRain();
            drawSpray();
            if (game.cameraMode == 0 && quality > 0
                    && (game.phase == GameState.Phase.RACE || game.phase == GameState.Phase.COUNTDOWN))
                drawCockpitMirrors();
        }
    }

    // Low late-afternoon sun per circuit latitude: long shadows, warm rim.
    private float[] heroSun() {
        return CircuitLighting.forTheme(game.track != null ? game.track.theme : 0)
                .heroSunDirection();
    }
    private static final float[] IDENTITY = identity();
    private static float[] identity() { float[] m = new float[16]; Matrix.setIdentityM(m, 0); return m; }

    private void attrib(int loc, int size, int stride, int offset) {
        if (loc < 0) return;
        GLES30.glEnableVertexAttribArray(loc);
        GLES30.glVertexAttribPointer(loc, size, GLES30.GL_FLOAT, false,
                stride, offset);
    }

    private void bindMesh(GlMesh m, boolean sky) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, m.vbo);
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.ibo);
        int stride = 12 * 4;
        if (sky) {
            GLES30.glDisableVertexAttribArray(1);
            GLES30.glDisableVertexAttribArray(2);
            GLES30.glDisableVertexAttribArray(3);
            int p = GLES30.glGetAttribLocation(progSky, "aPos");
            GLES30.glEnableVertexAttribArray(p);
            GLES30.glVertexAttribPointer(p, 3, GLES30.GL_FLOAT, false, stride, 0);
            return;
        }
        // Guard -1 (inactive attrib in a fallback program) and disable
        // stale arrays 4/5 left enabled by the Gen4 model renderer.
        GLES30.glDisableVertexAttribArray(4);
        GLES30.glDisableVertexAttribArray(5);
        attrib(aPos, 3, stride, 0);
        attrib(aNorm, 3, stride, 12);
        attrib(aCol, 4, stride, 24);
        attrib(aUv, 2, stride, 40);
    }

    private void drawMesh(GlMesh m, float[] modelM) {
        if (m == null || m.count == 0) return;
        drawCallsThisFrame++;
        Matrix.multiplyMM(mvp, 0, vp, 0, modelM, 0);
        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvp, 0);
        GLES30.glUniformMatrix4fv(uModel, 1, false, modelM, 0);
        bindMesh(m, false);
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.count, GLES30.GL_UNSIGNED_INT, 0);
    }

    /** Dynamic skid marks: stamp fading segments under hard braking or
     *  wheelspin. Visual only; physics/controls untouched. */
    private void updateSkidTrail(float dt) {
        for (int i = 0; i < SKID_MAX; i++) skidAge[i] += dt;
        skidTimer -= dt;
        boolean racing = game.phase == GameState.Phase.RACE;
        float accel = dt > 0f ? (game.speed - lastSpeed) / dt : 0f;
        lastSpeed = game.speed;
        boolean sliding = racing && Math.abs(game.speed) > 9f
                && (game.brake > 0.72f || (game.throttle > 0.85f && accel > 4.5f)
                || Math.abs(game.lean) > 0.82f);
        if (sliding && skidTimer <= 0f) {
            skidTimer = 0.045f;
            int i = skidHead;
            skidHead = (skidHead + 1) % SKID_MAX;
            skidX[i] = game.px; skidY[i] = game.py + 0.055f; skidZ[i] = game.pz;
            skidH[i] = game.heading; skidAge[i] = 0f;
        }
    }

    private void drawSkidTrail() {
        GLES30.glUniform1f(uVehicle, 0f);
        for (int i = 0; i < SKID_MAX; i++) {
            if (skidAge[i] > 14f) continue;
            float alpha = 0.34f * (1f - skidAge[i] / 14f);
            GLES30.glUniform1f(uAlpha, alpha);
            float[] m = new float[16];
            Matrix.setIdentityM(m, 0);
            Matrix.translateM(m, 0, skidX[i], skidY[i], skidZ[i]);
            Matrix.rotateM(m, 0, (float) Math.toDegrees(-skidH[i]), 0, 1, 0);
            Matrix.scaleM(m, 0, 0.16f, 1f, 0.85f);
            drawMesh(blobShadow, m);
        }
        GLES30.glUniform1f(uAlpha, 1f);
    }

    /** Reflection viewpoints from live bike physics, both mirrors. */
    private void updateMirrorViews() {
        float steer = game.dyn != null ? game.dyn.steerAngle : 0f;
        float pitch = game.dyn != null ? game.dyn.pitch : 0f;
        float fork = game.dyn != null ? game.dyn.forkTravel : 0f;
        float rear = game.dyn != null ? game.dyn.rearTravel : 0f;
        RenderFxModel.RiderPose pose = RenderFxModel.riderPose(
                game.lean, RenderFxModel.steeringEstimate(game.lean, game.speed),
                game.speed, true);
        float[] centre = game.gen == 4 && gen4ModelReady()
                ? new float[]{Gen4Model.MIRROR_CENTRE[0],
                        Gen4Model.MIRROR_CENTRE[1]}
                : BikeFactory.mirrorCentre(game.gen);
        for (int i = 0; i < 2; i++) {
            int side = i == 0 ? -1 : 1;
            mirrorView[i] = MirrorReflection.compute(
                    game.px, game.py, game.pz, game.heading, game.lean,
                    pitch, steer, fork, rear, pose.hangOff, pose.headYaw,
                    game.speed, time, side, centre[0], centre[1]);
        }
    }

    private void renderMirror(int sideIdx) {
        activeMirrorView = mirrorView[sideIdx];
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, mirrorFbo);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,
                GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D,
                mirrorTex[sideIdx], 0);
        renderScene(MIRROR_W, MIRROR_H, true);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        mirrorRendered[sideIdx] = mirrorView[sideIdx];
        activeMirrorView = null;
    }

    // ------------------------------------------------------------------ bikes

    private void bikeMatrix(float[] out, float px, float py, float pz, float heading, float lean) {
        bikeMatrix(out, px, py, pz, heading, lean, 0f);
    }

    private void bikeMatrix(float[] out, float px, float py, float pz,
                            float heading, float lean, float pitch) {
        Matrix.setIdentityM(out, 0);
        Matrix.translateM(out, 0, px, py, pz);
        Matrix.rotateM(out, 0, (float) Math.toDegrees(-heading), 0, 1, 0);
        Matrix.rotateM(out, 0, (float) Math.toDegrees(-lean), 0, 0, 1);
        // Suspension pitch about the contact-patch midpoint: + nose down.
        Matrix.translateM(out, 0, 0f, 0.31f, 0f);
        Matrix.rotateM(out, 0, (float) Math.toDegrees(pitch), 1, 0, 0);
        Matrix.translateM(out, 0, 0f, -0.31f, 0f);
    }

    // Dynamics for the bike currently being drawn (fork/rear travel,
    // chain phase, front spin); set by drawBikes, zero in menu.
    private float dynPitch, dynFork, dynRear, dynChain, dynSpinF;

    private void drawBike(int gen, int colour, boolean high, float px, float py, float pz,
                          float heading, float lean, float spin, int riderIdx,
                          boolean paddling, boolean brakeLight) {
        drawBike(gen, colour, high, px, py, pz, heading, lean, spin, riderIdx,
                paddling, brakeLight, false);
    }

    private void drawBike(int gen, int colour, boolean high, float px, float py, float pz,
                          float heading, float lean, float spin, int riderIdx,
                          boolean paddling, boolean brakeLight, boolean cockpitRider) {
        drawBike(gen, colour, high, px, py, pz, heading, lean, spin, riderIdx,
                paddling, brakeLight, cockpitRider, true);
    }

    private void drawBike(int gen, int colour, boolean high, float px, float py, float pz,
                          float heading, float lean, float spin, int riderIdx,
                          boolean paddling, boolean brakeLight, boolean cockpitRider,
                          boolean showRider) {
        float[] bm = new float[16];
        bikeMatrix(bm, px, py, pz, heading, lean, dynPitch);
        GLES30.glUniform4f(uSusp, dynFork, dynRear, dynChain, dynSpinF);
        GLES30.glUniform1f(uVehicle, 1f);
        GLES30.glUniform1f(uClear, 0.85f);
        boolean useGen4Model = gen == 4 && gen4ModelReady();
        if (useGen4Model) {
            drawGen4ModelBike(bm, colour, spin, brakeLight);
            // Animated cluster face overlaid on the model dash, turning
            // with the steering; single-sided toward the rider.
            // Overlay quad already fitted to the model dash face;
            // only the steering transform applies (v1.9.1: previous
            // scale-about-origin dropped it ~90 mm into the cowl,
            // so the Gen4 dash appeared not to work).
            float[] cm = new float[16];
            Matrix.multiplyMM(cm, 0, bm, 0, steerMatrix(dynSteer), 0);
            drawDecals(gen, colour, cm, true);
            // SP decals/stripes/gold shock+calipers overlay (v1.9.28).
            if (BikeFactory.isSp(gen, dynVariant)) {
                String key = "sp-overlay" + gen;
                GlMesh om = bikeCache.get(key);
                if (om == null) {
                    om = upload(BikeFactory.spOverlayMesh(gen, dynVariant));
                    bikeCache.put(key, om);
                }
                GLES30.glUseProgram(progMain);
                bindPbrTexture(); bindPackagedTextures();
                drawMesh(om, bm);
            }
            GLES30.glUseProgram(progMain);
            bindPbrTexture();
            bindPackagedTextures();
        bindPackagedTextures();
        } else {
            drawMesh(bikeMesh(gen, colour, high), bm);
            drawDecals(gen, colour, bm);
            drawLensShells(gen, bm);
        }
        GLES30.glUniform1f(uVehicle, 1f);
        // No blanket clearcoat over wheels/rider: the suit is matte
        // leather (per-vertex material 20) and only the helmet/visor
        // (materials 21/22) reflect, handled in the shader.
        GLES30.glUniform1f(uClear, 0f);
        int wheelCol = BikeFactory.wheelArgb(gen, colour);
        if (!useGen4Model) {
        // Wheels stay planted (no body pitch): front/rear spin at ground
        // speed with slip, discs/chain animated in the vertex shader.
        float[] wbase = new float[16];
        bikeMatrix(wbase, px, py, pz, heading, lean, 0f);
        for (int i = 0; i < 2; i++) {
            float[] wm = new float[16];
            Matrix.setIdentityM(wm, 0);
            Matrix.translateM(wm, 0, 0f, 0.31f, i == 0 ? -0.72f : 0.72f);
            float wheelSpin = i == 0 ? dynSpinF : spin;
            Matrix.rotateM(wm, 0, (float) Math.toDegrees(-wheelSpin), 1, 0, 0);
            float[] full = new float[16];
            Matrix.multiplyMM(full, 0, wbase, 0, wm, 0);
            drawMesh(wheelMesh(i == 0, wheelCol, gen), full);
        }
        }
        // rider (extra lean, feet-down paddle offset when reversing)
        float[] rm = new float[16];
        Matrix.setIdentityM(rm, 0);
        if (paddling) {
            float paddle = (float) Math.sin(time * 5.2f) * 0.05f;
            Matrix.translateM(rm, 0, paddle, -0.06f, 0.05f);
        }
        Matrix.rotateM(rm, 0, (float) Math.toDegrees(-lean * 0.22f), 0, 0, 1);
        float[] rfull = new float[16];
        Matrix.multiplyMM(rfull, 0, bm, 0, rm, 0);
        if (showRider) {
            // Rider IK pose (vertex-shader deformation): hang-off, knee
            // out, arm reach, head-look + counter-roll. Bike/rider base
            // position locked; only the pose deforms. Cockpit keeps
            // gloves on the grips, torso/helmet remain hidden.
            float steer = RenderFxModel.steeringEstimate(lean, game.speed);
            RenderFxModel.RiderPose pose = RenderFxModel.riderPose(
                    lean, steer, game.speed, cockpitRider);
            GLES30.glUniform4f(uRiderPose, pose.hangOff, pose.torsoRoll,
                    pose.kneeOut, pose.armReach);
            GLES30.glUniform4f(uHeadPose, pose.headYaw,
                    pose.headCounterRoll, lean, cockpitRider ? 1f : 0f);
            GLES30.glUniform1f(uOutfit, riderIdx);
            drawMesh(riderMesh(riderIdx, cockpitRider), rfull);
            GLES30.glUniform1f(uOutfit, -1f);
            GLES30.glUniform4f(uRiderPose, 0f, 0f, 0f, 0f);
            GLES30.glUniform4f(uHeadPose, 0f, 0f, 0f, 0f);
        }
        // brake light glow
        if (brakeLight) {
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
            GLES30.glDepthMask(false);
            float[] gm = new float[16];
            Matrix.setIdentityM(gm, 0);
            Matrix.translateM(gm, 0, 0f, 0.94f, 0.86f); // at the tail lens
            float[] gfull = new float[16];
            Matrix.multiplyMM(gfull, 0, bm, 0, gm, 0);
            GLES30.glUniform1f(uAlpha, 0.85f);
            drawMesh(glowMesh, gfull);
            GLES30.glUniform1f(uAlpha, 1f);
            GLES30.glDepthMask(true);
            GLES30.glDisable(GLES30.GL_BLEND);
        }
        GLES30.glUniform1f(uClear, 0f);
        GLES30.glUniform1f(uVehicle, 0f);
        GLES30.glUniform4f(uSusp, 0f, 0f, 0f, 0f);
    }

    /** Lazy-load VTX Gen4 model; false => procedural fallback + diag. */
    private boolean gen4ModelReady() {
        if (gen4Model.ensureLoaded(ctx)) return true;
        if (gen4Model.failed && !gen4DiagShown) {
            gen4DiagShown = true;
            diag("Gen4 VTX model unavailable (" + gen4Model.failReason
                    + ") - procedural Gen4 fallback");
        }
        return false;
    }

    /** Steering rotation about the raked steering axis (bike-local). */
    private float[] steerMatrix(float steerRad) {
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, 0f, Gen4Model.STEER_PIVOT_Y,
                Gen4Model.STEER_PIVOT_Z);
        Matrix.rotateM(m, 0, Gen4Model.STEER_RAKE_DEG, 1, 0, 0);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(steerRad), 0, 1, 0);
        Matrix.rotateM(m, 0, -Gen4Model.STEER_RAKE_DEG, 1, 0, 0);
        Matrix.translateM(m, 0, 0f, -Gen4Model.STEER_PIVOT_Y,
                -Gen4Model.STEER_PIVOT_Z);
        return m;
    }

    private static float[] matMul(float[] a, float[] b) {
        float[] o = new float[16];
        Matrix.multiplyMM(o, 0, a, 0, b, 0);
        return o;
    }

    private static float[] matTranslate(float x, float y, float z) {
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, x, y, z);
        return m;
    }

    /**
     * VTX Gen4 model with physics-driven group animation: steering
     * (bars/mirrors/dash/headlight), fork dive, swingarm squat, wheel
     * spin. Chain sits in the swingarm group and does not scroll
     * (source rig has no chain-scroll segmentation) - stated limit.
     */
    private void drawGen4ModelBike(float[] bm, int colour, float spin,
                                   boolean brakeLight) {
        float[] steer = steerMatrix(dynSteer);
        float[] forkSlide = matTranslate(0f, dynFork * 0.62f,
                dynFork * 0.24f);
        float[][] groups = new float[6][];
        groups[com.edrift.mt09gp.bike.Gen4ModelData.GROUP_BODY] = IDENTITY;
        groups[com.edrift.mt09gp.bike.Gen4ModelData.GROUP_STEER] = steer;
        groups[com.edrift.mt09gp.bike.Gen4ModelData.GROUP_FORK] =
                matMul(steer, forkSlide);
        float[] wf = matTranslate(0f,
                Gen4Model.FRONT_CENTRE_Y + dynFork * 0.62f,
                -0.72f + dynFork * 0.24f);
        float[] spinF = new float[16];
        Matrix.setIdentityM(spinF, 0);
        Matrix.rotateM(spinF, 0, (float) Math.toDegrees(-dynSpinF), 1, 0, 0);
        groups[com.edrift.mt09gp.bike.Gen4ModelData.GROUP_WHEEL_F] =
                matMul(steer, matMul(wf, spinF));
        float swingAng = (float) Math.toDegrees(
                Math.atan2(dynRear * 0.72f, 0.72f - Gen4Model.SWING_PIVOT_Z));
        float[] swing = new float[16];
        Matrix.setIdentityM(swing, 0);
        Matrix.translateM(swing, 0, 0f, Gen4Model.SWING_PIVOT_Y,
                Gen4Model.SWING_PIVOT_Z);
        Matrix.rotateM(swing, 0, swingAng, 1, 0, 0);
        Matrix.translateM(swing, 0, 0f, -Gen4Model.SWING_PIVOT_Y,
                -Gen4Model.SWING_PIVOT_Z);
        groups[com.edrift.mt09gp.bike.Gen4ModelData.GROUP_SWINGARM] = swing;
        float[] wr = matTranslate(0f,
                Gen4Model.REAR_CENTRE_Y + dynRear * 0.72f, 0.72f);
        float[] spinR = new float[16];
        Matrix.setIdentityM(spinR, 0);
        Matrix.rotateM(spinR, 0, (float) Math.toDegrees(-spin), 1, 0, 0);
        groups[com.edrift.mt09gp.bike.Gen4ModelData.GROUP_WHEEL_R] =
                matMul(wr, spinR);
        int calls = gen4Model.draw(gen4Light, bm, groups, dynLod, colour,
                dynVariant, brakeLight);
        drawCallsThisFrame += calls;
        // Restore main program state for rider/glow draws.
        GLES30.glUseProgram(progMain);
        bindPbrTexture();
        bindPackagedTextures();
        GLES30.glUniform4f(uSusp, dynFork, dynRear, dynChain, dynSpinF);
        GLES30.glUniform1f(uVehicle, 1f);
    }

    private void drawBikes(boolean mirrorPass) {
        // v1.9.23 ghost: translucent PB bike (main program alpha).
        if (!mirrorPass && game.ghostVisible
                && game.phase == GameState.Phase.RACE) {
            float[] gp = game.ghostPose;
            dynPitch = 0f; dynFork = 0f; dynRear = 0f;
            dynChain = 0f; dynSpinF = game.wheelSpin;
            dynSteer = 0f; dynVariant = game.variant; dynLod = 1;
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA,
                    GLES30.GL_ONE_MINUS_SRC_ALPHA);
            GLES30.glDepthMask(false);
            GLES30.glUniform1f(uAlpha, 0.38f);
            drawBike(game.gen, game.colourIdx, false, gp[1], gp[2], gp[3],
                    gp[4], gp[5], game.wheelSpin, game.riderIdx,
                    false, false);
            GLES30.glUniform1f(uAlpha, 1f);
            GLES30.glDepthMask(true);
            GLES30.glDisable(GLES30.GL_BLEND);
        }
        // rivals (none in time trial)
        for (int i = 0; game.mode != GameState.MODE_TIME_TRIAL
                && i < game.rivals.length; i++) {
            GameState.Rival r = game.rivals[i];
            float d = dist2(r.px, r.pz, camX, camZ);
            if (d > 700f * 700f) continue;
            dynPitch = r.pitch; dynFork = r.forkTravel; dynRear = r.rearTravel;
            dynChain = r.spin * 0.108f; dynSpinF = r.spin;
            dynSteer = RenderFxModel.steeringEstimate(r.lean, r.speed);
            dynVariant = (r.gen >= 3 && i % 2 == 0) ? 1 : 0; // SP rivals
            rivalLod[i] = lodForDistance(rivalLod[i], (float) Math.sqrt(d));
            dynLod = rivalLod[i];
            drawBike(r.gen, r.colour, true, r.px, r.py, r.pz, r.heading, r.lean,
                    r.spin, r.rider, false, false);
        }
        // player (skip own bike body in mirror pass; cockpit shows bars/cluster/mirrors)
        boolean cockpit = game.cameraMode == 0 && !mirrorPass
                && (game.phase == GameState.Phase.RACE || game.phase == GameState.Phase.COUNTDOWN);
        if (!mirrorPass) {
            dynPitch = game.dyn.pitch
                    + (game.crashTimer > 0
                            ? (float) Math.sin(game.crashFlip * Math.PI * 2f)
                                    * 0.85f : 0f);
            dynFork = game.dyn.forkTravel;
            dynRear = game.dyn.rearTravel; dynChain = game.dyn.chainPhase;
            dynSpinF = game.dyn.frontSpin;
            dynSteer = game.dyn.steerAngle;
            dynVariant = game.variant;
            dynLod = 0;
            drawBike(game.gen, game.colourIdx, true, game.px, game.py, game.pz,
                    game.heading, game.lean, game.wheelSpin, game.riderIdx,
                    game.reversing, game.brake > 0.25f, cockpit);
        }
    }

    private float dist2(float ax, float az, float bx, float bz) {
        float dx = ax - bx, dz = az - bz; return dx * dx + dz * dz;
    }

    private void drawBlobShadows() {
        GLES30.glUniform1f(uAlpha,
                game.weather == GameState.Weather.RAIN ? 0.30f
                        : game.weather == GameState.Weather.NIGHT ? 0.22f : 0.58f);
        drawBlob(game.px, game.py + 0.03f, game.pz, game.heading);
        if (game.mode != GameState.MODE_TIME_TRIAL)
            for (GameState.Rival r : game.rivals) drawBlob(r.px, r.py + 0.03f, r.pz, r.heading);
        GLES30.glUniform1f(uAlpha, 1f);
    }

    private void drawBlob(float px, float py, float pz, float heading) {
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        // Long soft shadow thrown opposite the low sun.
        Matrix.translateM(m, 0, px + 0.85f, py, pz + 0.55f);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(-heading), 0, 1, 0);
        Matrix.scaleM(m, 0, 0.62f, 1f, 1.55f);
        drawMesh(blobShadow, m);
    }

    /** Headlight beams (v1.9.40): wide hotspot+spill cone with
     *  distance falloff rings + road illumination pool, per-gen
     *  lamp height, player + rivals. Alpha by weather: night
     *  strongest, rain/cloudy visible, sunny faint DRL glow. */
    private void drawBeamsAndGlows() {
        float alpha;
        switch (game.weather) {
            case NIGHT: alpha = 0.34f; break;
            case RAIN: alpha = 0.20f; break;
            case CLOUDY: alpha = 0.12f; break;
            default: alpha = 0.045f; break;
        }
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE);
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        drawBeam(game.px, game.py, game.pz, game.heading, game.lean,
                game.gen, alpha);
        if (game.mode != GameState.MODE_TIME_TRIAL)
            for (GameState.Rival r : game.rivals)
                drawBeam(r.px, r.py, r.pz, r.heading, r.lean, r.gen,
                        alpha * 0.8f);
        GLES30.glEnable(GLES30.GL_CULL_FACE);
        GLES30.glUniform1f(uAlpha, 1f);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
    }

    private void drawBeam(float px, float py, float pz, float heading,
                          float lean, int gen, float alpha) {
        // Per-generation lamp height/forward offset (metres).
        float lampY = gen == 1 ? 0.98f : gen == 2 ? 0.94f
                : gen == 3 ? 0.90f : 0.88f;
        float lampZ = gen == 4 ? -0.78f : -0.72f;
        float[] bm = new float[16];
        bikeMatrix(bm, px, py, pz, heading, lean);
        float[] hm = new float[16];
        Matrix.setIdentityM(hm, 0);
        Matrix.translateM(hm, 0, 0f, lampY, lampZ);
        float[] full = new float[16];
        Matrix.multiplyMM(full, 0, bm, 0, hm, 0);
        GLES30.glUniform1f(uAlpha, alpha);
        drawMesh(beamMesh, full);
        // Road pool: flattened ellipse ahead of the bike, aligned
        // to heading (not lean) so it stays on the tarmac.
        float[] pm = new float[16];
        Matrix.setIdentityM(pm, 0);
        float fx = (float) Math.sin(heading), fz = -(float) Math.cos(heading);
        Matrix.translateM(pm, 0, px + fx * 11f, py + 0.09f, pz + fz * 11f);
        Matrix.rotateM(pm, 0, (float) Math.toDegrees(-heading), 0, 1, 0);
        GLES30.glUniform1f(uAlpha, alpha * 0.85f);
        drawMesh(beamPoolMesh, pm);
    }



    // ------------------------------------------------------- menu showcase
    /**
     * Dedicated studio turntable for the generation-selection menu: only the
     * selected generation/colour, no rider, rotating on a lit disc. The
     * projection is shifted so the bike sits in the right-hand menu area,
     * clear of the selection panel on the Fold's near-square screen.
     */
    private void renderMenuShowcase(float dt) {
        game.updateShowcase(dt);
        float aspect = width / (float) Math.max(1, height);
        GLES30.glViewport(0, 0, width, height);
        GLES30.glClearColor(0.02f, 0.03f, 0.05f, 1f);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        if (postOk)
            GLES30.glClearBufferfv(GLES30.GL_COLOR, 1, new float[]{0f, 0f, 0f, 0f}, 0);

        // v1.9.27: showcase placement follows the responsive menu:
        // right panel on landscape/square, top strip in portrait.
        float dist = aspect < 1.0f ? 3.6f : aspect < 1.25f ? 3.15f : 2.95f;
        camX = 0f; camY = 1.02f; camZ = dist;
        lookX = 0f; lookY = 0.70f; lookZ = 0f; camRoll = 0f;
        Matrix.perspectiveM(proj, 0, 40f, aspect, 0.08f, 120f);
        proj[8] = aspect >= 1.7f ? -0.52f : aspect >= 1.25f ? -0.46f
                : aspect >= 1.0f ? -0.42f : 0f;
        if (aspect < 1.0f) proj[9] = 0.55f; // bike in the top strip
        Matrix.setLookAtM(view, 0, camX, camY, camZ, lookX, lookY, lookZ, 0, 1, 0);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);

        // dark studio backdrop (sky shader, moody colours, faint clouds)
        GLES30.glDepthMask(false);
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        GLES30.glUseProgram(progSky);
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, camX, camY, camZ);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES30.glUniformMatrix4fv(skyMvp, 1, false, mvp, 0);
        float[] sunDir = heroSun();
        GLES30.glUniform3f(skySun, sunDir[0], sunDir[1], sunDir[2]);
        boolean menuNight = game.weather == GameState.Weather.NIGHT;
        if (menuNight) {
            GLES30.glUniform3f(skyTop, 0.015f, 0.035f, 0.10f);
            GLES30.glUniform3f(skyHor, 0.10f, 0.14f, 0.24f);
        } else {
            GLES30.glUniform3f(skyTop, 0.16f, 0.42f, 0.92f);
            GLES30.glUniform3f(skyHor, 0.72f, 0.84f, 0.96f);
        }
        GLES30.glUniform1f(skyTime, time);
        GLES30.glUniform1f(skyCloud, menuNight ? 0.10f : 0.30f);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, skyTex);
        GLES30.glUniform1i(skyTexU, 0);
        GLES30.glUniform1f(skyOnU, skyTex != 0 && !menuNight ? 0.35f : 0f);
        GLES30.glUniform1f(skyWeatherU, menuNight ? 3f : 0f);
        bindMesh(skyMesh, true);
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, skyMesh.count, GLES30.GL_UNSIGNED_INT, 0);
        GLES30.glDepthMask(true);
        GLES30.glEnable(GLES30.GL_CULL_FACE);

        // studio lighting: warm key light, generous ambient so dark
        // colourways (Deep Armour, Tech Black) still read.
        GLES30.glUseProgram(progMain);
        GLES30.glUniform3f(uCamPos, camX, camY, camZ);
        GLES30.glUniform3f(uSunDir, -0.45f, 0.78f, 0.55f);
        gen4Light.vp = vp;
        gen4Light.camPos = new float[]{camX, camY, camZ};
        gen4Light.sunDir = new float[]{-0.45f, 0.78f, 0.55f};
        gen4Light.sunCol = ColourModel.MENU_SUN.clone();
        gen4Light.amb = ColourModel.MENU_AMB.clone();
        gen4Light.fogCol = new float[]{0.78f, 0.87f, 0.95f};
        gen4Light.fogDen = 0f; gen4Light.haze = 0.35f; gen4Light.time = time;
        GLES30.glUniform3fv(uSunCol, 1, ColourModel.MENU_SUN, 0);
        GLES30.glUniform3fv(uAmb, 1, ColourModel.MENU_AMB, 0);
        GLES30.glUniform3f(uFogCol, 0.78f, 0.87f, 0.95f);
        GLES30.glUniform1f(uFogDen, 0f);
        GLES30.glUniform1f(uWet, 0f);
        GLES30.glUniform1f(uWetness, 0f);
        GLES30.glUniform1f(uHaze, 0.35f);
        bindPbrTexture();
        bindPackagedTextures();
        GLES30.glUniform1f(uTime, time);
        GLES30.glUniform1f(uAlpha, 1f);
        GLES30.glUniform1f(uClear, 0f);

        drawMesh(showcaseFloor, IDENTITY);
        drawMesh(showcaseRing, IDENTITY);

        // soft contact shadow under the bike, aligned with its heading
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDepthMask(false);
        GLES30.glUniform1f(uAlpha, 0.62f);
        float[] sm = new float[16];
        Matrix.setIdentityM(sm, 0);
        Matrix.translateM(sm, 0, 0.22f, 0.015f, 0.16f);
        Matrix.rotateM(sm, 0, (float) Math.toDegrees(-game.showcaseAngle), 0, 1, 0);
        Matrix.scaleM(sm, 0, 0.62f, 1f, 1.35f);
        drawMesh(blobShadow, sm);
        GLES30.glUniform1f(uAlpha, 1f);
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);

        // Selected bike on the turntable (riderless, matching the
        // generation-diff renders so tank/seat/tail read clearly;
        // rider outfit previews in the chips and applies in race).
        dynPitch = dynFork = dynRear = dynChain = dynSpinF = 0f;
        dynSteer = 0f; dynVariant = game.variant;
        dynLod = 0;
        drawBike(game.gen, game.colourIdx, true, 0f, 0f, 0f,
                game.showcaseAngle, 0f, 0f, game.riderIdx, false, false, false, false);
    }

    // ----------------------------------------------------------------- camera
    /** Bike-local point (x right, y up, z back) to world, incl. lean roll. */
    private float[] bikeLocalToWorld(float lx, float ly, float lz) {
        float lean = game.lean, h = game.heading;
        float rx = lx * (float) Math.cos(lean) + ly * (float) Math.sin(lean);
        float ry = -lx * (float) Math.sin(lean) + ly * (float) Math.cos(lean);
        float wx = game.px + rx * (float) Math.cos(h) - lz * (float) Math.sin(h);
        float wz = game.pz + rx * (float) Math.sin(h) + lz * (float) Math.cos(h);
        return new float[]{wx, game.py + ry, wz};
    }

    private void updateCamera(float dt) {
        float fx = (float) Math.sin(game.heading), fz = -(float) Math.cos(game.heading);
        switch (game.phase) {
            case SPLASH: case MENU: {
                // slow orbit around player bike on grid / menu backdrop
                float a = time * 0.16f;
                float cx = game.track != null ? game.px : 0, cz = game.track != null ? game.pz : 0;
                float cy = game.track != null ? game.py : 0;
                camX = cx + (float) Math.sin(a) * 7.5f;
                camZ = cz + (float) Math.cos(a) * 7.5f;
                camY = cy + 2.1f + (float) Math.sin(time * 0.4f) * 0.3f;
                lookX = cx; lookY = cy + 0.75f; lookZ = cz;
                camRoll = 0;
                break;
            }
            case CINEMATIC: {
                // pan around the grid/riders, then sweep in to player's bike
                float t = Math.min(1f, game.phaseTime / 7.5f);
                float ease = t * t * (3 - 2 * t);
                float startA = game.heading + 2.6f, endA = game.heading + 0.55f;
                float ang = startA + (endA - startA) * ease;
                float radius = 26f + (4.6f - 26f) * ease;
                float heightC = 7.5f + (1.7f - 7.5f) * ease;
                // centre drifts from mid-grid to player
                float gx = game.px + fx * 12f * (1 - ease), gz = game.pz + fz * 12f * (1 - ease);
                camX = gx + (float) Math.sin(ang) * radius;
                camZ = gz - (float) Math.cos(ang) * radius;
                camY = game.py + heightC;
                lookX = gx; lookY = game.py + 0.8f; lookZ = gz;
                camRoll = 0;
                break;
            }
            case PHOTO: {
                float a = game.heading + game.photoAngle;
                camX = game.px + (float) Math.sin(a) * game.photoDist;
                camZ = game.pz - (float) Math.cos(a) * game.photoDist;
                camY = game.py + game.photoHeight;
                lookX = game.px; lookY = game.py + 0.7f; lookZ = game.pz;
                camRoll = 0;
                break;
            }
            default: {
                if (game.cameraMode == 0
                        && game.phase != GameState.Phase.REPLAY) { // cockpit
                    // Local eye (0, 1.38, 0.02): behind the bars/cluster and
                    // mirrors (z=-0.39..-0.48) so they frame the view, ahead
                    // of where the torso was (torso/helmet hidden in cockpit).
                    // Transform through bike roll (-lean about Z) then yaw.
                    float[] eye = bikeLocalToWorld(0f, 1.42f, 0.12f);
                    camX = eye[0]; camY = eye[1]; camZ = eye[2];
                    lookX = camX + fx * 29.8f;
                    lookY = camY - 3.14f; // ~6 deg pitch down
                    lookZ = camZ + fz * 29.8f;
                    camRoll = game.lean * 0.92f;
                } else {
                    float back = game.cameraMode == 1 ? 4.2f : 10.5f;
                    float up = game.cameraMode == 1 ? 1.55f : 3.4f;
                    float tx = game.px - fx * back, tz = game.pz - fz * back;
                    float ty = game.py + up;
                    float k = Math.min(1f, dt * 7f);
                    if (frame < 3) { camX = tx; camY = ty; camZ = tz; }
                    camX += (tx - camX) * k; camY += (ty - camY) * k; camZ += (tz - camZ) * k;
                    lookX = game.px + fx * 9f; lookZ = game.pz + fz * 9f;
                    lookY = game.py + 0.9f;
                    camRoll = game.lean * 0.28f;
                }
            }
        }
    }

    // ---------------------------------------------------------------- mirrors
    private void drawCockpitMirrors() {
        // mirror glass quads at bar ends, textured with rear-view FBO (flipped in shader uv)
        GLES30.glUseProgram(progTex);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glUniform1i(texSampler, 0);
        GLES30.glUniform1f(texAlpha, 1f);
        GLES30.glUniform1f(texEmissive,
                game.weather == GameState.Weather.NIGHT ? 0.85f : 0f);
        float[] bm = new float[16];
        bikeMatrix(bm, game.px, game.py, game.pz, game.heading, game.lean,
                game.dyn != null ? game.dyn.pitch : 0f);
        for (int side = -1; side <= 1; side += 2) {
            // Shaped glass geometry in bike-local coordinates, sitting just
            // rider-side of the plain glass inside the housing/bezel: the
            // reflection is clipped to the generation's mirror outline,
            // with no generic rectangle corners.
            float[] glassBm = bm;
            if (game.gen == 4 && gen4ModelReady()) {
                float[] pc = BikeFactory.mirrorCentre(4);
                float[] off = matTranslate(
                        side * (Gen4Model.MIRROR_CENTRE[0] - pc[0]),
                        Gen4Model.MIRROR_CENTRE[1] - pc[1],
                        Gen4Model.MIRROR_CENTRE[2] + 0.368f);
                glassBm = matMul(bm, matMul(
                        steerMatrix(game.dyn != null
                                ? game.dyn.steerAngle : 0f), off));
            }
            Matrix.multiplyMM(mvp, 0, vp, 0, glassBm, 0);
            GLES30.glUniformMatrix4fv(texMvp, 1, false, mvp, 0);
            int sideIdx = side < 0 ? 0 : 1;
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mirrorTex[sideIdx]);
            // UV tracking: reflection keeps moving with physics
            // between cadenced texture refreshes.
            float[] shift = MirrorReflection.uvShift(
                    mirrorRendered[sideIdx], mirrorView[sideIdx]);
            GLES30.glUniform4f(texUvRect, shift[0], shift[1],
                    1f + shift[0], 1f + shift[1]);
            GlMesh q = mirrorGlassMesh(game.gen, side);
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, q.vbo);
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, q.ibo);
            int p = GLES30.glGetAttribLocation(progTex, "aPos");
            int t = GLES30.glGetAttribLocation(progTex, "aUv");
            GLES30.glEnableVertexAttribArray(p);
            GLES30.glVertexAttribPointer(p, 3, GLES30.GL_FLOAT, false, 48, 0);
            GLES30.glEnableVertexAttribArray(t);
            GLES30.glVertexAttribPointer(t, 2, GLES30.GL_FLOAT, false, 48, 40);
            GLES30.glDisable(GLES30.GL_CULL_FACE);
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, q.count, GLES30.GL_UNSIGNED_INT, 0);
            GLES30.glEnable(GLES30.GL_CULL_FACE);
        }
        GLES30.glUseProgram(progMain);
    }

    private void drawSigns() {
        if (signMeshes.isEmpty()) return;
        GLES30.glUseProgram(progTex);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glUniform1i(texSampler, 0);
        GLES30.glUniform1f(texAlpha, 1f);
        GLES30.glUniform1f(texEmissive, 0f);
        for (int i = 0; i < signMeshes.size() && i < signTextures.size(); i++) {
            if (signTextures.get(i) == 0) continue;
            GlMesh m = signMeshes.get(i);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, signTextures.get(i));
            float[] region = i < signRegions.size() ? signRegions.get(i) : null;
            if (region != null)
                GLES30.glUniform4f(texUvRect, region[0], region[1], region[2], region[3]);
            else
                GLES30.glUniform4f(texUvRect, 0f, 0f, 1f, 1f);
            Matrix.multiplyMM(mvp, 0, vp, 0, IDENTITY, 0);
            GLES30.glUniformMatrix4fv(texMvp, 1, false, mvp, 0);
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, m.vbo);
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, m.ibo);
            int p = GLES30.glGetAttribLocation(progTex, "aPos");
            int t = GLES30.glGetAttribLocation(progTex, "aUv");
            GLES30.glEnableVertexAttribArray(p);
            GLES30.glVertexAttribPointer(p, 3, GLES30.GL_FLOAT, false, 48, 0);
            GLES30.glEnableVertexAttribArray(t);
            GLES30.glVertexAttribPointer(t, 2, GLES30.GL_FLOAT, false, 48, 40);
            GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.count, GLES30.GL_UNSIGNED_INT, 0);
        }
        GLES30.glUseProgram(progMain);
        // restore main attribs binding state next drawMesh call
    }

    // -------------------------------------------------------------- particles
    private final Random prng = new Random(42);
    private float[] rainPts;
    private void drawRain() {
        int n = quality == 2 ? 900 : 450;
        if (rainPts == null || rainPts.length < n * 3) rainPts = new float[n * 3];
        for (int i = 0; i < n; i++) {
            float fall = (time * 22f + i * 1.37f) % 26f;
            rainPts[i * 3] = camX + ((i * 37 % 60) - 30) + fall * 0.18f;
            rainPts[i * 3 + 1] = camY + 13f - fall;
            rainPts[i * 3 + 2] = camZ + ((i * 53 % 60) - 30);
        }
        drawPoints(rainPts, n, 2.2f, 0.75f, 0.82f, 0.92f, 0.55f);
    }

    private void drawSpray() {
        if (game.weather != GameState.Weather.RAIN || Math.abs(game.speed) < 6f) return;
        int n = quality == 2 ? 260 : 120;
        float[] pts = new float[n * 3];
        float fx = (float) Math.sin(game.heading), fz = -(float) Math.cos(game.heading);
        for (int i = 0; i < n; i++) {
            float age = ((time * 2.4f + i * 0.618f) % 1f);
            pts[i * 3] = game.px - fx * (0.8f + age * 5f) + (prng.nextFloat() - 0.5f) * age * 1.6f;
            pts[i * 3 + 1] = game.py + 0.15f + age * 1.1f;
            pts[i * 3 + 2] = game.pz - fz * (0.8f + age * 5f) + (prng.nextFloat() - 0.5f) * age * 1.6f;
        }
        drawPoints(pts, n, 3.2f, 0.85f, 0.88f, 0.92f, 0.4f);
    }

    private void drawPoints(float[] pts, int n, float size, float r, float g, float b, float a) {
        GLES30.glUseProgram(progPoints);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDepthMask(false);
        Matrix.multiplyMM(mvp, 0, vp, 0, IDENTITY, 0);
        GLES30.glUniformMatrix4fv(ptMvp, 1, false, mvp, 0);
        GLES30.glUniform1f(ptSize, size);
        GLES30.glUniform4f(ptCol, r, g, b, a);
        FloatBuffer fb = ByteBuffer.allocateDirect(n * 12)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(pts, 0, n * 3); fb.position(0);
        int p = GLES30.glGetAttribLocation(progPoints, "aPos");
        GLES30.glEnableVertexAttribArray(p);
        GLES30.glVertexAttribPointer(p, 3, GLES30.GL_FLOAT, false, 12, fb);
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, n);
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);
        GLES30.glUseProgram(progMain);
    }

    // ----------------------------------------------------------- world build
    /** Primitive growable arrays (v1.9.17): the old boxed
     *  List<Float>/List<Integer> allocated millions of objects per
     *  world rebuild (terrain grid alone ~2M Floats), GC/OOM
     *  pressure on every quit/map-change. */
    private static final class Builder {
        float[] v = new float[8192];
        int vSize = 0;
        int[] idx = new int[8192];
        int iSize = 0;
        int base = 0;
        void vert(float x, float y, float z, float nx, float ny, float nz,
                  float r, float g, float b, float a, float u, float vv) {
            if (vSize + 12 > v.length) {
                float[] nv = new float[v.length * 2];
                System.arraycopy(v, 0, nv, 0, vSize);
                v = nv;
            }
            v[vSize++] = x; v[vSize++] = y; v[vSize++] = z;
            v[vSize++] = nx; v[vSize++] = ny; v[vSize++] = nz;
            v[vSize++] = r; v[vSize++] = g; v[vSize++] = b;
            v[vSize++] = a; v[vSize++] = u; v[vSize++] = vv;
        }
        void index(int i) {
            if (iSize + 1 > idx.length) {
                int[] ni = new int[idx.length * 2];
                System.arraycopy(idx, 0, ni, 0, iSize);
                idx = ni;
            }
            idx[iSize++] = i;
        }
        void tri(int a, int b, int c) {
            index(base + a); index(base + b); index(base + c);
        }
        void quad4() { tri(0, 1, 2); tri(0, 2, 3); base += 4; }
        MeshData build() {
            MeshData md = new MeshData();
            md.vertices = new float[vSize];
            System.arraycopy(v, 0, md.vertices, 0, vSize);
            md.indices = new int[iSize];
            System.arraycopy(idx, 0, md.indices, 0, iSize);
            return md;
        }
    }

    private static float[] col(int argb) {
        return new float[]{((argb >> 16) & 255) / 255f, ((argb >> 8) & 255) / 255f, (argb & 255) / 255f};
    }

    /**
     * Semi-transparent racing-line ribbon (v1.9.18): blue default,
     * orange lighter braking, red heavy braking, from
     * RacingLineOverlay (per-circuit/weather/gen braking zones).
     * Rebuilt only when the key changes; ~600 samples, one draw.
     */
    private void drawRacingLineOverlay() {
        if (!game.racingLineEnabled || game.track == null) return;
        GameState.Phase ph = game.phase;
        if (ph != GameState.Phase.RACE && ph != GameState.Phase.COUNTDOWN
                && ph != GameState.Phase.CINEMATIC
                && ph != GameState.Phase.FINISH
                && ph != GameState.Phase.PAUSED) return;
        int key = game.trackIdx * 1000 + game.weather.ordinal() * 100
                + game.gen * 10 + game.variant;
        if (key != racingLineKey || racingLineMesh == null) {
            racingLineKey = key;
            if (racingLineMesh != null) deleteMesh(racingLineMesh);
            racingLineMesh = null;
            try {
                TrackData t = game.track;
                BikeSpec spec = BikeSpec.forGen(game.specs, game.gen);
                float mu = SurfaceGrip.baseMu(
                        SurfaceGrip.stateFor(game.weather))
                        * GameState.weatherHandlingFactor(game.weather)
                        * spec.gripFactor;
                float decel = (spec.brakeDecel
                        + (game.variant == 1 && game.gen >= 3 ? 0.3f : 0f))
                        * GameState.weatherBrakeFactor(game.weather);
                RacingLineOverlay ov = RacingLineOverlay.build(
                        t.cum, t.curvature, t.length, t.width, mu, decel);
                Builder b = new Builder();
                float[] p = new float[4];
                int n = t.count();
                for (int i = 0; i <= n; i++) {
                    int idx = i % n;
                    float s = i == n ? t.length : t.cum[idx];
                    float[] c = RacingLineOverlay.zoneColour(ov.zone[idx]);
                    ribbonPoint(t, s, ov.lat[idx]
                            - RacingLineOverlay.HALF_WIDTH, 0.14f, p);
                    b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2],
                            RacingLineOverlay.ALPHA, 0, 18f);
                    ribbonPoint(t, s, ov.lat[idx]
                            + RacingLineOverlay.HALF_WIDTH, 0.14f, p);
                    b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2],
                            RacingLineOverlay.ALPHA, 1, 18f);
                    if (i > 0) {
                        int a = (i - 1) * 2;
                        b.index(a); b.index(a + 1); b.index(a + 2);
                        b.index(a + 1); b.index(a + 3); b.index(a + 2);
                    }
                }
                racingLineMesh = upload(b.build());
                racingLineMesh.transparent = true;
            } catch (Throwable ignored) {
                racingLineMesh = null; // fail-soft: no overlay
            }
        }
        if (racingLineMesh != null) drawMesh(racingLineMesh, IDENTITY);
    }

    private void buildWorld(TrackData t, int trackIdx) {
        for (GlMesh m : worldMeshes) deleteMesh(m);
        worldMeshes.clear();
        for (GlMesh m : nightMeshes) deleteMesh(m);
        nightMeshes.clear();
        for (GlMesh m : signMeshes) deleteMesh(m);
        signMeshes.clear();
        for (int tex : signTextures)
            if (tex != signageTex)
                GLES30.glDeleteTextures(1, new int[]{tex}, 0);
        signTextures.clear();
        signRegions.clear();

        Builder opaque = new Builder();
        Builder trans = new Builder();
        Random rng = new Random(1234 + trackIdx * 77);

        // theme colours
        int grass = t.theme == 1 ? 0xFF5E8F3E : t.theme == 2 ? 0xFF6FA04A : t.theme == 3 ? 0xFF8A9A4E : 0xFF5F9E46;
        int hill = t.theme == 1 ? 0xFF4E7A4A : t.theme == 2 ? 0xFF7A9A5E : t.theme == 3 ? 0xFF9A8A5E : 0xFF4E7A5A;

        // ground plane
        float[] gc = col(grass);
        addQuad(opaque, -2600, -0.4f, -2600, 2600, -0.4f, -2600, 2600, -0.4f, 2600, -2600, -0.4f, 2600,
                0, 1, 0, gc, 1f, 2f);
        float[] hc = col(hill);
        // Distant field patches so the ground plane has readable
        // detail to the horizon (venue palette), under terrain grid.
        {
            int[][] fieldCols = {
                {0xFF5F9E46, 0xFF74AC52, 0xFF8FAE4E, 0xFF4E8A44},
                {0xFF6FA04A, 0xFFC2A55E, 0xFF7FA84E, 0xFF9AAE56},
                {0xFF6FA04A, 0xFF86B45A, 0xFFC8B46A, 0xFF5E9448},
                {0xFFA89A5E, 0xFF8A9A52, 0xFFC0AA68, 0xFF7A8A4A}};
            int[] fc = fieldCols[Math.max(0, Math.min(3, t.theme))];
            for (int gx = -6; gx < 6; gx++) for (int gz = -6; gz < 6; gz++) {
                float cx = gx * 430f + 215f, cz = gz * 430f + 215f;
                if (Math.hypot(cx, cz) < 620f) continue;
                if (t.theme == 0 && cz > 520f) continue; // sea
                float[] fcol = col(fc[Math.abs(gx * 7 + gz * 13) % fc.length]);
                addQuad(opaque, cx - 215, -0.36f, cz - 215, cx + 215, -0.36f, cz - 215,
                        cx + 215, -0.36f, cz + 215, cx - 215, -0.36f, cz + 215,
                        0, 1, 0, fcol, 1f, 2f);
            }
        }
        // ocean for Phillip Island (south = +z side of circuit bounds)
        if (t.theme == 0) {
            float[] oc = col(0xFF14608F);
            Builder ocean = new Builder();
            addQuad(ocean, -2600, -0.28f, 520, 2600, -0.28f, 520, 2600, -0.28f, 2600, -2600, -0.28f, 2600,
                    0, 1, 0, oc, 1f, 8f);
            worldMeshes.add(upload(ocean.build()));
            // foam line + cliffs + headlands along the coast
            float[] cc = col(0xFF8A7A66);
            addQuad(opaque, -2600, -0.24f, 512, 2600, -0.24f, 512,
                    2600, -0.24f, 526, -2600, -0.24f, 526,
                    0, 1, 0, col(0xFFF4F8F6), 1f, 3f);
            for (int i = 0; i < 40; i++) {
                float cx = -1400 + i * 72 + rng.nextFloat() * 30;
                float cz = 500 + rng.nextFloat() * 40;
                // v1.9.21: scenery bases clear the whole circuit.
                if (SceneryPlacement.distanceToTrack(t, cx, cz) - 45f
                        <= SceneryPlacement.requiredDistance(t)) continue;
                addBox(opaque, cx, -3.5f, cz, 76, 7, 46, cc, 3f);
            }
            for (int i = 0; i < 7; i++) { // Bass Strait headlands/islands
                float hx = -1500 + i * 480 + rng.nextFloat() * 160;
                float hz = 1150 + rng.nextFloat() * 500;
                float hr = 300 + rng.nextFloat() * 260;
                if (SceneryPlacement.distanceToTrack(t, hx, hz) - hr
                        <= SceneryPlacement.requiredDistance(t)) continue;
                addCone(opaque, hx, -2, hz, hr,
                        55 + rng.nextFloat() * 70, 9, hc, 2f);
            }
        }
        // Layered horizon ridges + venue silhouettes.
        for (int ring = 0; ring < 2; ring++) {
            int n = ring == 0 ? 40 : 30;
            float baseDist = ring == 0 ? 1150f : 1750f;
            float shade = ring == 0 ? 0.82f : 1.08f;
            float[] rc = {hc[0] * shade, hc[1] * shade, hc[2] * shade};
            for (int i = 0; i < n; i++) {
                double a = i / (double) n * Math.PI * 2 + ring * 0.11;
                float dist = baseDist + rng.nextFloat() * 420f;
                float hx = (float) Math.cos(a) * dist, hz = (float) Math.sin(a) * dist;
                if (t.theme == 0 && hz > 620) continue;
                float hh = t.theme == 2 ? 16 + rng.nextFloat() * 30
                        : (ring == 0 ? 60 : 110) + rng.nextFloat() * (ring == 0 ? 80 : 150);
                float hr = 330 + rng.nextFloat() * 380;
                // v1.9.21: ridge cone bases must not reach the circuit
                // (centres at 1150 m with 710 m bases could overlap it).
                if (SceneryPlacement.distanceToTrack(t, hx, hz) - hr
                        <= SceneryPlacement.requiredDistance(t)) continue;
                addCone(opaque, hx, -2, hz, hr, hh, 9, rc, 2f);
            }
        }
        buildVenueHorizon(opaque, t, rng, hc);

        // track ribbons
        buildRibbon(opaque, t, -t.width / 2, t.width / 2, 0.06f, col(0xFF33363B), 1f, true);
        // white edge lines
        buildRibbon(opaque, t, -t.width / 2, -t.width / 2 + 0.35f, 0.085f, col(0xFFF2F2F2), 17f, false);
        buildRibbon(opaque, t, t.width / 2 - 0.35f, t.width / 2, 0.085f, col(0xFFF2F2F2), 17f, false);
        // kerbs (red/white, blue/white at Phillip Island) on corner sections
        buildKerbs(opaque, t);
        // start line chequers
        buildStartLine(opaque, t);
        // grass banks / runoff slopes
        buildBank(opaque, t, -1, gc);
        buildBank(opaque, t, 1, gc);
        buildOuterTerrain(opaque, t, gc);
        // gravel traps outside faster corners
        buildGravel(opaque, t);

        // barriers + debris fencing
        buildBarriers(opaque, trans, t);
        buildTyreStacks(opaque, t);
        // trees (with baked soft contact shadows)
        buildTrees(opaque, trans, t, rng);
        // grandstands + crowds
        buildGrandstands(opaque, trans, t, rng);
        // pit building, tower, paddock, gantry
        buildPits(opaque, trans, t);
        buildMarshalPosts(opaque, t);
        buildExtraScenery(opaque, trans, t, rng);
        // tyre marbles offline + static skid decals in braking zones
        buildMarbles(opaque, t, rng);
        buildSkidDecals(trans, t);
        // trackside floodlights (v1.9.40 night mode)
        buildFloodlights(opaque, t);
        // corner name boards + sponsor signs (textured)
        buildSigns(t);

        worldMeshes.add(upload(opaque.build()));
        GlMesh tm = upload(trans.build());
        tm.transparent = true;
        worldMeshes.add(tm);
    }


    /** Floodlight poles alongside the track (v1.9.40): tall mast,
     *  angled head with emissive lamp panel (mat 18 flat emissive,
     *  blooms at night), plus a translucent light pool on the road
     *  in nightMeshes (drawn only in NIGHT weather). Poles are
     *  built in every weather so the circuit furniture is
     *  consistent; placement behind the fence via
     *  SceneryPlacement.floodlights. */
    private void buildFloodlights(Builder b, TrackData t) {
        Builder pools = new Builder();
        float[] pole = col(0xFF3A4149);
        float[] lamp = col(0xFFFFF6DC);
        for (SceneryPlacement.Item it : SceneryPlacement.floodlights(t)) {
            float gy = TerrainProfile.heightAt(t, it.cx, it.cz);
            addOrientedBox(b, it.cx, gy + 7f, it.cz, it.tx, it.tz,
                    0.32f, 14f, 0.32f, pole, 6f);
            // head arm reaching toward the track + lamp panel
            float hx = it.wx(0, -it.side * 2.2f);
            float hz = it.wz(0, -it.side * 2.2f);
            addOrientedBox(b, it.wx(0, -it.side * 1.1f), gy + 14.1f,
                    it.wz(0, -it.side * 1.1f), it.tx, it.tz,
                    0.22f, 0.22f, 2.4f, pole, 6f);
            addOrientedBox(b, hx, gy + 13.8f, hz, it.tx, it.tz,
                    2.6f, 0.9f, 0.35f, lamp, 18f);
            // light pool on the road below/inside the lamp
            float[] smp = new float[7];
            t.sample(it.s, smp);
            float px = smp[0], pz = smp[2], py = smp[1] + 0.10f;
            int seg = 20;
            float[] radii = {0f, 0.55f, 1f};
            float[] alphas = {0.30f, 0.16f, 0f};
            for (int ring = 0; ring + 1 < radii.length; ring++) {
                for (int i = 0; i < seg; i++) {
                    double a0 = i / (double) seg * Math.PI * 2;
                    double a1 = (i + 1) / (double) seg * Math.PI * 2;
                    double[] ang = {a0, a0, a1, a1};
                    int[] rr = {ring, ring + 1, ring + 1, ring};
                    for (int k = 0; k < 4; k++) {
                        float ex = (float) Math.cos(ang[k]) * radii[rr[k]];
                        float ez = (float) Math.sin(ang[k]) * radii[rr[k]];
                        pools.vert(px + (ex * it.tx + ez * (-it.tz)) * 17f,
                                py,
                                pz + (ex * it.tz + ez * it.tx) * 17f,
                                0, 1, 0, lamp[0], lamp[1], lamp[2],
                                alphas[rr[k]], radii[rr[k]], 18f);
                    }
                    pools.tri(0, 2, 1); pools.tri(0, 3, 2);
                    pools.base += 4;
                }
            }
        }
        GlMesh pm = upload(pools.build());
        pm.transparent = true;
        nightMeshes.add(pm);
    }

    /** Distant venue silhouettes: Tuscan cypress/farmhouses, Silverstone
     *  village + turbine, Laguna oaks, Phillip Island coastal scrub.
     *  Placement (with track clearance) lives in TreePlacement. */
    private void buildVenueHorizon(Builder b, TrackData t, Random rng, float[] hc) {
        for (TreePlacement.Horizon hz : TreePlacement.horizon(t, rng)) {
            float x = hz.x, z = hz.z;
            switch (hz.kind) {
                case TreePlacement.Horizon.FARMHOUSE:
                    addBox(b, x, 7, z, 34, 14, 22, col(0xFFE4D4B4), 0f);
                    addCone(b, x, 13, z, 24, 10, 4, col(0xFF9A5A3A), 3f);
                    break;
                case TreePlacement.Horizon.TURBINE:
                    addBox(b, x, 26, z, 3, 52, 3, col(0xFFF2F4F6), 6f);
                    for (int bl = 0; bl < 3; bl++) {
                        double ba = bl * Math.PI * 2 / 3;
                        addBox(b, x + (float) Math.cos(ba) * 13, 52 + (float) Math.sin(ba) * 13,
                                z, 26, 1.6f, 0.8f, col(0xFFF2F4F6), 6f);
                    }
                    break;
                case TreePlacement.Horizon.CHURCH:
                    addBox(b, x, 9, z, 12, 18, 12, col(0xFFB8A88E), 0f);
                    addCone(b, x, 17, z, 8, 22, 4, col(0xFF6A7078), 3f);
                    break;
                case TreePlacement.Horizon.HOUSE:
                    addBox(b, x, 5, z, 20, 10, 14, col(0xFFD8C8AC), 0f);
                    addCone(b, x, 9, z, 15, 7, 4, col(0xFF8A6A4E), 3f);
                    break;
                default: // tree / scrub cone, venue colour
                    int c = t.theme == 1 ? 0xFF244A2E
                            : t.theme == 2 ? 0xFF4A7A3A
                            : t.theme == 3 ? 0xFF5E6E36 : 0xFF3E6E3E;
                    addCone(b, x, 0, z, hz.r, hz.h, 8, col(c), 15f);
                    break;
            }
        }
    }

    /** Flag marshal posts at corners: hut, roof, flag, orange kit
     *  box. Placement from SceneryPlacement (v1.9.21): oriented
     *  along the tangent and behind the debris fence (was inside
     *  the fence at width/2+13, axis-aligned). */
    private void buildMarshalPosts(Builder b, TrackData t) {
        int[] flagCols = {0xFFF2C400, 0xFF1E9E4A, 0xFF2456C8, 0xFFF2F2F2};
        for (SceneryPlacement.Item it : SceneryPlacement.marshalPosts(t)) {
            float gy = TerrainProfile.heightAt(t, it.cx, it.cz);
            addOrientedBox(b, it.cx, gy + 1.5f, it.cz, it.tx, it.tz,
                    3.2f, 3.0f, 2.4f, col(0xFFE8E4DA), 0f);
            addOrientedBox(b, it.cx, gy + 3.25f, it.cz, it.tx, it.tz,
                    3.8f, 0.35f, 3.0f, col(0xFF39404C), 0f);
            addOrientedBox(b, it.wx(0, -it.side * 0.1f), gy + 2.1f,
                    it.wz(0, -it.side * 0.1f), it.tx, it.tz,
                    2.6f, 1.1f, 2.5f, col(0xFF1A2836), 10f); // glass, NOT crowd (12)
            addOrientedBox(b, it.wx(1.9f, 0), gy + 0.55f, it.wz(1.9f, 0),
                    it.tx, it.tz, 1.1f, 1.1f, 1.1f, col(0xFFFF6A00), 0f);
            addOrientedBox(b, it.wx(-1.9f, 0), gy + 2.6f, it.wz(-1.9f, 0),
                    it.tx, it.tz, 0.12f, 5.2f, 0.12f, col(0xFF39404C), 6f);
            addOrientedBox(b, it.wx(-1.15f, 0), gy + 4.7f, it.wz(-1.15f, 0),
                    it.tx, it.tz, 1.5f, 0.95f, 0.08f,
                    col(flagCols[it.index % flagCols.length]), 0f);
        }
    }


    /** Extra spectator scenery (v1.9.29): marquees, flag poles,
     *  parked cars, campers, picnic shelters. Placement from
     *  SceneryPlacement.extraScenery: every footprint behind the
     *  fence and outside the circuit loop, grounded on terrain. */
    private void buildExtraScenery(Builder b, Builder trans,
                                   TrackData t, Random rng) {
        int[] tentCols = {0xFFF2F2F2, 0xFFD5001C, 0xFF2456C8,
                0xFFF2A900, 0xFF1E9E4A, 0xFFFF7A1A};
        int[] carCols = {0xFFC0C6CE, 0xFF22262C, 0xFF8A1E1E,
                0xFF2456C8, 0xFFF2F2F2, 0xFF3E6E4E, 0xFFF2A900};
        for (SceneryPlacement.Item it : SceneryPlacement.extraScenery(t)) {
            float gy = TerrainProfile.heightAt(t, it.cx, it.cz) - 0.1f;
            switch (it.kind) {
                case SceneryPlacement.TENT: {
                    float[] tc = col(tentCols[it.index % tentCols.length]);
                    addContactShadow(trans, it.cx + 2f, gy + 0.22f,
                            it.cz + 1.2f, 7.5f, 5f, 0.32f);
                    addOrientedBox(b, it.cx, gy + 1.5f, it.cz, it.tx, it.tz,
                            11f, 3.0f, 7f, col(0xFFF4F1E8), 0f);
                    // peaked marquee roof: two slabs meeting at ridge
                    for (int e = -1; e <= 1; e += 2)
                        addOrientedBox(b, it.wx(0, e * 1.8f), gy + 3.9f,
                                it.wz(0, e * 1.8f), it.tx, it.tz,
                                12f, 0.35f, 4.4f, tc, 0f);
                    addOrientedBox(b, it.cx, gy + 4.9f, it.cz, it.tx, it.tz,
                            12f, 0.5f, 0.7f, tc, 0f);
                    for (int px = -1; px <= 1; px += 2)
                        for (int pz = -1; pz <= 1; pz += 2)
                            addOrientedBox(b, it.wx(px * 5.2f, pz * 3.2f),
                                    gy + 1.6f, it.wz(px * 5.2f, pz * 3.2f),
                                    it.tx, it.tz, 0.18f, 3.2f, 0.18f,
                                    col(0xFF6A7078), 6f);
                    break;
                }
                case SceneryPlacement.FLAG_POLE: {
                    float[] fc = col(tentCols[(it.index * 2 + 1)
                            % tentCols.length]);
                    addOrientedBox(b, it.cx, gy + 4.5f, it.cz, it.tx, it.tz,
                            0.16f, 9.0f, 0.16f, col(0xFFE8ECF0), 6f);
                    addOrientedBox(b, it.wx(1.35f, 0), gy + 8.1f,
                            it.wz(1.35f, 0), it.tx, it.tz,
                            2.7f, 1.5f, 0.08f, fc, 0f);
                    addOrientedBox(b, it.wx(1.35f, 0), gy + 7.55f,
                            it.wz(1.35f, 0), it.tx, it.tz,
                            2.7f, 0.4f, 0.09f, col(0xFFFFFFFF), 0f);
                    break;
                }
                case SceneryPlacement.PARKED_VEHICLE: {
                    float[] cc = col(carCols[it.index % carCols.length]);
                    addContactShadow(trans, it.cx + 0.8f, gy + 0.2f,
                            it.cz + 0.5f, 3.0f, 1.5f, 0.36f);
                    addOrientedBox(b, it.cx, gy + 0.62f, it.cz, it.tx, it.tz,
                            4.4f, 0.75f, 1.85f, cc, 0f);
                    addOrientedBox(b, it.wx(-0.25f, 0), gy + 1.22f,
                            it.wz(-0.25f, 0), it.tx, it.tz,
                            2.3f, 0.62f, 1.7f, col(0xFF1A2836), 10f);
                    for (int wx2 = -1; wx2 <= 1; wx2 += 2)
                        for (int wz2 = -1; wz2 <= 1; wz2 += 2)
                            addOrientedBox(b,
                                    it.wx(wx2 * 1.55f, wz2 * 0.85f),
                                    gy + 0.34f,
                                    it.wz(wx2 * 1.55f, wz2 * 0.85f),
                                    it.tx, it.tz, 0.68f, 0.68f, 0.24f,
                                    col(0xFF14161A), 0f);
                    break;
                }
                case SceneryPlacement.CAMPER: {
                    addContactShadow(trans, it.cx + 1.2f, gy + 0.2f,
                            it.cz + 0.7f, 4.4f, 1.8f, 0.34f);
                    addOrientedBox(b, it.cx, gy + 1.55f, it.cz, it.tx, it.tz,
                            7.0f, 2.5f, 2.5f, col(0xFFF4F1E8), 14f);
                    addOrientedBox(b, it.cx, gy + 2.95f, it.cz, it.tx, it.tz,
                            7.2f, 0.3f, 2.7f, col(0xFF8A94A4), 16f);
                    addOrientedBox(b, it.wx(0, -it.side * 1.28f), gy + 1.9f,
                            it.wz(0, -it.side * 1.28f), it.tx, it.tz,
                            5.6f, 0.8f, 0.08f, col(0xFF1A2836), 10f);
                    addOrientedBox(b, it.wx(0, -it.side * 1.28f), gy + 0.85f,
                            it.wz(0, -it.side * 1.28f), it.tx, it.tz,
                            6.4f, 0.35f, 0.08f,
                            col(tentCols[it.index % tentCols.length]), 0f);
                    for (int wx2 = -1; wx2 <= 1; wx2 += 2)
                        addOrientedBox(b, it.wx(wx2 * 2.4f, 0), gy + 0.38f,
                                it.wz(wx2 * 2.4f, 0), it.tx, it.tz,
                                0.76f, 0.76f, 2.3f, col(0xFF14161A), 0f);
                    break;
                }
                default: { // PICNIC_SHELTER
                    addContactShadow(trans, it.cx + 1.4f, gy + 0.2f,
                            it.cz + 0.8f, 4.2f, 3.0f, 0.32f);
                    for (int px = -1; px <= 1; px += 2)
                        for (int pz = -1; pz <= 1; pz += 2)
                            addOrientedBox(b, it.wx(px * 2.8f, pz * 1.8f),
                                    gy + 1.35f, it.wz(px * 2.8f, pz * 1.8f),
                                    it.tx, it.tz, 0.22f, 2.7f, 0.22f,
                                    col(0xFF5A4632), 0f);
                    addOrientedBox(b, it.cx, gy + 2.95f, it.cz, it.tx, it.tz,
                            6.8f, 0.3f, 4.6f, col(0xFF7A4A3A), 16f);
                    addOrientedBox(b, it.cx, gy + 0.85f, it.cz, it.tx, it.tz,
                            3.4f, 0.18f, 1.1f, col(0xFF8A6A4E), 0f);
                    for (int e = -1; e <= 1; e += 2)
                        addOrientedBox(b, it.wx(0, e * 1.05f), gy + 0.55f,
                                it.wz(0, e * 1.05f), it.tx, it.tz,
                                3.4f, 0.15f, 0.45f, col(0xFF8A6A4E), 0f);
                    break;
                }
            }
        }
    }

    private void ribbonPoint(TrackData t, float s, float lat, float yOff, float[] out) {
        t.sample(s, smp);
        float rx = -smp[4], rz = smp[3];
        // camber: tilt toward inside of corner
        float camber = GameState.clamp(smp[5] * 900f, -0.06f, 0.06f);
        out[0] = smp[0] + rx * lat;
        out[1] = smp[1] + yOff + lat * camber;
        out[2] = smp[2] + rz * lat;
        out[3] = smp[5];
    }

    private void buildRibbon(Builder b, TrackData t, float lat0, float lat1, float yOff,
                             float[] c, float mat, boolean uvAlong) {
        int n = t.count();
        float[] p = new float[4];
        int startBase = b.base;
        for (int i = 0; i <= n; i++) {
            float s = t.cum[i % n] + (i == n ? t.length - t.cum[n - 1] - (t.length - t.cum[n - 1]) + 0 : 0);
            if (i == n) s = t.length;
            else s = t.cum[i];
            ribbonPoint(t, s, lat0, yOff, p);
            b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 1, 0, mat);
            ribbonPoint(t, s, lat1, yOff, p);
            b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 1, uvAlong ? 1 : 0.2f, mat);
            if (i > 0) {
                int a = startBase + (i - 1) * 2;
                b.index(a); b.index(a + 1); b.index(a + 2);
                b.index(a + 1); b.index(a + 3); b.index(a + 2);
            }
        }
        b.base += (n + 1) * 2;
    }

    private void buildKerbs(Builder b, TrackData t) {
        int n = t.count();
        float[] red = col(0xFFC8102E), white = col(0xFFF5F5F5), blue = col(0xFF1446A0);
        float[] p = new float[4];
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < n; i++) {
                if (Math.abs(t.curvature[i]) < 0.004f) continue;
                float s0 = t.cum[i], s1 = i + 1 < n ? t.cum[i + 1] : t.length;
                float latA = side * t.width / 2, latB = side * (t.width / 2 + 1.1f);
                float[] c = (i / 3) % 2 == 0 ? (t.theme == 0 && side > 0 ? blue : red) : white;
                ribbonPoint(t, s0, latA, 0.05f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 1, 0, 4);
                ribbonPoint(t, s0, latB, 0.09f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 1, 1, 4);
                ribbonPoint(t, s1, latB, 0.09f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 1, 1, 4);
                ribbonPoint(t, s1, latA, 0.05f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 1, 0, 4);
                if (side > 0) { b.tri(0, 1, 2); b.tri(0, 2, 3); }
                else { b.tri(0, 2, 1); b.tri(0, 3, 2); }
                b.base += 4;
            }
        }
    }

    private void buildStartLine(Builder b, TrackData t) {
        float[] black = col(0xFF111111), white = col(0xFFFFFFFF);
        float[] p = new float[4];
        int cols = 8;
        for (int i = 0; i < cols; i++) {
            for (int row = 0; row < 2; row++) {
                float lat0 = -t.width / 2 + i * t.width / cols;
                float lat1 = -t.width / 2 + (i + 1) * t.width / cols;
                float s0 = row * 1.6f, s1 = (row + 1) * 1.6f;
                float[] c = (i + row) % 2 == 0 ? black : white;
                ribbonPoint(t, s0, lat0, 0.06f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 1, 0, 0);
                ribbonPoint(t, s0, lat1, 0.06f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 1, 1, 0);
                ribbonPoint(t, s1, lat1, 0.06f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 1, 1, 0);
                ribbonPoint(t, s1, lat0, 0.06f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 1, 0, 0);
                b.tri(0, 1, 2); b.tri(0, 2, 3); b.base += 4;
            }
        }
    }

    private void buildBank(Builder b, TrackData t, int side, float[] gc) {
        int n = t.count();
        float[] p = new float[4];
        int startBase = b.base;
        for (int i = 0; i <= n; i++) {
            float s = i == n ? t.length : t.cum[i];
            ribbonPoint(t, s, side * (t.width / 2 + 1.1f), 0.0f, p);
            b.vert(p[0], p[1], p[2], 0, 1, 0, gc[0], gc[1], gc[2], 1, 0, 2);
            ribbonPoint(t, s, side * TerrainProfile.BANK_END, -2.6f, p);
            b.vert(p[0], Math.max(p[1], -0.35f), p[2], 0, 1, 0, gc[0] * 0.92f, gc[1] * 0.95f, gc[2] * 0.92f, 1, 1, 2);
            if (i > 0) {
                int a = startBase + (i - 1) * 2;
                if (side > 0) { b.index(a); b.index(a + 1); b.index(a + 2); b.index(a + 1); b.index(a + 3); b.index(a + 2); }
                else { b.index(a); b.index(a + 2); b.index(a + 1); b.index(a + 1); b.index(a + 2); b.index(a + 3); }
            }
        }
        b.base += (n + 1) * 2;
    }


    /** Terrain heightfield (v1.9.3): single-valued grid whose height
     *  is TerrainProfile.heightAt (distance to nearest centreline).
     *  The old 300 m outer ribbons from every sample overlapped and
     *  sheeted over lower road sections, hiding the track under
     *  grass. A heightfield governed by the nearest section cannot. */
    private void buildOuterTerrain(Builder b, TrackData t, float[] gc) {
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int i = 0; i < t.count(); i++) {
            minX = Math.min(minX, t.x[i]); maxX = Math.max(maxX, t.x[i]);
            minZ = Math.min(minZ, t.z[i]); maxZ = Math.max(maxZ, t.z[i]);
        }
        float pad = 240f, step = TerrainProfile.GRID_STEP; // v1.9.4 finer
        minX -= pad; maxX += pad; minZ -= pad; maxZ += pad;
        if (t.theme == 0) maxZ = Math.min(maxZ, 545f); // keep Bass Strait open
        int nx = (int) Math.ceil((maxX - minX) / step) + 1;
        int nz = (int) Math.ceil((maxZ - minZ) / step) + 1;
        float[] heights = new float[nx * nz];
        float[] dists = new float[nx * nz];
        float[] hd = new float[2];
        for (int iz = 0; iz < nz; iz++) {
            for (int ix = 0; ix < nx; ix++) {
                float x = minX + ix * step, z = minZ + iz * step;
                // v1.9.17: one segment pass for height + distance
                // (was three full-circuit scans per grid point).
                TerrainProfile.meshHeightAndDist(t, x, z, hd);
                heights[iz * nx + ix] = hd[0];
                dists[iz * nx + ix] = hd[1];
            }
        }
        int startBase = b.base;
        for (int iz = 0; iz < nz; iz++) {
            for (int ix = 0; ix < nx; ix++) {
                float x = minX + ix * step, z = minZ + iz * step;
                float shade = 0.92f + 0.08f * (float) Math.abs(
                        Math.sin(ix * 12.9898 + iz * 78.233) % 1.0);
                b.vert(x, heights[iz * nx + ix], z, 0, 1, 0,
                        gc[0] * shade, gc[1] * shade, gc[2] * shade,
                        1, ix % 2, 2f);
            }
        }
        for (int iz = 0; iz + 1 < nz; iz++) {
            for (int ix = 0; ix + 1 < nx; ix++) {
                int a = startBase + iz * nx + ix;
                int v0 = iz * nx + ix;
                // v1.9.4: no terrain triangles in the road corridor;
                // road/kerb/bank ribbons cover the gap, grass can
                // never interpolate through the asphalt.
                float hw = t.width * 0.5f;
                if (!TerrainProfile.triangleInCorridor(Math.min(dists[v0],
                        Math.min(dists[v0 + nx], dists[v0 + nx + 1])), hw)) {
                    b.index(a); b.index(a + nx); b.index(a + nx + 1);
                }
                if (!TerrainProfile.triangleInCorridor(Math.min(dists[v0],
                        Math.min(dists[v0 + nx + 1], dists[v0 + 1])), hw)) {
                    b.index(a); b.index(a + nx + 1); b.index(a + 1);
                }
            }
        }
        b.base += nx * nz;
    }

    private void buildGravel(Builder b, TrackData t) {
        int n = t.count();
        float[] gravel = col(0xFFC2B49A);
        float[] p = new float[4];
        for (int i = 0; i < n; i++) {
            float curv = t.curvature[i];
            if (Math.abs(curv) < 0.006f) continue;
            int side = curv > 0 ? -1 : 1; // outside of corner
            float s0 = t.cum[i], s1 = i + 1 < n ? t.cum[i + 1] : t.length;
            float latA = side * (t.width / 2 + 1.2f), latB = side * (t.width / 2 + 13f);
            ribbonPoint(t, s0, latA, 0.03f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, gravel[0], gravel[1], gravel[2], 1, 0, 3);
            ribbonPoint(t, s0, latB, -0.5f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, gravel[0], gravel[1], gravel[2], 1, 1, 3);
            ribbonPoint(t, s1, latB, -0.5f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, gravel[0], gravel[1], gravel[2], 1, 1, 3);
            ribbonPoint(t, s1, latA, 0.03f, p); b.vert(p[0], p[1], p[2], 0, 1, 0, gravel[0], gravel[1], gravel[2], 1, 0, 3);
            if (side > 0) { b.tri(0, 1, 2); b.tri(0, 2, 3); } else { b.tri(0, 2, 1); b.tri(0, 3, 2); }
            b.base += 4;
        }
    }

    private void buildBarriers(Builder opaque, Builder trans, TrackData t) {
        float[] wall = col(0xFFD8DCE2), red = col(0xFFC8102E), post = col(0xFF6A7078);
        float[] p = new float[4];
        float wallLat = t.width / 2 + 15.5f;
        for (float s = 0; s < t.length; s += 14f) {
            for (int side = -1; side <= 1; side += 2) {
                t.sample(s, smp);
                float tx = smp[3], tz = smp[4];
                float rx = -tz, rz = tx;
                ribbonPoint(t, s, side * wallLat, 0, p);
                float baseY = TerrainProfile.groundY(smp[1], wallLat,
                        t.width * 0.5f) - 0.10f;
                // Armco + concrete oriented along the track tangent so
                // the wall is continuous on every heading (axis-aligned
                // boxes left gaps/spokes on east-west sections).
                addOrientedBox(opaque, p[0], baseY + 0.85f, p[2], tx, tz,
                        13.8f, 0.62f, 0.34f,
                        ((int) (s / 14) % 4 == 0) ? red : wall, 11f);
                addOrientedBox(opaque, p[0], baseY + 0.30f, p[2], tx, tz,
                        13.8f, 0.60f, 0.52f, col(0xFFB9BDC2), 13f);
                addBox(opaque, p[0], baseY + 1.9f, p[2], 0.12f, 2.6f, 0.12f, post, 6f);
                // debris fence panel (translucent) above the Armco
                float[] fence = col(0xFF9AA4AE);
                float x0 = p[0] - tx * 7f, z0 = p[2] - tz * 7f;
                float x1 = p[0] + tx * 7f, z1 = p[2] + tz * 7f;
                float y0 = baseY + 1.15f;
                trans.vert(x0, y0, z0, -rx * side, 0, -rz * side, fence[0], fence[1], fence[2], 0.20f, 0, 0);
                trans.vert(x1, y0, z1, -rx * side, 0, -rz * side, fence[0], fence[1], fence[2], 0.20f, 1, 0);
                trans.vert(x1, y0 + 1.9f, z1, -rx * side, 0, -rz * side, fence[0], fence[1], fence[2], 0.20f, 1, 1);
                trans.vert(x0, y0 + 1.9f, z0, -rx * side, 0, -rz * side, fence[0], fence[1], fence[2], 0.20f, 0, 1);
                trans.tri(0, 1, 2); trans.tri(0, 2, 3);
                trans.tri(0, 2, 1); trans.tri(0, 3, 2);
                trans.base += 4;
            }
        }
    }

    /** Tyre stacks on corner outsides, just inside the wall face. */
    private void buildTyreStacks(Builder opaque, TrackData t) {
        float[] p = new float[4];
        float[] tyreCols = {0xFF1A1A1C, 0xFFF2F2F2, 0xFFC8102E};
        for (float s = 0; s < t.length; s += 7f) {
            t.sample(s, smp);
            if (Math.abs(smp[5]) < 0.005f) continue;
            int side = smp[5] > 0 ? -1 : 1; // outside of corner
            ribbonPoint(t, s, side * (t.width / 2 + 14.2f), 0, p);
            float baseY = TerrainProfile.groundY(smp[1],
                    t.width / 2 + 14.2f, t.width * 0.5f) - 0.05f;
            for (int stack = 0; stack < 3; stack++)
                addBox(opaque, p[0], baseY + 0.22f + stack * 0.42f, p[2],
                        0.85f, 0.40f, 0.85f,
                        col((int) tyreCols[(stack + (int) (s / 7)) % 3]), 7f);
        }
    }

    private void buildTrees(Builder b, Builder trans, TrackData t, Random rng) {
        // Varied species per venue, every trunk planted on TerrainProfile
        // ground. Placement lives in TreePlacement (v1.9.6): every tree
        // and hedgerow cone is clearance-checked against the nearest
        // centreline segment of the WHOLE circuit, so no trunk or
        // canopy can sit on road/kerb/runoff/wall at hairpins or
        // infield loops (previously scattered from one section only).
        int[][] palettes = {
                {0xFF3E6E3E, 0xFF4E7A4A, 0xFF5E8F52, 0xFF2E5A34},   // PI coastal
                {0xFF244A2E, 0xFF2E5A34, 0xFF3E6E3E, 0xFF5E7A36},   // Mugello
                {0xFF4A7A3A, 0xFF5E8F3E, 0xFF6FA04A, 0xFF3E6E3E},   // Silverstone
                {0xFF66703A, 0xFF7A8444, 0xFF5E7A36, 0xFF8A9A4E}};  // Laguna oak
        int[] palette = palettes[Math.max(0, Math.min(3, t.theme))];
        for (TreePlacement.Tree tr : TreePlacement.trees(t, rng)) {
            float gy = TerrainProfile.heightAt(t, tr.x, tr.z) - 0.25f;
            float h = tr.h;
            float[] trunk = col(tr.trunkDark ? 0xFF4A3828 : 0xFF5A4632);
            float[] leaf = col(palette[tr.leafIdx]);
            addContactShadow(trans, tr.x + 1.6f, gy + 0.28f, tr.z + 1.0f,
                    2.6f + h * 0.22f, 1.9f + h * 0.16f, 0.34f);
            if (tr.species == 0) {
                // Tuscan cypress: tall narrow flame
                addBox(b, tr.x, gy + h * 0.18f, tr.z, tr.trunkR, h * 0.36f, tr.trunkR, trunk, 0f);
                addCone(b, tr.x + tr.leanX * 0.3f, gy + h * 0.22f, tr.z + tr.leanZ * 0.3f,
                        tr.cypressR, h * 1.25f, 7, leaf, 15f);
            } else if (tr.species == 1) {
                // Umbrella / broad oak: short trunk, wide layered canopy
                addBox(b, tr.x + tr.leanX * 0.4f, gy + h * 0.26f, tr.z + tr.leanZ * 0.4f,
                        tr.trunkR * 1.4f, h * 0.52f, tr.trunkR * 1.4f, trunk, 0f);
                addCone(b, tr.x + tr.leanX, gy + h * 0.48f, tr.z + tr.leanZ,
                        tr.umbrellaR, h * 0.34f, 9, leaf, 15f);
                addCone(b, tr.x + tr.leanX * 1.2f, gy + h * 0.66f, tr.z + tr.leanZ * 1.2f,
                        tr.umbrellaR * 0.68f, h * 0.30f, 8,
                        col(palette[tr.umbrellaLeafIdx]), 15f);
            } else {
                // Coastal ti-tree / English oak / pine: branched canopy blobs
                addBox(b, tr.x + tr.leanX * 0.3f, gy + h * 0.30f, tr.z + tr.leanZ * 0.3f,
                        tr.trunkR, h * 0.60f, tr.trunkR, trunk, 0f);
                for (int k = 0; k < tr.blobs; k++) {
                    addCone(b, tr.x + tr.blobX[k], gy + h * (0.52f + k * 0.16f),
                            tr.z + tr.blobZ[k], tr.blobR[k], tr.blobH[k], 8,
                            col(palette[tr.blobLeafIdx[k]]), 15f);
                }
            }
        }
        // Hedgerow / scrub line nearer the barriers for depth.
        for (TreePlacement.Hedge hd : TreePlacement.hedges(t, rng)) {
            float gy = TerrainProfile.heightAt(t, hd.x, hd.z) - 0.15f;
            addCone(b, hd.x, gy, hd.z, hd.r, hd.h, 7,
                    col(palette[hd.leafIdx]), 15f);
        }
    }

    /** Raised crowd pavilions (v1.9.21): tiered grandstand on a
     *  plinth behind the fence, oriented along the tangent, crowd
     *  texture + dots on the tiers under a roof. Placement from
     *  SceneryPlacement — the old axis-aligned stands could sit on
     *  the road at infield loops (Laguna Seca: 0.7 m from the
     *  centreline) and the crowd read as flat ground clutter. */
    private void buildGrandstands(Builder b, Builder trans, TrackData t, Random rng) {
        float[] structure = col(0xFFB8BEC8), roof = col(0xFF2A4A7A);
        float[] seat = col(0xFF8A94A4), plinth = col(0xFF9AA2AE);
        int[] crowdCols = {0xFFD5001C, 0xFF1434A4, 0xFFFFFFFF, 0xFFF2A900, 0xFF222222, 0xFF00A8C8, 0xFFFF7A1A};
        for (SceneryPlacement.Item it : SceneryPlacement.grandstands(t)) {
            float by = TerrainProfile.heightAt(t, it.cx, it.cz);
            // across = signed right-of-travel; track is at -side.
            float front = -it.side; // direction toward the track
            addContactShadow(trans, it.cx + 7f, by + 0.06f, it.cz + 4f,
                    27f, 11f, 0.36f);
            // raised plinth + rear wall + side cheeks
            addOrientedBox(b, it.cx, by + 0.9f, it.cz, it.tx, it.tz,
                    45f, 1.8f, 15f, plinth, 13f);
            addOrientedBox(b, it.wx(0, -front * 6.8f), by + 4.6f,
                    it.wz(0, -front * 6.8f), it.tx, it.tz,
                    45f, 7.4f, 1.2f, structure, 14f);
            for (int end = -1; end <= 1; end += 2)
                addOrientedBox(b, it.wx(end * 22.2f, 0), by + 3.4f,
                        it.wz(end * 22.2f, 0), it.tx, it.tz,
                        1.0f, 5.0f, 15f, structure, 14f);
            // six seating tiers stepping up away from the track,
            // crowd texture on each tier riser (material 12)
            int tiers = 6;
            for (int tier = 0; tier < tiers; tier++) {
                float across = front * (5.6f - tier * 2.05f);
                float ty = by + 2.1f + tier * 1.12f;
                addOrientedBox(b, it.wx(0, across), ty,
                        it.wz(0, across), it.tx, it.tz,
                        43f, 0.55f, 2.3f, seat, 0f);
                addOrientedBox(b, it.wx(0, across + front * 0.9f),
                        ty + 0.62f, it.wz(0, across + front * 0.9f),
                        it.tx, it.tz, 43f, 1.15f, 0.35f,
                        col(0xFFFFFFFF), 12f);
            }
            // crowd dots seated on the tiers
            for (int i = 0; i < 240; i++) {
                float along = (rng.nextFloat() - 0.5f) * 41f;
                int tier = rng.nextInt(tiers);
                float across = front * (5.6f - tier * 2.05f);
                float cy = by + 2.75f + tier * 1.12f;
                float[] cc = col(crowdCols[rng.nextInt(crowdCols.length)]);
                addOrientedBox(b, it.wx(along, across), cy,
                        it.wz(along, across), it.tx, it.tz,
                        0.42f, 0.75f, 0.42f, cc, 12f);
            }
            // roof on posts over the top tiers
            addOrientedBox(b, it.wx(0, -front * 2.2f), by + 10.6f,
                    it.wz(0, -front * 2.2f), it.tx, it.tz,
                    47f, 0.5f, 13f, roof, 16f);
            for (int i = 0; i < 6; i++) {
                float along = -20f + i * 8f;
                addOrientedBox(b, it.wx(along, front * 3.4f), by + 6.4f,
                        it.wz(along, front * 3.4f), it.tx, it.tz,
                        0.45f, 8.4f, 0.45f, col(0xFF39404C), 6f);
            }
            // front fence rail + stair towers at the ends
            addOrientedBox(b, it.wx(0, front * 7.3f), by + 2.6f,
                    it.wz(0, front * 7.3f), it.tx, it.tz,
                    44f, 0.9f, 0.25f, col(0xFF6A7078), 6f);
            for (int end = -1; end <= 1; end += 2)
                addOrientedBox(b, it.wx(end * 20.5f, -front * 5.2f),
                        by + 4.4f, it.wz(end * 20.5f, -front * 5.2f),
                        it.tx, it.tz, 3.4f, 8.8f, 4.2f, structure, 14f);
        }
    }

    /** Pit complex + venue landmark + start gantry. Placement from
     *  SceneryPlacement (v1.9.21): every building footprint is
     *  clearance-checked against the whole circuit and sits behind
     *  the fence; gantry/bridge decks span over the track but their
     *  supports are behind the fence too. */
    private void buildPits(Builder b, Builder trans, TrackData t) {
        float[] wallC = col(0xFFE8ECF2), glass = col(0xFF2A3E55), accent = col(0xFFC8102E);
        SceneryPlacement.Item pit = null, tower = null, wing = null, villa = null;
        java.util.List<SceneryPlacement.Item> paddock =
                new ArrayList<SceneryPlacement.Item>();
        for (SceneryPlacement.Item it : SceneryPlacement.pits(t)) {
            switch (it.kind) {
                case SceneryPlacement.PIT_BUILDING: pit = it; break;
                case SceneryPlacement.TOWER: tower = it; break;
                case SceneryPlacement.WING: wing = it; break;
                case SceneryPlacement.VILLA: villa = it; break;
                default: paddock.add(it); break;
            }
        }
        float by = pit != null
                ? TerrainProfile.heightAt(t, pit.cx, pit.cz) : 0f;
        if (pit != null) {
            float front = -pit.side; // toward the track
            addContactShadow(trans, pit.cx + 10f, by + 0.06f, pit.cz + 6f,
                    82f, 17f, 0.34f);
            addOrientedBox(b, pit.cx, by + 5f, pit.cz, pit.tx, pit.tz,
                    150, 10, 18, wallC, 14f);
            addOrientedBox(b, pit.wx(0, front * 9.2f), by + 7.6f,
                    pit.wz(0, front * 9.2f), pit.tx, pit.tz,
                    148, 2.6f, 0.4f, glass, 10f);
            addOrientedBox(b, pit.cx, by + 10.4f, pit.cz, pit.tx, pit.tz,
                    154, 0.8f, 20, accent, 0f);
            for (int i = 0; i < 14; i++) {
                float along = -66 + i * 10.2f;
                addOrientedBox(b, pit.wx(along, front * 9.2f), by + 2.4f,
                        pit.wz(along, front * 9.2f), pit.tx, pit.tz,
                        7.5f, 4.8f, 0.4f, col(0xFF3A4250), 6f);
            }
            if (t.theme == 0) // Phillip Island white pit roofline
                addOrientedBox(b, pit.cx, by + 11.4f, pit.cz, pit.tx, pit.tz,
                        158, 0.5f, 22, col(0xFFF4F6F8), 0f);
        }
        if (tower != null) {
            float ty = TerrainProfile.heightAt(t, tower.cx, tower.cz);
            addOrientedBox(b, tower.cx, ty + 11f, tower.cz,
                    tower.tx, tower.tz, 12, 22, 12, wallC, 14f);
            addOrientedBox(b, tower.cx, ty + 20.5f, tower.cz,
                    tower.tx, tower.tz, 13, 3.4f, 13, glass, 10f);
            addOrientedBox(b, tower.cx, ty + 22.6f, tower.cz,
                    tower.tx, tower.tz, 14, 0.7f, 14, accent, 0f);
            if (t.theme == 0) { // control tower flag mast
                addOrientedBox(b, tower.cx, ty + 27f, tower.cz,
                        tower.tx, tower.tz, 0.35f, 9, 0.35f,
                        col(0xFF39404C), 6f);
                addOrientedBox(b, tower.wx(2.2f, 0), ty + 30.6f,
                        tower.wz(2.2f, 0), tower.tx, tower.tz,
                        4.4f, 1.6f, 0.15f, col(0xFF10479E), 0f);
            }
        }
        for (SceneryPlacement.Item it : paddock) {
            float py = TerrainProfile.heightAt(t, it.cx, it.cz);
            addOrientedBox(b, it.cx, py + 3f, it.cz, it.tx, it.tz,
                    it.aux1, 6, 14,
                    col(it.index % 3 == 0 ? 0xFFD8DEE8 : 0xFFB9C2CE), 14f);
            addOrientedBox(b, it.cx, py + 6.3f, it.cz, it.tx, it.tz,
                    it.aux1 + 1.5f, 0.6f, 15.5f, col(0xFF8A94A4), 16f);
        }
        // Start gantry: supports behind the fence, deck over the track.
        java.util.List<SceneryPlacement.Item> gantry =
                SceneryPlacement.gantrySupports(t);
        if (gantry.size() == 2) {
            SceneryPlacement.Item g0 = gantry.get(0), g1 = gantry.get(1);
            float gy0 = TerrainProfile.heightAt(t, g0.cx, g0.cz);
            float gy1 = TerrainProfile.heightAt(t, g1.cx, g1.cz);
            float deckY = Math.max(gy0, gy1) + 8.2f;
            addOrientedBox(b, g0.cx, gy0 + 4.1f, g0.cz, g0.tx, g0.tz,
                    0.7f, 8.2f, 0.7f, col(0xFF39404C), 6f);
            addOrientedBox(b, g1.cx, gy1 + 4.1f, g1.cz, g1.tx, g1.tz,
                    0.7f, 8.2f, 0.7f, col(0xFF39404C), 6f);
            float mx = (g0.cx + g1.cx) / 2, mz = (g0.cz + g1.cz) / 2;
            float span = (float) Math.hypot(g1.cx - g0.cx, g1.cz - g0.cz);
            addOrientedBox(b, mx, deckY, mz, g1.cx - g0.cx, g1.cz - g0.cz,
                    span, 1.1f, 0.9f, col(0xFF14181F), 6f);
            for (int i = 0; i < 5; i++) { // start lights under the deck
                float f = 0.32f + i * 0.09f;
                addBox(b, g0.cx + (g1.cx - g0.cx) * f, deckY - 1.0f,
                        g0.cz + (g1.cz - g0.cz) * f,
                        0.55f, 0.55f, 0.55f, col(0xFF30060A), 0f);
            }
        }
        // Venue landmarks (modelled from public track photos, own geometry)
        if (wing != null) { // Silverstone: the Wing pit complex
            float wy = TerrainProfile.heightAt(t, wing.cx, wing.cz);
            float front = -wing.side;
            addOrientedBox(b, wing.cx, wy + 9f, wing.cz, wing.tx, wing.tz,
                    210, 18, 26, col(0xFFDDE3EA), 14f);
            for (int i = 0; i < 5; i++) {
                float along = -84 + i * 42;
                addOrientedBox(b, wing.wx(along, 0), wy + 19.5f + i * 0.8f,
                        wing.wz(along, 0), wing.tx, wing.tz,
                        44, 1.2f, 30, col(0xFF8FA3B8), 16f);
            }
            addOrientedBox(b, wing.wx(0, front * 13.2f), wy + 12f,
                    wing.wz(0, front * 13.2f), wing.tx, wing.tz,
                    208, 5f, 0.4f, glass, 10f); // glass, NOT crowd (12)
        }
        if (villa != null) { // Mugello: Tuscan villa above the pits
            float vy = TerrainProfile.heightAt(t, villa.cx, villa.cz);
            addOrientedBox(b, villa.cx, vy + 14f, villa.cz,
                    villa.tx, villa.tz, 46, 16, 24, col(0xFFE3C9A0), 14f);
            addOrientedBox(b, villa.cx, vy + 23.5f, villa.cz,
                    villa.tx, villa.tz, 50, 3.5f, 28, col(0xFFA8502E), 16f);
            addOrientedBox(b, villa.wx(18f, 0), vy + 26f, villa.wz(18f, 0),
                    villa.tx, villa.tz, 7, 22, 7, col(0xFFE3C9A0), 14f);
            addOrientedBox(b, villa.wx(18f, 0), vy + 38f, villa.wz(18f, 0),
                    villa.tx, villa.tz, 9, 2.5f, 9, col(0xFFA8502E), 16f);
        }
        // Laguna Seca bridge over the Corkscrew approach: supports
        // behind the fence, deck over the track.
        java.util.List<SceneryPlacement.Item> bridge =
                SceneryPlacement.bridgeSupports(t);
        if (bridge.size() == 2) {
            SceneryPlacement.Item b0 = bridge.get(0), b1 = bridge.get(1);
            float by0 = TerrainProfile.heightAt(t, b0.cx, b0.cz);
            float by1 = TerrainProfile.heightAt(t, b1.cx, b1.cz);
            float deckY = Math.max(by0, by1) + 7.4f;
            addOrientedBox(b, b0.cx, by0 + 3.7f, b0.cz, b0.tx, b0.tz,
                    1.2f, 7.4f, 1.2f, col(0xFF6E6250), 4f);
            addOrientedBox(b, b1.cx, by1 + 3.7f, b1.cz, b1.tx, b1.tz,
                    1.2f, 7.4f, 1.2f, col(0xFF6E6250), 4f);
            float bspan = (float) Math.hypot(b1.cx - b0.cx, b1.cz - b0.cz);
            addOrientedBox(b, (b0.cx + b1.cx) / 2, deckY,
                    (b0.cz + b1.cz) / 2, b1.cx - b0.cx, b1.cz - b0.cz,
                    bspan, 1.6f, 3.2f, col(0xFF8A7A5E), 4f);
        }
    }

    /** Baked soft contact shadow: gradient ellipse on the ground. */
    private void addContactShadow(Builder b, float cx, float cy, float cz,
                                  float rx, float rz, float alpha) {
        float[] c = col(0xFF0A0C10);
        float[] radii = {0f, 0.55f, 0.82f, 1f};
        float[] alphas = {1f, 0.72f, 0.34f, 0f};
        int seg = 18;
        for (int ring = 0; ring + 1 < radii.length; ring++) {
            for (int i = 0; i < seg; i++) {
                double a0 = i / (double) seg * Math.PI * 2;
                double a1 = (i + 1) / (double) seg * Math.PI * 2;
                float[][] pts = {
                        {cx + (float) Math.cos(a0) * rx * radii[ring], cy,
                                cz + (float) Math.sin(a0) * rz * radii[ring]},
                        {cx + (float) Math.cos(a0) * rx * radii[ring + 1], cy,
                                cz + (float) Math.sin(a0) * rz * radii[ring + 1]},
                        {cx + (float) Math.cos(a1) * rx * radii[ring + 1], cy,
                                cz + (float) Math.sin(a1) * rz * radii[ring + 1]},
                        {cx + (float) Math.cos(a1) * rx * radii[ring], cy,
                                cz + (float) Math.sin(a1) * rz * radii[ring]}};
                float[] al = {alphas[ring], alphas[ring + 1],
                        alphas[ring + 1], alphas[ring]};
                for (int k = 0; k < 4; k++)
                    b.vert(pts[k][0], pts[k][1], pts[k][2], 0, 1, 0,
                            c[0], c[1], c[2], alpha * al[k], radii[ring], 0);
                b.tri(0, 2, 1); b.tri(0, 3, 2);
                b.base += 4;
            }
        }
    }

    /** Tyre marbles/clag scattered off the racing line, denser at corner
     *  exits. Merged tiny pellets, subtle and cheap. */
    private void buildMarbles(Builder b, TrackData t, Random rng) {
        float[] p = new float[4];
        float[] rubber = col(0xFF17181A);
        float[] rubberLight = col(0xFF2A2C2E);
        int count = 1100;
        for (int i = 0; i < count; i++) {
            float s = rng.nextFloat() * t.length;
            t.sample(s, smp);
            float curv = Math.abs(smp[5]);
            // Bias toward corners/exits; keep the racing line clean.
            if (curv < 0.004f && rng.nextFloat() < 0.72f) continue;
            int side = rng.nextBoolean() ? 1 : -1;
            float lat = side * (t.width * (0.30f + rng.nextFloat() * 0.24f));
            ribbonPoint(t, s, lat, 0.055f, p);
            float size = 0.035f + rng.nextFloat() * 0.075f;
            addBox(b, p[0], p[1] + size * 0.35f, p[2],
                    size, size * 0.7f, size * (0.7f + rng.nextFloat() * 0.8f),
                    rng.nextBoolean() ? rubber : rubberLight, 7f);
        }
    }

    /** Static skid decals: dark tyre arcs through braking zones and
     *  corner exits (high-curvature sections), subtle alpha. */
    private void buildSkidDecals(Builder b, TrackData t) {
        float[] p = new float[4];
        float[] c = col(0xFF0D0E10);
        int n = t.count();
        for (int i = 0; i < n; i += 2) {
            if (Math.abs(t.curvature[i]) < 0.0055f) continue;
            float s0 = t.cum[i];
            float s1 = i + 2 < n ? t.cum[i + 2] : t.length;
            int inside = t.curvature[i] > 0 ? 1 : -1;
            for (int line = 0; line < 2; line++) {
                float latC = inside * (0.9f + line * 1.7f);
                float half = 0.11f;
                ribbonPoint(t, s0, latC - half, 0.058f, p);
                b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 0.20f, 0, 0);
                ribbonPoint(t, s0, latC + half, 0.058f, p);
                b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 0.20f, 1, 0);
                ribbonPoint(t, s1, latC + half, 0.058f, p);
                b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 0.20f, 1, 1);
                ribbonPoint(t, s1, latC - half, 0.058f, p);
                b.vert(p[0], p[1], p[2], 0, 1, 0, c[0], c[1], c[2], 0.20f, 0, 1);
                b.tri(0, 1, 2); b.tri(0, 2, 3);
                b.base += 4;
            }
        }
    }

    private void buildSigns(TrackData t) {
        // Sponsor hoardings, corner/distance/marshal boards: every
        // board footprint is clearance-checked and behind the fence
        // (v1.9.21; boards used to sit inside the fence line and
        // could cross other circuit sections). Gantry banner and
        // pit fascia ride on the gantry deck / pit building face.
        int offset = (t.theme * 7) % Sponsors.BOARDS.length;
        for (SceneryPlacement.Item it : SceneryPlacement.signs(t)) {
            int tex;
            float[] region;
            float cy = TerrainProfile.heightAt(t, it.cx, it.cz) + 0.35f;
            float h = it.aux2;
            switch (it.kind) {
                case SceneryPlacement.SIGN_SPONSOR: {
                    int boardIdx = (it.index + offset) % Sponsors.BOARDS.length;
                    region = signageTex != 0
                            ? SignageAtlas.region("board" + boardIdx) : null;
                    tex = region != null ? signageTex
                            : makeBoardTexture(Sponsors.BOARDS[boardIdx]);
                    break;
                }
                case SceneryPlacement.SIGN_CORNER: {
                    String name = t.cornerNames[it.index].toUpperCase();
                    region = signageTex != 0
                            ? SignageAtlas.region("corner:" + name) : null;
                    tex = region != null ? signageTex
                            : makeTextTexture(name, 0xFF14181F, 0xFFFFFFFF);
                    cy += 0.0f;
                    break;
                }
                case SceneryPlacement.SIGN_DISTANCE: {
                    int dist = (int) it.aux2;
                    region = signageTex != 0
                            ? SignageAtlas.region("distance" + dist) : null;
                    tex = region != null ? signageTex : makeTextTexture(
                            String.valueOf(dist), 0xFFF5F5F5, 0xFF111111);
                    h = 1.0f;
                    break;
                }
                default: { // SIGN_MARSHAL
                    String[] labels = {"MARSHAL", "MEDICAL", "PIT LANE", "PADDOCK"};
                    String label = labels[it.index % labels.length];
                    region = signageTex != 0
                            ? SignageAtlas.region("marshal:" + label) : null;
                    tex = region != null ? signageTex
                            : makeTextTexture(label, 0xFFFF6A00, 0xFFFFFFFF);
                    break;
                }
            }
            addSignQuad(it.cx, cy, it.cz, it.tx, it.tz, it.aux1, h,
                    it.side, tex, region);
        }
        // Start gantry banner across the track (on the deck).
        {
            java.util.List<SceneryPlacement.Item> gantry =
                    SceneryPlacement.gantrySupports(t);
            float[] p = new float[4];
            ribbonPoint(t, 2f, 0, 0, p);
            t.sample(2f, smp);
            Sponsors.Board banner = Sponsors.BOARDS[(offset + 22) % Sponsors.BOARDS.length];
            float[] region = signageTex != 0
                    ? SignageAtlas.region("gantry") : null;
            int tex = region != null ? signageTex : makeBoardTexture(banner);
            float bannerY = p[1] + 6.4f;
            if (gantry.size() == 2) {
                float gy = Math.max(
                        TerrainProfile.heightAt(t, gantry.get(0).cx, gantry.get(0).cz),
                        TerrainProfile.heightAt(t, gantry.get(1).cx, gantry.get(1).cz));
                bannerY = gy + 6.6f;
            }
            addSignQuad(p[0], bannerY, p[2], -smp[4], smp[3],
                    t.width + 7f, 1.7f, 1, tex, region);
        }
        // Pit-building fascia signage on the building's track face
        // (the building footprint is behind the fence, so is this).
        {
            SceneryPlacement.Item pit = null;
            for (SceneryPlacement.Item it : SceneryPlacement.pits(t))
                if (it.kind == SceneryPlacement.PIT_BUILDING) pit = it;
            if (pit != null) {
                Sponsors.Board fascia = new Sponsors.Board(
                        t.name.toUpperCase(), "GRAND PRIX CIRCUIT",
                        0xFF14181F, 0xFFFFFFFF, 0xFFC8102E, 1);
                float[] region = signageTex != 0
                        ? SignageAtlas.region("pit:" + t.name.toUpperCase()) : null;
                int tex = region != null ? signageTex : makeBoardTexture(fascia);
                float cy = TerrainProfile.heightAt(t, pit.cx, pit.cz) + 8.2f;
                addSignQuad(pit.wx(0, -pit.side * 9.6f), cy,
                        pit.wz(0, -pit.side * 9.6f), pit.tx, pit.tz,
                        120f, 2.6f, pit.side, tex, region);
            }
        }
    }

    private void addSignQuad(float cx, float cy, float cz, float tx, float tz,
                             float w, float h, int side, int tex) {
        addSignQuad(cx, cy, cz, tx, tz, w, h, side, tex, null);
    }

    private void addSignQuad(float cx, float cy, float cz, float tx, float tz,
                             float w, float h, int side, int tex, float[] region) {
        Builder b = new Builder();
        float x0 = cx - tx * w / 2, z0 = cz - tz * w / 2;
        float x1 = cx + tx * w / 2, z1 = cz + tz * w / 2;
        if (side > 0) {
            b.vert(x1, cy, z1, 0, 0, 1, 1, 1, 1, 1, 0, 0);
            b.vert(x0, cy, z0, 0, 0, 1, 1, 1, 1, 1, 1, 0);
            b.vert(x0, cy + h, z0, 0, 0, 1, 1, 1, 1, 1, 1, 1);
            b.vert(x1, cy + h, z1, 0, 0, 1, 1, 1, 1, 1, 0, 1);
        } else {
            b.vert(x0, cy, z0, 0, 0, 1, 1, 1, 1, 1, 0, 0);
            b.vert(x1, cy, z1, 0, 0, 1, 1, 1, 1, 1, 1, 0);
            b.vert(x1, cy + h, z1, 0, 0, 1, 1, 1, 1, 1, 1, 1);
            b.vert(x0, cy + h, z0, 0, 0, 1, 1, 1, 1, 1, 0, 1);
        }
        b.tri(0, 1, 2); b.tri(0, 2, 3);
        b.tri(0, 2, 1); b.tri(0, 3, 2);
        b.base += 4;
        signMeshes.add(upload(b.build()));
        signTextures.add(tex);
        signRegions.add(region);
    }

    /** Sponsor board texture with per-brand layout style. */
    private int makeBoardTexture(Sponsors.Board board) {
      try {
        Bitmap bmp = Bitmap.createBitmap(1024, 160, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        c.drawColor(board.bg);
        if (board.style == 1) { // accent stripe top+bottom
            paint.setColor(board.accent);
            c.drawRect(0, 0, 1024, 18, paint);
            c.drawRect(0, 142, 1024, 160, paint);
        } else if (board.style == 2) { // border frame
            paint.setColor(board.accent);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(12f);
            c.drawRect(10, 10, 1014, 150, paint);
            paint.setStyle(Paint.Style.FILL);
        } else if (board.style == 3) { // split diagonal panel
            paint.setColor(board.accent);
            android.graphics.Path path = new android.graphics.Path();
            path.moveTo(760, 0); path.lineTo(1024, 0);
            path.lineTo(1024, 160); path.lineTo(880, 160); path.close();
            c.drawPath(path, paint);
        }
        paint.setColor(board.fg);
        paint.setTypeface(android.graphics.Typeface.create(
                android.graphics.Typeface.SANS_SERIF,
                android.graphics.Typeface.BOLD_ITALIC));
        paint.setTextAlign(Paint.Align.CENTER);
        float size = 84f;
        paint.setTextSize(size);
        float maxW = board.style == 3 ? 720f : 940f;
        while (paint.measureText(board.text) > maxW && size > 24) {
            size -= 4; paint.setTextSize(size);
        }
        float cx = board.style == 3 ? 400f : 512f;
        Paint.FontMetrics fm = paint.getFontMetrics();
        c.drawText(board.text, cx, 74 - (fm.ascent + fm.descent) / 2, paint);
        if (board.sub != null && board.sub.length() > 0) {
            paint.setTextSize(34f);
            paint.setColor(board.style == 3 ? board.fg : board.accent);
            c.drawText(board.sub, cx, 138, paint);
        }
        return uploadBitmapTexture(bmp);
      } catch (Throwable t) {
        diag("Sign texture failed: " + t);
        return 0;
      }
    }

    private int uploadBitmapTexture(Bitmap bmp) {
        int[] tex = new int[1];
        GLES30.glGenTextures(1, tex, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0);
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        bmp.recycle();
        return tex[0];
    }

    private int makeTextTexture(String text, int bg, int fg) {
      try {
        Bitmap bmp = Bitmap.createBitmap(512, 96, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(bg);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(fg);
        paint.setTypeface(android.graphics.Typeface.create(
                android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD_ITALIC));
        paint.setTextAlign(Paint.Align.CENTER);
        float size = 58f;
        paint.setTextSize(size);
        while (paint.measureText(text) > 480 && size > 18) { size -= 4; paint.setTextSize(size); }
        Paint.FontMetrics fm = paint.getFontMetrics();
        c.drawText(text, 256, 48 - (fm.ascent + fm.descent) / 2, paint);
        int[] tex = new int[1];
        GLES30.glGenTextures(1, tex, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0);
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        bmp.recycle();
        return tex[0];
      } catch (Throwable t) {
        diag("Text texture failed: " + t);
        return 0;
      }
    }

    // -------------------------------------------------------- geometry helpers
    private void addQuad(Builder b, float x0, float y0, float z0, float x1, float y1, float z1,
                         float x2, float y2, float z2, float x3, float y3, float z3,
                         float nx, float ny, float nz, float[] c, float a, float mat) {
        b.vert(x0, y0, z0, nx, ny, nz, c[0], c[1], c[2], a, 0, mat);
        b.vert(x1, y1, z1, nx, ny, nz, c[0], c[1], c[2], a, 40, mat);
        b.vert(x2, y2, z2, nx, ny, nz, c[0], c[1], c[2], a, 40, mat);
        b.vert(x3, y3, z3, nx, ny, nz, c[0], c[1], c[2], a, 0, mat);
        b.tri(0, 1, 2); b.tri(0, 2, 3);
        b.base += 4;
    }

    private void addBox(Builder b, float cx, float cy, float cz, float sx, float sy, float sz,
                        float[] c, float mat) {
        float x0 = cx - sx / 2, x1 = cx + sx / 2;
        float y0 = cy - sy / 2, y1 = cy + sy / 2;
        float z0 = cz - sz / 2, z1 = cz + sz / 2;
        // top
        quadFace(b, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, c, mat);
        // bottom
        quadFace(b, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, c, mat);
        // +z
        quadFace(b, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, c, mat);
        // -z
        quadFace(b, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, c, mat);
        // +x
        quadFace(b, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, c, mat);
        // -x
        quadFace(b, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, c, mat);
    }

    /** Box whose length axis follows a track tangent (pit buildings etc). */
    private void addOrientedBox(Builder b, float cx, float cy, float cz,
                                float tx, float tz, float len, float sy, float depth,
                                float[] c, float mat) {
        float l = (float) Math.hypot(tx, tz); if (l < 1e-6f) { tx = 1; tz = 0; l = 1; }
        tx /= l; tz /= l; float rx = -tz, rz = tx;
        float hl = len / 2, hd = depth / 2, y0 = cy - sy / 2, y1 = cy + sy / 2;
        float[][] corner = new float[4][2];
        corner[0] = new float[]{cx - tx * hl - rx * hd, cz - tz * hl - rz * hd};
        corner[1] = new float[]{cx + tx * hl - rx * hd, cz + tz * hl - rz * hd};
        corner[2] = new float[]{cx + tx * hl + rx * hd, cz + tz * hl + rz * hd};
        corner[3] = new float[]{cx - tx * hl + rx * hd, cz - tz * hl + rz * hd};
        quadFace(b, corner[0][0], y1, corner[0][1], corner[1][0], y1, corner[1][1],
                corner[2][0], y1, corner[2][1], corner[3][0], y1, corner[3][1], 0, 1, 0, c, mat);
        quadFace(b, corner[3][0], y0, corner[3][1], corner[2][0], y0, corner[2][1],
                corner[1][0], y0, corner[1][1], corner[0][0], y0, corner[0][1], 0, -1, 0, c, mat);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            float nx = corner[j][1] - corner[i][1], nz = -(corner[j][0] - corner[i][0]);
            float nl = (float) Math.hypot(nx, nz); if (nl > 0) { nx /= nl; nz /= nl; }
            quadFace(b, corner[i][0], y0, corner[i][1], corner[j][0], y0, corner[j][1],
                    corner[j][0], y1, corner[j][1], corner[i][0], y1, corner[i][1],
                    nx, 0, nz, c, mat);
        }
    }

    private void quadFace(Builder b, float x0, float y0, float z0, float x1, float y1, float z1,
                          float x2, float y2, float z2, float x3, float y3, float z3,
                          float nx, float ny, float nz, float[] c, float mat) {
        b.vert(x0, y0, z0, nx, ny, nz, c[0], c[1], c[2], 1, 0, mat);
        b.vert(x1, y1, z1, nx, ny, nz, c[0], c[1], c[2], 1, 1, mat);
        b.vert(x2, y2, z2, nx, ny, nz, c[0], c[1], c[2], 1, 1, mat);
        b.vert(x3, y3, z3, nx, ny, nz, c[0], c[1], c[2], 1, 0, mat);
        b.tri(0, 1, 2); b.tri(0, 2, 3);
        b.base += 4;
    }

    private void addCone(Builder b, float cx, float baseY, float cz, float radius, float h,
                         int seg, float[] c, float mat) {
        for (int i = 0; i < seg; i++) {
            double a0 = i / (double) seg * Math.PI * 2;
            double a1 = (i + 1) / (double) seg * Math.PI * 2;
            float x0 = cx + (float) Math.cos(a0) * radius, z0 = cz + (float) Math.sin(a0) * radius;
            float x1 = cx + (float) Math.cos(a1) * radius, z1 = cz + (float) Math.sin(a1) * radius;
            float nx = (float) Math.cos((a0 + a1) / 2), nz = (float) Math.sin((a0 + a1) / 2);
            b.vert(x0, baseY, z0, nx, 0.4f, nz, c[0], c[1], c[2], 1, 0, mat);
            b.vert(x1, baseY, z1, nx, 0.4f, nz, c[0], c[1], c[2], 1, 1, mat);
            b.vert(cx, baseY + h, cz, nx, 0.4f, nz, c[0] * 1.08f, c[1] * 1.08f, c[2] * 1.08f, 1, 0.5f, mat);
            b.tri(0, 1, 2);
            b.base += 3;
        }
    }

    private MeshData sphere(float r, int lon, int lat, float cr, float cg, float cb) {
        Builder b = new Builder();
        for (int i = 0; i < lat; i++) {
            double th0 = i / (double) lat * Math.PI, th1 = (i + 1) / (double) lat * Math.PI;
            for (int j = 0; j < lon; j++) {
                double ph0 = j / (double) lon * Math.PI * 2, ph1 = (j + 1) / (double) lon * Math.PI * 2;
                float[][] pts = new float[4][3];
                double[][] ang = {{th0, ph0}, {th0, ph1}, {th1, ph1}, {th1, ph0}};
                for (int k = 0; k < 4; k++) {
                    pts[k][0] = (float) (r * Math.sin(ang[k][0]) * Math.cos(ang[k][1]));
                    pts[k][1] = (float) (r * Math.cos(ang[k][0]));
                    pts[k][2] = (float) (r * Math.sin(ang[k][0]) * Math.sin(ang[k][1]));
                }
                for (int k = 0; k < 4; k++)
                    b.vert(pts[k][0], pts[k][1], pts[k][2], 0, 1, 0, cr, cg, cb, 1, 0, 0);
                b.tri(0, 1, 2); b.tri(0, 2, 3);
                b.base += 4;
            }
        }
        return b.build();
    }

    private MeshData disc(float r, float alpha) {
        // Soft contact shadow: concentric rings, alpha falling to zero at
        // the edge (no hard blob outline), darkest baked-AO core.
        Builder b = new Builder();
        int seg = 28;
        float[] radii = {0f, 0.38f, 0.62f, 0.82f, 1f};
        float[] alphas = {1f, 0.92f, 0.62f, 0.30f, 0f};
        float[] c = col(0xFF0A0C10);
        for (int ring = 0; ring + 1 < radii.length; ring++) {
            for (int i = 0; i < seg; i++) {
                double a0 = i / (double) seg * Math.PI * 2;
                double a1 = (i + 1) / (double) seg * Math.PI * 2;
                float r0 = radii[ring] * r, r1 = radii[ring + 1] * r;
                b.vert((float) Math.cos(a0) * r0, 0, (float) Math.sin(a0) * r0,
                        0, 1, 0, c[0], c[1], c[2], alpha * alphas[ring], radii[ring], 0);
                b.vert((float) Math.cos(a0) * r1, 0, (float) Math.sin(a0) * r1,
                        0, 1, 0, c[0], c[1], c[2], alpha * alphas[ring + 1], radii[ring + 1], 0);
                b.vert((float) Math.cos(a1) * r1, 0, (float) Math.sin(a1) * r1,
                        0, 1, 0, c[0], c[1], c[2], alpha * alphas[ring + 1], radii[ring + 1], 0);
                b.vert((float) Math.cos(a1) * r0, 0, (float) Math.sin(a1) * r0,
                        0, 1, 0, c[0], c[1], c[2], alpha * alphas[ring], radii[ring], 0);
                b.tri(0, 2, 1); b.tri(0, 3, 2);
                b.base += 4;
            }
        }
        return b.build();
    }

    /**
     * Cockpit reflection surface: fan triangulation of the generation's
     * actual mirror-glass outline (BikeFactory.mirrorGlassOutline), in
     * bike-local coordinates just rider-side of the plain glass. UVs span
     * the outline bounds with the horizontal mirror flip preserved (the
     * texture shader flips V, so V here is 1 at the bottom, 0 at the top,
     * keeping the reflection upright).
     */
    private GlMesh mirrorGlassMesh(int gen, int side) {
        String key = "mirrorGlass" + gen + ":" + side;
        GlMesh m = bikeCache.get(key);
        if (m != null) return m;
        float[][] pts = BikeFactory.mirrorGlassOutline(gen, side);
        float minX = 1e9f, maxX = -1e9f, minY = 1e9f, maxY = -1e9f;
        float cx = 0f, cy = 0f;
        for (float[] pt : pts) {
            minX = Math.min(minX, pt[0]); maxX = Math.max(maxX, pt[0]);
            minY = Math.min(minY, pt[1]); maxY = Math.max(maxY, pt[1]);
            cx += pt[0]; cy += pt[1];
        }
        cx /= pts.length; cy /= pts.length;
        float z = -0.3635f; // inside housing, rider-side of plain glass
        Builder b = new Builder();
        float[] c = col(0xFFFFFFFF);
        // centroid vertex, then outline vertices
        b.vert(cx, cy, z, 0, 0, 1, c[0], c[1], c[2], 1,
                1f - (cx - minX) / Math.max(0.001f, maxX - minX),
                1f - (cy - minY) / Math.max(0.001f, maxY - minY));
        for (float[] pt : pts) {
            b.vert(pt[0], pt[1], z, 0, 0, 1, c[0], c[1], c[2], 1,
                    1f - (pt[0] - minX) / Math.max(0.001f, maxX - minX),
                    1f - (pt[1] - minY) / Math.max(0.001f, maxY - minY));
        }
        for (int i = 0; i < pts.length; i++) {
            int a = 1 + i, nxt = 1 + (i + 1) % pts.length;
            // winding toward the rider (+z); cull is disabled when drawing
            if (side > 0) b.tri(0, a, nxt); else b.tri(0, nxt, a);
        }
        b.base += pts.length + 1;
        m = upload(b.build());
        bikeCache.put(key, m);
        return m;
    }

    private MeshData discColoured(float r, int argb, float alpha, int seg) {
        Builder b = new Builder();
        float[] c = col(argb);
        for (int i = 0; i < seg; i++) {
            double a0 = i / (double) seg * Math.PI * 2, a1 = (i + 1) / (double) seg * Math.PI * 2;
            b.vert(0, 0, 0, 0, 1, 0, c[0], c[1], c[2], alpha, 0, 0);
            b.vert((float) Math.cos(a0) * r, 0, (float) Math.sin(a0) * r, 0, 1, 0, c[0], c[1], c[2], alpha, 1, 0);
            b.vert((float) Math.cos(a1) * r, 0, (float) Math.sin(a1) * r, 0, 1, 0, c[0], c[1], c[2], alpha, 1, 0);
            b.tri(0, 2, 1);
            b.base += 3;
        }
        return b.build();
    }

    private MeshData annulus(float r0, float r1, int argb, int seg) {
        Builder b = new Builder();
        float[] c = col(argb);
        for (int i = 0; i < seg; i++) {
            double a0 = i / (double) seg * Math.PI * 2, a1 = (i + 1) / (double) seg * Math.PI * 2;
            b.vert((float) Math.cos(a0) * r0, 0.005f, (float) Math.sin(a0) * r0, 0, 1, 0, c[0], c[1], c[2], 1, 0, 0);
            b.vert((float) Math.cos(a0) * r1, 0.005f, (float) Math.sin(a0) * r1, 0, 1, 0, c[0], c[1], c[2], 1, 1, 0);
            b.vert((float) Math.cos(a1) * r1, 0.005f, (float) Math.sin(a1) * r1, 0, 1, 0, c[0], c[1], c[2], 1, 1, 0);
            b.vert((float) Math.cos(a1) * r0, 0.005f, (float) Math.sin(a1) * r0, 0, 1, 0, c[0], c[1], c[2], 1, 0, 0);
            b.tri(0, 2, 1); b.tri(0, 3, 2);
            b.base += 4;
        }
        return b.build();
    }

    private MeshData quad(float w, float h) {
        Builder b = new Builder();
        float[] c = col(0xFFFF2A1A);
        b.vert(-w / 2, -h / 2, 0, 0, 0, 1, c[0], c[1], c[2], 1, 0, 0);
        b.vert(w / 2, -h / 2, 0, 0, 0, 1, c[0], c[1], c[2], 1, 1, 0);
        b.vert(w / 2, h / 2, 0, 0, 0, 1, c[0], c[1], c[2], 1, 1, 1);
        b.vert(-w / 2, h / 2, 0, 0, 0, 1, c[0], c[1], c[2], 1, 0, 1);
        b.tri(0, 1, 2); b.tri(0, 2, 3);
        b.base += 4;
        return b.build();
    }

    /** Wide beam: hotspot core + spill, elliptical rings with
     *  inverse-distance style alpha falloff (v1.9.40). Local -z
     *  is forward, lamp at origin, beam angled slightly down. */
    private MeshData coneBeam() {
        Builder b = new Builder();
        float[] c = col(0xFFFFF4D6);
        int seg = 18;
        float[] dist = {0f, 3f, 8f, 16f, 26f, 38f};
        float[] rx = {0.10f, 0.85f, 1.9f, 3.4f, 5.0f, 6.8f};
        float[] ry = {0.07f, 0.42f, 0.85f, 1.35f, 1.85f, 2.4f};
        float[] al = {0.95f, 0.62f, 0.38f, 0.20f, 0.10f, 0.0f};
        for (int ring = 0; ring + 1 < dist.length; ring++) {
            for (int i = 0; i < seg; i++) {
                double a0 = i / (double) seg * Math.PI * 2;
                double a1 = (i + 1) / (double) seg * Math.PI * 2;
                float[][] pt = new float[4][3];
                double[] ang = {a0, a0, a1, a1};
                int[] rr = {ring, ring + 1, ring + 1, ring};
                for (int k = 0; k < 4; k++) {
                    pt[k][0] = (float) Math.cos(ang[k]) * rx[rr[k]];
                    pt[k][1] = (float) Math.sin(ang[k]) * ry[rr[k]]
                            - dist[rr[k]] * 0.028f;
                    pt[k][2] = -dist[rr[k]];
                }
                for (int k = 0; k < 4; k++)
                    b.vert(pt[k][0], pt[k][1], pt[k][2], 0, 0, -1,
                            c[0], c[1], c[2], al[rr[k]], 0, 18f);
                b.tri(0, 1, 2); b.tri(0, 2, 3);
                b.base += 4;
            }
        }
        return b.build();
    }

    /** Elliptical road illumination pool, alpha to zero at edge. */
    private MeshData beamPool() {
        Builder b = new Builder();
        float[] c = col(0xFFFFEFC4);
        int seg = 24;
        float[] radii = {0f, 0.45f, 0.75f, 1f};
        float[] alphas = {0.85f, 0.55f, 0.26f, 0f};
        for (int ring = 0; ring + 1 < radii.length; ring++) {
            for (int i = 0; i < seg; i++) {
                double a0 = i / (double) seg * Math.PI * 2;
                double a1 = (i + 1) / (double) seg * Math.PI * 2;
                double[] ang = {a0, a0, a1, a1};
                int[] rr = {ring, ring + 1, ring + 1, ring};
                for (int k = 0; k < 4; k++)
                    b.vert((float) Math.cos(ang[k]) * radii[rr[k]] * 4.6f,
                            0f,
                            (float) Math.sin(ang[k]) * radii[rr[k]] * 10.5f,
                            0, 1, 0, c[0], c[1], c[2], alphas[rr[k]],
                            radii[rr[k]], 18f);
                b.tri(0, 2, 1); b.tri(0, 3, 2);
                b.base += 4;
            }
        }
        return b.build();
    }


    // ---------------------------------------------------------------- shaders
    // Emergency fallback shaders: deliberately trivial so a driver that
    // rejects the full pipeline still renders the game (flat colour).
    // Emergency main shader declares the full mesh attribute layout
    // (locations 0-3, same as VS_MAIN) with simple lambert shading, so
    // track/bike/rider stay recognisable in flat colour if the full
    // pipeline is rejected. Single fragment output: fallback always
    // renders direct (postDisabled), no MRT attachment exists.
    private static final String VS_EMERG =
            "#version 300 es\n" +
            "layout(location=0) in vec3 aPos;\n" +
            "layout(location=1) in vec3 aNorm;\n" +
            "layout(location=2) in vec4 aCol;\n" +
            "layout(location=3) in vec2 aUv;\n" +
            "uniform mat4 uMvp; uniform mat4 uModel; out vec4 vCol;\n" +
            "void main(){ vec3 n = normalize(mat3(uModel) * aNorm);\n" +
            " float li = 0.55 + 0.45 * max(dot(n, normalize(vec3(-0.45,0.78,0.55))), 0.0);\n" +
            " vCol = vec4(aCol.rgb * li, aCol.a);\n" +
            " gl_Position = uMvp * vec4(aPos,1.0); }\n";
    private static final String FS_EMERG =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "in vec4 vCol; layout(location=0) out vec4 frag;\n" +
            "void main(){ frag = vCol; }\n";
    private static final String VS_EMERG_SKY =
            "#version 300 es\n" +
            "layout(location=0) in vec3 aPos;\n" +
            "uniform mat4 uMvp;\n" +
            "void main(){ vec4 p = uMvp * vec4(aPos,1.0); gl_Position = p.xyww; }\n";
    private static final String FS_EMERG_SKY =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "layout(location=0) out vec4 frag;\n" +
            "void main(){ frag = vec4(0.10,0.16,0.26,1.0); }\n";
    private static final String FS_EMERG_TEX =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "in vec2 vUv; uniform sampler2D uTex; uniform float uAlpha;\n" +
            "layout(location=0) out vec4 frag;\n" +
            "void main(){ vec4 c = texture(uTex, vec2(vUv.x, 1.0-vUv.y));\n" +
            " frag = vec4(c.rgb, c.a*uAlpha); }\n";
    private static final String FS_EMERG_PT =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "uniform vec4 uCol; layout(location=0) out vec4 frag;\n" +
            "void main(){ frag = uCol; }\n";

    private static final String VS_MAIN =
            "#version 300 es\n" +
            "layout(location=0) in vec3 aPos;\n" +
            "layout(location=1) in vec3 aNorm;\n" +
            "layout(location=2) in vec4 aCol;\n" +
            "layout(location=3) in vec2 aUv;\n" +
            "uniform mat4 uMvp; uniform mat4 uModel;\n" +
            "uniform vec4 uRiderPose; uniform vec4 uHeadPose; uniform float uTime;\n" +
            "uniform vec4 uSusp; // fork travel, rear travel, chain phase, front spin\n" +
            "out vec3 vWorld; out vec3 vNorm; out vec4 vCol; out vec2 vUv; out vec3 vLocal;\n" +
            "void main(){\n" +
            " vec3 pos = aPos;\n" +
            " float mat = aUv.y;\n" +
            " if (mat > 11.5 && mat < 12.5) { // crowd bob\n" +
            "   pos.y += sin(uTime * 3.1 + aPos.x * 1.7 + aPos.z * 2.3) * 0.035;\n" +
            " }\n" +
            " if (length(uSusp) > 0.0001) {\n" +
            "   // Suspension: fork lower/fender/discs travel along the rake,\n" +
            "   // swingarm/hugger/chain rotate up as the rear squats.\n" +
            "   float forkT = uSusp.x; float rearT = uSusp.y;\n" +
            "   if (pos.z < -0.48 && pos.y < 0.74) {\n" +
            "     float wgt = smoothstep(-0.48, -0.68, pos.z) * (1.0 - smoothstep(0.55, 0.74, pos.y));\n" +
            "     pos.y += forkT * 0.62 * wgt; pos.z += forkT * 0.24 * wgt;\n" +
            "   }\n" +
            "   if (pos.z > 0.22 && pos.y < 0.55 && abs(pos.x) > 0.05) {\n" +
            "     float wgt = clamp((pos.z - 0.22) / 0.50, 0.0, 1.0);\n" +
            "     pos.y += rearT * 0.72 * wgt;\n" +
            "   }\n" +
            "   // Brake discs rotate with their wheels.\n" +
            "   if (mat > 53.5 && mat < 54.5) {\n" +
            "     float cz = pos.z < 0.0 ? -0.72 : 0.72;\n" +
            "     float ang = pos.z < 0.0 ? -uSusp.w : -uSusp.z / 0.108;\n" +
            "     vec2 rel = vec2(pos.y - 0.31, pos.z - cz);\n" +
            "     float ca = cos(ang), sa = sin(ang);\n" +
            "     pos.y = 0.31 + rel.x * ca - rel.y * sa;\n" +
            "     pos.z = cz + rel.x * sa + rel.y * ca;\n" +
            "   }\n" +
            "   // Chain: sprocket rotates, runs scroll link by link.\n" +
            "   if (mat > 59.5 && mat < 60.5 && pos.x < -0.10) {\n" +
            "     vec2 rel = vec2(pos.y - 0.31, pos.z - 0.72);\n" +
            "     if (length(rel) < 0.13) {\n" +
            "       float ang = -uSusp.z / 0.108; float ca = cos(ang), sa = sin(ang);\n" +
            "       pos.y = 0.31 + rel.x * ca - rel.y * sa;\n" +
            "       pos.z = 0.72 + rel.x * sa + rel.y * ca;\n" +
            "     } else if (pos.z > 0.26 && pos.z < 0.70) {\n" +
            "       float dir = pos.y > 0.42 ? 1.0 : -1.0;\n" +
            "       pos.z += dir * (fract(uSusp.z / 0.026) - 0.5) * 0.020;\n" +
            "     }\n" +
            "   }\n" +
            " }\n" +
            " if (length(uRiderPose) > 0.0001 || length(uHeadPose) > 0.0001) {\n" +
            "   // Rider IK deformation: hang-off grows with height above hips,\n" +
            "   // inside knee out, arms reach to grips, head look/counter-roll.\n" +
            "   float hang = uRiderPose.x;\n" +
            "   float heightT = smoothstep(0.82, 1.28, pos.y);\n" +
            "   pos.x += hang * heightT;\n" +
            "   float roll = uRiderPose.y * heightT;\n" +
            "   float cr = cos(roll), sr = sin(roll);\n" +
            "   vec2 hip = vec2(pos.x, pos.y - 0.90);\n" +
            "   pos.x = hip.x * cr - hip.y * sr;\n" +
            "   pos.y = 0.90 + hip.x * sr + hip.y * cr;\n" +
            "   float kneeT = (1.0 - smoothstep(0.58, 0.72, pos.y)) * smoothstep(0.42, 0.56, pos.y);\n" +
            "   if (abs(pos.x) > 0.16) pos.x += sign(hang) * uRiderPose.z * kneeT * step(0.001, abs(hang));\n" +
            "   float armT = smoothstep(0.16, 0.30, abs(pos.x)) * (1.0 - smoothstep(1.02, 1.28, pos.y)) * (1.0 - smoothstep(-0.25, 0.05, pos.z));\n" +
            "   pos.z -= uRiderPose.w * armT;\n" +
            "   pos.x += hang * 0.35 * armT;\n" +
            "   if (pos.y > 1.24 && uHeadPose.w < 0.5) { // head look toward apex\n" +
            "     vec3 neck = vec3(hang * 0.9, 1.28, -0.12);\n" +
            "     vec3 hp = pos - neck;\n" +
            "     float cy = cos(uHeadPose.x), sy = sin(uHeadPose.x);\n" +
            "     hp = vec3(hp.x * cy + hp.z * sy, hp.y, -hp.x * sy + hp.z * cy);\n" +
            "     float cc = cos(uHeadPose.y), sc = sin(uHeadPose.y);\n" +
            "     hp = vec3(hp.x * cc - hp.y * sc, hp.x * sc + hp.y * cc, hp.z);\n" +
            "     pos = neck + hp;\n" +
            "   }\n" +
            " }\n" +
            " vec4 w = uModel * vec4(pos,1.0); vWorld = w.xyz;\n" +
            " vNorm = normalize(mat3(uModel) * aNorm); vCol = aCol; vUv = aUv; vLocal = aPos;\n" +
            " gl_Position = uMvp * vec4(pos,1.0); }\n";

    private static final String FS_MAIN =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "in vec3 vWorld; in vec3 vNorm; in vec4 vCol; in vec2 vUv; in vec3 vLocal;\n" +
            "uniform vec3 uCamPos; uniform vec3 uSunDir; uniform vec3 uSunCol;\n" +
            "uniform vec3 uAmb; uniform vec3 uFogCol; uniform float uFogDen;\n" +
            "uniform float uWet; uniform float uClear; uniform float uTime; uniform float uAlpha; uniform float uVehicle;\n" +
            "uniform sampler2D uPbrTex; uniform float uPbrOn; uniform float uHaze; uniform float uWetness;\n" +
            "uniform vec4 uPbrRect;\n" +
            "uniform sampler2D uWorldTex; uniform sampler2D uWorldPbr; uniform sampler2D uRiderTex;\n" +
            "uniform float uWorldOn; uniform float uVenue; uniform float uOutfit;\n" +
            "layout(location=0) out vec4 frag;\n" +
            "layout(location=1) out vec4 fragEmissive;\n" +
            "float hash(vec2 p){ return fract(sin(dot(p, vec2(127.1,311.7))) * 43758.5453); }\n" +
            "float noise(vec2 p){ vec2 i=floor(p), f=fract(p); f=f*f*(3.0-2.0*f);\n" +
            " return mix(mix(hash(i),hash(i+vec2(1,0)),f.x), mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x), f.y); }\n" +
            "vec3 atlas(vec2 quad, vec2 coord){\n" +
            " if (uPbrOn < 0.5) return vec3(0.5);\n" +
            " vec2 uv = uPbrRect.xy + (quad + fract(coord) * 0.5) * (uPbrRect.zw - uPbrRect.xy);\n" +
            " return textureLod(uPbrTex, uv, 0.0).rgb; }\n" +
            // Packaged world atlas: 4x4 tiles, row 0 = venue grass.\n" +
            // v1.9.28: NO v-flip here. GLUtils.texImage2D uploads the\n" +
            // bitmap top row at v=0 (signage/sky/rider shaders flip\n" +
            // their own uv to compensate), so atlas row r is at\n" +
            // v in [r/4,(r+1)/4]. The old 1-uv.y flip mapped grass\n" +
            // (row 0) onto the crowd tile (row 3) and gravel/kerb\n" +
            // onto the painted-line splatter - Justin's screenshot of\n" +
            // audience texture covering the Phillip Island runoff.\n" +
            "vec4 worldTile(float col, float row, vec2 coord){\n" +
            " vec2 f = fract(coord); f = 0.02 + f * 0.96;\n" +
            " vec2 uv = (vec2(col, row) + f) * 0.25;\n" +
            " return texture(uWorldTex, uv); }\n" +
            "vec4 worldPbrTile(float col, float row, vec2 coord){\n" +
            " vec2 f = fract(coord); f = 0.02 + f * 0.96;\n" +
            " vec2 uv = (vec2(col, row) + f) * 0.25;\n" +
            " return texture(uWorldPbr, uv); }\n" +
            "vec3 lin(vec3 c){ return pow(max(c, vec3(0.0)), vec3(2.2)); }\n" +
            "float anisoSpec(vec3 N, vec3 H, vec3 T, float rough){\n" +
            " float th = dot(T, H); float nh = max(dot(N, H), 0.0);\n" +
            " float a = max(rough, 0.05);\n" +
            " return pow(nh, mix(180.0, 18.0, a)) * (1.0 - abs(th) * 0.72) * (1.0 - a * 0.55); }\n" +
            "void main(){\n" +
            " vec3 N = normalize(vNorm);\n" +
            " vec3 V = normalize(uCamPos - vWorld);\n" +
            " vec3 L = normalize(uSunDir);\n" +
            " float mat = vUv.y;\n" +
            " vec3 base = pow(max(vCol.rgb, vec3(0.0)), vec3(2.2)); // sRGB albedo -> linear\n" +
            " float rough = 0.72; float metal = 0.0;\n" +
            " float specScale = 1.0; float clearScale = 1.0; float envScale = 1.0;\n" +
            " float aniso = 0.0; vec3 tangent = vec3(0.0, 1.0, 0.0);\n" +
            " vec3 emissive = vec3(0.0); float wetReflect = 0.0;\n" +
            " vec2 wp = vWorld.xz;\n" +
            " vec2 lp = vLocal.zy * 6.0 + vLocal.xx * 3.0;\n" +
            " if (uVehicle > 0.5 && mat > 19.5 && mat < 20.5) { // matte leather suit\n" +
            "   rough = 0.97; specScale = 0.0; clearScale = 0.0; envScale = 0.0;\n" +
            "   base *= 0.90 + noise(lp * 14.0) * 0.20;\n" +
            "   if (uWorldOn > 0.5 && uOutfit > -0.5) {\n" +
            "     vec2 cell = vec2(mod(uOutfit, 4.0), floor(uOutfit / 4.0));\n" +
            "     vec2 rc = vec2(clamp((vLocal.x + 0.36) / 0.72, 0.02, 0.98),\n" +
            "                    clamp((vLocal.y - 0.28) / 1.10, 0.02, 0.98));\n" +
            "     vec2 ruv = (cell + vec2(rc.x, rc.y * 0.625)) * vec2(0.25, 0.5);\n" +
            "     vec4 rt = texture(uRiderTex, vec2(ruv.x, 1.0 - ruv.y));\n" +
            "     base = lin(rt.rgb) * 1.06; rough = max(rt.a, 0.9); }\n" +
            " } else if (uVehicle > 0.5 && mat > 20.5 && mat < 21.5) { // glossy helmet\n" +
            "   rough = 0.16; metal = 0.05; envScale = 1.15;\n" +
            "   if (uWorldOn > 0.5 && uOutfit > -0.5) {\n" +
            "     vec2 cell = vec2(mod(uOutfit, 4.0), floor(uOutfit / 4.0));\n" +
            "     vec2 rc = vec2(clamp((vLocal.x + 0.16) / 0.32, 0.02, 0.98),\n" +
            "                    clamp((vLocal.y - 1.22) / 0.42, 0.02, 0.98));\n" +
            "     vec2 ruv = (cell + vec2(rc.x, 0.625 + rc.y * 0.25)) * vec2(0.25, 0.5);\n" +
            "     vec4 rt = texture(uRiderTex, vec2(ruv.x, 1.0 - ruv.y));\n" +
            "     base = lin(rt.rgb) * 1.05; rough = clamp(rt.a, 0.08, 0.3); }\n" +
            " } else if (uVehicle > 0.5 && mat > 21.5 && mat < 22.5) { // glossy visor\n" +
            "   rough = 0.05; metal = 0.35; envScale = 1.35;\n" +
            " } else if (uVehicle > 0.5 && mat > 29.5 && mat < 33.5) { // emissives: bloom sources only\n" +
            "   rough = 0.22; metal = 0.0;\n" +
            "   float blink = mat > 31.5 && mat < 32.5 ? (0.55 + 0.45 * sin(uTime * 7.0)) : 1.0;\n" +
            "   float strength = mat < 30.5 ? 1.15 : mat < 31.5 ? 1.25 : mat < 32.5 ? 0.9 * blink : 0.55;\n" +
            "   emissive = base * strength;\n" +
            " } else if (uVehicle > 0.5 && mat > 49.5 && mat < 50.5) { // clearcoat metallic paint\n" +
            "   vec3 flakeTex = atlas(vec2(0.0, 0.5), lp * 2.6);\n" +
            "   float flake = smoothstep(0.62, 0.95, flakeTex.r);\n" +
            "   float gap = smoothstep(0.46, 0.5, abs(fract(vLocal.z * 3.1 + vLocal.y * 1.7) - 0.5));\n" +
            "   rough = 0.30 + flakeTex.g * 0.13 + gap * 0.20;\n" +
            "   metal = 0.22; envScale = 1.18;\n" +
            "   base *= 0.94 + flakeTex.b * 0.12;\n" +
            "   base += flake * vec3(0.025, 0.028, 0.035);\n" +
            " } else if (uVehicle > 0.5 && mat > 50.5 && mat < 51.5) { // brushed exhaust\n" +
            "   vec3 brush = atlas(vec2(0.5, 0.5), vec2(vLocal.z * 3.0, atan(vLocal.y - 0.24, vLocal.x) * 1.4));\n" +
            "   rough = 0.34 + brush.r * 0.22; metal = 0.88; aniso = 0.65;\n" +
            "   tangent = vec3(0.0, 0.25, 1.0);\n" +
            "   base *= 0.88 + brush.g * 0.24;\n" +
            " } else if (uVehicle > 0.5 && mat > 51.5 && mat < 52.5) { // heat-tinted headers/collector\n" +
            "   float heatT = clamp(0.72 - vLocal.y * 0.55 + noise(lp * 2.0) * 0.22, 0.0, 1.0);\n" +
            "   vec3 tint = atlas(vec2(0.0, 0.0), vec2(heatT, vLocal.z * 2.0));\n" +
            "   vec3 brush = atlas(vec2(0.5, 0.5), lp * 3.0);\n" +
            "   base = mix(base, pow(max(tint, vec3(0.0)), vec3(2.2)) * 1.05, 0.72) * (0.86 + brush.r * 0.26);\n" +
            "   rough = 0.38 + brush.g * 0.20; metal = 0.86; aniso = 0.55;\n" +
            "   tangent = vec3(0.0, 1.0, 0.35);\n" +
            " } else if (uVehicle > 0.5 && mat > 52.5 && mat < 53.5) { // anisotropic fork stanchion\n" +
            "   vec3 brush = atlas(vec2(0.5, 0.5), vec2(vLocal.y * 7.0, vLocal.x * 9.0));\n" +
            "   rough = 0.16 + brush.r * 0.12; metal = 0.92; aniso = 0.92;\n" +
            "   tangent = normalize(vec3(0.0, 1.0, 0.38));\n" +
            "   base *= 0.94 + brush.g * 0.12;\n" +
            " } else if (uVehicle > 0.5 && mat > 53.5 && mat < 54.5) { // anisotropic brake disc\n" +
            "   vec3 brush = atlas(vec2(0.5, 0.5), vec2(atan(vLocal.y - 0.31, vLocal.z) * 2.2, length(vLocal.yz - vec2(0.31, vLocal.z)) * 8.0));\n" +
            "   rough = 0.28 + brush.r * 0.20; metal = 0.90; aniso = 0.85;\n" +
            "   tangent = normalize(vec3(0.0, -(vLocal.z), vLocal.y - 0.31) + vec3(0.0, 0.001, 0.0));\n" +
            "   base *= 0.88 + brush.g * 0.24;\n" +
            " } else if (uVehicle > 0.5 && mat > 54.5 && mat < 55.5) { // tyre micro-grain\n" +
            "   vec3 grainTex = atlas(vec2(0.5, 0.0), vec2(atan(vLocal.y, vLocal.z) * 4.0, vLocal.x * 10.0));\n" +
            "   rough = 0.92; metal = 0.0; specScale = 0.18; envScale = 0.25;\n" +
            "   base *= 0.78 + grainTex.r * 0.48;\n" +
            "   N = normalize(N + vec3(grainTex.g - 0.5, grainTex.b - 0.5, grainTex.r - 0.5) * 0.16);\n" +
            " } else if (uVehicle > 0.5 && mat > 55.5 && mat < 56.5) { // cast alloy\n" +
            "   rough = 0.52 + noise(lp * 9.0) * 0.22; metal = 0.72;\n" +
            "   base *= 0.88 + noise(lp * 16.0) * 0.24;\n" +
            " } else if (uVehicle > 0.5 && mat > 56.5 && mat < 57.5) { // frame\n" +
            "   rough = 0.42 + noise(lp * 5.0) * 0.16; metal = 0.62;\n" +
            " } else if (uVehicle > 0.5 && mat > 57.5 && mat < 58.5) { // black plastic\n" +
            "   rough = 0.76; base *= 0.90 + noise(lp * 12.0) * 0.18;\n" +
            " } else if (uVehicle > 0.5 && mat > 58.5 && mat < 59.5) { // seat\n" +
            "   rough = 0.94; specScale = 0.05; envScale = 0.1;\n" +
            "   base *= 0.86 + noise(lp * 18.0) * 0.26;\n" +
            " } else if (uVehicle > 0.5 && mat > 60.5 && mat < 62.5) { // clear/smoked lamp lens\n" +
            "   rough = 0.05; metal = 0.08; envScale = 1.45;\n" +
            "   float lf = pow(1.0 - max(dot(N, V), 0.0), 3.0);\n" +
            "   base = mix(base, pow(vec3(0.75, 0.85, 0.92), vec3(2.2)), lf * (mat < 61.5 ? 0.75 : 0.35));\n" +
            "   emissive = base * lf * 0.18;\n" +
            " } else if (uVehicle > 0.5 && mat > 62.5 && mat < 63.5) { // lamp reflector\n" +
            "   rough = 0.12; metal = 0.95; aniso = 0.6; envScale = 1.3;\n" +
            "   tangent = vec3(1.0, 0.0, 0.0);\n" +
            " } else if (uVehicle > 0.5 && mat > 59.5 && mat < 60.5) { // chain/sprockets\n" +
            "   rough = 0.44; metal = 0.82; aniso = 0.4; tangent = vec3(0.0, 0.2, 1.0);\n" +
            "   base *= 0.86 + noise(lp * 20.0) * 0.28;\n" +
            " } else if (uVehicle > 0.5) { // inferred bike materials\n" +
            "   float lum = dot(base, vec3(0.299,0.587,0.114));\n" +
            "   float mx = max(base.r, max(base.g, base.b));\n" +
            "   float mn = min(base.r, min(base.g, base.b));\n" +
            "   float sat = mx - mn;\n" +
            "   float grain = noise(lp * 8.0);\n" +
            "   if (lum < 0.006) { rough = 0.94; base *= 0.82 + grain*0.36; }\n" +
            "   else if (lum < 0.018 && sat < 0.012) { rough = 0.78; base *= 0.88 + grain*0.24; }\n" +
            "   else if (sat < 0.025 && lum > 0.035) { rough = 0.32; metal = 0.82; aniso = 0.45; base *= 0.92 + grain*0.16; }\n" +
            "   else { rough = 0.34; metal = 0.14; base *= 0.96 + grain*0.08; }\n" +
            " } else if (mat > 17.5 && mat < 18.5) { // racing-line overlay: flat emissive, alpha in vCol.a\n" +
            "   rough = 0.9; specScale = 0.0; envScale = 0.0; clearScale = 0.0;\n" +
            "   emissive = base * 0.85;\n" +
            " } else if (mat > 0.5 && mat < 1.5) { // procedural asphalt\n" +
            "   float aggregate = hash(floor(wp * 34.0));\n" +
            "   float patchAmt = noise(wp * 0.16);\n" +
            "   float fine = noise(wp * 7.0) * 0.55 + noise(wp * 26.0) * 0.45;\n" +
            "   float seam = 1.0 - smoothstep(0.0, 0.035, min(abs(fract(wp.x / 13.0) - 0.5), abs(fract(wp.y / 17.0) - 0.5)) * 0.12);\n" +
            "   float lineAmt = exp(-pow((vUv.x - 0.5) * 3.4, 2.0));\n" +
            "   float rubber = lineAmt * (0.55 + 0.45 * noise(wp * vec2(0.22, 0.05)));\n" +
            "   float dampPatch = smoothstep(0.52, 0.78, noise(wp * 0.11 + 7.0));\n" +
            "   float damp = clamp(uWetness * (0.35 + 0.85 * dampPatch), 0.0, 1.0);\n" +
            "   base *= 0.72 + fine * 0.52 + aggregate * 0.16;\n" +
            "   if (uWorldOn > 0.5) {\n" +
            "     vec3 at = lin(worldTile(0.0, 1.0, wp * 0.075).rgb);\n" +
            "     vec3 ad = lin(worldTile(0.0, 1.0, wp * 0.45).rgb);\n" +
            "     base = mix(at, ad, 0.38) * 1.30;\n" +
            "     vec4 ap = worldPbrTile(0.0, 1.0, wp * 0.45);\n" +
            "     N = normalize(N + vec3(ap.r - 0.5, 0.0, ap.g - 0.5) * 0.55); }\n" +
            "   base *= 0.90 + patchAmt * 0.20;\n" +
            "   base *= 1.0 - seam * 0.28;\n" +
            "   base *= 1.0 - rubber * 0.30;\n" +
            "   float puddle = smoothstep(0.62, 0.80, noise(wp * 0.14 + 3.0)) * uWet;\n" +
            "   rough = mix(0.90, 0.34, damp);\n" +
            "   rough = mix(rough, 0.06, puddle);\n" +
            "   base *= mix(1.0, 0.58, damp);\n" +
            "   base = mix(base, pow(vec3(0.10,0.13,0.17), vec3(2.2)), puddle * 0.55);\n" +
            "   wetReflect = clamp(damp * 0.55 + puddle * 0.85, 0.0, 1.0);\n" +
            "   float e = 0.22;\n" +
            "   float hx = noise((wp + vec2(e,0.0)) * 9.0) - noise((wp - vec2(e,0.0)) * 9.0);\n" +
            "   float hz = noise((wp + vec2(0.0,e)) * 9.0) - noise((wp - vec2(0.0,e)) * 9.0);\n" +
            "   N = normalize(N + vec3(hx, 0.0, hz) * mix(0.34, 0.08, damp));\n" +
            " } else if (mat > 1.5 && mat < 2.5) { // grass: blade noise,\n" +
            "   // mowing stripes, dry patches, multi-scale variation so\n" +
            "   // tiling never reads; venue tint comes from vertex colour.\n" +
            "   float patchNoise = noise(wp*0.045 + 3.7);\n" +
            "   float dry = smoothstep(0.58, 0.82, noise(wp*0.07 + 11.0));\n" +
            "   float stripe = 0.5 + 0.5 * sin((wp.x * 0.82 + wp.y * 0.57) * 0.55);\n" +
            "   float blade = hash(floor(wp * 46.0));\n" +
            "   float blade2 = noise(wp * 22.0);\n" +
            "   float clump = noise(wp*1.8)*0.55 + noise(wp*6.5)*0.45;\n" +
            "   vec3 fol = atlas(vec2(0.5, 0.0), wp * 0.35);\n" +
            "   vec3 straw = pow(vec3(0.62, 0.55, 0.30), vec3(2.2));\n" +
            "   if (uWorldOn > 0.5) {\n" +
            "     vec3 gt = lin(worldTile(uVenue, 0.0, wp * 0.055).rgb);\n" +
            "     vec3 gd = lin(worldTile(uVenue, 0.0, wp * 0.33).rgb);\n" +
            "     base = mix(gt, gd, 0.42) * 1.22;\n" +
            "     vec4 gp = worldPbrTile(uVenue, 0.0, wp * 0.33);\n" +
            "     N = normalize(N + vec3(gp.r - 0.5, 0.0, gp.g - 0.5) * 0.5); }\n" +
            "   base = mix(base, straw, dry * 0.55);\n" +
            "   base *= 0.62 + clump*0.62 + patchNoise*0.22 + fol.r * 0.14;\n" +
            "   base *= 0.94 + stripe * 0.12; // mowing stripes\n" +
            "   base *= 0.86 + blade * 0.26 + blade2 * 0.12;\n" +
            "   base.g *= 1.0 + (blade - 0.5) * 0.14;\n" +
            "   rough = mix(0.92, 1.0, dry) - blade2 * 0.06;\n" +
            "   float ge = 0.14;\n" +
            "   float ghx = noise((wp + vec2(ge,0.0)) * 14.0) - noise((wp - vec2(ge,0.0)) * 14.0);\n" +
            "   float ghz = noise((wp + vec2(0.0,ge)) * 14.0) - noise((wp - vec2(0.0,ge)) * 14.0);\n" +
            "   N = normalize(N + vec3(ghx, 0.0, ghz) * 0.30);\n" +
            " } else if (mat > 2.5 && mat < 3.5) { // gravel\n" +
            "   base *= 0.7 + noise(wp*16.0)*0.65; rough = 1.0;\n" +
            "   if (uWorldOn > 0.5) base = lin(worldTile(2.0, 1.0, wp * 0.14).rgb) * 1.12;\n" +
            " } else if (mat > 3.5 && mat < 4.5) { // weathered kerbing\n" +
            "   float chip = smoothstep(0.72, 0.86, noise(wp * 5.5));\n" +
            "   float scuff = smoothstep(0.58, 0.85, noise(vec2(wp.x * 0.7, wp.y * 3.2)));\n" +
            "   float dirt = 1.0 - smoothstep(0.0, 0.18, min(vUv.x, 1.0 - vUv.x));\n" +
            "   base = mix(base, pow(vec3(0.42,0.40,0.38), vec3(2.2)), chip * 0.72);\n" +
            "   base *= 0.88 + noise(wp * 11.0) * 0.20;\n" +
            "   base *= 1.0 - scuff * 0.34;\n" +
            "   base = mix(base, pow(vec3(0.36,0.30,0.22), vec3(2.2)), dirt * 0.48);\n" +
            "   rough = mix(0.62, 0.30, uWetness) + chip * 0.24;\n" +
            "   if (uWorldOn > 0.5) base *= worldTile(1.0, 1.0, vec2((wp.x - wp.y) * 0.30, vUv.x)).r * 1.55;\n" +
            "   wetReflect = uWetness * 0.28;\n" +
            "   N = normalize(N + vec3(noise(wp*13.0)-0.5, 0.0, noise(wp*17.0)-0.5) * 0.22);\n" +
            " } else if (mat > 12.5 && mat < 13.5) { // concrete wall/seat\n" +
            "   rough = 0.85; base *= 0.9 + noise(wp * 9.0) * 0.2;\n" +
            "   if (uWorldOn > 0.5) base = lin(worldTile(3.0, 1.0, vec2((wp.x + wp.y) * 0.07, vWorld.y * 0.25)).rgb) * 1.05;\n" +
            " } else if (mat > 13.5 && mat < 14.5) { // building facade\n" +
            "   rough = 0.6;\n" +
            "   if (uWorldOn > 0.5) base = lin(worldTile(1.0, 3.0, vec2((wp.x + wp.y) * 0.030, vWorld.y * 0.055)).rgb) * 1.04;\n" +
            " } else if (mat > 14.5 && mat < 15.5) { // foliage\n" +
            "   rough = 0.95; base *= 0.82 + noise(wp * 7.0) * 0.36;\n" +
            "   if (uWorldOn > 0.5) base = lin(worldTile(3.0, 2.0, vec2(wp.x * 0.30 + vWorld.y * 0.22, wp.y * 0.30)).rgb) * 1.10 * (0.75 + base.g * 2.2);\n" +
            " } else if (mat > 15.5 && mat < 16.5) { // roof\n" +
            "   rough = 0.55; metal = 0.25;\n" +
            "   if (uWorldOn > 0.5) base = lin(worldTile(2.0, 3.0, wp * 0.06).rgb) * 1.05;\n" +
            " } else if (mat > 16.5 && mat < 17.5) { // painted line / rubber\n" +
            "   rough = mix(0.55, 0.25, uWetness); wetReflect = uWetness * 0.3;\n" +
            "   if (uWorldOn > 0.5) base = lin(worldTile(2.0, 2.0, vec2((wp.x - wp.y) * 0.22, vUv.x)).rgb) * 1.12;\n" +
            " } else if (mat > 5.5 && mat < 6.5) { // metal\n" +
            "   rough = 0.36; metal = 0.85; aniso = 0.4;\n" +
            " } else if (mat > 6.5 && mat < 7.5) { // tyre / marbles\n" +
            "   rough = 0.92; base *= 0.85 + noise(wp*30.0)*0.3;\n" +
            "   if (uWorldOn > 0.5) base *= worldTile(1.0, 2.0, vec2((wp.x + wp.y) * 0.35, vWorld.y * 0.8)).r * 2.4;\n" +
            " } else if (mat > 7.5 && mat < 8.5) { // ocean\n" +
            "   float w = noise(wp*0.08 + vec2(uTime*0.05, uTime*0.03));\n" +
            "   float w2 = noise(wp*0.35 - vec2(uTime*0.08, 0.0));\n" +
            "   base *= 0.75 + w*0.5 + w2*0.25;\n" +
            "   N = normalize(N + vec3(w-0.5, 0.0, w2-0.5)*0.35);\n" +
            "   rough = 0.08; wetReflect = 0.35;\n" +
            " } else if (mat > 9.5 && mat < 10.5) { // glass\n" +
            "   rough = 0.06; metal = 0.4; base *= 0.7;\n" +
            " } else if (mat > 10.5 && mat < 11.5) { // galvanised guardrail\n" +
            "   vec3 brush = atlas(vec2(0.5, 0.5), vec2(wp.x * 0.22 + wp.y * 0.22, vWorld.y * 2.4));\n" +
            "   float spangle = noise(wp * 3.4 + vWorld.yy * 2.0);\n" +
            "   float scuff = smoothstep(0.66, 0.9, noise(vec2(wp.x * 0.5, vWorld.y * 5.0)));\n" +
            "   base *= 0.82 + brush.r * 0.30 + spangle * 0.16;\n" +
            "   base *= 1.0 - scuff * 0.30;\n" +
            "   rough = mix(0.38, 0.18, uWetness) + brush.g * 0.16;\n" +
            "   if (uWorldOn > 0.5) { vec4 at2 = worldTile(0.0, 2.0, vec2((wp.x + wp.y) * 0.07, vWorld.y * 0.55));\n" +
            "     base *= at2.r * 1.65; rough = worldPbrTile(0.0, 2.0, vec2((wp.x + wp.y) * 0.07, vWorld.y * 0.55)).a; }\n" +
            "   metal = 0.86; aniso = 0.88; tangent = vec3(1.0, 0.0, 0.0);\n" +
            "   envScale = 1.25;\n" +
            " } else if (mat > 11.5 && mat < 12.5) { // crowd\n" +
            "   rough = 0.9; base *= 0.92 + noise(wp * 8.0) * 0.16;\n" +
            "   if (uWorldOn > 0.5) base = lin(worldTile(0.0, 3.0, vec2((wp.x + wp.y) * 0.055, vWorld.y * 0.16)).rgb) * 1.08;\n" +
            " }\n" +
            " float clearAmt = max(uClear, ((mat > 20.5 && mat < 22.5) || (mat > 49.5 && mat < 50.5)) ? 0.85 : 0.0) * clearScale;\n" +
            " if (clearAmt > 0.01) rough = min(rough, 0.34);\n" +
            " float ndl = max(dot(N, L), 0.0);\n" +
            " float wrap = clamp((dot(N, L) + 0.35) / 1.35, 0.0, 1.0);\n" +
            " vec3 H = normalize(L + V);\n" +
            " float shin = mix(110.0, 7.0, rough);\n" +
            " float spec = pow(max(dot(N,H),0.0), shin) * (1.0-rough) * 0.9 * specScale;\n" +
            " if (aniso > 0.01) spec = mix(spec, anisoSpec(N, H, normalize(tangent), rough) * specScale, aniso);\n" +
            " float clearSpec = pow(max(dot(N,H),0.0), 260.0) * clearAmt * 1.05;\n" +
            " float fres = pow(1.0 - max(dot(N,V),0.0), 5.0);\n" +
            " vec3 skyRef = uAmb * (0.6 + fres * (mat > 7.5 && mat < 8.5 ? 1.6 : 0.55));\n" +
            " float bakedAo = 0.80 + 0.20 * clamp(N.y * 0.5 + 0.5, 0.0, 1.0);\n" +
            " if (uVehicle > 0.5) bakedAo *= 0.78 + 0.22 * smoothstep(0.08, 0.72, vLocal.y);\n" +
            " vec3 diffuse = base * (uAmb + uSunCol * mix(ndl, wrap, 0.28)) * bakedAo;\n" +
            " vec3 f0 = mix(vec3(0.04), base, metal);\n" +
            " vec3 col = diffuse + uSunCol * (spec * f0 * 6.0 + clearSpec * 0.10)\n" +
            "          + skyRef * (f0 * (0.35 + metal * 1.4) + clearAmt * 0.035) * envScale;\n" +
            " if (uVehicle > 0.5) { // subtle warm rim, separates silhouette\n" +
            "   float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * clamp(dot(N, L) * 0.5 + 0.5, 0.0, 1.0);\n" +
            "   col += pow(vec3(1.0, 0.62, 0.34), vec3(2.2)) * rim * (mat > 19.5 && mat < 20.5 ? 0.008 : 0.022) * (0.25 + base);\n" +
            " }\n" +
            " col += emissive;\n" +
            " float dist = length(uCamPos - vWorld);\n" +
            " float heightFog = exp(-max(vWorld.y - uCamPos.y + 18.0, 0.0) * 0.012);\n" +
            " float fogF = 1.0 - exp(-uFogDen * uFogDen * dist * dist * 220.0 * uHaze);\n" +
            " fogF = clamp(fogF * (0.72 + 0.28 * heightFog), 0.0, 0.92);\n" +
            " float sunScatter = pow(max(dot(normalize(vWorld - uCamPos), L), 0.0), 6.0);\n" +
            " vec3 hazeCol = pow(max(uFogCol, vec3(0.0)), vec3(2.2)) + uSunCol * sunScatter * 0.05 * uHaze;\n" +
            " col = mix(col, hazeCol, fogF);\n" +
            " frag = vec4(col, vCol.a * uAlpha);\n" +
            " fragEmissive = vec4(emissive, wetReflect);\n" +
            "}\n";

    private static final String VS_SKY =
            "#version 300 es\n" +
            "layout(location=0) in vec3 aPos;\n" +
            "uniform mat4 uMvp; out vec3 vDir;\n" +
            "void main(){ vDir = aPos; vec4 p = uMvp * vec4(aPos,1.0); gl_Position = p.xyww; }\n";

    private static final String FS_SKY =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "in vec3 vDir; uniform vec3 uSunDir; uniform vec3 uTop; uniform vec3 uHor;\n" +
            "uniform float uTime; uniform float uCloud;\n" +
            "uniform sampler2D uSkyTex; uniform float uSkyOn; uniform float uWeatherIdx;\n" +
            "layout(location=0) out vec4 frag;\n" +
            "layout(location=1) out vec4 fragEmissive;\n" +
            "float hash(vec2 p){ return fract(sin(dot(p, vec2(127.1,311.7))) * 43758.5453); }\n" +
            "float noise(vec2 p){ vec2 i=floor(p), f=fract(p); f=f*f*(3.0-2.0*f);\n" +
            " return mix(mix(hash(i),hash(i+vec2(1,0)),f.x), mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x), f.y); }\n" +
            "float fbm(vec2 p){ return noise(p)*0.55 + noise(p*2.3)*0.28 + noise(p*5.1)*0.17; }\n" +
            "void main(){\n" +
            " vec3 d = normalize(vDir);\n" +
            " float h = clamp(d.y, -0.08, 1.0);\n" +
            // three-stop gradient: warm horizon band, mid sky, deep zenith
            " vec3 mid = mix(uHor, uTop, 0.45);\n" +
            " vec3 col = h < 0.18 ? mix(uHor*1.06, mid, smoothstep(0.0,0.18,h))\n" +
            "                     : mix(mid, uTop*0.82, smoothstep(0.18,0.85,h));\n" +
            " float sunD = max(dot(d, normalize(uSunDir)), 0.0);\n" +
            " if (uSkyOn > 0.01) { // packaged sky panorama quadrant\n" +
            "   float az = atan(d.z, d.x) / 6.28318 + 0.5;\n" +
            "   float el = clamp(d.y * 1.35 + 0.18, 0.0, 1.0);\n" +
            "   vec2 quad = vec2(mod(uWeatherIdx, 2.0), floor(uWeatherIdx / 2.0));\n" +
            "   vec2 suv = (quad + vec2(az, el)) * 0.5;\n" +
            "   vec3 skyTexCol = texture(uSkyTex, vec2(suv.x, 1.0 - suv.y)).rgb;\n" +
            "   float panoMix = uWeatherIdx < 0.5 ? 0.22\n" +
            "       : uWeatherIdx < 1.5 ? 0.50 : 0.65;\n" +
            "   col = mix(col, skyTexCol, uSkyOn * panoMix); }\n" +
            // sun disc + corona + wide warm scatter, dimmed by cloud
            " float sunVis = 1.0 - uCloud*0.82;\n" +
            " if (uWeatherIdx > 2.5) { // night: moon disc + halo\n" +
            "   col += vec3(0.92,0.95,1.0) * smoothstep(0.9990,0.9996,sunD) * 1.8;\n" +
            "   col += vec3(0.45,0.55,0.80) * (pow(sunD,220.0)*0.55 + pow(sunD,18.0)*0.10);\n" +
            "   vec3 sd = d * 160.0; vec3 cell = floor(sd);\n" +
            "   float star = step(0.9975, hash(cell.xy + cell.z * 17.0));\n" +
            "   float tw = 0.65 + 0.35 * sin(uTime * 2.0 + hash(cell.yz) * 40.0);\n" +
            "   col += vec3(0.9,0.93,1.0) * star * tw * smoothstep(0.03,0.25,d.y) * 0.85;\n" +
            " } else { // visible sun disc + corona + warm scatter\n" +
            "   col += vec3(1.0,0.86,0.58) * smoothstep(0.9986,0.9994,sunD) * 3.2 * sunVis;\n" +
            "   col += pow(vec3(1.0,0.74,0.42), vec3(2.2)) * (pow(sunD,140.0)*1.1 + pow(sunD,8.0)*0.34) * sunVis;\n" +
            " }\n" +
            // layered clouds: high wisps + main deck, shaded bases, sun-lit edges
            " if (d.y > 0.008) {\n" +
            "   vec2 cp = d.xz / (d.y + 0.20);\n" +
            "   float deck = fbm(cp*1.35 + vec2(uTime*0.006, uTime*0.0015));\n" +
            "   float detail = fbm(cp*4.6 - vec2(uTime*0.010, 0.0));\n" +
            "   float cover = smoothstep(1.02-uCloud*0.92, 1.14-uCloud*0.42, deck*0.72+detail*0.38);\n" +
            "   float shade = clamp(0.55 + detail*0.75, 0.0, 1.25);\n" +
            "   vec3 cloudLit = uWeatherIdx > 2.5 ? vec3(0.10,0.12,0.18)\n" +
            "       : mix(vec3(1.12,1.08,1.02), vec3(0.62,0.65,0.70), uCloud);\n" +
            "   vec3 cloudBase = uWeatherIdx > 2.5 ? vec3(0.04,0.05,0.09)\n" +
            "       : mix(vec3(0.78,0.82,0.90), vec3(0.34,0.37,0.43), uCloud);\n" +
            "   vec3 cloudCol = mix(cloudBase, cloudLit, shade*0.62 + pow(sunD,3.0)*0.38*sunVis);\n" +
            "   col = mix(col, cloudCol, cover * smoothstep(0.008,0.10,d.y) * 0.94);\n" +
            "   float wisp = smoothstep(0.62,0.92, fbm(cp*vec2(0.7,2.6)+vec2(uTime*0.004,3.7)));\n" +
            "   col = mix(col, mix(vec3(1.0,0.94,0.88), vec3(0.55,0.58,0.64), uCloud),\n" +
            "             wisp * smoothstep(0.10,0.38,d.y) * (1.0-cover) * (0.34+uCloud*0.30));\n" +
            " }\n" +
            // horizon contrast band: slight darkening right at eye level
            // so distant terrain silhouettes read against the sky
            " col *= 1.0 - 0.10 * (1.0 - smoothstep(0.0, 0.045, abs(d.y)));\n" +
            " frag = vec4(pow(max(col, vec3(0.0)), vec3(2.2)), 1.0);\n" +
            " fragEmissive = vec4(0.0);\n" +
            "}\n";

    private static final String VS_TEX =
            "#version 300 es\n" +
            "layout(location=0) in vec3 aPos;\n" +
            "layout(location=3) in vec2 aUv;\n" +
            "uniform mat4 uMvp; uniform vec4 uUvRect; out vec2 vUv;\n" +
            "void main(){ vUv = mix(uUvRect.xy, uUvRect.zw, aUv); gl_Position = uMvp * vec4(aPos,1.0); }\n";

    private static final String FS_TEX =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "in vec2 vUv; uniform sampler2D uTex; uniform float uAlpha; uniform float uEmissive;\n" +
            "layout(location=0) out vec4 frag;\n" +
            "layout(location=1) out vec4 fragEmissive;\n" +
            "void main(){ vec4 c = texture(uTex, vec2(vUv.x, 1.0-vUv.y));\n" +
            " frag = vec4(pow(max(c.rgb, vec3(0.0)), vec3(2.2)), c.a*uAlpha);\n" +
            " float lum = dot(c.rgb, vec3(0.299,0.587,0.114));\n" +
            " fragEmissive = vec4(pow(max(c.rgb, vec3(0.0)), vec3(2.2)) * uEmissive * smoothstep(0.18, 0.75, lum) * c.a, 0.0); }\n";

    private static final String VS_PT =
            "#version 300 es\n" +
            "layout(location=0) in vec3 aPos;\n" +
            "uniform mat4 uMvp; uniform float uSize;\n" +
            "void main(){ vec4 p = uMvp * vec4(aPos,1.0); gl_Position = p;\n" +
            " gl_PointSize = clamp(uSize * 140.0 / max(p.w, 1.0), 1.0, 22.0); }\n";

    private static final String FS_PT =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "uniform vec4 uCol;\n" +
            "layout(location=0) out vec4 frag;\n" +
            "layout(location=1) out vec4 fragEmissive;\n" +
            "void main(){ vec2 d = gl_PointCoord - 0.5; if (dot(d,d) > 0.25) discard;\n" +
            " frag = vec4(pow(max(uCol.rgb, vec3(0.0)), vec3(2.2)), uCol.a); fragEmissive = vec4(0.0); }\n";

    private static final String VS_POST =
            "#version 300 es\n" +
            "layout(location=0) in vec2 aPos; out vec2 vUv;\n" +
            "void main(){ vUv = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }\n";

    private static final String FS_BLUR =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "in vec2 vUv; uniform sampler2D uTex; uniform vec2 uDir; out vec4 frag;\n" +
            "void main(){\n" +
            " vec4 c = texture(uTex, vUv) * 0.227;\n" +
            " c += texture(uTex, vUv + uDir) * 0.194;\n" +
            " c += texture(uTex, vUv - uDir) * 0.194;\n" +
            " c += texture(uTex, vUv + uDir * 2.0) * 0.121;\n" +
            " c += texture(uTex, vUv - uDir * 2.0) * 0.121;\n" +
            " c += texture(uTex, vUv + uDir * 3.0) * 0.054;\n" +
            " c += texture(uTex, vUv - uDir * 3.0) * 0.054;\n" +
            " c += texture(uTex, vUv + uDir * 4.0) * 0.016;\n" +
            " c += texture(uTex, vUv - uDir * 4.0) * 0.016;\n" +
            " frag = vec4(min(c.rgb, vec3(1.25)), 0.0); }\n";

    private static final String FS_COMPOSITE =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "in vec2 vUv;\n" +
            "uniform sampler2D uScene; uniform sampler2D uBloom;\n" +
            "uniform sampler2D uDepth; uniform sampler2D uMask;\n" +
            "uniform float uExposure; uniform float uAo; uniform float uBlur;\n" +
            "uniform float uDof; uniform float uSsr; uniform vec2 uTexel;\n" +
            "uniform vec2 uNearFar; out vec4 frag;\n" +
            "float linearDepth(vec2 uv){\n" +
            " float d = texture(uDepth, uv).r;\n" +
            " float z = d * 2.0 - 1.0;\n" +
            " return 2.0 * uNearFar.x * uNearFar.y /\n" +
            "        (uNearFar.y + uNearFar.x - z * (uNearFar.y - uNearFar.x)); }\n" +
            "vec3 aces(vec3 x){\n" +
            " return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); }\n" +
            "void main(){\n" +
            " float depth = linearDepth(vUv);\n" +
            " vec3 col = texture(uScene, vUv).rgb;\n" +
            " vec2 centred = vUv - 0.5;\n" +
            " float radial = length(centred * vec2(1.25, 1.0));\n" +
            " // Per-object scenery motion blur: far + off-centre only. Player\n" +
            " // bike/rider/cluster/mirrors are near/central and stay sharp;\n" +
            " // HUD is a separate view. Rivals/wheels blur with scenery.\n" +
            " float blurMask = uBlur * smoothstep(14.0, 55.0, depth)\n" +
            "                * smoothstep(0.16, 0.55, radial);\n" +
            " if (blurMask > 0.003) {\n" +
            "   vec2 dir = centred * blurMask * 0.045;\n" +
            "   vec3 blurred = col * 0.34;\n" +
            "   blurred += texture(uScene, vUv + dir).rgb * 0.22;\n" +
            "   blurred += texture(uScene, vUv - dir).rgb * 0.22;\n" +
            "   blurred += texture(uScene, vUv + dir * 2.0).rgb * 0.11;\n" +
            "   blurred += texture(uScene, vUv - dir * 2.0).rgb * 0.11;\n" +
            "   col = blurred;\n" +
            " }\n" +
            " // Depth-of-field: distant grandstands/scenery only.\n" +
            " float dofMask = uDof * smoothstep(85.0, 320.0, depth);\n" +
            " if (dofMask > 0.003) {\n" +
            "   vec2 o = uTexel * (2.0 + dofMask * 5.0);\n" +
            "   vec3 soft = col * 0.36;\n" +
            "   soft += texture(uScene, vUv + vec2(o.x, 0.0)).rgb * 0.16;\n" +
            "   soft += texture(uScene, vUv - vec2(o.x, 0.0)).rgb * 0.16;\n" +
            "   soft += texture(uScene, vUv + vec2(0.0, o.y)).rgb * 0.16;\n" +
            "   soft += texture(uScene, vUv - vec2(0.0, o.y)).rgb * 0.16;\n" +
            "   col = mix(col, soft, clamp(dofMask, 0.0, 1.0));\n" +
            " }\n" +
            " // Wet-road screen-space reflection approximation, masked by the\n" +
            " // road reflectivity written to the emissive target alpha.\n" +
            " float wet = texture(uMask, vUv).a;\n" +
            " if (uSsr > 0.003 && wet > 0.01 && depth < 260.0) {\n" +
            "   vec2 ruv = vec2(vUv.x, clamp(vUv.y + 0.10 + wet * 0.08, 0.0, 1.0));\n" +
            "   vec3 refl = texture(uScene, ruv).rgb * 0.55\n" +
            "             + texture(uScene, ruv + vec2(uTexel.x * 3.0, 0.0)).rgb * 0.225\n" +
            "             + texture(uScene, ruv - vec2(uTexel.x * 3.0, 0.0)).rgb * 0.225;\n" +
            "   col = mix(col, refl, clamp(wet * uSsr * 0.42, 0.0, 0.38));\n" +
            " }\n" +
            " // Depth-based AO (cheap SSAO-lite), near/mid field only so it\n" +
            " // grounds bikes/furniture without double-darkening baked AO.\n" +
            " if (uAo > 0.003 && depth < 90.0) {\n" +
            "   float occ = 0.0;\n" +
            "   vec2 o = uTexel * (3.0 + depth * 0.05);\n" +
            "   occ += clamp((depth - linearDepth(vUv + vec2(o.x, 0.0))) * 0.35, 0.0, 1.0);\n" +
            "   occ += clamp((depth - linearDepth(vUv - vec2(o.x, 0.0))) * 0.35, 0.0, 1.0);\n" +
            "   occ += clamp((depth - linearDepth(vUv + vec2(0.0, o.y))) * 0.35, 0.0, 1.0);\n" +
            "   occ += clamp((depth - linearDepth(vUv - vec2(0.0, o.y))) * 0.35, 0.0, 1.0);\n" +
            "   col *= 1.0 - clamp(occ * 0.25, 0.0, 1.0) * uAo * 0.42;\n" +
            " }\n" +
            " // Capped bloom: emissives only, hard intensity cap, no blowout.\n" +
            " vec3 bloom = min(texture(uBloom, vUv).rgb, vec3(0.55)) * 0.52;\n" +
            " col += bloom;\n" +
            " col = aces(col * uExposure);\n" +
            " col = mix(col * 12.92, 1.055 * pow(col, vec3(1.0/2.4)) - 0.055, step(vec3(0.0031308), col)); // linear -> sRGB\n" +
            " frag = vec4(col, 1.0);\n" +
            "}\n";
}
