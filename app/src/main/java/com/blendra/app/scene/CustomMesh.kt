package com.blendra.app.scene

import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3

/**
 * A free-form triangle mesh (Mesh Engine 1.0). Vertices are stored normalised so the mesh's
 * bounding box fills the unit box [-0.5, 0.5]^3; the object's transform scale holds the real size
 * and its position the bounding-box centre. That keeps picking, the selection outline and the
 * gizmo identical for primitives and custom meshes.
 *
 * Instances are immutable and compared by identity.
 */
class CustomMesh(
    val vertices: FloatArray,
    val triangles: IntArray,
    val smooth: Boolean,
    val doubleSided: Boolean,
) {
    val vertexCount: Int get() = vertices.size / 3
    val triangleCount: Int get() = triangles.size / 3

    /** Vertex positions in world space for an object with [transform] (what `get_mesh` reports). */
    fun worldPositions(transform: Transform): FloatArray {
        val m = transform.toMatrix()
        val out = FloatArray(vertices.size)
        for (i in 0 until vertexCount) {
            val x = vertices[i * 3]; val y = vertices[i * 3 + 1]; val z = vertices[i * 3 + 2]
            out[i * 3] = m[0] * x + m[4] * y + m[8] * z + m[12]
            out[i * 3 + 1] = m[1] * x + m[5] * y + m[9] * z + m[13]
            out[i * 3 + 2] = m[2] * x + m[6] * y + m[10] * z + m[14]
        }
        return out
    }

    /** A mesh together with the transform that places it where the caller's coordinates said. */
    class Placed(val mesh: CustomMesh, val transform: Transform)

    companion object {
        const val MAX_VERTICES = 4000
        const val MAX_TRIANGLES = 8000
        const val MAX_FACE_SIZE = 8
        /** Largest absolute coordinate accepted; keeps the bounding box within the scale limit. */
        const val MAX_COORD = 100f
        /** Smallest size per axis; thinner meshes (flat sheets) get this much room in the transform scale. */
        const val MIN_EXTENT = 0.1f

        /**
         * Turns world-space [positions] (xyz per vertex) and [triangles] into a normalised mesh plus the
         * transform (centre, size, no rotation) that puts it back where it was described.
         */
        fun place(positions: FloatArray, triangles: IntArray, smooth: Boolean, doubleSided: Boolean): Placed {
            require(positions.isNotEmpty() && positions.size % 3 == 0) { "positions must be xyz triples" }
            val lo = FloatArray(3) { Float.MAX_VALUE }
            val hi = FloatArray(3) { -Float.MAX_VALUE }
            for (i in positions.indices) {
                val a = i % 3
                if (positions[i] < lo[a]) lo[a] = positions[i]
                if (positions[i] > hi[a]) hi[a] = positions[i]
            }
            val center = FloatArray(3) { (lo[it] + hi[it]) / 2f }
            val extent = FloatArray(3) { maxOf(hi[it] - lo[it], MIN_EXTENT) }
            val normalised = FloatArray(positions.size) { (positions[it] - center[it % 3]) / extent[it % 3] }
            return Placed(
                CustomMesh(normalised, triangles.copyOf(), smooth, doubleSided),
                Transform(Vec3(center[0], center[1], center[2]), Vec3.ZERO, Vec3(extent[0], extent[1], extent[2])),
            )
        }
    }
}
