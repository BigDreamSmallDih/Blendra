package com.blendra.editor.objects

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Capped cylinder, radius 0.5, height 1, axis along Y, centred on the origin. */
object CylinderGeometry {
    const val SEGMENTS = 32

    fun mesh(): MeshData {
        val m = MeshBuilder()

        // Side wall: a top/bottom vertex pair per segment edge.
        for (j in 0..SEGMENTS) {
            val theta = 2.0 * PI * j / SEGMENTS
            val st = sin(theta).toFloat(); val ct = cos(theta).toFloat()
            val n = floatArrayOf(ct, 0f, st)
            val t = floatArrayOf(-st, 0f, ct)
            m.vertex(floatArrayOf(0.5f * ct, 0.5f, 0.5f * st), t, n)
            m.vertex(floatArrayOf(0.5f * ct, -0.5f, 0.5f * st), t, n)
        }
        for (j in 0 until SEGMENTS) {
            val a = 2 * j; val b = a + 1; val a2 = a + 2; val b2 = a + 3
            m.triangle(a, a2, b)
            m.triangle(a2, b2, b)
        }

        cap(m, y = 0.5f, ny = 1f)
        cap(m, y = -0.5f, ny = -1f)
        return m.build()
    }

    private fun cap(m: MeshBuilder, y: Float, ny: Float) {
        val n = floatArrayOf(0f, ny, 0f)
        val t = floatArrayOf(1f, 0f, 0f)
        val center = m.vertex(floatArrayOf(0f, y, 0f), t, n)
        val first = m.vertexCount
        for (j in 0..SEGMENTS) {
            val theta = 2.0 * PI * j / SEGMENTS
            m.vertex(floatArrayOf(0.5f * cos(theta).toFloat(), y, 0.5f * sin(theta).toFloat()), t, n)
        }
        for (j in 0 until SEGMENTS) {
            if (ny > 0f) m.triangle(center, first + j + 1, first + j)
            else m.triangle(center, first + j, first + j + 1)
        }
    }
}
