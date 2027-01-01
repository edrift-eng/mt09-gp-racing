package com.edrift.mt09gp.bike;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Optimised Gen4 model asset: "2025 Yamaha MT-09 SP V4" by VTX,
 * CC BY-NC-SA (Sketchfab), supplied by Justin and converted offline by
 * tools/gen4model/convert.py (decimated to LOD0/1/2, recoloured to
 * factory colourways at draw time, single 2048 texture atlas).
 * Modifications are shared under the same licence; non-commercial use.
 *
 * Binary format MT09G4V1: lodCount, then per LOD groupCount, then per
 * group {groupId u8, transparent u8, vertexCount u32, indexCount u32,
 * vertices, indices}. Vertex = 16 floats: pos3 normal3 uv2 tint3
 * data5 (paintMask, emissive, roughness, metalness, alpha).
 * Paint masks: 0 none, 1 primary, 2 secondary, 3 wheel, 5 fork,
 * 6 tyre (plain matte black, no texture sampling; v1.9.1).
 * Groups are segmented from the source rig joints so steering, fork
 * dive, swingarm squat and wheel spin animate in game.
 * Pure Java (no Android APIs) so headless tests can parse the asset.
 */
public final class Gen4ModelData {
    public static final String ASSET_BIN = "models/gen4_vtx.bin";
    public static final String ASSET_ATLAS = "models/gen4_vtx_atlas.png";
    public static final String ATTRIBUTION =
            "2025 Yamaha MT-09 SP V4 by VTX, CC BY-NC-SA (Sketchfab)";
    public static final int GROUP_BODY = 0;
    public static final int GROUP_STEER = 1;
    public static final int GROUP_FORK = 2;
    public static final int GROUP_WHEEL_F = 3;
    public static final int GROUP_SWINGARM = 4;
    public static final int GROUP_WHEEL_R = 5;
    public static final int VERTEX_FLOATS = 16;
    /** Tyre paint mask: shader renders plain matte black, no atlas. */
    public static final int MASK_TYRE = 6;
    public static final float TYRE_TINT = 0.035f;
    public static final float TYRE_ROUGHNESS = 0.96f;
    /** Registry part IDs for the model-sourced Gen4 build. */
    public static final String[] PART_IDS = {
            "gen4:headlight", "gen4:position-lights", "gen4:tank",
            "gen4:tail", "gen4:subframe", "gen4:exhaust", "gen4:wheels",
            "gen4:forks", "gen4:shock", "gen4:dash", "gen4:engine",
            "gen4:frame", "gen4:swingarm", "gen4:brakes", "gen4:tyres",
            "gen4:seat", "gen4:indicators", "gen4:radiator",
            "gen4:handlebar", "gen4:vtx-model"};

    public static final class Group {
        public int groupId;
        public boolean transparent;
        public float[] vertices;
        public int[] indices;
        public int triangleCount() { return indices.length / 3; }
    }

    /** groups[lod][group] */
    public final Group[][] groups;

    private Gen4ModelData(Group[][] groups) { this.groups = groups; }

    public int triangleCount(int lod) {
        int t = 0;
        for (Group g : groups[lod]) t += g.triangleCount();
        return t;
    }

    /** Bike-local bounds {minX,maxX,minY,maxY,minZ,maxZ}; wheel groups
     *  are axle-local in the asset, offset to their centres here. */
    public float[] bounds(int lod) {
        float[] b = {1e9f, -1e9f, 1e9f, -1e9f, 1e9f, -1e9f};
        for (Group g : groups[lod]) {
            float oy = g.groupId == GROUP_WHEEL_F ? 0.307f
                    : g.groupId == GROUP_WHEEL_R ? 0.321f : 0f;
            float oz = g.groupId == GROUP_WHEEL_F ? -0.72f
                    : g.groupId == GROUP_WHEEL_R ? 0.72f : 0f;
            for (int i = 0; i < g.vertices.length; i += VERTEX_FLOATS) {
                float x = g.vertices[i], y = g.vertices[i + 1] + oy,
                        z = g.vertices[i + 2] + oz;
                b[0] = Math.min(b[0], x); b[1] = Math.max(b[1], x);
                b[2] = Math.min(b[2], y); b[3] = Math.max(b[3], y);
                b[4] = Math.min(b[4], z); b[5] = Math.max(b[5], z);
            }
        }
        return b;
    }

    public static Gen4ModelData parse(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] chunk = new byte[65536];
        int r;
        while ((r = in.read(chunk)) > 0) bos.write(chunk, 0, r);
        ByteBuffer bb = ByteBuffer.wrap(bos.toByteArray())
                .order(ByteOrder.LITTLE_ENDIAN);
        byte[] magic = new byte[8];
        bb.get(magic);
        if (!"MT09G4V1".equals(new String(magic, "UTF-8")))
            throw new IOException("bad Gen4 model magic");
        int lods = bb.getInt();
        if (lods < 1 || lods > 4) throw new IOException("bad lod count " + lods);
        Group[][] groups = new Group[lods][];
        for (int lod = 0; lod < lods; lod++) {
            int count = bb.getInt();
            if (count < 1 || count > 64)
                throw new IOException("bad group count " + count);
            groups[lod] = new Group[count];
            for (int i = 0; i < count; i++) {
                Group g = new Group();
                g.groupId = bb.get() & 0xFF;
                g.transparent = (bb.get() & 0xFF) != 0;
                int vc = bb.getInt();
                int ic = bb.getInt();
                if (vc <= 0 || vc > 400000 || ic <= 0 || ic > 1200000)
                    throw new IOException("bad group size " + vc + "/" + ic);
                g.vertices = new float[vc * VERTEX_FLOATS];
                bb.asFloatBuffer().get(g.vertices);
                bb.position(bb.position() + g.vertices.length * 4);
                g.indices = new int[ic];
                bb.asIntBuffer().get(g.indices);
                bb.position(bb.position() + ic * 4);
                for (int idx : g.indices)
                    if (idx < 0 || idx >= vc)
                        throw new IOException("index out of range");
                groups[lod][i] = g;
            }
        }
        return new Gen4ModelData(groups);
    }
}
