import com.edrift.mt09gp.game.SceneryPlacement;
import com.edrift.mt09gp.game.TrackData;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * v1.9.21 offline proof: top-down, all four circuits, shipped
 * SceneryPlacement footprints — road, fence corridor, every
 * building/grandstand/sign/support footprint behind the fence.
 * Labelled offline: proves placement geometry, not in-game
 * lighting or the GL mesh path.
 * Usage: SceneryClearanceRender <out.png>
 */
public class SceneryClearanceRender {
    static TrackData realTrack(String id, int theme, float pitSide)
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
        for (int i = 0; i < n; i++) {
            t.x[i] = pts.get(i)[0]; t.z[i] = pts.get(i)[1];
            t.y[i] = pts.get(i)[2];
        }
        float total = 0;
        for (int i = 0; i < n; i++) {
            t.cum[i] = total;
            int j = (i + 1) % n;
            total += (float) Math.hypot(t.x[j] - t.x[i], t.z[j] - t.z[i]);
        }
        t.length = total;
        t.theme = theme;
        t.pitSide = pitSide;
        int cStart = text.indexOf("\"corners\"");
        int cEnd = text.indexOf("\"scenery\"", cStart);
        String corners = text.substring(cStart,
                cEnd > cStart ? cEnd : text.length());
        Matcher cm = Pattern.compile(
                "\"at_fraction\"\\s*:\\s*([0-9.]+)").matcher(corners);
        java.util.List<Float> fracs = new java.util.ArrayList<Float>();
        while (cm.find()) fracs.add(Float.parseFloat(cm.group(1)));
        t.cornerFrac = new float[fracs.size()];
        t.cornerNames = new String[fracs.size()];
        for (int i = 0; i < fracs.size(); i++) {
            t.cornerFrac[i] = fracs.get(i);
            t.cornerNames[i] = "Corner" + i;
        }
        return t;
    }

    public static void main(String[] args) throws Exception {
        String[] ids = {"phillip_island", "mugello", "silverstone", "laguna_seca"};
        String[] names = {"Phillip Island", "Mugello", "Silverstone", "Laguna Seca"};
        float[] pitSides = {1f, 1f, -1f, 1f};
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
        g.drawString("v1.9.21 scenery clearance — OFFLINE top-down proof", 28, 46);
        g.setFont(new Font("SansSerif", Font.PLAIN, 23));
        g.setColor(new Color(0xC8, 0xD8, 0xC8));
        g.drawString("Shipped SceneryPlacement footprints. Grey = road, "
                + "pale band = fence corridor, orange = grandstand pavilion, "
                + "cyan = buildings, yellow = signs/supports.", 28, 82);

        for (int idx = 0; idx < 4; idx++) {
            TrackData t = realTrack(ids[idx], idx, pitSides[idx]);
            List<SceneryPlacement.Item> items = SceneryPlacement.all(t);
            float req = SceneryPlacement.requiredDistance(t);
            float minSlack = Float.MAX_VALUE;
            for (SceneryPlacement.Item it : items)
                minSlack = Math.min(minSlack, it.minDist - req);

            int ox = (idx % 2) * pw, oy = head + (idx / 2) * ph;
            float minX = 1e9f, maxX = -1e9f, minZ = 1e9f, maxZ = -1e9f;
            for (int i = 0; i < t.count(); i++) {
                minX = Math.min(minX, t.x[i]); maxX = Math.max(maxX, t.x[i]);
                minZ = Math.min(minZ, t.z[i]); maxZ = Math.max(maxZ, t.z[i]);
            }
            for (SceneryPlacement.Item it : items) {
                minX = Math.min(minX, it.cx); maxX = Math.max(maxX, it.cx);
                minZ = Math.min(minZ, it.cz); maxZ = Math.max(maxZ, it.cz);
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
            // fence corridor then road
            for (int pass = 0; pass < 2; pass++) {
                float half = pass == 0
                        ? SceneryPlacement.fenceDistance(t) : t.width / 2;
                g.setColor(pass == 0 ? new Color(0x5A, 0x66, 0x5A)
                        : new Color(0x88, 0x88, 0x88));
                g.setStroke(new BasicStroke(Math.max(1f, half * 2 * scale),
                        BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int i = 0; i < t.count(); i++) {
                    int j = (i + 1) % t.count();
                    g.drawLine(px.apply(t.x[i]), pz.apply(t.z[i]),
                            px.apply(t.x[j]), pz.apply(t.z[j]));
                }
            }
            // footprints
            for (SceneryPlacement.Item it : items) {
                Color c = it.kind == SceneryPlacement.GRANDSTAND
                        ? new Color(0xFF, 0x8C, 0x1A)
                        : it.kind <= SceneryPlacement.VILLA
                        ? new Color(0x22, 0xCC, 0xEE)
                        : new Color(0xFF, 0xE0, 0x40);
                g.setColor(c);
                int[] xs = new int[4], ys = new int[4];
                float[][] corners = {{-it.halfLen, -it.halfDepth},
                        {it.halfLen, -it.halfDepth},
                        {it.halfLen, it.halfDepth},
                        {-it.halfLen, it.halfDepth}};
                for (int k = 0; k < 4; k++) {
                    xs[k] = px.apply(it.wx(corners[k][0], corners[k][1]));
                    ys[k] = pz.apply(it.wz(corners[k][0], corners[k][1]));
                }
                g.fillPolygon(xs, ys, 4);
            }
            g.setColor(Color.WHITE);
            g.setFont(new Font("SansSerif", Font.BOLD, 28));
            g.drawString(names[idx] + " — " + items.size()
                    + " structures, min slack "
                    + String.format("%.2f", minSlack) + " m",
                    ox + 24, oy + 42);
            System.out.println(ids[idx] + " items=" + items.size()
                    + " minSlack=" + String.format("%.3f", minSlack));
        }
        g.dispose();
        ImageIO.write(img, "png", new File(args[0]));
        System.out.println("wrote " + args[0]);
    }
}
