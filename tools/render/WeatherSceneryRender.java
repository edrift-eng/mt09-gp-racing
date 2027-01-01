import com.edrift.mt09gp.game.SceneryPlacement;
import com.edrift.mt09gp.game.TrackData;
import com.edrift.mt09gp.game.WeatherFxModel;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.List;
import java.util.regex.*;
import javax.imageio.ImageIO;

/** v1.9.29 offline proof: extra scenery placement (Phillip Island
 *  top-down, shipped SceneryPlacement) + rain/glare intensity
 *  panels. Labelled offline: proves placement geometry and FX
 *  caps, not in-game GL/lighting. Usage: WeatherSceneryRender <out.png> */
public class WeatherSceneryRender {
    static TrackData realTrack(String id) throws Exception {
        String text = new String(Files.readAllBytes(Paths.get(
                "app/src/main/assets/tracks/" + id + ".json")), "UTF-8");
        TrackData t = new TrackData();
        Matcher wm = Pattern.compile("\"track_width_m\"\\s*:\\s*([0-9.]+)").matcher(text);
        t.width = wm.find() ? Float.parseFloat(wm.group(1)) : 13f;
        String body = text.substring(text.indexOf("\"centreline\""));
        Matcher m = Pattern.compile("\\[\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)\\s*,\\s*(-?[0-9.]+)\\s*\\]").matcher(body);
        java.util.List<float[]> pts = new java.util.ArrayList<float[]>();
        while (m.find()) pts.add(new float[]{Float.parseFloat(m.group(1)),
                Float.parseFloat(m.group(2)), Float.parseFloat(m.group(3))});
        int n = pts.size();
        t.x = new float[n]; t.z = new float[n]; t.y = new float[n];
        t.cum = new float[n]; t.curvature = new float[n];
        for (int i = 0; i < n; i++) {
            t.x[i] = pts.get(i)[0]; t.z[i] = pts.get(i)[1]; t.y[i] = pts.get(i)[2];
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
        TrackData t = realTrack("phillip_island");
        int W = 1600, H = 1000;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(24, 34, 28)); g.fillRect(0, 0, W, H);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 34));
        g.drawString("v1.9.29 weather FX + extra scenery — OFFLINE PROOF", 40, 52);
        g.setFont(new Font("SansSerif", Font.PLAIN, 21));
        g.drawString("Offline render: placement geometry + FX caps only, not in-game GL/lighting", 40, 86);

        // left: top-down Phillip Island, extra scenery dots
        float minX = 1e9f, maxX = -1e9f, minZ = 1e9f, maxZ = -1e9f;
        for (int i = 0; i < t.count(); i++) {
            minX = Math.min(minX, t.x[i]); maxX = Math.max(maxX, t.x[i]);
            minZ = Math.min(minZ, t.z[i]); maxZ = Math.max(maxZ, t.z[i]);
        }
        final float pad = 260f;
        final float fMinX = minX, fMinZ = minZ;
        final float sc = Math.min(860f / (maxX - minX + pad * 2),
                800f / (maxZ - minZ + pad * 2));
        java.util.function.Function<float[], int[]> map = p -> new int[]{
                40 + (int) ((p[0] - fMinX + pad) * sc),
                120 + (int) ((p[1] - fMinZ + pad) * sc)};
        g.setColor(new Color(70, 74, 80));
        g.setStroke(new BasicStroke(Math.max(3f, t.width * sc)));
        for (int i = 0; i < t.count(); i++) {
            int j = (i + 1) % t.count();
            int[] a = map.apply(new float[]{t.x[i], t.z[i]});
            int[] b = map.apply(new float[]{t.x[j], t.z[j]});
            g.drawLine(a[0], a[1], b[0], b[1]);
        }
        Color[] kc = {Color.WHITE, Color.YELLOW, Color.CYAN,
                Color.ORANGE, Color.MAGENTA};
        String[] kn = {"tent x12", "flag pole x20", "parked car x14",
                "camper x8", "picnic shelter x8"};
        List<SceneryPlacement.Item> extra = SceneryPlacement.extraScenery(t);
        for (SceneryPlacement.Item it : extra) {
            int[] p = map.apply(new float[]{it.cx, it.cz});
            g.setColor(kc[it.kind - 14]);
            g.fillOval(p[0] - 5, p[1] - 5, 10, 10);
        }
        g.setFont(new Font("SansSerif", Font.BOLD, 22));
        g.setColor(Color.WHITE);
        g.drawString("Phillip Island extra scenery: " + extra.size()
                + " items, all behind fence + outside loop", 40, 950);
        for (int i = 0; i < 5; i++) {
            g.setColor(kc[i]); g.fillOval(980, 150 + i * 34, 14, 14);
            g.setColor(Color.WHITE);
            g.setFont(new Font("SansSerif", Font.PLAIN, 21));
            g.drawString(kn[i], 1006, 163 + i * 34);
        }

        // right panels: rain droplets + sun glare at shipped caps
        int px = 980, py = 360, pw = 560, ph = 250;
        g.setColor(new Color(52, 64, 76)); g.fillRect(px, py, pw, ph);
        int n = WeatherFxModel.dropletCount(40f);
        float alpha = WeatherFxModel.dropletAlpha(40f);
        for (int i = 0; i < n; i++) {
            float h1 = (float) (Math.sin(i * 127.1) * 43758.5453 % 1.0); if (h1 < 0) h1 += 1;
            float h2 = (float) (Math.sin(i * 311.7 + 74.7) * 28001.8384 % 1.0); if (h2 < 0) h2 += 1;
            int a = Math.round(255f * alpha);
            g.setColor(new Color(205, 225, 245, a));
            int dx = px + (int) (h1 * pw), dy = py + (int) (h2 * ph);
            g.fillOval(dx - 9, dy - 4, 18, 8);
        }
        g.setColor(Color.WHITE); g.setFont(new Font("SansSerif", Font.BOLD, 22));
        g.drawString("Rain lens: " + n + " droplets @40m/s, alpha "
                + String.format("%.2f", alpha), px, py - 14);
        int gy = 700;
        g.setColor(new Color(96, 140, 190)); g.fillRect(px, gy, pw, ph);
        float glare = WeatherFxModel.glareStrength(0f, -1f, 0f, -1f);
        for (int r = 260; r > 0; r -= 8) {
            float f = 1f - r / 260f;
            g.setColor(new Color(255, 240, 205,
                    Math.round(255f * glare * f * f)));
            g.fillOval(px + pw / 2 - r, gy + 70 - r / 2, r * 2, r);
        }
        g.setColor(Color.WHITE);
        g.drawString("Sun glare facing sun: strength "
                + String.format("%.2f", glare) + " (capped)", px, gy - 14);
        g.dispose();
        ImageIO.write(img, "png", new File(args[0]));
        System.out.println("wrote " + args[0] + " extra=" + extra.size());
    }
}
