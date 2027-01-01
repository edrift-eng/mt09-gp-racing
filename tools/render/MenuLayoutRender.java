import com.edrift.mt09gp.ui.MenuLayout;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Offline proof render of the v1.9.27 responsive menu layout.
 *  Draws the exact MenuLayout rects + fitted labels; the bike is a
 *  placeholder silhouette (does not prove in-game GL/showcase). */
public class MenuLayoutRender {
    static Graphics2D g;
    static float mu;

    static void panel(float[] r, Color c) {
        g.setColor(c);
        g.fillRoundRect((int) r[0], (int) r[1], (int) r[2], (int) r[3],
                (int) (2 * mu), (int) (2 * mu));
    }

    static void text(String s, float x, float y, float size, Color c,
                     boolean center, boolean bold) {
        g.setFont(new Font("SansSerif",
                bold ? Font.BOLD | Font.ITALIC : Font.PLAIN, (int) size));
        g.setColor(c);
        int tw = g.getFontMetrics().stringWidth(s);
        g.drawString(s, center ? x - tw / 2f : x, y);
    }

    static void fitText(String s, float x, float y, float size,
                        float maxW, Color c, boolean center, boolean bold) {
        g.setFont(new Font("SansSerif",
                bold ? Font.BOLD | Font.ITALIC : Font.PLAIN, (int) size));
        int tw = g.getFontMetrics().stringWidth(s);
        if (tw > maxW) size *= maxW / tw;
        text(s, x, y, size, c, center, bold);
    }

    static void button(float[] r, String label, boolean primary,
                       boolean selected) {
        panel(r, primary ? new Color(213, 0, 28)
                : selected ? new Color(20, 70, 160) : new Color(20, 24, 31));
        g.setColor(selected ? Color.WHITE : new Color(160, 170, 185));
        g.drawRoundRect((int) r[0], (int) r[1], (int) r[2], (int) r[3],
                (int) (1.6f * mu), (int) (1.6f * mu));
        float size = Math.min(3.4f * mu, r[3] * 0.52f);
        fitText(label, r[0] + r[2] / 2, r[1] + r[3] / 2 + size * 0.36f,
                size, r[2] - 1.6f * mu, Color.WHITE, true, true);
    }

    static void label(String s, float[] r) {
        fitText(s, r[0], r[1] + r[3] * 0.78f, 2.9f * mu, r[2],
                new Color(159, 180, 204), false, true);
    }

    static BufferedImage render(int w, int h, int tab, String caption) {
        BufferedImage img = new BufferedImage(w, h,
                BufferedImage.TYPE_INT_RGB);
        g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        MenuLayout.Layout L = MenuLayout.compute(w, h);
        mu = L.mu;
        g.setColor(new Color(10, 18, 30));
        g.fillRect(0, 0, w, h);
        // placeholder showcase bike (right/top area)
        float[] rp = L.rightPanel;
        g.setColor(new Color(24, 38, 56));
        g.fillRect((int) rp[0], (int) rp[1], (int) rp[2], (int) rp[3]);
        g.setColor(new Color(90, 110, 135));
        int bx = (int) (rp[0] + rp[2] * 0.5f), by = (int) (rp[1] + rp[3] * 0.62f);
        int br = (int) (Math.min(rp[2], rp[3]) * 0.16f);
        g.setStroke(new BasicStroke(Math.max(4, mu * 0.7f)));
        g.drawOval(bx - br * 2, by - br, br * 2, br * 2);
        g.drawOval(bx + br, by - br, br * 2, br * 2);
        g.drawLine(bx - br, by, bx + br, by - br);
        g.drawLine(bx + br, by - br, bx + br * 2, by);
        fitText("(showcase bike placeholder)", bx, by + br * 1.7f,
                2.4f * mu, rp[2] * 0.9f, new Color(140, 160, 185), true, false);

        fitText("MT-09 GP RACING", L.title[0],
                L.title[1] + L.title[3] * 0.52f, 5.6f * mu, L.title[2],
                Color.WHITE, false, true);
        fitText("DARK SIDE OF JAPAN", L.title[0],
                L.title[1] + L.title[3] * 0.94f, 2.7f * mu, L.title[2],
                new Color(255, 42, 60), false, true);
        String[] tabs = {"GARAGE", "RACE", "SETTINGS"};
        for (int i = 0; i < 3; i++) button(L.tabs[i], tabs[i], false, tab == i);
        panel(L.leftPanel, new Color(11, 15, 22));
        if (tab == 0) {
            label("BIKE GENERATION", L.genLabel);
            String[] gens = {"GEN 1", "GEN 2", "GEN 3", "GEN 4"};
            for (int i = 0; i < 4; i++) button(L.gens[i], gens[i], false, i == 2);
            label("FACTORY COLOUR", L.colourLabel);
            Color[] cols = {new Color(160, 190, 200), Color.BLACK,
                    Color.DARK_GRAY, new Color(20, 70, 200),
                    Color.LIGHT_GRAY, Color.GRAY};
            for (int i = 0; i < 6; i++) {
                float[] cell = L.colourCell(i, 6);
                float rad = Math.min(cell[2], cell[3]) * 0.36f;
                g.setColor(cols[i]);
                g.fillOval((int) (cell[0] + cell[2] / 2 - rad),
                        (int) (cell[1] + cell[3] / 2 - rad),
                        (int) (rad * 2), (int) (rad * 2));
            }
            fitText("Cyan Storm", L.colourName[0],
                    L.colourName[1] + L.colourName[3] * 0.78f, 3.1f * mu,
                    L.colourName[2], Color.WHITE, false, true);
            label("RIDER - #35 ROSE GP", L.riderLabel);
            for (int i = 0; i < 10; i++)
                button(L.riders[i], String.valueOf(i * 7 + 9), false, i == 7);
            button(L.exhaust, "EXHAUST: YOSHIMURA >", false, true);
            button(L.setup, "SETUP GEN3: CUSTOM", false, false);
            button(L.variantBtn, "VARIANT: STANDARD >", false, false);
        } else if (tab == 1) {
            label("CIRCUIT", L.circuitLabel);
            String[] names = {"Phillip Island", "Mugello", "Silverstone",
                    "Laguna Seca", "Bathurst", "Sepang", "Jerez", "Assen"};
            for (int i = 0; i < 8; i++)
                button(L.circuits[i], names[i], false, i == 4);
            fitText("Bathurst - Australia - 6.21 km", L.circuitInfo[0],
                    L.circuitInfo[1] + L.circuitInfo[3] * 0.78f, 3f * mu,
                    L.circuitInfo[2], new Color(220, 232, 245), false, false);
            button(L.weather, "WEATHER: RANDOM (SUNNY)", false, false);
            button(L.ai, "AI: NORMAL >", false, false);
            button(L.championship, "CHAMPIONSHIP", false, false);
            button(L.more, "MORE >", false, false);
        } else {
            button(L.music, "MUSIC: VOCAL", false, true);
            button(L.musicVol, "M VOL 75%", false, true);
            button(L.engineVol, "E VOL 100%", false, true);
            button(L.line, "LINE: ON", false, true);
            button(L.gyro, "GYRO: ON", false, true);
            button(L.perf, "PERF HUD: OFF", false, false);
            button(L.settingsBtn, "ALL SETTINGS >", false, false);
        }
        panel(L.darkSide, new Color(5, 7, 12));
        fitText("DARK SIDE OF JAPAN",
                L.darkSide[0] + L.darkSide[2] / 2,
                L.darkSide[1] + L.darkSide[3] * 0.58f, 3.6f * mu,
                L.darkSide[2] * 0.92f, Color.WHITE, true, true);
        float capCx = L.variantCaption[0] + L.variantCaption[2] / 2;
        fitText("GEN 3 MT-09 STANDARD - CYAN STORM", capCx,
                L.variantCaption[1] + L.variantCaption[3] * 0.42f,
                3.4f * mu, L.variantCaption[2], Color.WHITE, true, true);
        fitText("#35 ROSE GP  > variant", capCx,
                L.variantCaption[1] + L.variantCaption[3] * 0.82f,
                3f * mu, L.variantCaption[2], new Color(191, 227, 255),
                true, true);
        button(L.mode, "MODE: RACE >", false, false);
        button(L.start, "START RACE - 3 LAPS vs 5 RIVALS", true, false);
        fitText(caption, w / 2f, h - 0.8f * mu, 2.5f * mu, w * 0.96f,
                new Color(255, 204, 102), true, true);
        g.dispose();
        return img;
    }

    public static void main(String[] args) throws Exception {
        // Fold inner: three tabs side by side (scaled), then landscape.
        BufferedImage[] fold = {
            render(2208, 1840, 0, "OFFLINE PROOF - Fold inner 2208x1840 GARAGE"),
            render(2208, 1840, 1, "OFFLINE PROOF - Fold inner 2208x1840 RACE"),
            render(2208, 1840, 2, "OFFLINE PROOF - Fold inner 2208x1840 SETTINGS")};
        int sw = 1104, sh = 920;
        BufferedImage sheet = new BufferedImage(sw * 3, sh,
                BufferedImage.TYPE_INT_RGB);
        Graphics2D sg = sheet.createGraphics();
        for (int i = 0; i < 3; i++)
            sg.drawImage(fold[i], i * sw, 0, sw, sh, null);
        sg.dispose();
        ImageIO.write(sheet, "png", new File(args[0]));
        ImageIO.write(render(2400, 1080, 1,
                "OFFLINE PROOF - landscape 2400x1080 RACE"),
                "png", new File(args[1]));
        System.out.println("wrote " + args[0] + " " + args[1]);
    }
}
