import com.edrift.mt09gp.bike.BikeFactory;
import com.edrift.mt09gp.audio.DecelPopModel;
import com.edrift.mt09gp.bike.MeshData;
import com.edrift.mt09gp.bike.GenerationRegistry;
import com.edrift.mt09gp.bike.Gen4ModelData;
import com.edrift.mt09gp.game.GameState;
import com.edrift.mt09gp.game.RenderFxModel;
import com.edrift.mt09gp.game.Sponsors;
import com.edrift.mt09gp.audio.EngineAudioModel;
import com.edrift.mt09gp.audio.FxAudioModel;
import com.edrift.mt09gp.audio.AudioMixModel;
import com.edrift.mt09gp.game.RacingLineOverlay;
import com.edrift.mt09gp.audio.MusicModel;
import com.edrift.mt09gp.game.BikeDynamics;
import com.edrift.mt09gp.game.BikeSpec;
import com.edrift.mt09gp.game.CircuitLighting;
import com.edrift.mt09gp.game.ColourModel;
import com.edrift.mt09gp.game.RacingLine;
import com.edrift.mt09gp.game.SurfaceGrip;
import com.edrift.mt09gp.game.TerrainProfile;
import com.edrift.mt09gp.game.SceneryPlacement;
import com.edrift.mt09gp.game.TreePlacement;
import com.edrift.mt09gp.game.WeatherFxModel;
import com.edrift.mt09gp.game.WorldBuildGate;
import com.edrift.mt09gp.gl.BikeAtlas;
import com.edrift.mt09gp.gl.SignageAtlas;
import com.edrift.mt09gp.game.TrackData;
import com.edrift.mt09gp.ui.MenuLayout;

/** Headless checks: input sign chain, mesh validity, cockpit rider, colours. */
public class HeadlessTest {
    static int failures = 0;
    static void check(boolean ok, String msg) {
        System.out.println((ok ? "PASS " : "FAIL ") + msg);
        if (!ok) failures++;
    }

    static TrackData circleTrack() {
        TrackData t = new TrackData();
        int n = 200; float r = 700f;
        t.x = new float[n]; t.z = new float[n]; t.y = new float[n];
        t.cum = new float[n]; t.curvature = new float[n];
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            t.x[i] = (float) (r * Math.sin(a));
            t.z[i] = (float) (-r * Math.cos(a));
            t.cum[i] = (float) (2 * Math.PI * r * i / n);
            t.curvature[i] = 1f / r;
        }
        t.length = (float) (2 * Math.PI * r);
        t.width = 14f;
        return t;
    }

    static GameState racing() {
        GameState g = new GameState();
        g.generousLimits = false; // exact-physics tests use strict limits
        g.startRace(circleTrack());
        g.phase = GameState.Phase.RACE;
        g.speed = 25f; g.throttle = 0.5f;
        return g;
    }


    /** Load a shipped circuit JSON without Android/org.json. */
    static TrackData realTrack(String id) throws Exception {
        String text = new String(java.nio.file.Files.readAllBytes(
                java.nio.file.Paths.get("app/src/main/assets/tracks/" + id + ".json")),
                "UTF-8");
        TrackData t = new TrackData();
        java.util.regex.Matcher wm = java.util.regex.Pattern
                .compile("\"track_width_m\"\\s*:\\s*([0-9.]+)").matcher(text);
        t.width = wm.find() ? Float.parseFloat(wm.group(1)) : 13f;
        int start = text.indexOf("\"centreline\"");
        String body = text.substring(start);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "\\[\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)\\s*\\]")
                .matcher(body);
        java.util.List<float[]> pts = new java.util.ArrayList<float[]>();
        while (m.find()) pts.add(new float[]{Float.parseFloat(m.group(1)),
                Float.parseFloat(m.group(2)), Float.parseFloat(m.group(3))});
        int n = pts.size();
        t.x = new float[n]; t.z = new float[n]; t.y = new float[n];
        for (int i = 0; i < n; i++) {
            t.x[i] = pts.get(i)[0]; t.z[i] = pts.get(i)[1]; t.y[i] = pts.get(i)[2];
        }
        t.finish(); // shipped path incl. v1.9.43 spline resample
        return t;
    }

    public static void main(String[] args) throws Exception {
        // --- sign chain: +input (tilt/drag/key right) -> lean right -> heading
        // increases (forward (sin h,-cos h) rotates toward +X = right).
        GameState g = racing();
        float h0 = g.heading;
        g.gyroEnabled = true; g.gyroLean = 0.6f; g.dragLean = 0;
        for (int i = 0; i < 60; i++) g.update(1f / 60f);
        check(g.lean > 0.2f, "gyro tilt right -> lean right, lean=" + g.lean);
        check(g.heading > h0, "lean right -> heading turns right");

        g = racing(); h0 = g.heading;
        g.gyroEnabled = true; g.gyroLean = -0.6f;
        for (int i = 0; i < 60; i++) g.update(1f / 60f);
        check(g.lean < -0.2f, "gyro tilt left -> lean left, lean=" + g.lean);
        check(g.heading < h0, "lean left -> heading turns left");

        g = racing(); h0 = g.heading;
        g.gyroEnabled = false; g.dragLean = 0.6f; // drag right / D key
        for (int i = 0; i < 60; i++) g.update(1f / 60f);
        check(g.lean > 0.2f && g.heading > h0, "drag right -> lean/turn right");

        g = racing(); h0 = g.heading;
        g.gyroEnabled = false; g.dragLean = -0.6f; // drag left / A key
        for (int i = 0; i < 60; i++) g.update(1f / 60f);
        check(g.lean < -0.2f && g.heading < h0, "drag left -> lean/turn left");

        // --- meshes per gen/colour/detail
        for (int gen = 1; gen <= 4; gen++) {
            String[] names = BikeFactory.colourNames(gen);
            for (int c = 0; c < names.length; c++) {
                for (boolean high : new boolean[]{true, false}) {
                    MeshData m = BikeFactory.buildBike(gen, c, high);
                    validate(m, "gen" + gen + " " + names[c] + (high ? " high" : " low"));
                }
            }
            MeshData hi = BikeFactory.buildBike(gen, 0, true);
            System.out.println("gen" + gen + " high tris=" + hi.triangleCount());
            check(hi.triangleCount() > 8000 && hi.triangleCount() < 95000,
                    "gen" + gen + " tri budget");
            validate(BikeFactory.buildWheel(true, BikeFactory.wheelArgb(gen, 0), gen),
                    "gen" + gen + " front wheel");
            validate(BikeFactory.buildWheel(false, BikeFactory.wheelArgb(gen, 0), gen),
                    "gen" + gen + " rear wheel");
        }

        // --- Deep Armour colourway
        String[] g1 = BikeFactory.colourNames(1);
        int da = -1;
        for (int i = 0; i < g1.length; i++) if (g1[i].equals("Deep Armour")) da = i;
        check(da >= 0, "Gen1 includes Deep Armour");
        int body = BikeFactory.colourArgb(1)[da];
        int r = (body >> 16) & 0xFF, gg = (body >> 8) & 0xFF, b = body & 0xFF;
        check(b > gg && r > gg && r < 90, "Deep Armour is very dark purple: "
                + Integer.toHexString(body));
        check(BikeFactory.wheelArgb(1, da) == 0xFF17181A,
                "Deep Armour black wheels (white pinstripe accent)");

        // --- cockpit rider: no torso/helmet, arms/legs remain
        MeshData full = BikeFactory.buildRider(0xFF1434A4, 0xFFFFFFFF);
        MeshData cock = BikeFactory.buildRiderCockpit(0xFF1434A4, 0xFFFFFFFF);
        validate(full, "full rider"); validate(cock, "cockpit rider");
        check(maxY(cock) < 1.30f, "cockpit rider maxY=" + maxY(cock) + " (no helmet/torso)");
        check(maxY(full) > 1.45f, "full rider maxY=" + maxY(full));
        check(cock.triangleCount() > 1000, "cockpit rider still has arms/legs");

        // --- menu showcase selection mapping: every gen/colour distinct,
        // model builds for the mapped selection, Deep Armour included.
        java.util.Set<Integer> keys = new java.util.HashSet<Integer>();
        for (int gen = 1; gen <= 4; gen++) {
            String[] names = BikeFactory.colourNames(gen);
            for (int c = 0; c < names.length; c++) {
                GameState gs = new GameState();
                gs.selectGeneration(gen);
                gs.selectColour(c, names.length);
                check(gs.gen == gen && gs.colourIdx == c,
                        "showcase selects gen" + gen + " " + names[c]);
                check(keys.add(gs.showcaseSelectionKey()),
                        "showcase key distinct gen" + gen + " colour" + c);
                check(BikeFactory.buildBike(gs.gen, gs.colourIdx, true).triangleCount() > 8000,
                        "showcase model builds gen" + gen + " " + names[c]);
            }
        }
        GameState daState = new GameState();
        daState.selectGeneration(1);
        daState.selectColour(da, g1.length);
        check(daState.showcaseSelectionKey() == 100 + da
                        && BikeFactory.colourNames(daState.gen)[daState.colourIdx].equals("Deep Armour"),
                "showcase Gen1 Deep Armour mapping");

        // --- showcase turntable: auto-rotate, drag pause, delayed resume
        GameState show = new GameState();
        float a0 = show.showcaseAngle;
        for (int i = 0; i < 60; i++) show.updateShowcase(1f / 60f);
        check(show.showcaseAngle > a0 + 0.3f, "showcase auto-rotates");
        show.showcaseDragging = true;
        float aDrag = show.showcaseAngle;
        for (int i = 0; i < 60; i++) show.updateShowcase(1f / 60f);
        check(Math.abs(show.showcaseAngle - aDrag) < 0.001f,
                "showcase pauses while dragging");
        show.showcaseDragging = false;
        show.showcaseResumeDelay = 2.5f;
        show.showcaseVelocity = 0f;
        float aWait = show.showcaseAngle;
        for (int i = 0; i < 60; i++) show.updateShowcase(1f / 60f);
        check(Math.abs(show.showcaseAngle - aWait) < 0.001f,
                "showcase waits before resuming");
        for (int i = 0; i < 240; i++) show.updateShowcase(1f / 60f);
        check(show.showcaseAngle > aWait + 0.3f, "showcase auto-rotate resumes");

        // --- shaped mirror glass outlines per generation
        float[] widths = new float[5], heights = new float[5];
        for (int gen = 1; gen <= 4; gen++) {
            float[][] head = BikeFactory.mirrorHeadShape(gen);
            float[][] right = BikeFactory.mirrorGlassOutline(gen, 1);
            float[][] left = BikeFactory.mirrorGlassOutline(gen, -1);
            check(head.length >= 6 && right.length == head.length
                            && left.length == head.length,
                    "gen" + gen + " mirror outline vertex count=" + right.length);
            float[] rb = bounds(right), lb = bounds(left);
            widths[gen] = rb[1] - rb[0]; heights[gen] = rb[3] - rb[2];
            check(widths[gen] > 0.05f && heights[gen] > 0.04f,
                    "gen" + gen + " mirror glass bounds w=" + widths[gen]
                            + " h=" + heights[gen]);
            check(Math.abs(lb[0] + rb[1]) < 0.001f && Math.abs(lb[1] + rb[0]) < 0.001f
                            && Math.abs(lb[2] - rb[2]) < 0.001f,
                    "gen" + gen + " left mirror mirrors right");
            // glass sits inside housing: outline is head scaled by 0.82
            float hw = 0, hh = 0;
            float[] hb = bounds(head);
            hw = hb[1] - hb[0]; hh = hb[3] - hb[2];
            check(Math.abs(widths[gen] - hw * BikeFactory.MIRROR_GLASS_SCALE) < 0.001f
                            && Math.abs(heights[gen] - hh * BikeFactory.MIRROR_GLASS_SCALE) < 0.001f,
                    "gen" + gen + " glass inside housing (0.82 scale)");
        }
        // v1.7: every generation uses the Gen2 mirror shape (Justin's
        // pick) — head outline identical, glass outline identical up to
        // the per-gen stalk centre.
        float[][] gen2Head = BikeFactory.mirrorHeadShape(2);
        for (int gen = 1; gen <= 4; gen++) {
            float[][] head = BikeFactory.mirrorHeadShape(gen);
            boolean same = head.length == gen2Head.length;
            for (int i = 0; same && i < head.length; i++)
                same = Math.abs(head[i][0] - gen2Head[i][0]) < 0.0001f
                        && Math.abs(head[i][1] - gen2Head[i][1]) < 0.0001f;
            check(same, "gen" + gen + " mirror head = Gen2 shape");
            check(Math.abs(widths[gen] - widths[2]) < 0.0001f
                            && Math.abs(heights[gen] - heights[2]) < 0.0001f,
                    "gen" + gen + " mirror glass bounds = Gen2");
        }
        check(widths[2] > heights[2], "Gen2 mirror wider than tall (swept)");

        // --- front fender rounded nose (v1.7): tip vertices narrow
        for (int gen = 1; gen <= 4; gen++) {
            float[] ang = BikeFactory.frontFenderAngles(gen);
            check(ang[1] > 40f && BikeFactory.FRONT_FENDER_TIP_SCALE < 0.5f,
                    "gen" + gen + " front fender angles/tip scale");
            MeshData bike = BikeFactory.buildBike(gen, 0, true);
            float tipZ = -0.72f - 0.338f
                    * (float) Math.sin(Math.toRadians(ang[1]));
            float tipMaxX = 0f; int tipVerts = 0;
            for (int v = 0; v < bike.vertexCount(); v++) {
                float x = bike.vertices[v * 12], y = bike.vertices[v * 12 + 1],
                        z = bike.vertices[v * 12 + 2];
                // Front fender nose slice: last 3cm of the shell.
                if (z < tipZ + 0.03f && y > 0.38f && y < 0.72f) {
                    tipVerts++;
                    tipMaxX = Math.max(tipMaxX, Math.abs(x));
                }
            }
            check(tipVerts > 0 && tipMaxX < 0.040f,
                    "gen" + gen + " fender nose rounded/narrow tipMaxX="
                            + tipMaxX + " verts=" + tipVerts);
        }

        // --- selectable rider outfits: distinct, valid, rival variety
        check(BikeFactory.riderCount() >= 6 && BikeFactory.riderCount() <= 10,
                "rider outfit count=" + BikeFactory.riderCount());
        java.util.Set<String> riderNames = new java.util.HashSet<String>();
        java.util.Set<Integer> riderNumbers = new java.util.HashSet<Integer>();
        java.util.Set<Integer> riderPatterns = new java.util.HashSet<Integer>();
        java.util.Set<Integer> riderPalettes = new java.util.HashSet<Integer>();
        for (int i = 0; i < BikeFactory.riderCount(); i++) {
            check(riderNames.add(BikeFactory.riderName(i)), "rider name distinct " + i);
            check(riderNumbers.add(BikeFactory.riderNumber(i)), "rider number distinct " + i);
            check(riderPatterns.add(BikeFactory.riderPattern(i)), "rider pattern distinct " + i);
            int palette = BikeFactory.riderSuitArgb(i) * 31
                    + BikeFactory.riderAccentArgb(i) * 17
                    + BikeFactory.riderHelmetArgb(i) * 7
                    + BikeFactory.riderVisorArgb(i);
            check(riderPalettes.add(palette), "rider palette distinct " + i);
            MeshData outfit = BikeFactory.buildRiderOutfit(i, false);
            MeshData outfitCockpit = BikeFactory.buildRiderOutfit(i, true);
            validate(outfit, "rider outfit " + BikeFactory.riderName(i));
            validate(outfitCockpit, "rider cockpit " + BikeFactory.riderName(i));
            check(maxY(outfitCockpit) < 1.30f && outfitCockpit.triangleCount() > 1000,
                    "rider cockpit hides torso/helmet " + i);
            check(hasColour(outfit, BikeFactory.riderSuitArgb(i))
                            && hasColour(outfit, BikeFactory.riderAccentArgb(i))
                            && hasColour(outfit, BikeFactory.riderHelmetArgb(i))
                            && hasColour(outfit, BikeFactory.riderVisorArgb(i)),
                    "rider outfit colours present " + BikeFactory.riderName(i));
        }
        for (int player = 0; player < BikeFactory.riderCount(); player++) {
            GameState gs = new GameState();
            gs.selectRider(player, BikeFactory.riderCount());
            gs.startRace(circleTrack());
            java.util.Set<Integer> field = new java.util.HashSet<Integer>();
            field.add(gs.riderIdx);
            for (GameState.Rival rival : gs.rivals) {
                check(rival.rider != gs.riderIdx, "rival outfit differs from player");
                check(field.add(rival.rider), "rival outfits varied");
            }
            check(field.size() == 6, "six distinct outfits on grid");
        }
        GameState clampState = new GameState();
        clampState.selectRider(-4, BikeFactory.riderCount());
        check(clampState.riderIdx == 0, "rider selection clamps low");
        clampState.selectRider(99, BikeFactory.riderCount());
        check(clampState.riderIdx == BikeFactory.riderCount() - 1,
                "rider selection clamps high");


        // --- tank branding mapping per gen/colour: both types used,
        // Deep Armour roundel, fluo/white wordmark, decals present
        boolean sawRoundel = false, sawWordmark = false;
        for (int gen = 1; gen <= 4; gen++) {
            String[] names = BikeFactory.colourNames(gen);
            for (int c = 0; c < names.length; c++) {
                int badge = BikeFactory.tankBranding(gen, c);
                check(badge == BikeFactory.BADGE_ROUNDEL
                                || badge == BikeFactory.BADGE_WORDMARK,
                        "branding valid gen" + gen + " " + names[c]);
                if (badge == BikeFactory.BADGE_ROUNDEL) sawRoundel = true;
                else sawWordmark = true;
                if (names[c].equals("Deep Armour"))
                    check(badge == BikeFactory.BADGE_ROUNDEL, "Deep Armour roundel");
                if (names[c].contains("Fluo") || names[c].contains("White"))
                    check(badge == BikeFactory.BADGE_WORDMARK,
                            names[c] + " wordmark");
                java.util.List<BikeFactory.Decal> decals =
                        BikeFactory.decals(gen, c);
                check(decals.size() >= 5, "decals gen" + gen + " " + names[c]
                        + " count=" + decals.size());
                for (BikeFactory.Decal dec : decals) {
                    validate(dec.mesh, "decal " + dec.texture);
                    float[] uv = BikeAtlas.region(dec.texture);
                    check(uv[2] > uv[0] && uv[3] > uv[1],
                            "decal in 2048 atlas " + dec.texture);
                }
            }
        }
        check(sawRoundel && sawWordmark, "both roundel and wordmark used");

        // --- tyres: dry slick has no tread blocks (fewer tris), wet has grooves
        for (boolean front : new boolean[]{true, false}) {
            MeshData dry = BikeFactory.buildWheel(front, 0xFF17181A, 1, false);
            MeshData wet = BikeFactory.buildWheel(front, 0xFF17181A, 1, true);
            validate(dry, "dry slick"); validate(wet, "wet tread");
            check(wet.triangleCount() > dry.triangleCount() + 200,
                    (front ? "front" : "rear") + " wet tread tris=" + wet.triangleCount()
                            + " dry slick tris=" + dry.triangleCount());
        }

        // --- terrain profile: trees/buildings ground contact, no floating
        for (float trackY : new float[]{-5f, 0f, 12f, 40f}) {
            check(Math.abs(TerrainProfile.groundY(trackY, 400f)
                    - TerrainProfile.PLANE_Y) < 0.01f,
                    "far ground = plane trackY=" + trackY);
            float prev = TerrainProfile.groundY(trackY, 0f);
            boolean monotonic = true;
            for (float lat = 2f; lat <= 300f; lat += 2f) {
                float y = TerrainProfile.groundY(trackY, lat);
                if (y > prev + 0.001f) monotonic = false;
                if (y < TerrainProfile.PLANE_Y - 0.001f) monotonic = false;
                prev = y;
            }
            check(monotonic, "ground falls monotonically trackY=" + trackY);
            // tree band 24-200m: ground below track, above plane, finite
            float gy = TerrainProfile.groundY(trackY, 60f);
            check(gy <= Math.max(trackY, TerrainProfile.PLANE_Y) && gy >= TerrainProfile.PLANE_Y,
                    "tree ground sane trackY=" + trackY + " gy=" + gy);
        }

        // --- sponsor boards distinct + styles varied
        check(Sponsors.BOARDS.length >= 20, "sponsor count=" + Sponsors.BOARDS.length);
        java.util.Set<String> sponsorNames = new java.util.HashSet<String>();
        java.util.Set<Integer> sponsorStyles = new java.util.HashSet<Integer>();
        for (Sponsors.Board bd : Sponsors.BOARDS) {
            check(sponsorNames.add(bd.text), "sponsor distinct " + bd.text);
            sponsorStyles.add(bd.style);
        }
        check(sponsorStyles.size() >= 4, "sponsor layout styles varied");


        // --- sculpted meshes: high-detail tri counts, rival LOD lighter,
        // Gen1 gold USD fork outers only on gold colourways
        for (int gen = 1; gen <= 4; gen++) {
            MeshData hi = BikeFactory.buildBike(gen, 0, true);
            MeshData lo = BikeFactory.buildBike(gen, 0, false);
            System.out.println("gen" + gen + " sculpted hi=" + hi.triangleCount()
                    + " lo=" + lo.triangleCount());
            check(hi.triangleCount() > 50000 && hi.triangleCount() < 95000,
                    "gen" + gen + " high-detail sculpted tri budget");
            check(lo.triangleCount() < hi.triangleCount() * 0.45f,
                    "gen" + gen + " rival LOD much lighter");
        }
        check(hasColour(BikeFactory.buildBike(1, da, true), 0xFFC9A227),
                "Gen1 Deep Armour gold fork outer tubes");
        int raceBlu = -1;
        for (int i = 0; i < g1.length; i++) if (g1[i].equals("Race Blu")) raceBlu = i;
        check(!hasColour(BikeFactory.buildBike(1, raceBlu, true), 0xFFC9A227),
                "Gen1 Race Blu forks are not gold");
        check(hasColour(BikeFactory.buildBike(1, raceBlu, true), 0xFF10479E),
                "Gen1 Race Blu blue fork outer tubes");

        // --- rider materials: suit matte (20), helmet glossy (21),
        // visor glossy (22); cockpit gloves matte, no helmet vertices
        for (int i = 0; i < BikeFactory.riderCount(); i++) {
            MeshData outfit = BikeFactory.buildRiderOutfit(i, false);
            check(materialCount(outfit, BikeFactory.MATERIAL_MATTE_SUIT) > 1000,
                    "rider " + i + " matte suit vertices");
            check(materialCount(outfit, BikeFactory.MATERIAL_GLOSS_HELMET) > 200,
                    "rider " + i + " glossy helmet vertices");
            check(materialCount(outfit, BikeFactory.MATERIAL_GLOSS_VISOR) > 20,
                    "rider " + i + " glossy visor vertices");
            MeshData cockpit = BikeFactory.buildRiderOutfit(i, true);
            check(materialCount(cockpit, BikeFactory.MATERIAL_MATTE_SUIT) > 500
                            && materialCount(cockpit, BikeFactory.MATERIAL_GLOSS_HELMET) == 0
                            && materialCount(cockpit, BikeFactory.MATERIAL_GLOSS_VISOR) == 0,
                    "rider " + i + " cockpit gloves matte, helmet hidden");
        }

        // --- decel pops: fire on lift-off at rpm, none at steady
        // throttle/idle, cancel on reopen, Gen1 more aggressive than Gen4
        check(decelPops(1, 0.85f, 9000f, 2.0f) >= 3,
                "decel pops fire on abrupt lift-off Gen1");
        check(decelPops(4, 0.85f, 9000f, 2.0f) >= 2,
                "decel pops fire on abrupt lift-off Gen4");
        check(DecelPopModel.generationAggressiveness(1)
                        > DecelPopModel.generationAggressiveness(4),
                "Gen1 decel pops most aggressive");
        DecelPopModel steady = new DecelPopModel();
        int steadyPops = 0;
        for (int i = 0; i < 240; i++)
            if (steady.update(1f / 60f, 0.8f, 9000f, 1) > 0f) steadyPops++;
        check(steadyPops == 0, "no decel pops at steady throttle");
        DecelPopModel idle = new DecelPopModel();
        int idlePops = 0;
        for (int i = 0; i < 120; i++)
            if (idle.update(1f / 60f, 0.8f, 1400f, 1) > 0f) idlePops++;
        for (int i = 0; i < 240; i++)
            if (idle.update(1f / 60f, 0f, 1300f, 1) > 0f) idlePops++;
        check(idlePops == 0, "no decel pops at idle");
        DecelPopModel reopen = new DecelPopModel();
        for (int i = 0; i < 60; i++) reopen.update(1f / 60f, 0.9f, 9500f, 1);
        for (int i = 0; i < 12; i++) reopen.update(1f / 60f, 0f, 9200f, 1);
        check(reopen.isPopping(), "pop train active after lift-off");
        reopen.update(1f / 60f, 0.7f, 9000f, 1);
        check(!reopen.isPopping(), "pop train cancels on throttle reopen");
        // Gentle roll-off pops less than a snapped-shut throttle.
        check(decelPopIntensity(1, true) > decelPopIntensity(1, false),
                "abrupt lift-off pops harder than gentle roll-off");


        // --- PBR + emissive material codes present per generation
        for (int gen = 1; gen <= 4; gen++) {
            MeshData bike = BikeFactory.buildBike(gen, 0, true);
            check(materialCount(bike, BikeFactory.MATERIAL_PAINT) > 500,
                    "gen" + gen + " clearcoat paint vertices");
            check(materialCount(bike, BikeFactory.MATERIAL_EXHAUST) > 200,
                    "gen" + gen + " brushed exhaust vertices");
            check(materialCount(bike, BikeFactory.MATERIAL_EXHAUST_HEAT) > 200,
                    "gen" + gen + " heat-tinted header vertices");
            check(materialCount(bike, BikeFactory.MATERIAL_ANISO_FORK) > 50,
                    "gen" + gen + " anisotropic fork vertices");
            check(materialCount(bike, BikeFactory.MATERIAL_ANISO_DISC) > 200,
                    "gen" + gen + " anisotropic disc vertices");
            check(materialCount(bike, BikeFactory.MATERIAL_EMISSIVE_HEADLIGHT) > 50,
                    "gen" + gen + " emissive headlight vertices");
            check(materialCount(bike, BikeFactory.MATERIAL_EMISSIVE_TAIL) > 20,
                    "gen" + gen + " emissive tail vertices");
            check(materialCount(bike, BikeFactory.MATERIAL_EMISSIVE_INDICATOR) > 20,
                    "gen" + gen + " emissive indicator vertices");
            MeshData wheel = BikeFactory.buildWheel(false, 0xFF17181A, gen, false);
            check(materialCount(wheel, BikeFactory.MATERIAL_TYRE) > 500,
                    "gen" + gen + " tyre micro-grain vertices");
        }
        check(new java.io.File("app/src/main/assets/textures/bike_atlas_2048.png").exists(),
                "single 2048 bike atlas exists");

        // --- render FX model: FOV bounds, blur tiers, IK limits
        check(RenderFxModel.fovBoostDeg(0f, false) == 0f
                        && RenderFxModel.fovBoostDeg(60f, false) <= 7f
                        && RenderFxModel.fovBoostDeg(60f, true) <= 4f
                        && RenderFxModel.fovBoostDeg(60f, false)
                        > RenderFxModel.fovBoostDeg(25f, false),
                "speed FOV bounded and monotonic");
        check(Math.abs(RenderFxModel.easeFov(0f, 7f, 0.016f)) <= 0.15f,
                "FOV easing rate-limited");
        check(RenderFxModel.motionBlurStrength(50f, 0) == 0f
                        && RenderFxModel.motionBlurStrength(50f, 2)
                        > RenderFxModel.motionBlurStrength(50f, 1)
                        && RenderFxModel.motionBlurStrength(5f, 2) == 0f,
                "motion blur quality tiers + low-speed off");
        for (float lean : new float[]{-1f, -0.5f, 0f, 0.5f, 1f}) {
            RenderFxModel.RiderPose pose =
                    RenderFxModel.riderPose(lean, lean * 0.5f, 35f, false);
            check(Math.abs(pose.hangOff) <= 0.17f
                            && Math.abs(pose.torsoRoll) <= 0.44f
                            && pose.kneeOut >= 0f && pose.kneeOut <= 0.14f
                            && Math.abs(pose.headYaw) <= 0.55f
                            && Math.abs(pose.headCounterRoll) <= 0.48f
                            && pose.armReach >= 0f && pose.armReach <= 0.05f,
                    "rider IK within limits lean=" + lean);
            if (lean > 0.4f)
                check(pose.hangOff > 0f && pose.headYaw > 0f
                                && pose.headCounterRoll < 0f,
                        "rider hangs/looks into right corner");
        }

        // --- v1.6 rear shapes: inverted-trapezoid tail outlines
        // (top wider than bottom, rounded corners, gen-varying),
        // shaped tail decal (not a rectangle), shorter fender
        for (int gen = 1; gen <= 4; gen++) {
            float[][] o = BikeFactory.tailOutline(gen, 1f);
            float topW = 0f, botW = 0f, minY = 9f, maxY = -9f;
            for (float[] q : o) {
                minY = Math.min(minY, q[1]); maxY = Math.max(maxY, q[1]);
            }
            for (float[] q : o) {
                if (q[1] > maxY - 0.01f) topW = Math.max(topW, Math.abs(q[0]));
                if (q[1] < minY + 0.01f) botW = Math.max(botW, Math.abs(q[0]));
            }
            check(o.length >= 12 && topW > botW + 0.02f,
                    "gen" + gen + " tail inverted trapezoid top=" + topW
                            + " bottom=" + botW + " pts=" + o.length);
            // v1.8.2: no flat headlight/tail decals; real 3D internals
            // recessed behind curved transparent lens shells.
            boolean flatLampDecal = false;
            for (BikeFactory.Decal dec : BikeFactory.decals(gen, 0))
                if (dec.texture.contains("tail_gen")
                        || dec.texture.contains("headlight_gen"))
                    flatLampDecal = true;
            check(!flatLampDecal, "gen" + gen + " no flat lamp decals");
            MeshData lens = BikeFactory.lensShells(gen);
            validate(lens, "lens shells gen" + gen);
            float lensMinZ = 9f, lensMaxZ = -9f;
            boolean clearMat = false, smokedMat = false;
            for (int i = 0; i < lens.vertexCount(); i++) {
                float z = lens.vertices[i * 12 + 2];
                float mat = lens.vertices[i * 12 + 11];
                lensMinZ = Math.min(lensMinZ, z);
                lensMaxZ = Math.max(lensMaxZ, z);
                if (mat > 60.5f && mat < 61.5f) clearMat = true;
                if (mat > 61.5f && mat < 62.5f) smokedMat = true;
                check(lens.vertices[i * 12 + 9] < 0.6f,
                        "gen" + gen + " lens transparent alpha");
            }
            // v1.8.4: Justin — Gen2/Gen3 headlights had a flat
            // piece in front (the clear lens shell); removed there,
            // internals unchanged. Gen1/Gen4 keep the clear shell,
            // every generation keeps the smoked tail shell.
            boolean clearExpected = gen == 1 || gen == 4;
            // Gen4 shell is the small v1.8.8 housing lens (bulge
            // 14mm from the -0.638 plane), Gen1 the full outline.
            check(clearMat == clearExpected && smokedMat
                            && (!clearExpected || lensMinZ
                                    < (gen == 4 ? -0.650f : -0.655f))
                            && (clearExpected || lensMinZ > 0.5f)
                            && lensMaxZ > 0.75f,
                    "gen" + gen + " lens shells clear=" + clearMat
                            + " smoked=" + smokedMat + " z "
                            + lensMinZ + ".." + lensMaxZ);
            // Emissive lamp internals span real depth (not one plane).
            MeshData bike = BikeFactory.buildBikeLod(gen, 0, 0);
            float headMin = 9f, headMax = -9f, tailMin = 9f, tailMax = -9f;
            int reflectorVerts = 0;
            for (int i = 0; i < bike.vertexCount(); i++) {
                float z = bike.vertices[i * 12 + 2];
                float mat = bike.vertices[i * 12 + 11];
                if (mat > 29.5f && mat < 30.5f) {
                    headMin = Math.min(headMin, z);
                    headMax = Math.max(headMax, z);
                }
                if (mat > 30.5f && mat < 31.5f && z > 0.5f) {
                    tailMin = Math.min(tailMin, z);
                    tailMax = Math.max(tailMax, z);
                }
                if (mat > 62.5f && mat < 63.5f) reflectorVerts++;
            }
            check(headMax - headMin > 0.025f && tailMax - tailMin > 0.012f
                            && reflectorVerts > 40,
                    "gen" + gen + " lamp internal depth head="
                            + (headMax - headMin) + " tail="
                            + (tailMax - tailMin)
                            + " reflectorVerts=" + reflectorVerts);
        }
        float[][] g3 = BikeFactory.tailOutline(3, 1f);
        float[][] g4 = BikeFactory.tailOutline(4, 1f);
        check((g3[0][1] - g3[6][1]) != (g4[0][1] - g4[6][1]),
                "tail outline proportions vary by generation");

        // --- v1.8.4: taillight height another 2/3 (Justin: "Make
        // it 2/3 the height again") = 4/9 of v1.8.2, 2/3 of v1.8.3,
        // every generation. Outline, smoked lens shell and emissive
        // emitter/pipe cluster all scale; width/centre unchanged.
        float[] prevTailH = {0.132f, 0.116f, 0.136f, 0.108f};
        float[] prevTailW = {0.236f, 0.248f, 0.224f, 0.256f};
        // Measured emissive-cluster vertex extents on the v1.8.2 mesh
        // (tessellated pipes do not reach theoretical centre+radius).
        float[] prevClusterH = {0.116f, 0.096704f, 0.113891f, 0.082991f};
        for (int gen = 1; gen <= 4; gen++) {
            float[][] o = BikeFactory.tailOutline(gen, 1f);
            float minX = 9f, maxX = -9f, minY = 9f, maxY = -9f;
            for (float[] q : o) {
                minX = Math.min(minX, q[0]); maxX = Math.max(maxX, q[0]);
                minY = Math.min(minY, q[1]); maxY = Math.max(maxY, q[1]);
            }
            float ratio = (maxY - minY) / prevTailH[gen - 1];
            check(Math.abs(ratio - 4f / 9f) < 0.001f
                            && Math.abs(ratio / (2f / 3f) - 2f / 3f) < 0.001f
                            && Math.abs(BikeFactory.tailHeight(gen)
                                    / BikeFactory.previousTailHeight(gen)
                                    - 4f / 9f) < 0.001f
                            && Math.abs(BikeFactory.previousTailHeight(gen)
                                    - prevTailH[gen - 1]) < 0.0001f,
                    "gen" + gen + " tail height 4/9 of v1.8.2 (2/3 of"
                            + " v1.8.3) ratio=" + ratio
                            + " h=" + (maxY - minY));
            // Width: Gen1 unchanged; Gen2-4 2/3 of v1.8.4 (v1.8.5).
            float expectedW = prevTailW[gen - 1]
                    * BikeFactory.tailWidthScale(gen);
            check(Math.abs((maxX - minX) - expectedW) < 0.001f
                            && Math.abs((maxY + minY) / 2f - 0.94f) < 0.001f
                            && Math.abs((maxX + minX) / 2f) < 0.001f,
                    "gen" + gen + " tail width/centre w="
                            + (maxX - minX) + " expected=" + expectedW);
            // Smoked lens shell (material 62) height: 0.97x outline.
            MeshData lens = BikeFactory.lensShells(gen);
            float lMin = 9f, lMax = -9f;
            for (int i = 0; i < lens.vertexCount(); i++) {
                float mat = lens.vertices[i * 12 + 11];
                if (mat > 61.5f && mat < 62.5f) {
                    float yy = lens.vertices[i * 12 + 1];
                    lMin = Math.min(lMin, yy); lMax = Math.max(lMax, yy);
                }
            }
            check(Math.abs((lMax - lMin) / (prevTailH[gen - 1] * 0.97f)
                            - 4f / 9f) < 0.002f,
                    "gen" + gen + " smoked lens height 4/9 of v1.8.2 h="
                            + (lMax - lMin));
            // Emissive emitter/pipe cluster (material 31, rear, above
            // plate reflector) height vs recorded v1.8.2 cluster.
            MeshData bike = BikeFactory.buildBikeLod(gen, 0, 0);
            float eMin = 9f, eMax = -9f;
            for (int i = 0; i < bike.vertexCount(); i++) {
                float mat = bike.vertices[i * 12 + 11];
                float yy = bike.vertices[i * 12 + 1];
                float zz = bike.vertices[i * 12 + 2];
                if (mat > 30.5f && mat < 31.5f && zz > 0.7f && yy > 0.8f) {
                    eMin = Math.min(eMin, yy); eMax = Math.max(eMax, yy);
                }
            }
            float eRatio = (eMax - eMin) / prevClusterH[gen - 1];
            check(Math.abs(eRatio - 4f / 9f) < 0.02f,
                    "gen" + gen + " emitter cluster height 4/9 of v1.8.2"
                            + " ratio=" + eRatio + " h=" + (eMax - eMin));
        }


        // --- v1.8.4: Gen2/Gen3 flat headlight front piece removed,
        // clear lens verts only Gen1/Gen4. v1.8.5 then removed the
        // black headlight rim ring on Gen2-4 (see below), so LOD0
        // counts drop by exactly the ring tube triangles there;
        // Gen1 count is identical to v1.8.3/v1.8.4.
        int[] v184Lod0Tris = {68832, 67496, 61522, 61642}; // Gen1 -12 v1.9.3 rect screen box removed
        int[] ringTris = {0, 240, 216, 216};
        for (int gen = 1; gen <= 4; gen++) {
            MeshData bike = BikeFactory.buildBikeLod(gen, 0, 0);
            MeshData lens = BikeFactory.lensShells(gen);
            int clearVerts = 0, smokedVerts = 0;
            for (int i = 0; i < lens.vertexCount(); i++) {
                float mat = lens.vertices[i * 12 + 11];
                if (mat > 60.5f && mat < 61.5f) clearVerts++;
                if (mat > 61.5f && mat < 62.5f) smokedVerts++;
            }
            // Gen2 additionally -2,400 tris from v1.8.7 arch/circle
            // removal and -80 from v1.9.7 Gen1-shaped cluster housing
            // (asserted in the v1.8.7 block below).
            // Gen4 superseded by the v1.8.8 headlight rebuild
            // (63,140 tris; asserted in the v1.8.8 block below).
            int[] sculptTris = {3656, 116, 2256, 0}; // v1.9.26 Gen1-3 sculpt
            // v1.9.33 Gen2 headlight reference rework adds tris;
            // v1.9.34 uniform-height eye (5->4 outline points)
            // removes 48; Gen3 eyebrow removal removes 156.
            int gen2Rework = gen == 2 ? 1486 - 48 : 0;
            int gen3BrowRemoved = gen == 3 ? 156 : 0;
            check(bike.triangleCount()
                            == (gen == 4 ? 63140
                                    : v184Lod0Tris[gen - 1]
                                            - ringTris[gen - 1]
                                            - (gen == 2 ? 2480 : 0)
                                            + sculptTris[gen - 1]
                                            + gen2Rework
                                            - gen3BrowRemoved)
                            && smokedVerts == 192
                            && (gen == 2 || gen == 3
                                    ? clearVerts == 0 : clearVerts > 0),
                    "gen" + gen + " v1.8.5 lamp change only: bike tris="
                            + bike.triangleCount() + " clearVerts="
                            + clearVerts + " smokedVerts=" + smokedVerts);
        }

        // --- v1.8.5: Gen2-4 taillight 2/3 width, Gen1 unchanged;
        // heights unchanged from v1.8.4; black headlight ring
        // removed Gen2-4, retained Gen1.
        float[] v184TailW = {0.236f, 0.248f, 0.224f, 0.256f};
        float[] v184TailH = {0.0587f, 0.0516f, 0.0604f, 0.0480f};
        // Measured v1.8.4 emissive-cluster widths (pipe radius is
        // not scaled, so cluster ratio sits slightly above 2/3).
        float[] v184ClusterW = {0.1760f, 0.2117f, 0.1876f, 0.2082f};
        // Black-plastic verts in the headlight ring band
        // (z -0.652..-0.628, lamp height): v1.8.4 counts included
        // the rim ring tube; v1.8.5 Gen2-4 keep only projector
        // barrel fronts there.
        int[] v184RingBandVerts = {145, 224, 178, 184};
        for (int gen = 1; gen <= 4; gen++) {
            float[][] o = BikeFactory.tailOutline(gen, 1f);
            float minX = 9f, maxX = -9f, minY = 9f, maxY = -9f;
            for (float[] q : o) {
                minX = Math.min(minX, q[0]); maxX = Math.max(maxX, q[0]);
                minY = Math.min(minY, q[1]); maxY = Math.max(maxY, q[1]);
            }
            float wRatio = (maxX - minX) / v184TailW[gen - 1];
            float expectedRatio = gen == 1 ? 1f : 2f / 3f;
            check(Math.abs(wRatio - expectedRatio) < 0.001f
                            && Math.abs(BikeFactory.tailWidth(gen)
                                    / BikeFactory.previousTailWidth(gen)
                                    - expectedRatio) < 0.001f
                            && Math.abs(BikeFactory.previousTailWidth(gen)
                                    - v184TailW[gen - 1]) < 0.0001f
                            && Math.abs((maxY - minY)
                                    - v184TailH[gen - 1]) < 0.0005f,
                    "gen" + gen + " tail width ratio=" + wRatio
                            + " w=" + (maxX - minX)
                            + " h unchanged=" + (maxY - minY));
            // Smoked lens shell width follows the outline (0.97x).
            MeshData lens = BikeFactory.lensShells(gen);
            float lMinX = 9f, lMaxX = -9f;
            for (int i = 0; i < lens.vertexCount(); i++) {
                float mat = lens.vertices[i * 12 + 11];
                if (mat > 61.5f && mat < 62.5f) {
                    float xx = lens.vertices[i * 12];
                    lMinX = Math.min(lMinX, xx);
                    lMaxX = Math.max(lMaxX, xx);
                }
            }
            check(Math.abs((lMaxX - lMinX)
                            / (v184TailW[gen - 1] * 0.97f)
                            - expectedRatio) < 0.01f,
                    "gen" + gen + " smoked lens width ratio="
                            + ((lMaxX - lMinX)
                                    / (v184TailW[gen - 1] * 0.97f)));
            // Emitter/pipe cluster width + headlight ring band.
            MeshData bike = BikeFactory.buildBikeLod(gen, 0, 0);
            float eMinX = 9f, eMaxX = -9f;
            int ringBandVerts = 0;
            for (int i = 0; i < bike.vertexCount(); i++) {
                float xx = bike.vertices[i * 12];
                float yy = bike.vertices[i * 12 + 1];
                float zz = bike.vertices[i * 12 + 2];
                float mat = bike.vertices[i * 12 + 11];
                if (mat > 30.5f && mat < 31.5f && zz > 0.7f && yy > 0.8f) {
                    eMinX = Math.min(eMinX, xx);
                    eMaxX = Math.max(eMaxX, xx);
                }
                if (mat > 57.5f && mat < 58.5f && zz < -0.628f
                        && zz > -0.652f && yy > 0.75f && yy < 1.03f)
                    ringBandVerts++;
            }
            float cRatio = (eMaxX - eMinX) / v184ClusterW[gen - 1];
            check(Math.abs(cRatio - expectedRatio) < 0.02f,
                    "gen" + gen + " emitter cluster width ratio="
                            + cRatio + " w=" + (eMaxX - eMinX));
            // Gen2 ring band now holds v1.9.33 bezel/nose/DRL-rib
            // geometry (840 verts since the v1.9.34 eye reshape),
            // not a ring. Gen4 ring band now holds rebuilt cowl seams/housing
            // (v1.8.8), not a ring; ring absence is asserted via
            // headlightRingPresent + the v1.8.8 block.
            check(BikeFactory.headlightRingPresent(gen) == (gen == 1)
                            && (gen == 1
                                    ? ringBandVerts
                                            == v184RingBandVerts[gen - 1]
                                    : gen == 4 ? ringBandVerts == 365
                                    : gen == 2 ? ringBandVerts == 840
                                    : ringBandVerts
                                            < v184RingBandVerts[gen - 1] / 2),
                    "gen" + gen + " headlight black ring "
                            + (gen == 1 ? "retained" : "removed")
                            + " ringBandVerts=" + ringBandVerts
                            + " v1.8.4=" + v184RingBandVerts[gen - 1]);
        }

        // --- v1.8.6: all headlights 2/3 size (Justin: "Make all
        // the headlights 2/3 the size"). Housing outline, emissive
        // internals and clear lens shell (Gen1/Gen4) scale width,
        // height and depth about the centre anchor; centre height
        // and lens plane unchanged, triangle counts identical to
        // v1.8.5 (same geometry, uniformly scaled), cowl/other
        // parts untouched.
        float[] v185HeadW = {0.270f, 0.430f, 0.250f, 0.400f};
        float[] v185HeadH = {0.190f, 0.240f, 0.215f, 0.222f};
        float[] headCentreY = {0.900f, 0.895f, 0.8925f, 0.901f};
        // Measured v1.8.5 emissive headlight cluster extents.
        float[] v185EmissiveW = {0.046000f, 0.417330f, 0.481374f, 0.456139f};
        float[] v185EmissiveH = {0.091000f, 0.170397f, 0.177312f, 0.154580f};
        int[] v185Lod0Tris = {68832, 67256, 61306, 61426};
        for (int gen = 1; gen <= 4; gen++) {
            float[][] o = BikeFactory.headlightOutline(gen);
            float minX = 9f, maxX = -9f, minY = 9f, maxY = -9f;
            for (float[] q : o) {
                minX = Math.min(minX, q[0]); maxX = Math.max(maxX, q[0]);
                minY = Math.min(minY, q[1]); maxY = Math.max(maxY, q[1]);
            }
            check(Math.abs((maxX - minX) / v185HeadW[gen - 1]
                            - 2f / 3f) < 0.001f
                            && Math.abs((maxY - minY) / v185HeadH[gen - 1]
                                    - (gen == 2 ? 4f / 9f : 2f / 3f)) < 0.001f
                            && Math.abs((maxX + minX) / 2f) < 0.0001f
                            && Math.abs((maxY + minY) / 2f
                                    - headCentreY[gen - 1]) < 0.0001f
                            && Math.abs(BikeFactory.headlightWidth(gen)
                                    / BikeFactory.previousHeadlightWidth(gen)
                                    - 2f / 3f) < 0.001f
                            && Math.abs(BikeFactory.headlightHeight(gen)
                                    / BikeFactory.previousHeadlightHeight(gen)
                                    - (gen == 2 ? 4f / 9f : 2f / 3f)) < 0.001f
                            && Math.abs(BikeFactory.previousHeadlightWidth(gen)
                                    - v185HeadW[gen - 1]) < 0.0001f
                            && Math.abs(BikeFactory.previousHeadlightHeight(gen)
                                    - v185HeadH[gen - 1]) < 0.0001f
                            && Math.abs(BikeFactory.headlightCentreY(gen)
                                    - headCentreY[gen - 1]) < 0.0001f,
                    "gen" + gen + " headlight outline 2/3 w="
                            + (maxX - minX) + " h=" + (maxY - minY)
                            + " centreY=" + ((maxY + minY) / 2f));
            MeshData bike = BikeFactory.buildBikeLod(gen, 0, 0);
            float eMinX = 9f, eMaxX = -9f, eMinY = 9f, eMaxY = -9f;
            for (int i = 0; i < bike.vertexCount(); i++) {
                float mat = bike.vertices[i * 12 + 11];
                if (mat > 29.5f && mat < 30.5f) {
                    float xx = bike.vertices[i * 12];
                    float yy = bike.vertices[i * 12 + 1];
                    eMinX = Math.min(eMinX, xx); eMaxX = Math.max(eMaxX, xx);
                    eMinY = Math.min(eMinY, yy); eMaxY = Math.max(eMaxY, yy);
                }
            }
            // Gen2 superseded by v1.8.7 arch/circle removal below:
            // emissive cluster is now the twin projectors only.
            // Gen4 superseded by v1.8.8 rebuild: twin projectors
            // high + low DRL slashes (asserted below).
            check(gen == 2
                            ? Math.abs((eMaxX - eMinX) - 0.218667f) < 0.001f
                                    && Math.abs((eMaxY - eMinY)
                                            - 0.051948f) < 0.001f
                                    && bike.triangleCount()
                                            == 64776 + 116 + 1486 - 48
                            : gen == 3
                            // v1.9.35 V-tilt DRLs (eyebrows removed v1.9.34): emissive
                            // cluster is projector + vertical DRLs.
                            ? Math.abs((eMaxX - eMinX) - 0.165671f) < 0.001f
                                    && Math.abs((eMaxY - eMinY)
                                            - 0.105685f) < 0.001f
                                    && bike.triangleCount()
                                            == v185Lod0Tris[2] + 2256 - 156
                            : gen == 4
                            ? Math.abs((eMaxX - eMinX) - 0.314734f) < 0.001f
                                    && Math.abs((eMaxY - eMinY)
                                            - 0.138137f) < 0.001f
                                    && bike.triangleCount() == 63140
                            : Math.abs((eMaxX - eMinX)
                                            / v185EmissiveW[gen - 1]
                                            - 2f / 3f) < 0.002f
                                    && Math.abs((eMaxY - eMinY)
                                            / v185EmissiveH[gen - 1]
                                            - 2f / 3f) < 0.002f
                                    && bike.triangleCount()
                                            == v185Lod0Tris[gen - 1]
                                            + new int[]{3656, 116, 2256, 0}[gen - 1],
                    "gen" + gen + " headlight internals 2/3 emissiveW="
                            + (eMaxX - eMinX) + " emissiveH="
                            + (eMaxY - eMinY) + " tris="
                            + bike.triangleCount());
            // Clear lens shell (Gen1/Gen4) follows at 0.94x outline.
            MeshData lens = BikeFactory.lensShells(gen);
            float lMinX = 9f, lMaxX = -9f, lMinY = 9f, lMaxY = -9f;
            int clearVerts = 0;
            for (int i = 0; i < lens.vertexCount(); i++) {
                float mat = lens.vertices[i * 12 + 11];
                if (mat > 60.5f && mat < 61.5f) {
                    clearVerts++;
                    float xx = lens.vertices[i * 12];
                    float yy = lens.vertices[i * 12 + 1];
                    lMinX = Math.min(lMinX, xx); lMaxX = Math.max(lMaxX, xx);
                    lMinY = Math.min(lMinY, yy); lMaxY = Math.max(lMaxY, yy);
                }
            }
            // Gen4 clear shell covers only the small rebuilt
            // housing (156x68mm at 0.94 scale), v1.8.8.
            check(gen == 2 || gen == 3 ? clearVerts == 0
                            : gen == 4
                            ? Math.abs((lMaxX - lMinX) - 0.14664f) < 0.001f
                                    && Math.abs((lMaxY - lMinY)
                                            - 0.06392f) < 0.001f
                            : Math.abs((lMaxX - lMinX)
                                            / (v185HeadW[gen - 1] * 0.94f)
                                            - 2f / 3f) < 0.002f
                                    && Math.abs((lMaxY - lMinY)
                                            / (v185HeadH[gen - 1] * 0.94f)
                                            - 2f / 3f) < 0.002f,
                    "gen" + gen + " clear lens shell 2/3 clearVerts="
                            + clearVerts + " w="
                            + (clearVerts > 0 ? lMaxX - lMinX : 0f));
        }

        // --- v1.8.7: Gen2 headlight cleanup (Justin: remove the two
        // light grey arches above the main assembly and the 3 round
        // grey circles below each side). Brow DRL pipes + six
        // position-light cups/emitters gone; twin projectors,
        // housing, winglets, indicators, cowl and other generations
        // unchanged. Tri drops equal exactly the removed geometry.
        // Gen4 row is the v1.8.8 rebuild count (was 61426/22164/
        // 7862 in v1.8.6/v1.8.7); Gen1/3 unchanged, Gen2 drop below.
        int[][] v186Tris = {{68832, 25254, 7882}, {67256, 24922, 7906},
                {61306, 22086, 7828}, {63140, 23174, 8141}};
        // +80/32/24 from v1.9.7: Gen2 cluster housing = Gen1 shape.
        int[] gen2Removed = {2480, 1304, 80};
        for (int gen = 1; gen <= 4; gen++) {
            for (int lod = 0; lod <= 2; lod++) {
                int tris = BikeFactory.buildBikeLod(gen, 0, lod)
                        .triangleCount();
                int expected = v186Tris[gen - 1][lod]
                        - (gen == 2 ? gen2Removed[lod] : 0)
                        + (gen == 2 ? new int[]{1486, 1078, 156}[lod] : 0)
                        // v1.9.34: Gen2 uniform-height eye,
                        // Gen3 eyebrows removed.
                        - (gen == 2 ? new int[]{48, 48, 28}[lod] : 0)
                        - (gen == 3 ? new int[]{156, 120, 20}[lod] : 0)
                        // v1.9.35 V-tilt tube tessellation (lod2).
                        + (gen == 2 && lod == 2 ? 10 : 0)
                        // v1.9.36 Gen2 headlight 2/3 height:
                        // lod2 decimation merges 12 squashed tris.
                        - (gen == 2 && lod == 2 ? 12 : 0)
                        // v1.9.37 stronger V/closer eyes:
                        // lod2 decimation merges 2 more tris.
                        - (gen == 2 && lod == 2 ? 2 : 0)
                        - (gen == 3 && lod == 2 ? 8 : 0)
                        + (lod == 0 ? new int[]{3656, 116, 2256, 0}[gen - 1] : 0);
                check(tris == expected,
                        "v1.8.7 gen" + gen + " lod" + lod + " tris="
                                + tris + " expected=" + expected);
            }
        }
        // Flat rectangular brow panel above each headlight at 2/3
        // size (Justin, v1.8.7), every generation, all axes; tri
        // counts above already prove no other geometry changed.
        float[][] prevBrow = {{0.235f, 0.042f, 0.150f},
                {0.300f, 0.028f, 0.120f}, {0.205f, 0.038f, 0.135f},
                {0.315f, 0.040f, 0.140f}};
        for (int gen = 1; gen <= 4; gen++) {
            float[] brow = BikeFactory.browPanelSize(gen);
            float[] prev = BikeFactory.previousBrowPanelSize(gen);
            boolean ok = true;
            for (int a = 0; a < 3; a++)
                ok &= Math.abs(prev[a] - prevBrow[gen - 1][a]) < 0.0001f
                        && Math.abs(brow[a] / prev[a] - 2f / 3f) < 0.001f;
            check(ok, "v1.8.7 gen" + gen + " brow panel 2/3 size="
                    + brow[0] + "x" + brow[1] + "x" + brow[2]);
        }
        {
            // No emissive arch/circle geometry left on Gen2: v1.9.33
            // emissive cluster is twin projectors + outer LED blocks
            // + straight lower DRL strips only (892 verts).
            MeshData g2 = BikeFactory.buildBikeLod(2, 0, 0);
            float eMinX = 9f, eMaxX = -9f, eMinY = 9f, eMaxY = -9f;
            int emissVerts = 0;
            for (int i = 0; i < g2.vertexCount(); i++) {
                float mat = g2.vertices[i * 12 + 11];
                if (mat > 29.5f && mat < 30.5f) {
                    emissVerts++;
                    float xx = g2.vertices[i * 12];
                    float yy = g2.vertices[i * 12 + 1];
                    eMinX = Math.min(eMinX, xx); eMaxX = Math.max(eMaxX, xx);
                    eMinY = Math.min(eMinY, yy); eMaxY = Math.max(eMaxY, yy);
                }
            }
            check(emissVerts == 892
                            && Math.abs((eMaxX - eMinX) - 0.218667f) < 0.001f
                            && Math.abs((eMaxY - eMinY) - 0.051948f) < 0.001f
                            && GenerationRegistry.entry(2).positionLights
                                    .contains("removed at user direction"),
                    "v1.8.7 gen2 arches/circles absent emissVerts="
                            + emissVerts + " emissW=" + (eMaxX - eMinX)
                            + " emissH=" + (eMaxY - eMinY));
        }

        // --- v1.8.8: Gen4 headlight rebuilt from scratch from
        // Justin's reference screenshots (compact twin projectors
        // in a small black housing high in the painted cowl, low
        // DRL slashes). Other generations unchanged (tri counts
        // above); cowl face keeps v1.8.6 2/3 outline, brow panel
        // its v1.8.7 2/3 size.
        {
            float[][] o = BikeFactory.gen4LampOutline();
            float minX = 9f, maxX = -9f, minY = 9f, maxY = -9f;
            for (float[] q : o) {
                minX = Math.min(minX, q[0]); maxX = Math.max(maxX, q[0]);
                minY = Math.min(minY, q[1]); maxY = Math.max(maxY, q[1]);
            }
            check(Math.abs((maxX - minX) - 0.156f) < 0.001f
                            && Math.abs((maxY - minY) - 0.068f) < 0.001f
                            && Math.abs((maxY + minY) / 2f - 0.952f) < 0.001f
                            && (maxX - minX) < BikeFactory.headlightWidth(4) * 0.65f,
                    "v1.8.8 gen4 lamp housing compact 156x68mm high w="
                            + (maxX - minX) + " h=" + (maxY - minY));
            // Emissive geometry: two projector clusters high
            // (y>0.92, split left/right of centre) and DRL slashes
            // low (y<0.89) rising toward the outside.
            MeshData g4bike = BikeFactory.buildBikeLod(4, 0, 0);
            int projL = 0, projR = 0, drlVerts = 0;
            float drlInnerY = -9f, drlOuterY = -9f;
            for (int i = 0; i < g4bike.vertexCount(); i++) {
                float mat = g4bike.vertices[i * 12 + 11];
                if (mat < 29.5f || mat > 30.5f) continue;
                float xx = g4bike.vertices[i * 12];
                float yy = g4bike.vertices[i * 12 + 1];
                if (yy > 0.92f && xx < -0.01f) projL++;
                if (yy > 0.92f && xx > 0.01f) projR++;
                if (yy < 0.89f) {
                    drlVerts++;
                    if (Math.abs(xx) < 0.07f)
                        drlInnerY = Math.max(drlInnerY, yy);
                    if (Math.abs(xx) > 0.13f)
                        drlOuterY = Math.max(drlOuterY, yy);
                }
            }
            check(projL > 40 && projR > 40 && drlVerts > 40
                            && drlOuterY > drlInnerY + 0.015f
                            && !BikeFactory.headlightRingPresent(4)
                            && GenerationRegistry.entry(4).headlight
                                    .contains("VTX 2025 MT-09 SP V4")
                            && GenerationRegistry.entry(4).positionLights
                                    .contains("DRL slashes"),
                    "v1.8.8 gen4 twin projectors + low DRL slashes"
                            + " projL=" + projL + " projR=" + projR
                            + " drl=" + drlVerts + " innerY=" + drlInnerY
                            + " outerY=" + drlOuterY);
            int lod0 = BikeFactory.buildBikeLod(4, 0, 0).triangleCount();
            int lod1 = BikeFactory.buildBikeLod(4, 0, 1).triangleCount();
            int lod2 = BikeFactory.buildBikeLod(4, 0, 2).triangleCount();
            check(lod0 == 63140 && lod1 == 23174 && lod2 == 8141
                            && lod0 < 95000 && lod1 < lod0 * 0.45f
                            && lod2 < 12000,
                    "v1.8.8 gen4 LOD budgets " + lod0 + "/" + lod1
                            + "/" + lod2);
        }

        // --- v1.8 dynamics: lean/speed/radius, counter-steer, grip
        // circles, weight transfer, torque curve, front light
        BikeSpec spec1 = BikeSpec.forGen(null, 1);
        BikeSpec spec3 = BikeSpec.forGen(null, 3);
        check(Math.abs(spec1.peakTorqueNm() - 87.5f) < 0.1f
                        && Math.abs(spec3.peakTorqueNm() - 93f) < 0.1f
                        && Math.abs(spec1.peakPowerPs() - 115f) < 0.1f
                        && Math.abs(spec3.peakPowerPs() - 119f) < 0.1f,
                "spec peaks Gen1 87.5Nm/115PS Gen3 93Nm/119PS");
        check(spec1.torqueNm(5000f) > 78f && spec3.torqueNm(5000f) > 85f,
                "CP3 punchy midrange torque");
        try {
            String json = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get("app/src/main/assets/bike_specs.json")),
                    "UTF-8");
            BikeSpec[] parsed = BikeSpec.parse(json);
            check(parsed[0].wetWeightKg == 188f && parsed[2].wheelbaseM == 1.43f
                            && Math.abs(parsed[3].torqueNm(7000f) - 93f) < 0.1f,
                    "bike_specs.json parsed at runtime values");
        } catch (Exception e) {
            check(false, "bike_specs.json readable: " + e);
        }
        float leanFast = BikeDynamics.leanForSpeedRadius(40f, 120f);
        check(leanFast > 0.9f && leanFast < 1.05f
                        && BikeDynamics.leanForSpeedRadius(20f, 120f) < leanFast
                        && BikeDynamics.leanForSpeedRadius(40f, 300f) < leanFast,
                "lean atan(v^2/gr) monotonic speed/radius");
        check(BikeDynamics.maxLean(40f, false) > 0.96f
                        && BikeDynamics.maxLean(40f, false) <= 1.05f
                        && BikeDynamics.maxLean(40f, true) < 0.80f
                        && BikeDynamics.maxLean(4f, false)
                                < BikeDynamics.maxLean(40f, false),
                "lean cap 55-60deg dry, less wet/low speed");
        BikeDynamics dyn = new BikeDynamics();
        float minSteer = 0f;
        for (int i = 0; i < 90; i++) {
            dyn.step(spec1, 1f, 0.4f, 0f, 30f, 7000f, 3, 0.004f, 0f,
                    1.45f, false, 1f / 60f);
            minSteer = Math.min(minSteer, dyn.steerAngle);
        }
        check(dyn.lean > 0.85f && minSteer < -0.01f,
                "counter-steer flicks left rolling right, lean=" + dyn.lean
                        + " minSteer=" + minSteer);
        check(BikeDynamics.gripCircleUse(0f, 0f, 1000f, 1.45f) == 0f
                        && BikeDynamics.gripCircleUse(1450f, 0f, 1000f, 1.45f) > 0.99f
                        && BikeDynamics.gripCircleUse(1000f, 1000f, 1000f, 1.45f) > 0.95f,
                "grip circle combined-force saturation");
        check(BikeDynamics.frontLoadFraction(spec1, -9f)
                        > BikeDynamics.frontLoadFraction(spec1, 0f)
                        && BikeDynamics.frontLoadFraction(spec1, 9f)
                                < BikeDynamics.frontLoadFraction(spec1, 0f),
                "weight transfer braking front / accel rear");
        BikeDynamics dynBrake = new BikeDynamics();
        for (int i = 0; i < 60; i++)
            dynBrake.step(spec1, 0f, 0f, 1f, 35f, 6000f, 3, 0f, 0f,
                    1.45f, false, 1f / 60f);
        check(dynBrake.forkTravel > 0.04f && dynBrake.pitch > 0.02f
                        && dynBrake.accel < -6f,
                "fork dive + nose-down pitch under braking fork="
                        + dynBrake.forkTravel);
        BikeDynamics dynAccel = new BikeDynamics();
        for (int i = 0; i < 60; i++)
            dynAccel.step(spec1, 0f, 1f, 0f, 18f, 7500f, 1, 0f, 0f,
                    1.45f, false, 1f / 60f);
        check(dynAccel.rearTravel > 0.03f && dynAccel.frontLoadFrac < 0.38f
                        && dynAccel.frontLift > 0.2f && dynAccel.accel > 5f,
                "rear squat + front light under hard acceleration load="
                        + dynAccel.frontLoadFrac);
        BikeDynamics dynSpin = new BikeDynamics();
        for (int i = 0; i < 60; i++)
            dynSpin.step(spec1, 0f, 0.3f, 0f, 31f, 7000f, 3, 0f, 0f,
                    1.45f, false, 1f / 60f);
        check(Math.abs(dynSpin.rearSpin - 100f) < 12f
                        && Math.abs(dynSpin.chainPhase
                                - dynSpin.rearSpin * 0.108f) < 0.01f,
                "wheel spin = ground speed/radius, chain follows sprocket");

        // --- surface grip: ordering, temp curve, rubber build-up
        SurfaceGrip sg = new SurfaceGrip();
        sg.reset(SurfaceGrip.State.WET);
        sg.tyreTempC = 95f;
        float muLine = sg.muAt(0f, 0f, 6.5f, 25f);
        float muOffline = sg.muAt(4.5f, 0f, 6.5f, 25f);
        float muKerb = sg.muAt(7.0f, 0f, 6.5f, 25f);
        float muPaint = sg.muAt(6.3f, 0f, 6.5f, 25f);
        float muGrass = sg.muAt(9f, 0f, 6.5f, 25f);
        check(muLine > muOffline && muOffline > muPaint
                        && muPaint > muKerb && muKerb > muGrass,
                "wet grip ordering line>offline>paint>kerb>grass");
        check(SurfaceGrip.tempFactor(35f) < SurfaceGrip.tempFactor(95f)
                        && SurfaceGrip.tempFactor(130f)
                                < SurfaceGrip.tempFactor(95f),
                "tyre temp grip cold<optimal>overheated");
        check(SurfaceGrip.baseMu(SurfaceGrip.State.DRY)
                        == SurfaceGrip.baseMu(SurfaceGrip.State.DAMP)
                        && SurfaceGrip.baseMu(SurfaceGrip.State.DAMP)
                                == SurfaceGrip.baseMu(SurfaceGrip.State.WET),
                "base mu weather-neutral v1.9.8 (handling factor carries weather)");
        float rubber0 = sg.rubberBuild;
        for (int i = 0; i < 600; i++) sg.update(1f / 60f, 1f, 0.8f, 0f, 30f);
        check(sg.rubberBuild > rubber0 && sg.rubberBuild <= 1f
                        && sg.tyreTempC > 60f,
                "rubber builds capped, tyres warm with load");

        // --- racing line: bounds, corner point ordering, speed profile
        TrackData circle = circleTrack();
        RacingLine rl = RacingLine.generate(circle.cum, circle.curvature,
                circle.length, circle.width, 1.45f);
        boolean lineInBounds = true;
        for (float lat : rl.lineLat)
            if (Math.abs(lat) > circle.width * 0.5f) lineInBounds = false;
        check(lineInBounds, "racing line within track bounds");
        // Synthetic corner: curvature spike -> brake < apex < pickup.
        int nn = 400;
        float[] cum = new float[nn];
        float[] curv = new float[nn];
        for (int i = 0; i < nn; i++) {
            cum[i] = i * 10f;
            curv[i] = i > 190 && i < 215 ? 0.02f : 0.0005f;
        }
        RacingLine rl2 = RacingLine.generate(cum, curv, 4000f, 13f, 1.45f);
        boolean ordered = rl2.corners.length > 0;
        for (RacingLine.Corner c : rl2.corners) {
            float brakeToApex = (c.apexS - c.brakeS + 4000f) % 4000f;
            float apexToPickup = (c.pickupS - c.apexS + 4000f) % 4000f;
            if (brakeToApex <= 0 || brakeToApex > 600f
                    || apexToPickup <= 0 || apexToPickup > 300f) ordered = false;
            if (c.apexSpeed > Math.sqrt(1.45f * 9.81f / 0.02f) + 1f)
                ordered = false;
        }
        check(ordered, "braking before apex before pickup, grip speed cap");

        // --- engine audio layers + exhaust setting
        boolean layersOk = true;
        float prevW = -1f;
        for (float rpm = 1200f; rpm <= 11500f; rpm += 250f) {
            float[] w = EngineAudioModel.layerWeights(rpm);
            float sum = 0f;
            for (float v : w) sum += v;
            if (Math.abs(sum - 1f) > 0.001f) layersOk = false;
            if (prevW >= 0 && Math.abs(w[2] - prevW) > 0.25f) layersOk = false;
            prevW = w[2];
        }
        check(layersOk, "RPM layer crossfades sum to 1, continuous");
        check(EngineAudioModel.exhaustVoicing(1)[0]
                        > EngineAudioModel.exhaustVoicing(0)[0]
                        && EngineAudioModel.exhaustVoicing(2)[0]
                        > EngineAudioModel.exhaustVoicing(0)[0]
                        && EngineAudioModel.settingFromInt(
                                EngineAudioModel.settingToInt(2)) == 2,
                "aftermarket louder, setting round-trips");
        check(EngineAudioModel.downshiftBlipRpm(6000f) > 6000f
                        && EngineAudioModel.shiftDipGain(true)
                                < EngineAudioModel.shiftDipGain(false),
                "quickshifter cut + downshift blip character");

        // --- circuit lighting presets + fictional sponsors
        float[] piSun = CircuitLighting.forTheme(0).heroSunDirection();
        float[] ssSun = CircuitLighting.forTheme(2).heroSunDirection();
        check(Math.abs(Math.hypot(Math.hypot(piSun[0], piSun[1]), piSun[2]) - 1f) < 0.01f
                        && CircuitLighting.forTheme(0).latitudeDeg < 0
                        && CircuitLighting.forTheme(2).latitudeDeg > 50f,
                "lighting presets latitude + unit sun direction");
        String[] realBrands = {"MICHELIN", "MOTUL", "TISSOT", "DHL",
                "ALPINESTARS", "SHOEI", "AKRAPOVIC", "BREMBO", "REPSOL",
                "SHELL", "OAKLEY", "LENOVO", "MONSTER", "PIRELLI"};
        boolean fictional = true;
        for (Sponsors.Board board : Sponsors.BOARDS)
            for (String real : realBrands)
                if (board.text.contains(real)) fictional = false;
        check(fictional, "sponsor billboards fictional brands only");

        // --- LOD triangle budgets + atlas regions
        for (int gen = 1; gen <= 4; gen++) {
            int lod0 = BikeFactory.buildBikeLod(gen, 0, 0).triangleCount();
            int lod1 = BikeFactory.buildBikeLod(gen, 0, 1).triangleCount();
            int lod2 = BikeFactory.buildBikeLod(gen, 0, 2).triangleCount();
            check(lod0 > 50000 && lod0 < 75000
                            && lod1 > 17000 && lod1 < 32000
                            && lod2 > 5500 && lod2 < 11000,
                    "gen" + gen + " LOD tris " + lod0 + "/" + lod1 + "/" + lod2);
        }
        // --- game/renderer shared mesh source: ModelRender diff uses
        // buildBike(gen,colour,true); in-game player/showcase uses
        // buildBikeLod(gen,colour,0). They must be identical meshes.
        int[] diffColour = {3, 0, 3, 3};
        for (int gen = 1; gen <= 4; gen++) {
            MeshData diff = BikeFactory.buildBike(gen, diffColour[gen - 1], true);
            MeshData game = BikeFactory.buildBikeLod(gen, diffColour[gen - 1], 0);
            check(diff.triangleCount() == game.triangleCount()
                            && java.util.Arrays.equals(diff.partIds, game.partIds)
                            && diff.vertices.length == game.vertices.length,
                    "gen" + gen + " diff render == in-game LOD0 mesh ("
                            + game.triangleCount() + " tris)");
        }
        float[] region = BikeAtlas.region("textures/cluster_gen1.png");
        check(BikeAtlas.SIZE == 2048 && region[0] >= 0 && region[2] <= 1f
                        && region[1] >= 0 && region[3] <= 1f
                        && region[2] > region[0] && region[3] > region[1],
                "atlas region UVs in bounds");

        // --- shader pipeline source checks (ACES, capped emissive bloom,
        // road/kerb/guardrail, haze, DOF, SSR, AO, rim, aniso)
        try {
            String gl = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get(
                            "app/src/main/java/com/edrift/mt09gp/gl/GlRenderer.java")),
                    "UTF-8");
            String[] required = {"aces(", "Capped bloom", "fragEmissive",
                    "procedural asphalt", "weathered kerbing",
                    "galvanised guardrail", "tyre marbles", "buildSkidDecals",
                    "Depth-of-field", "screen-space reflection",
                    "Depth-based AO", "bakedAo", "warm rim", "anisoSpec",
                    "clearcoat metallic paint", "heat-tinted headers",
                    "tyre micro-grain", "Rider IK deformation",
                    "Per-object scenery motion blur", "addContactShadow"};
            for (String needle : required)
                check(gl.contains(needle), "shader/pipeline contains " + needle);
        } catch (Exception e) {
            check(false, "shader source readable: " + e);
        }

        // --- GenerationRegistry: no cross-generation part contamination.
        // A Gen1 build must contain no Gen4 part and vice versa; extended
        // to every generation pair and every LOD. Only registry-marked
        // shared parts (Gen2 mirrors all gens; Gen1->Gen2 engine/frame)
        // may appear in more than one generation.
        for (int gen = 1; gen <= 4; gen++) {
            GenerationRegistry.Entry e = GenerationRegistry.entry(gen);
            check(e.headlight != null && e.positionLights != null
                    && e.tank != null && e.tail != null && e.subframe != null
                    && e.exhaust != null && e.wheels != null && e.forks != null
                    && e.shock != null && e.dash != null && e.engine != null
                    && e.colours.length >= 5 && e.variants.length >= 1,
                    "registry complete gen" + gen + " " + e.id);
            check(java.util.Arrays.equals(e.colours,
                    BikeFactory.colourNames(gen)),
                    "registry colours are factory colours gen" + gen);
            for (int lod = 0; lod <= 2; lod++) {
                MeshData m = BikeFactory.buildBikeLod(gen, 0, lod);
                java.util.Set<String> parts = new java.util.HashSet<String>(
                        java.util.Arrays.asList(m.partIds));
                boolean clean = true;
                for (String id : parts) {
                    if (id.startsWith("shared:")) {
                        if (!java.util.Arrays.asList(e.sharedPartIds)
                                .contains(id)) clean = false;
                    } else if (!id.startsWith("gen" + gen + ":")) {
                        clean = false; // another generation's part!
                    }
                }
                check(clean, "no cross-gen parts gen" + gen + " LOD" + lod
                        + " parts=" + parts.size());
                for (int other = 1; other <= 4; other++) {
                    if (other == gen) continue;
                    boolean leak = false;
                    for (String id : GenerationRegistry.entry(other).partIds)
                        if (parts.contains(id)) leak = true;
                    check(!leak, "gen" + gen + " build has no gen" + other
                            + " part LOD" + lod);
                }
            }
        }
        check(GenerationRegistry.entry(3).variants.length == 2
                && GenerationRegistry.entry(4).variants.length == 3,
                "SP (Gen3/4) and Y-AMT (Gen4) variants registered");

        // v1.8.2 mirror reflection moves with physics.
        com.edrift.mt09gp.game.MirrorReflection.View base =
                com.edrift.mt09gp.game.MirrorReflection.compute(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 20, 0, 1, 0.355f, 1.235f);
        com.edrift.mt09gp.game.MirrorReflection.View leaned =
                com.edrift.mt09gp.game.MirrorReflection.compute(
                        0, 0, 0, 0, 0.7f, 0, 0, 0, 0, 0.12f, 0.3f, 20, 0, 1, 0.355f, 1.235f);
        check(Math.abs(leaned.up[0] - base.up[0]) > 0.3f
                && leaned.eye[1] < base.eye[1],
                "mirror view rolls/drops with lean upX=" + leaned.up[0]);
        com.edrift.mt09gp.game.MirrorReflection.View dived =
                com.edrift.mt09gp.game.MirrorReflection.compute(
                        0, 0, 0, 0, 0, 0.05f, 0, 0.09f, 0, 0, 0, 20, 0, 1, 0.355f, 1.235f);
        check(dived.eye[1] < base.eye[1] - 0.02f
                && Math.abs(dived.look[1] - base.look[1]) > 0.1f,
                "mirror view pitches with fork dive eyeY=" + dived.eye[1]);
        com.edrift.mt09gp.game.MirrorReflection.View steered =
                com.edrift.mt09gp.game.MirrorReflection.compute(
                        0, 0, 0, 0, 0, 0, 0.25f, 0, 0, 0, 0, 20, 0, 1, 0.355f, 1.235f);
        check(Math.abs(steered.localDir[0] - base.localDir[0]) > 0.05f,
                "mirror reflection sweeps with steering dDirX="
                        + (steered.localDir[0] - base.localDir[0]));
        com.edrift.mt09gp.game.MirrorReflection.View left =
                com.edrift.mt09gp.game.MirrorReflection.compute(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 20, 0, -1, 0.355f, 1.235f);
        check(left.eye[0] < 0 && base.eye[0] > 0
                && left.localDir[0] < base.localDir[0],
                "left/right mirrors differ");
        float[] shift = com.edrift.mt09gp.game.MirrorReflection
                .uvShift(base, steered);
        check(Math.abs(shift[0]) > 0.01f, "mirror UV tracks between refreshes");

        // v1.8.2 animated cluster state mapping.
        com.edrift.mt09gp.game.ClusterState cs =
                com.edrift.mt09gp.game.ClusterState.compute(
                        11000f, 40f, 3, false, 0.6f, 0.9f, 0f,
                        10f, 2f, 12847f, 12.3f, 0, 4);
        check(cs.rpmFrac > 0.9f && cs.shiftLight && cs.gearText.equals("3")
                && Math.abs(cs.speedKmh - 144f) < 1f && cs.tc && cs.qs
                && cs.imulink, "cluster rpm/gear/speed/TC mapping");
        com.edrift.mt09gp.game.ClusterState boot =
                com.edrift.mt09gp.game.ClusterState.compute(
                        1400f, 0f, 0, false, 0f, 0f, 0f,
                        0.4f, 0.4f, 12847f, 0f, 2, 1);
        check(boot.rpmFrac > 0.3f && boot.neutral && boot.oil
                && boot.gearText.equals("N") && boot.brightness == 1f,
                "cluster boot sweep + neutral + rain brightness");
        for (int gen = 1; gen <= 4; gen++) {
            boolean hasDash = false;
            for (String id : GenerationRegistry.entry(gen).partIds)
                if (id.contains("dash") || id.contains("cluster")
                        || id.contains("tft") || id.contains("lcd"))
                    hasDash = true;
            check(hasDash, "gen" + gen + " registry has own dash part");
        }


        // --- dash orientation (Justin v1.8.8: numbers backwards) ---
        for (int gen = 1; gen <= 4; gen++) {
            float[][] sc = BikeFactory.clusterScreen(gen);
            float[] n = BikeFactory.CLUSTER_NORMAL;
            float[] eye = BikeFactory.CLUSTER_EYE;
            float cx = 0, cy = 0, cz = 0;
            for (float[] c : sc) { cx += c[0] / 4; cy += c[1] / 4; cz += c[2] / 4; }
            float dot = n[0] * (eye[0] - cx) + n[1] * (eye[1] - cy)
                    + n[2] * (eye[2] - cz);
            check(dot > 0.2f && n[2] > 0.8f && n[1] > 0.3f,
                    "gen" + gen + " cluster normal faces rider eye dot=" + dot);
            // BL->BR is rider's left->right (+x); top edge above bottom.
            check(sc[1][0] > sc[0][0] && sc[2][0] > sc[3][0]
                    && sc[2][1] > sc[1][1] && sc[3][1] > sc[0][1],
                    "gen" + gen + " cluster corners BL/BR/TR/TL rider order");
            // Winding BL,BR,TR cross product aligns with rider normal
            // (front face CCW from rider, backface-culled from front).
            float[] e1 = {sc[1][0]-sc[0][0], sc[1][1]-sc[0][1], sc[1][2]-sc[0][2]};
            float[] e2 = {sc[2][0]-sc[0][0], sc[2][1]-sc[0][1], sc[2][2]-sc[0][2]};
            float[] cr = {e1[1]*e2[2]-e1[2]*e2[1], e1[2]*e2[0]-e1[0]*e2[2],
                    e1[0]*e2[1]-e1[1]*e2[0]};
            check(cr[0]*n[0] + cr[1]*n[1] + cr[2]*n[2] > 0,
                    "gen" + gen + " cluster winding front=rider side");
            // Decal mesh: single-sided (2 tris), UV u increases with +x
            // (not mirrored), v=0 bottom / v=1 top so FS_TEX sampling
            // texture(1-v) puts bitmap top (t=0) at the top edge.
            // v1.9.0 had v inverted: dash numbers upside-down on device
            // despite correct normal/winding (Justin screenshot).
            MeshData cm = null;
            for (BikeFactory.Decal d : BikeFactory.decals(gen, 0))
                if (d.texture.contains("cluster")) cm = d.mesh;
            boolean uvOk = cm != null && cm.triangleCount() == 2;
            if (uvOk) {
                // vertex order BL,BR,TR,TL; uv at floats 10,11
                float uBL = cm.vertices[10], uBR = cm.vertices[12 + 10];
                float vBR = cm.vertices[12 + 11], vTR = cm.vertices[24 + 11];
                // Sampled t at top edge = 1-vTR must be 0 (bitmap top),
                // at bottom edge = 1-vBR must be 1 (bitmap bottom).
                uvOk = uBL == 0f && uBR == 1f && vTR == 1f && vBR == 0f
                        && (1f - vTR) == 0f && (1f - vBR) == 1f
                        && Math.abs(cm.vertices[3] - n[0]) < 0.01f
                        && Math.abs(cm.vertices[5] - n[2]) < 0.01f;
            }
            check(uvOk, "gen" + gen + " cluster UV not mirrored, single-sided");
        }

        // Side graphic/badge orientation (v1.9.1 showcase screenshot:
        // MT-09 tail graphic rotated 180 degrees). Corners are
        // front-bottom, rear-bottom, rear-top, front-top.
        for (BikeFactory.Decal d : BikeFactory.decals(3, 0)) {
            if (!d.texture.contains("graphic")) continue;
            float x = d.mesh.vertices[0];
            float uFront = d.mesh.vertices[10];
            float uRear = d.mesh.vertices[12 + 10];
            float vBottom = d.mesh.vertices[11];
            float vTop = d.mesh.vertices[24 + 11];
            // Right flank (+x): screen-left is rear, text starts at
            // rear (uRear=0). Left flank: screen-left is front.
            boolean ok = vBottom == 0f && vTop == 1f
                    && (x > 0 ? uRear < uFront : uFront < uRear);
            check(ok, "side graphic reads L-to-R upright x=" + x
                    + " uFront=" + uFront + " uRear=" + uRear);
        }
        // --- VTX Gen4 model asset (v1.9.0) ---
        try {
            java.io.FileInputStream fin = new java.io.FileInputStream(
                    "app/src/main/assets/models/gen4_vtx.bin");
            Gen4ModelData md = Gen4ModelData.parse(fin);
            fin.close();
            int[] expect = {60007, 24255, 8288};
            for (int lod = 0; lod < 3; lod++) {
                int tris = md.triangleCount(lod);
                check(Math.abs(tris - expect[lod]) < 400,
                        "gen4 model LOD" + lod + " tris=" + tris);
                boolean[] seen = new boolean[6];
                for (Gen4ModelData.Group gr : md.groups[lod])
                    seen[gr.groupId] = true;
                boolean all = true;
                for (boolean sb : seen) all &= sb;
                check(all, "gen4 model LOD" + lod + " all 6 anim groups");
            }
            float[] mb = md.bounds(0);
            check(mb[1] - mb[0] > 0.9f && mb[1] - mb[0] < 1.2f
                    && mb[3] > 1.05f && mb[3] < 1.35f && mb[2] > -0.05f
                    && mb[5] - mb[4] > 1.9f && mb[5] - mb[4] < 2.25f,
                    "gen4 model bounds x[" + mb[0] + "," + mb[1] + "] y["
                    + mb[2] + "," + mb[3] + "] z[" + mb[4] + "," + mb[5] + "]");
            check(new java.io.File(
                    "app/src/main/assets/models/gen4_vtx_atlas.png").length()
                    > 100000, "gen4 model atlas present");
            // --- Gen4 tyres plain matte black (v1.9.1, Justin) ---
            for (int lod = 0; lod < 3; lod++) {
                int[] tyreVerts = new int[6];
                boolean tyreParams = true;
                for (Gen4ModelData.Group gr : md.groups[lod]) {
                    for (int i = 0; i < gr.vertices.length;
                            i += Gen4ModelData.VERTEX_FLOATS) {
                        float mask = gr.vertices[i + 11];
                        if (Math.abs(mask - Gen4ModelData.MASK_TYRE) < 0.01f) {
                            tyreVerts[gr.groupId]++;
                            float tr = gr.vertices[i + 8];
                            float tg = gr.vertices[i + 9];
                            float tb = gr.vertices[i + 10];
                            // plain near-black tint, no emissive, matte
                            // (rough>=0.95), non-metal, UV parked at the
                            // untextured atlas corner (no texture flag).
                            tyreParams &= tr < 0.06f && tg < 0.06f && tb < 0.06f
                                    && Math.abs(tr - tg) < 0.01f
                                    && gr.vertices[i + 12] == 0f
                                    && gr.vertices[i + 13]
                                            >= Gen4ModelData.TYRE_ROUGHNESS - 0.01f
                                    && gr.vertices[i + 14] == 0f
                                    && gr.vertices[i + 6] > 0.99f
                                    && gr.vertices[i + 7] > 0.99f;
                        }
                    }
                }
                check(tyreVerts[Gen4ModelData.GROUP_WHEEL_F] > 20
                        && tyreVerts[Gen4ModelData.GROUP_WHEEL_R] > 20,
                        "gen4 LOD" + lod + " tyre verts front="
                        + tyreVerts[Gen4ModelData.GROUP_WHEEL_F] + " rear="
                        + tyreVerts[Gen4ModelData.GROUP_WHEEL_R]);
                check(tyreVerts[Gen4ModelData.GROUP_BODY] == 0
                        && tyreVerts[Gen4ModelData.GROUP_STEER] == 0
                        && tyreVerts[Gen4ModelData.GROUP_FORK] == 0
                        && tyreVerts[Gen4ModelData.GROUP_SWINGARM] == 0,
                        "gen4 LOD" + lod + " tyre mask only in wheel groups");
                check(tyreParams, "gen4 LOD" + lod
                        + " tyres plain matte black, no texture/emissive/metal");
            }
            String gen4Shader = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get(
                    "app/src/main/java/com/edrift/mt09gp/gl/Gen4Model.java")),
                    "UTF-8");
            check(gen4Shader.contains("bool tyre = mask > 5.5")
                    && gen4Shader.contains("tyre ? vTint"),
                    "gen4 shader bypasses atlas texture for tyres");
        } catch (Exception e) {
            check(false, "gen4 model asset parse: " + e);
        }
        boolean leak = false;
        for (int gen = 1; gen <= 3; gen++)
            for (String id : GenerationRegistry.allowedPartIds(gen))
                if (id.equals("gen4:vtx-model")) leak = true;
        boolean gen4Has = false;
        for (String id : GenerationRegistry.allowedPartIds(4))
            if (id.equals("gen4:vtx-model")) gen4Has = true;
        check(gen4Has && !leak, "gen4:vtx-model registered Gen4 only, no leak");
        // --- GLSL reserved-word lint (v1.9.1: grass shader used
        // `float patch`, reserved in GLSL ES; main shader failed on
        // the Fold Mali driver and the track vanished into fallback) ---
        try {
            String[] reserved = {"patch", "sample", "filter", "input",
                    "output", "common", "partition", "active", "asm",
                    "class", "union", "enum", "typedef", "template",
                    "this", "goto", "inline", "noinline", "volatile",
                    "public", "static", "extern", "external", "interface",
                    "long", "short", "half", "fixed", "unsigned", "superp",
                    "row_major", "sizeof", "cast", "namespace", "using",
                    "coherent", "restrict", "readonly", "writeonly",
                    "resource", "atomic_uint", "noperspective", "centroid",
                    "smooth", "flat", "invariant", "precise"};
            String[] glFiles = {
                    "app/src/main/java/com/edrift/mt09gp/gl/GlRenderer.java",
                    "app/src/main/java/com/edrift/mt09gp/gl/Gen4Model.java"};
            for (String gf : glFiles) {
                String src = new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get(gf)), "UTF-8");
                // Extract GLSL string literals only.
                StringBuilder gl = new StringBuilder();
                java.util.regex.Matcher sm = java.util.regex.Pattern
                        .compile("\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(src);
                while (sm.find()) gl.append(sm.group(1)).append('\n');
                String glsl = gl.toString().replaceAll("//[^\n]*", "");
                String bad = "";
                for (String w : reserved) {
                    if (java.util.regex.Pattern.compile(
                            "\\b(?:float|int|bool|vec[234]|ivec[234]|mat[234]|uint|void)"
                            + "\\s+" + w + "\\b").matcher(glsl).find()
                            || java.util.regex.Pattern.compile(
                            "\\b" + w + "\\s*=[^=]").matcher(glsl).find())
                        bad += w + " ";
                }
                check(bad.isEmpty(), "GLSL reserved identifiers in "
                        + gf.substring(gf.lastIndexOf('/') + 1)
                        + (bad.isEmpty() ? "" : ": " + bad));
            }
        } catch (Exception e) {
            check(false, "GLSL reserved lint: " + e);
        }
        // --- Gen4 model dash overlay fit (v1.9.1) ---
        {
            float[][] sc = BikeFactory.gen4ModelClusterScreen();
            float cx = 0, cy = 0, cz = 0;
            float minX = 1e9f, maxX = -1e9f, minY = 1e9f, maxY = -1e9f;
            for (float[] c : sc) {
                cx += c[0] / 4; cy += c[1] / 4; cz += c[2] / 4;
                minX = Math.min(minX, c[0]); maxX = Math.max(maxX, c[0]);
                minY = Math.min(minY, c[1]); maxY = Math.max(maxY, c[1]);
            }
            // Inside measured model dash face x[-0.086,0.093]
            // y[1.004,1.084], centre near (0.003,1.044,-0.455).
            check(minX > -0.09f && maxX < 0.097f && minY > 0.99f
                    && maxY < 1.09f && Math.abs(cx - 0.003f) < 0.01f
                    && Math.abs(cy - 1.044f) < 0.01f
                    && Math.abs(cz + 0.455f) < 0.01f,
                    "gen4 model cluster overlay bounds x[" + minX + ","
                    + maxX + "] y[" + minY + "," + maxY + "] c=("
                    + cx + "," + cy + "," + cz + ")");
            float[] n = BikeFactory.CLUSTER_NORMAL;
            float[] eye = BikeFactory.CLUSTER_EYE;
            float dot = n[0] * (eye[0] - cx) + n[1] * (eye[1] - cy)
                    + n[2] * (eye[2] - cz);
            BikeFactory.Decal dec = BikeFactory.gen4ModelClusterDecal();
            check(dot > 0 && dec.mesh.triangleCount() == 2
                    && dec.texture.contains("cluster_gen4"),
                    "gen4 model cluster faces rider, single quad");
        }
        check(Gen4ModelData.ATTRIBUTION.contains("VTX")
                && Gen4ModelData.ATTRIBUTION.contains("CC BY-NC-SA"),
                "gen4 attribution constant");


        // --- boundary walls (Justin v1.9.0) ---
        {
            float tan = 0.3f;
            // <60 km/h steep: deflect + scrub, no crash.
            com.edrift.mt09gp.game.WallCollision.Result low =
                    com.edrift.mt09gp.game.WallCollision.evaluate(
                            50f / 3.6f, tan + (float) Math.toRadians(70), tan, 1);
            check(low.outcome == com.edrift.mt09gp.game.WallCollision.Outcome.DEFLECT_LOW
                    && Math.abs(low.newSpeed - 50f / 3.6f * 0.72f) < 0.01f,
                    "wall <60kph deflect scrub speed=" + low.newSpeed);
            // >=60 shallow (20 deg): deflect to exactly 1/3 speed.
            com.edrift.mt09gp.game.WallCollision.Result fast =
                    com.edrift.mt09gp.game.WallCollision.evaluate(
                            30f, tan + (float) Math.toRadians(20), tan, 1);
            check(fast.outcome == com.edrift.mt09gp.game.WallCollision.Outcome.DEFLECT_FAST
                    && Math.abs(fast.newSpeed - 10f) < 0.001f
                    && Math.sin(fast.newHeading - tan) < 0,
                    "wall fast shallow deflect to 1/3, heading inward");
            // >=60 steep (60 deg): crash.
            com.edrift.mt09gp.game.WallCollision.Result crash =
                    com.edrift.mt09gp.game.WallCollision.evaluate(
                            30f, tan + (float) Math.toRadians(60), tan, 1);
            check(crash.outcome == com.edrift.mt09gp.game.WallCollision.Outcome.CRASH
                    && crash.angleDeg > com.edrift.mt09gp.game.WallCollision.STEEP_DEG,
                    "wall fast steep crash angle=" + crash.angleDeg);
            // Left wall mirror + no hit when heading inward.
            com.edrift.mt09gp.game.WallCollision.Result leftHit =
                    com.edrift.mt09gp.game.WallCollision.evaluate(
                            30f, tan - (float) Math.toRadians(60), tan, -1);
            com.edrift.mt09gp.game.WallCollision.Result inward =
                    com.edrift.mt09gp.game.WallCollision.evaluate(
                            30f, tan - (float) Math.toRadians(20), tan, 1);
            check(leftHit.outcome == com.edrift.mt09gp.game.WallCollision.Outcome.CRASH
                    && inward.outcome == com.edrift.mt09gp.game.WallCollision.Outcome.NONE,
                    "wall left crash / inward no-hit");
            // Containment + crash reset simulation on circle track.
            GameState wg = racing();
            wg.speed = 32f; wg.gear = 3; wg.throttle = 0.6f;
            float maxLat = 0f;
            for (int i = 0; i < 60 * 20; i++) {
                wg.dragLean = 1f; wg.gyroEnabled = false;
                wg.update(1f / 60f);
                maxLat = Math.max(maxLat, Math.abs(wg.lateral));
            }
            float wallLim = com.edrift.mt09gp.game.WallCollision
                    .wallLateral(wg.track.width);
            check(maxLat <= wallLim + 0.6f,
                    "wall containment maxLat=" + maxLat + " limit=" + wallLim);
            check(wg.crashTimer <= 0f, "wall sim recovered after crash/reset");
        }


        // --- colour pipeline (v1.9.2 washed-out fix) ---
        {
            float menuLight = ColourModel.MENU_SUN[0] + ColourModel.MENU_AMB[0];
            float deepR = ColourModel.display(0x2E / 255f, menuLight,
                    ColourModel.MENU_EXPOSURE);
            float deepB = ColourModel.display(0x38 / 255f, menuLight,
                    ColourModel.MENU_EXPOSURE);
            float black = ColourModel.display(0x17 / 255f, menuLight,
                    ColourModel.MENU_EXPOSURE);
            float white = ColourModel.display(0xF1 / 255f, menuLight,
                    ColourModel.MENU_EXPOSURE);
            float goldR = ColourModel.display(0xD4 / 255f, menuLight,
                    ColourModel.MENU_EXPOSURE);
            float goldB = ColourModel.display(0x2E / 255f, menuLight,
                    ColourModel.MENU_EXPOSURE);
            check(deepR < 0.30f && deepB > deepR && deepB < 0.38f,
                    "colour Deep Armour stays dark purple r=" + deepR + " b=" + deepB);
            check(black < 0.16f && white > 0.82f,
                    "colour black stays black, white stays white b=" + black + " w=" + white);
            check(goldR > 0.65f && goldR > goldB * 2.2f,
                    "colour gold stays gold r=" + goldR + " b=" + goldB);
            check(ColourModel.MENU_EXPOSURE <= 0.95f
                    && ColourModel.MENU_SUN[0] <= 1.0f
                    && ColourModel.MENU_AMB[2] <= 0.25f,
                    "colour menu lighting/exposure rebalanced");
            check(Math.abs(ColourModel.linearToSrgb(
                    ColourModel.srgbToLinear(0.35f)) - 0.35f) < 0.01f,
                    "colour sRGB round-trip");
            // Terrain: flat on road, banked at wall, plane far out.
            check(TerrainProfile.groundY(10f, 6f, 6f) == 10f
                    && TerrainProfile.groundY(10f, 21f, 6f) < 8f
                    && Math.abs(TerrainProfile.groundY(10f, 400f, 6f)
                            - TerrainProfile.PLANE_Y) < 0.01f,
                    "terrain flat road / bank / plane");
            // High-speed swept wall: 70 m/s, coarse 50 ms frames,
            // heading outward; lateral must never exceed limit.
            GameState hg = racing();
            hg.speed = 70f; hg.gear = 6; hg.throttle = 1f;
            float hMax = 0f;
            for (int i = 0; i < 400; i++) {
                hg.dragLean = 1f; hg.gyroEnabled = false;
                hg.update(0.05f);
                hMax = Math.max(hMax, Math.abs(hg.lateral));
            }
            float hLim = com.edrift.mt09gp.game.WallCollision
                    .wallLateral(hg.track.width);
            check(hMax <= hLim + 0.05f,
                    "wall swept high-speed containment maxLat=" + hMax
                            + " limit=" + hLim);
        }


        // --- track disappearing (v1.9.3): segment containment,
        // heightfield terrain, watchdog, real-circuit fuzz ---
        {
            String[] ids = {"phillip_island", "mugello", "silverstone", "laguna_seca"};
            for (String id : ids) {
                TrackData rt = realTrack(id);
                float lim = com.edrift.mt09gp.game.WallCollision.wallLateral(rt.width);
                // Terrain heightfield never covers the road.
                float worstCover = -99f;
                for (int i = 0; i < rt.count(); i += 3) {
                    float h = TerrainProfile.heightAt(rt, rt.x[i], rt.z[i]);
                    worstCover = Math.max(worstCover, h - rt.y[i]);
                }
                check(worstCover <= -0.05f,
                        id + " terrain below road worstCover=" + worstCover);
                // Segment-true lateral at a segment midpoint offset.
                float[] seg = new float[9];
                int mi = rt.count() / 3, mj = (mi + 1) % rt.count();
                float mx = (rt.x[mi] + rt.x[mj]) / 2, mz = (rt.z[mi] + rt.z[mj]) / 2;
                float vx = rt.x[mj] - rt.x[mi], vz = rt.z[mj] - rt.z[mi];
                float vl = (float) Math.hypot(vx, vz);
                float rrx = -vz / vl, rrz = vx / vl;
                rt.nearestSegment(mx + rrx * 18f, mz + rrz * 18f, mi, seg);
                check(Math.abs(seg[7] - 18f) < 0.6f && Math.abs(seg[8] - 18f) < 0.6f,
                        id + " segment lateral/dist=" + seg[7] + "/" + seg[8]);
                // Fuzz: random inputs, weather, gens, coarse frames.
                for (int trial = 0; trial < 3; trial++) {
                    GameState fg = new GameState();
                    fg.gen = 1 + trial;
                    fg.weatherLocked = true;
                    fg.weather = GameState.Weather.values()[trial];
                    fg.startRace(rt);
                    fg.phase = GameState.Phase.RACE;
                    fg.gyroEnabled = false;
                    java.util.Random fr = new java.util.Random(1234 + trial);
                    float maxDist = 0f, minRelY = 99f, maxRelY = -99f;
                    float prevS = fg.debugS;
                    float maxSJump = 0f;
                    for (int i = 0; i < 60 * 60; i++) {
                        if (i % 37 == 0) {
                            fg.dragLean = fr.nextFloat() * 2f - 1f;
                            fg.throttle = fr.nextFloat();
                            fg.brake = fr.nextFloat() < 0.25f ? fr.nextFloat() : 0f;
                        }
                        fg.update(i % 11 == 0 ? 0.05f : 1f / 60f);
                        maxDist = Math.max(maxDist, fg.debugDist);
                        minRelY = Math.min(minRelY, fg.py - fg.debugRoadY);
                        maxRelY = Math.max(maxRelY, fg.py - fg.debugRoadY);
                        float jump = Math.abs(fg.debugS - prevS);
                        jump = Math.min(jump, rt.length - jump);
                        if (fg.crashTimer <= 0f) maxSJump = Math.max(maxSJump, jump);
                        prevS = fg.debugS;
                    }
                    check(maxDist <= lim + 0.7f,
                            id + " fuzz" + trial + " maxDist=" + maxDist + " limit=" + lim);
                    check(minRelY >= -3.1f && maxRelY <= 0.15f,
                            id + " fuzz" + trial + " height rel road ["
                                    + minRelY + "," + maxRelY + "]");
                    check(maxSJump < 80f,
                            id + " fuzz" + trial + " nearest-s continuity jump=" + maxSJump);
                }
            }
            // Watchdog: teleported far off-circuit resets to centre.
            GameState wg2 = new GameState();
            wg2.startRace(realTrack("phillip_island"));
            wg2.phase = GameState.Phase.RACE;
            wg2.px += 250f; wg2.pz += 250f; wg2.speed = 0f;
            for (int i = 0; i < 3; i++) wg2.update(1f / 60f);
            check(wg2.debugDist < 1f && Math.abs(wg2.lateral) < 1f,
                    "watchdog teleport reset dist=" + wg2.debugDist);
            // Stuck stopped facing outward on runoff resets.
            GameState stuckG = new GameState();
            TrackData st = realTrack("phillip_island");
            stuckG.startRace(st);
            stuckG.phase = GameState.Phase.RACE;
            float[] ssmp = new float[7];
            st.sample(900f, ssmp);
            stuckG.px = ssmp[0] + (-ssmp[4]) * 18f;
            stuckG.pz = ssmp[2] + ssmp[3] * 18f;
            stuckG.heading = (float) Math.atan2(-ssmp[4], -ssmp[3]); // outward right
            stuckG.speed = 0f; stuckG.throttle = 0f; stuckG.brake = 0f;
            stuckG.nearIdx = st.nearestIndex(stuckG.px, stuckG.pz, -1);
            for (int i = 0; i < 60 * 4; i++) stuckG.update(1f / 60f);
            check(stuckG.debugDist < 12f,
                    "stuck outward reset dist=" + stuckG.debugDist + " lat=" + stuckG.lateral);
        }


        // --- grass patches (v1.9.4): replicate the shipped terrain
        // heightfield mesh (grid step, clearance cap, corridor
        // triangle skip) and sample it densely over the full road
        // width + kerbs every 1 m on every circuit. Terrain mesh
        // interpolation must stay below the road surface. ---
        {
            String[] ids = {"phillip_island", "mugello", "silverstone", "laguna_seca"};
            for (String id : ids) {
                TrackData rt = realTrack(id);
                float hw = rt.width * 0.5f, step = TerrainProfile.GRID_STEP;
                float minX = 1e9f, maxX = -1e9f, minZ = 1e9f, maxZ = -1e9f;
                for (int i = 0; i < rt.count(); i++) {
                    minX = Math.min(minX, rt.x[i]); maxX = Math.max(maxX, rt.x[i]);
                    minZ = Math.min(minZ, rt.z[i]); maxZ = Math.max(maxZ, rt.z[i]);
                }
                minX -= 240f; maxX += 240f; minZ -= 240f; maxZ += 240f;
                int nx = (int) Math.ceil((maxX - minX) / step) + 1;
                int nz = (int) Math.ceil((maxZ - minZ) / step) + 1;
                float[] H = new float[nx * nz], D = new float[nx * nz];
                float[] seg = new float[9];
                for (int iz = 0; iz < nz; iz++) for (int ix = 0; ix < nx; ix++) {
                    float x = minX + ix * step, z = minZ + iz * step;
                    rt.nearestSegment(x, z, -1, seg);
                    H[iz * nx + ix] = TerrainProfile.meshHeightAt(rt, x, z);
                    D[iz * nx + ix] = seg[8];
                }
                float worst = -99f; int bad = 0, tot = 0;
                float[] smp = new float[7];
                for (float s = 0; s < rt.length; s += 1f) {
                    rt.sample(s, smp);
                    float camber = Math.max(-0.06f, Math.min(0.06f, smp[5] * 900f));
                    for (float lat = -hw - 9f; lat <= hw + 9f; lat += 1f) {
                        float px = smp[0] + (-smp[4]) * lat;
                        float pz = smp[2] + smp[3] * lat;
                        int ix = (int) Math.floor((px - minX) / step);
                        int iz = (int) Math.floor((pz - minZ) / step);
                        if (ix < 0 || iz < 0 || ix >= nx - 1 || iz >= nz - 1) continue;
                        float fx = (px - minX) / step - ix, fz = (pz - minZ) / step - iz;
                        int a = iz * nx + ix;
                        float th;
                        if (fx <= fz) {
                            if (TerrainProfile.triangleInCorridor(Math.min(D[a],
                                    Math.min(D[a + nx], D[a + nx + 1])), hw)) continue;
                            th = H[a] * (1 - fz) + H[a + nx] * (fz - fx) + H[a + nx + 1] * fx;
                        } else {
                            if (TerrainProfile.triangleInCorridor(Math.min(D[a],
                                    Math.min(D[a + nx + 1], D[a + 1])), hw)) continue;
                            th = H[a] * (1 - fx) + H[a + nx + 1] * fz + H[a + 1] * (fx - fz);
                        }
                        float roadY = smp[1] + 0.06f + lat * camber
                                + (Math.abs(lat) > hw ? 0.03f : 0f);
                        if (Math.abs(lat) > hw + 1.1f) // bank ribbon surface
                            roadY = smp[1] - 2.6f * (Math.abs(lat) - hw - 1.1f)
                                    / (22f - hw - 1.1f) + lat * camber;
                        worst = Math.max(worst, th - roadY); tot++;
                        if (th > roadY) bad++;
                    }
                }
                check(bad == 0 && worst < -0.02f,
                        id + " terrain mesh below road+kerbs worst=" + worst
                                + " bad=" + bad + "/" + tot);
            }
            // Gen1 cluster 2/3 height, width/other gens unchanged.
            float[][] g1scr = BikeFactory.clusterScreen(1);
            float g1h = (float) Math.hypot(g1scr[3][1] - g1scr[0][1], g1scr[3][2] - g1scr[0][2]);
            float g1w = g1scr[1][0] - g1scr[0][0];
            check(Math.abs(g1h - 0.072f * 2f / 3f) < 0.001f
                            && Math.abs(g1w - 0.131f) < 0.001f,
                    "gen1 cluster 2/3 height h=" + g1h + " w=" + g1w);
            float[] expectH = {0.079f, 0.100f};
            for (int gen = 3; gen <= 4; gen++) {
                float[][] sc = BikeFactory.clusterScreen(gen);
                float h = (float) Math.hypot(sc[3][1] - sc[0][1], sc[3][2] - sc[0][2]);
                check(Math.abs(h - expectH[gen - 3]) < 0.001f,
                        "gen" + gen + " cluster height unchanged h=" + h);
            }
            // v1.9.7: Gen2 cluster identical geometry to Gen1.
            float[][] g2scr = BikeFactory.clusterScreen(2);
            boolean sameScr = true;
            for (int i = 0; i < 4; i++)
                for (int j = 0; j < 3; j++)
                    sameScr &= g1scr[i][j] == g2scr[i][j];
            check(sameScr, "gen2 cluster screen identical to gen1");
            String clusterShared = "shared:gen1-cluster-shape-inverted-gen2";
            check(java.util.Arrays.asList(
                            GenerationRegistry.entry(1).sharedPartIds)
                            .contains(clusterShared)
                    && java.util.Arrays.asList(
                            GenerationRegistry.entry(2).sharedPartIds)
                            .contains(clusterShared)
                    && !java.util.Arrays.asList(
                            GenerationRegistry.entry(3).sharedPartIds)
                            .contains(clusterShared)
                    && !java.util.Arrays.asList(
                            GenerationRegistry.entry(4).sharedPartIds)
                            .contains(clusterShared)
                    && GenerationRegistry.entry(2).dash.contains("inverted"),
                    "registry gen1->gen2 shared cluster shape, inverted");
        }


        // --- v1.9.4 exhaust / acceleration / handling ---
        {
            float[] vStock = EngineAudioModel.exhaustVoicing(0);
            float[] vAkra = EngineAudioModel.exhaustVoicing(1);
            float[] vYoshi = EngineAudioModel.exhaustVoicing(2);
            check(vAkra[0] > vStock[0] && vYoshi[0] > vStock[0]
                            && vAkra[4] > vStock[4] && vYoshi[4] > vStock[4],
                    "akra+yoshi deeper and louder than stock");
            check(vAkra[4] > vYoshi[4] && vYoshi[5] > vAkra[5]
                            && vYoshi[1] > vAkra[1] && vYoshi[0] > vAkra[0],
                    "akra deepest/smooth, yoshi raspier/louder/cracklier");
            // v1.9.7 decel pops louder/deeper/less tinny; v1.9.9
            // violent: substantially deeper + louder again vs the
            // v1.9.7 values (Akra 1.90/34Hz/1.15/0.55/0.38/0.06/160ms,
            // Yoshi 2.30/42Hz/1.00/0.42/0.52/0.09/130ms). v1.9.10:
            // Justin "a bit too loud" — level cut ~35% from v1.9.9
            // (Akra 3.10->2.02, Yoshi 3.60->2.34) and transient
            // softened (x2.2->x1.7, x2.8->x2.1); depth/thump/sub/
            // crack/hp/decay/burst/ducking unchanged from v1.9.9.
            float[] pStock = EngineAudioModel.decelPopVoicing(0);
            float[] pAkra = EngineAudioModel.decelPopVoicing(1);
            float[] pYoshi = EngineAudioModel.decelPopVoicing(2);
            check(pStock[0] == 0.45f && pStock[1] == 62f
                            && pStock[4] == 0.85f && pStock[5] == 0.22f
                            && pStock[6] == 0.055f && pStock[3] == 0f
                            && pStock[7] == 0f && pStock[8] == 1f
                            && pStock[9] == 0f,
                    "stock decel pops unchanged, modest");
            check(pAkra[0] > 1.90f && pAkra[0] < 3.10f * 0.70f
                            && pYoshi[0] > 2.30f && pYoshi[0] < 3.60f * 0.70f
                            && pYoshi[0] > pAkra[0]
                            && pAkra[0] > pStock[0] * 4,
                    "v1.9.10 pop level between v1.9.7 and v1.9.9, yoshi loudest");
            check(pAkra[1] < 34f && pYoshi[1] < 42f
                            && pAkra[1] < pYoshi[1] && pYoshi[1] < pStock[1],
                    "v1.9.9 thump fundamental deeper than v1.9.7, akra deepest");
            check(pAkra[2] > 1.15f && pYoshi[2] > 1.00f
                            && pAkra[3] > 0.55f && pYoshi[3] > 0.42f
                            && pAkra[2] > pYoshi[2] && pAkra[3] > pYoshi[3],
                    "v1.9.9 thump+sub body up vs v1.9.7, akra most");
            check(pAkra[4] > 0.38f && pYoshi[4] > 0.52f
                            && pAkra[5] < 0.06f && pYoshi[5] < 0.09f
                            && pAkra[4] < pYoshi[4] && pAkra[5] < pYoshi[5],
                    "bigger transient crack, hp down (deep not tinny)");
            check(pAkra[6] > 0.160f && pYoshi[6] > 0.130f
                            && pAkra[6] > pYoshi[6]
                            && pYoshi[6] > pStock[6] * 4,
                    "v1.9.9 pop decay longer than v1.9.7, akra longest");
            check(pYoshi[7] > pAkra[7] && pAkra[7] > 0.3f
                            && pYoshi[8] > pAkra[8] && pAkra[8] > 1.5f
                            && pAkra[8] < 2.2f && pYoshi[8] < 2.8f
                            && pYoshi[9] > pAkra[9] && pAkra[9] > 0.4f,
                    "burst/duck kept, transient softened vs v1.9.9, yoshi most violent");
            float peakStock = pStock[0] * (pStock[2] + pStock[3] + pStock[4]);
            float peakAkra = pAkra[0] * (pAkra[2] + pAkra[3] + pAkra[4]);
            float peakYoshi = pYoshi[0] * (pYoshi[2] + pYoshi[3] + pYoshi[4]);
            float peakAkra197 = 1.90f * (1.15f + 0.55f + 0.38f);
            float peakYoshi197 = 2.30f * (1.00f + 0.42f + 0.52f);
            float peakAkra199 = 3.10f * (1.75f + 1.05f + 0.55f);
            float peakYoshi199 = 3.60f * (1.55f + 0.85f + 0.78f);
            check(peakAkra > peakAkra197 * 1.5f
                            && peakYoshi > peakYoshi197 * 1.5f
                            && peakAkra < peakAkra199 * 0.70f
                            && peakYoshi < peakYoshi199 * 0.70f
                            && peakAkra > peakStock * 10
                            && peakYoshi > peakStock * 10,
                    "v1.9.10 pop peak ~35% below v1.9.9, still >> v1.9.7/stock akra="
                            + peakAkra + " yoshi=" + peakYoshi
                            + " stock=" + peakStock);
            // Thump pitch at lift-off: stock formula exact, aftermarket
            // stays chest-thump deep even at redline.
            check(EngineAudioModel.decelPopThumpHz(0, 10000f, 1f) == 135f
                            && EngineAudioModel.decelPopThumpHz(0, 0f, 0f) == 62f,
                    "stock thump Hz formula unchanged");
            check(EngineAudioModel.decelPopThumpHz(1, 11000f, 1f) <= 51f
                            && EngineAudioModel.decelPopThumpHz(2, 11000f, 1f) <= 63f
                            && EngineAudioModel.decelPopThumpHz(1, 9000f, 0.5f)
                            < EngineAudioModel.decelPopThumpHz(2, 9000f, 0.5f),
                    "aftermarket thump Hz deep at redline, akra deepest");
            check(EngineAudioModel.torqueBoost(0) == 1f
                            && Math.abs(EngineAudioModel.torqueBoost(1) - 1.035f) < 1e-6
                            && EngineAudioModel.torqueBoost(2)
                            == EngineAudioModel.torqueBoost(1),
                    "aftermarket torque boost +3.5% both");
            GameState cyc = new GameState();
            cyc.cycleExhaust(); int e1 = cyc.exhaust;
            cyc.cycleExhaust(); int e2 = cyc.exhaust;
            cyc.cycleExhaust();
            check(e1 == 1 && e2 == 2 && cyc.exhaust == 0,
                    "menu exhaust cycles stock/akra/yoshi/stock");

            // Handling ordering Gen4>Gen3>Gen2>Gen1 (average, not poor).
            BikeSpec[] specs = BikeSpec.defaults();
            boolean hdOrdered = true;
            for (int i = 0; i < 3; i++) {
                BikeSpec lo = specs[i], hi = specs[i + 1];
                hdOrdered &= hi.brakeDecel > lo.brakeDecel
                        && hi.rollStiffness > lo.rollStiffness
                        && hi.rollDamping > lo.rollDamping
                        && hi.leanRateCap > lo.leanRateCap
                        && hi.steerResponse > lo.steerResponse
                        && hi.maxSteerAngle > lo.maxSteerAngle
                        && hi.steerRate > lo.steerRate
                        && hi.gripFactor > lo.gripFactor
                        && hi.weightTransferFactor < lo.weightTransferFactor
                        && hi.forkSpring > lo.forkSpring
                        && hi.forkDamping > lo.forkDamping
                        && hi.forkTravelMax > lo.forkTravelMax
                        && hi.rearSpring > lo.rearSpring
                        && hi.rearDamping > lo.rearDamping
                        && hi.rearTravelMax > lo.rearTravelMax;
            }
            check(hdOrdered, "handling ordering gen4>gen3>gen2>gen1 all params");
            check(specs[0].brakeDecel >= 11f && specs[0].gripFactor >= 0.97f,
                    "gen1 handling average not poor");

            // Straight-line sims on Phillip Island centreline
            // (repositioned each step), CLOUDY on-track baseline
            // (v1.9.8 weather factors are relative to cloudy):
            // stock 0-100 = 3.0 s every gen, aftermarket quicker,
            // 100-0 braking distances.
            TrackData pi = realTrack("phillip_island");
            float[] smp = new float[7];
            double prevBrakeDist = 1e9;
            for (int gen = 1; gen <= 4; gen++) {
                for (int exh = 0; exh < 3; exh++) {
                    GameState ag = new GameState();
                    ag.gen = gen; ag.exhaust = exh;
                    ag.weatherLocked = true; ag.weather = GameState.Weather.CLOUDY;
                    ag.startRace(pi); ag.phase = GameState.Phase.RACE;
                    ag.gyroEnabled = false;
                    double t = 0, t100 = -1, t160 = -1; float top = 0;
                    for (int i = 0; i < 60 * 40; i++) {
                        pi.sample(ag.progress, smp);
                        ag.px = smp[0]; ag.pz = smp[2];
                        ag.heading = (float) Math.atan2(smp[3], -smp[4]);
                        ag.lateral = 0; ag.throttle = 1; ag.brake = 0; ag.dragLean = 0;
                        ag.update(1f / 60f); t += 1.0 / 60;
                        float kmh = ag.speedKmh(); top = Math.max(top, kmh);
                        if (t100 < 0 && kmh >= 100) t100 = t;
                        if (t160 < 0 && kmh >= 160) t160 = t;
                    }
                    System.out.printf("ACCEL cloudy gen%d exh%d 0-100=%.2f 0-160=%.2f top=%.0f%n",
                            gen, exh, t100, t160, top);
                    if (exh == 0)
                        check(Math.abs(t100 - 3.0) <= 0.08,
                                "gen" + gen + " stock 0-100=3.0s measured=" + t100);
                    else
                        check(t100 < 2.97 && t100 > 2.75,
                                "gen" + gen + " exh" + exh + " 0-100 quicker=" + t100);
                    check(top > 205 && top < 230,
                            "gen" + gen + " exh" + exh + " top speed plausible=" + top);
                }
                // Braking 100-0.
                GameState ag = new GameState();
                ag.gen = gen; ag.weatherLocked = true;
                ag.weather = GameState.Weather.CLOUDY;
                ag.startRace(pi); ag.phase = GameState.Phase.RACE;
                ag.gyroEnabled = false; ag.speed = 100f / 3.6f; ag.gear = 3;
                double dist = 0, bt = 0;
                for (int i = 0; i < 60 * 10 && ag.speed > 0.5f; i++) {
                    pi.sample(ag.progress, smp);
                    ag.px = smp[0]; ag.pz = smp[2];
                    ag.heading = (float) Math.atan2(smp[3], -smp[4]);
                    ag.lateral = 0; ag.throttle = 0; ag.brake = 1; ag.dragLean = 0;
                    dist += ag.speed / 60f;
                    ag.update(1f / 60f); bt += 1.0 / 60;
                }
                System.out.printf("BRAKE cloudy gen%d 100-0 dist=%.1fm time=%.2fs%n",
                        gen, dist, bt);
                check(dist < prevBrakeDist && dist > 25 && dist < 45,
                        "gen" + gen + " braking distance hdOrdered=" + dist);
                prevBrakeDist = dist;
            }
        }



        // --- v1.9.8 weather / off-track physics multipliers ---
        {
            check(GameState.weatherHandlingFactor(GameState.Weather.SUNNY) == 1.10f
                    && GameState.weatherHandlingFactor(GameState.Weather.CLOUDY) == 1.00f
                    && GameState.weatherHandlingFactor(GameState.Weather.RAIN) == 0.80f,
                    "weather handling factors sunny1.10 cloudy1.00 wet0.80");
            check(GameState.weatherEngineFactor(GameState.Weather.SUNNY) == 0.95f
                    && GameState.weatherEngineFactor(GameState.Weather.CLOUDY) == 1.00f
                    && GameState.weatherEngineFactor(GameState.Weather.RAIN) == 0.90f,
                    "weather engine factors sunny0.95 cloudy1.00 wet0.90");
            check(GameState.weatherBrakeFactor(GameState.Weather.SUNNY) == 1.00f
                    && GameState.weatherBrakeFactor(GameState.Weather.CLOUDY) == 1.00f
                    && GameState.weatherBrakeFactor(GameState.Weather.RAIN) == 0.80f,
                    "weather brake factors sunny1.00 cloudy1.00 wet0.80");
            check(GameState.OFF_TRACK_ACCEL_FACTOR == 0.5f
                    && GameState.OFF_TRACK_BRAKE_FACTOR == 2.0f,
                    "off-track accel 0.5x brake 2.0x constants");
            GameState og = new GameState(); og.generousLimits = false;
            check(!og.offTrackPhysics(6.5f, 13f) && !og.offTrackPhysics(7.7f, 13f)
                    && og.offTrackPhysics(7.71f, 13f)
                    && og.offTrackPhysics(-9f, 13f),
                    "off-track physics starts beyond road+kerb");

            // Exact demand factors at the BikeDynamics level.
            BikeSpec specW = BikeSpec.defaults()[0];
            java.util.function.Supplier<BikeDynamics> mk = () -> {
                BikeDynamics d = new BikeDynamics(); d.reset(); return d;
            };
            BikeDynamics baseD = mk.get();
            baseD.step(specW, 0f, 1f, 0f, 20f, 8000f, 2, 0f, 0f, 1.45f, false, 1f/60f);
            BikeDynamics off = mk.get(); off.offTrack = true;
            off.step(specW, 0f, 1f, 0f, 20f, 8000f, 2, 0f, 0f, 0.55f, false, 1f/60f);
            check(Math.abs(off.driveAccel - baseD.driveAccel * 0.5f) < 1e-5
                    && Math.abs(off.accel - baseD.accel * 0.5f) < 0.02f,
                    "off-track drive accel exactly half base=" + baseD.accel
                            + " off=" + off.accel);
            BikeDynamics brakeBase = mk.get();
            brakeBase.step(specW, 0f, 0f, 1f, 27.78f, 6000f, 3, 0f, 0f, 1.45f, false, 1f/60f);
            BikeDynamics brakeOff = mk.get(); brakeOff.offTrack = true;
            brakeOff.step(specW, 0f, 0f, 1f, 27.78f, 6000f, 3, 0f, 0f, 0.55f, false, 1f/60f);
            check(Math.abs(brakeOff.brakeAccelDemand
                            - brakeBase.brakeAccelDemand * 2f) < 1e-5
                    && brakeOff.accel < brakeBase.accel * 1.8f,
                    "off-track braking demand exactly double, delivered base="
                            + brakeBase.accel + " off=" + brakeOff.accel);
            // Weather demand factors.
            for (GameState.Weather w : GameState.Weather.values()) {
                BikeDynamics d = mk.get();
                d.engineFactor = GameState.weatherEngineFactor(w);
                d.brakeFactor = GameState.weatherBrakeFactor(w);
                d.handlingFactor = GameState.weatherHandlingFactor(w);
                d.step(specW, 0f, 1f, 1f, 20f, 8000f, 2, 0f, 0f, 1.45f,
                        w == GameState.Weather.RAIN, 1f/60f);
                float rawDrive = BikeDynamics.engineAccel(specW, 8000f, 2, 1f);
                check(Math.abs(d.driveAccel - rawDrive
                                * GameState.weatherEngineFactor(w)) < 1e-5
                        && Math.abs(d.brakeAccelDemand - specW.brakeDecel
                                * GameState.weatherBrakeFactor(w)) < 1e-5,
                        "weather demand factors exact " + w);
            }

            // Simulated 0-100 + 100-0 per weather, stock, every gen;
            // off-track accel/brake/coast on Gen1 cloudy.
            TrackData pi2 = realTrack("phillip_island");
            float[] smp2 = new float[7];
            for (GameState.Weather w : new GameState.Weather[]{
                    GameState.Weather.SUNNY, GameState.Weather.RAIN}) {
                for (int gen = 1; gen <= 4; gen++) {
                    GameState ag = new GameState();
                    ag.gen = gen; ag.weatherLocked = true; ag.weather = w;
                    ag.startRace(pi2); ag.phase = GameState.Phase.RACE;
                    ag.gyroEnabled = false;
                    double t = 0, t100 = -1;
                    for (int i = 0; i < 60 * 20 && t100 < 0; i++) {
                        pi2.sample(ag.progress, smp2);
                        ag.px = smp2[0]; ag.pz = smp2[2];
                        ag.heading = (float) Math.atan2(smp2[3], -smp2[4]);
                        ag.lateral = 0; ag.throttle = 1; ag.brake = 0; ag.dragLean = 0;
                        ag.update(1f / 60f); t += 1.0 / 60;
                        if (ag.speedKmh() >= 100) t100 = t;
                    }
                    GameState bg = new GameState();
                    bg.gen = gen; bg.weatherLocked = true; bg.weather = w;
                    bg.startRace(pi2); bg.phase = GameState.Phase.RACE;
                    bg.gyroEnabled = false; bg.speed = 100f / 3.6f; bg.gear = 3;
                    double dist = 0;
                    for (int i = 0; i < 60 * 10 && bg.speed > 0.5f; i++) {
                        pi2.sample(bg.progress, smp2);
                        bg.px = smp2[0]; bg.pz = smp2[2];
                        bg.heading = (float) Math.atan2(smp2[3], -smp2[4]);
                        bg.lateral = 0; bg.throttle = 0; bg.brake = 1; bg.dragLean = 0;
                        dist += bg.speed / 60f;
                        bg.update(1f / 60f);
                    }
                    System.out.printf("WEATHER %s gen%d stock 0-100=%.2f brake100-0=%.1fm%n",
                            w, gen, t100, dist);
                    check(t100 > 3.0 && t100 < 4.2 && dist > 25 && dist < 60,
                            "weather sim slower than cloudy baseline " + w
                                    + " gen" + gen + " t100=" + t100 + " dist=" + dist);
                }
            }
            // Off-track vs on-track, Gen1 cloudy, straight-line held
            // at a fixed lateral (centre vs beyond kerb).
            float[] latCases = {0f, pi2.width * 0.5f + 4f};
            double[] accelT = new double[2], brakeD = new double[2], coastV = new double[2], accelV = new double[2];
            for (int c = 0; c < 2; c++) {
                GameState ag = new GameState();
                ag.gen = 1; ag.generousLimits = false; ag.weatherLocked = true;
                ag.weather = GameState.Weather.CLOUDY;
                ag.startRace(pi2); ag.phase = GameState.Phase.RACE;
                ag.gyroEnabled = false;
                double t = 0; accelT[c] = -1;
                for (int i = 0; i < 60 * 20 && accelT[c] < 0; i++) {
                    pi2.sample(ag.progress, smp2);
                    float rx = -smp2[4], rz = smp2[3];
                    ag.px = smp2[0] + rx * latCases[c];
                    ag.pz = smp2[2] + rz * latCases[c];
                    ag.heading = (float) Math.atan2(smp2[3], -smp2[4]);
                    ag.throttle = 1; ag.brake = 0; ag.dragLean = 0;
                    ag.update(1f / 60f); t += 1.0 / 60;
                    if (ag.speedKmh() >= 100) accelT[c] = t;
                }
                accelV[c] = ag.speedKmh();
                GameState bg = new GameState();
                bg.gen = 1; bg.generousLimits = false; bg.weatherLocked = true;
                bg.weather = GameState.Weather.CLOUDY;
                bg.startRace(pi2); bg.phase = GameState.Phase.RACE;
                bg.gyroEnabled = false; bg.speed = 100f / 3.6f; bg.gear = 3;
                double dist = 0;
                for (int i = 0; i < 60 * 10 && bg.speed > 0.5f; i++) {
                    pi2.sample(bg.progress, smp2);
                    float rx = -smp2[4], rz = smp2[3];
                    bg.px = smp2[0] + rx * latCases[c];
                    bg.pz = smp2[2] + rz * latCases[c];
                    bg.heading = (float) Math.atan2(smp2[3], -smp2[4]);
                    bg.throttle = 0; bg.brake = 1; bg.dragLean = 0;
                    dist += bg.speed / 60f;
                    bg.update(1f / 60f);
                }
                brakeD[c] = dist;
                GameState cg = new GameState();
                cg.gen = 1; cg.generousLimits = false; cg.weatherLocked = true;
                cg.weather = GameState.Weather.CLOUDY;
                cg.startRace(pi2); cg.phase = GameState.Phase.RACE;
                cg.gyroEnabled = false; cg.speed = 30f; cg.gear = 4;
                for (int i = 0; i < 60 * 3; i++) {
                    pi2.sample(cg.progress, smp2);
                    float rx = -smp2[4], rz = smp2[3];
                    cg.px = smp2[0] + rx * latCases[c];
                    cg.pz = smp2[2] + rz * latCases[c];
                    cg.heading = (float) Math.atan2(smp2[3], -smp2[4]);
                    cg.throttle = 0; cg.brake = 0; cg.dragLean = 0;
                    cg.update(1f / 60f);
                }
                coastV[c] = cg.speed;
            }
            System.out.printf("OFFTRACK gen1 cloudy 0-100 on=%.2f off=%.2f brake on=%.1fm off=%.1fm coast3s on=%.2f off=%.2f m/s%n",
                    accelT[0], accelT[1], brakeD[0], brakeD[1], coastV[0], coastV[1]);
            // v1.9.39: surface drag caps off-track full-throttle
            // speed near the 60 km/h floor, so 100 km/h is never
            // reached off track (supersedes half-rate 0-100).
            check(accelT[1] < 0 && accelV[1] > 55 && accelV[1] < 80,
                    "off-track drag caps accel near 60kmh t on=" + accelT[0]
                            + " offFinalKmh=" + accelV[1]);
            check(brakeD[1] < brakeD[0] * 0.65,
                    "off-track braking much shorter dist on=" + brakeD[0] + " off=" + brakeD[1]);
            // v1.9.39: coasting off track gets surface drag down
            // to the 60 km/h floor (supersedes unchanged coast).
            check(coastV[1] < coastV[0] - 5
                            && Math.abs(coastV[1]
                                    - GameState.OFF_TRACK_DRAG_FLOOR_MS) < 0.6,
                    "coasting off track drags to 60kmh floor on=" + coastV[0]
                            + " off=" + coastV[1]);
        }

        // --- cluster black bar (v1.9.3): pitched screen top edge must
        // clear the vertical housing rear face (z=-0.455) Gen1-3 ---
        for (int gen = 1; gen <= 3; gen++) {
            float[][] scr = BikeFactory.clusterScreen(gen);
            float minZ = 99f;
            for (float[] c : scr) minZ = Math.min(minZ, c[2]);
            check(minZ > -0.455f,
                    "gen" + gen + " cluster screen clears housing minZ=" + minZ);
        }

        // --- v1.9.5 menu buttons vs showcase drag (exhaust tap bug) ---
        float[][] aspects = {{2400, 1080}, {2208, 1840}, {1920, 1080},
                {2560, 1600}, {1600, 1200}};
        for (float[] a : aspects) {
            float w = a[0], h = a[1];
            float[][] rects = {MenuLayout.exhaustRect(w, h),
                    MenuLayout.aiRect(w, h), MenuLayout.variantRect(w, h)};
            String[] names = {"exhaust", "AI", "variant"};
            for (int i = 0; i < rects.length; i++) {
                float[] mr = rects[i];
                float[][] pts = {{mr[0] + mr[2] / 2, mr[1] + mr[3] / 2},
                        {mr[0] + 1, mr[1] + 1}, {mr[0] + mr[2] - 1, mr[1] + 1},
                        {mr[0] + 1, mr[1] + mr[3] - 1},
                        {mr[0] + mr[2] - 1, mr[1] + mr[3] - 1}};
                for (float[] pt : pts) {
                    boolean hit = i == 0 ? MenuLayout.exhaustHit(pt[0], pt[1], w, h)
                            : i == 1 ? MenuLayout.aiHit(pt[0], pt[1], w, h)
                            : MenuLayout.variantHit(pt[0], pt[1], w, h);
                    check(hit && !MenuLayout.showcaseDrag(pt[0], pt[1], w, h),
                            names[i] + " button reachable (not drag) at "
                                    + (int) w + "x" + (int) h);
                }
            }
            check(MenuLayout.showcaseDrag(w * 0.78f, h * 0.42f, w, h),
                    "showcase centre still drags at " + (int) w + "x" + (int) h);
            // v1.9.27: exhaust lives on the GARAGE tab (left panel).
            float[] er = MenuLayout.exhaustRect(w, h);
            check(MenuLayout.exhaustHit(er[0] + er[2] / 2,
                            er[1] + er[3] / 2, w, h),
                    "exhaust centre hit at " + (int) w + "x" + (int) h);
        }
        GameState eg = new GameState();
        int[] seq = new int[4];
        for (int i = 0; i < 4; i++) { seq[i] = eg.exhaust; eg.cycleExhaust(); }
        check(seq[0] == 0 && seq[1] == 1 && seq[2] == 2 && seq[3] == 0,
                "exhaust cycles Stock->Akrapovic->Yoshimura->Stock");
        for (int i = 0; i < 3; i++)
            check(EngineAudioModel.settingFromInt(
                    EngineAudioModel.settingToInt(i)) == i,
                    "exhaust setting persists round-trip " + i);

        // --- trees on track (v1.9.6): every tree/hedge/horizon item
        // clearance-checked against the nearest centreline segment of
        // the whole circuit (hairpins/infield loops included), shipped
        // seed + extra seeds, all four real circuits ---
        {
            String[] ids = {"phillip_island", "mugello", "silverstone", "laguna_seca"};
            float[] density = {18f / 85f, 1.0f, 12f / 85f, 45f / 85f};
            for (int idx = 0; idx < ids.length; idx++) {
                TrackData rt = realTrack(ids[idx]);
                rt.theme = idx;
                rt.treeDensity = density[idx];
                int slots = (int) (300 * (0.4f + rt.treeDensity));
                long[] seeds = {1234 + idx * 77L, 7L, 99991L};
                for (long seed : seeds) {
                    java.util.Random rng = new java.util.Random(seed);
                    java.util.List<TreePlacement.Horizon> hz =
                            TreePlacement.horizon(rt, rng);
                    java.util.List<TreePlacement.Tree> trees =
                            TreePlacement.trees(rt, rng);
                    java.util.List<TreePlacement.Hedge> hedges =
                            TreePlacement.hedges(rt, rng);
                    float minSlack = Float.MAX_VALUE;
                    for (TreePlacement.Tree tr : trees)
                        minSlack = Math.min(minSlack,
                                TreePlacement.distanceToTrack(rt, tr.x, tr.z)
                                        - TreePlacement.requiredDistance(rt, tr.canopyR));
                    for (TreePlacement.Hedge hd : hedges)
                        minSlack = Math.min(minSlack,
                                TreePlacement.distanceToTrack(rt, hd.x, hd.z)
                                        - TreePlacement.requiredDistance(rt, hd.r));
                    for (TreePlacement.Horizon h : hz)
                        minSlack = Math.min(minSlack,
                                TreePlacement.distanceToTrack(rt, h.x, h.z)
                                        - TreePlacement.requiredDistance(rt, h.r));
                    check(minSlack > 0f,
                            ids[idx] + " seed " + seed + " no tree/hedge/horizon"
                                    + " inside wall+canopy, minSlack="
                                    + String.format("%.2f", minSlack) + "m");
                    check(trees.size() >= slots * 0.85f,
                            ids[idx] + " seed " + seed + " trees kept "
                                    + trees.size() + "/" + slots);
                    check(hedges.size() >= 140 * 0.85f,
                            ids[idx] + " seed " + seed + " hedges kept "
                                    + hedges.size() + "/140");
                    check(hz.size() >= 90 * 0.7f,
                            ids[idx] + " seed " + seed + " horizon kept "
                                    + hz.size() + "/90");
                }
            }
        }


        // --- buildings/crowds behind the fence (v1.9.21): every
        // structure footprint (grandstand pavilions, pit complex,
        // paddock, Wing/villa, marshal huts, all sign boards,
        // gantry/bridge supports) clearance-checked densely against
        // the whole circuit, all four real circuits ---
        {
            String[] ids = {"phillip_island", "mugello", "silverstone", "laguna_seca"};
            float[] pitSides = {1f, 1f, -1f, 1f};
            for (int idx = 0; idx < ids.length; idx++) {
                TrackData rt = realTrack(ids[idx]);
                rt.theme = idx;
                rt.pitSide = pitSides[idx];
                // corner fractions from the shipped JSON
                String text = new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get(
                                "app/src/main/assets/tracks/" + ids[idx] + ".json")),
                        "UTF-8");
                int cStart = text.indexOf("\"corners\"");
                int cEnd = text.indexOf("\"scenery\"", cStart);
                String cornersBody = text.substring(cStart,
                        cEnd > cStart ? cEnd : text.length());
                java.util.regex.Matcher cm = java.util.regex.Pattern
                        .compile("\"at_fraction\"\\s*:\\s*([0-9.]+)")
                        .matcher(cornersBody);
                java.util.List<Float> fracs = new java.util.ArrayList<Float>();
                while (cm.find()) fracs.add(Float.parseFloat(cm.group(1)));
                rt.cornerFrac = new float[fracs.size()];
                rt.cornerNames = new String[fracs.size()];
                for (int i = 0; i < fracs.size(); i++) {
                    rt.cornerFrac[i] = fracs.get(i);
                    rt.cornerNames[i] = "Corner" + i;
                }
                java.util.List<SceneryPlacement.Item> items =
                        SceneryPlacement.all(rt);
                float req = SceneryPlacement.requiredDistance(rt);
                float minSlack = Float.MAX_VALUE;
                String worst = "";
                int grandstands = 0, signs = 0;
                for (SceneryPlacement.Item it : items) {
                    // dense re-check, independent of placement cache
                    float d = SceneryPlacement.footprintMinDistance(rt,
                            it.cx, it.cz, it.tx, it.tz,
                            it.halfLen, it.halfDepth);
                    if (d - req < minSlack) {
                        minSlack = d - req;
                        worst = SceneryPlacement.kindName(it.kind)
                                + "#" + it.index;
                    }
                    if (it.kind == SceneryPlacement.GRANDSTAND) grandstands++;
                    if (it.kind >= SceneryPlacement.SIGN_SPONSOR
                            && it.kind <= SceneryPlacement.SIGN_MARSHAL) signs++;
                }
                check(minSlack > 0f,
                        ids[idx] + " all " + items.size()
                                + " structures behind fence, minSlack="
                                + String.format("%.2f", minSlack)
                                + "m worst=" + worst);
                check(grandstands == 6,
                        ids[idx] + " 6 crowd pavilions kept, got "
                                + grandstands);
                check(signs == 52 + fracs.size() * 5
                                + SceneryPlacement.marshalPosts(rt).size(),
                        ids[idx] + " all sign boards kept, got " + signs);
                check(SceneryPlacement.gantrySupports(rt).size() == 2,
                        ids[idx] + " gantry supports behind fence");
                check(SceneryPlacement.bridgeSupports(rt).size()
                                == (idx == 3 ? 2 : 0),
                        ids[idx] + " bridge supports behind fence");
                // crowd pavilion footprint is the raised stand, and
                // its centre is well behind the fence line
                for (SceneryPlacement.Item it
                        : SceneryPlacement.grandstands(rt))
                    check(Math.abs(it.lat) > SceneryPlacement.fenceDistance(rt)
                                    + it.halfDepth,
                            ids[idx] + " pavilion #" + it.index
                                    + " centre behind fence");
                // v1.9.22: crowds outside the fence PERIMETER --
                // no infield pavilions (Phillip Island report), and
                // every crowd-material surface (tier risers + dot
                // bounds) dense-checked behind fence + margin and
                // outside the circuit loop
                for (SceneryPlacement.Item it
                        : SceneryPlacement.grandstands(rt))
                    check(!SceneryPlacement.insideTrackLoop(rt, it.cx, it.cz),
                            ids[idx] + " pavilion #" + it.index
                                    + " outside fence perimeter (not infield)");
                java.util.List<SceneryPlacement.Item> crowd =
                        SceneryPlacement.crowdSurfaces(rt);
                float crowdSlack = Float.MAX_VALUE;
                boolean crowdOutside = true;
                for (SceneryPlacement.Item it : crowd) {
                    float d = SceneryPlacement.footprintMinDistance(rt,
                            it.cx, it.cz, it.tx, it.tz,
                            it.halfLen, it.halfDepth);
                    crowdSlack = Math.min(crowdSlack, d - req);
                    crowdOutside &= !SceneryPlacement.insideTrackLoop(
                            rt, it.cx, it.cz);
                }
                check(crowd.size() == 72 && crowdSlack > 0f && crowdOutside,
                        ids[idx] + " 72 crowd surfaces behind fence+margin"
                                + " and outside perimeter, minSlack="
                                + String.format("%.2f", crowdSlack) + "m");
            }
        }

        // v1.9.22 crowd-material audit: material 12 (crowd texture)
        // only on pavilion risers + dots; marshal windows and Wing
        // glass are material 10
        {
            String src = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get("app/src/main/java/com/edrift/"
                            + "mt09gp/gl/GlRenderer.java")), "UTF-8");
            int crowdMat = 0, at = 0;
            while ((at = src.indexOf(", 12f);", at)) >= 0) {
                crowdMat++; at += 7;
            }
            check(crowdMat == 2,
                    "crowd material 12 only on pavilion risers+dots, uses="
                            + crowdMat);
            check(src.contains("glass, 10f); // glass, NOT crowd")
                            && src.contains("0xFF1A2836), 10f); // glass"),
                    "marshal/Wing glass is material 10, not crowd");
        }

        // --- v1.9.11 Eurobeat soundtrack + music/volume menu ---
        {
            check(MusicModel.TRACKS.length == 4, "eurobeat collection has 4 tracks");
            boolean dataOk = true;
            java.util.Set<String> titles = new java.util.HashSet<String>();
            for (MusicModel.Track tr : MusicModel.TRACKS) {
                titles.add(tr.title);
                dataOk &= tr.bpm >= 140 && tr.bpm <= 170
                        && tr.chordOff.length == 16
                        && tr.chordMinor.length == 16
                        && tr.vocalNotes.length == 3
                        && tr.vocalVowels.length == 3
                        && tr.lyricsJp.length == 4
                        && tr.lyricsRomaji.length == 4
                        && tr.lyricsEnglish.length == 4;
                for (int i = 0; i < 4; i++)
                    dataOk &= tr.lyricsJp[i].length() > 3
                            && tr.lyricsRomaji[i].length() > 8
                            && tr.lyricsEnglish[i].length() > 8;
                for (int ph = 0; ph < 3; ph++) {
                    dataOk &= tr.vocalNotes[ph].length == 32
                            && tr.vocalVowels[ph].length == 32;
                    int sung = 0;
                    for (int i = 0; i < 32; i++) {
                        int n = tr.vocalNotes[ph][i];
                        int v = tr.vocalVowels[ph][i];
                        dataOk &= (n >= 0 && n <= 24) || n == -98 || n == -99;
                        dataOk &= v >= -1 && v <= 4;
                        if (n >= 0) sung++;
                    }
                    dataOk &= sung >= 8;
                }
            }
            check(dataOk && titles.size() == 4,
                    "eurobeat tracks bpm/lyrics/vocal phrases valid + distinct");
            check(MusicModel.cycleVolumePercent(75) == 100
                    && MusicModel.cycleVolumePercent(100) == 0
                    && MusicModel.cycleVolumePercent(0) == 25
                    && MusicModel.clampVolumePercent(63) == 75
                    && MusicModel.clampVolumePercent(62) == 50,
                    "volume percent cycles 0/25/50/75/100");
            check(MusicModel.gainForPercent(0) == 0f
                    && MusicModel.gainForPercent(25) < MusicModel.gainForPercent(50)
                    && MusicModel.gainForPercent(50) < MusicModel.gainForPercent(75)
                    && MusicModel.gainForPercent(75) < MusicModel.gainForPercent(100)
                    && MusicModel.gainForPercent(100) == 1f,
                    "volume gain monotonic 0..1");
            boolean shuffleOk = true;
            for (int cur = 0; cur < 4; cur++)
                for (int i = 0; i < 20; i++)
                    shuffleOk &= MusicModel.nextTrack(cur, i / 20f) != cur;
            check(shuffleOk, "shuffle next track never repeats current");
            GameState mg = new GameState();
            check(mg.musicEnabled && mg.musicVolume == 75 && mg.engineVolume == 100,
                    "music defaults on, M VOL 75, E VOL 100");
            mg.cycleMusicVolume(); mg.cycleEngineVolume();
            check(mg.musicVolume == 100 && mg.engineVolume == 0,
                    "game music/engine volume cycle independently");

            // Menu hitboxes: MUSIC / M VOL / E VOL win over drag zone.
            for (float[] a2 : aspects) {
                float w = a2[0], h = a2[1];
                float[][] rects = {MenuLayout.musicRect(w, h),
                        MenuLayout.musicVolRect(w, h),
                        MenuLayout.engineVolRect(w, h)};
                String[] names = {"music", "musicVol", "engineVol"};
                for (int i = 0; i < rects.length; i++) {
                    float[] mr = rects[i];
                    float[][] pts = {{mr[0] + mr[2] / 2, mr[1] + mr[3] / 2},
                            {mr[0] + 1, mr[1] + 1},
                            {mr[0] + mr[2] - 1, mr[1] + 1},
                            {mr[0] + 1, mr[1] + mr[3] - 1},
                            {mr[0] + mr[2] - 1, mr[1] + mr[3] - 1}};
                    for (float[] pt : pts) {
                        boolean hit = i == 0
                                ? MenuLayout.musicHit(pt[0], pt[1], w, h)
                                : i == 1 ? MenuLayout.musicVolHit(pt[0], pt[1], w, h)
                                : MenuLayout.engineVolHit(pt[0], pt[1], w, h);
                        check(hit && !MenuLayout.showcaseDrag(pt[0], pt[1], w, h),
                                names[i] + " button reachable (not drag) at "
                                        + (int) w + "x" + (int) h);
                    }
                }
            }

            // v1.9.13 packaged soundtrack: finished OGG files in assets,
            // streamed by MusicPlayer; no realtime music synth in game.
            for (int tr = 0; tr < 4; tr++) {
                MusicModel.Track t = MusicModel.TRACKS[tr];
                java.io.File f = new java.io.File(
                        "app/src/main/assets/" + t.assetPath);
                boolean ogg = false;
                try (java.io.FileInputStream in =
                             new java.io.FileInputStream(f)) {
                    byte[] head = new byte[4];
                    ogg = in.read(head) == 4
                            && head[0] == 'O' && head[1] == 'g'
                            && head[2] == 'g' && head[3] == 'S';
                } catch (Exception ignored) {}
                System.out.printf("EUROBEAT packaged track%d %s bpm%d %.1fs %d bytes%n",
                        tr, t.title, t.bpm, t.durationSeconds, f.length());
                check(f.isFile() && f.length() > 400000 && ogg,
                        "track" + tr + " packaged OGG asset present "
                                + t.assetPath + " bytes=" + f.length());
                check(t.durationSeconds > 30 && t.durationSeconds < 180,
                        "track" + tr + " full-length duration "
                                + t.durationSeconds + "s");
            }
            check(!new java.io.File("app/src/main/java/com/edrift/mt09gp"
                    + "/audio/EurobeatSynth.java").exists(),
                    "no realtime EurobeatSynth in shipped game");
            check(new java.io.File("app/src/main/java/com/edrift/mt09gp"
                    + "/audio/MusicPlayer.java").isFile(),
                    "packaged MusicPlayer present");

            // v1.9.15 packaged engine loops: assets, weights, fallback.
            {
                int oggCount = 0;
                long oggBytes = 0;
                for (int e = 0; e < 3; e++) {
                    for (int layer = 0; layer < 5; layer++) {
                        for (int l = 0; l < 3; l++) {
                            java.io.File f = new java.io.File(
                                    "app/src/main/assets/"
                                    + EngineAudioModel.packagedLoopPath(e, layer, l));
                            boolean ogg = false;
                            try (java.io.FileInputStream in =
                                         new java.io.FileInputStream(f)) {
                                byte[] head = new byte[4];
                                ogg = in.read(head) == 4
                                        && head[0] == 'O' && head[1] == 'g'
                                        && head[2] == 'g' && head[3] == 'S';
                            } catch (Exception ignored) {}
                            if (f.isFile() && f.length() > 8000 && ogg) {
                                oggCount++;
                                oggBytes += f.length();
                            }
                        }
                    }
                    for (int v = 0; v < 3; v++) {
                        java.io.File f = new java.io.File(
                                "app/src/main/assets/"
                                + EngineAudioModel.packagedPopPath(e, v));
                        if (f.isFile() && f.length() > 3000) {
                            oggCount++;
                            oggBytes += f.length();
                        }
                    }
                    java.io.File bf = new java.io.File(
                            "app/src/main/assets/"
                            + EngineAudioModel.packagedBlipPath(e));
                    if (bf.isFile() && bf.length() > 2000) {
                        oggCount++;
                        oggBytes += bf.length();
                    }
                }
                java.io.File starter = new java.io.File(
                        "app/src/main/assets/engine/starter.ogg");
                if (starter.isFile() && starter.length() > 5000) {
                    oggCount++;
                    oggBytes += starter.length();
                }
                System.out.printf("ENGINE packaged ogg=%d bytes=%d%n",
                        oggCount, oggBytes);
                check(oggCount == 58 && oggBytes > 900000
                                && oggBytes < 2000000,
                        "58 packaged engine OGG assets present bytes="
                                + oggBytes);
                check(new java.io.File("app/src/main/java/com/edrift/mt09gp"
                                + "/audio/EngineLoopBank.java").isFile(),
                        "packaged EngineLoopBank present (synth fallback kept)");
                float[] w = new float[15];
                boolean weightsOk = true;
                for (float rpm = 0; rpm <= 12000; rpm += 137f) {
                    for (float load = 0f; load <= 1.001f; load += 0.11f) {
                        EngineAudioModel.packagedWeightsInto(rpm, load, w);
                        float sum = 0f;
                        int nz = 0;
                        for (float v : w) {
                            sum += v;
                            if (v > 0.001f) nz++;
                            if (v < -0.001f || v > 1.001f) weightsOk = false;
                        }
                        if (Math.abs(sum - 1f) > 0.01f || nz > 4) {
                            weightsOk = false;
                        }
                    }
                }
                check(weightsOk,
                        "packaged RPM/load weights sum to 1, max 4 layers");
                check(EngineAudioModel.packagedCycles(0) == 20
                                && EngineAudioModel.packagedCycles(4) == 183,
                        "packaged loop cycles match render script");
            }
            // Distinct tempo/key + rotation + now-playing defaults.
            {
                int minBpm = 999, maxBpm = 0;
                java.util.Set<Integer> roots = new java.util.HashSet<Integer>();
                java.util.Set<String> assets = new java.util.HashSet<String>();
                for (MusicModel.Track tr : MusicModel.TRACKS) {
                    minBpm = Math.min(minBpm, tr.bpm);
                    maxBpm = Math.max(maxBpm, tr.bpm);
                    roots.add(tr.rootMidi);
                    assets.add(tr.assetPath);
                }
                check(maxBpm - minBpm >= 26 && roots.size() == 4
                        && assets.size() == 4,
                        "tracks distinct tempo spread " + (maxBpm - minBpm)
                                + "bpm + 4 keys + 4 asset files");
                int cur = 0; boolean rotOk = true;
                for (int i = 0; i < 40; i++) {
                    int nxt = MusicModel.nextTrack(cur, (i * 37 % 100) / 100f);
                    rotOk &= nxt != cur && nxt >= 0 && nxt < 4;
                    cur = nxt;
                }
                check(rotOk, "packaged rotation shuffled, no immediate repeat");
                GameState ng = new GameState();
                check(ng.musicTrackIdx == -1 && ng.musicTitleTimer == 0f
                        && !ng.musicGuardTripped,
                        "now-playing defaults empty");
            }
        }

            // v1.9.16 packaged texture atlases: assets, regions, wiring.
            {
                String[] texAssets = {"world_albedo.webp", "world_pbr.webp",
                        "sky_atlas.webp", "signage_atlas.webp", "rider_atlas.webp"};
                long texBytes = 0;
                for (String name : texAssets) {
                    java.io.File f = new java.io.File(
                            "app/src/main/assets/textures/" + name);
                    boolean webp = false;
                    try (java.io.FileInputStream in =
                                 new java.io.FileInputStream(f)) {
                        byte[] head = new byte[12];
                        webp = in.read(head) == 12
                                && head[0] == 'R' && head[1] == 'I'
                                && head[8] == 'W' && head[9] == 'E'
                                && head[10] == 'B' && head[11] == 'P';
                    } catch (Exception ignored) {}
                    texBytes += f.length();
                    check(f.isFile() && f.length() > 15000 && webp,
                            "packaged texture " + name + " WebP bytes="
                                    + f.length());
                }
                check(texBytes > 900000 && texBytes < 3000000,
                        "packaged texture total bytes=" + texBytes);
                check(SignageAtlas.region("board0") != null
                                && SignageAtlas.region("board23") != null
                                && SignageAtlas.region("corner:DOOHAN CORNER") != null
                                && SignageAtlas.region("corner:THE CORKSCREW (TURN 8)") != null
                                && SignageAtlas.region("distance300") != null
                                && SignageAtlas.region("distance50") != null
                                && SignageAtlas.region("marshal:MARSHAL") != null
                                && SignageAtlas.region("gantry") != null
                                && SignageAtlas.region("pit:PHILLIP ISLAND") != null
                                && SignageAtlas.region("pit:LAGUNA SECA") != null
                                && SignageAtlas.region("nope") == null,
                        "signage atlas regions board/corner/distance/marshal/gantry/pit");
                try {
                    String gl = new String(java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get("app/src/main/java/com/"
                                    + "edrift/mt09gp/gl/GlRenderer.java")), "UTF-8");
                    String[] needles = {"world_albedo.webp", "world_pbr.webp",
                            "sky_atlas.webp", "signage_atlas.webp",
                            "rider_atlas.webp", "uWorldTex", "uSkyTex",
                            "uRiderTex", "uOutfit", "pollPackagedTextures",
                            "texture-pack-decode", "SignageAtlas.region",
                            "distance\" + dist", "SceneryPlacement.signs"};
                    for (String needle : needles)
                        check(gl.contains(needle),
                                "packaged texture wiring contains " + needle);
                } catch (Exception e) {
                    check(false, "packaged texture wiring readable: " + e);
                }
            }
            // v1.9.17 crash fix: quit race -> menu -> change map.
            // Gate stress: repeated quit/start same circuit must not
            // rebuild; each circuit change builds exactly once;
            // signage arrival and surface recreation rebuild once.
            {
                WorldBuildGate gate = new WorldBuildGate();
                gate.surfaceCreated();
                int builds = 0;
                // Race Phillip Island, quit, change through all maps,
                // start/quit repeatedly (Justin's crash sequence).
                for (int cycle = 0; cycle < 25; cycle++) {
                    for (int idx = 0; idx < 4; idx++) {
                        if (gate.shouldBuild(idx, true)) {
                            gate.markBuilt(idx, true); builds++;
                        }
                        // quit to menu + start race, same circuit:
                        check(!gate.shouldBuild(idx, true),
                                "v1.9.17 quit/start same circuit no rebuild idx="
                                        + idx + " cycle=" + cycle);
                    }
                }
                check(builds == 100,
                        "v1.9.17 25x4 map changes = 100 builds, got " + builds);
                check(gate.buildCount() == 100,
                        "v1.9.17 gate buildCount=" + gate.buildCount());
                // Signage atlas arriving rebuilds once, then cached.
                WorldBuildGate g2 = new WorldBuildGate();
                g2.surfaceCreated();
                check(g2.shouldBuild(0, false), "v1.9.17 first build needed");
                g2.markBuilt(0, false);
                check(!g2.shouldBuild(0, false), "v1.9.17 cached pre-signage");
                check(g2.shouldBuild(0, true), "v1.9.17 signage arrival rebuilds");
                g2.markBuilt(0, true);
                check(!g2.shouldBuild(0, true), "v1.9.17 cached post-signage");
                // Surface recreation forces exactly one rebuild.
                g2.surfaceCreated();
                check(g2.shouldBuild(0, true), "v1.9.17 surface recreate rebuilds");
                g2.markBuilt(0, true);
                check(!g2.shouldBuild(0, true), "v1.9.17 cached after surface rebuild");
                // Failed build retries on next request.
                g2.markFailed();
                check(g2.shouldBuild(0, true), "v1.9.17 failed build retries");
                // Wiring: renderer builds outside the game lock via gate.
                try {
                    String gl = new String(java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get("app/src/main/java/com/"
                                    + "edrift/mt09gp/gl/GlRenderer.java")), "UTF-8");
                    String[] needles = {"WorldBuildGate", "worldGate.shouldBuild",
                            "worldGate.markBuilt", "meshHeightAndDist",
                            "worldStage", "packagedGen"};
                    for (String needle : needles)
                        check(gl.contains(needle),
                                "v1.9.17 crash-fix wiring contains " + needle);
                    check(!gl.contains("List<Float> v"),
                            "v1.9.17 Builder no boxed Float list");
                    check(!gl.contains("buildWorld(game.track)"),
                            "v1.9.17 no world build inside game lock call");
                } catch (Exception e) {
                    check(false, "v1.9.17 wiring readable: " + e);
                }
            }
            // v1.9.17 single-pass terrain == brute-force old formula,
            // all circuits, sampled grid incl. corridor/hairpins.
            {
                String[] ids = {"phillip_island", "mugello",
                        "silverstone", "laguna_seca"};
                for (String id : ids) {
                    TrackData rt = realTrack(id);
                    float hw = rt.width * 0.5f;
                    float worstH = 0f, worstD = 0f;
                    float[] hd = new float[2];
                    float[] seg = new float[9];
                    java.util.Random rng = new java.util.Random(42);
                    long t0 = System.nanoTime();
                    int samples = 4000;
                    for (int i = 0; i < samples; i++) {
                        float px = -700f + rng.nextFloat() * 1400f;
                        float pz = -900f + rng.nextFloat() * 1800f;
                        TerrainProfile.meshHeightAndDist(rt, px, pz, hd);
                        // Brute force: heightAt + cap loop (old code).
                        float y = TerrainProfile.heightAt(rt, px, pz);
                        int n = rt.count();
                        for (int k = 0; k < n; k++) {
                            int j = (k + 1) % n;
                            float dx = rt.x[j] - rt.x[k];
                            float dz = rt.z[j] - rt.z[k];
                            float ll = dx * dx + dz * dz;
                            float f = ll < 1e-6f ? 0f : Math.max(0f,
                                    Math.min(1f, ((px - rt.x[k]) * dx
                                            + (pz - rt.z[k]) * dz) / ll));
                            float cx = rt.x[k] + dx * f;
                            float cz = rt.z[k] + dz * f;
                            float dist = (float) Math.hypot(px - cx, pz - cz);
                            if (dist > 45f) continue;
                            float roadY = rt.y[k] + (rt.y[j] - rt.y[k]) * f;
                            y = Math.min(y,
                                    TerrainProfile.capFor(roadY, dist, hw));
                        }
                        rt.nearestSegment(px, pz, -1, seg);
                        worstH = Math.max(worstH, Math.abs(hd[0] - y));
                        worstD = Math.max(worstD, Math.abs(hd[1] - seg[8]));
                    }
                    long ms = (System.nanoTime() - t0) / 1000000L;
                    check(worstH < 0.001f && worstD < 0.001f,
                            "v1.9.17 terrain single-pass == brute force "
                                    + id + " worstH=" + worstH
                                    + " worstD=" + worstD);
                    System.out.println("INFO v1.9.17 terrain " + id
                            + " " + samples + " pts both methods ms=" + ms);
                }
            }
            // v1.9.18 packaged FX + racing-line overlay.
            {
                long fxBytes = 0;
                for (int l = 0; l < FxAudioModel.LOOP_COUNT; l++) {
                    java.io.File f = new java.io.File(
                            "app/src/main/assets/"
                                    + FxAudioModel.loopPath(l));
                    fxBytes += f.length();
                    check(f.isFile() && f.length() > 8000,
                            "v1.9.18 fx loop " + FxAudioModel.loopPath(l)
                                    + " bytes=" + f.length());
                }
                for (int s = 0; s < 3; s++) {
                    java.io.File f = new java.io.File(
                            "app/src/main/assets/"
                                    + FxAudioModel.crashPath(s));
                    fxBytes += f.length();
                    check(f.isFile() && f.length() > 8000,
                            "v1.9.18 crash asset sev=" + s
                                    + " bytes=" + f.length());
                }
                System.out.println("INFO v1.9.18 fx assets bytes=" + fxBytes);
                check(FxAudioModel.crashSeverity(10f, false) == 0
                        && FxAudioModel.crashSeverity(40f, false) == 1
                        && FxAudioModel.crashSeverity(20f, true) == 1
                        && FxAudioModel.crashSeverity(35f, true) == 2,
                        "v1.9.18 crash severity by speed/outcome");
                check(FxAudioModel.surfaceAt(0f, 6.5f, 0.01f)
                                == FxAudioModel.SURFACE_ASPHALT
                        && FxAudioModel.surfaceAt(9f, 6.5f, 0.001f)
                                == FxAudioModel.SURFACE_GRASS
                        && FxAudioModel.surfaceAt(-9f, 6.5f, 0.01f)
                                == FxAudioModel.SURFACE_GRAVEL
                        && FxAudioModel.surfaceAt(9f, 6.5f, 0.01f)
                                == FxAudioModel.SURFACE_GRASS,
                        "v1.9.18 surface asphalt/grass/gravel classify");
                check(FxAudioModel.brakeGain(0f, 150f, 0) == 0f
                        && FxAudioModel.brakeGain(1f, 150f, 0)
                                > FxAudioModel.brakeGain(0.6f, 150f, 0)
                        && FxAudioModel.brakeGain(1f, 150f, 0)
                                > FxAudioModel.brakeGain(1f, 150f, 1)
                        && FxAudioModel.slideGain(1f, 120f, 0)
                                > FxAudioModel.slideGain(0.4f, 120f, 0)
                        && FxAudioModel.spinGain(1f, 1f, 2)
                                > FxAudioModel.spinGain(1f, 1f, 0)
                        && FxAudioModel.tyreGain(2, 2, 100f)
                                > FxAudioModel.tyreGain(0, 0, 100f)
                        && FxAudioModel.tyreGain(1, 2, 100f) == 0f
                        && FxAudioModel.tyreGain(0, 0, 0f) == 0f,
                        "v1.9.18 fx gain curves brake/slide/spin/tyre");
                // Overlay zones on every circuit, Gen1 cloudy and
                // Gen4 wet: all three zones present, blue majority,
                // wet braking zones no shorter than dry.
                String[] ids2 = {"phillip_island", "mugello",
                        "silverstone", "laguna_seca"};
                for (String id : ids2) {
                    TrackData rt = realTrack(id);
                    RacingLineOverlay dry = RacingLineOverlay.build(
                            rt.cum, rt.curvature, rt.length, rt.width,
                            1.45f * 0.985f, 11.8f);
                    RacingLineOverlay wet = RacingLineOverlay.build(
                            rt.cum, rt.curvature, rt.length, rt.width,
                            1.45f * 0.80f * 1.03f, 13.6f * 0.80f);
                    int blue = dry.countZone(RacingLineOverlay.ZONE_BLUE);
                    int orange = dry.countZone(
                            RacingLineOverlay.ZONE_ORANGE);
                    int red = dry.countZone(RacingLineOverlay.ZONE_RED);
                    check(blue > orange && orange > 0 && red > 0,
                            "v1.9.18 overlay zones " + id + " b/o/r="
                                    + blue + "/" + orange + "/" + red);
                    check(wet.countZone(RacingLineOverlay.ZONE_RED)
                                    + wet.countZone(
                                            RacingLineOverlay.ZONE_ORANGE)
                            >= red + orange - rt.count() / 10,
                            "v1.9.18 overlay wet braking zones " + id);
                    boolean latOk = true;
                    for (float la : dry.lat) {
                        if (Math.abs(la) + RacingLineOverlay.HALF_WIDTH
                                > rt.width * 0.5f - 0.4f) latOk = false;
                    }
                    check(latOk, "v1.9.18 overlay clear of kerbs " + id);
                }
                check(new GameState().racingLineEnabled,
                        "v1.9.18 racing line default on");
                float[][] lineAspects = {{2208, 1840}, {2400, 1080},
                        {1920, 1080}, {1280, 800}, {2560, 1600}};
                for (float[] asp : lineAspects) {
                    float[] lr = MenuLayout.lineRect(asp[0], asp[1]);
                    float cx = lr[0] + lr[2] / 2, cy = lr[1] + lr[3] / 2;
                    check(MenuLayout.lineHit(cx, cy, asp[0], asp[1])
                            && !MenuLayout.showcaseDrag(cx, cy,
                                    asp[0], asp[1]),
                            "v1.9.18 LINE button hit not drag "
                                    + (int) asp[0] + "x" + (int) asp[1]);
                }
                try {
                    String gl = new String(java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get("app/src/main/java/com/"
                                    + "edrift/mt09gp/gl/GlRenderer.java")), "UTF-8");
                    String ae = new String(java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get("app/src/main/java/com/"
                                    + "edrift/mt09gp/audio/AudioEngine.java")), "UTF-8");
                    check(gl.contains("drawRacingLineOverlay")
                            && gl.contains("RacingLineOverlay.build")
                            && gl.contains("mat > 17.5"),
                            "v1.9.18 overlay wiring in renderer");
                    check(ae.contains("updateFx")
                            && ae.contains("loopBank.fxLoop")
                            && ae.contains("loopBank.crash"),
                            "v1.9.18 fx wiring in AudioEngine");
                } catch (Exception e) {
                    check(false, "v1.9.18 wiring readable: " + e);
                }
            }
            // v1.9.19 squeal volume, blip exclusivity, music loop.
            {
                check(FxAudioModel.BRAKE_GAIN_PEAK == 0.12f
                        && FxAudioModel.SLIDE_GAIN_PEAK == 0.15f
                        && FxAudioModel.SPIN_GAIN_PEAK == 0.20f
                        && FxAudioModel.brakeGain(1f, 150f, 0) <= 0.12f
                        && FxAudioModel.slideGain(1f, 150f, 0) <= 0.15f
                        && FxAudioModel.brakeGain(1f, 150f, 0) > 0.05f
                        && FxAudioModel.slideGain(1f, 150f, 0) > 0.05f,
                        "v1.9.19 squeal peaks cut ~9dB brake="
                                + FxAudioModel.brakeGain(1f, 150f, 0)
                                + " slide="
                                + FxAudioModel.slideGain(1f, 150f, 0));
                try {
                    String ae19 = new String(
                            java.nio.file.Files.readAllBytes(
                                    java.nio.file.Paths.get(
                                            "app/src/main/java/com/edrift/"
                                            + "mt09gp/audio/AudioEngine.java")),
                            "UTF-8");
                    String mp19 = new String(
                            java.nio.file.Files.readAllBytes(
                                    java.nio.file.Paths.get(
                                            "app/src/main/java/com/edrift/"
                                            + "mt09gp/audio/MusicPlayer.java")),
                            "UTF-8");
                    check(ae19.contains("loopBank.ready(exhaust)")
                            && ae19.contains("blipEnv = 0f;")
                            && ae19.contains("decelPopEnv = 0f;"),
                            "v1.9.19 packaged blip/pop exclusive, "
                                    + "no synth overlay");
                    check(mp19.contains("setLooping(true)")
                            && mp19.contains("failed = false;"),
                            "v1.9.19 music loops, crossfade failure "
                                    + "non-fatal");
                } catch (Exception e) {
                    check(false, "v1.9.19 wiring readable: " + e);
                }
            }
            // v1.9.20 semi-auto braking downshift.
            {
                boolean mono = true;
                int prevT = 1;
                for (float v = 0; v <= 67f; v += 0.5f) {
                    int t = com.edrift.mt09gp.game.AutoShift.targetGear(v);
                    if (t < prevT) mono = false;
                    prevT = t;
                }
                check(mono
                        && com.edrift.mt09gp.game.AutoShift.targetGear(13.9f) <= 2
                        && com.edrift.mt09gp.game.AutoShift.targetGear(27.8f) == 3
                        && com.edrift.mt09gp.game.AutoShift.targetGear(55.6f) == 6,
                        "v1.9.20 target gear monotonic, hairpin/100kmh/top");
                check(!com.edrift.mt09gp.game.AutoShift.brakingDownshiftDue(
                                6, 30f, 0f, 10f, false)
                        && !com.edrift.mt09gp.game.AutoShift.brakingDownshiftDue(
                                6, 30f, 0.4f, 0f, false)
                        && com.edrift.mt09gp.game.AutoShift.brakingDownshiftDue(
                                6, 30f, 1f, 10f, false)
                        && !com.edrift.mt09gp.game.AutoShift.brakingDownshiftDue(
                                4, 30f, 1f, 10f, true),
                        "v1.9.20 downshift needs braking+falling, "
                                + "manual override respected");
                // Simulate heavy braking 200 -> 50 km/h (hairpin):
                // sequential downshifts, no over-rev, right gear at end.
                int gear = 6, shifts = 0;
                float v = 55.6f, confirm = 0f, cool = 0f, maxRpm = 0f;
                StringBuilder trace = new StringBuilder();
                for (int i = 0; i < 60 * 6 && v > 13.9f; i++) {
                    float dt = 1f / 60f;
                    v = Math.max(13.9f, v - 12f * dt);
                    if (cool > 0) cool -= dt;
                    maxRpm = Math.max(maxRpm,
                            com.edrift.mt09gp.game.AutoShift.rpmAt(v, gear));
                    if (cool <= 0 && com.edrift.mt09gp.game.AutoShift
                            .brakingDownshiftDue(gear, v, 1f, 12f, false)) {
                        confirm += dt;
                        if (confirm >= com.edrift.mt09gp.game.AutoShift
                                .CONFIRM_S) {
                            gear--; shifts++; confirm = 0f; cool = 0.22f;
                            trace.append(String.format(
                                    " %.0fkmh->g%d", v * 3.6f, gear));
                        }
                    } else confirm = 0f;
                }
                check(shifts >= 4 && gear <= 2 && maxRpm <= 9800f,
                        "v1.9.20 braking 200->50kmh sequential downshifts"
                                + trace + " endGear=" + gear
                                + " maxRpm=" + (int) maxRpm);
            }

            // v1.9.23 all eight improvements.
            {
                // 1 ghost/TT + sectors + PB encode round-trip
                com.edrift.mt09gp.game.GhostLap gl =
                        new com.edrift.mt09gp.game.GhostLap();
                for (int i = 0; i <= 600; i++)
                    gl.record(0.1f, i * 0.1f, i * 0.5f, 1f, -i * 0.2f,
                            0.1f, 0.3f, 40f, 4);
                gl.lapTime = 60f;
                gl.sectors[0] = 20f; gl.sectors[1] = 40f; gl.sectors[2] = 60f;
                float[] pose = new float[8];
                check(gl.poseAt(30f, pose) && Math.abs(pose[1] - 150f) < 1f,
                        "v1.9.23 ghost pose interpolation");
                com.edrift.mt09gp.game.GhostLap gl2 =
                        com.edrift.mt09gp.game.GhostLap.decode(gl.encode());
                check(gl2.samples.size() == gl.samples.size()
                        && Math.abs(gl2.lapTime - 60f) < 0.01f
                        && Math.abs(gl2.sectors[1] - 40f) < 0.01f,
                        "v1.9.23 PB ghost encode/decode round-trip");
                GameState tt = racing();
                tt.mode = GameState.MODE_TIME_TRIAL;
                tt.startRace(circleTrack());
                tt.phase = GameState.Phase.RACE;
                float rivalBefore = tt.rivals[0].progress;
                for (int i = 0; i < 120; i++) tt.update(1f / 60f);
                check(tt.position == 1
                        && tt.rivals[0].progress == rivalBefore,
                        "v1.9.23 time trial: no rivals, P1");
                // 2 championship points/standings/trophy
                com.edrift.mt09gp.game.Championship ch =
                        new com.edrift.mt09gp.game.Championship();
                ch.start();
                for (int rd = 0; rd < 8; rd++)
                    ch.recordResult(1, new int[]{0, 1, 2, 3, 4});
                check(ch.complete && ch.points[0] == 200
                        && ch.playerStanding() == 1
                        && ch.trophyLine().contains("CHAMPION"),
                        "v1.9.23 championship 8 rounds, points, trophy");
                check(com.edrift.mt09gp.game.Championship.decode(
                        ch.encode()).points[0] == 200,
                        "v1.9.23 championship persistence round-trip");
                // 3 setup presets/factors/persistence
                com.edrift.mt09gp.game.BikeSetup su =
                        new com.edrift.mt09gp.game.BikeSetup();
                su.applyPreset(1);
                float softGrip = su.gripFactor(), softWear = su.wearRate();
                su.applyPreset(2);
                check(softGrip > 1f && softWear > su.wearRate()
                        && su.gearTopScale() > 1f && su.driveFactor() < 1f,
                        "v1.9.23 setup grip/wear/gearing trade-offs");
                check(com.edrift.mt09gp.game.BikeSetup.decode(
                        su.encode()).gearing == su.gearing,
                        "v1.9.23 setup persistence round-trip");
                // 5 dynamic weather/wear/pit (fuel removed v1.9.30)
                com.edrift.mt09gp.game.RaceConditions rc =
                        new com.edrift.mt09gp.game.RaceConditions();
                rc.reset(GameState.Weather.SUNNY, false);
                rc.nextWeatherChange = 0.01f;
                GameState.Weather nw = null;
                for (int i = 0; i < 600 && nw == null; i++)
                    nw = rc.update(0.1f, GameState.Weather.SUNNY, false,
                            50f, 1f, 0.2f, 1.55f);
                check(nw != null && nw != GameState.Weather.SUNNY
                        && rc.tyreWear > 0,
                        "v1.9.30 dynamic weather + tyre wear, no fuel");
                rc.pitArmed = true;
                check(rc.tryPit(0.02f, 10f) && rc.pitTimer > 0,
                        "v1.9.23 pit triggers slow on start straight");
                for (int i = 0; i < 80; i++)
                    rc.update(0.1f, GameState.Weather.SUNNY, true,
                            0f, 0f, 0f, 1f);
                check(rc.tyreWear == 0 && rc.pitStops == 1
                        && !rc.needsPit(),
                        "v1.9.30 pit stop resets tyre wear only");
                // 6 replay playback through GameState
                GameState rp = racing();
                rp.lastLapRecording = gl;
                check(rp.startReplay()
                        && rp.phase == GameState.Phase.REPLAY,
                        "v1.9.23 replay starts from last lap");
                for (int i = 0; i < 600; i++) rp.update(1f / 60f);
                check(rp.replayTime > 9f && rp.px > 40f,
                        "v1.9.23 replay advances bike along recording");
                // 4/8 settings + perf fields exist with sane defaults
                GameState st = new GameState();
                check(st.hapticsEnabled && st.gyroSensitivity == 1f
                        && st.gyroDeadzone > 0 && !st.perfHudEnabled,
                        "v1.9.23 haptics/gyro/perf defaults");
                // 7 new circuits: length, corners, clearance, crowd
                String[] newIds = {"bathurst", "sepang", "jerez", "assen"};
                float[] newPit = {1f, -1f, 1f, 1f};
                for (int idx = 0; idx < newIds.length; idx++) {
                    TrackData rt = realTrack(newIds[idx]);
                    rt.theme = TrackData.THEMES[idx + 4];
                    rt.pitSide = newPit[idx];
                    float published = TrackData.PUBLISHED_LENGTH_M[idx + 4];
                    check(Math.abs(rt.length - published) / published < 0.01f,
                            newIds[idx] + " length within 1% published: "
                                    + Math.round(rt.length));
                    String text = new String(java.nio.file.Files
                            .readAllBytes(java.nio.file.Paths.get(
                            "app/src/main/assets/tracks/" + newIds[idx]
                                    + ".json")), "UTF-8");
                    check(text.contains("\"corners\"")
                            && text.contains("TORQOIL"),
                            newIds[idx] + " corner names + fictional signage");
                    int cStart = text.indexOf("\"corners\"");
                    int cEnd = text.indexOf("\"scenery\"", cStart);
                    java.util.regex.Matcher cm = java.util.regex.Pattern
                            .compile("\"at_fraction\"\\s*:\\s*([0-9.]+)")
                            .matcher(text.substring(cStart, cEnd));
                    java.util.List<Float> fracs =
                            new java.util.ArrayList<Float>();
                    while (cm.find()) fracs.add(Float.parseFloat(cm.group(1)));
                    rt.cornerFrac = new float[fracs.size()];
                    rt.cornerNames = new String[fracs.size()];
                    for (int i = 0; i < fracs.size(); i++) {
                        rt.cornerFrac[i] = fracs.get(i);
                        rt.cornerNames[i] = "Corner" + i;
                    }
                    float req = SceneryPlacement.requiredDistance(rt);
                    float minSlack = Float.MAX_VALUE;
                    for (SceneryPlacement.Item it : SceneryPlacement.all(rt))
                        minSlack = Math.min(minSlack,
                                SceneryPlacement.footprintMinDistance(rt,
                                        it.cx, it.cz, it.tx, it.tz,
                                        it.halfLen, it.halfDepth) - req);
                    boolean crowdOut = true;
                    for (SceneryPlacement.Item it
                            : SceneryPlacement.crowdSurfaces(rt))
                        crowdOut &= !SceneryPlacement.insideTrackLoop(
                                rt, it.cx, it.cz);
                    check(minSlack > 0 && crowdOut
                            && SceneryPlacement.grandstands(rt).size() == 6,
                            newIds[idx] + " structures/crowds behind fence"
                                    + " outside perimeter, slack="
                                    + String.format("%.2f", minSlack));
                    java.util.Random rng = new java.util.Random(1234);
                    float treeSlack = Float.MAX_VALUE;
                    for (TreePlacement.Tree tr : TreePlacement.trees(rt, rng))
                        treeSlack = Math.min(treeSlack,
                                TreePlacement.distanceToTrack(rt, tr.x, tr.z)
                                        - TreePlacement.requiredDistance(
                                                rt, tr.canopyR));
                    check(treeSlack > 0,
                            newIds[idx] + " no trees on track");
                    // racing line overlay zones build for new circuit
                    com.edrift.mt09gp.game.RacingLineOverlay ov =
                            com.edrift.mt09gp.game.RacingLineOverlay.build(
                                    rt.cum, rt.curvature, rt.length,
                                    rt.width, 1.4f, 12f);
                    check(ov.zone.length == rt.count(),
                            newIds[idx] + " racing line overlay builds");
                }
                check(TrackData.IDS.length == 8,
                        "v1.9.23 eight circuits selectable");
            }

            // v1.9.24 progression/challenges/events/sprint/assists.
            {
                com.edrift.mt09gp.game.Progression pr =
                        new com.edrift.mt09gp.game.Progression();
                pr.rollDate("2027-1", "2027-W1");
                String[] daily = com.edrift.mt09gp.game.Progression
                        .dailyChallenges(pr.dayKey);
                check(daily.length == 3, "v1.9.24 three daily challenges");
                boolean easy = true;
                for (String d : daily)
                    if (d.toLowerCase().contains("win")
                            || d.toLowerCase().contains("podium")) easy = false;
                check(easy, "v1.9.24 daily challenges need no win/podium");
                // One casual session: finish a race + 2 laps + 5km.
                pr.recordLap(2.5f); pr.recordLap(2.5f);
                int award = pr.recordFinish(6, false, false);
                check(award >= 100 && pr.xp >= 100
                        && pr.dailyProgress(0, pr.dayKey) >= 0,
                        "v1.9.24 XP for finishing last, challenges claim");
                pr.xp = 300;
                check(pr.level() == 2 && pr.outfitUnlocked(8)
                        && !pr.outfitUnlocked(9) && pr.setupRange() == 3,
                        "v1.9.24 Lv2 unlocks Dark Side suit + pro setup");
                pr.xp = 3000;
                check(pr.level() == 5 && pr.outfitUnlocked(9)
                        && pr.passTier() >= 9,
                        "v1.9.24 Lv5 GP licence, gold suit, pass tier");
                check(com.edrift.mt09gp.game.Progression.decode(
                        pr.encode()).xp == 3000,
                        "v1.9.24 progression persistence round-trip");
                pr.rollDate("2027-2", "2027-W1");
                check(pr.racesToday == 0 && pr.dailyClaimedMask == 0,
                        "v1.9.24 daily counters reset next day");
                int[] ev = com.edrift.mt09gp.game.Progression
                        .eventConfig(1);
                check(ev[0] == 7 && ev[2] == 2,
                        "v1.9.24 Wet Cup = Assen rain");
                GameState sp = racing();
                sp.mode = GameState.MODE_SPRINT;
                sp.startRace(circleTrack());
                check(sp.lapsTotal == 1, "v1.9.24 sprint is 1 lap");
                GameState as = new GameState();
                check(as.progression.assistTier == 2
                        && as.progression.assistGrip() > 1f,
                        "v1.9.24 onboarding full assists by default");
                check(com.edrift.mt09gp.bike.BikeFactory.riderCount() == 10,
                        "v1.9.24 ten rider outfits incl unlockables");
            }

            // v1.9.25 personalities, rewind, corner feedback.
            {
                check(com.edrift.mt09gp.game.RivalPersonality.ALL.length == 5
                        && com.edrift.mt09gp.game.RivalPersonality.of(0)
                                .defendMul > 1.4f
                        && com.edrift.mt09gp.game.RivalPersonality.of(2)
                                .wetMul > 1.04f
                        && com.edrift.mt09gp.game.RivalPersonality.of(3)
                                .slipMul > 1.5f,
                        "v1.9.25 rival personalities distinct");
                float pack = com.edrift.mt09gp.game.RivalPersonality
                        .packFactor(-100f, true,
                                com.edrift.mt09gp.game.RivalPersonality.of(3));
                check(pack > 1.005f && pack < 1.08f,
                        "v1.9.25 pack/last-lap factor capped " + pack);
                GameState rw = racing();
                rw.throttle = 1f;
                for (int i = 0; i < 60 * 8; i++) rw.update(1f / 60f);
                float progBefore = rw.progress;
                check(rw.rewind() && rw.progress < progBefore
                        && rw.rewindUses == 2,
                        "v1.9.25 rewind goes back ~5s, uses decrement");
                check("S".equals(com.edrift.mt09gp.game.CornerFeedback
                                .gradeFor(0.99f, 0.5f))
                        && "D".equals(com.edrift.mt09gp.game.CornerFeedback
                                .gradeFor(0.6f, 4f))
                        && com.edrift.mt09gp.game.CornerFeedback
                                .adviceFor(0.9f, 1f, 30f)
                                .contains("later"),
                        "v1.9.25 corner grades + braking advice");
                GameState gl = racing();
                gl.generousLimits = true;
                float strict = com.edrift.mt09gp.game.WallCollision
                        .wallLateral(gl.track.width);
                check(gl.generousLimits && gl.wallLimit() == strict
                        && !gl.offTrackPhysics(
                                gl.track.width * 0.5f + 3f, gl.track.width),
                        "v1.9.25 generous track limits");
            }

            // v1.9.26: career, instrumental assets, fuzz reliability.
            {
                com.edrift.mt09gp.game.Progression cp =
                        new com.edrift.mt09gp.game.Progression();
                check(cp.careerTitle().contains("Chapter 1")
                        && cp.careerText().contains("Falcon-9"),
                        "v1.9.26 career narrative chapters");
                boolean inst = true;
                for (int i = 0; i < 4; i++)
                    inst &= new java.io.File("app/src/main/assets/music/track"
                            + i + "_inst.ogg").length() > 100000;
                check(inst, "v1.9.26 instrumental soundtrack packaged");
                // Fuzz: random inputs, all gens/weather, finite state.
                java.util.Random frng = new java.util.Random(42);
                boolean finite = true;
                for (int trial = 0; trial < 12; trial++) {
                    GameState fg = racing();
                    fg.gen = 1 + frng.nextInt(4);
                    fg.weather = GameState.Weather.values()[frng.nextInt(3)];
                    fg.weatherLocked = true;
                    fg.startRace(fg.track); fg.phase = GameState.Phase.RACE;
                    for (int i = 0; i < 60 * 20; i++) {
                        fg.throttle = frng.nextFloat();
                        fg.brake = frng.nextFloat() * 0.8f;
                        fg.dragLean = frng.nextFloat() * 2f - 1f;
                        if (frng.nextInt(600) == 0) fg.shift(frng.nextBoolean());
                        if (frng.nextInt(900) == 0) fg.rewind();
                        fg.update(1f / 60f);
                        if (!Float.isFinite(fg.px + fg.py + fg.pz
                                + fg.speed + fg.progress + fg.rpm))
                            finite = false;
                    }
                }
                check(finite, "v1.9.26 fuzz random inputs finite state");
                check(com.edrift.mt09gp.bike.BikeFactory.buildBike(1, 0, true)
                                .indices.length
                        != com.edrift.mt09gp.bike.BikeFactory.buildBike(3, 0, true)
                                .indices.length,
                        "v1.9.26 gen-separate sculpt meshes differ");
            }

            // --- v1.9.27 responsive menu (Fold inner overlap report) ---
            {
                float[][] menuAspects = {{2208, 1840}, {2400, 1080},
                        {1920, 1080}, {2560, 1600}, {1600, 1200},
                        {1080, 2400}, {800, 1280}, {1280, 800}};
                String[] longLabels = {"Phillip Island", "Laguna Seca",
                        "EXHAUST: YOSHIMURA", "START RACE - 3 LAPS vs 5 RIVALS",
                        "WEATHER: RANDOM (CLOUDY)", "SETUP GEN3: CUSTOM",
                        "CHAMPIONSHIP", "MUSIC: VOCAL", "PERF HUD: OFF"};
                for (float[] a : menuAspects) {
                    float w = a[0], h = a[1];
                    MenuLayout.Layout L = MenuLayout.compute(w, h);
                    for (int tab = 0; tab < 3; tab++) {
                        java.util.List<float[]> rects = L.visibleRects(tab);
                        boolean inBounds = true, noOverlap = true;
                        for (float[] mr : rects) {
                            if (mr[0] < 0 || mr[1] < 0 || mr[0] + mr[2] > w + 1
                                    || mr[1] + mr[3] > h + 1
                                    || mr[2] <= 0 || mr[3] <= 0)
                                inBounds = false;
                        }
                        for (int i = 0; i < rects.size(); i++)
                            for (int j = i + 1; j < rects.size(); j++) {
                                float[] A = rects.get(i), B = rects.get(j);
                                float ox = Math.min(A[0] + A[2], B[0] + B[2])
                                        - Math.max(A[0], B[0]);
                                float oy = Math.min(A[1] + A[3], B[1] + B[3])
                                        - Math.max(A[1], B[1]);
                                if (ox > 1f && oy > 1f) noOverlap = false;
                            }
                        check(inBounds, "v1.9.27 menu tab" + tab
                                + " in bounds " + (int) w + "x" + (int) h);
                        check(noOverlap, "v1.9.27 menu tab" + tab
                                + " no overlap " + (int) w + "x" + (int) h);
                    }
                    // Tabs show separate content; start/mode always present.
                    check(L.visibleRects(0).contains(L.exhaust)
                            && !L.visibleRects(1).contains(L.exhaust)
                            && L.visibleRects(1).contains(L.circuits[0])
                            && !L.visibleRects(0).contains(L.circuits[0])
                            && L.visibleRects(2).contains(L.music)
                            && L.visibleRects(0).contains(L.start)
                            && L.visibleRects(2).contains(L.start),
                            "v1.9.27 tabs separate, start always "
                                    + (int) w + "x" + (int) h);
                    // Longest labels fit their rects at fitted size.
                    float[][] labelRects = {L.circuits[0], L.circuits[3],
                            L.exhaust, L.start, L.weather, L.setup,
                            L.championship, L.music, L.perf};
                    boolean fits = true;
                    for (int i = 0; i < longLabels.length; i++) {
                        float size = MenuLayout.fitSize(longLabels[i],
                                3.4f * L.mu, labelRects[i][2]);
                        if (MenuLayout.estTextWidth(longLabels[i], size)
                                > labelRects[i][2] * 0.93f) fits = false;
                        if (size < 1.4f * L.mu) fits = false; // still readable
                    }
                    check(fits, "v1.9.27 labels fit+readable "
                            + (int) w + "x" + (int) h);
                    // Overlay/dialog rects in bounds, rows inside panel.
                    float[] o = MenuLayout.overlayRect(w, h);
                    float[] d = MenuLayout.dialogRect(w, h);
                    boolean ov = o[0] >= 0 && o[0] + o[2] <= w
                            && d[0] >= 0 && d[0] + d[2] <= w;
                    for (int i = 0; i < 5; i++) {
                        float[] row = MenuLayout.overlayRow(w, h, i, 5);
                        ov &= row[0] >= o[0] && row[0] + row[2] <= o[0] + o[2]
                                && row[1] + row[3] <= o[1] + o[3];
                    }
                    float[] close = MenuLayout.overlayClose(w, h);
                    ov &= close[1] + close[3] <= o[1] + o[3] + 1;
                    check(ov, "v1.9.27 overlay/dialog bounds "
                            + (int) w + "x" + (int) h);
                    // Showcase drag never swallows a visible button.
                    boolean dragOk = true;
                    for (int tab = 0; tab < 3; tab++)
                        for (float[] mr : L.visibleRects(tab))
                            if (MenuLayout.showcaseDrag(mr[0] + mr[2] / 2,
                                    mr[1] + mr[3] / 2, w, h)) dragOk = false;
                    check(dragOk, "v1.9.27 buttons win over drag "
                            + (int) w + "x" + (int) h);
                }
                // Fold inner: font unit must shrink vs height-only unit.
                check(MenuLayout.unit(2208, 1840) < 1840f / 100f * 0.85f,
                        "v1.9.27 Fold unit aspect-aware");
                try {
                    String hud = new String(java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get("app/src/main/java/com/"
                                    + "edrift/mt09gp/ui/HudView.java")), "UTF-8");
                    check(hud.contains("MenuLayout.compute(w, h)")
                            && hud.contains("drawGarageTab")
                            && hud.contains("drawRaceTab")
                            && hud.contains("drawSettingsTab"),
                            "v1.9.27 shipped menu uses responsive layout");
                    check(!hud.contains("DBG lat")
                            && !hud.contains("FUEL %")
                            && !hud.contains("live sector delta bar"),
                            "v1.9.30 HUD no DBG/fuel/delta bar");
                } catch (Exception e) {
                    check(false, "v1.9.27 wiring readable: " + e);
                }
            }

            // v1.9.28 Y-AMT full auto + SP visuals.
            {
                com.edrift.mt09gp.game.AutoShift as = null;
                check(com.edrift.mt09gp.game.AutoShift.isYamt(4, 2)
                        && !com.edrift.mt09gp.game.AutoShift.isYamt(4, 1)
                        && !com.edrift.mt09gp.game.AutoShift.isYamt(3, 2),
                        "v1.9.28 Y-AMT only Gen4 variant 2");
                check(com.edrift.mt09gp.game.AutoShift.yamtUpshiftDue(
                                2, 10300f, 0.9f, false)
                        && !com.edrift.mt09gp.game.AutoShift.yamtUpshiftDue(
                                2, 9000f, 0.9f, false)
                        && com.edrift.mt09gp.game.AutoShift.yamtUpshiftDue(
                                2, 9000f, 0.2f, false)
                        && !com.edrift.mt09gp.game.AutoShift.yamtUpshiftDue(
                                2, 10300f, 0.9f, true)
                        && com.edrift.mt09gp.game.AutoShift.yamtUpshiftDue(
                                2, 11000f, 0.9f, true)
                        && !com.edrift.mt09gp.game.AutoShift.yamtUpshiftDue(
                                6, 11000f, 0.9f, false),
                        "v1.9.28 Y-AMT upshift throttle/override/safety");
                check(com.edrift.mt09gp.game.AutoShift.yamtDownshiftDue(
                                6, 14f, 3600f, false)
                        && !com.edrift.mt09gp.game.AutoShift.yamtDownshiftDue(
                                3, 27.8f, 7200f, false)
                        && !com.edrift.mt09gp.game.AutoShift.yamtDownshiftDue(
                                6, 14f, 3600f, true)
                        && com.edrift.mt09gp.game.AutoShift.yamtDownshiftDue(
                                6, 14f, 2900f, true)
                        && com.edrift.mt09gp.game.AutoShift.yamtDownshiftDue(
                                3, 0f, 1400f, false)
                        && !com.edrift.mt09gp.game.AutoShift.yamtDownshiftDue(
                                1, 0f, 1400f, false),
                        "v1.9.28 Y-AMT downshift no-brake/override/stop");
                // Simulate full-auto accel then coast-down: gears move
                // both ways with no manual input, no over-rev.
                int gear = 1; float v = 0f, maxRpm = 0f; int ups = 0, downs = 0;
                float cool = 0f, confirm = 0f;
                for (int i = 0; i < 60 * 40; i++) {
                    float dt = 1f / 60f;
                    boolean accel = i < 60 * 14;
                    v += (accel ? 7f : -6f) * dt;
                    v = Math.max(0f, Math.min(62f, v));
                    float rpm = com.edrift.mt09gp.game.AutoShift.rpmAt(v, gear);
                    maxRpm = Math.max(maxRpm, rpm);
                    if (cool > 0) cool -= dt;
                    if (cool <= 0 && accel
                            && com.edrift.mt09gp.game.AutoShift
                                    .yamtUpshiftDue(gear, rpm, 0.9f, false)) {
                        confirm += dt;
                        if (confirm >= 0.12f) { gear++; ups++; cool = 0.22f; confirm = 0f; }
                    } else if (cool <= 0 && !accel
                            && com.edrift.mt09gp.game.AutoShift
                                    .yamtDownshiftDue(gear, v, rpm, false)) {
                        confirm += dt;
                        if (confirm >= com.edrift.mt09gp.game.AutoShift.CONFIRM_S) {
                            gear--; downs++; cool = 0.22f; confirm = 0f;
                        }
                    } else confirm = 0f;
                }
                check(ups >= 4 && downs >= 4 && gear == 1 && maxRpm <= 11200f,
                        "v1.9.28 Y-AMT sim accel/coast ups=" + ups
                                + " downs=" + downs + " endGear=" + gear
                                + " maxRpm=" + (int) maxRpm);
                com.edrift.mt09gp.game.ClusterState ycs =
                        com.edrift.mt09gp.game.ClusterState.compute(
                                7000f, 30f, 3, false, 0f, 0.5f, 0f,
                                10f, 2f, 100f, 5f, 0, 4, 2);
                check(ycs.yamt, "v1.9.28 cluster Y-AMT indicator state");
                // SP visuals: gold present SP, absent/different Standard;
                // SP part IDs gen-specific, never on Standard/other gen.
                for (int gen = 3; gen <= 4; gen++) {
                    MeshData std = BikeFactory.buildBikeLod(gen, 3, 1, 0);
                    MeshData sp = BikeFactory.buildBikeLod(gen, 3, 1, 1);
                    check(hasColour(sp, BikeFactory.SP_GOLD)
                            && hasColour(sp, BikeFactory.SP_BLUE)
                            && sp.vertexCount() > std.vertexCount(),
                            "v1.9.28 Gen" + gen + " SP gold/blue/decals verts "
                                    + std.vertexCount() + "->" + sp.vertexCount());
                    java.util.Set<String> spParts = new java.util.HashSet<String>(
                            java.util.Arrays.asList(sp.partIds));
                    java.util.Set<String> stdParts = new java.util.HashSet<String>(
                            java.util.Arrays.asList(std.partIds));
                    boolean spLeak = false;
                    for (String id : spParts)
                        if (id.contains(":sp-")
                                && !id.startsWith("gen" + gen + ":sp-")) spLeak = true;
                    for (String id : stdParts)
                        if (id.contains(":sp-")) spLeak = true;
                    check(!spLeak && spParts.contains("gen" + gen + ":sp-decals"),
                            "v1.9.28 Gen" + gen + " SP parts no leak");
                    MeshData ov = BikeFactory.spOverlayMesh(gen, 1);
                    check(ov.triangleCount() > 100
                            && hasColour(ov, BikeFactory.SP_GOLD),
                            "v1.9.28 Gen" + gen + " SP overlay tris="
                                    + ov.triangleCount());
                }
                check(BikeFactory.spOverlayMesh(4, 2).triangleCount() == 0
                        && BikeFactory.spOverlayMesh(2, 1).triangleCount() == 0,
                        "v1.9.28 no SP overlay Y-AMT/Gen2");
                try {
                    String gl = new String(java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get("app/src/main/java/com/"
                                    + "edrift/mt09gp/gl/GlRenderer.java")), "UTF-8");
                    String hud = new String(java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get("app/src/main/java/com/"
                                    + "edrift/mt09gp/ui/HudView.java")), "UTF-8");
                    check(gl.contains("spOverlayMesh")
                            && gl.contains("dynVariant")
                            && hud.contains("FULL AUTO SHIFT")
                            && hud.contains("SP DECALS"),
                            "v1.9.28 shipped SP overlay + menu captions");
                } catch (Exception e) {
                    check(false, "v1.9.28 wiring readable: " + e);
                }
            }

            // v1.9.28 crowd texture on ground (Justin screenshot):
            // world atlas row flip mapped grass->crowd tile.
            {
                try {
                    String gl = new String(java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get("app/src/main/java/com/"
                                    + "edrift/mt09gp/gl/GlRenderer.java")), "UTF-8");
                    int wt = gl.indexOf("vec4 worldTile");
                    int wp = gl.indexOf("vec4 worldPbrTile");
                    String tileFn = gl.substring(wt, wp + 400);
                    check(!tileFn.contains("1.0 - uv.y"),
                            "v1.9.28 world atlas no v-flip (grass != crowd)");
                    check(gl.contains("worldTile(uVenue, 0.0")
                            && gl.contains("worldTile(0.0, 3.0")
                            && gl.contains("worldTile(2.0, 1.0")
                            && gl.contains("worldTile(0.0, 1.0"),
                            "v1.9.28 tile map grass row0 crowd row3 "
                                    + "gravel/asphalt row1");
                    // Material 12 (crowd) used only for pavilion tier
                    // risers + crowd dots: exactly two call sites.
                    int crowdMats = 0, idx12 = 0;
                    while ((idx12 = gl.indexOf(", 12f)", idx12)) >= 0) {
                        crowdMats++; idx12 += 6;
                    }
                    check(crowdMats == 2,
                            "v1.9.28 crowd material only pavilion tiers/dots"
                                    + " sites=" + crowdMats);
                } catch (Exception e) {
                    check(false, "v1.9.28 crowd wiring readable: " + e);
                }
            }

        // --- v1.9.29 weather FX caps + extra scenery clearance ---
        {
            check(WeatherFxModel.dropletCount(0f) == 10
                            && WeatherFxModel.dropletCount(55f)
                                    == WeatherFxModel.MAX_DROPLETS
                            && WeatherFxModel.dropletCount(200f)
                                    == WeatherFxModel.MAX_DROPLETS,
                    "v1.9.29 rain droplets sparse + capped");
            check(WeatherFxModel.dropletAlpha(0f) < 0.2f
                            && WeatherFxModel.dropletAlpha(200f)
                                    <= WeatherFxModel.MAX_DROP_ALPHA,
                    "v1.9.29 droplet alpha subtle capped");
            check(WeatherFxModel.glareStrength(0f, -1f, 0f, -1f)
                            == WeatherFxModel.MAX_GLARE
                            && WeatherFxModel.glareStrength(0f, -1f, 0f, 1f) == 0f
                            && WeatherFxModel.glareStrength(0f, -1f, 1f, 0f) == 0f,
                    "v1.9.29 glare only facing sun, capped no whiteout");
            check(WeatherFxModel.glareScreenX(0f, -1f, 1f, 0f) > 0.5f
                            && WeatherFxModel.glareScreenX(0f, -1f, -1f, 0f) < 0.5f
                            && Math.abs(WeatherFxModel.glareScreenX(
                                    0f, -1f, 0f, -1f) - 0.5f) < 0.01f,
                    "v1.9.29 glare screen position follows sun side");
            try {
                for (String id : TrackData.IDS) {
                    TrackData rt = realTrack(id);
                    java.util.List<SceneryPlacement.Item> extra =
                            SceneryPlacement.extraScenery(rt);
                    float req = SceneryPlacement.requiredDistance(rt);
                    float slack = Float.MAX_VALUE;
                    boolean outside = true;
                    int[] kinds = new int[19];
                    for (SceneryPlacement.Item it : extra) {
                        kinds[it.kind]++;
                        slack = Math.min(slack,
                                SceneryPlacement.footprintMinDistance(rt,
                                        it.cx, it.cz, it.tx, it.tz,
                                        it.halfLen, it.halfDepth) - req);
                        outside &= !SceneryPlacement.insideTrackLoop(
                                rt, it.cx, it.cz);
                    }
                    check(extra.size() == 62 && slack > 0f && outside
                                    && kinds[SceneryPlacement.TENT] == 12
                                    && kinds[SceneryPlacement.FLAG_POLE] == 20
                                    && kinds[SceneryPlacement.PARKED_VEHICLE] == 14
                                    && kinds[SceneryPlacement.CAMPER] == 8
                                    && kinds[SceneryPlacement.PICNIC_SHELTER] == 8,
                            id + " v1.9.29 extra scenery 62 behind fence "
                                    + "outside loop slack="
                                    + String.format("%.2f", slack));
                }
                String hud = new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get("app/src/main/java/com/"
                                + "edrift/mt09gp/ui/HudView.java")), "UTF-8");
                check(hud.contains("drawWeatherFx(c, t); drawHud(c)")
                                && hud.contains("WEATHER FX (RAIN/GLARE)"),
                        "v1.9.29 weather fx under HUD + settings toggle");
            } catch (Exception e) {
                check(false, "v1.9.29 tests readable: " + e);
            }
        }

        // v1.9.31 intro montage: splash -> video -> menu.
        {
            check(com.edrift.mt09gp.game.IntroModel.afterSplash(true)
                            == GameState.Phase.INTRO
                    && com.edrift.mt09gp.game.IntroModel.afterSplash(false)
                            == GameState.Phase.MENU,
                    "v1.9.31 splash to intro/menu by setting");
            float[][] screens = {{2208, 1840}, {2400, 1080},
                    {1080, 2400}, {1920, 1080}};
            boolean fit = true;
            for (float[] sc : screens) {
                float[] ir = com.edrift.mt09gp.game.IntroModel
                        .fitRect(sc[0], sc[1]);
                fit &= ir[0] >= -0.01f && ir[1] >= -0.01f
                        && ir[0] + ir[2] <= sc[0] + 0.01f
                        && ir[1] + ir[3] <= sc[1] + 0.01f
                        && Math.abs(ir[2] / ir[3] - 540f / 960f) < 0.001f
                        && (Math.abs(ir[2] - sc[0]) < 0.01f
                                || Math.abs(ir[3] - sc[1]) < 0.01f);
            }
            check(fit, "v1.9.31 intro letterbox fit no stretch");
            try {
                String main = new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get("app/src/main/java/com/"
                                + "edrift/mt09gp/MainActivity.java")), "UTF-8");
                String hud = new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get("app/src/main/java/com/"
                                + "edrift/mt09gp/ui/HudView.java")), "UTF-8");
                java.io.File vid = new java.io.File(
                        "app/src/main/res/raw/mt09_evolution.mp4");
                check(main.contains("R.raw.mt09_evolution")
                                && main.contains("TAP TO SKIP")
                                && main.contains("finishIntro()")
                                && hud.contains("INTRO VIDEO: ON")
                                && vid.isFile() && vid.length() > 1000000
                                && vid.length() < 4000000,
                        "v1.9.31 intro video packaged + skip + toggle");
            } catch (Exception e) {
                check(false, "v1.9.31 wiring readable: " + e);
            }
        }

        // v1.9.32 engine louder, wind/road quieter.
        {
            check(AudioMixModel.ENGINE_LOOP_GAIN == 1.65f
                    && AudioMixModel.WIND_GAIN == 0.30f
                    && AudioMixModel.windGain(240f) == 0.30f
                    && AudioMixModel.windGain(0f) == 0f
                    && FxAudioModel.tyreGain(0, 0, 130f) < 0.10f
                    && FxAudioModel.tyreGain(2, 2, 130f) < 0.24f
                    && FxAudioModel.tyreGain(2, 2, 130f)
                            > FxAudioModel.tyreGain(0, 0, 130f),
                    "v1.9.32 mix engine up wind/tyre down");
            try {
                String ae = new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get("app/src/main/java/com/"
                                + "edrift/mt09gp/audio/AudioEngine.java")),
                        "UTF-8");
                check(ae.contains("AudioMixModel.ENGINE_LOOP_GAIN")
                        && ae.contains("AudioMixModel.windGain")
                        && ae.contains("AudioMixModel.SYNTH_ENGINE_MUL"),
                        "v1.9.32 mix wiring in AudioEngine");
            } catch (Exception e) {
                check(false, "v1.9.32 wiring readable: " + e);
            }
        }
        // v1.9.33 turn arrow + Gen2 headlight reference rework.
        {
            // Synthetic lap: straight, right hairpin at 200m,
            // left sweeper at 700m, straight home. 10m samples.
            int n = 120;
            float[] taCum = new float[n], taCurv = new float[n];
            for (int i = 0; i < n; i++) {
                taCum[i] = i * 10f;
                if (i >= 20 && i < 32) taCurv[i] = 0.012f;
                if (i >= 70 && i < 84) taCurv[i] = -0.0035f;
            }
            com.edrift.mt09gp.game.TurnArrowModel.Turn t1 =
                    com.edrift.mt09gp.game.TurnArrowModel.nextTurn(
                            taCum, taCurv, 1200f, 0f);
            check(t1.direction == 1 && t1.chevrons == 3
                            && Math.abs(t1.distanceM - 200f) < 1f,
                    "v1.9.33 turn arrow right hairpin dir=" + t1.direction
                            + " chev=" + t1.chevrons + " dist=" + t1.distanceM);
            com.edrift.mt09gp.game.TurnArrowModel.Turn t2 =
                    com.edrift.mt09gp.game.TurnArrowModel.nextTurn(
                            taCum, taCurv, 1200f, 500f);
            check(t2.direction == -1 && t2.chevrons == 1
                            && Math.abs(t2.distanceM - 200f) < 1f,
                    "v1.9.33 turn arrow left sweeper dir=" + t2.direction
                            + " chev=" + t2.chevrons + " dist=" + t2.distanceM);
            com.edrift.mt09gp.game.TurnArrowModel.Turn t3 =
                    com.edrift.mt09gp.game.TurnArrowModel.nextTurn(
                            taCum, taCurv, 1200f, 250f);
            check(t3.direction == 1 && t3.distanceM < 15f,
                    "v1.9.33 turn arrow in-corner dist=" + t3.distanceM);
            com.edrift.mt09gp.game.TurnArrowModel.Turn t4 =
                    com.edrift.mt09gp.game.TurnArrowModel.nextTurn(
                            cum, new float[n], 1200f, 0f);
            check(t4.direction == 0 && t4.chevrons == 0,
                    "v1.9.33 turn arrow none on straight");
            check(com.edrift.mt09gp.game.TurnArrowModel.chevronsFor(0.003f) == 1
                            && com.edrift.mt09gp.game.TurnArrowModel
                                    .chevronsFor(0.006f) == 2
                            && com.edrift.mt09gp.game.TurnArrowModel
                                    .chevronsFor(0.02f) == 3,
                    "v1.9.33 turn arrow severity chevrons");
            // v1.9.34: arrow appears much earlier — speed-scaled
            // 1000-1600 m lookahead, next turn shown continuously
            // with distance counting down (was 450 m cap).
            check(com.edrift.mt09gp.game.TurnArrowModel
                                    .lookaheadForSpeed(0f) == 1000f
                            && com.edrift.mt09gp.game.TurnArrowModel
                                    .lookaheadForSpeed(50f) == 1400f
                            && com.edrift.mt09gp.game.TurnArrowModel
                                    .lookaheadForSpeed(100f) == 1600f,
                    "v1.9.34 turn arrow lookahead speed-scaled");
            {
                int fn = 300;
                float[] fCum = new float[fn], fCurv = new float[fn];
                for (int i = 0; i < fn; i++) fCum[i] = i * 10f;
                for (int i = 90; i < 102; i++) fCurv[i] = 0.012f;
                com.edrift.mt09gp.game.TurnArrowModel.Turn far =
                        com.edrift.mt09gp.game.TurnArrowModel.nextTurn(
                                fCum, fCurv, 3000f, 0f);
                check(far.direction == 1 && far.chevrons == 3
                                && Math.abs(far.distanceM - 900f) < 1f,
                        "v1.9.34 turn arrow far hairpin at 900m dist="
                                + far.distanceM);
                for (int i = 90; i < 102; i++) fCurv[i] = 0f;
                for (int i = 140; i < 152; i++) fCurv[i] = -0.012f;
                com.edrift.mt09gp.game.TurnArrowModel.Turn farFast =
                        com.edrift.mt09gp.game.TurnArrowModel.nextTurn(
                                fCum, fCurv, 3000f, 0f, 60f);
                check(farFast.direction == -1
                                && Math.abs(farFast.distanceM - 1400f) < 1f,
                        "v1.9.34 turn arrow 1400m at speed dist="
                                + farFast.distanceM);
            }
            // Gen2 eye (v1.9.34): same height across its length,
            // no taper/taller-at-centre, mirrored.
            float[][] eyeR = BikeFactory.gen2EyeOutline(1);
            float[][] eyeL = BikeFactory.gen2EyeOutline(-1);
            float innerH = eyeR[0][1] - eyeR[3][1];
            float outerH = eyeR[1][1] - eyeR[2][1];
            float midTop = (eyeR[0][1] + eyeR[1][1]) / 2f;
            float midBot = (eyeR[3][1] + eyeR[2][1]) / 2f;
            boolean mirror = true;
            for (int i = 0; i < eyeR.length; i++)
                mirror &= Math.abs(eyeR[i][0] + eyeL[i][0]) < 0.0001f
                        && Math.abs(eyeR[i][1] - eyeL[i][1]) < 0.0001f;
            check(Math.abs(innerH - outerH) < 0.0001f
                            && Math.abs(innerH - (midTop - midBot)) < 0.0001f
                            && mirror
                            && GenerationRegistry.entry(2).headlight
                                    .contains("uniform-height")
                            && GenerationRegistry.entry(2).positionLights
                                    .contains("DRL strip")
                            && !BikeFactory.headlightRingPresent(2),
                    "v1.9.34 gen2 uniform-height eyes innerH=" + innerH
                            + " outerH=" + outerH);
            check(GenerationRegistry.entry(3).headlight
                            .contains("eyebrows/brow panel removed")
                            && GenerationRegistry.entry(3).positionLights
                                    .contains("eyebrow pipes removed"),
                    "v1.9.34 gen3 eyebrows removed");
            // v1.9.35: Gen2 eyes tilt in like a gentle V (inner
            // ends lower than outer, uniform height kept);
            // Gen3 side DRLs tilt in like a V (lower ends
            // closer to centre than upper ends), mirrored.
            float innerMidY = (eyeR[0][1] + eyeR[3][1]) / 2f;
            float outerMidY = (eyeR[1][1] + eyeR[2][1]) / 2f;
            float[][] drlR = BikeFactory.gen3DrlPath(1);
            float[][] drlL = BikeFactory.gen3DrlPath(-1);
            boolean drlMirror = true;
            for (int i = 0; i < drlR.length; i++)
                drlMirror &= Math.abs(drlR[i][0] + drlL[i][0]) < 0.0001f
                        && Math.abs(drlR[i][1] - drlL[i][1]) < 0.0001f;
            check(outerMidY - innerMidY > 0.015f
                            && Math.abs(innerH - outerH) < 0.0001f
                            && GenerationRegistry.entry(2).headlight
                                    .contains("gentle V"),
                    "v1.9.35 gen2 eyes gentle V innerMidY=" + innerMidY
                            + " outerMidY=" + outerMidY);
            check(Math.abs(drlR[0][0]) < Math.abs(drlR[1][0])
                            && Math.abs(drlR[1][0]) < Math.abs(drlR[2][0])
                            && drlMirror
                            && GenerationRegistry.entry(3).positionLights
                                    .contains("gentle V"),
                    "v1.9.35 gen3 side DRL gentle V bottomX="
                            + drlR[0][0] + " topX=" + drlR[2][0]);
            // v1.9.36: Gen2 headlight 2/3 the height (160 ->
            // 107mm), width/centre/V-tilt/uniform eye height
            // kept; other generations' heights unchanged.
            check(Math.abs(BikeFactory.headlightHeight(2)
                                    - 0.240f * 4f / 9f) < 0.0001f
                            && Math.abs(BikeFactory.headlightWidth(2)
                                    - 0.430f * 2f / 3f) < 0.0001f
                            && Math.abs(BikeFactory.headlightHeightScale(2)
                                    - 4f / 9f) < 0.0001f
                            && Math.abs(BikeFactory.headlightHeightScale(1)
                                    - 2f / 3f) < 0.0001f
                            && Math.abs(BikeFactory.headlightHeightScale(3)
                                    - 2f / 3f) < 0.0001f
                            && outerMidY - innerMidY > 0.015f
                            && Math.abs(innerH - outerH) < 0.0001f
                            && GenerationRegistry.entry(2).headlight
                                    .contains("287x107mm"),
                    "v1.9.36 gen2 headlight 2/3 height h="
                            + BikeFactory.headlightHeight(2));
            // v1.9.38: Gen2 V a bit stronger again (41mm
            // pre-scale inner drop, was 30mm v1.9.37) and
            // both eyes a further 12mm closer to centre;
            // 107mm height and uniform eye height kept.
            check(Math.abs((outerMidY - innerMidY) - 0.041f) < 0.0001f
                            && Math.abs(eyeR[0][0] - 0.014f) < 0.0001f
                            && Math.abs(eyeR[1][0] - 0.171f) < 0.0001f
                            && Math.abs(innerH - outerH) < 0.0001f
                            && Math.abs(BikeFactory.headlightHeight(2)
                                    - 0.240f * 4f / 9f) < 0.0001f
                            && GenerationRegistry.entry(2).headlight
                                    .contains("eyes moved closer"),
                    "v1.9.38 gen2 stronger V closer eyes drop="
                            + (outerMidY - innerMidY)
                            + " innerX=" + eyeR[0][0]);
            try {
                String hud = new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get("app/src/main/java/com/"
                                + "edrift/mt09gp/ui/HudView.java")),
                        "UTF-8");
                check(hud.contains("drawTurnArrow")
                                && hud.contains("TURN ARROW: ON")
                                && hud.contains("TurnArrowModel.nextTurn"),
                        "v1.9.33 turn arrow HUD wiring");
            } catch (Exception e) {
                check(false, "v1.9.33 wiring readable: " + e);
            }
            // v1.9.39 off-track surface drag: grass -10%/500ms,
            // gravel -20%, other -15%, 60 km/h floor.
            {
                float v180 = 180f / 3.6f;
                java.util.function.BiFunction<Integer, Float, Float> sim =
                        (surf, secs) -> {
                            float v = v180;
                            for (float t = 0; t < secs; t += 0.5f)
                                v = GameState.applyOffTrackDrag(v, v,
                                        0.5f, surf, true);
                            return v * 3.6f;
                        };
                check(Math.abs(sim.apply(FxAudioModel.SURFACE_GRASS, 1f)
                                - 145.8f) < 0.1f
                        && Math.abs(sim.apply(FxAudioModel.SURFACE_GRASS, 2f)
                                - 118.1f) < 0.1f
                        && Math.abs(sim.apply(FxAudioModel.SURFACE_GRAVEL, 1f)
                                - 115.2f) < 0.1f
                        && Math.abs(sim.apply(FxAudioModel.SURFACE_GRAVEL, 2f)
                                - 73.7f) < 0.1f
                        && Math.abs(sim.apply(FxAudioModel.SURFACE_ASPHALT, 1f)
                                - 130.1f) < 0.1f
                        && Math.abs(sim.apply(FxAudioModel.SURFACE_ASPHALT, 2f)
                                - 94.0f) < 0.1f,
                        "v1.9.39 off-track drag 180kmh grass/gravel/other"
                                + " 1s=" + sim.apply(FxAudioModel.SURFACE_GRASS, 1f)
                                + "/" + sim.apply(FxAudioModel.SURFACE_GRAVEL, 1f)
                                + "/" + sim.apply(FxAudioModel.SURFACE_ASPHALT, 1f));
                float floor = GameState.OFF_TRACK_DRAG_FLOOR_MS;
                float v = 65f / 3.6f;
                for (int i = 0; i < 20; i++)
                    v = GameState.applyOffTrackDrag(v, v + 0.1f, 0.5f,
                            FxAudioModel.SURFACE_GRAVEL, true);
                check(v * 3.6f >= 59.9f && v * 3.6f < 61.5f
                        && GameState.applyOffTrackDrag(59f / 3.6f,
                                59f / 3.6f + 1f, 0.5f,
                                FxAudioModel.SURFACE_GRAVEL, true)
                                > 59f / 3.6f
                        && GameState.applyOffTrackDrag(v180, 10f, 0.5f,
                                FxAudioModel.SURFACE_GRASS, true) == 10f
                        && GameState.applyOffTrackDrag(v180, v180, 0.5f,
                                FxAudioModel.SURFACE_GRASS, false) == v180,
                        "v1.9.39 drag 60kmh floor, accel below, brake below");
            }
            // v1.9.39 finish audio: FINISH not in wantEngine,
            // quick engine fade tau.
            try {
                String main = new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get("app/src/main/java/com/"
                                + "edrift/mt09gp/MainActivity.java")),
                        "UTF-8");
                String audio = new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get("app/src/main/java/com/"
                                + "edrift/mt09gp/audio/AudioEngine.java")),
                        "UTF-8");
                int wi = main.indexOf("boolean wantEngine");
                String want = wi >= 0
                        ? main.substring(wi, Math.min(main.length(), wi + 420))
                        : "";
                check(want.contains("Phase.RACE")
                        && !want.contains("Phase.FINISH")
                        && audio.contains("ENGINE_FADE_TAU_S = 0.12f"),
                        "v1.9.39 finish engine fade wiring");
            } catch (Exception e) {
                check(false, "v1.9.39 wiring readable: " + e);
            }
        }
            // v1.9.40 night mode: dry grip = sunny, floodlights
            // behind fence on all 8 circuits, sky/beam wiring.
            check(GameState.weatherHandlingFactor(GameState.Weather.NIGHT)
                            == GameState.weatherHandlingFactor(GameState.Weather.SUNNY)
                    && GameState.weatherEngineFactor(GameState.Weather.NIGHT)
                            == GameState.weatherEngineFactor(GameState.Weather.SUNNY)
                    && GameState.weatherBrakeFactor(GameState.Weather.NIGHT) == 1f
                    && SurfaceGrip.stateFor(GameState.Weather.NIGHT)
                            == SurfaceGrip.State.DRY,
                    "v1.9.40 night dry grip = sunny");
            try {
                String[] ids = {"phillip_island", "mugello", "silverstone",
                        "laguna_seca", "bathurst", "sepang", "jerez", "assen"};
                boolean ok = true; StringBuilder sb = new StringBuilder();
                for (String id : ids) {
                    TrackData rt = realTrack(id);
                    java.util.List<SceneryPlacement.Item> fl =
                            SceneryPlacement.floodlights(rt);
                    sb.append(id).append("=").append(fl.size()).append(" ");
                    if (fl.size() < 24) ok = false;
                    for (SceneryPlacement.Item it : fl)
                        if (!SceneryPlacement.clearOfTrack(rt, it)) ok = false;
                }
                check(ok, "v1.9.40 floodlights all circuits behind fence " + sb);
            } catch (Exception e) {
                check(false, "v1.9.40 floodlights readable: " + e);
            }
            try {
                String gl = new String(java.nio.file.Files.readAllBytes(
                        java.nio.file.Paths.get("app/src/main/java/com/"
                                + "edrift/mt09gp/gl/GlRenderer.java")),
                        "UTF-8");
                check(gl.contains("panoMix") && gl.contains("0.9986,0.9994")
                        && gl.contains("night: moon disc")
                        && gl.contains("buildFloodlights")
                        && gl.contains("beamPoolMesh")
                        && gl.contains("case NIGHT: alpha = 0.34f"),
                        "v1.9.40 sunny sky + beam + night wiring");
            } catch (Exception e) {
                check(false, "v1.9.40 wiring readable: " + e);
            }

            // v1.9.41 track-shape audit: signed area (x east, z south)
            // >0 = clockwise on a north-up map; Bathurst/PI/Laguna CCW,
            // Sepang/Jerez/Assen/Mugello/Silverstone CW (official).
            try {
                String[] ids41 = {"phillip_island", "mugello",
                        "silverstone", "laguna_seca", "bathurst",
                        "sepang", "jerez", "assen"};
                boolean[] cw41 = {false, true, true, false,
                        false, true, true, true};
                boolean ok41 = true; StringBuilder sb41 = new StringBuilder();
                for (int i = 0; i < ids41.length; i++) {
                    TrackData rt = realTrack(ids41[i]);
                    double area = 0; float minX = 1e9f, maxX = -1e9f;
                    float minZ = 1e9f, maxZ = -1e9f;
                    for (int k = 0; k < rt.count(); k++) {
                        int n = (k + 1) % rt.count();
                        area += (double) rt.x[k] * rt.z[n]
                                - (double) rt.x[n] * rt.z[k];
                        minX = Math.min(minX, rt.x[k]);
                        maxX = Math.max(maxX, rt.x[k]);
                        minZ = Math.min(minZ, rt.z[k]);
                        maxZ = Math.max(maxZ, rt.z[k]);
                    }
                    boolean cw = area > 0;
                    sb41.append(ids41[i]).append(cw ? "=CW " : "=CCW ");
                    if (cw != cw41[i]) ok41 = false;
                    // Bathurst is a tall north-south loop; Sepang wide.
                    if (ids41[i].equals("bathurst")
                            && (maxZ - minZ) < 1.4f * (maxX - minX)) ok41 = false;
                    if (ids41[i].equals("sepang")
                            && (maxX - minX) < 1.1f * (maxZ - minZ)) ok41 = false;
                    String text = new String(java.nio.file.Files
                            .readAllBytes(java.nio.file.Paths.get(
                            "app/src/main/assets/tracks/" + ids41[i]
                                    + ".json")), "UTF-8");
                    if (!text.contains("\"direction\": \""
                            + (cw41[i] ? "clockwise" : "counter_clockwise")
                            + "\"")) ok41 = false;
                }
                check(ok41, "v1.9.41 track shapes direction/proportions "
                        + sb41);
            } catch (Exception e) {
                check(false, "v1.9.41 shape audit readable: " + e);
            }
        // --- v1.9.43 smooth track render: dense Catmull-Rom
        // centreline, rounded corners, official shape/length kept ---
        {
            String[] ids = TrackData.IDS;
            for (int idx = 0; idx < ids.length; idx++) {
                TrackData rt = realTrack(ids[idx]);
                double maxAng = 0, maxSeg = 0;
                int n = rt.count();
                for (int i = 0; i < n; i++) {
                    int j = (i + 1) % n;
                    maxSeg = Math.max(maxSeg, Math.hypot(
                            rt.x[j] - rt.x[i], rt.z[j] - rt.z[i]));
                    double ax = rt.x[i] - rt.x[(i - 1 + n) % n];
                    double az = rt.z[i] - rt.z[(i - 1 + n) % n];
                    double bx = rt.x[j] - rt.x[i], bz = rt.z[j] - rt.z[i];
                    maxAng = Math.max(maxAng, Math.abs(Math.toDegrees(
                            Math.atan2(ax * bz - az * bx, ax * bx + az * bz))));
                }
                check(rt.coarseStep == 5 && maxSeg < 3.0 && maxAng < 10.0,
                        ids[idx] + " smooth centreline seg<3m ang<10deg"
                                + " maxSeg=" + String.format("%.2f", maxSeg)
                                + " maxAng=" + String.format("%.1f", maxAng));
                check(Math.abs(rt.length - TrackData.PUBLISHED_LENGTH_M[idx]) < 5f,
                        ids[idx] + " length kept " + Math.round(rt.length)
                                + " vs published "
                                + Math.round(TrackData.PUBLISHED_LENGTH_M[idx]));
            }
        }

        System.out.println(failures == 0 ? "ALL PASS" : failures + " FAILURES");
        if (failures > 0) System.exit(1);
    }


    static int materialCount(MeshData m, int material) {
        int count = 0;
        for (int i = 0; i < m.vertexCount(); i++) {
            float v = m.vertices[i * 12 + 11];
            if (v > material - 0.5f && v < material + 0.5f) count++;
        }
        return count;
    }

    /** Pops in a lift-off train: on the gas, then closed, revs falling. */
    static int decelPops(int gen, float throttle, float rpm, float seconds) {
        DecelPopModel model = new DecelPopModel();
        for (int i = 0; i < 60; i++) model.update(1f / 60f, throttle, rpm, gen);
        int pops = 0;
        int steps = (int) (seconds * 60);
        for (int i = 0; i < steps; i++) {
            float revs = rpm - (rpm - 3600f) * i / steps;
            if (model.update(1f / 60f, 0f, revs, gen) > 0f) pops++;
        }
        return pops;
    }

    static float decelPopIntensity(int gen, boolean abrupt) {
        DecelPopModel model = new DecelPopModel();
        for (int i = 0; i < 60; i++) model.update(1f / 60f, 0.9f, 9500f, gen);
        float total = 0f;
        if (abrupt) {
            for (int i = 0; i < 120; i++)
                total += model.update(1f / 60f, 0f, 9200f - i * 22f, gen);
        } else {
            for (int i = 0; i < 60; i++)
                total += model.update(1f / 60f, 0.9f - i * 0.015f,
                        9500f - i * 30f, gen);
            for (int i = 0; i < 120; i++)
                total += model.update(1f / 60f, 0f, 7700f - i * 22f, gen);
        }
        return total;
    }

    static float[] bounds(float[][] pts) {
        float[] b = {1e9f, -1e9f, 1e9f, -1e9f};
        for (float[] pt : pts) {
            b[0] = Math.min(b[0], pt[0]); b[1] = Math.max(b[1], pt[0]);
            b[2] = Math.min(b[2], pt[1]); b[3] = Math.max(b[3], pt[1]);
        }
        return b;
    }

    static boolean hasColour(MeshData m, int argb) {
        float r = ((argb >> 16) & 255) / 255f;
        float g = ((argb >> 8) & 255) / 255f;
        float b = (argb & 255) / 255f;
        for (int i = 0; i < m.vertexCount(); i++) {
            if (Math.abs(m.vertices[i * 12 + 6] - r) < 0.01f
                    && Math.abs(m.vertices[i * 12 + 7] - g) < 0.01f
                    && Math.abs(m.vertices[i * 12 + 8] - b) < 0.01f) return true;
        }
        return false;
    }

    static float maxY(MeshData m) {
        float my = -1e9f;
        for (int i = 0; i < m.vertexCount(); i++)
            my = Math.max(my, m.vertices[i * 12 + 1]);
        return my;
    }

    static void validate(MeshData m, String label) {
        boolean ok = m.vertexCount() > 0 && m.triangleCount() > 0;
        float minX = 1e9f, maxX = -1e9f, minY = 1e9f, maxY = -1e9f, minZ = 1e9f, maxZ = -1e9f;
        for (int i = 0; i < m.vertexCount() && ok; i++) {
            float x = m.vertices[i * 12], y = m.vertices[i * 12 + 1], z = m.vertices[i * 12 + 2];
            if (Float.isNaN(x) || Float.isNaN(y) || Float.isNaN(z)) ok = false;
            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
        }
        for (int idx : m.indices) if (idx < 0 || idx >= m.vertexCount()) ok = false;
        if (!ok || maxX - minX > 1.6f || maxY > 1.8f || maxZ - minZ > 2.6f)
            check(false, label + " bounds x[" + minX + "," + maxX + "] y[" + minY
                    + "," + maxY + "] z[" + minZ + "," + maxZ + "] tris="
                    + m.triangleCount());
    }
}
