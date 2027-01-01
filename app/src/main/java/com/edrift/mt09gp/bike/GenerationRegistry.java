package com.edrift.mt09gp.bike;

/**
 * Single source of truth for per-generation MT-09 parts. Each generation
 * is a separate bike with its own mesh parts, not a recolour. Parts are
 * never carried between generations unless explicitly marked shared with
 * user approval:
 *   - Gen2 mirror shape on all generations (Justin, 2027-01-01)
 *   - Gen1 -> Gen2 847cc engine and frame (Justin brief: Gen2 is a
 *     variant of Gen1 with a new front end)
 *   - Gen1 cluster shape/layout on Gen2, colours inverted
 *     (Justin, v1.9.7: "identical to gen 1 except colours inverted")
 * Reference: Justin's charts (left/right/front/rear, clusters, mirrors/
 * handlebars, tail lights/indicators) are authoritative for modelling;
 * factory sources cross-check dimensions/specs. Charts cover tank,
 * exhaust, panels and Gen3 cowl (Justin confirmed). Gen1 dash follows
 * the chart offset LCD, not the brief's "analog-and-LCD" wording.
 */
public final class GenerationRegistry {

    public static final class Entry {
        public final int gen;
        public final String id, years, headlight, positionLights, tank,
                tail, subframe, exhaust, wheels, forks, shock, dash,
                engine, frame, swingarm, brakes, tyres, electronics;
        public final String[] colours, variants;
        /** Part IDs unique to this generation: "genN:part". */
        public final String[] partIds;
        /** Registry-approved shared part IDs: "shared:part". */
        public final String[] sharedPartIds;

        Entry(int gen, String id, String years, String headlight,
              String positionLights, String tank, String tail,
              String subframe, String exhaust, String wheels, String forks,
              String shock, String dash, String engine, String frame,
              String swingarm, String brakes, String tyres,
              String electronics, String[] colours, String[] variants,
              String[] sharedPartIds) {
            this.gen = gen; this.id = id; this.years = years;
            this.headlight = headlight; this.positionLights = positionLights;
            this.tank = tank; this.tail = tail; this.subframe = subframe;
            this.exhaust = exhaust; this.wheels = wheels; this.forks = forks;
            this.shock = shock; this.dash = dash; this.engine = engine;
            this.frame = frame; this.swingarm = swingarm;
            this.brakes = brakes; this.tyres = tyres;
            this.electronics = electronics; this.colours = colours;
            this.variants = variants; this.sharedPartIds = sharedPartIds;
            String[] parts = {"headlight", "position-lights", "tank", "tail",
                    "subframe", "exhaust", "wheels", "forks", "shock",
                    "dash", "engine", "frame", "swingarm", "brakes",
                    "tyres", "seat", "indicators", "radiator", "handlebar"};
            // Engine/frame are shared Gen1->Gen2, not gen-unique there.
            java.util.ArrayList<String> ids =
                    new java.util.ArrayList<String>();
            for (String p : parts) {
                if ((gen == 1 || gen == 2)
                        && (p.equals("engine") || p.equals("frame"))) continue;
                ids.add("gen" + gen + ":" + p);
            }
            // Gen4 geometry sourced from VTX model (v1.9.0); this part
            // ID must never appear for Gen1-3 (leak-tested).
            if (gen == 4) ids.add("gen4:vtx-model");
            this.partIds = ids.toArray(new String[0]);
        }
    }

    private static final String MIRRORS = "shared:gen2-mirror-shape";
    private static final String ENGINE847 = "shared:cp3-847-engine";
    private static final String FRAME1 = "shared:gen1-frame";
    private static final String CLUSTER12 =
            "shared:gen1-cluster-shape-inverted-gen2";

    public static final Entry[] ENTRIES = {
        new Entry(1, "MT09_Gen1_2014", "2014-2016 (FZ-09 NA)",
            "single angular shield, separate less-compact face, non-LED, headlight 180x127mm (2/3 of 270x190mm)",
            "none (separate indicators)",
            "14L sculpted, side air scoops",
            "long tail, diamond LED dot cluster, taillight 59mm tall (4/9 of 132mm), 236mm wide",
            "older subframe, long",
            "3-into-1 underbelly, silver low silencer right",
            "chunky 5-spoke cast",
            "USD, gold on Deep Armour/Blazing Orange",
            "linkage monoshock",
            "offset LCD cluster (chart; no TFT), irregular outline, 2/3 height",
            "847cc CP3, 78x59.1mm, 115PS, 87.5Nm",
            "aluminium twin-spar (shared to Gen2)",
            "aluminium, plate mount on swingarm",
            "radial 4-pot front",
            "120/70-17 / 180/55-17",
            "three throttle maps, simple controls, no slipper clutch",
            new String[]{"Deep Armour", "Blazing Orange", "Matt Grey",
                    "Race Blu", "Night Fluo", "Competition White"},
            new String[]{"Standard"},
            new String[]{MIRRORS, ENGINE847, FRAME1, CLUSTER12}),
        new Entry(2, "MT09_Gen2_2017", "2017-2020",
            "wide angular black mask covering fork tubes, slanted uniform-height twin eyes tilted in like a gentle V, inner ends lower, V steepened and eyes moved closer together twice (same height inner-to-outer, no taper, v1.9.34/v1.9.35/v1.9.37/v1.9.38) with recessed projectors, bolted central nose panel, side winglet fins (v1.9.33 reference photos), no flat front lens piece, no black front ring, headlight 287x107mm (2/3 of 430x240mm, height a further 2/3 v1.9.36)",
            "ribbed DRL strip under each eye (v1.9.33 refs); grey position-light arches/circles removed at user direction (v1.8.7) stay removed",
            "sharper knee scallops",
            "shorter tail, M-shaped LED light pipe, taillight 51mm tall (4/9 of 116mm), 165mm wide (2/3 of 248mm)",
            "trimmed 30mm vs Gen1",
            "underbelly, darker flat-faced silencer",
            "chunky 5-spoke cast, own finish",
            "inverted 41mm, compression adjuster left leg",
            "near-horizontal rear shock",
            "cluster identical to Gen1 shape/layout, colours inverted black/light (Justin v1.9.7)",
            "847cc CP3, 78x59.1mm (shared Gen1)",
            "Gen1 frame (shared, user-approved)",
            "aluminium, own plate arm",
            "radial 4-pot front, ABS",
            "120/70-17 / 180/55-17",
            "ABS, TC, slipper clutch, quickshifter",
            new String[]{"Yamaha Blue", "Tech Black", "Ice Fluo",
                    "Night Fluo", "Rapid Red", "Matte Silver"},
            new String[]{"Standard"},
            new String[]{MIRRORS, ENGINE847, FRAME1, CLUSTER12}),
        new Entry(3, "MT09_Gen3_2021", "2021-2023",
            "single round projector, stacked, sharp cowl (chart), eyebrows/brow panel removed (v1.9.34), no flat front lens piece, no black front ring, headlight 167x143mm (2/3 of 250x215mm)",
            "side DRL strips tilted in like a gentle V, lower ends toward centre (v1.9.35; upper wing eyebrow pipes removed v1.9.34)",
            "compact muscular, sleeker bodywork",
            "compact tail, Y-shaped LED, taillight 60mm tall (4/9 of 136mm), 149mm wide (2/3 of 224mm)",
            "short, two-part seat",
            "symmetrical underbody, dual outlets",
            "forged aluminium, slim spokes",
            "Kayaba USD (SP: gold KYB forks, SP decals, gold calipers)",
            "Kayaba linkage (SP: Ohlins-style gold shock/spring)",
            "3.5in TFT, six-axis IMU icons",
            "889cc CP3, 78x62.1mm, 119PS, 93Nm",
            "new rigid frame, swingarm inside frame",
            "inside-frame pivot",
            "radial 4-pot, IMU ABS",
            "120/70-17 / 180/55-17",
            "six-axis IMU, ride modes, TC/slide/lift control",
            new String[]{"Cyan Storm", "Tech Black", "Storm Fluo",
                    "Icon Blue", "Liquid Metal", "Legend Grey"},
            new String[]{"Standard", "SP"},
            new String[]{MIRRORS}),
        new Entry(4, "MT09_Gen4_2024", "2024+",
            "VTX 2025 MT-09 SP V4 model geometry (CC BY-NC-SA, decimated/recoloured v1.9.0); procedural v1.8.8 fallback",
            "slim white DRL slashes low on each cowl cheek, angled up-outward",
            "new formed tank, acoustic amplifier grille on top",
            "split seat unit, smoked twin-tier LED bars, taillight 48mm tall (4/9 of 108mm), 171mm wide (2/3 of 256mm)",
            "split/separate seat unit",
            "underbody dual-outlet",
            "SpinForged",
            "USD, own settings (SP: gold KYB forks, SP decals, gold calipers)",
            "linkage monoshock (SP: Ohlins-style gold shock/spring)",
            "5in TFT, ride modes",
            "889cc CP3, 78x62.1mm, 119PS, 93Nm",
            "CF aluminium die-cast frame",
            "die-cast aluminium",
            "Brembo radial master cylinder",
            "Bridgestone S23 M",
            "IMU suite, cruise, bars/pegs two positions; Y-AMT no clutch lever",
            new String[]{"Midnight Cyan", "Ice Storm", "Tech Black",
                    "Icon Blue", "Liquid Metal"},
            new String[]{"Standard", "SP", "Y-AMT"},
            new String[]{MIRRORS}),
    };

    public static Entry entry(int gen) {
        return ENTRIES[Math.max(1, Math.min(4, gen)) - 1];
    }

    /** Variant-only part IDs (v1.9.28): SP parts are generation-
     *  specific and must never appear on Standard/Y-AMT or another
     *  generation (leak-tested). Y-AMT is behaviour, not geometry. */
    public static String[] variantPartIds(int gen, int variant) {
        if (variant == 1 && gen >= 3)
            return new String[]{"gen" + gen + ":sp-decals",
                    "gen" + gen + ":sp-gold-kyb-forks",
                    "gen" + gen + ":sp-ohlins-shock",
                    "gen" + gen + ":sp-gold-calipers",
                    "gen" + gen + ":sp-livery"};
        return new String[0];
    }

    public static boolean isSp(int gen, int variant) {
        return variant == 1 && gen >= 3;
    }

    /** All part IDs a build of this generation/variant may contain. */
    public static String[] allowedPartIds(int gen, int variant) {
        String[] base = allowedPartIds(gen);
        String[] var = variantPartIds(gen, variant);
        String[] all = new String[base.length + var.length];
        System.arraycopy(base, 0, all, 0, base.length);
        System.arraycopy(var, 0, all, base.length, var.length);
        return all;
    }

    /** All part IDs a build of this generation may contain. */
    public static String[] allowedPartIds(int gen) {
        Entry e = entry(gen);
        String[] all = new String[e.partIds.length + e.sharedPartIds.length];
        System.arraycopy(e.partIds, 0, all, 0, e.partIds.length);
        System.arraycopy(e.sharedPartIds, 0, all, e.partIds.length,
                e.sharedPartIds.length);
        return all;
    }

    private GenerationRegistry() { }
}
