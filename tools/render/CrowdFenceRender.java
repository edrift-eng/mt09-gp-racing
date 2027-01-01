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
 * v1.9.22 offline proof: Phillip Island top-down, shipped
 * SceneryPlacement crowd surfaces marked. Grey = road, pale band
 * = fence corridor, orange = pavilion footprint, magenta = every
 * crowd-material surface (tier risers + dot bounds), cyan =
 * marshal huts (glass retextured, no crowd material).
 * Labelled offline: proves placement geometry, not in-game
 * lighting or the GL mesh path.
 * Usage: CrowdFenceRender <out.png>
 */
public class CrowdFenceRender {
    static TrackData realTrack() throws Exception {
        String text = new String(Files.readAllBytes(Paths.get(
                "app/src/main/assets/tracks/phillip_island.json")), "UTF-8");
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
        t.theme = 0;
        t.pitSide = 1f;
        return t;
    }

    static void footprint(Graphics2D g, SceneryPlacement.Item it,
                          java.util.function.Function<Float, Integer> px,
                          java.util.function.Function<Float, Integer> pz) {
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

    public static void main(String[] args) throws Exception {
        TrackData t = realTrack();
        List<SceneryPlacement.Item> stands = SceneryPlacement.grandstands(t);
        List<SceneryPlacement.Item> crowd = SceneryPlacement.crowdSurfaces(t);
        List<SceneryPlacement.Item> marshals = SceneryPlacement.marshalPosts(t);
        float req = SceneryPlacement.requiredDistance(t);
        float minSlack = Float.MAX_VALUE;
        int infield = 0;
        for (SceneryPlacement.Item it : crowd) {
            minSlack = Math.min(minSlack, it.minDist - req);
            if (SceneryPlacement.insideTrackLoop(t, it.cx, it.cz)) infield++;
        }

        int pw = 1400, ph = 1150, head = 120;
        BufferedImage img = new BufferedImage(pw, head + ph,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x14, 0x1C, 0x14));
        g.fillRect(0, 0, pw, head + ph);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.drawString("v1.9.22 Phillip Island crowd fence fix — OFFLINE top-down proof", 28, 46);
        g.setFont(new Font("SansSerif", Font.PLAIN, 23));
        g.setColor(new Color(0xC8, 0xD8, 0xC8));
        g.drawString("Grey = road, pale band = fence corridor, orange = pavilion, "
                + "magenta = crowd-material surfaces, cyan = marshal huts.", 28, 82);
        g.drawString(crowd.size() + " crowd surfaces, min slack beyond fence+3m = "
                + String.format("%.2f", minSlack) + " m, infield crowd surfaces = "
                + infield, 28, 110);

        float minX = 1e9f, maxX = -1e9f, minZ = 1e9f, maxZ = -1e9f;
        for (int i = 0; i < t.count(); i++) {
            minX = Math.min(minX, t.x[i]); maxX = Math.max(maxX, t.x[i]);
            minZ = Math.min(minZ, t.z[i]); maxZ = Math.max(maxZ, t.z[i]);
        }
        for (SceneryPlacement.Item it : stands) {
            minX = Math.min(minX, it.cx); maxX = Math.max(maxX, it.cx);
            minZ = Math.min(minZ, it.cz); maxZ = Math.max(maxZ, it.cz);
        }
        final float pad = 70f, fMinX = minX, fMinZ = minZ;
        final float scale = Math.min((pw - 40) / (maxX - minX + 2 * pad),
                (ph - 40) / (maxZ - minZ + 2 * pad));
        java.util.function.Function<Float, Integer> px =
                v -> 20 + (int) ((v - fMinX + pad) * scale);
        java.util.function.Function<Float, Integer> pz =
                v -> head + 20 + (int) ((v - fMinZ + pad) * scale);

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
        g.setColor(new Color(0x22, 0xCC, 0xEE));
        for (SceneryPlacement.Item it : marshals) footprint(g, it, px, pz);
        g.setColor(new Color(0xFF, 0x8C, 0x1A));
        for (SceneryPlacement.Item it : stands) footprint(g, it, px, pz);
        g.setColor(new Color(0xFF, 0x00, 0xCC));
        for (SceneryPlacement.Item it : crowd) footprint(g, it, px, pz);

        g.dispose();
        ImageIO.write(img, "png", new File(args[0]));
        System.out.println("phillip_island stands=" + stands.size()
                + " crowd=" + crowd.size() + " infield=" + infield
                + " minSlack=" + String.format("%.3f", minSlack));
        System.out.println("wrote " + args[0]);
    }
}
