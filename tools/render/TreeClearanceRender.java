import com.edrift.mt09gp.game.TrackData;
import com.edrift.mt09gp.game.TreePlacement;
import com.edrift.mt09gp.game.WallCollision;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * v1.9.6 offline proof: top-down, all four circuits, shipped
 * TreePlacement (seed 1234 + idx*77) — road, wall corridor, every
 * tree canopy / hedgerow / horizon item. Labelled offline: proves
 * placement geometry, not in-game lighting or the GL mesh path.
 * Usage: TreeClearanceRender <out.png>
 */
public class TreeClearanceRender {
    static TrackData realTrack(String id, int theme, float density)
            throws Exception {
        String text = new String(Files.readAllBytes(Paths.get(
                "app/src/main/assets/tracks/" + id + ".json")), "UTF-8");
        TrackData t = new TrackData();
        Matcher wm = Pattern.compile(
                "\"track_width_m\"\\s*:\\s*([0-9.]+)").matcher(text);
        t.width = wm.find() ? Float.parseFloat(wm.group(1)) : 13f;
        String body = text.substring(text.indexOf("\"centreline\""));
        Matcher m = Pattern.compile(
                "\\[\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)\\s*\\]")
                .matcher(body);
        java.util.List<float[]> pts = new java.util.ArrayList<float[]>();
        while (m.find()) pts.add(new float[]{Float.parseFloat(m.group(1)),
                Float.parseFloat(m.group(2)), Float.parseFloat(m.group(3))});
        int n = pts.size();
        t.x = new float[n]; t.z = new float[n]; t.y = new float[n];
        t.cum = new float[n]; t.curvature = new float[n];
        float total = 0;
        for (int i = 0; i < n; i++) {
            t.x[i] = pts.get(i)[0]; t.z[i] = pts.get(i)[1]; t.y[i] = pts.get(i)[2];
            t.cum[i] = total;
            int j = (i + 1) % n;
            total += (float) Math.hypot(t.x[j] - t.x[i], t.z[j] - t.z[i]);
        }
        t.length = total;
        t.theme = theme;
        t.treeDensity = density;
        return t;
    }

    public static void main(String[] args) throws Exception {
        String[] ids = {"phillip_island", "mugello", "silverstone", "laguna_seca"};
        String[] names = {"Phillip Island", "Mugello", "Silverstone", "Laguna Seca"};
        float[] density = {18f / 85f, 1.0f, 12f / 85f, 45f / 85f};
        int pw = 900, ph = 900, head = 110;
        BufferedImage img = new BufferedImage(pw * 2, head + ph * 2,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x14, 0x1C, 0x14));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.drawString("v1.9.6 tree clearance — OFFLINE top-down proof", 28, 46);
        g.setFont(new Font("SansSerif", Font.PLAIN, 23));
        g.setColor(new Color(0xC8, 0xD8, 0xC8));
        g.drawString("Shipped TreePlacement, seed 1234+idx*77. Grey = road, "
                + "pale band = wall corridor, green = tree canopy, "
                + "lime = hedgerow, teal = horizon.", 28, 82);

        for (int idx = 0; idx < 4; idx++) {
            TrackData t = realTrack(ids[idx], idx, density[idx]);
            Random rng = new Random(1234 + idx * 77);
            List<TreePlacement.Horizon> hz = TreePlacement.horizon(t, rng);
            List<TreePlacement.Tree> trees = TreePlacement.trees(t, rng);
            List<TreePlacement.Hedge> hedges = TreePlacement.hedges(t, rng);
            float minSlack = Float.MAX_VALUE;
            for (TreePlacement.Tree tr : trees)
                minSlack = Math.min(minSlack,
                        TreePlacement.distanceToTrack(t, tr.x, tr.z)
                                - TreePlacement.requiredDistance(t, tr.canopyR));
            for (TreePlacement.Hedge hd : hedges)
                minSlack = Math.min(minSlack,
                        TreePlacement.distanceToTrack(t, hd.x, hd.z)
                                - TreePlacement.requiredDistance(t, hd.r));
            for (TreePlacement.Horizon h : hz)
                minSlack = Math.min(minSlack,
                        TreePlacement.distanceToTrack(t, h.x, h.z)
                                - TreePlacement.requiredDistance(t, h.r));

            int ox = (idx % 2) * pw, oy = head + (idx / 2) * ph;
            float minX = 1e9f, maxX = -1e9f, minZ = 1e9f, maxZ = -1e9f;
            for (int i = 0; i < t.count(); i++) {
                minX = Math.min(minX, t.x[i]); maxX = Math.max(maxX, t.x[i]);
                minZ = Math.min(minZ, t.z[i]); maxZ = Math.max(maxZ, t.z[i]);
            }
            for (TreePlacement.Tree tr : trees) {
                minX = Math.min(minX, tr.x); maxX = Math.max(maxX, tr.x);
                minZ = Math.min(minZ, tr.z); maxZ = Math.max(maxZ, tr.z);
            }
            final float pad = 60f;
            final float fMinX = minX, fMinZ = minZ;
            final float scale = Math.min((pw - 40) / (maxX - minX + 2 * pad),
                    (ph - 90) / (maxZ - minZ + 2 * pad));
            final int fox = ox, foy = oy;
            java.util.function.Function<Float, Integer> px =
                    v -> fox + 20 + (int) ((v - fMinX + pad) * scale);
            java.util.function.Function<Float, Integer> pz =
                    v -> foy + 70 + (int) ((v - fMinZ + pad) * scale);

            g.setColor(new Color(0x1E, 0x2A, 0x1E));
            g.fillRect(ox + 8, oy + 8, pw - 16, ph - 16);
            // wall corridor band, then road, as thick centreline strokes
            float wall = WallCollision.wallLateral(t.width);
            drawLoop(g, t, px, pz, wall * 2 * scale, new Color(0x8A, 0x94, 0x7A));
            drawLoop(g, t, px, pz, t.width * scale, new Color(0x3A, 0x3E, 0x44));
            drawLoop(g, t, px, pz, Math.max(1.5f, 0.5f * scale), Color.WHITE);

            for (TreePlacement.Horizon h : hz) {
                int cx = px.apply(h.x), cy = pz.apply(h.z);
                if (cx < ox || cx > ox + pw || cy < oy || cy > oy + ph) continue;
                int r = Math.max(2, (int) (h.r * scale));
                g.setColor(new Color(0x2E, 0x8A, 0x8A, 160));
                g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
            }
            for (TreePlacement.Hedge hd : hedges) {
                int cx = px.apply(hd.x), cy = pz.apply(hd.z);
                int r = Math.max(2, (int) (hd.r * scale));
                g.setColor(new Color(0x9A, 0xC8, 0x3A));
                g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
            }
            for (TreePlacement.Tree tr : trees) {
                int cx = px.apply(tr.x), cy = pz.apply(tr.z);
                int r = Math.max(2, (int) (tr.canopyR * scale));
                g.setColor(new Color(0x3E, 0x9E, 0x4E, 190));
                g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
                g.setColor(new Color(0x1E, 0x5A, 0x2A));
                g.fillOval(cx - 1, cy - 1, 3, 3);
            }
            g.setColor(Color.WHITE);
            g.setFont(new Font("SansSerif", Font.BOLD, 30));
            g.drawString(names[idx], ox + 24, oy + 44);
            g.setFont(new Font("SansSerif", Font.PLAIN, 22));
            g.setColor(new Color(0xC8, 0xD8, 0xC8));
            g.drawString(trees.size() + " trees, " + hedges.size()
                    + " hedges, " + hz.size() + " horizon — min slack "
                    + String.format("%.2f", minSlack) + " m beyond wall+canopy",
                    ox + 24, oy + ph - 22);
        }
        g.dispose();
        ImageIO.write(img, "png", new File(args[0]));
        System.out.println("wrote " + args[0]);
    }

    static void drawLoop(Graphics2D g, TrackData t,
                         java.util.function.Function<Float, Integer> px,
                         java.util.function.Function<Float, Integer> pz,
                         float stroke, Color c) {
        g.setColor(c);
        g.setStroke(new BasicStroke(Math.max(1f, stroke),
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int n = t.count();
        int[] xs = new int[n + 1], ys = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            xs[i] = px.apply(t.x[i % n]);
            ys[i] = pz.apply(t.z[i % n]);
        }
        g.drawPolyline(xs, ys, n + 1);
    }
}
