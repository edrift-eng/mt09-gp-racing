package com.edrift.mt09gp.bike;

/**
 * Procedural Yamaha MT-09 mesh factory: four generations, factory colours,
 * wheels and rider. No external assets, pure Java 8, no Android APIs.
 *
 * Coordinate system: +X right, +Y up, -Z forward, ground y = 0.
 * Wheelbase 1.44 m: front axle (0, 0.31, -0.72), rear axle (0, 0.31, +0.72),
 * wheel radius 0.31 m, origin midway between the axles.
 *
 * {@link #buildBike} excludes wheels and rider so the renderer can spin the
 * wheels and lean/animate the rider separately. Brake discs and calipers are
 * part of the bike mesh; the wheel mesh carries tyre, rim, spokes and hub.
 * Wheel meshes are centred on their axle (origin, axle along X).
 *
 * Generations: GEN1 2014-2016, GEN2 2017-2020, GEN3 2021-2023,
 * GEN4 2024 onwards. Bodywork is sculpted with Catmull-Rom subdivided
 * lofts, bevelled extrusions, rounded castings and curved shield panels
 * rather than blocky primitives. Fork colour follows the colourway:
 * the upside-down outer tubes are gold on Gen1 Deep Armour/Blazing
 * Orange, blue on Race Blu and plain finishes elsewhere.
 */
public final class BikeFactory {

    public static final int GEN1 = 1;
    public static final int GEN2 = 2;
    public static final int GEN3 = 3;
    public static final int GEN4 = 4;

    /**
     * Taillight vertical scale vs v1.8.2, every generation: 2/3 in
     * v1.8.3, then Justin: "Make it 2/3 the height again" (v1.8.4),
     * so 4/9 of v1.8.2 and 2/3 of v1.8.3. Housing, bezel, lens and
     * emitter/pipe cluster heights scale by this fraction; widths,
     * depth and the 0.94 m centre height are unchanged.
     */
    public static final float TAIL_HEIGHT_SCALE = 4f / 9f;
    /** v1.8.2 tail-outline half-heights per generation, metres. */
    private static final float[] PREVIOUS_TAIL_HALF_HEIGHT =
            {0.066f, 0.058f, 0.068f, 0.054f};

    /** Tail-outline height before the v1.8.3 two-thirds scaling. */
    public static float previousTailHeight(int gen) {
        return 2f * PREVIOUS_TAIL_HALF_HEIGHT[clampGen(gen) - 1];
    }

    /** Current tail-outline height: 4/9 of v1.8.2 (2/3 of v1.8.3). */
    public static float tailHeight(int gen) {
        return previousTailHeight(gen) * TAIL_HEIGHT_SCALE;
    }

    /**
     * Taillight horizontal scale vs v1.8.4 (Justin, v1.8.5: "Make
     * the gen 2-4 taillight 2/3 the width"): Gen2/Gen3/Gen4 housing,
     * bezel, smoked lens and emitter/pipe cluster widths scale by
     * 2/3, centred; Gen1 width, all heights, depth and the 0.94 m
     * centre height are unchanged.
     */
    public static float tailWidthScale(int gen) {
        return clampGen(gen) == GEN1 ? 1f : 2f / 3f;
    }

    /** v1.8.4 tail-outline widths per generation, metres. */
    private static final float[] PREVIOUS_TAIL_WIDTH =
            {0.236f, 0.248f, 0.224f, 0.256f};

    /** Tail-outline width before the v1.8.5 two-thirds scaling. */
    public static float previousTailWidth(int gen) {
        return PREVIOUS_TAIL_WIDTH[clampGen(gen) - 1];
    }

    /** Current tail-outline width: 2/3 of v1.8.4 on Gen2-4. */
    public static float tailWidth(int gen) {
        return previousTailWidth(gen) * tailWidthScale(gen);
    }

    /**
     * Black rim ring in front of the headlight internals: retained
     * on Gen1 only. Justin (v1.8.5): "Remove the black ring object
     * from in front of the gen 2-4 headlights" — housing, projectors,
     * DRLs, emitters and winglets there are unchanged.
     */
    public static boolean headlightRingPresent(int gen) {
        return clampGen(gen) == GEN1;
    }

    /**
     * Headlight assembly scale vs v1.8.5, every generation
     * (Justin, v1.8.6: "Make all the headlights 2/3 the size").
     * Housing, reflector bowls, projector barrels/lens caps, LED
     * emitters, DRL/position pipes, wing pipes, dark pods and the
     * clear lens shell (Gen1/Gen4) scale uniformly — width, height
     * and depth — about the lamp centre anchor (x 0, outline centre
     * height, lens plane z -0.638), so the lamp stays centred in
     * the cowl with its front plane in place. Cowl cheeks, brow
     * panel, flyscreen, indicators, mirrors, dash and forks are
     * unchanged; only the mount brackets are re-aimed at the
     * smaller housing. Per-generation character is preserved:
     * Gen1 shield, Gen2 twin-eye, Gen3 cyclops, Gen4 bi-functional.
     */
    public static final float HEADLIGHT_SCALE = 2f / 3f;
    /**
     * Extra Gen2-only headlight height scale (v1.9.36, Justin:
     * "For the gen 2 headlight make it 2/3 the height"). Applied
     * on top of HEADLIGHT_SCALE in Y only, about the lamp centre
     * anchor, so the whole Gen2 assembly — mask, uniform-height
     * V-tilted eyes, projectors, DRL strips, nose panel,
     * winglets — is 2/3 its v1.9.35 height (160 -> 107 mm)
     * with width, depth, centre height and the gentle V kept.
     * Other generations are unchanged.
     */
    public static final float GEN2_HEADLIGHT_HEIGHT_SCALE = 2f / 3f;

    /** Y scale for a generation's lamp assembly. */
    public static float headlightHeightScale(int gen) {
        return HEADLIGHT_SCALE * (clampGen(gen) == GEN2
                ? GEN2_HEADLIGHT_HEIGHT_SCALE : 1f);
    }
    /** Lens-plane z the headlight depth scales about. */
    public static final float HEADLIGHT_ANCHOR_Z = -0.638f;
    /** v1.8.5 headlight outline widths per generation, metres. */
    private static final float[] PREVIOUS_HEADLIGHT_WIDTH =
            {0.270f, 0.430f, 0.250f, 0.400f};
    /** v1.8.5 headlight outline heights per generation, metres. */
    private static final float[] PREVIOUS_HEADLIGHT_HEIGHT =
            {0.190f, 0.240f, 0.215f, 0.222f};
    /** Headlight outline centre heights (anchor), metres. */
    private static final float[] HEADLIGHT_CENTRE_Y =
            {0.900f, 0.895f, 0.8925f, 0.901f};

    /** Headlight outline width before the v1.8.6 scaling. */
    public static float previousHeadlightWidth(int gen) {
        return PREVIOUS_HEADLIGHT_WIDTH[clampGen(gen) - 1];
    }

    /** Current headlight outline width: 2/3 of v1.8.5. */
    public static float headlightWidth(int gen) {
        return previousHeadlightWidth(gen) * HEADLIGHT_SCALE;
    }

    /** Headlight outline height before the v1.8.6 scaling. */
    public static float previousHeadlightHeight(int gen) {
        return PREVIOUS_HEADLIGHT_HEIGHT[clampGen(gen) - 1];
    }

    /**
     * Current headlight outline height: 2/3 of v1.8.5, and on
     * Gen2 a further 2/3 (v1.9.36), i.e. 4/9 of v1.8.5.
     */
    public static float headlightHeight(int gen) {
        return previousHeadlightHeight(gen) * headlightHeightScale(gen);
    }

    /** Headlight centre anchor height, unchanged by the scaling. */
    public static float headlightCentreY(int gen) {
        return HEADLIGHT_CENTRE_Y[clampGen(gen) - 1];
    }

    /**
     * Flat rectangular brow panel above each generation's headlight,
     * scaled to 2/3 size (Justin, v1.8.7: "Above each gen headlight
     * there is a flat rectangular box. Make this 2/3 the size").
     * Width, height and depth scale about the panel centre anchor;
     * headlight assembly, dash, mirrors, indicators and cowl cheeks
     * are unchanged.
     */
    public static final float BROW_PANEL_SCALE = 2f / 3f;
    /** Pre-v1.8.7 brow panel sizes {width, height, depth} per gen. */
    private static final float[][] PREVIOUS_BROW_PANEL = {
            {0.235f, 0.042f, 0.150f}, {0.300f, 0.028f, 0.120f},
            {0.205f, 0.038f, 0.135f}, {0.315f, 0.040f, 0.140f}};

    /** Brow panel size before the v1.8.7 scaling. */
    public static float[] previousBrowPanelSize(int gen) {
        return PREVIOUS_BROW_PANEL[clampGen(gen) - 1].clone();
    }

    /** Current brow panel size: 2/3 of pre-v1.8.7 in every axis. */
    public static float[] browPanelSize(int gen) {
        float[] p = previousBrowPanelSize(gen);
        return new float[]{p[0] * BROW_PANEL_SCALE,
                p[1] * BROW_PANEL_SCALE, p[2] * BROW_PANEL_SCALE};
    }

    /**
     * Gen4 headlight rebuilt from scratch (v1.8.8) from Justin's
     * reference screenshots of the VTX 2025 MT-09 SP V4 (visual
     * reference only; original geometry, factory colourways). The
     * lamp itself is now a compact black rectangular housing high
     * in the cowl with twin round projectors side by side; the
     * painted cowl cheeks wrap down to a sharp central nose point
     * and the DRLs are slim slashes low on each cheek. The overall
     * cowl face keeps the v1.8.6 2/3-size outline (267x148mm) and
     * the brow panel keeps its v1.8.7 2/3 size; only the lamp
     * housing inside is much smaller, as in the photos. Custom
     * elements of the reference (orange paint, lower winglet,
     * bar-end mirrors) are not modelled.
     */
    public static final float GEN4_LAMP_HOUSING_W = 0.156f;
    public static final float GEN4_LAMP_HOUSING_H = 0.068f;
    public static final float GEN4_LAMP_CENTRE_Y = 0.952f;
    public static final float GEN4_PROJECTOR_X = 0.037f;
    public static final float GEN4_PROJECTOR_R = 0.025f;

    /** Gen4 lamp housing outline (small black rectangle), rows {x, y}. */
    public static float[][] gen4LampOutline() {
        float hw = GEN4_LAMP_HOUSING_W * 0.5f;
        float hh = GEN4_LAMP_HOUSING_H * 0.5f;
        float cy = GEN4_LAMP_CENTRE_Y;
        float r = 0.012f;
        return new float[][]{
                {-hw + r, cy - hh}, {hw - r, cy - hh},
                {hw, cy - hh + r}, {hw, cy + hh - r},
                {hw - r, cy + hh}, {-hw + r, cy + hh},
                {-hw, cy + hh - r}, {-hw, cy - hh + r}};
    }

    /**
     * Gen2 slanted eye outline (v1.9.33 reference rework;
     * v1.9.34 Justin: "the same height across the length of
     * each side instead of tapered and taller towards the
     * centre"; v1.9.35 Justin: "each side of the headlight
     * tilts in like a gentle v shape"; v1.9.37 Justin: "it
     * lost some of the v angle. Make it slightly more v
     * shaped and also move both sides slightly more
     * together"; v1.9.38 Justin: "Make it a bit more v
     * shaped again and slightly closer together again").
     * Top and bottom edges are parallel, so the
     * vertical height is a uniform 85 mm (pre-scale) from
     * the centre nose to the outer corner — no taper — and
     * the whole eye tilts so its inner end sits 41 mm
     * (pre-scale, up from 19 mm in v1.9.35 and 30 mm in
     * v1.9.37, same increment again) lower than its
     * outer end: the pair forms a gentle V. Each eye also
     * sits a further 12 mm (pre-scale) closer to the
     * centreline than in v1.9.37. In pre-scale (v1.8.5) coordinates; the
     * assembly still scales to 2/3 about the lamp anchor,
     * Gen2 height a further 2/3 (107 mm kept).
     * Rows {x, y} for side (-1/+1), ordered inner-top,
     * outer-top, outer-bottom, inner-bottom.
     */
    public static float[][] gen2EyeOutline(int side) {
        float s = side < 0 ? -1f : 1f;
        return new float[][]{
                {s * 0.014f, 0.928f}, {s * 0.171f, 0.969f},
                {s * 0.171f, 0.884f}, {s * 0.014f, 0.843f}};
    }

    /**
     * Gen3 side DRL path (v1.9.35, Justin: "the side drl
     * tilt in like a v shape"): each near-vertical DRL pipe
     * leans so its lower end sits closer to the centreline
     * than its upper end, the pair converging downward into
     * a gentle V either side of the projector. Eyebrows stay
     * removed (v1.9.34). Rows {x, y} bottom, mid, top for
     * side (-1/+1), pre-scale coordinates.
     */
    public static float[][] gen3DrlPath(int side) {
        float s = side < 0 ? -1f : 1f;
        return new float[][]{
                {s * 0.080f, 0.828f}, {s * 0.097f, 0.905f},
                {s * 0.114f, 0.982f}};
    }

    /** Per-vertex material codes encoded in UV.y for the renderer. */
    public static final int MATERIAL_MATTE_SUIT = 20;
    public static final int MATERIAL_GLOSS_HELMET = 21;
    public static final int MATERIAL_GLOSS_VISOR = 22;
    /** Emissive materials: the only sources fed to bloom. */
    public static final int MATERIAL_EMISSIVE_HEADLIGHT = 30;
    public static final int MATERIAL_EMISSIVE_TAIL = 31;
    public static final int MATERIAL_EMISSIVE_INDICATOR = 32;
    public static final int MATERIAL_EMISSIVE_DASH = 33;
    /** PBR bike materials (see GlRenderer shader + pbr_atlas.png). */
    public static final int MATERIAL_PAINT = 50;
    public static final int MATERIAL_EXHAUST = 51;
    public static final int MATERIAL_EXHAUST_HEAT = 52;
    public static final int MATERIAL_ANISO_FORK = 53;
    public static final int MATERIAL_ANISO_DISC = 54;
    public static final int MATERIAL_TYRE = 55;
    public static final int MATERIAL_CAST_ALLOY = 56;
    public static final int MATERIAL_FRAME = 57;
    public static final int MATERIAL_BLACK_PLASTIC = 58;
    public static final int MATERIAL_SEAT = 59;
    public static final int MATERIAL_CHAIN = 60;
    /** Transparent lamp lenses (separate blended pass) + reflector. */
    public static final int MATERIAL_LENS_CLEAR = 61;
    public static final int MATERIAL_LENS_SMOKED = 62;
    public static final int MATERIAL_REFLECTOR = 63;

    private BikeFactory() {
    }

    // ------------------------------------------------------------ colours
    // Factory colour names per generation (from memory of Yamaha ranges;
    // ARGB values are close visual matches, not paint-shop codes).

    private static final String[][] COLOUR_NAMES = {
            { // GEN1 2014-2016 (Deep Armour = very dark purple metallic,
              // gold fork legs, black wheels with white pinstripe)
                    "Deep Armour", "Blazing Orange", "Matt Grey",
                    "Race Blu", "Night Fluo", "Competition White"},
            { // GEN2 2017-2020
                    "Yamaha Blue", "Tech Black", "Ice Fluo",
                    "Night Fluo", "Rapid Red", "Matte Silver"},
            { // GEN3 2021-2023
                    "Cyan Storm", "Tech Black", "Storm Fluo",
                    "Icon Blue", "Liquid Metal", "Legend Grey"},
            { // GEN4 2024-
                    "Midnight Cyan", "Ice Storm", "Tech Black",
                    "Icon Blue", "Liquid Metal"},
    };

    private static final int[][] COLOUR_ARGB = {
            {0xFF2E2438, 0xFFE86A10, 0xFF6E7276,
                    0xFF3A4149, 0xFF565B60, 0xFFF1F1EC},
            {0xFF0B3D91, 0xFF17181A, 0xFFC9CDD1,
                    0xFF2E3236, 0xFFB01E24, 0xFFB9BDC2},
            {0xFF8AA5B0, 0xFF17181A, 0xFF3C4043,
                    0xFF16449C, 0xFF9AA0A6, 0xFF6E7478},
            {0xFF123A4A, 0xFFD7DBDE, 0xFF17181A,
                    0xFF16449C, 0xFF9AA0A6},
    };

    public static String[] colourNames(int gen) {
        return GenerationRegistry.entry(gen).colours.clone();
    }

    public static int[] colourArgb(int gen) {
        return COLOUR_ARGB[clampGen(gen) - 1].clone();
    }

    /** Wheel colour for a colourway (not simply the tank colour). */
    public static int wheelArgb(int gen, int colourIndex) {
        gen = clampGen(gen);
        String[] names = COLOUR_NAMES[gen - 1];
        int idx = colourIndex < 0 ? 0
                : (colourIndex >= names.length ? names.length - 1 : colourIndex);
        String n = names[idx];
        if (gen == GEN1) {
            if (n.contains("Race Blu")) return 0xFF10479E;   // blue wheels
            return 0xFF17181A;                               // black wheels
        }
        if (n.contains("Cyan")) return 0xFF19B8C9;
        if (n.contains("Fluo") && gen >= GEN3) return 0xFFC6D92E;
        if (n.contains("Blue") || n.contains("Blu")) return 0xFF10479E;
        if (n.contains("Ice") || n.contains("Silver") || n.contains("Metal"))
            return 0xFF3A3E42;
        return 0xFF24272B;
    }

    /** Accent colour paired with a factory colourway. */
    public static int accentArgb(int gen, int colourIndex) {
        gen = clampGen(gen);
        String[] names = COLOUR_NAMES[gen - 1];
        int idx = colourIndex < 0 ? 0
                : (colourIndex >= names.length ? names.length - 1 : colourIndex);
        return accentFor(names[idx], COLOUR_ARGB[gen - 1][idx]);
    }

    private static int clampGen(int gen) {
        return gen < GEN1 ? GEN1 : (gen > GEN4 ? GEN4 : gen);
    }

    /** Accent colour paired with a factory colour (stripes, rim tape...). */
    private static int accentFor(String name, int body) {
        if (name.contains("Armour")) return 0xFFF2F2F0;    // white pinstripe
        if (name.contains("Fluo")) return 0xFFC6D92E;      // fluo yellow
        if (name.contains("Cyan")) return 0xFF19B8C9;      // cyan
        if (name.contains("Blu")) return 0xFFD7DBDE;       // silver on blue
        if (name.contains("White")) return 0xFFB01E24;     // red on white
        if (name.contains("Orange")) return 0xFF17181A;    // black on orange
        if (name.contains("Red")) return 0xFF17181A;
        if (name.contains("Black")) return 0xFF19B8C9;
        return MeshBuilder.shade(body, 0.45f);
    }

    // ------------------------------------------------------------- public API

    /**
     * Bike without wheels/rider. High detail (player/showcase) is a
     * sculpted mesh of roughly 60k-90k triangles; low detail (rivals)
     * keeps the same silhouettes at roughly a quarter of that.
     */
    public static MeshData buildBike(int gen, int colourIndex, boolean highDetail) {
        return buildBikeLod(gen, colourIndex, highDetail ? 0 : 1);
    }

    /** Variant-aware build (v1.9.28): SP Gen3/4 gets gold KYB forks,
     *  Ohlins-style gold shock/spring, gold calipers, SP decals and
     *  livery accents. Standard/Y-AMT unchanged. */
    public static MeshData buildBike(int gen, int colourIndex,
                                     boolean highDetail, int variant) {
        return buildBikeLod(gen, colourIndex, highDetail ? 0 : 1, variant);
    }

    public static final int SP_GOLD = 0xFFC9A227;
    public static final int SP_BLUE = 0xFF1D5FA8;
    public static boolean isSp(int gen, int variant) {
        return GenerationRegistry.isSp(gen, variant);
    }

    /**
     * LOD0 ~60k tris (player/showcase/near), LOD1 ~25k (mid rivals),
     * LOD2 ~8k (far rivals). Same silhouettes/materials/decals at every
     * level; only tessellation and micro-detail change.
     */
    public static MeshData buildBikeLod(int gen, int colourIndex, int lod) {
        return buildBikeLod(gen, colourIndex, lod, 0);
    }

    public static MeshData buildBikeLod(int gen, int colourIndex, int lod,
                                        int variant) {
        boolean highDetail = lod == 0;
        gen = clampGen(gen);
        boolean sp = isSp(gen, variant);
        int[] colours = COLOUR_ARGB[gen - 1];
        int idx = colourIndex < 0 ? 0
                : (colourIndex >= colours.length ? colours.length - 1 : colourIndex);
        Pal pal = new Pal(gen, colours[idx],
                accentFor(COLOUR_NAMES[gen - 1][idx], colours[idx]),
                COLOUR_NAMES[gen - 1][idx], sp);
        Detail d = new Detail(lod);
        MeshBuilder b = new MeshBuilder(lod == 0 ? 32768 : 8192,
                lod == 0 ? 98304 : 24576);

        chassis(b, d, gen, pal);
        engineAndExhaust(b, d, gen, pal);
        tankSeatTail(b, d, gen, pal);
        radiatorAndBelly(b, d, gen, pal);
        frontEnd(b, d, gen, pal);
        rearEnd(b, d, gen, pal);
        indicators(b, d, gen, pal);
        tankBrandingMesh(b, d, gen, pal, idx);
        if (sp) spGraphicsMesh(b, d, gen, pal);
        if (highDetail) { realismDetail(b, d, gen, pal); genSculptDetail(b, d, gen, pal); }
        b.setMaterial(0);
        MeshData mesh = b.build();
        mesh.partIds = GenerationRegistry.allowedPartIds(gen, variant);
        // LOD2: vertex-cluster decimation to ~8k tris. Cell size keeps
        // silhouette, mirror/tail outlines and material boundaries
        // recognisable at distance; degenerate triangles are dropped.
        if (lod >= 2) {
            MeshData dec = decimate(mesh, 0.027f);
            dec.partIds = mesh.partIds; // LOD keeps per-gen part identity
            return dec;
        }
        return mesh;
    }


    /** Grid vertex-clustering decimation (LOD2). */
    static MeshData decimate(MeshData in, float cell) {
        java.util.HashMap<Long, Integer> map =
                new java.util.HashMap<Long, Integer>();
        java.util.ArrayList<Float> verts = new java.util.ArrayList<Float>();
        int[] remap = new int[in.vertexCount()];
        for (int i = 0; i < in.vertexCount(); i++) {
            int o = i * 12;
            long kx = Math.round(in.vertices[o] / cell);
            long ky = Math.round(in.vertices[o + 1] / cell);
            long kz = Math.round(in.vertices[o + 2] / cell);
            int mat = Math.round(in.vertices[o + 11]);
            long key = ((kx + 512) << 42) | ((ky + 512) << 28)
                    | ((kz + 512) << 14) | (mat & 0x3FFFL);
            Integer idx = map.get(key);
            if (idx == null) {
                idx = verts.size() / 12;
                map.put(key, idx);
                for (int k = 0; k < 12; k++) verts.add(in.vertices[o + k]);
            }
            remap[i] = idx;
        }
        java.util.ArrayList<Integer> idx = new java.util.ArrayList<Integer>();
        for (int t = 0; t < in.indices.length; t += 3) {
            int a = remap[in.indices[t]];
            int b = remap[in.indices[t + 1]];
            int c = remap[in.indices[t + 2]];
            if (a == b || b == c || a == c) continue;
            idx.add(a); idx.add(b); idx.add(c);
        }
        float[] v = new float[verts.size()];
        for (int i = 0; i < v.length; i++) v[i] = verts.get(i);
        int[] ix = new int[idx.size()];
        for (int i = 0; i < ix.length; i++) ix[i] = idx.get(i);
        return new MeshData(v, ix);
    }

    /** Wheel centred on its axle at the origin, axle along X. */
    public static MeshData buildWheel(boolean front, int colourArgb) {
        return WheelBuilder.build(front, colourArgb, GEN1, false);
    }

    /** Gen-aware wheel: chunky 5-spoke Gen1/2, slim SpinForged Gen3/4. */
    public static MeshData buildWheel(boolean front, int colourArgb, int gen) {
        return WheelBuilder.build(front, colourArgb, clampGen(gen), false);
    }

    /** Dry = slick; wet = rain tread grooves. */
    public static MeshData buildWheel(boolean front, int colourArgb, int gen,
                                      boolean wet) {
        return WheelBuilder.build(front, colourArgb, clampGen(gen), wet);
    }

    /** Rider seated on the bike (same coordinates as {@link #buildBike}). */
    public static MeshData buildRider(int suitArgb, int helmetArgb) {
        return RiderBuilder.build(suitArgb, helmetArgb);
    }

    /** Cockpit rider: arms/legs/gloves only, torso and helmet omitted. */
    public static MeshData buildRiderCockpit(int suitArgb, int helmetArgb) {
        return RiderBuilder.build(suitArgb, helmetArgb, true);
    }


    // ------------------------------------------------------------- decals
    /** Textured overlay quad(s) in bike-local space + asset texture path.
     *  Original painted textures (tools/textures/make_textures.py). */
    public static final class Decal {
        public final MeshData mesh;
        public final String texture;
        Decal(MeshData mesh, String texture) {
            this.mesh = mesh; this.texture = texture;
        }
    }

    private static MeshData quadMesh(float[][] corners, float nx, float ny,
                                     float nz, boolean flipU) {
        return quadMesh(corners, nx, ny, nz, flipU, true);
    }

    private static MeshData quadMesh(float[][] corners, float nx, float ny,
                                     float nz, boolean flipU,
                                     boolean doubleSided) {
        return quadMesh(corners, nx, ny, nz, flipU, doubleSided, false);
    }

    /** flipV: cluster faces. FS_TEX samples texture(1.0 - vUv.y) and
     *  GLUtils uploads bitmap top row at t=0, so the quad's bottom
     *  edge needs v=0 (sample t=1, bitmap bottom) and top edge v=1
     *  (t=0, bitmap top). Without this the dash rendered vertically
     *  inverted on device (Justin v1.9.0 screenshot) even though the
     *  normal/winding faced the rider. */
    private static MeshData quadMesh(float[][] corners, float nx, float ny,
                                     float nz, boolean flipU,
                                     boolean doubleSided, boolean flipV) {
        MeshBuilder b = new MeshBuilder(4, 6);
        float vLo = flipV ? 0f : 1f, vHi = flipV ? 1f : 0f;
        float[][] uv = flipU
                ? new float[][]{{1, vLo}, {0, vLo}, {0, vHi}, {1, vHi}}
                : new float[][]{{0, vLo}, {1, vLo}, {1, vHi}, {0, vHi}};
        for (int i = 0; i < 4; i++)
            b.vertex(corners[i][0], corners[i][1], corners[i][2],
                    nx, ny, nz, 0xFFFFFFFF, uv[i][0], uv[i][1]);
        b.quad(0, 1, 2, 3);
        if (doubleSided) b.quad(0, 3, 2, 1); // visible both sides
        return b.build();
    }

    /** Cockpit rider eye point, bike-local (x right, y up, z back). */
    /** Gen1 cluster height scale vs v1.9.3 (Justin v1.9.4). */
    public static final float GEN1_CLUSTER_HEIGHT_SCALE = 2f / 3f;
    public static final float[] CLUSTER_EYE = {0f, 1.42f, 0.12f};
    /** Cluster screen normal: rearward (+z, toward rider) and up-tilted. */
    public static final float[] CLUSTER_NORMAL = {0f, 0.438f, 0.899f};

    /**
     * Cluster screen corners per generation, order BL, BR, TR, TL as
     * seen by the rider. UVs (see decals) run u=0 at the rider's left
     * (-x) to u=1 at the rider's right (+x), v=0 at the bottom edge
     * and v=1 at the top (FS_TEX flips v when sampling), so numbers
     * read left-to-right, upright, from the cockpit. The quad is
     * single-sided: its front face (CCW from the rider) faces the
     * rider eye; from the front the housing back is seen instead of a
     * mirrored dash (Justin, v1.8.8 feedback).
     */
    public static float[][] clusterScreen(int gen) {
        gen = clampGen(gen);
        // v1.9.7 (Justin): Gen2 cluster identical to Gen1 (offset,
        // width, 2/3 height), colours inverted in ClusterPainter.
        boolean gen12 = gen == GEN1 || gen == GEN2;
        float cx = gen12 ? -0.072f : 0f;
        float w = gen12 ? 0.131f : gen == GEN3 ? 0.126f : 0.212f;
        // v1.9.4: Gen1 cluster 2/3 the height (Justin), width kept.
        float h = gen12 ? 0.072f * GEN1_CLUSTER_HEIGHT_SCALE
                : gen == GEN3 ? 0.079f : 0.100f;
        // Offset along normal must clear the vertical housing rear face
        // (z=-0.455) even at the pitched top edge, else housing occludes
        // the top of the face as a black bar (Justin v1.9.2 screenshot).
        float cy = 1.088f + 0.438f * 0.050f, cz = -0.475f + 0.899f * 0.050f;
        float uy = 0.899f, uz = -0.438f; // screen up vector (top fwd)
        return new float[][]{
                {cx - w / 2, cy - uy * h / 2, cz - uz * h / 2},
                {cx + w / 2, cy - uy * h / 2, cz - uz * h / 2},
                {cx + w / 2, cy + uy * h / 2, cz + uz * h / 2},
                {cx - w / 2, cy + uy * h / 2, cz + uz * h / 2}};
    }

    /** VTX Gen4 model dash face (measured from shipped asset steer
     *  group emissive dial verts: x -0.086..0.093, y 1.004..1.084,
     *  z -0.506..-0.443). Animated cluster overlay sits just proud
     *  of that face, same tilt/normal as clusterScreen. */
    public static final float[] GEN4_MODEL_DASH_CENTRE =
            {0.003f, 1.044f, -0.455f};
    public static final float GEN4_MODEL_DASH_W = 0.170f;
    public static final float GEN4_MODEL_DASH_H = 0.078f;

    /** Cluster overlay corners for the VTX Gen4 model, BL,BR,TR,TL
     *  as seen by the rider (u left->right, single-sided). */
    public static float[][] gen4ModelClusterScreen() {
        float cx = GEN4_MODEL_DASH_CENTRE[0];
        float cy = GEN4_MODEL_DASH_CENTRE[1];
        float cz = GEN4_MODEL_DASH_CENTRE[2];
        float w = GEN4_MODEL_DASH_W, h = GEN4_MODEL_DASH_H;
        float uy = 0.899f, uz = -0.438f;
        return new float[][]{
                {cx - w / 2, cy - uy * h / 2, cz - uz * h / 2},
                {cx + w / 2, cy - uy * h / 2, cz - uz * h / 2},
                {cx + w / 2, cy + uy * h / 2, cz + uz * h / 2},
                {cx - w / 2, cy + uy * h / 2, cz + uz * h / 2}};
    }

    /** Animated cluster decal fitted to the VTX Gen4 model dash. */
    public static Decal gen4ModelClusterDecal() {
        return new Decal(quadMesh(gen4ModelClusterScreen(),
                CLUSTER_NORMAL[0], CLUSTER_NORMAL[1], CLUSTER_NORMAL[2],
                false, false, true), "textures/cluster_gen4.png");
    }

    /**
     * Inverted-trapezoid tail-light outline (wide top edge, narrower
     * bottom edge, rounded corners) per generation, centred on the
     * tail-lamp height. Rows are {x, y}; scale shrinks toward centre.
     * Gen1 diamond housing, Gen2 wide M housing, Gen3 compact Y
     * housing, Gen4 widest/shallowest twin-tier housing. Heights are
     * 4/9 of v1.8.2 on every generation (TAIL_HEIGHT_SCALE); widths
     * are 2/3 of v1.8.4 on Gen2-4 (tailWidthScale), Gen1 width and
     * the 0.94 m centre anchor unchanged.
     */
    public static float[][] tailOutline(int gen, float scale) {
        gen = clampGen(gen);
        float ws = tailWidthScale(gen);
        float top = (gen == GEN1 ? 0.118f : gen == GEN2 ? 0.124f
                : gen == GEN3 ? 0.112f : 0.128f) * ws;
        float bot = (gen == GEN1 ? 0.080f : gen == GEN2 ? 0.086f
                : gen == GEN3 ? 0.066f : 0.090f) * ws;
        float hh = PREVIOUS_TAIL_HALF_HEIGHT[gen - 1]
                * TAIL_HEIGHT_SCALE;
        return roundedTrapezoid(0f, 0.94f, top * scale, bot * scale,
                hh * scale, 0.020f * TAIL_HEIGHT_SCALE * scale);
    }

    /**
     * Headlight housing outline per generation, rows {x, y}:
     * the v1.8.5 outline scaled to 2/3 about the lamp centre
     * anchor (HEADLIGHT_SCALE; Gen2 height a further 2/3 since
     * v1.9.36), centre height unchanged.
     */
    public static float[][] headlightOutline(int gen) {
        gen = clampGen(gen);
        float[][] p = previousHeadlightOutline(gen);
        float cy = headlightCentreY(gen);
        float[][] out = new float[p.length][2];
        for (int i = 0; i < p.length; i++) {
            out[i][0] = p[i][0] * HEADLIGHT_SCALE;
            out[i][1] = cy + (p[i][1] - cy) * headlightHeightScale(gen);
        }
        return out;
    }

    /** v1.8.5 headlight housing outline, rows {x, y}. */
    private static float[][] previousHeadlightOutline(int gen) {
        gen = clampGen(gen);
        if (gen == GEN1) return new float[][]{
                {-0.115f, 0.835f}, {-0.135f, 0.940f}, {-0.085f, 0.995f},
                {0.085f, 0.995f}, {0.135f, 0.940f}, {0.115f, 0.835f},
                {0.060f, 0.805f}, {-0.060f, 0.805f}};
        if (gen == GEN2) return new float[][]{
                // v1.9.33 reference rework: wide angular mask,
                // flared outer corners, pointed centre bottom.
                // Extremes unchanged (2/3-size rule, v1.8.6).
                {-0.215f, 0.860f}, {-0.205f, 0.975f}, {-0.100f, 1.015f},
                {0.100f, 1.015f}, {0.205f, 0.975f}, {0.215f, 0.860f},
                {0.120f, 0.795f}, {0f, 0.775f}, {-0.120f, 0.795f}};
        if (gen == GEN3) return new float[][]{
                {-0.105f, 0.820f}, {-0.125f, 0.945f}, {-0.065f, 1.000f},
                {0.065f, 1.000f}, {0.125f, 0.945f}, {0.105f, 0.820f},
                {0.045f, 0.785f}, {-0.045f, 0.785f}};
        return new float[][]{
                {-0.200f, 0.835f}, {-0.190f, 0.970f}, {-0.095f, 1.012f},
                {0.095f, 1.012f}, {0.190f, 0.970f}, {0.200f, 0.835f},
                {0.115f, 0.790f}, {-0.115f, 0.790f}};
    }

    static float[][] scaleOutline(float[][] p, float scale) {
        float cx = 0f, cy = 0f;
        for (float[] q : p) { cx += q[0]; cy += q[1]; }
        cx /= p.length; cy /= p.length;
        float[][] out = new float[p.length][2];
        for (int i = 0; i < p.length; i++) {
            out[i][0] = cx + (p[i][0] - cx) * scale;
            out[i][1] = cy + (p[i][1] - cy) * scale;
        }
        return out;
    }

    /** Tail lamp rear face z for a generation (lens sits just proud). */
    static float tailFaceZ(int gen) {
        float tailScale = gen == GEN1 ? 1.0f : gen == GEN2 ? 0.88f
                : gen == GEN3 ? 0.84f : 0.86f;
        return 0.14f + (0.845f - 0.14f) * tailScale;
    }

    /**
     * Transparent curved lens shells drawn in a separate blended
     * pass over the recessed 3D lamp internals: tail smoked on
     * every generation, headlight clear on Gen1/Gen4 only. Justin
     * (v1.8.4): Gen2/Gen3 headlights "seem to have a flat piece in
     * front of them" — that clear shell is removed there, leaving
     * housing, reflectors, projectors, emitters and DRL pipes
     * exactly as they were.
     */
    public static MeshData lensShells(int gen) {
        gen = clampGen(gen);
        MeshBuilder b = new MeshBuilder(1024, 3072);
        if (gen == GEN1) {
            // Outline is already 2/3 size (headlightOutline); bulge
            // and thickness scale too, lens plane z unchanged.
            b.setMaterial(MATERIAL_LENS_CLEAR);
            b.outlineShell(scaleOutline(headlightOutline(gen), 0.94f),
                    HEADLIGHT_ANCHOR_Z, 0.026f * HEADLIGHT_SCALE, -1f,
                    0.006f * HEADLIGHT_SCALE,
                    MeshBuilder.withAlpha(0xFFBFD9E8, 62), 5);
        } else if (gen == GEN4) {
            // v1.8.8 rebuild: small curved clear shell over the
            // compact twin-projector housing only — no flat piece
            // across the whole cowl face.
            b.setMaterial(MATERIAL_LENS_CLEAR);
            b.outlineShell(scaleOutline(gen4LampOutline(), 0.94f),
                    HEADLIGHT_ANCHOR_Z, 0.014f, -1f, 0.004f,
                    MeshBuilder.withAlpha(0xFFBFD9E8, 62), 5);
        }
        b.setMaterial(MATERIAL_LENS_SMOKED);
        b.outlineShell(tailOutline(gen, 0.97f),
                tailFaceZ(gen) + 0.034f, 0.020f, 1f, 0.005f,
                MeshBuilder.withAlpha(0xFF6E0E18, 118), 5);
        b.setMaterial(0);
        MeshData mesh = b.build();
        mesh.partIds = GenerationRegistry.allowedPartIds(gen);
        return mesh;
    }

    /** Rounded-corner inverted trapezoid outline, rows {x, y}. */
    static float[][] roundedTrapezoid(float cx, float cy, float topHalf,
                                      float botHalf, float halfH, float r) {
        r = Math.min(r, halfH * 0.8f);
        java.util.List<float[]> pts = new java.util.ArrayList<float[]>();
        // corners: top-right, bottom-right, bottom-left, top-left with
        // the arc centres inset; side edges slope inward going down.
        float[][] corner = {
                {cx + topHalf - r, cy + halfH - r, 90f},
                {cx + botHalf - r, cy - halfH + r, 0f},
                {cx - botHalf + r, cy - halfH + r, -90f},
                {cx - topHalf + r, cy + halfH - r, 180f}};
        for (float[] c : corner) {
            for (int i = 0; i <= 3; i++) {
                double a = Math.toRadians(c[2] - i * 30f);
                pts.add(new float[]{c[0] + r * (float) Math.cos(a),
                        c[1] + r * (float) Math.sin(a)});
            }
        }
        return pts.toArray(new float[pts.size()][]);
    }

    /** Flat shaped decal mesh (convex outline) with UVs across its
     *  bounds, so lens texture internals clip to the outline instead
     *  of sitting on a generic rectangle. */
    private static MeshData shapedDecalMesh(float[][] outline, float z) {
        float minX = 1e9f, maxX = -1e9f, minY = 1e9f, maxY = -1e9f;
        for (float[] q : outline) {
            minX = Math.min(minX, q[0]); maxX = Math.max(maxX, q[0]);
            minY = Math.min(minY, q[1]); maxY = Math.max(maxY, q[1]);
        }
        MeshBuilder b = new MeshBuilder(outline.length + 1,
                outline.length * 6);
        float cx = (minX + maxX) * 0.5f, cy = (minY + maxY) * 0.5f;
        int centre = b.vertex(cx, cy, z, 0f, 0f, 1f, 0xFFFFFFFF,
                0.5f, 0.5f);
        int[] rim = new int[outline.length];
        for (int i = 0; i < outline.length; i++) {
            float u = (outline[i][0] - minX) / (maxX - minX);
            float v = (maxY - outline[i][1]) / (maxY - minY);
            rim[i] = b.vertex(outline[i][0], outline[i][1], z,
                    0f, 0f, 1f, 0xFFFFFFFF, u, v);
        }
        for (int i = 0; i < outline.length; i++) {
            int k = (i + 1) % outline.length;
            b.tri(centre, rim[i], rim[k]);
            b.tri(centre, rim[k], rim[i]); // visible both sides
        }
        return b.build();
    }

    /** Decals for a generation/colourway: cluster face, headlight lens,
     *  tail lens, tank badges both flanks, MT-09 side graphic. */
    public static java.util.List<Decal> decals(int gen, int colourIndex) {
        gen = clampGen(gen);
        java.util.List<Decal> out = new java.util.ArrayList<Decal>();
        // Cluster face: single-sided, front face toward the rider eye
        // (CLUSTER_NORMAL rearward/up), u increasing to rider's right.
        // Backface-culled in GlRenderer.drawDecals so the mirrored
        // back of the dash is never visible from the front.
        out.add(new Decal(quadMesh(clusterScreen(gen),
                CLUSTER_NORMAL[0], CLUSTER_NORMAL[1], CLUSTER_NORMAL[2],
                false, false, true), "textures/cluster_gen" + gen + ".png"));
        // Headlight/tail lenses are real 3D geometry now (recessed
        // internals + transparent lens shells, see lensShells), not
        // flat decals: Justin flagged the decal look as flat/2D.
        // Tank badges + side graphic, both flanks. Text must read
        // left-to-right on each flank: corners run front->rear; on
        // the right flank (+x, camera looking -x) screen-left is the
        // rear, so u flips on the right side only; v flips like cluster
        // (FS_TEX sampling). v1.9.0 had both wrong: MT-09 tail
        // graphic rendered rotated 180 degrees in the showcase.
        boolean light = badgeArgb(gen, colourIndex) == 0xFFF2F4F6;
        String tone = light ? "light" : "dark";
        boolean wordmark = tankBranding(gen, colourIndex) == BADGE_WORDMARK;
        for (int side = -1; side <= 1; side += 2) {
            float x = side * 0.228f;
            if (wordmark) {
                out.add(new Decal(quadMesh(new float[][]{
                        {x, 0.900f, -0.340f}, {x, 0.900f, -0.010f},
                        {x, 0.972f, -0.010f}, {x, 0.972f, -0.340f}},
                        side, 0f, 0f, side > 0, true, true),
                        "textures/badge_wordmark_" + tone + ".png"));
            } else {
                out.add(new Decal(quadMesh(new float[][]{
                        {x, 0.868f, -0.242f}, {x, 0.868f, -0.108f},
                        {x, 1.002f, -0.108f}, {x, 1.002f, -0.242f}},
                        side, 0f, 0f, side > 0, true, true),
                        "textures/badge_roundel.png"));
            }
            float gx = side * 0.222f;
            out.add(new Decal(quadMesh(new float[][]{
                    {gx, 0.812f, 0.300f}, {gx, 0.812f, 0.560f},
                    {gx, 0.872f, 0.560f}, {gx, 0.872f, 0.300f}},
                    side, 0f, 0f, side > 0, true, true),
                    "textures/graphic_mt09_" + tone + ".png"));
        }
        return out;
    }

    // ------------------------------------------------------- rider outfits
    public static int riderCount() { return RiderOutfits.count(); }
    public static String riderName(int idx) { return RiderOutfits.get(idx).name; }
    public static int riderNumber(int idx) { return RiderOutfits.get(idx).number; }
    public static int riderSuitArgb(int idx) { return RiderOutfits.get(idx).suit; }
    public static int riderSecondaryArgb(int idx) { return RiderOutfits.get(idx).secondary; }
    public static int riderAccentArgb(int idx) { return RiderOutfits.get(idx).accent; }
    public static int riderHelmetArgb(int idx) { return RiderOutfits.get(idx).helmet; }
    public static int riderVisorArgb(int idx) { return RiderOutfits.get(idx).visor; }
    public static int riderPattern(int idx) { return RiderOutfits.get(idx).pattern; }
    public static int clampRider(int idx) { return RiderOutfits.clamp(idx); }

    /** Selectable MotoGP-style rider outfit (original designs). */
    public static MeshData buildRiderOutfit(int idx, boolean cockpit) {
        return RiderBuilder.build(RiderOutfits.get(idx), cockpit);
    }


    // ------------------------------------------------------- tank branding
    public static final int BADGE_ROUNDEL = 0;
    public static final int BADGE_WORDMARK = 1;

    /**
     * Primary tank branding per generation/colourway, from a survey of
     * factory studio photos: most MT-09s carry the tuning-fork roundel
     * centred on the tank flank; the light/graphics-heavy colourways
     * (Competition White, Ice/Night/Storm Fluo, Ice Storm) carry the
     * YAMAHA wordmark along the tank cover instead. Gen1/Gen2 also get
     * the small YAMAHA shroud lettering below the tank, Gen3/Gen4 the
     * MT-09 side graphic. Our own vector-style geometry, fan game.
     */
    public static int tankBranding(int gen, int colourIndex) {
        gen = clampGen(gen);
        String[] names = COLOUR_NAMES[gen - 1];
        int idx = colourIndex < 0 ? 0
                : (colourIndex >= names.length ? names.length - 1 : colourIndex);
        String n = names[idx];
        if (n.contains("Fluo") || n.contains("White") || n.contains("Ice Storm"))
            return BADGE_WORDMARK;
        return BADGE_ROUNDEL;
    }

    /** Contrasting badge colour for a colourway. */
    public static int badgeArgb(int gen, int colourIndex) {
        gen = clampGen(gen);
        int[] colours = COLOUR_ARGB[gen - 1];
        int idx = colourIndex < 0 ? 0
                : (colourIndex >= colours.length ? colours.length - 1 : colourIndex);
        int body = colours[idx];
        float lum = (0.299f * ((body >> 16) & 255) + 0.587f * ((body >> 8) & 255)
                + 0.114f * (body & 255)) / 255f;
        return lum > 0.55f ? 0xFF14181F : 0xFFF2F4F6;
    }

    private static void tankBrandingMesh(MeshBuilder b, Detail d, int gen,
                                         Pal pal, int colourIndex) {
        int badge = badgeArgb(gen, colourIndex);
        int type = tankBranding(gen, colourIndex);
        for (int side = -1; side <= 1; side += 2) {
            float x = side * 0.216f;
            if (type == BADGE_ROUNDEL) {
                // Tuning-fork roundel centred on the tank flank.
                float cy = 0.935f, cz = -0.175f, r = 0.052f;
                b.cylinderBetween(x - side * 0.004f, cy, cz,
                        x + side * 0.004f, cy, cz, r, r, badge, 36, true);
                b.cylinderBetween(x + side * 0.002f, cy, cz,
                        x + side * 0.007f, cy, cz, r * 0.84f, r * 0.84f,
                        MeshBuilder.shade(pal.body, 0.72f), 36, true);
                // three tuning-fork prongs + stem, in badge colour
                for (int i = -1; i <= 1; i++) {
                    float pz = cz + i * 0.021f;
                    float top = cy + (i == 0 ? 0.034f : 0.040f);
                    b.box(x + side * 0.008f, (top + cy - 0.004f) / 2, pz,
                            0.006f, top - cy + 0.004f, 0.009f, badge);
                }
                b.box(x + side * 0.008f, cy - 0.020f, cz,
                        0.006f, 0.034f, 0.011f, badge);
                b.box(x + side * 0.008f, cy - 0.004f, cz,
                        0.006f, 0.010f, 0.052f, badge);
            } else {
                // YAMAHA wordmark along the tank cover.
                pixelText(b, side, x, 0.945f, -0.175f, 0.0095f, badge, "YAMAHA");
            }
            // Secondary graphic: YAMAHA shroud lettering (Gen1/2),
            // MT-09 side graphic (Gen3/4), below/behind the tank badge.
            if (gen <= GEN2) {
                pixelText(b, side, side * 0.208f, 0.838f, -0.205f,
                        0.0068f, badge, "YAMAHA");
            } else {
                pixelText(b, side, side * 0.200f, 0.850f, -0.150f,
                        0.0075f, pal.accent, "MT-09");
            }
        }
    }

    /** SP decals + livery (v1.9.28, Gen3/4 SP only): readable SP
     *  lettering on shroud, tank flank and tail (pixelText reads
     *  correctly on both flanks, never mirrored), gold/blue slash
     *  stripes (Icon Performance inspired, original layout). */
    private static void spGraphicsMesh(MeshBuilder b, Detail d, int gen,
                                       Pal pal) {
        b.setMaterial(MATERIAL_PAINT);
        for (int side = -1; side <= 1; side += 2) {
            // Large SP on the tank flank, below the badge.
            pixelText(b, side, side * 0.238f, 0.875f, -0.360f,
                    0.013f, SP_GOLD, "SP");
            // SP on the tail flank.
            pixelText(b, side, side * 0.165f, 0.915f, 0.520f,
                    0.010f, SP_GOLD, "SP");
            // SP on the front shroud.
            pixelText(b, side, side * 0.225f, 0.745f, -0.430f,
                    0.009f, 0xFFF2F4F6, "SP");
            // Gold + blue slash stripes: tank, tail, shroud.
            b.boxRot(side * 0.220f, 0.800f, -0.180f, 0.006f, 0.022f,
                    0.340f, 0f, -14f, 0f, SP_GOLD);
            b.boxRot(side * 0.218f, 0.772f, -0.180f, 0.006f, 0.014f,
                    0.340f, 0f, -14f, 0f, SP_BLUE);
            b.boxRot(side * 0.148f, 0.860f, 0.480f, 0.006f, 0.018f,
                    0.260f, 0f, 10f, 0f, SP_GOLD);
            b.boxRot(side * 0.200f, 0.705f, -0.400f, 0.006f, 0.016f,
                    0.200f, 0f, -20f, 0f, SP_BLUE);
        }
        // Gold tank-top centre stripe.
        b.box(0f, 1.005f, -0.160f, 0.045f, 0.006f, 0.360f, SP_GOLD);
    }

    /** SP overlay for the VTX Gen4 model (v1.9.28): the model mesh
     *  cannot be re-lettered, so SP decals/stripes, gold shock
     *  spring and gold caliper accents are drawn as a bike-local
     *  overlay mesh on the model's flanks. Gold forks are already
     *  recoloured in Gen4Model. Empty for non-SP. */
    public static MeshData spOverlayMesh(int gen, int variant) {
        MeshBuilder b = new MeshBuilder(4096, 12288);
        if (isSp(gen, variant)) {
            Detail d = new Detail(1);
            Pal pal = new Pal(gen, 0xFF20242A, SP_GOLD, "SP", true);
            spGraphicsMesh(b, d, gen, pal);
            // Ohlins-style gold rear shock spring (helix).
            float[] sa = {0f, 0.78f, 0.16f}, sb = {0f, 0.48f, 0.40f};
            float axY = sb[1] - sa[1], axZ = sb[2] - sa[2];
            float axLen = (float) Math.sqrt(axY * axY + axZ * axZ);
            float uy = -axZ / axLen, uz = axY / axLen;
            int n = 57;
            float[][] helix = new float[n][3];
            for (int i = 0; i < n; i++) {
                float t = 0.10f + 0.80f * i / (n - 1);
                float a = (float) (2.0 * Math.PI * 7 * i / (n - 1));
                helix[i][0] = 0.046f * (float) Math.cos(a);
                helix[i][1] = sa[1] + axY * t
                        + 0.046f * (float) Math.sin(a) * uy;
                helix[i][2] = sa[2] + axZ * t
                        + 0.046f * (float) Math.sin(a) * uz;
            }
            b.tube(helix, 0.008f, SP_GOLD, 6);
            cyl(b, d, sa[0], sa[1], sa[2], 0f, 0.62f, 0.29f, 0.031f,
                    SP_GOLD);
            // Gold front caliper accents.
            for (int side = -1; side <= 1; side += 2)
                b.boxRot(side * 0.106f, 0.385f, -0.605f, 0.006f, 0.075f,
                        0.045f, 0f, 24f, 0f, SP_GOLD);
        }
        b.setMaterial(0);
        MeshData m = b.build();
        m.partIds = GenerationRegistry.variantPartIds(gen, variant);
        return m;
    }

    // 3x5 pixel glyphs for tank lettering (our own rendering).
    private static final java.util.Map<Character, String[]> GLYPHS =
            new java.util.HashMap<Character, String[]>();
    static {
        GLYPHS.put('Y', new String[]{"101", "101", "010", "010", "010"});
        GLYPHS.put('A', new String[]{"010", "101", "111", "101", "101"});
        GLYPHS.put('M', new String[]{"101", "111", "111", "101", "101"});
        GLYPHS.put('H', new String[]{"101", "101", "111", "101", "101"});
        GLYPHS.put('T', new String[]{"111", "010", "010", "010", "010"});
        GLYPHS.put('-', new String[]{"000", "000", "111", "000", "000"});
        GLYPHS.put('0', new String[]{"111", "101", "101", "101", "111"});
        GLYPHS.put('9', new String[]{"111", "101", "111", "001", "111"});
        GLYPHS.put('S', new String[]{"111", "100", "111", "001", "111"});
        GLYPHS.put('P', new String[]{"111", "101", "111", "100", "100"});
    }

    /** Lettering on a tank flank: reads front-to-back on both sides. */
    private static void pixelText(MeshBuilder b, int side, float x,
                                  float cy, float cz, float px, int argb,
                                  String text) {
        float charW = px * 4f;
        float total = charW * text.length() - px;
        for (int i = 0; i < text.length(); i++) {
            String[] g = GLYPHS.get(text.charAt(i));
            if (g == null) continue;
            // On the right flank text runs rearward as read; mirror on left.
            float charCentre = cz - total / 2 + i * charW + px * 1.5f;
            for (int row = 0; row < 5; row++)
                for (int col = 0; col < 3; col++) {
                    if (g[row].charAt(col) != '1') continue;
                    // Readable from that flank: right side reads
                    // rear-to-front in bike coords, left front-to-rear.
                    float pz = side > 0
                            ? cz + total / 2 - i * charW - px * 1.5f - (col - 1) * px
                            : charCentre + (col - 1) * px;
                    float py = cy + (2 - row) * px;
                    b.box(x, py, pz, 0.005f, px * 0.92f, px * 0.92f, argb);
                }
        }
    }

    /**
     * High-detail realism pass (player/menu bike): panel gaps, fasteners,
     * welds, cast/machined details, controls and decals-style graphics.
     * All geometry is original/procedural; materials are shaded in the
     * renderer's vehicle surface mode.
     */
    /** v1.9.26 Gen1-3 sculpt pass: generation-separate shrouds,
     *  frame spars, engine covers and muffler silhouettes from the
     *  reference charts (no cross-generation parts). Gen4 uses the
     *  VTX model and is untouched. Ask-photo items (engine case
     *  internals, radiator vent internals, seat stitching, header
     *  routing) remain documented in docs/AUDIT.md, not modelled. */
    private static void genSculptDetail(MeshBuilder b, Detail d,
                                        int gen, Pal pal) {
        if (gen >= 4) return;
        int dark = 0xFF24272B, metal = 0xFF8A929C, black = 0xFF14161A;
        for (int side = -1; side <= 1; side += 2) {
            if (gen == GEN1) {
                // Long angular radiator shrouds, exposed frame spar,
                // round CP3 case cover, low stubby muffler.
                b.extrudeZY(new float[][]{{-0.52f,0.78f},{-0.30f,0.86f},
                        {-0.12f,0.72f},{-0.34f,0.58f},{-0.55f,0.62f}},
                        side * 0.205f, 0.035f, pal.body);
                b.boxRot(side * 0.165f, 0.72f, 0.02f, 0.045f, 0.09f,
                        0.62f, 0f, 10f, 0f, metal);
                b.ellipsoid(side * 0.185f, 0.42f, 0.02f, 0.035f, 0.16f,
                        0.20f, 0f, 0f, 0f, dark, d.ellS, d.ellR);
                b.ellipsoid(side * 0.205f, 0.42f, 0.02f, 0.02f, 0.10f,
                        0.12f, 0f, 0f, 0f, metal, d.ellS, d.ellR);
            } else if (gen == GEN2) {
                // Sharper shorter shrouds, trimmed subframe plates,
                // angular case cover.
                b.extrudeZY(new float[][]{{-0.50f,0.82f},{-0.26f,0.88f},
                        {-0.16f,0.70f},{-0.38f,0.60f},{-0.54f,0.66f}},
                        side * 0.215f, 0.032f, pal.body);
                b.boxRot(side * 0.155f, 0.74f, 0.06f, 0.04f, 0.08f,
                        0.54f, 0f, 12f, 0f, dark);
                b.extrudeZY(new float[][]{{-0.16f,0.56f},{0.14f,0.58f},
                        {0.20f,0.34f},{-0.10f,0.28f}},
                        side * 0.19f, 0.04f, dark);
                b.boxRot(side * 0.13f, 0.86f, 0.55f, 0.035f, 0.06f,
                        0.34f, 0f, -8f, 0f, black);
            } else { // GEN3
                // Minimal shrouds, inside-frame swingarm plates,
                // compact covers, knee-cutout tank panels.
                b.extrudeZY(new float[][]{{-0.46f,0.80f},{-0.28f,0.84f},
                        {-0.22f,0.68f},{-0.42f,0.62f}},
                        side * 0.20f, 0.03f, pal.body);
                b.boxRot(side * 0.14f, 0.70f, 0.10f, 0.035f, 0.07f,
                        0.46f, 0f, 14f, 0f, metal);
                b.ellipsoid(side * 0.175f, 0.44f, 0.04f, 0.032f, 0.14f,
                        0.17f, 0f, 0f, 0f, black, d.ellS, d.ellR);
                b.boxRot(side * 0.195f, 0.88f, -0.02f, 0.02f, 0.10f,
                        0.30f, 0f, 6f, 0f, pal.accent);
                b.boxRot(side * 0.12f, 0.48f, 0.48f, 0.04f, 0.09f,
                        0.52f, 0f, -4f, 0f, dark);
            }
        }
        // Muffler silhouette per generation (right side, low).
        if (gen == GEN1)
            b.ellipsoid(0.19f, 0.32f, 0.46f, 0.055f, 0.065f, 0.17f,
                    0f, 0f, 0f, metal, d.ellS, d.ellR);
        else if (gen == GEN2)
            b.boxRot(0.20f, 0.36f, 0.44f, 0.13f, 0.15f, 0.42f,
                    0f, -6f, 0f, dark);
        else
            b.ellipsoid(0.19f, 0.38f, 0.40f, 0.065f, 0.075f, 0.20f,
                    0f, 0f, 0f, black, d.ellS, d.ellR);
    }

    private static void realismDetail(MeshBuilder b, Detail d, int gen, Pal pal) {
        int darkLine = MeshBuilder.shade(pal.body, 0.38f);
        // Tank/seat/tail panel gaps and edge highlights.
        for (int side = -1; side <= 1; side += 2) {
            tube(b, d, new float[][]{
                    {side * 0.190f, 0.965f, -0.335f},
                    {side * 0.216f, 0.940f, -0.150f},
                    {side * 0.207f, 0.885f, 0.035f},
                    {side * 0.158f, 0.845f, 0.165f}}, 0.0032f, darkLine);
            tube(b, d, new float[][]{
                    {side * 0.150f, 0.875f, 0.205f},
                    {side * 0.158f, 0.900f, 0.420f},
                    {side * 0.128f, 0.940f, 0.640f},
                    {side * 0.072f, 0.962f, 0.790f}}, 0.0032f, darkLine);
            // Decals-style slash + small blocks on tank and tail flanks.
            b.boxRot(side * 0.214f, 0.918f, -0.105f, 0.006f, 0.030f, 0.240f,
                    0f, -8f, 0f, pal.accent);
            b.boxRot(side * 0.210f, 0.888f, -0.070f, 0.006f, 0.014f, 0.150f,
                    0f, -8f, 0f, MeshBuilder.shade(pal.accent, 0.65f));
            b.boxRot(side * 0.150f, 0.902f, 0.520f, 0.006f, 0.022f, 0.210f,
                    0f, -10f, 0f, pal.accent);
            // Frame weld beads + pivot plates/bolts.
            for (int i = 0; i < 7; i++) {
                float t = i / 6f;
                ellSmall(b, d, side * 0.142f, 0.965f - t * 0.34f,
                        -0.435f + t * 0.48f, 0.012f, 0.009f, 0.012f,
                        MeshBuilder.shade(pal.frame, 1.18f));
            }
            b.cylinderBetween(side * 0.138f, 0.46f, 0.28f,
                    side * 0.158f, 0.46f, 0.28f, 0.052f, 0.052f,
                    MeshBuilder.shade(pal.frame, 0.82f), d.cyl, true);
            b.cylinderBetween(side * 0.156f, 0.46f, 0.28f,
                    side * 0.168f, 0.46f, 0.28f, 0.020f, 0.020f,
                    pal.steel, 6, true);
            // Engine case ribs, cover seams and extra fasteners.
            for (int i = 0; i < 4; i++)
                tube(b, d, new float[][]{
                        {side * 0.202f, 0.315f + i * 0.055f, -0.075f},
                        {side * 0.210f, 0.330f + i * 0.055f, 0.055f},
                        {side * 0.198f, 0.340f + i * 0.055f, 0.165f}},
                        0.004f, MeshBuilder.shade(pal.engine, 1.28f));
            // Axle nut (disc drilling/calipers are detailed in frontEnd).
            b.cylinderBetween(side * 0.108f, 0.31f, -0.72f,
                    side * 0.128f, 0.31f, -0.72f, 0.018f, 0.018f,
                    pal.steel, 6, true);
            // Grip ribs, switchgear buttons, lever adjuster.
            for (int i = 0; i < 7; i++) {
                float t = i / 6f;
                cyl(b, d, side * (0.292f + t * 0.058f), 1.072f - t * 0.009f,
                        -0.374f + t * 0.040f,
                        side * (0.296f + t * 0.058f), 1.071f - t * 0.009f,
                        -0.371f + t * 0.040f, 0.021f, pal.black);
            }
            b.boxRot(side * 0.255f, 1.100f, -0.392f, 0.030f, 0.010f, 0.030f,
                    side * -18f, 0f, 0f, side > 0 ? 0xFFD5001C : pal.accent);
            b.cylinderBetween(side * 0.238f, 1.088f, -0.420f,
                    side * 0.238f, 1.102f, -0.420f, 0.011f, 0.011f,
                    pal.accent, 10, true);
            // Radiator hose clamp (fin stack is in radiatorAndBelly).
            cyl(b, d, side * 0.158f, 0.675f, -0.238f,
                    side * 0.166f, 0.650f, -0.220f, 0.024f, pal.steel);
            // Swingarm adjuster marks + axle blocks.
            for (int i = 0; i < 5; i++)
                b.box(side * 0.136f, 0.345f, 0.665f + i * 0.022f,
                        0.006f, 0.006f, 0.012f, pal.steel);
        }
        // Exhaust weld rings and springs on the three headers.
        float[] portX = {-0.10f, 0f, 0.10f};
        for (float x : portX) {
            cyl(b, d, x, 0.600f, -0.302f, x, 0.575f, -0.300f, 0.025f, 0xFF6E5B4A);
            cyl(b, d, x * 0.9f, 0.365f, -0.255f, x * 0.88f, 0.340f, -0.235f,
                    0.025f, 0xFF6E5B4A);
            tube(b, d, new float[][]{
                    {x + 0.024f, 0.560f, -0.300f},
                    {x + 0.030f, 0.500f, -0.292f},
                    {x + 0.024f, 0.440f, -0.275f}}, 0.0035f, pal.steel);
        }
        // Triple-clamp pinch bolts + steering damper-ish top nut detail.
        for (int side = -1; side <= 1; side += 2) {
            b.cylinderBetween(side * 0.085f, 1.030f, -0.478f,
                    side * 0.085f, 1.045f, -0.472f, 0.009f, 0.009f,
                    pal.steel, 6, true);
            b.cylinderBetween(side * 0.085f, 0.920f, -0.522f,
                    side * 0.085f, 0.935f, -0.516f, 0.009f, 0.009f,
                    pal.steel, 6, true);
        }
        // Seat stitching rows.
        for (int row = 0; row < 5; row++) {
            float z = 0.22f + row * 0.09f;
            tube(b, d, new float[][]{
                    {-0.105f, 0.918f + row * 0.011f, z},
                    {0f, 0.928f + row * 0.011f, z + 0.012f},
                    {0.105f, 0.918f + row * 0.011f, z}},
                    0.0028f, pal.accent);
        }
    }

    // ------------------------------------------------------------ pal / detail

    private static final class Pal {
        final int body;
        final int accent;
        final int frame;
        final int engine;
        final int swingarm;
        final int black = 0xFF17181A;
        final int dark = 0xFF24272B;
        final int rubber = 0xFF1A1B1D;
        final int steel = 0xFF9BA1A6;
        final int chrome = 0xFFC9CED4;
        final int lens = 0xFFD8E6EC;
        final int amber = 0xFFF59A16;
        final int redLens = 0xFFE02020;

        final int forkOuter;
        final boolean sp;
        final int caliper;
        final int shockSpring;

        Pal(int gen, int body, int accent, String colourName) {
            this(gen, body, accent, colourName, false);
        }

        Pal(int gen, int body, int accent, String colourName, boolean sp) {
            this.sp = sp;
            this.body = body;
            // SP livery accent: gold (stripes, caliper plates, stitching).
            this.accent = sp ? SP_GOLD : accent;
            this.caliper = sp ? 0xFF8A6D1F : 0xFF3A3E42;
            this.shockSpring = sp ? SP_GOLD : 0xFFB01E24;
            // Upside-down fork OUTER tubes (upper, clamped in the triples):
            // gold on Gen1 Deep Armour/Blazing Orange, blue on Race Blu,
            // light grey on other Gen1s, black on later generations. The
            // polished inner stanchions below are always chrome.
            if (sp) forkOuter = SP_GOLD; // gold KYB (SP)
            else if (gen == GEN1 && (colourName.contains("Armour")
                    || colourName.contains("Orange"))) forkOuter = 0xFFC9A227;
            else if (gen == GEN1 && colourName.contains("Race Blu"))
                forkOuter = 0xFF10479E;
            else if (gen == GEN1) forkOuter = 0xFFA9ADB2;
            else forkOuter = 0xFF17181A;
            // Gen1 silver frame/swingarm/engine; later bikes go black.
            this.frame = gen == GEN1 ? 0xFFB8BCC0
                    : (gen == GEN2 ? 0xFF3A3E42 : 0xFF1E2023);
            this.swingarm = gen == GEN1 ? 0xFFA9ADB2 : 0xFF26292D;
            this.engine = gen == GEN1 ? 0xFF8F959B
                    : (gen == GEN2 ? 0xFF555A60 : 0xFF33373C);
        }
    }

    private static final class Detail {
        final boolean high;
        final int rad;    // loft radial segments
        final int tube;   // tube radial segments
        final int cyl;    // cylinder segments
        final int ellS;   // ellipsoid segments
        final int ellR;   // ellipsoid rings
        final int lathe;  // disc/sprocket revolution segments
        final int arc;    // fender/hugger segments
        final int subdiv; // Catmull-Rom loft subdivisions per span

        Detail(boolean high) { this(high ? 0 : 1); }

        Detail(int lod) {
            this.high = lod == 0;
            // LOD0 ~60k, LOD1 ~25k, LOD2 ~8k triangles (measured in
            // headless tests). Sculpted surfaces carry the realism at
            // LOD0; lower levels keep silhouette + recognisable cues.
            if (lod == 0) {
                rad = 29; tube = 12; cyl = 15; ellS = 24; ellR = 15;
                lathe = 40; arc = 19; subdiv = 3;
            } else if (lod == 1) {
                rad = 19; tube = 9; cyl = 12; ellS = 16; ellR = 11;
                lathe = 32; arc = 14; subdiv = 2;
            } else {
                rad = 6; tube = 4; cyl = 5; ellS = 7; ellR = 5;
                lathe = 12; arc = 6; subdiv = 1;
            }
        }
    }

    // ------------------------------------------------------------ small helpers

    private static void ell(MeshBuilder b, Detail d, float cx, float cy, float cz,
                            float rx, float ry, float rz, int argb) {
        b.ellipsoid(cx, cy, cz, rx, ry, rz, 0f, 0f, 0f, argb, d.ellS, d.ellR);
    }

    private static void ellSmall(MeshBuilder b, Detail d, float cx, float cy, float cz,
                                 float rx, float ry, float rz, int argb) {
        b.ellipsoid(cx, cy, cz, rx, ry, rz, 0f, 0f, 0f, argb,
                Math.max(7, d.ellS * 2 / 3), Math.max(5, d.ellR * 2 / 3));
    }

    private static void cyl(MeshBuilder b, Detail d,
                            float x1, float y1, float z1,
                            float x2, float y2, float z2, float r, int argb) {
        b.cylinderBetween(x1, y1, z1, x2, y2, z2, r, r, argb, d.cyl, true);
    }

    private static void rounded(MeshBuilder b, Detail d,
                                float cx, float cy, float cz,
                                float sx, float sy, float sz,
                                float yaw, float pitch, float roll, int argb) {
        b.roundedBoxRot(cx, cy, cz, sx, sy, sz, yaw, pitch, roll, argb,
                d.high ? 22 : 12, d.high ? 14 : 8, 0.52f);
    }

    private static void tube(MeshBuilder b, Detail d, float[][] pts,
                             float r, int argb) {
        b.tube(pts, r, argb, d.tube);
    }

    /** Ring of small bolt heads on a face perpendicular to X. */
    private static void boltRingX(MeshBuilder b, float x, float cy, float cz,
                                  float ringR, int count, int argb) {
        for (int i = 0; i < count; i++) {
            float a = (float) (2.0 * Math.PI * i / count);
            float py = cy + ringR * (float) Math.cos(a);
            float pz = cz + ringR * (float) Math.sin(a);
            float dir = x >= 0f ? 1f : -1f;
            b.cylinderBetween(x, py, pz, x + dir * 0.010f, py, pz,
                    0.008f, 0.008f, argb, 6, true);
        }
    }

    // ---------------------------------------------------------------- chassis

    private static void chassis(MeshBuilder b, Detail d, int gen, Pal pal) {
        b.setMaterial(MATERIAL_FRAME);
        // Steering head.
        cyl(b, d, 0f, 0.90f, -0.50f, 0f, 1.02f, -0.455f, 0.036f, pal.frame);

        // Aluminium twin-spar frame, one extruded spar per side.
        float[][] spar = {
                {-0.48f, 0.98f}, {-0.20f, 0.93f}, {0.10f, 0.79f},
                {0.30f, 0.53f}, {0.28f, 0.42f}, {0.02f, 0.60f},
                {-0.28f, 0.75f}, {-0.46f, 0.84f}};
        for (int side = -1; side <= 1; side += 2) {
            b.bevelledExtrudeZY(spar, side * 0.115f, 0.050f, 0.10f, pal.frame);
            // Lower cradle tube: head -> engine front -> pivot.
            tube(b, d, new float[][]{
                    {side * 0.09f, 0.88f, -0.47f},
                    {side * 0.13f, 0.62f, -0.34f},
                    {side * 0.15f, 0.40f, -0.18f},
                    {side * 0.13f, 0.40f, 0.16f},
                    {side * 0.11f, 0.46f, 0.28f}}, 0.021f, pal.frame);
            // Seat subframe: two tubes per side converging on the tail.
            tube(b, d, new float[][]{
                    {side * 0.10f, 0.52f, 0.27f},
                    {side * 0.09f, 0.74f, 0.52f},
                    {side * 0.06f, 0.88f, 0.73f}}, 0.015f, pal.dark);
            tube(b, d, new float[][]{
                    {side * 0.11f, 0.70f, 0.16f},
                    {side * 0.10f, 0.82f, 0.44f},
                    {side * 0.06f, 0.88f, 0.70f}}, 0.013f, pal.dark);
            // Engine mount plate.
            rounded(b, d, side * 0.145f, 0.50f, -0.05f, 0.030f, 0.17f, 0.21f, 0f, 0f, 0f, pal.frame);
        }
        // Swingarm pivot and cross tube.
        cyl(b, d, -0.15f, 0.46f, 0.28f, 0.15f, 0.46f, 0.28f, 0.024f, pal.steel);
        cyl(b, d, -0.10f, 0.86f, 0.66f, 0.10f, 0.86f, 0.66f, 0.012f, pal.dark);

        // Rear shock with coil spring (helix tube around the shock axis).
        float[] sa = {0f, 0.80f, 0.15f};
        float[] sb = {0f, 0.47f, 0.41f};
        cyl(b, d, sa[0], sa[1], sa[2], 0f, 0.62f, 0.30f, 0.030f,
                pal.sp ? SP_GOLD : pal.dark); // Ohlins-style gold body (SP)
        cyl(b, d, 0f, 0.62f, 0.30f, sb[0], sb[1], sb[2], 0.014f, pal.chrome);
        int turns = d.high ? 7 : 4;
        int perTurn = d.high ? 8 : 5;
        int nPts = turns * perTurn + 1;
        float[][] helix = new float[nPts][3];
        // Shock axis lies in the YZ plane, so X is one helix axis.
        float axY = sb[1] - sa[1], axZ = sb[2] - sa[2];
        float axLen = (float) Math.sqrt(axY * axY + axZ * axZ);
        float uy = -axZ / axLen, uz = axY / axLen; // in-plane perpendicular
        for (int i = 0; i < nPts; i++) {
            float t = 0.12f + 0.76f * i / (nPts - 1);
            float a = (float) (2.0 * Math.PI * turns * i / (nPts - 1));
            float rr = 0.044f;
            helix[i][0] = rr * (float) Math.cos(a);
            helix[i][1] = sa[1] + axY * t + rr * (float) Math.sin(a) * uy;
            helix[i][2] = sa[2] + axZ * t + rr * (float) Math.sin(a) * uz;
        }
        b.tube(helix, 0.0075f, pal.shockSpring, d.high ? 8 : 4);
        // Linkage triangles.
        float[][] link = {{0.30f, 0.46f}, {0.44f, 0.38f}, {0.34f, 0.34f}};
        b.bevelledExtrudeZY(link, -0.055f, 0.018f, 0.14f, pal.steel);
        b.bevelledExtrudeZY(link, 0.055f, 0.018f, 0.14f, pal.steel);

        // Side stand, tucked up (bike is being ridden).
        tube(b, d, new float[][]{
                {-0.16f, 0.38f, 0.16f}, {-0.205f, 0.31f, 0.38f},
                {-0.20f, 0.29f, 0.54f}}, 0.011f, pal.dark);
        b.boxRot(-0.20f, 0.285f, 0.57f, 0.045f, 0.010f, 0.07f,
                0f, 0f, 0f, pal.dark);
    }

    // ------------------------------------------------------- engine and exhaust

    private static void engineAndExhaust(MeshBuilder b, Detail d, int gen, Pal pal) {
        b.setMaterial(MATERIAL_CAST_ALLOY);
        int engineLight = MeshBuilder.shade(pal.engine, 1.25f);
        int engineDark = MeshBuilder.shade(pal.engine, 0.7f);

        // Crankcase and sump.
        ell(b, d, 0f, 0.40f, 0.03f, 0.168f, 0.160f, 0.235f, pal.engine);
        rounded(b, d, 0f, 0.255f, 0.05f, 0.25f, 0.12f, 0.35f,
                0f, 0f, 0f, engineDark);
        // Inclined CP3 cylinder block (top leaning forward) with fin lines.
        rounded(b, d, 0f, 0.625f, -0.075f, 0.315f, 0.27f, 0.240f,
                0f, -16f, 0f, engineDark);
        int fins = d.high ? 6 : 3;
        for (int i = 0; i < fins; i++) {
            float t = i / (float) Math.max(1, fins - 1);
            b.boxRot(0f, 0.545f + t * 0.16f, -0.045f - t * 0.055f,
                    0.355f, 0.010f, 0.250f, 0f, -16f, 0f, pal.engine);
        }
        // Cam cover.
        rounded(b, d, 0f, 0.765f, -0.145f, 0.365f, 0.095f, 0.225f,
                0f, -16f, 0f, engineLight);
        rounded(b, d, 0f, 0.80f, -0.16f, 0.31f, 0.036f, 0.17f,
                0f, -16f, 0f, pal.dark);

        // Clutch cover (right) and stator cover (left), with bolt rings.
        b.cylinderBetween(0.145f, 0.40f, 0.06f, 0.200f, 0.40f, 0.06f,
                0.115f, 0.108f, engineLight, d.cyl + 6, true);
        b.cylinderBetween(0.195f, 0.40f, 0.06f, 0.212f, 0.40f, 0.06f,
                0.068f, 0.068f, pal.dark, d.cyl, true);
        b.cylinderBetween(-0.200f, 0.42f, 0.02f, -0.145f, 0.42f, 0.02f,
                0.092f, 0.098f, engineLight, d.cyl + 6, true);
        if (d.high) {
            boltRingX(b, 0.200f, 0.40f, 0.06f, 0.098f, 9, pal.steel);
            boltRingX(b, -0.200f, 0.42f, 0.02f, 0.078f, 8, pal.steel);
        }
        // Oil filler cap, water pump, sprocket cover.
        cyl(b, d, 0.17f, 0.52f, -0.02f, 0.20f, 0.55f, -0.02f, 0.020f, pal.black);
        ellSmall(b, d, 0.165f, 0.50f, -0.16f, 0.045f, 0.060f, 0.060f, engineLight);
        ellSmall(b, d, -0.170f, 0.43f, 0.235f, 0.038f, 0.095f, 0.110f, pal.dark);

        // Three CP3 headers sweeping down to a low collector.
        b.setMaterial(MATERIAL_EXHAUST_HEAT);
        int headerCol = 0xFF8A7A68; // heat-tinted steel
        float[] portX = {-0.10f, 0f, 0.10f};
        for (int i = 0; i < 3; i++) {
            float x = portX[i];
            cyl(b, d, x, 0.685f, -0.265f, x, 0.685f, -0.225f, 0.031f, pal.dark);
            tube(b, d, new float[][]{
                    {x, 0.685f, -0.25f},
                    {x * 1.08f, 0.57f, -0.305f},
                    {x * 0.98f, 0.42f, -0.29f},
                    {x * 0.75f, 0.29f, -0.18f},
                    {0.035f + x * 0.35f, 0.225f, -0.02f}}, 0.0215f, headerCol);
        }
        ellSmall(b, d, 0.065f, 0.22f, 0.05f, 0.095f, 0.068f, 0.115f,
                MeshBuilder.shade(headerCol, 0.85f));
        // Underbelly collector chamber beneath the engine (the MT-09's
        // exhaust lives under the motor, not up the tail): sculpted
        // chamber with a perforated heat shield on the right flank.
        b.subdividedLoftZ(new float[][]{
                {-0.10f, 0.045f, 0.205f, 0.085f, 0.052f},
                {0.06f, 0.065f, 0.195f, 0.118f, 0.064f},
                {0.24f, 0.085f, 0.205f, 0.122f, 0.066f},
                {0.40f, 0.110f, 0.222f, 0.098f, 0.058f}},
                MeshBuilder.shade(headerCol, 0.78f),
                d.rad, 0.66f, d.subdiv, true, true);
        if (d.high) {
            for (int i = 0; i < 8; i++) {
                float pz = 0.02f + i * 0.045f;
                b.cylinderBetween(0.188f, 0.205f, pz, 0.196f, 0.205f, pz,
                        0.006f, 0.006f, pal.black, 6, true);
            }
            // Collector weld seam + lambda sensor boss.
            tube(b, d, new float[][]{
                    {-0.04f, 0.245f, 0.16f}, {0.07f, 0.262f, 0.16f},
                    {0.18f, 0.245f, 0.16f}}, 0.004f,
                    MeshBuilder.shade(headerCol, 1.25f));
            cyl(b, d, 0.02f, 0.265f, -0.02f, 0.02f, 0.305f, -0.02f,
                    0.011f, pal.dark);
        }
        tube(b, d, new float[][]{
                {0.10f, 0.22f, 0.09f}, {0.155f, 0.232f, 0.18f}},
                0.026f, headerCol);

        // Silencer: Gen1/Gen2 low right can; Gen3/Gen4 symmetrical
        // underbody muffler with dual outlets, one each side.
        b.setMaterial(MATERIAL_EXHAUST);
        int silencerCol = gen == GEN1 ? 0xFFB9BDC2
                : gen == GEN2 ? 0xFF3A3E42 : 0xFF2A2D31;
        if (gen >= GEN3) {
            b.subdividedLoftZ(new float[][]{
                    {0.02f, 0f, 0.205f, 0.120f, 0.062f},
                    {0.22f, 0f, 0.200f, 0.158f, 0.072f},
                    {0.42f, 0f, 0.205f, 0.162f, 0.074f},
                    {0.56f, 0f, 0.215f, 0.138f, 0.066f}},
                    silencerCol, d.rad, 0.66f, d.subdiv, true, true);
            for (int side = -1; side <= 1; side += 2) {
                cyl(b, d, side * 0.105f, 0.218f, 0.54f,
                        side * 0.118f, 0.228f, 0.635f, 0.034f, pal.dark);
                cyl(b, d, side * 0.118f, 0.228f, 0.63f,
                        side * 0.120f, 0.230f, 0.652f, 0.026f, pal.black);
                b.boxRot(side * 0.150f, 0.250f, 0.38f, 0.010f, 0.055f, 0.26f,
                        0f, -4f, 0f, MeshBuilder.shade(silencerCol, 1.3f));
            }
            b.setMaterial(0);
            return;
        }
        b.subdividedLoftZ(new float[][]{
                {0.16f, 0.175f, 0.238f, 0.044f, 0.050f},
                {0.30f, 0.175f, 0.240f, 0.061f, 0.067f},
                {0.48f, 0.175f, 0.242f, 0.067f, 0.073f},
                {0.60f, 0.175f, 0.245f, 0.059f, 0.065f},
                {0.645f, 0.175f, 0.247f, 0.048f, 0.054f}},
                silencerCol, d.rad, 0.8f, d.subdiv, true, true);
        // Heat shield on the outer face, with perforations on high detail.
        float[][] shield = {
                {0.24f, 0.205f}, {0.34f, 0.295f}, {0.52f, 0.305f},
                {0.58f, 0.250f}, {0.50f, 0.195f}, {0.30f, 0.190f}};
        b.extrudeZY(shield, 0.240f, 0.008f, MeshBuilder.shade(silencerCol, 1.15f));
        if (d.high) {
            for (int i = 0; i < 6; i++) {
                float pz = 0.32f + i * 0.04f;
                b.cylinderBetween(0.242f, 0.252f, pz, 0.248f, 0.252f, pz,
                        0.007f, 0.007f, pal.black, 6, true);
            }
        }
        // Outlet.
        cyl(b, d, 0.175f, 0.247f, 0.64f, 0.175f, 0.247f, 0.675f, 0.033f, pal.dark);
        cyl(b, d, 0.175f, 0.247f, 0.67f, 0.175f, 0.247f, 0.682f, 0.024f, pal.black);
        // Silencer strap and bracket to the subframe.
        b.boxRot(0.175f, 0.245f, 0.52f, 0.145f, 0.155f, 0.022f,
                0f, 0f, 0f, pal.dark);
        tube(b, d, new float[][]{
                {0.16f, 0.30f, 0.52f}, {0.12f, 0.52f, 0.55f},
                {0.09f, 0.72f, 0.53f}}, 0.009f, pal.dark);
    }

    // --------------------------------------------------------- tank, seat, tail

    private static void tankSeatTail(MeshBuilder b, Detail d, int gen, Pal pal) {
        // Tank: lofted, widest at the front, narrowing into knee cutouts.
        float widthScale = 1.0f;
        // Distinct tank silhouettes per generation (z, centreY, halfW, halfH),
        // from side/top reference views: Gen1 tall rounded shoulders, Gen2
        // sharper knee scallops, Gen3 compact coverless, Gen4 forward-leaning
        // muscular tank with flatter top for the acoustic grilles.
        float[][] tankBase;
        if (gen == GEN1) tankBase = new float[][]{
                {-0.44f, 0.855f, 0.098f, 0.092f}, {-0.36f, 0.902f, 0.178f, 0.128f},
                {-0.22f, 0.918f, 0.208f, 0.142f}, {-0.05f, 0.902f, 0.212f, 0.136f},
                {0.08f, 0.866f, 0.184f, 0.118f}, {0.18f, 0.830f, 0.144f, 0.096f},
                {0.24f, 0.815f, 0.090f, 0.068f}};
        else if (gen == GEN2) tankBase = new float[][]{
                {-0.45f, 0.862f, 0.100f, 0.090f}, {-0.37f, 0.905f, 0.180f, 0.124f},
                {-0.23f, 0.918f, 0.206f, 0.138f}, {-0.06f, 0.900f, 0.202f, 0.130f},
                {0.07f, 0.858f, 0.168f, 0.108f}, {0.17f, 0.826f, 0.132f, 0.090f},
                {0.23f, 0.812f, 0.084f, 0.064f}};
        else if (gen == GEN3) tankBase = new float[][]{
                {-0.43f, 0.868f, 0.096f, 0.088f}, {-0.35f, 0.908f, 0.168f, 0.120f},
                {-0.21f, 0.922f, 0.196f, 0.134f}, {-0.04f, 0.905f, 0.194f, 0.128f},
                {0.08f, 0.862f, 0.164f, 0.106f}, {0.17f, 0.828f, 0.128f, 0.088f},
                {0.23f, 0.814f, 0.082f, 0.062f}};
        else tankBase = new float[][]{
                {-0.44f, 0.872f, 0.104f, 0.090f}, {-0.36f, 0.912f, 0.182f, 0.122f},
                {-0.22f, 0.926f, 0.210f, 0.134f}, {-0.05f, 0.912f, 0.208f, 0.128f},
                {0.08f, 0.868f, 0.176f, 0.108f}, {0.17f, 0.832f, 0.136f, 0.090f},
                {0.23f, 0.816f, 0.086f, 0.064f}};
        float[][] tank = new float[tankBase.length][5];
        for (int i = 0; i < tankBase.length; i++) {
            tank[i][0] = tankBase[i][0];
            tank[i][1] = 0f;
            tank[i][2] = tankBase[i][1];
            tank[i][3] = tankBase[i][2] * widthScale;
            tank[i][4] = tankBase[i][3];
        }
        b.setMaterial(MATERIAL_PAINT);
        b.subdividedLoftZ(tank, pal.body, d.rad, gen >= GEN3 ? 0.60f : 0.72f, d.subdiv, true, true); // flatter top/flanks later gens

        // Centre spine stripe, fuel cap and tank pad.
        tube(b, d, new float[][]{
                {0f, 1.015f, -0.34f}, {0f, 1.045f, -0.20f},
                {0f, 1.028f, -0.04f}, {0f, 0.972f, 0.10f}},
                0.008f, pal.accent);
        cyl(b, d, 0f, 1.040f, -0.185f, 0f, 1.068f, -0.195f, 0.036f, pal.dark);
        cyl(b, d, 0f, 1.062f, -0.193f, 0f, 1.074f, -0.197f, 0.023f, pal.chrome);
        b.boxRot(0f, 0.945f, 0.13f, 0.11f, 0.012f, 0.17f,
                0f, 14f, 0f, pal.rubber);

        for (int side = -1; side <= 1; side += 2) {
            // Knee cutout grip panel.
            b.ellipsoid(side * 0.198f * widthScale, 0.815f, 0.055f,
                    0.020f, 0.058f, 0.105f, side * 6f, 0f, 0f,
                    MeshBuilder.shade(pal.body, 0.52f), Math.max(7, d.ellS * 2 / 3),
                    Math.max(5, d.ellR * 2 / 3));
            // Accent pinstripe sweeping along the tank flank.
            tube(b, d, new float[][]{
                    {side * 0.185f, 0.95f, -0.32f},
                    {side * 0.212f, 0.93f, -0.14f},
                    {side * 0.200f, 0.88f, 0.04f}}, 0.007f, pal.accent);
            // Pressed crease line along the flank, sharper on later gens.
            tube(b, d, new float[][]{
                    {side * 0.196f, 0.985f, -0.30f},
                    {side * 0.214f, 0.962f, -0.12f},
                    {side * 0.196f, 0.905f, 0.06f},
                    {side * 0.152f, 0.862f, 0.16f}},
                    gen >= GEN3 ? 0.005f : 0.007f, MeshBuilder.shade(pal.body, 0.62f));
            tankShroud(b, d, gen, pal, side);
            if (gen == GEN4) {
                // Acoustic amplifier grille on TOP of the tank beside the cap.
                b.boxRot(side * 0.108f, 1.032f, -0.20f, 0.125f, 0.018f, 0.23f,
                        side * 14f, -4f, 0f, pal.black);
                int slats = d.high ? 7 : 4;
                for (int i = 0; i < slats; i++) {
                    float gz = -0.275f + i * (0.15f / Math.max(1, slats - 1));
                    b.boxRot(side * 0.108f, 1.037f, gz, 0.092f, 0.006f, 0.010f,
                            side * 14f, -4f, 0f, pal.dark);
                }
            }
        }

        // Tail unit (body colour), shorter on Gen3/Gen4.
        float tailScale = gen == GEN1 ? 1.0f
                : (gen == GEN2 ? 0.88f : (gen == GEN3 ? 0.84f : 0.86f));
        float[][] tailBase = {
                {0.14f, 0.820f, 0.155f, 0.075f},
                {0.32f, 0.842f, 0.165f, 0.080f},
                {0.52f, 0.878f, 0.140f, 0.070f},
                {0.68f, 0.912f, 0.100f, 0.055f},
                {0.80f, 0.940f, 0.055f, 0.040f},
                {0.845f, 0.947f, 0.026f, 0.028f}};
        float[][] tail = new float[tailBase.length][5];
        for (int i = 0; i < tailBase.length; i++) {
            tail[i][0] = 0.14f + (tailBase[i][0] - 0.14f) * tailScale;
            tail[i][1] = 0f;
            tail[i][2] = tailBase[i][1];
            tail[i][3] = tailBase[i][2];
            tail[i][4] = tailBase[i][3];
        }
        b.setMaterial(MATERIAL_PAINT);
        b.subdividedLoftZ(tail, pal.body, d.rad, 0.68f, d.subdiv, true, true);

        // Stepped seat pad on top of the tail (two-part with a visible
        // step/gap on Gen3/Gen4, one-piece flatter pad on Gen1/Gen2).
        b.setMaterial(MATERIAL_SEAT);
        if (gen >= GEN3) {
            b.subdividedLoftZ(new float[][]{
                    {0.155f, 0f, 0.890f, 0.130f, 0.045f},
                    {0.34f, 0f, 0.915f, 0.138f, 0.048f},
                    {0.47f, 0f, 0.928f, 0.116f, 0.032f}},
                    pal.rubber, d.rad, 0.62f, d.subdiv, true, true);
            b.subdividedLoftZ(new float[][]{
                    {0.52f, 0f, 0.962f, 0.104f, 0.028f},
                    {0.63f, 0f, 0.972f, 0.086f, 0.024f},
                    {0.71f, 0f, 0.972f, 0.062f, 0.020f}},
                    MeshBuilder.shade(pal.rubber, 1.25f), d.rad, 0.62f, d.subdiv, true, true);
        } else b.subdividedLoftZ(new float[][]{
                {0.155f, 0f, 0.882f, 0.132f, 0.034f},
                {0.34f, 0f, 0.905f, 0.140f, 0.038f},
                {0.50f, 0f, 0.932f, 0.115f, 0.032f},
                {0.565f, 0f, 0.962f, 0.100f, 0.030f},
                {0.68f, 0f, 0.968f, 0.078f, 0.024f}},
                pal.rubber, d.rad, 0.62f, d.subdiv, true, true);
        b.setMaterial(0);
        if (d.high) {
            for (int side = -1; side <= 1; side += 2) {
                b.tube(new float[][]{
                        {side * 0.115f, 0.905f, 0.20f},
                        {side * 0.125f, 0.930f, 0.36f},
                        {side * 0.100f, 0.955f, 0.52f}},
                        0.0035f, pal.accent, 5);
            }
        }

        // Tail side panels with accent slash, undertail.
        float[][] panel = {
                {0.30f, 0.855f}, {0.56f, 0.915f}, {0.76f, 0.935f},
                {0.68f, 0.835f}, {0.42f, 0.765f}};
        for (int side = -1; side <= 1; side += 2) {
            b.bevelledExtrudeZY(panel, side * 0.128f, 0.032f, 0.16f,
                    pal.body);
            b.boxRot(side * 0.146f, 0.885f, 0.55f, 0.006f, 0.028f, 0.30f,
                    0f, -12f, 0f, pal.accent);
        }
        rounded(b, d, 0f, 0.815f, 0.60f, 0.16f, 0.065f, 0.45f,
                0f, -10f, 0f, pal.black);

        float tailZ = 0.14f + (0.845f - 0.14f) * tailScale;
        tailLight(b, d, gen, pal, tailZ);
        if (d.high && gen == GEN1) {
            // Diamond LED dot cluster.
            for (int row = -1; row <= 1; row++)
                for (int col = -2; col <= 2; col++) {
                    if (Math.abs(col) + Math.abs(row) > 2) continue;
                    cyl(b, d, col * 0.026f,
                            0.94f + row * 0.028f * TAIL_HEIGHT_SCALE,
                            tailZ + 0.026f, col * 0.026f,
                            0.94f + row * 0.028f * TAIL_HEIGHT_SCALE,
                            tailZ + 0.032f,
                            0.007f * TAIL_HEIGHT_SCALE, 0xFFFF5040);
                }
        }
        numberPlate(b, d, gen, pal, tailZ);
    }

    /**
     * Tank side shrouds / air scoops as sculpted subdivided lofts flanking
     * the tank (not flat extrusions). Gen1 gets the prominent side air
     * scoops over its 14-litre tank: a forward-facing dark intake mouth
     * with a body-colour lip sweeping back into the knee cutout. Later
     * generations get their sharper radiator/tank covers.
     */
    private static void tankShroud(MeshBuilder b, Detail d, int gen, Pal pal,
                                   int side) {
        b.setMaterial(MATERIAL_PAINT);
        float x = side * 0.190f;
        if (gen == GEN1) {
            b.subdividedLoftZ(new float[][]{
                    {-0.475f, side * 0.165f, 0.780f, 0.028f, 0.070f},
                    {-0.410f, x, 0.820f, 0.038f, 0.105f},
                    {-0.300f, side * 0.202f, 0.855f, 0.034f, 0.118f},
                    {-0.180f, side * 0.198f, 0.845f, 0.026f, 0.095f},
                    {-0.070f, side * 0.182f, 0.820f, 0.016f, 0.062f}},
                    pal.body, d.rad, 0.62f, d.subdiv, true, true);
            // Forward intake mouth: dark recessed opening + lip.
            b.ellipsoid(side * 0.190f, 0.815f, -0.455f,
                    0.030f, 0.072f, 0.030f, side * 10f, -8f, 0f, pal.black,
                    Math.max(9, d.ellS * 2 / 3), Math.max(7, d.ellR * 2 / 3));
            tube(b, d, new float[][]{
                    {side * 0.222f, 0.895f, -0.435f},
                    {side * 0.238f, 0.820f, -0.465f},
                    {side * 0.222f, 0.735f, -0.425f}},
                    0.009f, MeshBuilder.shade(pal.body, 1.18f));
            // Scoop crease sweeping back over the flank.
            tube(b, d, new float[][]{
                    {side * 0.230f, 0.885f, -0.400f},
                    {side * 0.238f, 0.870f, -0.250f},
                    {side * 0.222f, 0.835f, -0.110f}},
                    0.005f, MeshBuilder.shade(pal.body, 0.58f));
            return;
        }
        float front = gen == GEN2 ? -0.475f : -0.455f;
        b.subdividedLoftZ(new float[][]{
                {front, side * 0.168f, 0.805f, 0.026f, 0.075f},
                {-0.380f, x, 0.855f, 0.036f, 0.112f},
                {-0.260f, side * 0.200f, 0.885f, 0.032f, 0.105f},
                {-0.150f, side * 0.194f, 0.862f, 0.024f, 0.082f},
                {-0.060f, side * 0.178f, 0.828f, 0.014f, 0.052f}},
                pal.body, d.rad, 0.60f, d.subdiv, true, true);
        // Dark intake mouth at the front of the scoop.
        b.ellipsoid(side * 0.196f, 0.842f, front + 0.018f,
                0.026f, 0.062f, 0.028f, side * 10f, -10f, 0f, pal.black,
                Math.max(9, d.ellS * 2 / 3), Math.max(7, d.ellR * 2 / 3));
        tube(b, d, new float[][]{
                {side * 0.226f, 0.915f, -0.370f},
                {side * 0.234f, 0.900f, -0.230f},
                {side * 0.216f, 0.858f, -0.110f}},
                0.005f, MeshBuilder.shade(pal.body, 0.58f));
    }

    private static void tailLight(MeshBuilder b, Detail d, int gen, Pal pal,
                                  float tailZ) {
        float y = 0.94f;
        // Emitter/pipe vertical offsets and radii scale with the
        // housing height (4/9 of v1.8.2, all generations); cluster
        // x positions scale with the housing width (2/3 of v1.8.4
        // on Gen2-4, Gen1 unchanged).
        float hs = TAIL_HEIGHT_SCALE;
        float ws = tailWidthScale(gen);
        // Housing back + recessed cavity + rim frame; emissive pipes/
        // emitters sit inside, smoked lens shell (lensShells) in front.
        b.setMaterial(MATERIAL_BLACK_PLASTIC);
        b.bevelledExtrudeXY(tailOutline(gen, 1.10f), tailZ - 0.012f,
                0.036f, 0.10f, pal.black);
        b.extrudeXY(tailOutline(gen, 0.96f), tailZ + 0.010f, 0.010f,
                0xFF14060A);
        float[][] rimPts = tailOutline(gen, 1.0f);
        float[][] rim3 = new float[rimPts.length + 1][3];
        for (int i = 0; i <= rimPts.length; i++) {
            float[] q = rimPts[i % rimPts.length];
            rim3[i] = new float[]{q[0], q[1], tailZ + 0.036f};
        }
        tube(b, d, rim3, 0.008f * TAIL_HEIGHT_SCALE,
                MeshBuilder.shade(pal.black, 1.35f));
        float pz = tailZ + 0.028f; // pipe plane, behind lens shell
        b.setMaterial(MATERIAL_EMISSIVE_TAIL);
        if (gen == GEN1) {
            // Diamond LED dot cluster: raised emitters in reflector
            // cups, wide upper row tapering to a lower point.
            float[][] dots = {
                    {0f, 0.048f}, {-0.052f, 0.030f}, {0.052f, 0.030f},
                    {-0.078f, 0.002f}, {0f, 0.006f}, {0.078f, 0.002f},
                    {-0.048f, -0.028f}, {0.048f, -0.028f}, {0f, -0.048f}};
            for (float[] dot : dots) {
                b.setMaterial(MATERIAL_REFLECTOR);
                b.reflectorBowl(dot[0], y + dot[1] * hs, pz - 0.002f,
                        0.016f * hs,
                        0.012f, 1f, pal.chrome, 12, 2);
                b.setMaterial(MATERIAL_EMISSIVE_TAIL);
                ellSmall(b, d, dot[0], y + dot[1] * hs, pz + 0.002f,
                        0.010f, 0.010f * hs, 0.009f, pal.redLens);
            }
        } else if (gen == GEN2) {
            // M light pipe with real tube thickness + dark centre.
            b.lightPipeXY(new float[][]{
                    {-0.096f * ws, y - 0.040f * hs},
                    {-0.104f * ws, y + 0.040f * hs},
                    {-0.052f * ws, y - 0.002f * hs}, {0f, y + 0.032f * hs},
                    {0.052f * ws, y - 0.002f * hs},
                    {0.104f * ws, y + 0.040f * hs},
                    {0.096f * ws, y - 0.040f * hs}},
                    pz, 0.0115f * hs, pal.redLens, d.tube);
            b.lightPipeXY(new float[][]{
                    {-0.096f * ws, y - 0.040f * hs},
                    {-0.040f * ws, y - 0.040f * hs},
                    {0f, y - 0.010f * hs}, {0.040f * ws, y - 0.040f * hs},
                    {0.096f * ws, y - 0.040f * hs}},
                    pz - 0.006f, 0.008f * hs,
                    MeshBuilder.shade(pal.redLens, 0.8f),
                    d.tube);
        } else if (gen == GEN3) {
            // Y light pipe: broad arms, slim stem.
            b.lightPipeXY(new float[][]{
                    {-0.092f * ws, y + 0.052f * hs},
                    {-0.048f * ws, y + 0.018f * hs},
                    {0f, y - 0.002f * hs}, {0.048f * ws, y + 0.018f * hs},
                    {0.092f * ws, y + 0.052f * hs}},
                    pz, 0.0125f * hs, pal.redLens, d.tube);
            b.lightPipeXY(new float[][]{
                    {0f, y + 0.004f * hs}, {0f, y - 0.052f * hs}},
                    pz, 0.0125f * hs, pal.redLens, d.tube);
        } else {
            // Twin-tier bars as thick pipes over reflector backing.
            b.setMaterial(MATERIAL_REFLECTOR);
            b.extrudeXY(new float[][]{
                    {-0.108f * ws, y + 0.012f * hs},
                    {0.108f * ws, y + 0.012f * hs},
                    {0.116f * ws, y + 0.044f * hs},
                    {-0.116f * ws, y + 0.044f * hs}},
                    pz - 0.010f, 0.008f, MeshBuilder.shade(pal.chrome, 0.7f));
            b.extrudeXY(new float[][]{
                    {-0.078f * ws, y - 0.044f * hs},
                    {0.078f * ws, y - 0.044f * hs},
                    {0.088f * ws, y - 0.014f * hs},
                    {-0.088f * ws, y - 0.014f * hs}},
                    pz - 0.010f, 0.008f, MeshBuilder.shade(pal.chrome, 0.7f));
            b.setMaterial(MATERIAL_EMISSIVE_TAIL);
            b.lightPipeXY(new float[][]{
                    {-0.104f * ws, y + 0.028f * hs}, {0f, y + 0.032f * hs},
                    {0.104f * ws, y + 0.028f * hs}},
                    pz, 0.011f * hs, pal.redLens, d.tube);
            b.lightPipeXY(new float[][]{
                    {-0.074f * ws, y - 0.029f * hs}, {0f, y - 0.026f * hs},
                    {0.074f * ws, y - 0.029f * hs}},
                    pz, 0.011f * hs, pal.redLens, d.tube);
        }
        b.setMaterial(0);
    }

    /**
     * Rear fender + number-plate holder. Short, tapered and rounded
     * at the end (inverted-trapezoid outlines, following the tail and
     * tyre curve) instead of the old long rectangular flap. Gen1
     * hangs from the tail; Gen2+ keep the swingarm-mounted arm.
     */
    private static void numberPlate(MeshBuilder b, Detail d, int gen, Pal pal,
                                    float tailZ) {
        b.setMaterial(MATERIAL_BLACK_PLASTIC);
        float pz = gen >= GEN2 ? 0.895f : tailZ + 0.045f;
        if (gen >= GEN2) {
            tube(b, d, new float[][]{
                    {0.09f, 0.34f, 0.72f}, {0.055f, 0.58f, 0.855f},
                    {0f, 0.735f, 0.885f}}, 0.013f, pal.dark);
        } else {
            // Tapered support blade under the tail, rounded profile.
            b.bevelledExtrudeZY(new float[][]{
                    {tailZ - 0.10f, 0.845f}, {tailZ + 0.035f, 0.800f},
                    {pz + 0.005f, 0.700f}, {pz - 0.045f, 0.690f},
                    {tailZ - 0.085f, 0.780f}},
                    0f, 0.052f, 0.22f, pal.black);
        }
        // Fender flap behind/below the plate: short, tapering to a
        // rounded lower end that hugs the tyre curve.
        b.bevelledExtrudeXY(roundedTrapezoid(0f, 0.685f, 0.098f, 0.062f,
                0.085f, 0.034f), pz - 0.016f, 0.014f, 0.12f, pal.black);
        // Plate backing + plate: inverted trapezoids, rounded corners.
        b.bevelledExtrudeXY(roundedTrapezoid(0f, 0.728f, 0.102f, 0.084f,
                0.060f, 0.018f), pz - 0.006f, 0.010f, 0.10f, pal.black);
        b.setMaterial(0);
        b.extrudeXY(roundedTrapezoid(0f, 0.728f, 0.091f, 0.075f,
                0.051f, 0.014f), pz + 0.002f, 0.006f, 0xFFF4F4F0);
        // Plate lamp housing, small and rounded.
        b.setMaterial(MATERIAL_BLACK_PLASTIC);
        b.bevelledExtrudeXY(roundedTrapezoid(0f, 0.798f, 0.034f, 0.028f,
                0.013f, 0.010f), pz - 0.008f, 0.026f, 0.15f, pal.black);
        // Reflector on the rounded fender tip, trapezoidal too.
        b.setMaterial(MATERIAL_EMISSIVE_TAIL);
        b.extrudeXY(roundedTrapezoid(0f, 0.628f, 0.030f, 0.024f,
                0.010f, 0.008f), pz - 0.006f, 0.010f, pal.redLens);
        b.setMaterial(0);
    }

    // ------------------------------------------------------- radiator and belly

    private static void radiatorAndBelly(MeshBuilder b, Detail d, int gen, Pal pal) {
        b.setMaterial(MATERIAL_BLACK_PLASTIC);
        // Curved radiator core with a dense fin stack: horizontal fin
        // rows plus vertical tubes, framed by rounded side tanks.
        rounded(b, d, 0f, 0.63f, -0.355f, 0.335f, 0.325f, 0.060f,
                0f, -8f, 0f, pal.black);
        rounded(b, d, 0f, 0.63f, -0.388f, 0.300f, 0.290f, 0.016f,
                0f, -8f, 0f, 0xFF2E3236);
        int finRows = d.high ? 22 : 9;
        for (int i = 0; i < finRows; i++) {
            float y = 0.495f + i * (0.27f / Math.max(1, finRows - 1));
            b.boxRot(0f, y, -0.397f - (y - 0.63f) * 0.14f,
                    0.288f, 0.0035f, 0.009f, 0f, -8f, 0f,
                    MeshBuilder.shade(pal.steel, 0.52f));
        }
        int finCols = d.high ? 27 : 11;
        for (int i = 0; i < finCols; i++) {
            float x = -0.138f + i * (0.276f / Math.max(1, finCols - 1));
            b.boxRot(x, 0.63f, -0.398f, 0.0032f, 0.278f, 0.008f,
                    0f, -8f, 0f, MeshBuilder.shade(pal.steel, 0.42f));
        }
        for (int side = -1; side <= 1; side += 2) {
            rounded(b, d, side * 0.192f, 0.63f, -0.355f,
                    0.040f, 0.365f, 0.082f, 0f, -8f, 0f,
                    gen == GEN1 ? pal.dark : pal.body);
            // Hose stubs + clamps on each tank.
            cyl(b, d, side * 0.170f, 0.765f, -0.340f,
                    side * 0.190f, 0.745f, -0.300f, 0.021f, pal.dark);
            cyl(b, d, side * 0.178f, 0.758f, -0.322f,
                    side * 0.186f, 0.750f, -0.308f, 0.024f, pal.steel);
        }
        // Fan behind the core and coolant hoses.
        cyl(b, d, 0f, 0.63f, -0.335f, 0f, 0.63f, -0.310f, 0.105f, pal.dark);
        if (d.high) {
            for (int i = 0; i < 7; i++) {
                float a = (float) Math.toRadians(i * 51.4f);
                b.boxRot(0.058f * (float) Math.cos(a),
                        0.63f + 0.058f * (float) Math.sin(a), -0.322f,
                        0.085f, 0.030f, 0.006f, 0f, 0f,
                        (float) Math.toDegrees(a) + 24f, pal.black);
            }
        }
        tube(b, d, new float[][]{
                {0.145f, 0.76f, -0.34f}, {0.175f, 0.67f, -0.23f},
                {0.155f, 0.58f, -0.12f}}, 0.020f, pal.rubber);
        tube(b, d, new float[][]{
                {-0.145f, 0.52f, -0.34f}, {-0.17f, 0.46f, -0.22f},
                {-0.15f, 0.44f, -0.10f}}, 0.018f, pal.rubber);
        cyl(b, d, 0.16f, 0.795f, -0.35f, 0.185f, 0.82f, -0.35f, 0.018f, pal.black);

        // Under-engine belly pan (small on Gen1, fuller later).
        float bellyW = gen == GEN1 ? 0.70f : 0.88f;
        b.subdividedLoftZ(new float[][]{
                {-0.34f, 0f, 0.270f, 0.115f * bellyW, 0.070f},
                {-0.15f, 0f, 0.230f, 0.155f * bellyW, 0.075f},
                {0.10f, 0f, 0.225f, 0.160f * bellyW, 0.070f},
                {0.30f, 0f, 0.250f, 0.130f * bellyW, 0.060f}},
                pal.dark, d.rad, 0.70f, d.subdiv, true, true);
        for (int side = -1; side <= 1; side += 2) {
            b.boxRot(side * 0.158f * bellyW, 0.245f, -0.02f,
                    0.008f, 0.035f, 0.34f, 0f, 0f, 0f, pal.accent);
        }
        // Horn under the headlight.
        cyl(b, d, 0.07f, 0.76f, -0.44f, 0.07f, 0.76f, -0.475f, 0.042f, pal.black);
    }

    /** Front fender front-tip width as a fraction of full width: the
     *  rounded, tapered nose instead of a squared-off edge. */
    public static final float FRONT_FENDER_TIP_SCALE = 0.30f;

    /** Front fender arc angles {rear, front} in degrees (0 = top of
     *  wheel, positive toward the front), per generation length. */
    public static float[] frontFenderAngles(int gen) {
        gen = clampGen(gen);
        if (gen == GEN1) return new float[]{-24f, 42f};
        if (gen == GEN2) return new float[]{-25f, 45f};
        if (gen == GEN3) return new float[]{-23f, 43f};
        return new float[]{-24f, 46f};
    }

    // ---------------------------------------------------------------- front end

    private static void frontEnd(MeshBuilder b, Detail d, int gen, Pal pal) {
        for (int side = -1; side <= 1; side += 2) {
            float x = side * 0.085f;
            // Upside-down forks: fat colourway outer tube clamped in the
            // triple clamps (gold on Gen1 Deep Armour/Blazing Orange),
            // polished chrome inner stanchion sliding below it, black
            // axle lug with pinch bolts at the bottom.
            b.cylinderBetween(x, 1.035f, -0.443f, x, 0.665f, -0.581f,
                    0.027f, 0.029f, pal.forkOuter, d.cyl, true);
            // Fork cap + preload adjuster on top of the outer tube.
            cyl(b, d, x, 1.035f, -0.443f, x, 1.058f, -0.434f, 0.023f, pal.dark);
            cyl(b, d, x, 1.056f, -0.435f, x, 1.070f, -0.429f, 0.010f,
                    pal.forkOuter == 0xFFC9A227 ? 0xFFC9A227 : pal.steel);
            // Dust seal where the stanchion leaves the outer tube.
            cyl(b, d, x, 0.675f, -0.577f, x, 0.645f, -0.589f, 0.030f, pal.black);
            b.setMaterial(MATERIAL_ANISO_FORK);
            cyl(b, d, x, 0.655f, -0.585f, x, 0.345f, -0.706f, 0.020f, pal.chrome);
            b.setMaterial(0);
            // Axle lug / caliper mount casting.
            rounded(b, d, x, 0.345f, -0.700f, 0.052f, 0.105f, 0.085f,
                    0f, 21f, 0f, pal.dark);
            cyl(b, d, x, 0.31f, -0.72f, side * 0.118f, 0.31f, -0.72f,
                    0.019f, pal.steel);
            if (d.high) {
                b.cylinderBetween(side * 0.112f, 0.360f, -0.685f,
                        side * 0.124f, 0.360f, -0.685f, 0.007f, 0.007f,
                        pal.steel, 6, true);
                b.cylinderBetween(side * 0.112f, 0.330f, -0.665f,
                        side * 0.124f, 0.330f, -0.665f, 0.007f, 0.007f,
                        pal.steel, 6, true);
            }
            // Sculpted fork guard wrapping the stanchion front.
            b.subdividedLoftZ(new float[][]{
                    {-0.715f, x, 0.360f, 0.030f, 0.045f},
                    {-0.680f, x, 0.500f, 0.034f, 0.085f},
                    {-0.630f, x, 0.620f, 0.030f, 0.060f}},
                    gen == GEN1 ? pal.black : pal.body,
                    d.rad, 0.62f, d.subdiv, true, true);
        }
        cyl(b, d, -0.115f, 0.31f, -0.72f, 0.115f, 0.31f, -0.72f, 0.015f, pal.steel);

        // Triple clamps and steering stem nut.
        rounded(b, d, 0f, 0.905f, -0.502f, 0.25f, 0.052f, 0.12f,
                0f, 21f, 0f, pal.dark);
        rounded(b, d, 0f, 1.012f, -0.457f, 0.26f, 0.044f, 0.13f,
                0f, 21f, 0f, MeshBuilder.shade(pal.frame, 0.8f));
        cyl(b, d, 0f, 1.02f, -0.452f, 0f, 1.055f, -0.438f, 0.020f, pal.steel);

        handlebar(b, d, gen, pal);
        mirrors(b, d, gen, pal);
        cluster(b, d, gen, pal);
        headlight(b, d, gen, pal);

        // Front fender with accent centre stripe: sculpted shell whose
        // front end tapers to a rounded tip following the tyre curve
        // (no squared-off front edge), per-gen length/colour accents.
        float[] fender = frontFenderAngles(gen);
        b.setMaterial(MATERIAL_PAINT);
        b.arcPanelTapered(0.31f, -0.72f, 0.338f, 0.150f, 0.012f,
                fender[0], fender[1], Math.max(d.arc, 14), pal.body,
                0.72f, FRONT_FENDER_TIP_SCALE);
        b.arcPanelTapered(0.31f, -0.72f, 0.346f, 0.050f, 0.006f,
                fender[0] + 8f, fender[1] - 8f,
                Math.max(6, d.arc * 2 / 3), pal.accent,
                0.80f, 0.45f);
        for (int side = -1; side <= 1; side += 2) {
            b.boxRot(side * 0.088f, 0.47f, -0.60f, 0.012f, 0.20f, 0.09f,
                    0f, 21f, 0f, pal.body);
        }

        // Twin front discs, carriers, calipers and hoses.
        for (int side = -1; side <= 1; side += 2) {
            float x = side * 0.068f;
            b.setMaterial(MATERIAL_ANISO_DISC);
            b.latheX(new float[][]{
                    {x - 0.003f, 0.105f}, {x - 0.003f, 0.160f},
                    {x + 0.003f, 0.160f}, {x + 0.003f, 0.105f}},
                    0.31f, -0.72f, pal.steel, d.lathe, true);
            float xc = side * 0.064f;
            b.latheX(new float[][]{
                    {xc - 0.004f, 0.055f}, {xc - 0.004f, 0.108f},
                    {xc + 0.004f, 0.108f}, {xc + 0.004f, 0.055f}},
                    0.31f, -0.72f, pal.dark, d.lathe, true);
            if (d.high) {
                // Two staggered rings of drilled holes + swept slots.
                for (int ring = 0; ring < 2; ring++) {
                    int holes = ring == 0 ? 18 : 14;
                    float rr = ring == 0 ? 0.144f : 0.124f;
                    for (int i = 0; i < holes; i++) {
                        float a = (float) (2.0 * Math.PI * i / holes
                                + ring * 0.17f);
                        float py = 0.31f + rr * (float) Math.cos(a);
                        float pz = -0.72f + rr * (float) Math.sin(a);
                        b.cylinderBetween(x - 0.005f, py, pz, x + 0.005f, py, pz,
                                0.0052f, 0.0052f, pal.black, 8, true);
                    }
                }
                for (int i = 0; i < 9; i++) {
                    float aDeg = i * 40f + 12f;
                    float a = (float) Math.toRadians(aDeg);
                    b.boxRot(x, 0.31f + 0.134f * (float) Math.cos(a),
                            -0.72f + 0.134f * (float) Math.sin(a),
                            0.009f, 0.008f, 0.030f, 0f, aDeg + 24f, 0f, pal.black);
                }
                // Floating-disc bobbins + carrier arms/bolts.
                boltRingX(b, xc + side * 0.004f, 0.31f, -0.72f,
                        0.104f, 10, pal.chrome);
                boltRingX(b, xc + side * 0.004f, 0.31f, -0.72f,
                        0.068f, 6, pal.steel);
                for (int i = 0; i < 5; i++) {
                    float aDeg = i * 72f + 20f;
                    float a = (float) Math.toRadians(aDeg);
                    b.boxRot(xc, 0.31f + 0.082f * (float) Math.cos(a),
                            -0.72f + 0.082f * (float) Math.sin(a),
                            0.010f, 0.062f, 0.034f, 0f, aDeg, 0f,
                            MeshBuilder.shade(pal.dark, 1.35f));
                }
            }
            b.setMaterial(MATERIAL_CAST_ALLOY);
            // Radial-mount caliper behind the fork leg: rounded casting,
            // piston caps, pad window, bridge bolts and banjo fitting.
            rounded(b, d, side * 0.078f, 0.385f, -0.605f,
                    0.050f, 0.122f, 0.078f, 0f, 24f, 0f, pal.caliper);
            b.boxRot(side * 0.104f, 0.385f, -0.605f, 0.004f, 0.07f, 0.04f,
                    0f, 24f, 0f, pal.accent);
            if (d.high) {
                for (int i = 0; i < 4; i++) {
                    float py = 0.348f + i * 0.025f;
                    float pz = -0.620f + i * 0.010f;
                    b.cylinderBetween(side * 0.100f, py, pz,
                            side * 0.108f, py, pz, 0.0085f, 0.0085f,
                            pal.chrome, 12, true);
                }
                b.boxRot(side * 0.105f, 0.402f, -0.588f,
                        0.004f, 0.030f, 0.052f, 0f, 24f, 0f, pal.black);
                cyl(b, d, side * 0.082f, 0.448f, -0.580f,
                        side * 0.082f, 0.462f, -0.572f, 0.009f, pal.steel);
            }
            tube(b, d, new float[][]{
                    {side * 0.078f, 0.44f, -0.59f},
                    {side * 0.09f, 0.66f, -0.56f},
                    {side * 0.07f, 0.92f, -0.47f}}, 0.006f, pal.rubber);
        }
    }

    private static void handlebar(MeshBuilder b, Detail d, int gen, Pal pal) {
        for (int side = -1; side <= 1; side += 2) {
            b.box(side * 0.055f, 1.042f, -0.442f, 0.035f, 0.045f, 0.045f, pal.dark);
        }
        tube(b, d, new float[][]{
                {-0.345f, 1.065f, -0.335f}, {-0.30f, 1.075f, -0.375f},
                {-0.20f, 1.070f, -0.420f}, {-0.08f, 1.060f, -0.445f},
                {0.08f, 1.060f, -0.445f}, {0.20f, 1.070f, -0.420f},
                {0.30f, 1.075f, -0.375f}, {0.345f, 1.065f, -0.335f}},
                0.014f, gen == GEN1 ? pal.steel : pal.dark);

        for (int side = -1; side <= 1; side += 2) {
            float sx = side;
            // Grip, flange and bar-end weight.
            cyl(b, d, sx * 0.285f, 1.073f, -0.378f,
                    sx * 0.355f, 1.063f, -0.330f, 0.019f, pal.rubber);
            cyl(b, d, sx * 0.282f, 1.074f, -0.380f,
                    sx * 0.290f, 1.073f, -0.376f, 0.027f, pal.rubber);
            cyl(b, d, sx * 0.355f, 1.063f, -0.330f,
                    sx * 0.375f, 1.060f, -0.318f, 0.016f, pal.dark);
            // Switch cube and lever perch.
            b.boxRot(sx * 0.255f, 1.075f, -0.395f, 0.045f, 0.045f, 0.05f,
                    sx * -18f, 0f, 0f, pal.black);
            b.boxRot(sx * 0.235f, 1.078f, -0.405f, 0.05f, 0.04f, 0.045f,
                    sx * -18f, 0f, 0f, pal.dark);
            // Lever blade reaching out and forward.
            b.boxRot(sx * 0.30f, 1.058f, -0.435f, 0.17f, 0.007f, 0.024f,
                    sx * -22f, 0f, sx * 4f, pal.chrome);
            // Cables dropping to the headstock.
            tube(b, d, new float[][]{
                    {sx * 0.24f, 1.06f, -0.41f},
                    {sx * 0.16f, 0.99f, -0.46f},
                    {sx * 0.07f, 0.90f, -0.47f}}, 0.005f, pal.rubber);
        }
        // Front brake master cylinder and reservoir (right side).
        b.boxRot(0.205f, 1.092f, -0.408f, 0.075f, 0.042f, 0.05f,
                -18f, 0f, 0f, pal.dark);
        b.cylinderBetween(0.20f, 1.115f, -0.405f, 0.20f, 1.145f, -0.405f,
                0.021f, 0.021f,
                MeshBuilder.withAlpha(0xFFC8B98A, 200), d.cyl, true);
    }

    /** Mirror head outline (right side, tip outboard), bike-local XY offsets
     *  from the mirror centre. Single source of truth for housing, plain
     *  third-person glass and the shaped cockpit reflection. Per Justin
     *  (v1.7) every generation uses the Gen2 sharper/swept shape; only the
     *  stalk mounting centre stays generation-specific. */
    private static float[][] mirrorHeadShapeRaw(int gen) {
        clampGen(gen);
        return new float[][]{{-0.070f, -0.030f}, {-0.050f, 0.045f},
                {0.000f, 0.065f}, {0.085f, 0.035f}, {0.090f, -0.015f},
                {0.020f, -0.050f}};
    }

    /** Head outline at realistic scale (v1.4 mirrors read oversized). */
    public static float[][] mirrorHeadShape(int gen) {
        float[][] raw = mirrorHeadShapeRaw(gen);
        float[][] out = new float[raw.length][2];
        for (int i = 0; i < raw.length; i++) {
            out[i][0] = raw[i][0] * 0.80f;
            out[i][1] = raw[i][1] * 0.80f;
        }
        return out;
    }

    /** Mirror centre (x magnitude, y) in bike-local coordinates. */
    public static float[] mirrorCentre(int gen) {
        gen = clampGen(gen);
        if (gen == GEN1) return new float[]{0.345f, 1.245f};
        if (gen == GEN2) return new float[]{0.355f, 1.235f};
        if (gen == GEN3) return new float[]{0.340f, 1.220f};
        return new float[]{0.365f, 1.205f};
    }

    public static final float MIRROR_GLASS_SCALE = 0.82f;

    /** Shaped mirror-glass outline in bike-local XY for one side
     *  (side -1 left, +1 right): head shape scaled inside the housing. */
    public static float[][] mirrorGlassOutline(int gen, int side) {
        float[][] shape = mirrorHeadShape(gen);
        float[] c = mirrorCentre(gen);
        float[][] out = new float[shape.length][2];
        for (int i = 0; i < shape.length; i++) {
            out[i][0] = side * c[0] + side * shape[i][0] * MIRROR_GLASS_SCALE;
            out[i][1] = c[1] + shape[i][1] * MIRROR_GLASS_SCALE;
        }
        return out;
    }

    private static void mirrors(MeshBuilder b, Detail d, int gen, Pal pal) {
        float[][] shape = mirrorHeadShape(gen);
        float[] centre = mirrorCentre(gen);
        float cx = centre[0];
        float cy = centre[1];
        for (int side = -1; side <= 1; side += 2) {
            // Rubber boot at the stalk base.
            cyl(b, d, side * 0.235f, 1.078f, -0.398f,
                    side * 0.252f, 1.108f, -0.398f, 0.016f, pal.rubber);
            // Bent stalk from the bar.
            tube(b, d, new float[][]{
                    {side * 0.235f, 1.082f, -0.398f},
                    {side * 0.295f, 1.150f, -0.398f},
                    {side * (cx - 0.035f), cy - 0.045f, -0.390f}},
                    0.009f, pal.black);
            float[][] head = new float[shape.length][2];
            float[][] glass = new float[shape.length][2];
            for (int i = 0; i < shape.length; i++) {
                head[i][0] = side * cx + side * shape[i][0];
                head[i][1] = cy + shape[i][1];
                glass[i][0] = side * cx + side * shape[i][0] * MIRROR_GLASS_SCALE;
                glass[i][1] = cy + shape[i][1] * MIRROR_GLASS_SCALE;
            }
            b.bevelledExtrudeXY(head, -0.385f, 0.030f, 0.14f, pal.black);
            // Glass on the rear face, facing the rider.
            b.bevelledExtrudeXY(glass, -0.368f, 0.006f, 0.10f, 0xFFB9CBD4);
        }
    }

    private static void cluster(MeshBuilder b, Detail d, int gen, Pal pal) {
        // Generation-correct housings/screens (reference cluster chart):
        // Gen1 small asymmetric offset LCD left of centre; v1.9.7 Gen2
        // identical housing/screen to Gen1, colours inverted (Justin);
        // Gen3 compact 3.5in TFT, Gen4 wide 5in TFT. Screen faces carry
        // generation-specific UI blocks so the cockpit reads correctly.
        float cx, w, h;
        if (gen == GEN1 || gen == GEN2) { cx = -0.072f; w = 0.145f; h = 0.088f * GEN1_CLUSTER_HEIGHT_SCALE; }
        else if (gen == GEN3) { cx = 0f; w = 0.140f; h = 0.096f; }
        else { cx = 0f; w = 0.235f; h = 0.122f; }
        float cy = 1.088f, cz = -0.475f, pitch = -26f;
        tube(b, d, new float[][]{{cx, 1.028f, -0.452f}, {cx, cy - 0.035f, cz + 0.012f}},
                0.012f, pal.dark);
        // Housing: shaped face plate extruded, deeper at the bottom edge.
        float hw = w / 2, hh = h / 2;
        float[][] face;
        if (gen == GEN1 || gen == GEN2) face = new float[][]{
                {cx - hw, cy - hh * 0.62f}, {cx - hw * 0.80f, cy + hh},
                {cx + hw * 0.45f, cy + hh}, {cx + hw, cy + hh * 0.30f},
                {cx + hw * 0.82f, cy - hh}, {cx - hw * 0.40f, cy - hh}};
        else face = new float[][]{
                {cx - hw, cy - hh * 0.80f}, {cx - hw, cy + hh * 0.80f},
                {cx - hw * 0.88f, cy + hh}, {cx + hw * 0.88f, cy + hh},
                {cx + hw, cy + hh * 0.80f}, {cx + hw, cy - hh * 0.80f},
                {cx + hw * 0.88f, cy - hh}, {cx - hw * 0.88f, cy - hh}};
        b.bevelledExtrudeXY(face, cz, 0.040f, 0.10f, pal.black);
        // Recessed screen behind a raised bezel frame (chart housings):
        // live animated face texture sits in the recess, bezel proud.
        float ny = 0.438f, nz = 0.899f; // pitch normal
        int screen = gen == GEN1 ? 0xFFD8DEDA : 0xFF0C1116;
        if (gen != GEN1 && gen != GEN2) // Gen1/2 face irregular-masked
            b.boxRot(cx, cy + ny * 0.040f, cz + nz * 0.040f, w * 0.92f,
                    h * 0.84f, 0.005f, 0f, pitch, 0f, screen);
        if (!d.high) return;
        // Bezel frame tube following the housing outline, tilted.
        float[][] bez = new float[face.length + 1][3];
        for (int i = 0; i <= face.length; i++) {
            float[] pt = face[i % face.length];
            float dx = cx + (pt[0] - cx) * 0.96f;
            float dy = (pt[1] - cy) * 0.94f;
            bez[i] = new float[]{dx,
                    cy + dy * 0.899f + ny * 0.052f,
                    cz - dy * 0.438f + nz * 0.052f};
        }
        b.setMaterial(MATERIAL_BLACK_PLASTIC);
        tube(b, d, bez, 0.0042f, pal.dark);
        // Mount bolts + stalk clamp.
        cyl(b, d, cx - w * 0.30f, cy - hh - 0.012f, cz + 0.018f,
                cx - w * 0.30f, cy - hh - 0.012f, cz + 0.034f,
                0.007f, pal.chrome);
        cyl(b, d, cx + w * 0.30f, cy - hh - 0.012f, cz + 0.018f,
                cx + w * 0.30f, cy - hh - 0.012f, cz + 0.034f,
                0.007f, pal.chrome);
        // Rubber select/reset buttons under Gen1/Gen2 LCDs (chart).
        if (gen <= GEN2) {
            for (int i = -1; i <= 1; i += 2) {
                b.boxRot(cx + i * w * 0.18f, cy - hh - 0.004f, cz + 0.030f,
                        0.030f, 0.011f, 0.010f, 0f, pitch, 0f, pal.rubber);
            }
        }
        // Switchgear context: left switch cube + kill switch right.
        b.boxRot(-0.255f, 1.095f, -0.398f, 0.045f, 0.040f, 0.045f,
                0f, 0f, 0f, pal.black);
        b.boxRot(0.255f, 1.095f, -0.398f, 0.045f, 0.040f, 0.045f,
                0f, 0f, 0f, pal.black);
        b.boxRot(0.255f, 1.120f, -0.398f, 0.020f, 0.008f, 0.024f,
                0f, 0f, 0f, 0xFFC81E14);
    }

    /** Recessed projector: barrel, reflector bowl, LED emitter, lens cap. */
    private static void projector(MeshBuilder b, Detail d, Pal pal,
                                  float x, float y, float r) {
        b.setMaterial(MATERIAL_BLACK_PLASTIC);
        cyl(b, d, x, y, -0.638f, x, y, -0.572f, r, pal.dark);
        b.setMaterial(MATERIAL_REFLECTOR);
        b.reflectorBowl(x, y, -0.634f, r * 0.92f, 0.038f, -1f,
                pal.chrome, d.high ? 24 : 14, d.high ? 5 : 3);
        b.setMaterial(MATERIAL_EMISSIVE_HEADLIGHT);
        // LED emitter blocks at the bowl focus.
        b.boxRot(x - r * 0.30f, y, -0.612f, r * 0.42f, r * 0.42f, 0.016f,
                0f, 0f, 0f, 0xFFFFF6D8);
        b.boxRot(x + r * 0.30f, y, -0.612f, r * 0.42f, r * 0.42f, 0.016f,
                0f, 0f, 0f, 0xFFFFF6D8);
        // Convex projector lens cap proud of the bowl, inside the
        // outer lens shell.
        ellSmall(b, d, x, y, -0.640f, r * 0.72f, r * 0.72f, 0.020f,
                0xFFEAF4FF);
        b.setMaterial(MATERIAL_BLACK_PLASTIC);
    }

    private static void headlight(MeshBuilder cowl, Detail d, int gen,
                                  Pal pal) {
        if (gen == GEN4) {
            gen4Headlight(cowl, d, pal);
            return;
        }
        // Mount brackets (unscaled) re-aimed at the smaller housing.
        cowl.setMaterial(MATERIAL_BLACK_PLASTIC);
        for (int side = -1; side <= 1; side += 2) {
            tube(cowl, d, new float[][]{
                    {side * 0.085f, 0.94f, -0.515f},
                    {side * headlightWidth(gen) * 0.425f,
                            headlightCentreY(gen), -0.530f}},
                    0.010f, pal.dark);
        }
        // The lamp assembly is built at v1.8.5 coordinates into a
        // temp builder, then appended uniformly scaled to 2/3
        // about the centre anchor (HEADLIGHT_SCALE). Cowl cheeks,
        // brow panel and flyscreen go to the cowl builder unscaled.
        MeshBuilder b = new MeshBuilder(8192, 24576);
        b.setMaterial(MATERIAL_BLACK_PLASTIC);
        int drl = 0xFFEAF6FF;
        float[][] shell = previousHeadlightOutline(gen);
        // Housing back + recessed dark cavity at the lens plane:
        // internals sit ~55 mm behind the lens, not on it. The black
        // rim ring tube in front of the internals is Gen1 only;
        // Justin (v1.8.5) asked for it removed on Gen2-4, leaving
        // housing/projectors/DRLs/emitters/winglets unchanged (the
        // housing and cavity are already closed, no holes exposed).
        b.bevelledExtrudeXY(shell, -0.520f, 0.110f, 0.09f, pal.black);
        b.extrudeXY(scaleOutline(shell, 0.93f), -0.578f, 0.012f,
                0xFF0C0E11);
        b.setMaterial(MATERIAL_BLACK_PLASTIC);
        if (headlightRingPresent(gen)) {
            float[][] rimPts = scaleOutline(shell, 0.965f);
            float[][] rim3 = new float[rimPts.length + 1][3];
            for (int i = 0; i <= rimPts.length; i++) {
                float[] q = rimPts[i % rimPts.length];
                rim3[i] = new float[]{q[0], q[1], -0.640f};
            }
            tube(b, d, rim3, 0.011f, pal.black);
        }
        if (gen == GEN1) {
            // Single angular halogen shield: big faceted reflector
            // bowl, central bulb, pilot light, body brow, flyscreen.
            b.setMaterial(MATERIAL_REFLECTOR);
            b.reflectorBowl(0f, 0.905f, -0.632f, 0.088f, 0.048f, -1f,
                    pal.chrome, d.high ? 28 : 16, d.high ? 6 : 3);
            for (int side = -1; side <= 1; side += 2)
                for (int i = 0; i < 3; i++)
                    b.boxRot(side * (0.045f + i * 0.028f), 0.905f,
                            -0.618f - i * 0.004f, 0.020f, 0.100f, 0.010f,
                            side * (10f + i * 9f), -8f, 0f,
                            MeshBuilder.shade(pal.chrome, 0.88f + i * 0.07f));
            b.setMaterial(MATERIAL_EMISSIVE_HEADLIGHT);
            ellSmall(b, d, 0f, 0.905f, -0.622f, 0.023f, 0.023f, 0.026f,
                    0xFFFFF2CC);
            cyl(b, d, 0f, 0.905f, -0.612f, 0f, 0.905f, -0.578f, 0.010f,
                    pal.steel);
            ellSmall(b, d, 0f, 0.962f, -0.626f, 0.011f, 0.011f, 0.012f, drl);
            // Brow panel (flat box above lamp) at 2/3 size about its
            // centre (v1.8.7); flyscreen unchanged.
            cowl.setMaterial(MATERIAL_PAINT);
            float[] brow1 = browPanelSize(gen);
            cowl.boxRot(0f, 1.002f, -0.545f, brow1[0], brow1[1], brow1[2],
                    0f, -14f, 0f, pal.body);
            cowl.setMaterial(MATERIAL_BLACK_PLASTIC);
            cowl.shieldPatch(0f, 1.058f, -0.522f, 0.112f, 0.078f,
                    0.016f, 0.22f, 0.10f, 0.085f,
                    MeshBuilder.withAlpha(0xFF20262C, 150),
                    d.high ? 16 : 8, d.high ? 10 : 6);
        } else if (gen == GEN2) {
            // v1.9.33 rework from Justin's reference photos: wide
            // angular black mask covering the forks, twin slanted
            // eyes (uniform height inner-to-outer since v1.9.34,
            // no taper; tilted into a gentle V since v1.9.35,
            // inner ends lower, V steepened and eyes moved
            // closer together v1.9.37, again v1.9.38) with recessed projectors, a ribbed
            // DRL strip under each eye, a bolted central nose/brow
            // panel pointed between the eyes, and lower side
            // winglet fins. Prior directions kept: assembly at
            // 2/3 size, no flat front lens piece, no black ring,
            // and the v1.8.7 grey brow arches + 3+3 grey circles
            // stay removed (the straight lower DRL strip and nose
            // bolts are the reference parts, not those).
            for (int side = -1; side <= 1; side += 2) {
                float[][] eye = gen2EyeOutline(side);
                // Recessed smoked eye cavity + reflector
                // facets; no flat shell in front (v1.8.4).
                b.setMaterial(MATERIAL_BLACK_PLASTIC);
                // Bezel rim so the eye shape reads
                // against the black mask, smoked cavity inside.
                b.bevelledExtrudeXY(scaleOutline(eye, 1.07f),
                        -0.612f, 0.046f, 0.06f, 0xFF2E333A);
                b.bevelledExtrudeXY(eye, -0.606f, 0.052f, 0.06f,
                        0xFF101317);
                b.setMaterial(MATERIAL_REFLECTOR);
                // Smoked reflector panel recessed
                // behind the projector/slats (not a flat shell
                // in front of the internals, v1.8.4).
                b.extrudeXY(scaleOutline(eye, 0.92f), -0.634f,
                        0.008f, MeshBuilder.shade(pal.chrome, 0.72f));
                // Reflector slats: uniform height, centres on
                // the V-tilted eye centreline (v1.9.35; steeper
                // V and 12mm closer to centre v1.9.37,
                // same increment again v1.9.38).
                for (int i = 0; i < 3; i++) {
                    b.boxRot(side * (0.038f + i * 0.052f),
                            0.892f + i * 0.0136f, -0.640f,
                            0.016f, 0.070f, 0.008f,
                            0f, 0f, side * 14f,
                            MeshBuilder.shade(pal.chrome,
                                    0.62f + i * 0.14f));
                }
                // Main projector + smaller outer LED block,
                // centred on the V-tilted eye centreline.
                projector(b, d, pal, side * 0.084f, 0.904f, 0.041f);
                b.setMaterial(MATERIAL_EMISSIVE_HEADLIGHT);
                ellSmall(b, d, side * 0.148f, 0.920f, -0.634f,
                        0.016f, 0.013f, 0.012f, drl);
                // Angular black eyebrow ridge over the eye,
                // parallel to its top edge (reference mask brow,
                // not the removed grey arch).
                b.setMaterial(MATERIAL_BLACK_PLASTIC);
                b.boxRot(side * 0.094f, 0.961f, -0.618f,
                        0.175f, 0.018f, 0.026f,
                        0f, 0f, side * 15f, pal.black);
                // Ribbed DRL strip under the eye, parallel to
                // its bottom edge: emissive bar with dark
                // diffuser ribs across it.
                b.setMaterial(MATERIAL_EMISSIVE_HEADLIGHT);
                b.boxRot(side * 0.088f, 0.844f, -0.630f,
                        0.148f, 0.017f, 0.014f,
                        0f, 0f, side * 15f, drl);
                b.setMaterial(MATERIAL_BLACK_PLASTIC);
                for (int i = 0; i < 7; i++) {
                    float fx = 0.024f + i * 0.021f;
                    b.boxRot(side * fx, 0.844f + (fx - 0.088f) * 0.261f,
                            -0.638f, 0.004f, 0.015f, 0.006f,
                            0f, 0f, side * 15f, 0xFF3A4048);
                }
                // Lower side winglet fin at the mask's outer edge.
                float[][] winglet = {
                        {-0.665f, 0.855f}, {-0.520f, 0.895f},
                        {-0.505f, 0.800f}, {-0.625f, 0.775f}};
                b.bevelledExtrudeZY(winglet, side * 0.208f, 0.020f,
                        0.15f, pal.black);
                // Painted cowl cheek behind the mask (unscaled).
                cowl.setMaterial(MATERIAL_PAINT);
                float[][] cheek = {
                        {-0.62f, 0.87f}, {-0.49f, 0.92f},
                        {-0.45f, 0.78f}, {-0.57f, 0.73f}};
                cowl.bevelledExtrudeZY(cheek, side * 0.168f, 0.034f, 0.18f, pal.body);
                b.setMaterial(MATERIAL_BLACK_PLASTIC);
            }
            // Central nose/brow panel: black angular shield from
            // above the eyes pointed down between them, four
            // silver bolts (reference photos).
            b.setMaterial(MATERIAL_BLACK_PLASTIC);
            b.bevelledExtrudeXY(new float[][]{
                    {-0.058f, 1.012f}, {0.058f, 1.012f},
                    {0.044f, 0.905f}, {0f, 0.792f}, {-0.044f, 0.905f}},
                    -0.622f, 0.040f, 0.08f, pal.black);
            for (int side = -1; side <= 1; side += 2) {
                cyl(b, d, side * 0.034f, 0.978f, -0.648f,
                        side * 0.034f, 0.978f, -0.636f, 0.0075f,
                        pal.chrome);
                cyl(b, d, side * 0.028f, 0.918f, -0.648f,
                        side * 0.028f, 0.918f, -0.636f, 0.0075f,
                        pal.chrome);
            }
            // Brow panel above the lamp at 2/3 size (v1.8.7),
            // black like the reference mask.
            cowl.setMaterial(MATERIAL_BLACK_PLASTIC);
            float[] brow2 = browPanelSize(gen);
            cowl.boxRot(0f, 1.012f, -0.540f, brow2[0], brow2[1], brow2[2],
                    0f, -15f, 0f, pal.black);
            b.setMaterial(MATERIAL_BLACK_PLASTIC);
        } else if (gen == GEN3) {
            // Cyclops projector + side DRL pipes tilted in
            // like a gentle V (v1.9.35). Eyebrows removed
            // (v1.9.34, Justin: "Remove the eye brows on the
            // gen 3 headlight"): the upper wing DRL pipes and
            // the brow panel above the lamp are gone;
            // projector and cheeks unchanged.
            projector(b, d, pal, 0f, 0.905f, 0.060f);
            for (int side = -1; side <= 1; side += 2) {
                b.setMaterial(MATERIAL_EMISSIVE_HEADLIGHT);
                b.lightPipeXY(gen3DrlPath(side),
                        -0.636f, 0.0105f, drl, d.tube);
                cowl.setMaterial(MATERIAL_PAINT);
                float[][] cheek = {
                        {-0.64f, 0.91f}, {-0.47f, 0.99f},
                        {-0.41f, 0.80f}, {-0.57f, 0.73f}};
                cowl.bevelledExtrudeZY(cheek, side * 0.152f, 0.046f, 0.18f, pal.body);
                b.setMaterial(MATERIAL_BLACK_PLASTIC);
            }
        }
        // Append the lamp at 2/3 size about its centre anchor;
        // Gen2 height a further 2/3 (v1.9.36), width/depth and
        // centre height unchanged. (Gen4 is rebuilt separately
        // in gen4Headlight, v1.8.8.)
        cowl.appendScaledXYZ(b.build(), 0f, headlightCentreY(gen),
                HEADLIGHT_ANCHOR_Z, HEADLIGHT_SCALE,
                headlightHeightScale(gen), HEADLIGHT_SCALE);
        cowl.setMaterial(MATERIAL_BLACK_PLASTIC);
    }

    /**
     * Gen4 headlight rebuilt from scratch (v1.8.8) from Justin's
     * reference screenshots: compact twin round projectors side by
     * side in a small black rectangular housing high in the cowl,
     * large sculpted painted cheeks wrapping down to a sharp
     * central nose point, slim DRL slashes low on each cheek angled
     * up-outward, black upper cowl with a small central emblem,
     * clear flyscreen above. Original geometry in factory
     * colourways; the reference bike's custom orange paint, lower
     * winglet and bar-end mirrors are not modelled. Built directly
     * at final size: cowl face keeps the v1.8.6 2/3 outline and
     * the brow panel its v1.8.7 2/3 size. No black ring, no flat
     * front piece, no decals — recessed housing, projector
     * barrels/bowls/emitters/lens caps and thick DRL pipes.
     */
    private static void gen4Headlight(MeshBuilder cowl, Detail d, Pal pal) {
        int drl = 0xFFEAF6FF;
        // Mount brackets to the compact housing.
        cowl.setMaterial(MATERIAL_BLACK_PLASTIC);
        for (int side = -1; side <= 1; side += 2) {
            tube(cowl, d, new float[][]{
                    {side * 0.085f, 0.96f, -0.505f},
                    {side * 0.072f, GEN4_LAMP_CENTRE_Y, -0.540f}},
                    0.010f, pal.dark);
        }
        // Black rectangular lamp housing, recessed cavity, divider.
        cowl.bevelledExtrudeXY(gen4LampOutline(), -0.588f, 0.100f,
                0.10f, pal.black);
        cowl.extrudeXY(scaleOutline(gen4LampOutline(), 0.90f),
                -0.632f, 0.012f, 0xFF0C0E11);
        cowl.boxRot(0f, GEN4_LAMP_CENTRE_Y, -0.624f,
                0.012f, 0.052f, 0.030f, 0f, 0f, 0f, pal.dark);
        // Twin round projectors side by side, high in the cowl.
        for (int side = -1; side <= 1; side += 2)
            projector(cowl, d, pal, side * GEN4_PROJECTOR_X,
                    GEN4_LAMP_CENTRE_Y, GEN4_PROJECTOR_R);
        // Painted cowl cheeks + centre nose spine, panel-gap seams,
        // low DRL slashes and side cheek panels, per side.
        for (int side = -1; side <= 1; side += 2) {
            cowl.setMaterial(MATERIAL_PAINT);
            float[][] cheekFace = {
                    {side * 0.072f, 0.988f}, {side * 0.148f, 0.976f},
                    {side * 0.172f, 0.908f}, {side * 0.146f, 0.840f},
                    {side * 0.052f, 0.812f}, {side * 0.056f, 0.862f},
                    {side * 0.078f, 0.922f}};
            cowl.bevelledExtrudeXY(cheekFace, -0.598f, 0.082f, 0.14f,
                    pal.body);
            float[][] cheekSide = {
                    {-0.635f, 0.945f}, {-0.505f, 0.992f},
                    {-0.445f, 0.868f}, {-0.545f, 0.792f},
                    {-0.632f, 0.832f}};
            cowl.bevelledExtrudeZY(cheekSide, side * 0.156f, 0.032f,
                    0.18f, pal.body);
            // Panel-gap seam along the cheek inner edge to the nose.
            cowl.setMaterial(MATERIAL_BLACK_PLASTIC);
            tube(cowl, d, new float[][]{
                    {side * 0.076f, 0.984f, -0.641f},
                    {side * 0.082f, 0.922f, -0.643f},
                    {side * 0.060f, 0.860f, -0.641f},
                    {side * 0.018f, 0.806f, -0.639f}},
                    0.0035f, pal.black);
            // DRL slash: black recess pipe behind a thick white
            // light pipe, low on the cheek, angled up-outward.
            float[][] slash = {
                    {side * 0.050f, 0.840f}, {side * 0.103f, 0.856f},
                    {side * 0.154f, 0.878f}};
            cowl.lightPipeXY(slash, -0.634f, 0.0125f, pal.black, d.tube);
            cowl.setMaterial(MATERIAL_EMISSIVE_HEADLIGHT);
            cowl.lightPipeXY(slash, -0.643f, 0.0085f, drl, d.tube);
            cowl.setMaterial(MATERIAL_BLACK_PLASTIC);
        }
        // Sharp central nose point below the housing.
        cowl.setMaterial(MATERIAL_PAINT);
        cowl.bevelledExtrudeXY(new float[][]{
                {-0.048f, 0.912f}, {0.048f, 0.912f},
                {0.014f, 0.800f}, {0f, 0.790f}, {-0.014f, 0.800f}},
                -0.606f, 0.072f, 0.16f, pal.body);
        // Black intake shelf under the nose (stock, not the
        // reference bike's custom winglet).
        cowl.setMaterial(MATERIAL_BLACK_PLASTIC);
        cowl.boxRot(0f, 0.792f, -0.572f, 0.160f, 0.024f, 0.090f,
                0f, -8f, 0f, pal.black);
        // Black upper cowl: brow panel at its v1.8.7 2/3 size,
        // fixing bolts, small central emblem chevrons, flyscreen.
        float[] brow = browPanelSize(GEN4);
        cowl.boxRot(0f, 1.008f, -0.535f, brow[0], brow[1], brow[2],
                0f, -16f, 0f, pal.black);
        for (int side = -1; side <= 1; side += 2)
            cyl(cowl, d, side * 0.066f, 1.014f, -0.590f,
                    side * 0.066f, 1.014f, -0.578f, 0.007f, pal.chrome);
        cowl.setMaterial(MATERIAL_PAINT);
        tube(cowl, d, new float[][]{
                {-0.018f, 1.022f, -0.589f}, {0f, 0.999f, -0.592f},
                {0.018f, 1.022f, -0.589f}}, 0.004f, pal.accent);
        tube(cowl, d, new float[][]{
                {-0.009f, 1.016f, -0.590f}, {0f, 1.004f, -0.592f},
                {0.009f, 1.016f, -0.590f}}, 0.003f, pal.accent);
        cowl.setMaterial(MATERIAL_BLACK_PLASTIC);
        cowl.shieldPatch(0f, 1.078f, -0.518f, 0.096f, 0.056f,
                0.018f, 0.26f, 0.10f, 0.070f,
                MeshBuilder.withAlpha(0xFF20262C, 130),
                d.high ? 16 : 8, d.high ? 10 : 6);
        cowl.setMaterial(MATERIAL_BLACK_PLASTIC);
    }

    // ----------------------------------------------------------------- rear end

    private static void rearEnd(MeshBuilder b, Detail d, int gen, Pal pal) {
        // Swingarm arms and brace.
        float[][] arm = {
                {0.24f, 0.505f}, {0.48f, 0.425f}, {0.72f, 0.350f},
                {0.745f, 0.285f}, {0.50f, 0.300f}, {0.26f, 0.380f}};
        for (int side = -1; side <= 1; side += 2) {
            b.bevelledExtrudeZY(arm, side * 0.105f, 0.048f, 0.12f, pal.swingarm);
            b.box(side * 0.115f, 0.31f, 0.725f, 0.035f, 0.075f, 0.09f, pal.dark);
            b.box(side * 0.115f, 0.31f, 0.785f, 0.025f, 0.035f, 0.035f, pal.steel);
        }
        rounded(b, d, 0f, 0.395f, 0.47f, 0.18f, 0.048f, 0.23f,
                0f, 10f, 0f, pal.swingarm);
        cyl(b, d, -0.145f, 0.31f, 0.72f, 0.145f, 0.31f, 0.72f, 0.015f, pal.steel);

        chainAndSprockets(b, d, gen, pal);

        // Rear hugger over the tyre, mounted to the swingarm: short,
        // tapering to a rounded rear tip instead of a long rectangle.
        b.arcPanelTapered(0.31f, 0.72f, 0.342f, 0.190f, 0.010f,
                -38f, 24f, d.arc, pal.black, 0.42f);
        for (int side = -1; side <= 1; side += 2) {
            b.boxRot(side * 0.10f, 0.44f, 0.55f, 0.014f, 0.05f, 0.24f,
                    0f, 24f, 0f, pal.black);
        }

        // Rear brake disc (right) and caliper.
        b.setMaterial(MATERIAL_ANISO_DISC);
        float x = 0.078f;
        b.latheX(new float[][]{
                {x - 0.003f, 0.082f}, {x - 0.003f, 0.122f},
                {x + 0.003f, 0.122f}, {x + 0.003f, 0.082f}},
                0.31f, 0.72f, pal.steel, d.lathe, true);
        if (d.high) {
            for (int i = 0; i < 14; i++) {
                float a = (float) (2.0 * Math.PI * i / 14);
                float py = 0.31f + 0.104f * (float) Math.cos(a);
                float pz = 0.72f + 0.104f * (float) Math.sin(a);
                b.cylinderBetween(x - 0.005f, py, pz, x + 0.005f, py, pz,
                        0.005f, 0.005f, pal.black, 6, true);
            }
        }
        b.setMaterial(MATERIAL_CAST_ALLOY);
        rounded(b, d, 0.082f, 0.425f, 0.665f, 0.046f, 0.082f, 0.102f,
                0f, -18f, 0f, pal.caliper);
        if (d.high) {
            for (int i = 0; i < 2; i++)
                b.cylinderBetween(0.102f, 0.412f + i * 0.028f, 0.678f - i * 0.012f,
                        0.110f, 0.412f + i * 0.028f, 0.678f - i * 0.012f,
                        0.009f, 0.009f, pal.chrome, 12, true);
            for (int i = 0; i < 12; i++) {
                float a = (float) Math.toRadians(i * 30f + 8f);
                b.boxRot(x, 0.31f + 0.103f * (float) Math.cos(a),
                        0.72f + 0.103f * (float) Math.sin(a),
                        0.009f, 0.007f, 0.024f, 0f,
                        (float) Math.toDegrees(a) + 20f, 0f, pal.black);
            }
        }
        tube(b, d, new float[][]{
                {0.082f, 0.46f, 0.64f}, {0.10f, 0.48f, 0.45f},
                {0.14f, 0.52f, 0.25f}}, 0.006f, pal.rubber);

        pegsAndLevers(b, d, gen, pal);
    }

    private static void chainAndSprockets(MeshBuilder b, Detail d, int gen,
                                          Pal pal) {
        b.setMaterial(MATERIAL_CHAIN);
        float x = -0.135f; // chain on the left
        int chainCol = 0xFF3C4045;
        // Rear sprocket with teeth, front sprocket behind its cover.
        b.latheX(new float[][]{
                {x - 0.004f, 0.045f}, {x - 0.004f, 0.102f},
                {x + 0.004f, 0.102f}, {x + 0.004f, 0.045f}},
                0.31f, 0.72f, MeshBuilder.shade(pal.steel, 0.75f),
                d.lathe, true);
        b.latheX(new float[][]{
                {x - 0.004f, 0.018f}, {x - 0.004f, 0.046f},
                {x + 0.004f, 0.046f}, {x + 0.004f, 0.018f}},
                0.43f, 0.24f, pal.dark, Math.max(12, d.lathe / 2), true);
        if (d.high) {
            for (int i = 0; i < 36; i++) {
                float aDeg = i * 10f;
                float a = (float) Math.toRadians(aDeg);
                float py = 0.31f + 0.108f * (float) Math.cos(a);
                float pz = 0.72f + 0.108f * (float) Math.sin(a);
                b.boxRot(x, py, pz, 0.008f, 0.018f, 0.014f,
                        0f, aDeg, 0f, pal.steel);
            }
            boltRingX(b, x - 0.004f, 0.31f, 0.72f, 0.062f, 6, pal.dark);
            // Front sprocket teeth + lightening holes in the rear carrier.
            for (int i = 0; i < 16; i++) {
                float aDeg = i * 22.5f;
                float a = (float) Math.toRadians(aDeg);
                b.boxRot(x, 0.43f + 0.050f * (float) Math.cos(a),
                        0.24f + 0.050f * (float) Math.sin(a),
                        0.008f, 0.014f, 0.011f, 0f, aDeg, 0f, pal.steel);
            }
            for (int i = 0; i < 6; i++) {
                float a = (float) Math.toRadians(i * 60f + 15f);
                float py = 0.31f + 0.080f * (float) Math.cos(a);
                float pz = 0.72f + 0.080f * (float) Math.sin(a);
                b.cylinderBetween(x - 0.006f, py, pz, x + 0.006f, py, pz,
                        0.013f, 0.013f, pal.black, 12, true);
            }
        }
        // Top and bottom chain runs.
        tube(b, d, new float[][]{{x, 0.476f, 0.24f}, {x, 0.418f, 0.72f}},
                0.011f, chainCol);
        tube(b, d, new float[][]{{x, 0.384f, 0.24f}, {x, 0.202f, 0.72f}},
                0.011f, chainCol);
        // Chain wrapping the rear sprocket.
        int wrapPts = d.high ? 11 : 7;
        float[][] wrap = new float[wrapPts][3];
        for (int i = 0; i < wrapPts; i++) {
            float a = (float) Math.toRadians(i * (180f / (wrapPts - 1)));
            wrap[i][0] = x;
            wrap[i][1] = 0.31f + 0.110f * (float) Math.cos(a);
            wrap[i][2] = 0.72f + 0.110f * (float) Math.sin(a);
        }
        b.tube(wrap, 0.011f, chainCol, d.high ? 8 : 6);
        if (d.high) {
            // Individual links along both runs.
            chainLinks(b, x, 0.476f, 0.24f, 0.418f, 0.72f);
            chainLinks(b, x, 0.384f, 0.24f, 0.202f, 0.72f);
        }
        // Chain guard + rubber swingarm slider the top run rides on.
        rounded(b, d, -0.140f, 0.462f, 0.50f, 0.034f, 0.016f, 0.45f,
                0f, 7f, 0f, pal.black);
        rounded(b, d, -0.128f, 0.448f, 0.42f, 0.030f, 0.018f, 0.34f,
                0f, 7f, 0f, pal.rubber);
        if (d.high) {
            for (int i = 0; i < 5; i++)
                b.boxRot(-0.128f, 0.458f - i * 0.004f, 0.30f + i * 0.07f,
                        0.032f, 0.004f, 0.018f, 0f, 7f, 0f, pal.dark);
        }
    }

    private static void chainLinks(MeshBuilder b, float x,
                                   float y1, float z1, float y2, float z2) {
        float dy = y2 - y1;
        float dz = z2 - z1;
        float len = (float) Math.sqrt(dy * dy + dz * dz);
        int count = Math.max(4, (int) (len / 0.026f));
        float pitch = (float) Math.toDegrees(Math.atan2(-dy, dz));
        for (int i = 0; i < count; i++) {
            float t = (i + 0.5f) / count;
            float py = y1 + dy * t;
            float pz = z1 + dz * t;
            // Alternating inner/outer link plates with a pin through them.
            float plateX = (i % 2 == 0) ? 0.0105f : 0.0075f;
            int plateCol = (i % 2 == 0) ? 0xFF6A7076 : 0xFF454A50;
            for (int side = -1; side <= 1; side += 2)
                b.roundedBoxRot(x + side * plateX, py, pz,
                        0.0035f, 0.016f, 0.024f, 0f, pitch, 0f,
                        plateCol, 6, 4, 0.45f);
            b.cylinderBetween(x - 0.013f, py, pz, x + 0.013f, py, pz,
                    0.0042f, 0.0042f, 0xFF9BA1A6, 8, true);
            // Roller between the plates.
            b.cylinderBetween(x - 0.006f, py, pz, x + 0.006f, py, pz,
                    0.0075f, 0.0075f, 0xFF2E3236, 10, true);
        }
    }

    private static void pegsAndLevers(MeshBuilder b, Detail d, int gen, Pal pal) {
        for (int side = -1; side <= 1; side += 2) {
            float sx = side;
            // Rider peg bracket, heel guard and rubber peg.
            float[][] bracket = {
                    {0.00f, 0.53f}, {0.21f, 0.51f}, {0.15f, 0.40f}};
            b.bevelledExtrudeZY(bracket, sx * 0.160f, 0.026f, 0.16f, pal.frame);
            float[][] heel = {
                    {0.04f, 0.63f}, {0.23f, 0.59f},
                    {0.21f, 0.42f}, {0.05f, 0.44f}};
            b.bevelledExtrudeZY(heel, sx * 0.188f, 0.010f, 0.12f,
                    MeshBuilder.shade(pal.steel, 0.65f));
            cyl(b, d, sx * 0.175f, 0.43f, 0.12f, sx * 0.292f, 0.43f, 0.12f,
                    0.016f, pal.rubber);
            cyl(b, d, sx * 0.288f, 0.43f, 0.12f, sx * 0.300f, 0.43f, 0.12f,
                    0.018f, pal.dark);
            cyl(b, d, sx * 0.278f, 0.43f, 0.12f, sx * 0.278f, 0.395f, 0.12f,
                    0.006f, pal.steel); // hero blob / feeler
            // Passenger peg and its hanger.
            tube(b, d, new float[][]{
                    {sx * 0.095f, 0.80f, 0.47f}, {sx * 0.15f, 0.66f, 0.49f}},
                    0.011f, pal.dark);
            cyl(b, d, sx * 0.15f, 0.645f, 0.49f, sx * 0.24f, 0.645f, 0.49f,
                    0.013f, pal.rubber);
        }
        // Gear lever (left) and rear brake pedal (right).
        tube(b, d, new float[][]{
                {-0.185f, 0.405f, 0.17f}, {-0.24f, 0.40f, 0.06f},
                {-0.25f, 0.41f, -0.005f}}, 0.008f, pal.steel);
        cyl(b, d, -0.275f, 0.41f, -0.01f, -0.225f, 0.41f, -0.01f,
                0.013f, pal.rubber);
        tube(b, d, new float[][]{
                {0.185f, 0.405f, 0.17f}, {0.24f, 0.40f, 0.05f},
                {0.25f, 0.415f, -0.02f}}, 0.008f, pal.steel);
        b.box(0.25f, 0.42f, -0.035f, 0.055f, 0.012f, 0.045f, pal.dark);
        // Rear brake master cylinder.
        cyl(b, d, 0.175f, 0.52f, 0.20f, 0.175f, 0.60f, 0.17f, 0.018f, pal.dark);
    }

    // --------------------------------------------------------------- indicators

    private static void indicators(MeshBuilder b, Detail d, int gen, Pal pal) {
        boolean blade = gen >= GEN3; // LED blades Gen3/4, oval pods Gen1/2
        for (int side = -1; side <= 1; side += 2) {
            indicator(b, d, pal, side, true, blade, gen);
            indicator(b, d, pal, side, false, blade, gen);
        }
    }

    private static void indicator(MeshBuilder b, Detail d, Pal pal, int side,
                                  boolean front, boolean blade, int gen) {
        // Gen2 front indicators sit low beside the radiator; others flank
        // the headlight / tail unit.
        boolean lowFront = front && gen == GEN2;
        float baseX = side * (front ? 0.125f : 0.120f);
        float tipX = side * (lowFront ? 0.265f : front ? 0.245f : 0.235f);
        float y = lowFront ? 0.700f : front ? 0.875f : 0.890f;
        // Rear indicators sit just ahead of each generation's tail tip.
        float rearZ = gen == GEN1 ? 0.795f : gen == GEN2 ? 0.755f
                : gen == GEN3 ? 0.735f : 0.745f;
        float z = lowFront ? -0.400f : front ? -0.535f : rearZ;
        tube(b, d, new float[][]{
                {baseX, y, z}, {tipX, y, z + (front ? -0.01f : 0.01f)}},
                0.009f, pal.black);
        float lensZ = z + (front ? -0.018f : 0.018f);
        b.setMaterial(MATERIAL_BLACK_PLASTIC);
        if (blade) {
            b.boxRot(tipX + side * 0.035f, y, z, 0.115f, 0.024f, 0.038f,
                    side * (front ? -18f : 18f), 0f, 0f, pal.black);
            b.setMaterial(MATERIAL_EMISSIVE_INDICATOR);
            b.boxRot(tipX + side * 0.035f, y, lensZ, 0.105f, 0.017f, 0.012f,
                    side * (front ? -18f : 18f), 0f, 0f, pal.amber);
        } else {
            ellSmall(b, d, tipX + side * 0.030f, y, z + (front ? 0.012f : -0.012f),
                    0.048f, 0.029f, 0.030f, pal.black);
            b.setMaterial(MATERIAL_EMISSIVE_INDICATOR);
            ellSmall(b, d, tipX + side * 0.030f, y, lensZ,
                    0.044f, 0.026f, 0.024f, pal.amber);
        }
    }
}
