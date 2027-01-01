package com.edrift.mt09gp.bike;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * Procedural mesh construction helpers. Package-private; the public API is
 * {@link BikeFactory}. Pure Java 8, no Android APIs.
 *
 * Conventions: +X right, +Y up, -Z forward. All primitives are wound
 * counter-clockwise seen from outside, so back-face culling is safe.
 * Angles are in degrees. Colours are ARGB ints (alpha 0 is treated as opaque).
 */
final class MeshBuilder {

    private float[] verts;
    private int vertFloats;
    /** Per-vertex material code encoded in UV.y (0 = shader default). */
    private int material;

    void setMaterial(int material) {
        this.material = material;
    }
    private int[] idx;
    private int idxCount;

    MeshBuilder(int vertexCapacity, int indexCapacity) {
        verts = new float[Math.max(12, vertexCapacity * 12)];
        idx = new int[Math.max(3, indexCapacity)];
    }

    MeshData build() {
        return new MeshData(Arrays.copyOf(verts, vertFloats),
                Arrays.copyOf(idx, idxCount));
    }

    int triangleCount() {
        return idxCount / 3;
    }

    /**
     * Append another mesh uniformly scaled about an anchor point.
     * Uniform scale leaves normals, colours, UVs (incl. material
     * codes) and winding untouched; only positions move.
     */
    void appendScaled(MeshData m, float ax, float ay, float az,
                      float scale) {
        int base = vertFloats / 12;
        int need = vertFloats + m.vertices.length;
        if (need > verts.length)
            verts = Arrays.copyOf(verts,
                    Math.max(need, verts.length * 2));
        for (int i = 0; i < m.vertices.length; i += 12) {
            verts[vertFloats++] = ax + (m.vertices[i] - ax) * scale;
            verts[vertFloats++] = ay + (m.vertices[i + 1] - ay) * scale;
            verts[vertFloats++] = az + (m.vertices[i + 2] - az) * scale;
            for (int k = 3; k < 12; k++)
                verts[vertFloats++] = m.vertices[i + k];
        }
        int needIdx = idxCount + m.indices.length;
        if (needIdx > idx.length)
            idx = Arrays.copyOf(idx, Math.max(needIdx, idx.length * 2));
        for (int i = 0; i < m.indices.length; i++)
            idx[idxCount++] = base + m.indices[i];
    }

    /**
     * Append another mesh scaled per-axis about an anchor point.
     * Normals are inverse-scaled and renormalised so lighting
     * stays correct under a non-uniform squash; colours, UVs
     * (incl. material codes) and winding are untouched.
     */
    void appendScaledXYZ(MeshData m, float ax, float ay, float az,
                         float sx, float sy, float sz) {
        int base = vertFloats / 12;
        int need = vertFloats + m.vertices.length;
        if (need > verts.length)
            verts = Arrays.copyOf(verts,
                    Math.max(need, verts.length * 2));
        for (int i = 0; i < m.vertices.length; i += 12) {
            verts[vertFloats++] = ax + (m.vertices[i] - ax) * sx;
            verts[vertFloats++] = ay + (m.vertices[i + 1] - ay) * sy;
            verts[vertFloats++] = az + (m.vertices[i + 2] - az) * sz;
            float nx = m.vertices[i + 3] / sx;
            float ny = m.vertices[i + 4] / sy;
            float nz = m.vertices[i + 5] / sz;
            float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (nl < 1e-8f) { nx = 0f; ny = 1f; nz = 0f; nl = 1f; }
            verts[vertFloats++] = nx / nl;
            verts[vertFloats++] = ny / nl;
            verts[vertFloats++] = nz / nl;
            for (int k = 6; k < 12; k++)
                verts[vertFloats++] = m.vertices[i + k];
        }
        int needIdx = idxCount + m.indices.length;
        if (needIdx > idx.length)
            idx = Arrays.copyOf(idx, Math.max(needIdx, idx.length * 2));
        for (int i = 0; i < m.indices.length; i++)
            idx[idxCount++] = base + m.indices[i];
    }

    // ---------------------------------------------------------------- colour

    static int withAlpha(int argb, int alpha) {
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }

    /** Multiply RGB by f (clamped), keep alpha. */
    static int shade(int argb, float f) {
        int a = argb & 0xFF000000;
        int r = clamp255((int) (((argb >> 16) & 0xFF) * f));
        int g = clamp255((int) (((argb >> 8) & 0xFF) * f));
        int b = clamp255((int) ((argb & 0xFF) * f));
        return a | (r << 16) | (g << 8) | b;
    }

    static int mix(int c1, int c2, float t) {
        int a = (int) (alphaOf(c1) + (alphaOf(c2) - alphaOf(c1)) * t);
        int r = (int) (((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
        int g = (int) (((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
        int b = (int) ((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
        return (clamp255(a) << 24) | (clamp255(r) << 16) | (clamp255(g) << 8) | clamp255(b);
    }

    private static int alphaOf(int argb) {
        int a = (argb >>> 24) & 0xFF;
        return a == 0 ? 255 : a;
    }

    private static int clamp255(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    // ------------------------------------------------------------- raw output

    int vertex(float x, float y, float z, float nx, float ny, float nz,
               int argb, float u, float v) {
        if (vertFloats + 12 > verts.length) {
            verts = Arrays.copyOf(verts, verts.length * 2);
        }
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1e-8f) {
            nx = 0f; ny = 1f; nz = 0f; nl = 1f;
        }
        int o = vertFloats;
        verts[o] = x; verts[o + 1] = y; verts[o + 2] = z;
        verts[o + 3] = nx / nl; verts[o + 4] = ny / nl; verts[o + 5] = nz / nl;
        verts[o + 6] = ((argb >> 16) & 0xFF) / 255f;
        verts[o + 7] = ((argb >> 8) & 0xFF) / 255f;
        verts[o + 8] = (argb & 0xFF) / 255f;
        verts[o + 9] = alphaOf(argb) / 255f;
        verts[o + 10] = u;
        verts[o + 11] = material > 0
                ? material + Math.max(0f, Math.min(1f, v)) * 0.01f : v;
        vertFloats += 12;
        return o / 12;
    }

    void tri(int a, int b, int c) {
        if (idxCount + 3 > idx.length) {
            idx = Arrays.copyOf(idx, idx.length * 2);
        }
        idx[idxCount++] = a;
        idx[idxCount++] = b;
        idx[idxCount++] = c;
    }

    /** Quad a-b-c-d in order around the face. */
    void quad(int a, int b, int c, int d) {
        tri(a, b, c);
        tri(a, c, d);
    }

    // ------------------------------------------------------------------ math

    private static float rad(float deg) {
        return (float) (deg * Math.PI / 180.0);
    }

    /** Rotation matrix R = Ry(yaw) * Rx(pitch) * Rz(roll), row-major 3x3. */
    private static float[] rot(float yawDeg, float pitchDeg, float rollDeg) {
        float cy = (float) Math.cos(rad(yawDeg)), sy = (float) Math.sin(rad(yawDeg));
        float cx = (float) Math.cos(rad(pitchDeg)), sx = (float) Math.sin(rad(pitchDeg));
        float cz = (float) Math.cos(rad(rollDeg)), sz = (float) Math.sin(rad(rollDeg));
        // Rx * Rz
        float[] m = new float[]{
                cz, -sz, 0f,
                cx * sz, cx * cz, -sx,
                sx * sz, sx * cz, cx};
        // Ry * (Rx * Rz)
        return new float[]{
                cy * m[0] + sy * m[6], cy * m[1] + sy * m[7], cy * m[2] + sy * m[8],
                m[3], m[4], m[5],
                -sy * m[0] + cy * m[6], -sy * m[1] + cy * m[7], -sy * m[2] + cy * m[8]};
    }

    private static float[] xform(float[] m, float x, float y, float z) {
        return new float[]{
                m[0] * x + m[1] * y + m[2] * z,
                m[3] * x + m[4] * y + m[5] * z,
                m[6] * x + m[7] * y + m[8] * z};
    }

    private static float[] norm3(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        if (l < 1e-8f) return new float[]{0f, 1f, 0f};
        return new float[]{x / l, y / l, z / l};
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1],
                a[2] * b[0] - a[0] * b[2],
                a[0] * b[1] - a[1] * b[0]};
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    /** Signed power: keeps the sign, |v|^e. e < 1 makes a superellipse boxier. */
    private static float spow(float v, float e) {
        float a = (float) Math.pow(Math.abs(v), e);
        return v < 0f ? -a : a;
    }

    // ------------------------------------------------------------------- box

    void box(float cx, float cy, float cz, float sx, float sy, float sz, int argb) {
        boxRot(cx, cy, cz, sx, sy, sz, 0f, 0f, 0f, argb);
    }

    /** Oriented box; sizes are full extents, angles in degrees. */
    void boxRot(float cx, float cy, float cz, float sx, float sy, float sz,
                float yaw, float pitch, float roll, int argb) {
        float[] m = rot(yaw, pitch, roll);
        float[][] axis = new float[][]{
                {m[0], m[3], m[6]}, {m[1], m[4], m[7]}, {m[2], m[5], m[8]}};
        float[] half = new float[]{sx * 0.5f, sy * 0.5f, sz * 0.5f};
        // For each face, uAxis x vAxis == outward normal axis (with signs).
        int[] nAxis = {0, 0, 1, 1, 2, 2};
        int[] nSign = {1, -1, 1, -1, 1, -1};
        int[] uAxis = {1, 2, 2, 0, 0, 1};
        int[] vAxis = {2, 1, 0, 2, 1, 0};
        float[][] corner = {{-1f, -1f}, {1f, -1f}, {1f, 1f}, {-1f, 1f}};
        float[][] uv = {{0f, 0f}, {1f, 0f}, {1f, 1f}, {0f, 1f}};
        for (int f = 0; f < 6; f++) {
            float[] n = axis[nAxis[f]];
            float[] u = axis[uAxis[f]];
            float[] v = axis[vAxis[f]];
            float ns = nSign[f];
            int[] vi = new int[4];
            for (int k = 0; k < 4; k++) {
                float px = cx + ns * half[nAxis[f]] * n[0]
                        + corner[k][0] * half[uAxis[f]] * u[0]
                        + corner[k][1] * half[vAxis[f]] * v[0];
                float py = cy + ns * half[nAxis[f]] * n[1]
                        + corner[k][0] * half[uAxis[f]] * u[1]
                        + corner[k][1] * half[vAxis[f]] * v[1];
                float pz = cz + ns * half[nAxis[f]] * n[2]
                        + corner[k][0] * half[uAxis[f]] * u[2]
                        + corner[k][1] * half[vAxis[f]] * v[2];
                vi[k] = vertex(px, py, pz, ns * n[0], ns * n[1], ns * n[2],
                        argb, uv[k][0], uv[k][1]);
            }
            quad(vi[0], vi[1], vi[2], vi[3]);
        }
    }

    // -------------------------------------------------------------- ellipsoid

    void ellipsoid(float cx, float cy, float cz, float rx, float ry, float rz,
                   float yaw, float pitch, float roll, int argb, int seg, int rings) {
        ellipsoidPatch(cx, cy, cz, rx, ry, rz, yaw, pitch, roll, argb,
                0f, 180f, 0f, 360f, seg, rings);
    }

    /**
     * Ellipsoid (or a patch of one, e.g. a visor). phi is polar angle from +Y,
     * theta azimuth where local x = rx*sin(phi)*cos(theta),
     * z = rz*sin(phi)*sin(theta); theta = -90 faces forward (-Z).
     */
    void ellipsoidPatch(float cx, float cy, float cz, float rx, float ry, float rz,
                        float yaw, float pitch, float roll, int argb,
                        float phi0, float phi1, float theta0, float theta1,
                        int seg, int rings) {
        seg = Math.max(3, seg);
        rings = Math.max(2, rings);
        float[] m = rot(yaw, pitch, roll);
        int[][] grid = new int[rings + 1][seg + 1];
        for (int i = 0; i <= rings; i++) {
            float phi = rad(phi0 + (phi1 - phi0) * i / rings);
            float sp = (float) Math.sin(phi), cp = (float) Math.cos(phi);
            for (int j = 0; j <= seg; j++) {
                float th = rad(theta0 + (theta1 - theta0) * j / seg);
                float lx = rx * sp * (float) Math.cos(th);
                float ly = ry * cp;
                float lz = rz * sp * (float) Math.sin(th);
                float[] p = xform(m, lx, ly, lz);
                float[] n = xform(m, lx / Math.max(1e-5f, rx * rx),
                        ly / Math.max(1e-5f, ry * ry),
                        lz / Math.max(1e-5f, rz * rz));
                grid[i][j] = vertex(cx + p[0], cy + p[1], cz + p[2],
                        n[0], n[1], n[2], argb,
                        (float) j / seg, (float) i / rings);
            }
        }
        for (int i = 0; i < rings; i++) {
            for (int j = 0; j < seg; j++) {
                quad(grid[i][j], grid[i][j + 1], grid[i + 1][j + 1], grid[i + 1][j]);
            }
        }
    }

    // ----------------------------------------------------------------- loft Z

    /**
     * Loft of superellipse cross-sections along Z (tank, seat, silencer...).
     * Each section row: {z, centreX, centreY, halfWidth, halfHeight}.
     * exponent 1 = ellipse, ~0.65 = flatter top/sides. Sections should be
     * ordered front (-Z) to rear (+Z).
     */
    void loftZ(float[][] sec, int argb, int radial, float exponent,
               boolean capFront, boolean capRear) {
        radial = Math.max(6, radial);
        int n = sec.length;
        int[][] grid = new int[n][radial + 1];
        for (int i = 0; i < n; i++) {
            float z = sec[i][0], cx = sec[i][1], cy = sec[i][2];
            float hw = Math.max(0.001f, sec[i][3]);
            float hh = Math.max(0.001f, sec[i][4]);
            // Taper slope, for a slightly better normal.
            int ip = Math.max(0, i - 1), in = Math.min(n - 1, i + 1);
            float dz = Math.max(1e-4f, sec[in][0] - sec[ip][0]);
            float dhw = (sec[in][3] - sec[ip][3]) / dz;
            float dhh = (sec[in][4] - sec[ip][4]) / dz;
            for (int j = 0; j <= radial; j++) {
                float th = (float) (2.0 * Math.PI * j / radial);
                float c = (float) Math.cos(th), s = (float) Math.sin(th);
                float px = cx + hw * spow(c, exponent);
                float py = cy + hh * spow(s, exponent);
                float nz = -(c * c * dhw + s * s * dhh);
                grid[i][j] = vertex(px, py, z, c, s, nz, argb,
                        (float) j / radial, n == 1 ? 0f : (float) i / (n - 1));
            }
        }
        for (int i = 0; i < n - 1; i++) {
            for (int j = 0; j < radial; j++) {
                quad(grid[i][j], grid[i][j + 1], grid[i + 1][j + 1], grid[i + 1][j]);
            }
        }
        if (capFront) capLoft(sec[0], radial, exponent, argb, -1f);
        if (capRear) capLoft(sec[n - 1], radial, exponent, argb, 1f);
    }

    private void capLoft(float[] sec, int radial, float exponent, int argb, float dirZ) {
        int centre = vertex(sec[1], sec[2], sec[0], 0f, 0f, dirZ, argb, 0.5f, 0.5f);
        int[] ring = new int[radial + 1];
        for (int j = 0; j <= radial; j++) {
            float th = (float) (2.0 * Math.PI * j / radial);
            float px = sec[1] + sec[3] * spow((float) Math.cos(th), exponent);
            float py = sec[2] + sec[4] * spow((float) Math.sin(th), exponent);
            ring[j] = vertex(px, py, sec[0], 0f, 0f, dirZ, argb,
                    0.5f + 0.5f * (float) Math.cos(th),
                    0.5f + 0.5f * (float) Math.sin(th));
        }
        for (int j = 0; j < radial; j++) {
            if (dirZ < 0f) tri(centre, ring[j + 1], ring[j]);
            else tri(centre, ring[j], ring[j + 1]);
        }
    }

    // ------------------------------------------------------- cylinder and tube

    void cylinderBetween(float x1, float y1, float z1, float x2, float y2, float z2,
                         float r1, float r2, int argb, int seg, boolean capped) {
        tubeR(new float[][]{{x1, y1, z1}, {x2, y2, z2}},
                new float[]{r1, r2}, argb, seg, capped);
    }

    void tube(float[][] pts, float radius, int argb, int seg) {
        float[] radii = new float[pts.length];
        Arrays.fill(radii, radius);
        tubeR(pts, radii, argb, seg, true);
    }

    /**
     * Swept tube along a polyline with a radius per point (headers, bars,
     * limbs, stalks). Frames are parallel-transported along the path.
     */
    void tubeR(float[][] pts, float[] radii, int argb, int seg, boolean capped) {
        seg = Math.max(4, seg);
        int n = pts.length;
        if (n < 2) return;
        float[][] tang = new float[n][];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
            tang[i] = norm3(pts[b][0] - pts[a][0], pts[b][1] - pts[a][1],
                    pts[b][2] - pts[a][2]);
        }
        float[] ref = Math.abs(tang[0][1]) < 0.9f
                ? new float[]{0f, 1f, 0f} : new float[]{1f, 0f, 0f};
        float[] u = norm3(cross(tang[0], ref)[0], cross(tang[0], ref)[1],
                cross(tang[0], ref)[2]);
        int[][] grid = new int[n][seg + 1];
        float[][] ringPos = new float[n][];
        for (int i = 0; i < n; i++) {
            float[] t = tang[i];
            float d = dot(u, t);
            u = norm3(u[0] - d * t[0], u[1] - d * t[1], u[2] - d * t[2]);
            float[] v = cross(t, u); // u x v == t, which fixes the winding
            ringPos[i] = new float[(seg + 1) * 3];
            for (int j = 0; j <= seg; j++) {
                float th = (float) (2.0 * Math.PI * j / seg);
                float c = (float) Math.cos(th), s = (float) Math.sin(th);
                float nx = c * u[0] + s * v[0];
                float ny = c * u[1] + s * v[1];
                float nz = c * u[2] + s * v[2];
                float px = pts[i][0] + radii[i] * nx;
                float py = pts[i][1] + radii[i] * ny;
                float pz = pts[i][2] + radii[i] * nz;
                ringPos[i][j * 3] = px;
                ringPos[i][j * 3 + 1] = py;
                ringPos[i][j * 3 + 2] = pz;
                grid[i][j] = vertex(px, py, pz, nx, ny, nz, argb,
                        (float) j / seg, n == 1 ? 0f : (float) i / (n - 1));
            }
        }
        for (int i = 0; i < n - 1; i++) {
            for (int j = 0; j < seg; j++) {
                quad(grid[i][j], grid[i][j + 1], grid[i + 1][j + 1], grid[i + 1][j]);
            }
        }
        if (capped) {
            capTube(pts[0], ringPos[0], seg, tang[0], -1f, argb);
            capTube(pts[n - 1], ringPos[n - 1], seg, tang[n - 1], 1f, argb);
        }
    }

    private void capTube(float[] centre, float[] ring, int seg, float[] tang,
                         float dir, int argb) {
        float nx = dir * tang[0], ny = dir * tang[1], nz = dir * tang[2];
        int c = vertex(centre[0], centre[1], centre[2], nx, ny, nz, argb, 0.5f, 0.5f);
        int[] rv = new int[seg + 1];
        for (int j = 0; j <= seg; j++) {
            rv[j] = vertex(ring[j * 3], ring[j * 3 + 1], ring[j * 3 + 2],
                    nx, ny, nz, argb, 0.5f, 0.5f);
        }
        for (int j = 0; j < seg; j++) {
            if (dir < 0f) tri(c, rv[j + 1], rv[j]);
            else tri(c, rv[j], rv[j + 1]);
        }
    }

    // ---------------------------------------------------------------- lathe X

    /**
     * Surface of revolution about the X axis (tyre, rim, brake disc).
     * Profile rows are {x, radius}, ordered left bead -> right bead over the
     * tread, or around a closed cross-section when closedProfile is true.
     * Centre of revolution is (any x, cy, cz).
     */
    void latheX(float[][] profile, float cy, float cz, int argb, int seg,
                boolean closedProfile) {
        seg = Math.max(8, seg);
        int n = profile.length;
        int rows = n;
        int[][] grid = new int[rows][seg + 1];
        for (int i = 0; i < rows; i++) {
            int ip = closedProfile ? (i - 1 + n) % n : Math.max(0, i - 1);
            int in = closedProfile ? (i + 1) % n : Math.min(n - 1, i + 1);
            float dx = profile[in][0] - profile[ip][0];
            float dr = profile[in][1] - profile[ip][1];
            float len = (float) Math.sqrt(dx * dx + dr * dr);
            if (len < 1e-8f) { dx = 1f; dr = 0f; len = 1f; }
            float nx = -dr / len;
            float nr = dx / len;
            for (int j = 0; j <= seg; j++) {
                float th = (float) (2.0 * Math.PI * j / seg);
                float c = (float) Math.cos(th), s = (float) Math.sin(th);
                float r = profile[i][1];
                grid[i][j] = vertex(profile[i][0], cy + r * c, cz + r * s,
                        nx, nr * c, nr * s, argb,
                        (float) j / seg, n == 1 ? 0f : (float) i / (n - 1));
            }
        }
        int spans = closedProfile ? n : n - 1;
        for (int i = 0; i < spans; i++) {
            int i2 = (i + 1) % n;
            for (int j = 0; j < seg; j++) {
                quad(grid[i][j], grid[i][j + 1], grid[i2][j + 1], grid[i2][j]);
            }
        }
    }

    // --------------------------------------------------------------- extrusion

    /**
     * Extrude a side-profile polygon (rows {z, y}) across X: frame spars,
     * swingarm, side panels. Polygon may be concave (ear-clipped).
     */
    void extrudeZY(float[][] ptsZY, float xCentre, float thickness, int argb) {
        float[][] p = ensureCcw(ptsZY);
        int n = p.length;
        float xl = xCentre - thickness * 0.5f;
        float xr = xCentre + thickness * 0.5f;
        int[] left = new int[n];
        int[] right = new int[n];
        for (int i = 0; i < n; i++) {
            left[i] = vertex(xl, p[i][1], p[i][0], -1f, 0f, 0f, argb,
                    p[i][0] + 0.5f, p[i][1]);
            right[i] = vertex(xr, p[i][1], p[i][0], 1f, 0f, 0f, argb,
                    p[i][0] + 0.5f, p[i][1]);
        }
        int[] tris = triangulate(p);
        for (int i = 0; i < tris.length; i += 3) {
            tri(left[tris[i]], left[tris[i + 1]], left[tris[i + 2]]);
            tri(right[tris[i]], right[tris[i + 2]], right[tris[i + 1]]);
        }
        for (int i = 0; i < n; i++) {
            int k = (i + 1) % n;
            float dz = p[k][0] - p[i][0];
            float dy = p[k][1] - p[i][1];
            // Outward edge normal in (z, y) for a CCW polygon is (dy, -dz).
            float nz = dy, ny = -dz;
            int a = vertex(xl, p[i][1], p[i][0], 0f, ny, nz, argb, 0f, 0f);
            int b = vertex(xr, p[i][1], p[i][0], 0f, ny, nz, argb, 1f, 0f);
            int c = vertex(xr, p[k][1], p[k][0], 0f, ny, nz, argb, 1f, 1f);
            int d = vertex(xl, p[k][1], p[k][0], 0f, ny, nz, argb, 0f, 1f);
            quad(a, b, c, d);
        }
    }

    /**
     * Extrude a front/rear-facing polygon (rows {x, y}) across Z: mirror
     * heads, tail-light lenses, number plate.
     */
    void extrudeXY(float[][] ptsXY, float zCentre, float thickness, int argb) {
        float[][] p = ensureCcw(ptsXY);
        int n = p.length;
        float zf = zCentre - thickness * 0.5f;
        float zb = zCentre + thickness * 0.5f;
        int[] front = new int[n];
        int[] back = new int[n];
        for (int i = 0; i < n; i++) {
            front[i] = vertex(p[i][0], p[i][1], zf, 0f, 0f, -1f, argb,
                    p[i][0] + 0.5f, p[i][1]);
            back[i] = vertex(p[i][0], p[i][1], zb, 0f, 0f, 1f, argb,
                    p[i][0] + 0.5f, p[i][1]);
        }
        int[] tris = triangulate(p);
        for (int i = 0; i < tris.length; i += 3) {
            tri(front[tris[i]], front[tris[i + 2]], front[tris[i + 1]]);
            tri(back[tris[i]], back[tris[i + 1]], back[tris[i + 2]]);
        }
        for (int i = 0; i < n; i++) {
            int k = (i + 1) % n;
            float dx = p[k][0] - p[i][0];
            float dy = p[k][1] - p[i][1];
            float nx = dy, ny = -dx;
            int a = vertex(p[i][0], p[i][1], zf, nx, ny, 0f, argb, 0f, 0f);
            int b = vertex(p[k][0], p[k][1], zf, nx, ny, 0f, argb, 1f, 0f);
            int c = vertex(p[k][0], p[k][1], zb, nx, ny, 0f, argb, 1f, 1f);
            int d = vertex(p[i][0], p[i][1], zb, nx, ny, 0f, argb, 0f, 1f);
            quad(a, b, c, d);
        }
    }

    private static float[][] ensureCcw(float[][] pts) {
        float area2 = 0f;
        for (int i = 0; i < pts.length; i++) {
            float[] a = pts[i];
            float[] b = pts[(i + 1) % pts.length];
            area2 += a[0] * b[1] - b[0] * a[1];
        }
        float[][] p = new float[pts.length][];
        for (int i = 0; i < pts.length; i++) {
            int src = area2 >= 0f ? i : pts.length - 1 - i;
            p[i] = new float[]{pts[src][0], pts[src][1]};
        }
        return p;
    }

    /** Ear-clipping triangulation of a CCW simple polygon. */
    private static int[] triangulate(float[][] p) {
        int n = p.length;
        ArrayList<Integer> rem = new ArrayList<Integer>();
        for (int i = 0; i < n; i++) rem.add(i);
        ArrayList<Integer> out = new ArrayList<Integer>();
        int guard = 0;
        while (rem.size() > 3 && guard++ < n * n * 4) {
            boolean clipped = false;
            for (int i = 0; i < rem.size(); i++) {
                int ia = rem.get((i + rem.size() - 1) % rem.size());
                int ib = rem.get(i);
                int ic = rem.get((i + 1) % rem.size());
                if (cross2(p[ia], p[ib], p[ic]) <= 1e-9f) continue; // reflex
                boolean ear = true;
                for (int j = 0; j < rem.size(); j++) {
                    int ip = rem.get(j);
                    if (ip == ia || ip == ib || ip == ic) continue;
                    if (inTri(p[ip], p[ia], p[ib], p[ic])) { ear = false; break; }
                }
                if (ear) {
                    out.add(ia); out.add(ib); out.add(ic);
                    rem.remove(i);
                    clipped = true;
                    break;
                }
            }
            if (!clipped) break;
        }
        if (rem.size() == 3) {
            out.add(rem.get(0)); out.add(rem.get(1)); out.add(rem.get(2));
        } else {
            // Fallback fan (degenerate input); better than emitting nothing.
            out.clear();
            for (int i = 1; i + 1 < n; i++) {
                out.add(0); out.add(i); out.add(i + 1);
            }
        }
        int[] tris = new int[out.size()];
        for (int i = 0; i < out.size(); i++) tris[i] = out.get(i);
        return tris;
    }

    private static float cross2(float[] a, float[] b, float[] c) {
        return (b[0] - a[0]) * (c[1] - b[1]) - (b[1] - a[1]) * (c[0] - b[0]);
    }

    private static boolean inTri(float[] p, float[] a, float[] b, float[] c) {
        float d1 = cross2(a, b, p);
        float d2 = cross2(b, c, p);
        float d3 = cross2(c, a, p);
        return d1 > 1e-9f && d2 > 1e-9f && d3 > 1e-9f;
    }


    // ------------------------------------------------------- sculpted meshes

    /**
     * Catmull-Rom subdivided loft: the control sections describe the
     * silhouette (tank, seat, tail, silencer, shroud) and the interpolated
     * sections remove the faceted breaks between them. Section rows are
     * {z, centreX, centreY, halfWidth, halfHeight}, front to rear.
     */
    void subdividedLoftZ(float[][] sec, int argb, int radial, float exponent,
                         int subdivisions, boolean capFront, boolean capRear) {
        if (sec.length < 3 || subdivisions <= 1) {
            loftZ(sec, argb, radial, exponent, capFront, capRear);
            return;
        }
        int spans = sec.length - 1;
        float[][] out = new float[spans * subdivisions + 1][5];
        for (int i = 0; i < spans; i++) {
            float[] p0 = sec[Math.max(0, i - 1)];
            float[] p1 = sec[i];
            float[] p2 = sec[i + 1];
            float[] p3 = sec[Math.min(sec.length - 1, i + 2)];
            for (int k = 0; k < subdivisions; k++) {
                float t = (float) k / subdivisions;
                float t2 = t * t, t3 = t2 * t;
                int o = i * subdivisions + k;
                out[o][0] = p1[0] + (p2[0] - p1[0]) * t;
                for (int c = 1; c < 5; c++) {
                    float v = 0.5f * ((2f * p1[c])
                            + (-p0[c] + p2[c]) * t
                            + (2f * p0[c] - 5f * p1[c] + 4f * p2[c] - p3[c]) * t2
                            + (-p0[c] + 3f * p1[c] - 3f * p2[c] + p3[c]) * t3);
                    out[o][c] = c >= 3 ? Math.max(0.001f, v) : v;
                }
            }
        }
        out[out.length - 1] = sec[sec.length - 1].clone();
        loftZ(out, argb, radial, exponent, capFront, capRear);
    }

    /**
     * Rounded box (superellipsoid): cast engine cases, calipers, switchgear
     * and other parts that should not read as sharp primitives. exponent
     * ~0.5 is boxy with soft corners, 1 is an ellipsoid.
     */
    void roundedBoxRot(float cx, float cy, float cz,
                       float sx, float sy, float sz,
                       float yaw, float pitch, float roll,
                       int argb, int seg, int rings, float exponent) {
        seg = Math.max(6, seg);
        rings = Math.max(4, rings);
        float[] m = rot(yaw, pitch, roll);
        float rx = sx * 0.5f, ry = sy * 0.5f, rz = sz * 0.5f;
        int[][] grid = new int[rings + 1][seg + 1];
        for (int i = 0; i <= rings; i++) {
            float phi = (float) (Math.PI * i / rings);
            float sp = (float) Math.sin(phi), cp = (float) Math.cos(phi);
            for (int j = 0; j <= seg; j++) {
                float th = (float) (2.0 * Math.PI * j / seg);
                float lx = rx * spow(sp * (float) Math.cos(th), exponent);
                float ly = ry * spow(cp, exponent);
                float lz = rz * spow(sp * (float) Math.sin(th), exponent);
                float[] p = xform(m, lx, ly, lz);
                float[] n = xform(m, lx / Math.max(1e-5f, rx * rx),
                        ly / Math.max(1e-5f, ry * ry),
                        lz / Math.max(1e-5f, rz * rz));
                grid[i][j] = vertex(cx + p[0], cy + p[1], cz + p[2],
                        n[0], n[1], n[2], argb,
                        (float) j / seg, (float) i / rings);
            }
        }
        for (int i = 0; i < rings; i++)
            for (int j = 0; j < seg; j++)
                quad(grid[i][j], grid[i][j + 1], grid[i + 1][j + 1], grid[i + 1][j]);
    }

    private static float[][] scaledPolygon(float[][] p, float scale) {
        float cx = 0f, cy = 0f;
        for (float[] q : p) { cx += q[0]; cy += q[1]; }
        cx /= p.length; cy /= p.length;
        float[][] out = new float[p.length][2];
        for (int i = 0; i < p.length; i++) {
            out[i][0] = cx + (p[i][0] - cx) * scale;
            out[i][1] = cy + (p[i][1] - cy) * scale;
        }
        return out;
    }

    /**
     * Side-profile extrusion with bevelled outer faces (frame spars,
     * swingarm, tail panels): five layers, full profile in the middle and
     * inset profiles at the faces, so edges catch light instead of ending
     * in a knife-sharp primitive corner.
     */
    void bevelledExtrudeZY(float[][] ptsZY, float xCentre, float thickness,
                           float bevel, int argb) {
        float[][] p = ensureCcw(ptsZY);
        int n = p.length;
        float[] offs = {-0.5f, -0.30f, 0f, 0.30f, 0.5f};
        float[] scales = {1f - bevel, 1f - bevel * 0.35f, 1f,
                1f - bevel * 0.35f, 1f - bevel};
        int[][] layer = new int[offs.length][n];
        for (int l = 0; l < offs.length; l++) {
            float[][] q = scaledPolygon(p, scales[l]);
            float x = xCentre + offs[l] * thickness;
            float nx = l == 0 ? -1f : (l == offs.length - 1 ? 1f : 0f);
            for (int i = 0; i < n; i++)
                layer[l][i] = vertex(x, q[i][1], q[i][0], nx, 0f, 0f, argb,
                        q[i][0] + 0.5f, q[i][1]);
        }
        int[] tris = triangulate(scaledPolygon(p, scales[0]));
        for (int i = 0; i < tris.length; i += 3) {
            tri(layer[0][tris[i]], layer[0][tris[i + 1]], layer[0][tris[i + 2]]);
            int last = offs.length - 1;
            tri(layer[last][tris[i]], layer[last][tris[i + 2]], layer[last][tris[i + 1]]);
        }
        for (int l = 0; l + 1 < offs.length; l++) {
            for (int i = 0; i < n; i++) {
                int k = (i + 1) % n;
                float dz = p[k][0] - p[i][0];
                float dy = p[k][1] - p[i][1];
                int a = vertex(xCentre + offs[l] * thickness,
                        scaledPolygon(p, scales[l])[i][1],
                        scaledPolygon(p, scales[l])[i][0], 0f, -dz, dy, argb, 0f, 0f);
                int b = vertex(xCentre + offs[l + 1] * thickness,
                        scaledPolygon(p, scales[l + 1])[i][1],
                        scaledPolygon(p, scales[l + 1])[i][0], 0f, -dz, dy, argb, 1f, 0f);
                int c = vertex(xCentre + offs[l + 1] * thickness,
                        scaledPolygon(p, scales[l + 1])[k][1],
                        scaledPolygon(p, scales[l + 1])[k][0], 0f, -dz, dy, argb, 1f, 1f);
                int d = vertex(xCentre + offs[l] * thickness,
                        scaledPolygon(p, scales[l])[k][1],
                        scaledPolygon(p, scales[l])[k][0], 0f, -dz, dy, argb, 0f, 1f);
                quad(a, b, c, d);
            }
        }
    }

    /** Front/rear-facing bevelled extrusion (headlight cowls, mirrors). */
    void bevelledExtrudeXY(float[][] ptsXY, float zCentre, float thickness,
                           float bevel, int argb) {
        float[][] p = ensureCcw(ptsXY);
        int n = p.length;
        float[] offs = {-0.5f, -0.30f, 0f, 0.30f, 0.5f};
        float[] scales = {1f - bevel, 1f - bevel * 0.35f, 1f,
                1f - bevel * 0.35f, 1f - bevel};
        float[][][] polys = new float[offs.length][][];
        int[][] layer = new int[offs.length][n];
        for (int l = 0; l < offs.length; l++) {
            polys[l] = scaledPolygon(p, scales[l]);
            float z = zCentre + offs[l] * thickness;
            float nz = l == 0 ? -1f : (l == offs.length - 1 ? 1f : 0f);
            for (int i = 0; i < n; i++)
                layer[l][i] = vertex(polys[l][i][0], polys[l][i][1], z,
                        0f, 0f, nz, argb, polys[l][i][0] + 0.5f, polys[l][i][1]);
        }
        int[] tris = triangulate(polys[0]);
        for (int i = 0; i < tris.length; i += 3) {
            tri(layer[0][tris[i]], layer[0][tris[i + 2]], layer[0][tris[i + 1]]);
            int last = offs.length - 1;
            tri(layer[last][tris[i]], layer[last][tris[i + 1]], layer[last][tris[i + 2]]);
        }
        for (int l = 0; l + 1 < offs.length; l++) {
            for (int i = 0; i < n; i++) {
                int k = (i + 1) % n;
                float dx = p[k][0] - p[i][0];
                float dy = p[k][1] - p[i][1];
                int a = vertex(polys[l][i][0], polys[l][i][1],
                        zCentre + offs[l] * thickness, dy, -dx, 0f, argb, 0f, 0f);
                int b = vertex(polys[l][k][0], polys[l][k][1],
                        zCentre + offs[l] * thickness, dy, -dx, 0f, argb, 1f, 0f);
                int c = vertex(polys[l + 1][k][0], polys[l + 1][k][1],
                        zCentre + offs[l + 1] * thickness, dy, -dx, 0f, argb, 1f, 1f);
                int d = vertex(polys[l + 1][i][0], polys[l + 1][i][1],
                        zCentre + offs[l + 1] * thickness, dy, -dx, 0f, argb, 0f, 1f);
                quad(a, b, c, d);
            }
        }
    }

    /**
     * Curved angular shield facing forward (-Z): Gen1 headlight lens/cowl
     * and similar faceted-but-sculpted front panels. Width tapers toward
     * the top/bottom, the centre bulges forward, and the top leans back.
     */
    void shieldPatch(float cx, float cy, float cz, float halfW, float halfH,
                     float depth, float topTaper, float bottomTaper,
                     float leanBack, int argb, int cols, int rows) {
        cols = Math.max(4, cols);
        rows = Math.max(4, rows);
        int[][] grid = new int[rows + 1][cols + 1];
        for (int i = 0; i <= rows; i++) {
            float v = -1f + 2f * i / rows;
            float taper = v > 0f ? topTaper * v * v : bottomTaper * v * v;
            float w = halfW * Math.max(0.08f, 1f - taper);
            for (int j = 0; j <= cols; j++) {
                float u = -1f + 2f * j / cols;
                float x = cx + u * w;
                float y = cy + v * halfH;
                float z = cz - depth * (1f - u * u) * (1f - 0.30f * v * v)
                        + leanBack * (v + 1f) * 0.5f;
                float nx = 2f * depth * u / Math.max(0.01f, halfW);
                float ny = -leanBack / Math.max(0.01f, halfH) * 0.5f;
                grid[i][j] = vertex(x, y, z, nx, ny, -1f, argb,
                        (u + 1f) * 0.5f, (v + 1f) * 0.5f);
            }
        }
        for (int i = 0; i < rows; i++)
            for (int j = 0; j < cols; j++)
                quad(grid[i][j], grid[i + 1][j], grid[i + 1][j + 1], grid[i][j + 1]);
    }

    // --------------------------------------------------------------- arc panel

    /**
     * Curved panel over a wheel (front fender, rear hugger) built from
     * tangent box segments. Angle 0 is top of wheel, positive toward the
     * front (-Z), negative toward the rear. Axle centre is (0, cy, cz).
     */
    void arcPanel(float cy, float cz, float radius, float width, float thickness,
                  float ang0Deg, float ang1Deg, int segments, int argb) {
        arcPanelTapered(cy, cz, radius, width, thickness, ang0Deg, ang1Deg,
                segments, argb, 1f);
    }

    /**
     * Arc panel whose width tapers toward the ang0 end (the rear tip
     * of a hugger/fender), ending in a narrow rounded point instead
     * of a rectangular cut. endWidthScale 1 = constant width.
     */
    void arcPanelTapered(float cy, float cz, float radius, float width,
                         float thickness, float ang0Deg, float ang1Deg,
                         int segments, int argb, float endWidthScale) {
        arcPanelTapered(cy, cz, radius, width, thickness, ang0Deg, ang1Deg,
                segments, argb, endWidthScale, 1f);
    }

    /**
     * Arc panel tapered at both ends: rear (ang0) tip scale and front
     * (ang1) tip scale. A front scale below 1 gives the rounded,
     * narrowing nose of a front fender instead of a squared-off edge;
     * the tip also drops slightly toward the tyre so the profile
     * rounds over rather than ending in a vertical wall.
     */
    void arcPanelTapered(float cy, float cz, float radius, float width,
                         float thickness, float ang0Deg, float ang1Deg,
                         int segments, int argb, float endWidthScale,
                         float frontEndWidthScale) {
        segments = Math.max(4, segments);
        int cols = 6;
        // Crowned shell: centre of the panel sits proud of the edges, with
        // a real underside and edge walls instead of tangent box segments.
        int[][] top = new int[segments + 1][cols + 1];
        int[][] bot = new int[segments + 1][cols + 1];
        for (int i = 0; i <= segments; i++) {
            float along = (float) i / segments;
            // Smooth taper: narrow rounded tip at i=0, full width by
            // 55% along the panel.
            float taperT = Math.min(1f, along / 0.55f);
            float rearScale = endWidthScale
                    + (1f - endWidthScale) * taperT * taperT
                    * (3f - 2f * taperT);
            // Front tip: full width until the last 32%, then a smooth
            // rounded narrowing to frontEndWidthScale at the nose.
            float frontT = Math.min(1f, (1f - along) / 0.32f);
            float frontScale = frontEndWidthScale
                    + (1f - frontEndWidthScale) * frontT * frontT
                    * (3f - 2f * frontT);
            float widthScale = Math.min(rearScale, frontScale);
            // Nose droop: shell eases toward the tyre over the taper.
            float droop = (1f - frontScale) * 0.012f;
            float aDeg = ang0Deg + (ang1Deg - ang0Deg) * i / segments;
            float a = rad(aDeg);
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            for (int j = 0; j <= cols; j++) {
                float t = -1f + 2f * j / cols;
                float crown = 0.010f * (1f - t * t);
                float rTop = radius + crown - droop;
                float rBot = radius - thickness + crown * 0.55f - droop;
                float x = t * width * widthScale * 0.5f;
                top[i][j] = vertex(x, cy + rTop * ca, cz - rTop * sa,
                        -t * 0.35f, ca, -sa, argb,
                        (t + 1f) * 0.5f, (float) i / segments);
                bot[i][j] = vertex(x, cy + rBot * ca, cz - rBot * sa,
                        t * 0.35f, -ca, sa, argb,
                        (t + 1f) * 0.5f, (float) i / segments);
            }
        }
        for (int i = 0; i < segments; i++) {
            for (int j = 0; j < cols; j++) {
                quad(top[i][j], top[i][j + 1], top[i + 1][j + 1], top[i + 1][j]);
                quad(bot[i][j], bot[i + 1][j], bot[i + 1][j + 1], bot[i][j + 1]);
            }
            // Side edge walls.
            quad(top[i][0], top[i + 1][0], bot[i + 1][0], bot[i][0]);
            quad(top[i][cols], bot[i][cols], bot[i + 1][cols], top[i + 1][cols]);
        }
        for (int j = 0; j < cols; j++) {
            quad(top[0][j], bot[0][j], bot[0][j + 1], top[0][j + 1]);
            quad(top[segments][j], top[segments][j + 1],
                    bot[segments][j + 1], bot[segments][j]);
        }
    }

    // ------------------------------------------------------- lamp depth

    /**
     * Paraboloid reflector bowl. Rim lies in plane z=zRim, centre is
     * recessed by depth opposite the facing direction (dir -1 = faces
     * forward/-Z headlight, +1 = faces rearward/+Z tail). Faceted
     * shading steps give the multi-facet reflector look.
     */
    void reflectorBowl(float cx, float cy, float zRim, float radius,
                       float depth, float dir, int argb, int seg, int rings) {
        seg = Math.max(8, seg);
        rings = Math.max(2, rings);
        int[][] grid = new int[rings + 1][seg + 1];
        for (int i = 0; i <= rings; i++) {
            float t = (float) i / rings;
            float r = radius * t;
            float z = zRim - dir * depth * (1f - t * t);
            for (int j = 0; j <= seg; j++) {
                float a = (float) (2.0 * Math.PI * j / seg);
                float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                float facet = (j % 2 == 0) ? 1f : 0.90f;
                grid[i][j] = vertex(cx + r * ca, cy + r * sa, z,
                        ca * t * 0.9f, sa * t * 0.9f, dir,
                        shade(argb, facet * (0.72f + 0.28f * t)),
                        (float) j / seg, t);
            }
        }
        for (int i = 0; i < rings; i++)
            for (int j = 0; j < seg; j++) {
                if (dir < 0f)
                    quad(grid[i][j], grid[i + 1][j], grid[i + 1][j + 1], grid[i][j + 1]);
                else
                    quad(grid[i][j], grid[i][j + 1], grid[i + 1][j + 1], grid[i + 1][j]);
            }
    }

    /**
     * Curved transparent lens shell over an XY outline: concentric
     * scaled-outline rings bulging toward dir, a back surface offset
     * by thickness, and edge walls, so the lens has real curvature
     * and thickness instead of reading as a flat decal.
     */
    void outlineShell(float[][] outline, float zBase, float bulge,
                      float dir, float thickness, int argb, int rings) {
        rings = Math.max(2, rings);
        float[][] p = ensureCcw(outline);
        int n = p.length;
        int[][] front = new int[rings + 1][n];
        int[][] back = new int[rings + 1][n];
        for (int i = 0; i <= rings; i++) {
            float s = (float) i / rings;
            float[][] q = scaledPolygon(p, s);
            float z = zBase + dir * bulge * (1f - s * s);
            for (int j = 0; j < n; j++) {
                float dx = q[j][0], dy = q[j][1] - 0.92f;
                front[i][j] = vertex(q[j][0], q[j][1], z,
                        dx * 1.6f, dy * 1.6f, dir, argb, s, (float) j / n);
                back[i][j] = vertex(q[j][0], q[j][1], z - dir * thickness,
                        -dx * 1.6f, -dy * 1.6f, -dir, argb, s, (float) j / n);
            }
        }
        for (int i = 0; i < rings; i++)
            for (int j = 0; j < n; j++) {
                int k = (j + 1) % n;
                if (dir < 0f) {
                    quad(front[i][j], front[i + 1][j], front[i + 1][k], front[i][k]);
                    quad(back[i][j], back[i][k], back[i + 1][k], back[i + 1][j]);
                } else {
                    quad(front[i][j], front[i][k], front[i + 1][k], front[i + 1][j]);
                    quad(back[i][j], back[i + 1][j], back[i + 1][k], back[i][k]);
                }
            }
        // Edge wall joining front and back rims (lens thickness).
        for (int j = 0; j < n; j++) {
            int k = (j + 1) % n;
            if (dir < 0f)
                quad(front[rings][j], back[rings][j], back[rings][k], front[rings][k]);
            else
                quad(front[rings][j], front[rings][k], back[rings][k], back[rings][j]);
        }
    }

    /** Thick light-pipe tube along XY points at fixed z (DRL/tail pipes). */
    void lightPipeXY(float[][] pts, float z, float radius, int argb, int seg) {
        float[][] p3 = new float[pts.length][3];
        for (int i = 0; i < pts.length; i++)
            p3[i] = new float[]{pts[i][0], pts[i][1], z};
        tube(p3, radius, argb, Math.max(6, seg));
    }
}
