import com.edrift.mt09gp.game.SceneryPlacement;
import com.edrift.mt09gp.game.TrackData;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.List;
import java.util.Random;
import java.util.regex.*;
import javax.imageio.ImageIO;

/** v1.9.40 offline proof: sunny sky (blue gradient, sun disc,
 *  white clouds) + night Phillip Island top-down with shipped
 *  SceneryPlacement.floodlights positions and light pools.
 *  Labelled offline: proves placement/colours, not in-game GL.
 *  Usage: SkyNightRender <out.png> */
public class SkyNightRender {
    static TrackData realTrack(String id) throws Exception {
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
        return t;
    }

    public static void main(String[] args) throws Exception {
        int W = 1600, H = 900;
        BufferedImage img = new BufferedImage(W, H,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        // Left: sunny sky panel
        GradientPaint sky = new GradientPaint(0, 0, new Color(28, 92, 210),
                0, H, new Color(184, 214, 245));
        g.setPaint(sky); g.fillRect(0, 0, W / 2, H);
        // sun disc + corona
        for (int r = 150; r > 0; r -= 10) {
            g.setColor(new Color(255, 214, 130, 14));
            g.fillOval(560 - r, 210 - r, r * 2, r * 2);
        }
        g.setColor(new Color(255, 244, 200));
        g.fillOval(560 - 46, 210 - 46, 92, 92);
        // white puffy clouds
        Random rng = new Random(7);
        for (int c = 0; c < 9; c++) {
            int cx = 60 + rng.nextInt(660), cy = 90 + rng.nextInt(560);
            for (int p = 0; p < 14; p++) {
                int px = cx + rng.nextInt(150) - 40;
                int py = cy + rng.nextInt(36) - 18;
                int pr = 26 + rng.nextInt(44);
                g.setColor(new Color(255, 255, 255, 205));
                g.fillOval(px, py, pr * 2, pr);
            }
        }
        g.setColor(new Color(30, 90, 40));
        g.fillRect(0, H - 130, W / 2, 130);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.drawString("SUNNY v1.9.40", 36, 54);
        g.setFont(new Font("SansSerif", Font.PLAIN, 21));
        g.drawString("Blue gradient, sun disc, white clouds", 36, 86);
        // Right: night circuit
        g.setColor(new Color(6, 10, 26));
        g.fillRect(W / 2, 0, W / 2, H);
        for (int i = 0; i < 260; i++) {
            g.setColor(new Color(255, 255, 255, 90 + rng.nextInt(160)));
            g.fillRect(W / 2 + rng.nextInt(W / 2), rng.nextInt(H - 160), 2, 2);
        }
        g.setColor(new Color(235, 240, 255));
        g.fillOval(W - 150, 70, 64, 64); // moon
        TrackData t = realTrack("phillip_island");
        float minX = 1e9f, maxX = -1e9f, minZ = 1e9f, maxZ = -1e9f;
        for (int i = 0; i < t.count(); i++) {
            minX = Math.min(minX, t.x[i]); maxX = Math.max(maxX, t.x[i]);
            minZ = Math.min(minZ, t.z[i]); maxZ = Math.max(maxZ, t.z[i]);
        }
        final float fMinX = minX, fMinZ = minZ;
        final float sc = Math.min((W / 2 - 90) / (maxX - minX),
                (H - 230) / (maxZ - minZ));
        java.util.function.Function<float[], int[]> map = pt -> new int[]{
                W / 2 + 45 + (int) ((pt[0] - fMinX) * sc),
                150 + (int) ((pt[1] - fMinZ) * sc)};
        List<SceneryPlacement.Item> fl = SceneryPlacement.floodlights(t);
        // light pools first
        for (SceneryPlacement.Item it : fl) {
            float[] smp = new float[7];
            t.sample(it.s, smp);
            int[] c = map.apply(new float[]{smp[0], smp[2]});
            int r = (int) (17 * sc);
            g.setColor(new Color(255, 238, 190, 110));
            g.fillOval(c[0] - r, c[1] - r, r * 2, r * 2);
        }
        // track ribbon
        g.setStroke(new BasicStroke(Math.max(3f, t.width * sc),
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(70, 76, 88));
        for (int i = 0; i < t.count(); i++) {
            int j = (i + 1) % t.count();
            int[] a = map.apply(new float[]{t.x[i], t.z[i]});
            int[] b = map.apply(new float[]{t.x[j], t.z[j]});
            g.drawLine(a[0], a[1], b[0], b[1]);
        }
        // floodlight poles
        for (SceneryPlacement.Item it : fl) {
            int[] c = map.apply(new float[]{it.cx, it.cz});
            g.setColor(new Color(255, 246, 210));
            g.fillOval(c[0] - 4, c[1] - 4, 8, 8);
        }
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.drawString("NIGHT v1.9.40 — Phillip Island", W / 2 + 36, 54);
        g.setFont(new Font("SansSerif", Font.PLAIN, 21));
        g.drawString(fl.size() + " floodlights + light pools, stars, moon",
                W / 2 + 36, 86);
        g.setFont(new Font("SansSerif", Font.BOLD, 22));
        g.setColor(new Color(255, 220, 120));
        g.drawString("OFFLINE RENDER — placement/colours only, not in-game GL",
                36, H - 34);
        g.dispose();
        ImageIO.write(img, "png", new File(args[0]));
        System.out.println("wrote " + args[0] + " floodlights=" + fl.size());
    }
}
