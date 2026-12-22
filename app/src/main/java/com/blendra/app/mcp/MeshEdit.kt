package com.blendra.app.mcp

import kotlin.math.sqrt

/**
 * Edit-mode operations of DraMesh 1.3: work on selected vertices or faces of a triangle mesh.
 * Faces are triangles, so "face" means one triangle. Pure functions, no Android types.
 * Winding is counter-clockwise seen from outside, like everywhere else in DraMesh.
 */
object MeshEdit {
    /** A new mesh plus the faces that should be selected afterwards. */
    class Result(val spec: MeshSpec, val selectedFaces: Set<Int>)

    private fun checkFaces(m: MeshSpec, faces: Set<Int>) {
        if (faces.isEmpty()) throw MeshOpException("select at least one face")
        for (f in faces) if (f < 0 || f >= m.triangleCount) throw MeshOpException("face $f does not exist")
    }

    private fun checkVerts(m: MeshSpec, verts: Set<Int>) {
        if (verts.isEmpty()) throw MeshOpException("select at least one vertex")
        for (v in verts) if (v < 0 || v >= m.vertexCount) throw MeshOpException("vertex $v does not exist")
    }

    /** Faces whose three vertices are all in [verts] (what a vertex selection means for face tools). */
    fun facesOfVertices(m: MeshSpec, verts: Set<Int>): Set<Int> =
        (0 until m.triangleCount).filter { f -> (0..2).all { m.triangles[f * 3 + it] in verts } }.toSet()

    fun verticesOfFaces(m: MeshSpec, faces: Set<Int>): Set<Int> {
        val out = LinkedHashSet<Int>()
        for (f in faces) for (k in 0..2) out += m.triangles[f * 3 + k]
        return out
    }

    /** Moves the selected vertices by (dx, dy, dz). */
    fun translate(m: MeshSpec, verts: Set<Int>, dx: Float, dy: Float, dz: Float): MeshSpec {
        checkVerts(m, verts)
        val pos = m.positions.copyOf()
        for (v in verts) { pos[v * 3] += dx; pos[v * 3 + 1] += dy; pos[v * 3 + 2] += dz }
        return MeshSpec(pos, m.triangles.copyOf(), m.smooth, m.doubleSided)
    }

    /** Removes the faces and any vertex no face uses any more. */
    fun deleteFaces(m: MeshSpec, faces: Set<Int>): MeshSpec {
        checkFaces(m, faces)
        if (faces.size >= m.triangleCount) throw MeshOpException("that would delete the whole mesh")
        val keep = (0 until m.triangleCount).filter { it !in faces }
        return compact(m.positions, keep.flatMap { f -> (0..2).map { m.triangles[f * 3 + it] } }, m)
    }

    /** Deletes the faces that use any of [verts] (Blender's "Delete Vertices"). */
    fun deleteVertices(m: MeshSpec, verts: Set<Int>): MeshSpec {
        checkVerts(m, verts)
        val faces = (0 until m.triangleCount).filter { f -> (0..2).any { m.triangles[f * 3 + it] in verts } }.toSet()
        return deleteFaces(m, faces)
    }

    private fun compact(pos: FloatArray, tris: List<Int>, like: MeshSpec): MeshSpec {
        val remap = HashMap<Int, Int>()
        val out = ArrayList<Float>()
        val t = IntArray(tris.size)
        for ((i, v) in tris.withIndex()) {
            t[i] = remap.getOrPut(v) { out += pos[v * 3]; out += pos[v * 3 + 1]; out += pos[v * 3 + 2]; out.size / 3 - 1 }
        }
        return MeshSpec(out.toFloatArray(), t, like.smooth, like.doubleSided)
    }

    private fun faceNormal(pos: FloatArray, a: Int, b: Int, c: Int): FloatArray {
        val ux = pos[b * 3] - pos[a * 3]; val uy = pos[b * 3 + 1] - pos[a * 3 + 1]; val uz = pos[b * 3 + 2] - pos[a * 3 + 2]
        val vx = pos[c * 3] - pos[a * 3]; val vy = pos[c * 3 + 1] - pos[a * 3 + 1]; val vz = pos[c * 3 + 2] - pos[a * 3 + 2]
        return floatArrayOf(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx) // length = 2 * area
    }

    private fun normalise(v: FloatArray): FloatArray {
        val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        return if (l < 1e-12f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(v[0] / l, v[1] / l, v[2] / l)
    }

    /**
     * Pushes the selected faces out by [distance] along their area-weighted average normal (negative pushes in)
     * and closes the gap with side walls. Returns the moved faces as the new selection.
     */
    fun extrudeFaces(m: MeshSpec, faces: Set<Int>, distance: Float): Result {
        checkFaces(m, faces)
        if (!distance.isFinite()) throw MeshOpException("distance must be a number")
        var nx = 0f; var ny = 0f; var nz = 0f
        for (f in faces) {
            val n = faceNormal(m.positions, m.triangles[f * 3], m.triangles[f * 3 + 1], m.triangles[f * 3 + 2])
            nx += n[0]; ny += n[1]; nz += n[2]
        }
        val dir = normalise(floatArrayOf(nx, ny, nz))
        val pos = ArrayList<Float>(m.positions.size + 12 * faces.size)
        m.positions.forEach { pos += it }
        val copy = HashMap<Int, Int>()
        fun moved(v: Int): Int = copy.getOrPut(v) {
            pos += m.positions[v * 3] + dir[0] * distance
            pos += m.positions[v * 3 + 1] + dir[1] * distance
            pos += m.positions[v * 3 + 2] + dir[2] * distance
            pos.size / 3 - 1
        }
        val tris = ArrayList<Int>()
        for (f in 0 until m.triangleCount) if (f !in faces) for (k in 0..2) tris += m.triangles[f * 3 + k]
        val newFaces = HashSet<Int>()
        val directed = HashSet<Long>()
        fun key(a: Int, b: Int) = a.toLong() * 0x100000000L + b
        for (f in faces) for (k in 0..2) directed += key(m.triangles[f * 3 + k], m.triangles[f * 3 + (k + 1) % 3])
        for (f in faces) {
            newFaces += tris.size / 3
            for (k in 0..2) tris += moved(m.triangles[f * 3 + k])
        }
        for (f in faces) for (k in 0..2) {
            val a = m.triangles[f * 3 + k]; val b = m.triangles[f * 3 + (k + 1) % 3]
            if (key(b, a) in directed) continue // inner edge, shared with another selected face
            val a2 = moved(a); val b2 = moved(b)
            tris += a; tris += b; tris += b2
            tris += a; tris += b2; tris += a2
        }
        val spec = MeshSpec(pos.toFloatArray(), tris.toIntArray(), m.smooth, m.doubleSided)
        if (spec.triangleCount > com.blendra.app.scene.CustomMesh.MAX_TRIANGLES || spec.vertexCount > com.blendra.app.scene.CustomMesh.MAX_VERTICES) {
            throw MeshOpException("the result is too big (${spec.vertexCount} vertices, ${spec.triangleCount} triangles)")
        }
        return Result(spec, newFaces)
    }

    /**
     * Inset: every selected face gets a smaller copy of itself, [amount] (0..0.95) of the way to its centre,
     * connected to the original outline by a ring of triangles. Returns the inner faces as the new selection.
     */
    fun insetFaces(m: MeshSpec, faces: Set<Int>, amount: Float): Result {
        checkFaces(m, faces)
        if (!(amount > 0f && amount <= 0.95f)) throw MeshOpException("amount must be between 0 and 0.95")
        val pos = ArrayList<Float>(m.positions.size + 9 * faces.size)
        m.positions.forEach { pos += it }
        val tris = ArrayList<Int>()
        for (f in 0 until m.triangleCount) if (f !in faces) for (k in 0..2) tris += m.triangles[f * 3 + k]
        val inner = HashSet<Int>()
        for (f in faces) {
            val v = IntArray(3) { m.triangles[f * 3 + it] }
            val g = FloatArray(3) { a -> (m.positions[v[0] * 3 + a] + m.positions[v[1] * 3 + a] + m.positions[v[2] * 3 + a]) / 3f }
            val n = IntArray(3) { k ->
                for (a in 0..2) pos += g[a] + (m.positions[v[k] * 3 + a] - g[a]) * (1f - amount)
                pos.size / 3 - 1
            }
            for (k in 0..2) {
                val a = v[k]; val b = v[(k + 1) % 3]; val a2 = n[k]; val b2 = n[(k + 1) % 3]
                tris += a; tris += b; tris += b2
                tris += a; tris += b2; tris += a2
            }
            inner += tris.size / 3
            tris += n[0]; tris += n[1]; tris += n[2]
        }
        val spec = MeshSpec(pos.toFloatArray(), tris.toIntArray(), m.smooth, m.doubleSided)
        if (spec.triangleCount > com.blendra.app.scene.CustomMesh.MAX_TRIANGLES || spec.vertexCount > com.blendra.app.scene.CustomMesh.MAX_VERTICES) {
            throw MeshOpException("the result is too big (${spec.vertexCount} vertices, ${spec.triangleCount} triangles)")
        }
        return Result(spec, inner)
    }

    /** Merges the selected vertices into one at their centre ("Merge at Center"); faces that collapse are dropped. */
    fun mergeVertices(m: MeshSpec, verts: Set<Int>): MeshSpec {
        checkVerts(m, verts)
        if (verts.size < 2) throw MeshOpException("select at least two vertices to merge")
        val target = verts.min()
        val c = FloatArray(3) { a -> verts.sumOf { m.positions[it * 3 + a].toDouble() }.toFloat() / verts.size }
        val pos = m.positions.copyOf()
        for (a in 0..2) pos[target * 3 + a] = c[a]
        val keep = ArrayList<Int>()
        for (f in 0 until m.triangleCount) {
            val t = IntArray(3) { m.triangles[f * 3 + it].let { v -> if (v in verts) target else v } }
            if (t[0] != t[1] && t[1] != t[2] && t[0] != t[2]) t.forEach { keep += it }
        }
        if (keep.isEmpty()) throw MeshOpException("that would delete the whole mesh")
        return compact(pos, keep, m)
    }

    /** Flips the winding of the faces (their normals point the other way). */
    fun flipFaces(m: MeshSpec, faces: Set<Int>): MeshSpec {
        checkFaces(m, faces)
        val t = m.triangles.copyOf()
        for (f in faces) { val b = t[f * 3 + 1]; t[f * 3 + 1] = t[f * 3 + 2]; t[f * 3 + 2] = b }
        return MeshSpec(m.positions.copyOf(), t, m.smooth, m.doubleSided)
    }

    /** Scales the selected vertices about their centre by [factor] (0.05..20). */
    fun scaleVertices(m: MeshSpec, verts: Set<Int>, factor: Float): MeshSpec {
        checkVerts(m, verts)
        if (!(factor >= 0.05f && factor <= 20f)) throw MeshOpException("factor must be between 0.05 and 20")
        val c = FloatArray(3) { a -> verts.sumOf { m.positions[it * 3 + a].toDouble() }.toFloat() / verts.size }
        val pos = m.positions.copyOf()
        for (v in verts) for (a in 0..2) pos[v * 3 + a] = c[a] + (pos[v * 3 + a] - c[a]) * factor
        return MeshSpec(pos, m.triangles.copyOf(), m.smooth, m.doubleSided)
    }

    /**
     * Cuts every edge of the selected faces in half. Selected faces become four triangles; neighbours that share a
     * cut edge are split too (two or three triangles), so the mesh stays closed with no cracks.
     * Returns the sub-faces of the selected faces as the new selection.
     */
    fun subdivideFaces(m: MeshSpec, faces: Set<Int>): Result {
        checkFaces(m, faces)
        val pos = ArrayList<Float>(m.positions.size + 9 * faces.size)
        m.positions.forEach { pos += it }
        val mid = HashMap<Long, Int>()
        fun key(a: Int, b: Int) = minOf(a, b).toLong() * 0x100000000L + maxOf(a, b)
        fun midpoint(a: Int, b: Int): Int = mid.getOrPut(key(a, b)) {
            for (k in 0..2) pos += (m.positions[a * 3 + k] + m.positions[b * 3 + k]) / 2f
            pos.size / 3 - 1
        }
        for (f in faces) for (k in 0..2) midpoint(m.triangles[f * 3 + k], m.triangles[f * 3 + (k + 1) % 3])
        val tris = ArrayList<Int>()
        val selected = HashSet<Int>()
        fun add(a: Int, b: Int, c: Int, sel: Boolean) {
            if (sel) selected += tris.size / 3
            tris += a; tris += b; tris += c
        }
        for (f in 0 until m.triangleCount) {
            val v = IntArray(3) { m.triangles[f * 3 + it] }
            val cut = IntArray(3) { k -> mid[key(v[k], v[(k + 1) % 3])] ?: -1 }
            val sel = f in faces
            when (cut.count { it >= 0 }) {
                0 -> add(v[0], v[1], v[2], false)
                3 -> {
                    add(v[0], cut[0], cut[2], sel); add(cut[0], v[1], cut[1], sel)
                    add(cut[2], cut[1], v[2], sel); add(cut[0], cut[1], cut[2], sel)
                }
                1 -> {
                    val i = cut.indexOfFirst { it >= 0 }
                    val a = v[i]; val b = v[(i + 1) % 3]; val c = v[(i + 2) % 3]; val mm = cut[i]
                    add(a, mm, c, false); add(mm, b, c, false)
                }
                else -> {
                    val u = cut.indexOfFirst { it < 0 }
                    val st = (u + 1) % 3
                    val a = v[st]; val b = v[(st + 1) % 3]; val c = v[(st + 2) % 3]
                    val m0 = cut[st]; val m1 = cut[(st + 1) % 3]
                    add(m0, b, m1, false); add(a, m0, m1, false); add(a, m1, c, false)
                }
            }
        }
        val spec = MeshSpec(pos.toFloatArray(), tris.toIntArray(), m.smooth, m.doubleSided)
        if (spec.triangleCount > com.blendra.app.scene.CustomMesh.MAX_TRIANGLES || spec.vertexCount > com.blendra.app.scene.CustomMesh.MAX_VERTICES) {
            throw MeshOpException("the result is too big (${spec.vertexCount} vertices, ${spec.triangleCount} triangles)")
        }
        return Result(spec, selected)
    }
}
