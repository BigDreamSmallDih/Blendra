package com.blendra.editor.objects

import kotlin.math.max
import kotlin.math.sqrt

/**
 * Procedural unit cube (edge length 1, centred on the origin).
 *
 * 24 vertices (4 per face, so every face has its own flat normal), 36 indices,
 * counter-clockwise winding seen from outside. Each vertex carries a
 * Filament tangent frame: a unit quaternion (packed as normalized SHORT4)
 * that rotates the +X axis onto the tangent, +Y onto the bitangent and +Z
 * onto the normal. Pure Kotlin so it can be unit tested.
 */
object CubeGeometry {
    const val VERTEX_COUNT = 24
    const val INDEX_COUNT = 36

    private class Face(val normal: FloatArray, val tangent: FloatArray) {
        val bitangent: FloatArray = cross(normal, tangent)
    }

    private val faces = listOf(
        Face(floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 1f, 0f)),
        Face(floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, 1f, 0f)),
        Face(floatArrayOf(0f, 1f, 0f), floatArrayOf(1f, 0f, 0f)),
        Face(floatArrayOf(0f, -1f, 0f), floatArrayOf(1f, 0f, 0f)),
        Face(floatArrayOf(0f, 0f, 1f), floatArrayOf(1f, 0f, 0f)),
        Face(floatArrayOf(0f, 0f, -1f), floatArrayOf(1f, 0f, 0f)),
    )

    // Corner signs along (tangent, bitangent), CCW when seen from +normal
    // because tangent x bitangent = normal.
    private val corners = arrayOf(
        floatArrayOf(-1f, -1f), floatArrayOf(1f, -1f), floatArrayOf(1f, 1f), floatArrayOf(-1f, 1f),
    )

    fun mesh() = MeshData(positions(), tangentFrames(), indices())

    /** xyz per vertex, 72 floats. */
    fun positions(): FloatArray {
        val out = FloatArray(VERTEX_COUNT * 3)
        var i = 0
        for (f in faces) for (c in corners) for (axis in 0..2) {
            out[i++] = 0.5f * f.normal[axis] + 0.5f * c[0] * f.tangent[axis] + 0.5f * c[1] * f.bitangent[axis]
        }
        return out
    }

    /** Face normal per vertex, 72 floats (used by tests; the GPU gets [tangentFrames]). */
    fun normals(): FloatArray {
        val out = FloatArray(VERTEX_COUNT * 3)
        var i = 0
        for (f in faces) repeat(4) { for (axis in 0..2) out[i++] = f.normal[axis] }
        return out
    }

    /** Packed tangent-frame quaternion (x, y, z, w as normalized shorts) per vertex, 96 shorts. */
    fun tangentFrames(): ShortArray {
        val out = ShortArray(VERTEX_COUNT * 4)
        var i = 0
        for (f in faces) {
            val q = quaternionFromBasis(f.tangent, f.bitangent, f.normal)
            repeat(4) { for (c in 0..3) out[i++] = Math.round(q[c] * 32767f).toShort() }
        }
        return out
    }

    /** Two triangles per face, 36 unsigned 16-bit indices stored in a ShortArray. */
    fun indices(): ShortArray {
        val out = ShortArray(INDEX_COUNT)
        var i = 0
        for (face in 0 until 6) {
            val b = face * 4
            for (idx in intArrayOf(0, 1, 2, 0, 2, 3)) out[i++] = (b + idx).toShort()
        }
        return out
    }

    /**
     * Quaternion (x, y, z, w) of the rotation whose columns are [t], [b], [n].
     * w is kept strictly positive: Filament reads the sign of w as the
     * handedness of the frame, and our frames are right-handed.
     */
    internal fun quaternionFromBasis(t: FloatArray, b: FloatArray, n: FloatArray): FloatArray {
        val m00 = t[0]; val m10 = t[1]; val m20 = t[2]
        val m01 = b[0]; val m11 = b[1]; val m21 = b[2]
        val m02 = n[0]; val m12 = n[1]; val m22 = n[2]
        val x: Float; val y: Float; val z: Float; val w: Float
        val trace = m00 + m11 + m22
        if (trace > 0f) {
            val s = sqrt(trace + 1f) * 2f
            w = 0.25f * s; x = (m21 - m12) / s; y = (m02 - m20) / s; z = (m10 - m01) / s
        } else if (m00 > m11 && m00 > m22) {
            val s = sqrt(1f + m00 - m11 - m22) * 2f
            w = (m21 - m12) / s; x = 0.25f * s; y = (m01 + m10) / s; z = (m02 + m20) / s
        } else if (m11 > m22) {
            val s = sqrt(1f + m11 - m00 - m22) * 2f
            w = (m02 - m20) / s; x = (m01 + m10) / s; y = 0.25f * s; z = (m12 + m21) / s
        } else {
            val s = sqrt(1f + m22 - m00 - m11) * 2f
            w = (m10 - m01) / s; x = (m02 + m20) / s; y = (m12 + m21) / s; z = 0.25f * s
        }
        val sign = if (w < 0f) -1f else 1f
        return floatArrayOf(x * sign, y * sign, z * sign, max(w * sign, MIN_W))
    }

    private const val MIN_W = 1f / 4096f

    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0],
    )
}
