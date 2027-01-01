import com.edrift.mt09gp.bike.BikeFactory;
import com.edrift.mt09gp.bike.MeshData;
import com.edrift.mt09gp.game.ColourModel;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import javax.imageio.ImageIO;

/**
 * Headless software renderer for blind recognisability tests.
 * Bike mode renders the actual player MeshData; track mode renders the
 * actual centreline/elevation with the game's landmark/scenery cues and
 * deliberately no signage text.
 */
public class ModelRender {
    static final class Tri {
        float[] p = new float[9]; float[] n = new float[9]; float[] c = new float[12];
        float[] uv; BufferedImage tex;
        Tri(float[] p, float[] n, float[] c) { this.p=p; this.n=n; this.c=c; }
    }
    static final java.util.Map<String, BufferedImage> TEXCACHE =
            new java.util.HashMap<String, BufferedImage>();
    static BufferedImage loadTex(String path) {
        BufferedImage im = TEXCACHE.get(path);
        if (im == null) {
            try { im = ImageIO.read(new File("app/src/main/assets/" + path));
                  if (im == null) im = ImageIO.read(new File(
                          "tools/atlas/sources/"
                          + path.substring(path.lastIndexOf('/') + 1))); }
            catch (Exception e) { im = null; }
            TEXCACHE.put(path, im);
        }
        return im;
    }
    static final class Scene { List<Tri> tris = new ArrayList<Tri>(); }

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "bikes";
        String out = args.length > 1 ? args[1] : "docs/model-renders";
        Files.createDirectories(Paths.get(out));
        if (mode.equals("bikes")) renderBikes(out);
        else if (mode.equals("profiles")) renderProfiles(out);
        else if (mode.equals("tracks")) renderTracks(out);
        else if (mode.equals("diff")) renderDiff(out);
        else if (mode.equals("lights")) renderLights(out);
        else if (mode.equals("colours")) renderColours(out);
        else if (mode.equals("sp")) renderSp(out);
        else if (mode.equals("gen2headlight")) renderHeadlight(2, out);
        else if (mode.equals("gen3headlight")) renderHeadlight(3, out);
        else throw new IllegalArgumentException(mode);
    }

    // ---------------------------------------------------------------- bikes
    static void renderBikes(String out) throws Exception {
        int[] colour = {3, 0, 0, 0}; // blue factory colourways, shape readable
        String[] names = {"preview-a.png", "preview-b.png", "preview-c.png", "preview-d.png"};
        for (int gen = 1; gen <= 4; gen++) {
            Scene s = bikeScene(gen, colour[gen-1], false);
            Scene cockpit = bikeScene(gen, colour[gen-1], true);
            BufferedImage sheet = new BufferedImage(1600, 1200, BufferedImage.TYPE_INT_RGB);
            drawInto(sheet, render(s, 800, 600, new float[]{3.15f,0.92f,0.12f}, new float[]{0,0.68f,0}, 38), 0, 0);
            drawInto(sheet, render(s, 800, 600, new float[]{1.35f,1.28f,-2.65f}, new float[]{0,0.72f,-0.05f}, 40), 800, 0);
            drawInto(sheet, render(s, 800, 600, new float[]{-2.0f,1.32f,2.4f}, new float[]{0,0.72f,0.08f}, 40), 0, 600);
            drawInto(sheet, render(cockpit, 800, 600, new float[]{0,1.54f,0.42f}, new float[]{0,0.92f,-1.35f}, 54), 800, 600);
            ImageIO.write(sheet, "png", new File(out, names[gen-1]));
            System.out.println(names[gen-1] + " tris=" + s.tris.size());
        }
    }


    /** Visual diff: all four generations side by side, same angle,
     *  lighting and factory colour family (blue), labelled. Side row
     *  on top, front row below, rear row at bottom. */
    static void renderDiff(String out) throws Exception {
        int[] colour = {3, 0, 3, 3}; // Race Blu / Yamaha Blue / Icon Blue x2
        String[] labels = {"GEN 1 2014-2016", "GEN 2 2017-2020",
                "GEN 3 2021-2023", "GEN 4 2024+"};
        int W = 700, H = 520, labelH = 44;
        BufferedImage sheet = new BufferedImage(W * 4, (H + labelH) * 3,
                BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = sheet.createGraphics();
        g.setColor(new java.awt.Color(18, 22, 30));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        float[][] cams = {{3.05f, 0.92f, 0.10f}, {0, 1.02f, -3.05f},
                {0, 1.02f, 3.05f}};
        String[] views = {"SIDE", "FRONT", "REAR"};
        for (int gen = 1; gen <= 4; gen++) {
            Scene s = bikeScene(gen, colour[gen - 1], false);
            for (int v = 0; v < 3; v++) {
                BufferedImage img = render(s, W, H, cams[v],
                        new float[]{0, 0.70f, 0}, 40);
                drawInto(sheet, img, (gen - 1) * W, v * (H + labelH) + labelH);
            }
            g.setColor(java.awt.Color.WHITE);
            g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 30));
            g.drawString(labels[gen - 1], (gen - 1) * W + 24, 34);
        }
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 24));
        g.setColor(new java.awt.Color(160, 190, 220));
        for (int v = 0; v < 3; v++)
            g.drawString(views[v], 24, v * (H + labelH) + labelH + 34);
        g.dispose();
        File f = out.endsWith(".png") ? new File(out)
                : new File(out, "MT09-generation-diff.png");
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        ImageIO.write(sheet, "png", f);
        System.out.println("diff " + f.getPath() + " "
                + sheet.getWidth() + "x" + sheet.getHeight());
    }

    /** Separate front/rear/side/cockpit screenshots per generation,
     *  neutral filenames for blind identification. */
    static void renderProfiles(String out) throws Exception {
        // Gen3 in Icon Blue: Cyan Storm grey/cyan reads as Gen4 Midnight
        // Cyan to blind guessers and confuses generation, not shape.
        int[] colour = {3, 0, 3, 0};
        String[] subj = {"subject-p.png", "subject-q.png", "subject-r.png", "subject-s.png"};
        for (int gen = 1; gen <= 4; gen++) {
            Scene s = bikeScene(gen, colour[gen-1], false);
            Scene cockpit = bikeScene(gen, colour[gen-1], true);
            String base = subj[gen-1].replace(".png", "");
            ImageIO.write(render(s, 1000, 800, new float[]{3.05f,0.92f,0.10f},
                    new float[]{0,0.68f,0}, 38), "png", new File(out, base + "-side.png"));
            ImageIO.write(render(s, 1000, 800, new float[]{0,1.02f,-3.05f},
                    new float[]{0,0.74f,0}, 40), "png", new File(out, base + "-front.png"));
            ImageIO.write(render(s, 1000, 800, new float[]{0,1.05f,3.05f},
                    new float[]{0,0.74f,0}, 40), "png", new File(out, base + "-rear.png"));
            ImageIO.write(render(cockpit, 1000, 800, new float[]{0,1.50f,0.40f},
                    new float[]{0,0.94f,-1.30f}, 54), "png", new File(out, base + "-cockpit.png"));
            System.out.println(base + " profiles tris=" + s.tris.size());
        }
    }

    /** Headlight/tail close-ups per generation, front row + rear row. */
    static void renderLights(String out) throws Exception {
        int[] colour = {3, 0, 3, 3};
        String[] labels = {"GEN 1", "GEN 2", "GEN 3", "GEN 4"};
        int W = 640, H = 520, labelH = 40;
        BufferedImage sheet = new BufferedImage(W * 4, (H + labelH) * 2,
                BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = sheet.createGraphics();
        g.setColor(new java.awt.Color(18, 22, 30));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        for (int gen = 1; gen <= 4; gen++) {
            Scene s = bikeScene(gen, colour[gen - 1], false);
            drawInto(sheet, render(s, W, H, new float[]{0.48f, 0.99f, -1.28f},
                    new float[]{0, 0.90f, -0.62f}, 38),
                    (gen - 1) * W, labelH);
            drawInto(sheet, render(s, W, H, new float[]{0.48f, 1.00f, 1.48f},
                    new float[]{0, 0.92f, 0.82f}, 38),
                    (gen - 1) * W, H + labelH * 2);
            g.setColor(java.awt.Color.WHITE);
            g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 28));
            g.drawString(labels[gen - 1] + " HEADLIGHT", (gen - 1) * W + 20, 30);
            g.drawString(labels[gen - 1] + " TAIL", (gen - 1) * W + 20,
                    H + labelH + 30);
        }
        g.dispose();
        File f = out.endsWith(".png") ? new File(out)
                : new File(out, "MT09-lights-closeup.png");
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        ImageIO.write(sheet, "png", f);
        System.out.println("lights " + f.getPath());
    }


    /** Colour check: every generation/colourway side view through the
     *  v1.9.2 ColourModel menu pipeline, registry swatch beside it.
     *  Offline flat render: does not prove in-game PBR/ACES on device. */
    static void renderColours(String out) throws Exception {
        int W=460,H=300,labelH=54,cols=6;
        BufferedImage sheet=new BufferedImage(W*cols,(H+labelH)*4,BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g=sheet.createGraphics();
        g.setColor(new java.awt.Color(18,22,30));g.fillRect(0,0,sheet.getWidth(),sheet.getHeight());
        g.setFont(new java.awt.Font("SansSerif",java.awt.Font.BOLD,20));
        for(int gen=1;gen<=4;gen++){
            String[] names=BikeFactory.colourNames(gen);
            int[] argbs=BikeFactory.colourArgb(gen);
            for(int c=0;c<names.length;c++){
                Scene sc=bikeScene(gen,c,false);
                BufferedImage img=render(sc,W,H,new float[]{3.05f,0.92f,0.10f},new float[]{0,0.68f,0},40);
                int x=c*W,y=(gen-1)*(H+labelH);
                drawInto(sheet,img,x,y+labelH);
                g.setColor(java.awt.Color.WHITE);
                g.drawString("GEN "+gen+" "+names[c],x+14,y+24);
                g.setColor(new java.awt.Color(argbs[c]));
                g.fillRect(x+14,y+32,54,16);
                g.setColor(java.awt.Color.WHITE);
                g.drawString(String.format("#%06X",argbs[c]&0xFFFFFF),x+78,y+46);
            }
        }
        g.dispose();
        File f=out.endsWith(".png")?new File(out):new File(out,"MT09-colour-check-offline.png");
        if(f.getParentFile()!=null)f.getParentFile().mkdirs();
        ImageIO.write(sheet,"png",f);
        System.out.println("colours "+f.getPath()+" "+sheet.getWidth()+"x"+sheet.getHeight());
    }

    static Scene bikeScene(int gen, int colour, boolean cockpit) {
        return bikeScene(gen, colour, cockpit, 0);
    }

    static Scene bikeScene(int gen, int colour, boolean cockpit, int variant) {
        Scene s = new Scene();
        addMesh(s, BikeFactory.buildBike(gen, colour, true, variant), 0, 0, 0);
        if (gen == 4 && variant == 1)
            addMesh(s, BikeFactory.spOverlayMesh(gen, variant), 0, 0, 0);
        int wheel = BikeFactory.wheelArgb(gen, colour);
        addMesh(s, BikeFactory.buildWheel(true, wheel, gen), 0, 0.31f, -0.72f);
        addMesh(s, BikeFactory.buildWheel(false, wheel, gen), 0, 0.31f, 0.72f);
        for (BikeFactory.Decal dec : BikeFactory.decals(gen, colour))
            addDecal(s, dec);
        addMesh(s, BikeFactory.lensShells(gen), 0, 0, 0);
        if (cockpit) addMesh(s, BikeFactory.buildRiderOutfit(0, true), 0, 0, 0);
        // studio floor + soft dark backdrop disc
        quad(s, new float[]{-2.2f,0,-1.7f}, new float[]{2.2f,0,-1.7f}, new float[]{2.2f,0,1.7f}, new float[]{-2.2f,0,1.7f}, argb(0xFF9AA3AD));
        return s;
    }

    /** SP vs Standard, Gen3 + Gen4 (v1.9.28). Offline flat-lit render:
     *  proves shipped mesh/decals, not in-game GL/PBR. Gen4 here is the
     *  procedural fallback + SP overlay; in game the VTX model carries
     *  the same overlay + gold fork recolour. */
    static void renderSp(String out) throws Exception {
        int W = 900, H = 620, labelH = 52;
        BufferedImage sheet = new BufferedImage(W * 2, (H + labelH) * 2 + 44,
                BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = sheet.createGraphics();
        g.setColor(new java.awt.Color(18, 22, 30));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setColor(java.awt.Color.WHITE);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 30));
        g.drawString("SP vs STANDARD - OFFLINE RENDER (flat-lit, not in-game GL)", 24, 34);
        String[][] labels = {{"GEN 3 STANDARD", "GEN 3 SP"},
                {"GEN 4 STANDARD (procedural)", "GEN 4 SP (+ overlay)"}};
        for (int row = 0; row < 2; row++) {
            int gen = row + 3;
            for (int col = 0; col < 2; col++) {
                Scene s = bikeScene(gen, 3, false, col);
                BufferedImage img = render(s, W, H,
                        new float[]{3.05f, 0.92f, 0.10f},
                        new float[]{0, 0.70f, 0}, 40);
                drawInto(sheet, img, col * W, 44 + row * (H + labelH) + labelH);
                g.setColor(java.awt.Color.WHITE);
                g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 30));
                g.drawString(labels[row][col], col * W + 24,
                        44 + row * (H + labelH) + 36);
            }
        }
        g.dispose();
        File f = out.endsWith(".png") ? new File(out)
                : new File(out, "MT09-v1.9.28-sp-vs-standard-offline.png");
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        ImageIO.write(sheet, "png", f);
        System.out.println("sp " + f.getPath());
    }

    /** Gen2/Gen3 headlight front + three-quarter (v1.9.37 Gen2
     *  headlight stronger V, eyes closer). Offline flat-lit render of
     *  the shipped mesh; does not prove in-game GL/PBR/bloom. */
    static void renderHeadlight(int gen, String out) throws Exception {
        int W = 900, H = 700, labelH = 52;
        BufferedImage sheet = new BufferedImage(W * 2, H + labelH + 44,
                BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = sheet.createGraphics();
        g.setColor(new java.awt.Color(18, 22, 30));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setColor(java.awt.Color.WHITE);
        g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 30));
        g.drawString("GEN " + gen + " HEADLIGHT v1.9.37 - OFFLINE RENDER (flat-lit, not in-game GL)", 24, 34);
        Scene s = bikeScene(gen, 0, false);
        drawInto(sheet, render(s, W, H, new float[]{0f, 0.96f, -1.45f},
                new float[]{0, 0.90f, -0.55f}, 38), 0, 44 + labelH);
        drawInto(sheet, render(s, W, H, new float[]{0.85f, 1.08f, -1.45f},
                new float[]{0, 0.88f, -0.45f}, 38), W, 44 + labelH);
        g.setColor(java.awt.Color.WHITE);
        g.drawString("FRONT", 24, 44 + 36);
        g.drawString("THREE-QUARTER", W + 24, 44 + 36);
        g.dispose();
        File f = out.endsWith(".png") ? new File(out)
                : new File(out, "MT09-v1.9.37-gen" + gen
                        + "-headlight-offline.png");
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        ImageIO.write(sheet, "png", f);
        System.out.println("gen" + gen + "headlight " + f.getPath());
    }

    static void addMesh(Scene s, MeshData m, float ox, float oy, float oz) {
        for (int i = 0; i < m.indices.length; i += 3) {
            float[] p = new float[9], n = new float[9], c = new float[12];
            for (int k = 0; k < 3; k++) {
                int v = m.indices[i+k] * 12;
                p[k*3] = m.vertices[v] + ox; p[k*3+1] = m.vertices[v+1] + oy; p[k*3+2] = m.vertices[v+2] + oz;
                n[k*3] = m.vertices[v+3]; n[k*3+1] = m.vertices[v+4]; n[k*3+2] = m.vertices[v+5];
                c[k*4] = m.vertices[v+6]; c[k*4+1] = m.vertices[v+7]; c[k*4+2] = m.vertices[v+8]; c[k*4+3] = m.vertices[v+9];
            }
            s.tris.add(new Tri(p, n, c));
        }
    }

    static void addDecal(Scene s, BikeFactory.Decal dec) {
        MeshData m = dec.mesh;
        BufferedImage tex = loadTex(dec.texture);
        for (int i = 0; i < m.indices.length; i += 3) {
            float[] p = new float[9], n = new float[9], c = new float[12];
            float[] uv = new float[6];
            for (int k = 0; k < 3; k++) {
                int v = m.indices[i+k] * 12;
                p[k*3] = m.vertices[v]; p[k*3+1] = m.vertices[v+1]; p[k*3+2] = m.vertices[v+2];
                n[k*3] = m.vertices[v+3]; n[k*3+1] = m.vertices[v+4]; n[k*3+2] = m.vertices[v+5];
                c[k*4] = m.vertices[v+6]; c[k*4+1] = m.vertices[v+7];
                c[k*4+2] = m.vertices[v+8]; c[k*4+3] = m.vertices[v+9];
                uv[k*2] = m.vertices[v+10]; uv[k*2+1] = m.vertices[v+11];
            }
            Tri t = new Tri(p, n, c);
            t.uv = uv; t.tex = tex;
            s.tris.add(t);
        }
    }

    // --------------------------------------------------------------- tracks
    static final class Track {
        String id; float length, width; int pitSide, theme;
        List<float[]> pts = new ArrayList<float[]>(); float[] cum;
        float[] sample(float frac) {
            float target = ((frac % 1f) + 1f) % 1f * length;
            int lo = 0, hi = cum.length - 1;
            while (lo < hi) { int mid=(lo+hi)/2; if (cum[mid] < target) lo=mid+1; else hi=mid; }
            int i = Math.max(0, lo-1), j = (i+1) % pts.size();
            float seg = cum[i+1]-cum[i]; float t = seg <= 0 ? 0 : (target-cum[i])/seg;
            float[] a=pts.get(i), b=pts.get(j);
            float x=a[0]+(b[0]-a[0])*t, z=a[1]+(b[1]-a[1])*t, y=a[2]+(b[2]-a[2])*t;
            float tx=b[0]-a[0], tz=b[1]-a[1]; float l=(float)Math.hypot(tx,tz);
            return new float[]{x,y,z,tx/l,tz/l};
        }
        float curvature(float frac) {
            float[] a=sample(frac-0.004f), b=sample(frac+0.004f);
            return (float)Math.atan2(a[3]*b[4]-a[4]*b[3], a[3]*b[3]+a[4]*b[4]);
        }
    }

    static Track loadTrack(String file, int theme) throws Exception {
        String json = new String(Files.readAllBytes(Paths.get(file)), "UTF-8");
        Track t = new Track(); t.theme = theme;
        t.id = match(json, "\"id\"\\s*:\\s*\"([^\"]+)\"");
        t.length = Float.parseFloat(match(json, "\"length_m\"\\s*:\\s*([0-9.]+)"));
        t.width = Float.parseFloat(match(json, "\"track_width_m\"\\s*:\\s*([0-9.]+)"));
        t.pitSide = Integer.parseInt(match(json, "\"pit_side\"\\s*:\\s*(-?\\d+)"));
        String centre = json.substring(json.indexOf("\"centreline\""));
        centre = centre.substring(0, centre.indexOf("\"corners\""));
        Matcher m = Pattern.compile("\\[\\s*(-?[0-9.]+),\\s*(-?[0-9.]+),\\s*(-?[0-9.]+)\\s*\\]").matcher(centre);
        while (m.find()) t.pts.add(new float[]{Float.parseFloat(m.group(1)), Float.parseFloat(m.group(2)), Float.parseFloat(m.group(3))});
        t.cum = new float[t.pts.size()+1];
        for (int i=0;i<t.pts.size();i++) {
            float[] a=t.pts.get(i), b=t.pts.get((i+1)%t.pts.size());
            t.cum[i+1]=t.cum[i]+(float)Math.hypot(b[0]-a[0],b[1]-a[1]);
        }
        float scale=t.length/t.cum[t.pts.size()];
        for (int i=0;i<t.cum.length;i++) t.cum[i]*=scale;
        return t;
    }
    static String match(String s, String re) { Matcher m=Pattern.compile(re).matcher(s); if(!m.find()) throw new IllegalStateException(re); return m.group(1); }

    static void renderTracks(String out) throws Exception {
        String[] files={"phillip_island","mugello","silverstone","laguna_seca"};
        String[] names={"circuit-a.png","circuit-b.png","circuit-c.png","circuit-d.png"};
        // characteristic fractions: start, signature corner, second signature
        float[][] views={{0.00f,0.16f,0.78f},{0.00f,0.62f,0.86f},{0.00f,0.58f,0.72f},{0.00f,0.62f,0.72f}};
        for(int i=0;i<4;i++){
            Track t=loadTrack("app/src/main/assets/tracks/"+files[i]+".json",i);
            Scene s=trackScene(t);
            BufferedImage sheet=new BufferedImage(1600,1200,BufferedImage.TYPE_INT_RGB);
            // aerial layout
            float[] b=bounds(t); float cx=(b[0]+b[1])/2, cz=(b[2]+b[3])/2;
            float span=Math.max(b[1]-b[0],b[3]-b[2]);
            drawInto(sheet, render(s,800,600,new float[]{cx,span*1.18f,cz+span*0.22f},new float[]{cx,0,cz},48),0,0);
            for(int v=0;v<3;v++){
                float[] p=t.sample(views[i][v]);
                float side=(v==1?-1:1);
                float[] cam={p[0]-p[3]*78f + (-p[4])*side*58f, p[1]+34f, p[2]-p[4]*78f + p[3]*side*58f};
                float[] tgt={p[0]+p[3]*55f,p[1]+2f,p[2]+p[4]*55f};
                int[][] pos={{800,0},{0,600},{800,600}};drawInto(sheet,render(s,800,600,cam,tgt,50),pos[v][0],pos[v][1]);
            }
            ImageIO.write(sheet,"png",new File(out,names[i]));
            System.out.println(names[i]+" tris="+s.tris.size());
        }
    }
    static float[] bounds(Track t){float[] b={1e9f,-1e9f,1e9f,-1e9f};for(float[] p:t.pts){b[0]=Math.min(b[0],p[0]);b[1]=Math.max(b[1],p[0]);b[2]=Math.min(b[2],p[1]);b[3]=Math.max(b[3],p[1]);}return b;}

    static Scene trackScene(Track t){
        Scene s=new Scene(); Random rng=new Random(42+t.theme);
        int grass=t.theme==1?0xFF5E8F3E:t.theme==2?0xFF6FA04A:t.theme==3?0xFF9A9A58:0xFF5F9E46;
        float[] b=bounds(t); float cx=(b[0]+b[1])/2,cz=(b[2]+b[3])/2;
        // terrain grid with gentle relief; sea to south for theme 0
        int n=28; float ext=1750f;
        for(int i=0;i<n;i++)for(int j=0;j<n;j++){
            float x0=cx-ext+2*ext*i/n,x1=cx-ext+2*ext*(i+1)/n,z0=cz-ext+2*ext*j/n,z1=cz-ext+2*ext*(j+1)/n;
            float y00=terrain(t,x0,z0),y10=terrain(t,x1,z0),y11=terrain(t,x1,z1),y01=terrain(t,x0,z1);
            int col=(t.theme==0&&z0>520)?0xFF14608F:shade(grass,0.94f+0.10f*((i*7+j*13)%5)/4f);
            quad(s,new float[]{x0,y00,z0},new float[]{x1,y10,z0},new float[]{x1,y11,z1},new float[]{x0,y01,z1},argb(col));
        }
        // hills / coast cliffs
        for(int i=0;i<42;i++){
            double a=i/42.0*Math.PI*2; float d=1250+rng.nextFloat()*650;
            float x=cx+(float)Math.cos(a)*d,z=cz+(float)Math.sin(a)*d;
            if(t.theme==0&&z>620)continue;
            cone(s,x,-4,z,300+rng.nextFloat()*320,(t.theme==2?24:85)+rng.nextFloat()*120,argb(t.theme==3?0xFF9A8A5E:0xFF4E7A5A));
        }
        if(t.theme==0)for(int i=0;i<36;i++)box(s,-1300+i*76,-3,505+rng.nextFloat()*35,80,8,48,argb(0xFF8A7A66));
        if(t.theme==2){ // airfield runway strips inside/near circuit
            quad(s,new float[]{cx-650,0.3f,cz-80},new float[]{cx+650,0.3f,cz+210},new float[]{cx+690,0.3f,cz+300},new float[]{cx-610,0.3f,cz+10},argb(0xFF777D84));
            quad(s,new float[]{cx-420,0.35f,cz+520},new float[]{cx+520,0.35f,cz-430},new float[]{cx+590,0.35f,cz-390},new float[]{cx-350,0.35f,cz+560},argb(0xFF6E747A));
        }
        // track ribbon, edges, kerbs, gravel, barriers
        int steps=720;
        for(int i=0;i<steps;i++){
            float f0=i/(float)steps,f1=(i+1)/(float)steps;
            ribbon(s,t,f0,f1,-t.width/2,t.width/2,0.25f,argb(0xFF33363B));
            ribbon(s,t,f0,f1,-t.width/2,-t.width/2+0.4f,0.38f,argb(0xFFF2F2F2));
            ribbon(s,t,f0,f1,t.width/2-0.4f,t.width/2,0.38f,argb(0xFFF2F2F2));
            float curv=t.curvature((f0+f1)/2);
            if(Math.abs(curv)>0.018f){
                int kerb=(i/3)%2==0?(t.theme==0?0xFF10479E:0xFFC8102E):0xFFF2F2F2;
                ribbon(s,t,f0,f1,-t.width/2-1.5f,-t.width/2,0.32f,argb(kerb));
                ribbon(s,t,f0,f1,t.width/2,t.width/2+1.5f,0.32f,argb(kerb));
                int side=curv>0?-1:1;
                ribbon(s,t,f0,f1,side*(t.width/2+2),side*(t.width/2+17),0.05f,argb(0xFFC9B18A));
            }
            if(i%4==0)for(int side=-1;side<=1;side+=2){
                float[] p=t.sample(f0);float rx=-p[4],rz=p[3];
                float x=p[0]+rx*side*(t.width/2+10),z=p[2]+rz*side*(t.width/2+10);
                box(s,x,p[1]+0.7f,z,1.2f,1.4f,7f,argb(0xFFD8DEE8));
            }
        }
        // trees: cypress / oak / coastal
        for(int i=0;i<260;i++){
            float f=rng.nextFloat();float[] p=t.sample(f);int side=rng.nextBoolean()?1:-1;
            float lat=side*(t.width/2+32+rng.nextFloat()*180);float rx=-p[4],rz=p[3];
            float x=p[0]+rx*lat,z=p[2]+rz*lat;if(t.theme==0&&z>500)continue;
            float y=Math.max(0,terrain(t,x,z));
            if(t.theme==1)cone(s,x,y,z,3.2f,17+rng.nextFloat()*8,argb(0xFF244A2E));
            else if(t.theme==3){box(s,x,y+3,z,1.2f,6,1.2f,argb(0xFF5A4632));cone(s,x,y+4,z,8+rng.nextFloat()*5,9,argb(0xFF66703A));}
            else cone(s,x,y,z,5+rng.nextFloat()*4,11+rng.nextFloat()*7,argb(0xFF3E6E3E));
        }
        // grandstands
        for(int i=0;i<7;i++){
            float f=0.04f+i*0.13f;float[] p=t.sample(f);int side=i%2==0?1:-1;
            float rx=-p[4],rz=p[3];float x=p[0]+rx*side*(t.width/2+38),z=p[2]+rz*side*(t.width/2+38);
            box(s,x,p[1]+5,z,58,10,16,argb(0xFFB9C2CE));
            box(s,x,p[1]+11,z,62,1.2f,19,argb(0xFF39404C));
            for(int k=0;k<24;k++)box(s,x-25+k*2.2f,p[1]+8.5f,z+(rng.nextFloat()-0.5f)*10,1.1f,1.1f,1.1f,argb(new int[]{0xFFC8102E,0xFFF2A900,0xFF10479E,0xFFF4F4F0}[k%4]));
        }
        pitsAndLandmarks(s,t);
        return s;
    }
    static float terrain(Track t,float x,float z){
        float d=(float)Math.hypot(x,z);
        float base=(float)(Math.sin(x*0.004)*Math.cos(z*0.0035)*7);
        if(t.theme==0&&z>520)return -3;
        if(t.theme==2)return base*0.25f-0.5f;
        if(t.theme==3)return base*1.4f+Math.max(0,(d-500)*0.025f)-1;
        return base+Math.max(0,(d-650)*0.035f)-1;
    }
    static void ribbon(Scene s,Track t,float f0,float f1,float l0,float l1,float yOff,int[] col){
        float[] a=t.sample(f0),b=t.sample(f1);
        float[] p00=lat(a,l0,yOff),p10=lat(a,l1,yOff),p11=lat(b,l1,yOff),p01=lat(b,l0,yOff);
        quad(s,p00,p10,p11,p01,col);
    }
    static float[] lat(float[] p,float l,float y){return new float[]{p[0]-p[4]*l,p[1]+y,p[2]+p[3]*l};}
    static void pitsAndLandmarks(Scene s,Track t){
        float[] p=t.sample(0.01f);float rx=-p[4],rz=p[3];
        float bx=p[0]+rx*t.pitSide*(t.width/2+30),bz=p[2]+rz*t.pitSide*(t.width/2+30),by=p[1];
        // oriented-ish long pit building (axis aligned approximation in preview;
        // in-game building is placed along the straight by GlRenderer)
        obox(s,bx,by+5,bz,p[3],p[4],150,10,18,argb(0xFFE8ECF2));
        obox(s,bx,by+10.5f,bz,p[3],p[4],156,1,20,argb(t.theme==0?0xFFF4F6F8:0xFFC8102E));
        obox(s,bx-rx*t.pitSide*9.4f,by+7,bz-rz*t.pitSide*9.4f,p[3],p[4],146,3,0.6f,argb(0xFF2A3E55));
        // tower
        float[] q=t.sample(0.992f);float tx=q[0]-q[4]*t.pitSide*(t.width/2+28),tz=q[2]+q[3]*t.pitSide*(t.width/2+28);
        box(s,tx,q[1]+11,tz,13,22,13,argb(0xFFE8ECF2));box(s,tx,q[1]+20.5f,tz,14,3.5f,14,argb(0xFF2A3E55));
        if(t.theme==0){box(s,tx,q[1]+27,tz,0.4f,9,0.4f,argb(0xFF39404C));box(s,tx+2.4f,q[1]+30.5f,tz,4.8f,1.7f,0.2f,argb(0xFF10479E));}
        // gantry
        float[] g=t.sample(0.001f);
        for(int side=-1;side<=1;side+=2){float[] gp=lat(g,side*(t.width/2+3),0);box(s,gp[0],gp[1]+4,gp[2],0.8f,8,0.8f,argb(0xFF39404C));}
        obox(s,g[0],g[1]+8.3f,g[2],-g[4],g[3],t.width+8,1.2f,1,argb(0xFF14181F));
        if(t.theme==2){ // Wing swept roof
            float[] w=t.sample(0.035f);float wx=w[0]-w[4]*t.pitSide*(t.width/2+42),wz=w[2]+w[3]*t.pitSide*(t.width/2+42);
            obox(s,wx,w[1]+9,wz,w[3],w[4],215,18,30,argb(0xFFDDE3EA));
            for(int i=0;i<6;i++){float al=-88+i*35;obox(s,wx+w[3]*al,w[1]+19+i*1.1f,wz+w[4]*al,w[3],w[4],38,1.4f,36,argb(0xFF8FA3B8));}
            obox(s,wx+w[4]*t.pitSide*15.5f,w[1]+12,wz-w[3]*t.pitSide*15.5f,w[3],w[4],210,5,0.6f,argb(0xFF2A3E55));
        }else if(t.theme==1){ // villa + tower + cypress avenue
            float[] v=t.sample(0.955f);float vx=v[0]-v[4]*t.pitSide*(t.width/2+105),vz=v[2]+v[3]*t.pitSide*(t.width/2+105);
            obox(s,vx,v[1]+15,vz,v[3],v[4],50,17,26,argb(0xFFE3C9A0));obox(s,vx,v[1]+25,vz,v[3],v[4],54,4,30,argb(0xFFA8502E));
            box(s,vx+19,v[1]+27,vz,8,24,8,argb(0xFFE3C9A0));box(s,vx+19,v[1]+40,vz,10,3,10,argb(0xFFA8502E));
            for(int i=0;i<10;i++)cone(s,vx-55+i*12,v[1]+2,vz+32,3.4f,19,argb(0xFF244A2E));
        }else if(t.theme==3){ // Corkscrew bridge + dry hillside
            float[] c=t.sample(0.60f);
            for(int side=-1;side<=1;side+=2){float[] cp=lat(c,side*(t.width/2+4),0);box(s,cp[0],cp[1]+3.5f,cp[2],1.4f,7,1.4f,argb(0xFF6E6250));}
            obox(s,c[0],c[1]+7.5f,c[2],-c[4],c[3],t.width+10,1.7f,3.2f,argb(0xFF8A7A5E));
        }
    }

    // ------------------------------------------------------------ primitives
    static int[] argb(int c){return new int[]{c};}
    static int shade(int c,float f){int r=Math.min(255,(int)(((c>>16)&255)*f)),g=Math.min(255,(int)(((c>>8)&255)*f)),b=Math.min(255,(int)((c&255)*f));return 0xFF000000|r<<16|g<<8|b;}
    static float[] col(int c){return new float[]{((c>>16)&255)/255f,((c>>8)&255)/255f,(c&255)/255f,((c>>>24)&255)/255f};}
    static void tri(Scene s,float[] a,float[] b,float[] c,int[] col){
        float[] p={a[0],a[1],a[2],b[0],b[1],b[2],c[0],c[1],c[2]};
        float[] u={b[0]-a[0],b[1]-a[1],b[2]-a[2]},v={c[0]-a[0],c[1]-a[1],c[2]-a[2]};
        float[] n={u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0]};
        float l=(float)Math.sqrt(n[0]*n[0]+n[1]*n[1]+n[2]*n[2]);if(l<1e-8)return;
        float[] nn=new float[9];for(int k=0;k<3;k++){nn[k*3]=n[0]/l;nn[k*3+1]=n[1]/l;nn[k*3+2]=n[2]/l;}
        float[] cc=col(col[0]);float[] cols=new float[12];for(int k=0;k<3;k++)System.arraycopy(cc,0,cols,k*4,4);
        s.tris.add(new Tri(p,nn,cols));
    }
    static void quad(Scene s,float[] a,float[] b,float[] c,float[] d,int[] col){tri(s,a,b,c,col);tri(s,a,c,d,col);}
    static void box(Scene s,float cx,float cy,float cz,float sx,float sy,float sz,int[] col){
        float x0=cx-sx/2,x1=cx+sx/2,y0=cy-sy/2,y1=cy+sy/2,z0=cz-sz/2,z1=cz+sz/2;
        quad(s,new float[]{x0,y1,z0},new float[]{x1,y1,z0},new float[]{x1,y1,z1},new float[]{x0,y1,z1},col);
        quad(s,new float[]{x0,y0,z1},new float[]{x1,y0,z1},new float[]{x1,y0,z0},new float[]{x0,y0,z0},col);
        quad(s,new float[]{x0,y0,z0},new float[]{x1,y0,z0},new float[]{x1,y1,z0},new float[]{x0,y1,z0},col);
        quad(s,new float[]{x1,y0,z1},new float[]{x0,y0,z1},new float[]{x0,y1,z1},new float[]{x1,y1,z1},col);
        quad(s,new float[]{x0,y0,z1},new float[]{x0,y0,z0},new float[]{x0,y1,z0},new float[]{x0,y1,z1},col);
        quad(s,new float[]{x1,y0,z0},new float[]{x1,y0,z1},new float[]{x1,y1,z1},new float[]{x1,y1,z0},col);
    }
    static void obox(Scene s,float cx,float cy,float cz,float tx,float tz,float len,float sy,float depth,int[] col){
        float l=(float)Math.hypot(tx,tz);tx/=l;tz/=l;float rx=-tz,rz=tx;
        float[][] c=new float[4][2];
        c[0]=new float[]{cx-tx*len/2-rx*depth/2,cz-tz*len/2-rz*depth/2};
        c[1]=new float[]{cx+tx*len/2-rx*depth/2,cz+tz*len/2-rz*depth/2};
        c[2]=new float[]{cx+tx*len/2+rx*depth/2,cz+tz*len/2+rz*depth/2};
        c[3]=new float[]{cx-tx*len/2+rx*depth/2,cz-tz*len/2+rz*depth/2};
        float y0=cy-sy/2,y1=cy+sy/2;
        quad(s,new float[]{c[0][0],y1,c[0][1]},new float[]{c[1][0],y1,c[1][1]},new float[]{c[2][0],y1,c[2][1]},new float[]{c[3][0],y1,c[3][1]},col);
        for(int i=0;i<4;i++){int j=(i+1)%4;quad(s,new float[]{c[i][0],y0,c[i][1]},new float[]{c[j][0],y0,c[j][1]},new float[]{c[j][0],y1,c[j][1]},new float[]{c[i][0],y1,c[i][1]},col);}
    }
    static void cone(Scene s,float cx,float cy,float cz,float r,float h,int[] col){
        int seg=10;float[] top={cx,cy+h,cz};
        for(int i=0;i<seg;i++){double a0=i*2*Math.PI/seg,a1=(i+1)*2*Math.PI/seg;
            tri(s,new float[]{cx+r*(float)Math.cos(a0),cy,cz+r*(float)Math.sin(a0)},new float[]{cx+r*(float)Math.cos(a1),cy,cz+r*(float)Math.sin(a1)},top,col);}
    }

    // -------------------------------------------------------------- raster
    static BufferedImage render(Scene s,int w,int h,float[] cam,float[] target,float fovDeg){
        BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        float[] zbuf=new float[w*h];Arrays.fill(zbuf,Float.POSITIVE_INFINITY);
        // sky gradient
        for(int y=0;y<h;y++){float t=y/(float)h;int c=lerpCol(0xFF87B5D9,0xFFDCE9F2,t);for(int x=0;x<w;x++)img.setRGB(x,y,c);}
        float[] fwd=norm(sub(target,cam));float[] right=norm(cross(fwd,new float[]{0,1,0}));
        if(len(right)<0.01f)right=new float[]{1,0,0};
        float[] up=cross(right,fwd);
        float focal=(h/2f)/(float)Math.tan(Math.toRadians(fovDeg/2));
        float[] light=norm(new float[]{-0.45f,0.8f,0.55f});
        List<Tri> sorted=new ArrayList<Tri>(s.tris);
        sorted.sort((a,b)->Float.compare(dist2(cam,b),dist2(cam,a)));
        for(Tri tr:sorted){
            float[][] sp=new float[3][3];boolean behind=false;
            for(int k=0;k<3;k++){
                float[] d={tr.p[k*3]-cam[0],tr.p[k*3+1]-cam[1],tr.p[k*3+2]-cam[2]};
                float cx=dot(d,right),cy=dot(d,up),cz=dot(d,fwd);
                if(cz<0.05f){behind=true;break;}
                sp[k][0]=w/2f+cx*focal/cz;sp[k][1]=h/2f-cy*focal/cz;sp[k][2]=cz;
            }
            if(behind)continue;
            float area=(sp[1][0]-sp[0][0])*(sp[2][1]-sp[0][1])-(sp[1][1]-sp[0][1])*(sp[2][0]-sp[0][0]);
            if(Math.abs(area)<0.01f)continue;
            int minX=Math.max(0,(int)Math.floor(Math.min(sp[0][0],Math.min(sp[1][0],sp[2][0]))));
            int maxX=Math.min(w-1,(int)Math.ceil(Math.max(sp[0][0],Math.max(sp[1][0],sp[2][0]))));
            int minY=Math.max(0,(int)Math.floor(Math.min(sp[0][1],Math.min(sp[1][1],sp[2][1]))));
            int maxY=Math.min(h-1,(int)Math.ceil(Math.max(sp[0][1],Math.max(sp[1][1],sp[2][1]))));
            if(maxX<minX||maxY<minY)continue;
            // flat-ish lighting from first normal + vertex colour interpolation
            float ndl=Math.max(0,dot(new float[]{tr.n[0],tr.n[1],tr.n[2]},light));
            float shade=ColourModel.MENU_AMB[0]+ColourModel.MENU_SUN[0]*ndl;
            for(int y=minY;y<=maxY;y++)for(int x=minX;x<=maxX;x++){
                float w0=((sp[1][0]-x)*(sp[2][1]-y)-(sp[1][1]-y)*(sp[2][0]-x))/area;
                float w1=((sp[2][0]-x)*(sp[0][1]-y)-(sp[2][1]-y)*(sp[0][0]-x))/area;
                float w2=1-w0-w1;
                if(w0<-0.001f||w1<-0.001f||w2<-0.001f)continue;
                float inv=w0/sp[0][2]+w1/sp[1][2]+w2/sp[2][2];float depth=1/inv;
                int idx=y*w+x;if(depth>=zbuf[idx])continue;
                float r=(w0*tr.c[0]/sp[0][2]+w1*tr.c[4]/sp[1][2]+w2*tr.c[8]/sp[2][2])*depth;
                float g=(w0*tr.c[1]/sp[0][2]+w1*tr.c[5]/sp[1][2]+w2*tr.c[9]/sp[2][2])*depth;
                float bl=(w0*tr.c[2]/sp[0][2]+w1*tr.c[6]/sp[1][2]+w2*tr.c[10]/sp[2][2])*depth;
                float a=(w0*tr.c[3]/sp[0][2]+w1*tr.c[7]/sp[1][2]+w2*tr.c[11]/sp[2][2])*depth;
                if (tr.tex != null && tr.uv != null) {
                    float u=(w0*tr.uv[0]/sp[0][2]+w1*tr.uv[2]/sp[1][2]+w2*tr.uv[4]/sp[2][2])*depth;
                    float v=(w0*tr.uv[1]/sp[0][2]+w1*tr.uv[3]/sp[1][2]+w2*tr.uv[5]/sp[2][2])*depth;
                    int tx=Math.max(0,Math.min(tr.tex.getWidth()-1,(int)(u*tr.tex.getWidth())));
                    int ty=Math.max(0,Math.min(tr.tex.getHeight()-1,(int)(v*tr.tex.getHeight())));
                    int tc=tr.tex.getRGB(tx,ty);
                    r=((tc>>16)&255)/255f; g=((tc>>8)&255)/255f; bl=(tc&255)/255f;
                    a=((tc>>>24)&255)/255f;
                    shade=1.0f;
                }
                int rgb=pack(ColourModel.display(r,shade,ColourModel.MENU_EXPOSURE),ColourModel.display(g,shade,ColourModel.MENU_EXPOSURE),ColourModel.display(bl,shade,ColourModel.MENU_EXPOSURE));
                if(a<0.98f)rgb=lerpCol(img.getRGB(x,y),rgb,a);
                else zbuf[idx]=depth;
                img.setRGB(x,y,rgb);
            }
        }
        return img;
    }
    static float dist2(float[] cam,Tri t){float x=(t.p[0]+t.p[3]+t.p[6])/3-cam[0],y=(t.p[1]+t.p[4]+t.p[7])/3-cam[1],z=(t.p[2]+t.p[5]+t.p[8])/3-cam[2];return x*x+y*y+z*z;}
    static int pack(float r,float g,float b){return 0xFF000000|clamp255(r)<<16|clamp255(g)<<8|clamp255(b);}
    static int clamp255(float v){return Math.max(0,Math.min(255,Math.round(v*255)));}
    static int lerpCol(int a,int b,float t){int r=(int)(((a>>16)&255)*(1-t)+((b>>16)&255)*t),g=(int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t),bl=(int)((a&255)*(1-t)+(b&255)*t);return 0xFF000000|r<<16|g<<8|bl;}
    static float[] sub(float[] a,float[] b){return new float[]{a[0]-b[0],a[1]-b[1],a[2]-b[2]};}
    static float dot(float[] a,float[] b){return a[0]*b[0]+a[1]*b[1]+a[2]*b[2];}
    static float[] cross(float[] a,float[] b){return new float[]{a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]};}
    static float len(float[] a){return (float)Math.sqrt(dot(a,a));}
    static float[] norm(float[] a){float l=len(a);return l<1e-8?new float[]{0,0,1}:new float[]{a[0]/l,a[1]/l,a[2]/l};}
    static void drawInto(BufferedImage dst,BufferedImage src,int x,int y){dst.getGraphics().drawImage(src,x,y,null);}
}
