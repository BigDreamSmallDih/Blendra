package com.blendra.editor.objects

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** UV sphere of radius 0.5, poles on the Y axis. */
object SphereGeometry {
    const val RINGS = 16
    const val SEGMENTS = 32

    fun mesh(): MeshData {
        val m = MeshBuilder()
        for (i in 0..RINGS) {
            val phi = PI * i / RINGS
            val sp = sin(phi).toFloat(); val cp = cos(phi).toFloat()
            for (j in 0..SEGMENTS) {
                val theta = 2.0 * PI * j / SEGMENTS
                val st = sin(theta).toFloat(); val ct = cos(theta).toFloat()
                val n = floatArrayOf(sp * ct, cp, sp * st)
                val t = floatArrayOf(-st, 0f, ct)
                m.vertex(floatArrayOf(0.5f * n[0], 0.5f * n[1], 0.5f * n[2]), t, n)
            }
        }
        for (i in 0 until RINGS) for (j in 0 until SEGMENTS) {
            val a = i * (SEGMENTS + 1) + j
            val b = a + SEGMENTS + 1
            m.triangle(a, a + 1, b)
            m.triangle(a + 1, b + 1, b)
        }
        return m.build()
    }
}
