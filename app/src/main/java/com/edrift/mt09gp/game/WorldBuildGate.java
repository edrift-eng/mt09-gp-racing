package com.edrift.mt09gp.game;

/**
 * Decides when the circuit world mesh actually needs rebuilding
 * (v1.9.17 crash fix, Justin: "started crashing after quitting a
 * race and then trying to change maps").
 *
 * Root cause: quit-to-menu, start-race and change-circuit all set
 * trackDirty unconditionally, so the GL thread rebuilt the whole
 * world (100-293M centreline segment evaluations for the terrain
 * heightfield plus millions of boxed Builder objects) on quit,
 * then again on the map tap, all while holding synchronized(game)
 * -- the same lock main-thread touch input needs. That is an ANR /
 * OOM crash sequence, not a rendering bug.
 *
 * The world only depends on (circuit, signage-atlas-ready,
 * GL surface generation). Rebuild only when that key changes:
 * quit/start on the same circuit is free, changing circuit builds
 * exactly once, signage atlas arrival rebuilds once, and a new GL
 * surface (context loss) forces one rebuild. Pure Java so the
 * headless stress test exercises the shipped decision logic.
 */
public final class WorldBuildGate {
    private int builtTrackIdx = -1;
    private boolean builtSignageReady = false;
    private int builtSurfaceGen = -1;
    private int surfaceGen = 0;
    private int buildCount = 0;

    /** GL surface (re)created: previous GL objects may be gone. */
    public synchronized void surfaceCreated() { surfaceGen++; }

    public synchronized int surfaceGen() { return surfaceGen; }
    public synchronized int buildCount() { return buildCount; }
    public synchronized int builtTrackIdx() { return builtTrackIdx; }

    /** True only when the built world does not match the request. */
    public synchronized boolean shouldBuild(int trackIdx,
                                            boolean signageReady) {
        return trackIdx != builtTrackIdx
                || signageReady != builtSignageReady
                || surfaceGen != builtSurfaceGen;
    }

    /** Record a completed build for the given request key. */
    public synchronized void markBuilt(int trackIdx,
                                       boolean signageReady) {
        builtTrackIdx = trackIdx;
        builtSignageReady = signageReady;
        builtSurfaceGen = surfaceGen;
        buildCount++;
    }

    /** A build failed: forget the key so the next frame retries
     *  once instead of leaving a half-built world marked current. */
    public synchronized void markFailed() {
        builtTrackIdx = -1;
        builtSurfaceGen = -1;
    }
}
