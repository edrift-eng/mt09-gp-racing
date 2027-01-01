package com.edrift.mt09gp.bike;

/**
 * Interleaved triangle mesh, pure Java (no Android APIs).
 *
 * Vertex format, 12 floats per vertex:
 *   position xyz, normal xyz, colour rgba (0..1), uv.
 * Indices are triangle indices into that vertex array.
 *
 * Coordinate system used by every mesh in this package:
 *   +X right, +Y up, -Z forward (OpenGL convention), ground plane y = 0.
 */
public final class MeshData {
    public float[] vertices;
    public int[] indices;
    /** Registry part IDs in this build (GenerationRegistry); may be null. */
    public String[] partIds;

    public MeshData() {
        this.vertices = new float[0];
        this.indices = new int[0];
    }

    public MeshData(float[] vertices, int[] indices) {
        this.vertices = vertices;
        this.indices = indices;
    }

    /** Number of vertices (vertices.length / 12). */
    public int vertexCount() {
        return vertices == null ? 0 : vertices.length / 12;
    }

    /** Number of triangles (indices.length / 3). */
    public int triangleCount() {
        return indices == null ? 0 : indices.length / 3;
    }
}
