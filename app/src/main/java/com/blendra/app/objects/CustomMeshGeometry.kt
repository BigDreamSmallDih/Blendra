package com.blendra.app.objects

import com.blendra.app.scene.CustomMesh
import kotlin.math.abs
import kotlin.math.sqrt

/** Builds the renderable [MeshData] (positions plus tangent frames) for a [CustomMesh]. */
object CustomMeshGeometry {

    fun toMeshData(mesh: CustomMesh): MeshData {
        val m = MeshBuilder()
        val v = mesh.vertices
        val tri = mesh.triangles
        val back = mesh.doubleSided

        fun faceNormal(a: Int, b: Int, c: Int): FloatArray {
            val e1 = FloatArray(3) { v[b * 3 + it] - v[a * 3 + it] }
            val e2 = FloatArray(3) { v[c * 3 + it] - v[a * 3 + it] }
            return floatArrayOf(
                e1[1] * e2[2] - e1[2] * e2[1],
                e1[2] * e2[0] - e1[0] * e2[2],
                e1[0] * e2[1] - e1[1] * e2[0],
            )
        }

        fun unit(n: FloatArray): FloatArray {
            val len = sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2])
            return if (len < 1e-20f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(n[0] / len, n[1] / len, n[2] / len)
        }

        fun tangentFor(n: FloatArray): FloatArray {
            val axis = if (abs(n[0]) < 0.9f) floatArrayOf(1f, 0f, 0f) else floatArrayOf(0f, 1f, 0f)
            val d = axis[0] * n[0] + axis[1] * n[1] + axis[2] * n[2]
            return unit(floatArrayOf(axis[0] - n[0] * d, axis[1] - n[1] * d, axis[2] - n[2] * d))
        }

        fun position(i: Int) = floatArrayOf(v[i * 3], v[i * 3 + 1], v[i * 3 + 2])
        fun neg(n: FloatArray) = floatArrayOf(-n[0], -n[1], -n[2])

        if (mesh.smooth) {
            // Area weighted vertex normals: the unnormalised face normal's length is twice the triangle area.
            val acc = FloatArray(mesh.vertexCount * 3)
            for (t in 0 until mesh.triangleCount) {
                val a = tri[t * 3]; val b = tri[t * 3 + 1]; val c = tri[t * 3 + 2]
                val n = faceNormal(a, b, c)
                for (i in intArrayOf(a, b, c)) for (k in 0..2) acc[i * 3 + k] += n[k]
            }
            val normals = Array(mesh.vertexCount) { unit(floatArrayOf(acc[it * 3], acc[it * 3 + 1], acc[it * 3 + 2])) }
            for (i in 0 until mesh.vertexCount) m.vertex(position(i), tangentFor(normals[i]), normals[i])
            for (t in 0 until mesh.triangleCount) m.triangle(tri[t * 3], tri[t * 3 + 1], tri[t * 3 + 2])
            if (back) {
                val offset = mesh.vertexCount
                for (i in 0 until mesh.vertexCount) {
                    val n = neg(normals[i])
                    m.vertex(position(i), tangentFor(n), n)
                }
                for (t in 0 until mesh.triangleCount) m.triangle(offset + tri[t * 3], offset + tri[t * 3 + 2], offset + tri[t * 3 + 1])
            }
        } else {
            for (t in 0 until mesh.triangleCount) {
                val a = tri[t * 3]; val b = tri[t * 3 + 1]; val c = tri[t * 3 + 2]
                val n = unit(faceNormal(a, b, c))
                val tg = tangentFor(n)
                val ia = m.vertex(position(a), tg, n)
                val ib = m.vertex(position(b), tg, n)
                val ic = m.vertex(position(c), tg, n)
                m.triangle(ia, ib, ic)
                if (back) {
                    val nb = neg(n)
                    val tb = tangentFor(nb)
                    val ja = m.vertex(position(a), tb, nb)
                    val jb = m.vertex(position(b), tb, nb)
                    val jc = m.vertex(position(c), tb, nb)
                    m.triangle(ja, jc, jb)
                }
            }
        }
        return m.build()
    }
}
