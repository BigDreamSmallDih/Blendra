package com.blendra.editor.objects

/**
 * CPU-side triangle mesh in the layout the viewport uploads to Filament:
 * float3 positions, one packed tangent-frame quaternion (4 normalized shorts)
 * per vertex, and unsigned 16-bit indices.
 *
 * Every primitive fits inside the unit box [-0.5, 0.5]^3, which the renderer
 * and the selection outline rely on.
 */
class MeshData(val positions: FloatArray, val tangentFrames: ShortArray, val indices: ShortArray) {
    val vertexCount: Int get() = positions.size / 3

    init {
        require(positions.size % 3 == 0) { "positions must be xyz triples" }
        require(tangentFrames.size == vertexCount * 4) { "one tangent frame per vertex" }
        require(indices.size % 3 == 0) { "indices must form triangles" }
        require(vertexCount <= 65535) { "16-bit indices cannot address $vertexCount vertices" }
    }
}

/** Accumulates vertices with their tangent frames and triangles. */
internal class MeshBuilder {
    private val pos = ArrayList<Float>()
    private val tan = ArrayList<Short>()
    private val idx = ArrayList<Short>()
    val vertexCount: Int get() = pos.size / 3

    /** Adds a vertex; [t], [n] are unit vectors, the bitangent is n x t (right-handed frame). */
    fun vertex(p: FloatArray, t: FloatArray, n: FloatArray): Int {
        val b = floatArrayOf(
            n[1] * t[2] - n[2] * t[1],
            n[2] * t[0] - n[0] * t[2],
            n[0] * t[1] - n[1] * t[0],
        )
        val q = CubeGeometry.quaternionFromBasis(t, b, n)
        pos += p.toList()
        for (c in 0..3) tan += Math.round(q[c] * 32767f).toShort()
        return vertexCount - 1
    }

    fun triangle(a: Int, b: Int, c: Int) {
        idx += a.toShort(); idx += b.toShort(); idx += c.toShort()
    }

    fun build() = MeshData(pos.toFloatArray(), tan.toShortArray(), idx.toShortArray())
}
