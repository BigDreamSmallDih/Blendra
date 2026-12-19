package com.blendra.app.mcp

import com.blendra.app.objects.Primitives
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.SceneObject
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/** Thrown when a mesh operation cannot be applied; the message goes back to the client. */
class MeshOpException(message: String) : Exception(message)

/**
 * Mesh Engine 1.1 operations on world-space triangle meshes: join, mirror, convert, Loop subdivision,
 * Laplacian smoothing and edge bevel. Everything here is pure Kotlin so it can be unit tested.
 */
object MeshOps {

    /** The world-space mesh of any scene object (primitives are baked through their transform). */
    fun worldMesh(o: SceneObject): MeshSpec {
        o.mesh?.let { return MeshSpec(it.worldPositions(o.transform), it.triangles.copyOf(), it.smooth, it.doubleSided) }
        val data = Primitives.mesh(o.kind)
        val m = o.transform.toMatrix()
        val pos = FloatArray(data.positions.size)
        for (i in 0 until data.vertexCount) {
            val x = data.positions[i * 3]; val y = data.positions[i * 3 + 1]; val z = data.positions[i * 3 + 2]
            pos[i * 3] = m[0] * x + m[4] * y + m[8] * z + m[12]
            pos[i * 3 + 1] = m[1] * x + m[5] * y + m[9] * z + m[13]
            pos[i * 3 + 2] = m[2] * x + m[6] * y + m[10] * z + m[14]
        }
        val tris = IntArray(data.indices.size) { data.indices[it].toInt() and 0xFFFF }
        val organic = o.kind == ObjectKind.SPHERE || o.kind == ObjectKind.CAPSULE || o.kind == ObjectKind.TORUS
        return weld(MeshSpec(pos, tris, organic, false))
    }

    /** Merges vertices at the same position (to 0.1 mm) and drops triangles that collapse. */
    fun weld(m: MeshSpec): MeshSpec {
        val index = HashMap<Triple<Long, Long, Long>, Int>()
        val remap = IntArray(m.vertexCount)
        val out = ArrayList<Float>()
        for (i in 0 until m.vertexCount) {
            val x = m.positions[i * 3]; val y = m.positions[i * 3 + 1]; val z = m.positions[i * 3 + 2]
            val key = Triple((x * 1e4f).roundToLong(), (y * 1e4f).roundToLong(), (z * 1e4f).roundToLong())
            remap[i] = index.getOrPut(key) { out += listOf(x, y, z); out.size / 3 - 1 }
        }
        val tris = ArrayList<Int>()
        for (t in 0 until m.triangleCount) {
            val a = remap[m.triangles[t * 3]]; val b = remap[m.triangles[t * 3 + 1]]; val c = remap[m.triangles[t * 3 + 2]]
            if (a != b && b != c && a != c) { tris += a; tris += b; tris += c }
        }
        return MeshSpec(out.toFloatArray(), tris.toIntArray(), m.smooth, m.doubleSided)
    }

    fun join(parts: List<MeshSpec>): MeshSpec {
        val pos = ArrayList<Float>()
        val tris = ArrayList<Int>()
        for (p in parts) {
            val base = pos.size / 3
            p.positions.forEach { pos += it }
            p.triangles.forEach { tris += it + base }
        }
        return MeshSpec(pos.toFloatArray(), tris.toIntArray(), parts.first().smooth, parts.any { it.doubleSided })
    }

    /** Mirrors across the plane `axis = about` (axis 0 = x, 1 = y, 2 = z); the winding is flipped to stay outward. */
    fun mirror(m: MeshSpec, axis: Int, about: Float): MeshSpec {
        val pos = m.positions.copyOf()
        for (i in 0 until m.vertexCount) pos[i * 3 + axis] = 2f * about - pos[i * 3 + axis]
        val tris = IntArray(m.triangles.size)
        for (t in 0 until m.triangleCount) {
            tris[t * 3] = m.triangles[t * 3]; tris[t * 3 + 1] = m.triangles[t * 3 + 2]; tris[t * 3 + 2] = m.triangles[t * 3 + 1]
        }
        return MeshSpec(pos, tris, m.smooth, m.doubleSided)
    }

    // ---- Mesh Engine 1.2: array and deform --------------------------------------------------------------------

    /** `count` copies, each shifted by (dx, dy, dz) more than the one before (the first copy stays in place). */
    fun arrayLinear(m: MeshSpec, count: Int, dx: Float, dy: Float, dz: Float): MeshSpec = join(
        (0 until count).map { k ->
            val p = m.positions.copyOf()
            for (i in 0 until m.vertexCount) { p[i * 3] += dx * k; p[i * 3 + 1] += dy * k; p[i * 3 + 2] += dz * k }
            MeshSpec(p, m.triangles, m.smooth, m.doubleSided)
        },
    )

    /** `count` copies spread evenly around the axis (0 = x, 1 = y, 2 = z) that passes through (cx, cy, cz). */
    fun arrayRadial(m: MeshSpec, count: Int, axis: Int, cx: Float, cy: Float, cz: Float): MeshSpec = join(
        (0 until count).map { k ->
            val a = 2.0 * Math.PI * k / count
            val c = cos(a).toFloat(); val s = sin(a).toFloat()
            val p = m.positions.copyOf()
            val o = floatArrayOf(cx, cy, cz)
            val u = (axis + 1) % 3; val v = (axis + 2) % 3
            for (i in 0 until m.vertexCount) {
                val x = p[i * 3 + u] - o[u]; val y = p[i * 3 + v] - o[v]
                p[i * 3 + u] = o[u] + x * c - y * s
                p[i * 3 + v] = o[v] + x * s + y * c
            }
            MeshSpec(p, m.triangles, m.smooth, m.doubleSided)
        },
    )

    /**
     * Taper along `axis`: the cross-section shrinks (or grows, for a negative amount) linearly from the low end
     * (factor 1) to the high end (factor 1 - amount), around the bounding-box centre line.
     */
    fun taper(m: MeshSpec, axis: Int, amount: Float): MeshSpec = deform(m, axis) { t, u, v -> floatArrayOf(u * (1f - amount * t), v * (1f - amount * t)) }

    /** Twist around `axis`: the cross-section turns by 0 degrees at the low end up to `degrees` at the high end. */
    fun twist(m: MeshSpec, axis: Int, degrees: Float): MeshSpec = deform(m, axis) { t, u, v ->
        val a = Math.toRadians((degrees * t).toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat()
        floatArrayOf(u * c - v * s, u * s + v * c)
    }

    private inline fun deform(m: MeshSpec, axis: Int, f: (Float, Float, Float) -> FloatArray): MeshSpec {
        val u = (axis + 1) % 3; val v = (axis + 2) % 3
        var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE; var cu = 0f; var cv = 0f
        var loU = Float.MAX_VALUE; var hiU = -Float.MAX_VALUE; var loV = Float.MAX_VALUE; var hiV = -Float.MAX_VALUE
        for (i in 0 until m.vertexCount) {
            lo = minOf(lo, m.positions[i * 3 + axis]); hi = maxOf(hi, m.positions[i * 3 + axis])
            loU = minOf(loU, m.positions[i * 3 + u]); hiU = maxOf(hiU, m.positions[i * 3 + u])
            loV = minOf(loV, m.positions[i * 3 + v]); hiV = maxOf(hiV, m.positions[i * 3 + v])
        }
        if (hi - lo < 1e-6f) throw MeshOpException("the mesh has no length along that axis")
        cu = (loU + hiU) / 2f; cv = (loV + hiV) / 2f
        val p = m.positions.copyOf()
        for (i in 0 until m.vertexCount) {
            val t = (p[i * 3 + axis] - lo) / (hi - lo)
            val r = f(t, p[i * 3 + u] - cu, p[i * 3 + v] - cv)
            p[i * 3 + u] = cu + r[0]; p[i * 3 + v] = cv + r[1]
        }
        return MeshSpec(p, m.triangles, m.smooth, m.doubleSided)
    }

    // ---- adjacency helpers -----------------------------------------------------------------------------------

    private fun key(a: Int, b: Int): Long = if (a < b) a.toLong() shl 32 or b.toLong() else b.toLong() shl 32 or a.toLong()

    /** Loop subdivision, [levels] times. Boundary edges use the boundary rules, so open meshes stay open. */
    fun subdivide(input: MeshSpec, levels: Int): MeshSpec {
        var m = weld(input)
        repeat(levels) {
            val v = m.vertexCount
            val pos = m.positions
            val neighbors = Array(v) { LinkedHashSet<Int>() }
            val edgeFaces = HashMap<Long, ArrayList<Int>>()          // edge -> opposite vertices
            for (t in 0 until m.triangleCount) {
                val a = m.triangles[t * 3]; val b = m.triangles[t * 3 + 1]; val c = m.triangles[t * 3 + 2]
                for ((p, q, r) in listOf(Triple(a, b, c), Triple(b, c, a), Triple(c, a, b))) {
                    neighbors[p] += q; neighbors[q] += p
                    edgeFaces.getOrPut(key(p, q)) { ArrayList() } += r
                }
            }
            val boundaryNeighbors = Array(v) { ArrayList<Int>() }
            for ((k, opp) in edgeFaces) {
                if (opp.size == 1) {
                    val a = (k shr 32).toInt(); val b = (k and 0xFFFFFFFFL).toInt()
                    boundaryNeighbors[a] += b; boundaryNeighbors[b] += a
                }
            }
            val out = ArrayList<Float>(pos.size * 2)
            for (i in 0 until v) {
                val n = neighbors[i].size
                val bn = boundaryNeighbors[i]
                for (c in 0..2) {
                    val p = pos[i * 3 + c]
                    out += when {
                        bn.size == 2 -> 0.75f * p + 0.125f * (pos[bn[0] * 3 + c] + pos[bn[1] * 3 + c])
                        bn.isNotEmpty() || n == 0 -> p
                        else -> {
                            val beta = if (n == 3) 3f / 16f else 3f / (8f * n)
                            var sum = 0f
                            for (j in neighbors[i]) sum += pos[j * 3 + c]
                            (1f - n * beta) * p + beta * sum
                        }
                    }
                }
            }
            val edgeVertex = HashMap<Long, Int>()
            fun edgePoint(a: Int, b: Int): Int = edgeVertex.getOrPut(key(a, b)) {
                val opp = edgeFaces.getValue(key(a, b))
                for (c in 0..2) {
                    out += if (opp.size >= 2) {
                        0.375f * (pos[a * 3 + c] + pos[b * 3 + c]) + 0.125f * (pos[opp[0] * 3 + c] + pos[opp[1] * 3 + c])
                    } else 0.5f * (pos[a * 3 + c] + pos[b * 3 + c])
                }
                out.size / 3 - 1
            }
            val tris = ArrayList<Int>(m.triangles.size * 4)
            for (t in 0 until m.triangleCount) {
                val a = m.triangles[t * 3]; val b = m.triangles[t * 3 + 1]; val c = m.triangles[t * 3 + 2]
                val ab = edgePoint(a, b); val bc = edgePoint(b, c); val ca = edgePoint(c, a)
                tris += listOf(a, ab, ca, b, bc, ab, c, ca, bc, ab, bc, ca)
            }
            m = MeshSpec(out.toFloatArray(), tris.toIntArray(), m.smooth, m.doubleSided)
        }
        return m
    }

    /** Laplacian smoothing: every interior vertex moves [strength] of the way to the average of its neighbours. */
    fun smooth(input: MeshSpec, iterations: Int, strength: Float): MeshSpec {
        val m = weld(input)
        val v = m.vertexCount
        val neighbors = Array(v) { LinkedHashSet<Int>() }
        val edgeCount = HashMap<Long, Int>()
        for (t in 0 until m.triangleCount) {
            val a = m.triangles[t * 3]; val b = m.triangles[t * 3 + 1]; val c = m.triangles[t * 3 + 2]
            for ((p, q) in listOf(a to b, b to c, c to a)) {
                neighbors[p] += q; neighbors[q] += p
                edgeCount[key(p, q)] = (edgeCount[key(p, q)] ?: 0) + 1
            }
        }
        val fixed = BooleanArray(v)
        for ((k, n) in edgeCount) if (n == 1) { fixed[(k shr 32).toInt()] = true; fixed[(k and 0xFFFFFFFFL).toInt()] = true }
        var pos = m.positions.copyOf()
        repeat(iterations) {
            val next = pos.copyOf()
            for (i in 0 until v) {
                if (fixed[i] || neighbors[i].isEmpty()) continue
                for (c in 0..2) {
                    var avg = 0f
                    for (j in neighbors[i]) avg += pos[j * 3 + c]
                    avg /= neighbors[i].size
                    next[i * 3 + c] = pos[i * 3 + c] + strength * (avg - pos[i * 3 + c])
                }
            }
            pos = next
        }
        return MeshSpec(pos, m.triangles, m.smooth, m.doubleSided)
    }

    // ---- bevel ------------------------------------------------------------------------------------------------

    private fun sub(a: FloatArray, i: Int, j: Int) = floatArrayOf(a[i * 3] - a[j * 3], a[i * 3 + 1] - a[j * 3 + 1], a[i * 3 + 2] - a[j * 3 + 2])
    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun len(a: FloatArray) = sqrt(dot(a, a))
    private fun unit(a: FloatArray): FloatArray { val l = len(a); return if (l < 1e-12f) a else floatArrayOf(a[0] / l, a[1] / l, a[2] / l) }

    /**
     * Cuts a flat chamfer of width [amount] along every sharp edge (dihedral angle above [angleDegrees]).
     * Works on closed, consistently wound surfaces such as boxes, extrusions and joined parts.
     */
    fun bevel(input: MeshSpec, amount: Float, angleDegrees: Float): MeshSpec {
        val m = weld(input)
        val T = m.triangleCount
        val pos = m.positions
        val tri = m.triangles
        if (T == 0) throw MeshOpException("the mesh has no faces")

        // Face normals and edge -> faces, checking that the surface is closed and consistently wound.
        val normal = Array(T) { t ->
            val a = tri[t * 3]; val b = tri[t * 3 + 1]; val c = tri[t * 3 + 2]
            unit(cross(sub(pos, b, a), sub(pos, c, a)))
        }
        val edgeFaces = HashMap<Long, ArrayList<Int>>()
        val directed = HashSet<Long>()
        for (t in 0 until T) for (k in 0..2) {
            val a = tri[t * 3 + k]; val b = tri[t * 3 + (k + 1) % 3]
            edgeFaces.getOrPut(key(a, b)) { ArrayList() } += t
            if (!directed.add(a.toLong() shl 32 or b.toLong())) throw MeshOpException("the mesh is not consistently wound, bevel needs a clean closed surface")
        }
        if (edgeFaces.values.any { it.size != 2 }) throw MeshOpException("bevel needs a closed mesh: every edge must belong to exactly two faces")

        // Sharp edges, with dangling ends removed so that every vertex has 0 or at least 2 of them.
        val cosLimit = cos(Math.toRadians(angleDegrees.toDouble())).toFloat()
        val sharp = HashSet<Long>()
        for ((k, f) in edgeFaces) if (dot(normal[f[0]], normal[f[1]]) < cosLimit) sharp += k
        if (sharp.isEmpty()) throw MeshOpException("no sharp edges found; lower the angle or use a mesh with edges")
        var changed = true
        while (changed) {
            changed = false
            val perVertex = HashMap<Int, ArrayList<Long>>()
            for (k in sharp) {
                perVertex.getOrPut((k shr 32).toInt()) { ArrayList() } += k
                perVertex.getOrPut((k and 0xFFFFFFFFL).toInt()) { ArrayList() } += k
            }
            for ((_, list) in perVertex) if (list.size == 1) { sharp -= list[0]; changed = true }
        }
        if (sharp.isEmpty()) throw MeshOpException("no usable sharp edges found")

        var minSharp = Float.MAX_VALUE
        for (k in sharp) minSharp = minOf(minSharp, len(sub(pos, (k shr 32).toInt(), (k and 0xFFFFFFFFL).toInt())))
        if (amount > 0.4f * minSharp) throw MeshOpException("amount is too large for this mesh (max ${"%.3f".format(0.4f * minSharp)})")

        // Faces around each vertex.
        val incident = Array(m.vertexCount) { ArrayList<Int>() }
        for (t in 0 until T) for (k in 0..2) incident[tri[t * 3 + k]] += t

        val out = ArrayList<Float>()
        val corner = HashMap<Long, Int>()                 // (face, vertex) -> new vertex id
        val groupsAround = HashMap<Int, List<Int>>()      // vertex -> new vertex ids in cyclic order
        fun cornerKey(face: Int, vertex: Int) = face.toLong() shl 32 or vertex.toLong()
        fun other(face: Int, v: Int, not: Int): Int {
            for (k in 0..2) { val u = tri[face * 3 + k]; if (u != v && u != not) return u }
            throw MeshOpException("degenerate face")
        }
        fun third(face: Int, a: Int, b: Int): Int = other(face, a, b)
        fun inward(face: Int, v: Int, w: Int): FloatArray {
            val p = third(face, v, w)
            val toP = sub(pos, p, v)
            val e = unit(sub(pos, w, v))
            val along = dot(toP, e)
            return unit(floatArrayOf(toP[0] - e[0] * along, toP[1] - e[1] * along, toP[2] - e[2] * along))
        }

        for (v in 0 until m.vertexCount) {
            val faces = incident[v]
            if (faces.isEmpty()) continue
            // Walk the fan: f0 -> across edge (v, exit) -> f1 ...
            fun next(face: Int, v: Int): Int {  // the neighbour after v in the face's winding
                val k = (0..2).first { tri[face * 3 + it] == v }
                return tri[face * 3 + (k + 1) % 3]
            }
            val seq = ArrayList<Int>()
            val exits = ArrayList<Int>()
            var f = faces[0]
            var exit = next(f, v)
            do {
                seq += f; exits += exit
                val across = edgeFaces.getValue(key(v, exit)).first { it != f }
                f = across
                exit = other(f, v, exit)
                if (seq.size > faces.size) throw MeshOpException("the mesh has a pinched vertex, bevel needs a clean surface")
            } while (f != faces[0])
            if (seq.size != faces.size) throw MeshOpException("the mesh has a pinched vertex, bevel needs a clean surface")
            val n = seq.size
            val isSharp = BooleanArray(n) { key(v, exits[it]) in sharp }   // edge between seq[i] and seq[i+1]
            val firstSharp = isSharp.indexOfFirst { it }
            if (firstSharp < 0) {
                val id = out.size / 3
                out += listOf(pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2])
                for (fc in seq) corner[cornerKey(fc, v)] = id
                continue
            }
            val ids = ArrayList<Int>()
            var i = (firstSharp + 1) % n               // first face after a sharp edge
            var done = 0
            while (done < n) {
                val run = ArrayList<Int>()
                while (true) {
                    run += i; done++
                    val edgeAfter = i
                    i = (i + 1) % n
                    if (isSharp[edgeAfter]) break
                }
                val firstFace = seq[run.first()]
                val lastFace = seq[run.last()]
                val enter = exits[(run.first() + n - 1) % n]
                val leave = exits[run.last()]
                val a = inward(firstFace, v, enter)
                val b = inward(lastFace, v, leave)
                val id = out.size / 3
                for (c in 0..2) out += pos[v * 3 + c] + amount * (a[c] + b[c])
                for (r in run) corner[cornerKey(seq[r], v)] = id
                ids += id
            }
            groupsAround[v] = ids
        }

        val tris = ArrayList<Int>()
        for (t in 0 until T) tris += listOf(corner.getValue(cornerKey(t, tri[t * 3])), corner.getValue(cornerKey(t, tri[t * 3 + 1])), corner.getValue(cornerKey(t, tri[t * 3 + 2])))

        fun outPos(i: Int) = floatArrayOf(out[i * 3], out[i * 3 + 1], out[i * 3 + 2])
        fun addOriented(a: Int, b: Int, c: Int, outward: FloatArray) {
            val pa = outPos(a); val pb = outPos(b); val pc = outPos(c)
            val n = cross(floatArrayOf(pb[0] - pa[0], pb[1] - pa[1], pb[2] - pa[2]), floatArrayOf(pc[0] - pa[0], pc[1] - pa[1], pc[2] - pa[2]))
            if (dot(n, outward) >= 0f) { tris += a; tris += b; tris += c } else { tris += a; tris += c; tris += b }
        }
        // Chamfer strips along sharp edges.
        for (k in sharp) {
            val u = (k shr 32).toInt(); val w = (k and 0xFFFFFFFFL).toInt()
            val (f, g) = edgeFaces.getValue(k)
            val outward = floatArrayOf(normal[f][0] + normal[g][0], normal[f][1] + normal[g][1], normal[f][2] + normal[g][2])
            val uf = corner.getValue(cornerKey(f, u)); val wf = corner.getValue(cornerKey(f, w))
            val ug = corner.getValue(cornerKey(g, u)); val wg = corner.getValue(cornerKey(g, w))
            addOriented(wf, uf, ug, outward)
            addOriented(wf, ug, wg, outward)
        }
        // Caps over the vertices where three or more bevelled corners meet.
        for ((v, ids) in groupsAround) {
            if (ids.size < 3) continue
            val outward = FloatArray(3)
            for (fc in incident[v]) for (c in 0..2) outward[c] += normal[fc][c]
            for (k in 1 until ids.size - 1) addOriented(ids[0], ids[k], ids[k + 1], outward)
        }

        // Compact: keep only vertices that are used.
        val used = BooleanArray(out.size / 3)
        tris.forEach { used[it] = true }
        val remap = IntArray(used.size) { -1 }
        val compact = ArrayList<Float>()
        for (i in used.indices) if (used[i]) { remap[i] = compact.size / 3; compact += listOf(out[i * 3], out[i * 3 + 1], out[i * 3 + 2]) }
        return MeshSpec(compact.toFloatArray(), IntArray(tris.size) { remap[tris[it]] }, m.smooth, m.doubleSided)
    }
}
