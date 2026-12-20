package com.blendra.app.storage

import com.blendra.app.mcp.MeshOps
import com.blendra.app.mcp.MeshSpec
import com.blendra.app.scene.CustomMesh
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Reads a binary glTF 2.0 (.glb) into one DraMesh [MeshSpec] (DraMesh 1.3).
 *
 * Supported: triangle primitives with float POSITION, optional u8/u16/u32 indices, strided buffer views,
 * node matrices or TRS, and the base colour of the first material. Not supported (reported, not faked):
 * sparse accessors, quantised positions, external buffers, skins, morph targets, animation and textures.
 * Every size is bounds-checked, so a hostile file fails with [GlbException] and never crashes the app.
 *
 * The result is placed on the ground, centred, with its longest side [TARGET_SIZE] units. When it is over
 * the mesh limits it is reduced by vertex clustering and [ImportResult.reduced] says so.
 */
object GlbImporter {
    class GlbException(message: String) : Exception(message)

    class ImportResult(
        val spec: MeshSpec,
        val sourceVertices: Int,
        val sourceTriangles: Int,
        val reduced: Boolean,
        /** sRGB base colour of the first material, or null. */
        val color: FloatArray?,
    )

    const val MAX_FILE_BYTES = 32 * 1024 * 1024
    const val TARGET_SIZE = 4f
    private const val MAX_SOURCE_TRIANGLES = 2_000_000
    private const val MAX_NODE_DEPTH = 32
    private const val MAGIC = 0x46546C67
    private const val CHUNK_JSON = 0x4E4F534A
    private const val CHUNK_BIN = 0x004E4942

    fun parse(bytes: ByteArray): ImportResult {
        if (bytes.size > MAX_FILE_BYTES) throw GlbException("file is too large (max ${MAX_FILE_BYTES / 1024 / 1024} MB)")
        if (bytes.size < 20) throw GlbException("not a GLB file")
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (bb.getInt(0) != MAGIC) throw GlbException("not a GLB file (bad header)")
        if (bb.getInt(4) != 2) throw GlbException("only glTF 2.0 is supported")
        val total = bb.getInt(8)
        if (total < 20 || total > bytes.size) throw GlbException("the GLB is truncated")

        var json: String? = null
        var binOffset = -1
        var binLength = 0
        var pos = 12
        while (pos + 8 <= total) {
            val len = bb.getInt(pos)
            val type = bb.getInt(pos + 4)
            val start = pos + 8
            if (len < 0 || start.toLong() + len > total) throw GlbException("a GLB chunk runs past the end of the file")
            if (type == CHUNK_JSON && json == null) json = String(bytes, start, len, Charsets.UTF_8)
            else if (type == CHUNK_BIN && binOffset < 0) { binOffset = start; binLength = len }
            pos = start + ((len + 3) and 3.inv())
        }
        val root = try { Json.parse(json ?: throw GlbException("the GLB has no JSON chunk")) } catch (e: Json.ParseException) {
            throw GlbException("bad JSON in the GLB: ${e.message}")
        } as? Map<*, *> ?: throw GlbException("bad JSON in the GLB")

        val buffers = list(root["buffers"])
        for (b in buffers) if ((b as? Map<*, *>)?.get("uri") != null) throw GlbException("external or embedded buffers are not supported")
        if (binOffset < 0) throw GlbException("the GLB has no binary data")

        val views = list(root["bufferViews"])
        val accessors = list(root["accessors"])
        val meshes = list(root["meshes"])
        val nodes = list(root["nodes"])
        val materials = list(root["materials"])

        val positions = ArrayList<Float>()
        val tris = ArrayList<Int>()
        var color: FloatArray? = null

        fun readPrimitive(prim: Map<*, *>, m: FloatArray) {
            val mode = (prim["mode"] as? Double)?.toInt() ?: 4
            if (mode != 4) return
            val attrs = prim["attributes"] as? Map<*, *> ?: return
            val posIdx = (attrs["POSITION"] as? Double)?.toInt() ?: return
            val acc = accessors.getOrNull(posIdx) as? Map<*, *> ?: throw GlbException("bad POSITION accessor")
            if (acc["sparse"] != null) throw GlbException("sparse accessors are not supported")
            if (int(acc["componentType"]) != 5126 || acc["type"] != "VEC3") throw GlbException("only float positions are supported")
            val count = int(acc["count"])
            if (count <= 0 || count > MAX_SOURCE_TRIANGLES * 3) throw GlbException("bad vertex count")
            val view = viewOf(views, acc, bytes, binOffset, binLength)
            val stride = if (view.stride == 0) 12 else view.stride
            val need = view.offset.toLong() + (count - 1).toLong() * stride + 12
            if (need > view.end) throw GlbException("positions run past their buffer")
            val base = positions.size / 3
            for (i in 0 until count) {
                val o = view.offset + i * stride
                val x = bb.getFloat(o); val y = bb.getFloat(o + 4); val z = bb.getFloat(o + 8)
                if (!x.isFinite() || !y.isFinite() || !z.isFinite()) throw GlbException("positions contain NaN or infinity")
                positions += m[0] * x + m[4] * y + m[8] * z + m[12]
                positions += m[1] * x + m[5] * y + m[9] * z + m[13]
                positions += m[2] * x + m[6] * y + m[10] * z + m[14]
            }
            val idxIdx = (prim["indices"] as? Double)?.toInt()
            val indexList = IntArray(0).let {
                if (idxIdx == null) IntArray(count) { i -> i } else {
                    val ia = accessors.getOrNull(idxIdx) as? Map<*, *> ?: throw GlbException("bad indices accessor")
                    if (ia["sparse"] != null) throw GlbException("sparse accessors are not supported")
                    val n = int(ia["count"])
                    if (n < 0 || n > MAX_SOURCE_TRIANGLES * 3) throw GlbException("bad index count")
                    val size = when (int(ia["componentType"])) { 5121 -> 1; 5123 -> 2; 5125 -> 4; else -> throw GlbException("bad index type") }
                    val iv = viewOf(views, ia, bytes, binOffset, binLength)
                    val istride = if (iv.stride == 0) size else iv.stride
                    if (n > 0 && iv.offset.toLong() + (n - 1).toLong() * istride + size > iv.end) throw GlbException("indices run past their buffer")
                    IntArray(n) { i ->
                        val o = iv.offset + i * istride
                        when (size) { 1 -> bytes[o].toInt() and 0xFF; 2 -> bb.getShort(o).toInt() and 0xFFFF; else -> bb.getInt(o) }
                    }
                }
            }
            if (indexList.size % 3 != 0) throw GlbException("the index count is not a multiple of 3")
            for (v in indexList) if (v < 0 || v >= count) throw GlbException("an index points outside the vertices")
            if (tris.size / 3 + indexList.size / 3 > MAX_SOURCE_TRIANGLES) throw GlbException("the model has too many triangles (max $MAX_SOURCE_TRIANGLES)")
            for (v in indexList) tris += v + base
            if (color == null) {
                val mat = materials.getOrNull((prim["material"] as? Double)?.toInt() ?: -1) as? Map<*, *>
                val f = (mat?.get("pbrMetallicRoughness") as? Map<*, *>)?.get("baseColorFactor") as? List<*>
                if (f != null && f.size >= 3) {
                    color = FloatArray(3) { linearToSrgb(((f[it] as? Double) ?: 1.0).toFloat().coerceIn(0f, 1f)) }
                }
            }
        }

        fun visit(index: Int, parent: FloatArray, depth: Int, seen: HashSet<Int>) {
            if (depth > MAX_NODE_DEPTH) throw GlbException("the node tree is too deep")
            if (!seen.add(index)) throw GlbException("the node tree has a loop")
            val node = nodes.getOrNull(index) as? Map<*, *> ?: throw GlbException("bad node $index")
            val world = mul(parent, localMatrix(node))
            val mi = (node["mesh"] as? Double)?.toInt()
            if (mi != null) {
                val mesh = meshes.getOrNull(mi) as? Map<*, *> ?: throw GlbException("bad mesh $mi")
                for (p in list(mesh["primitives"])) (p as? Map<*, *>)?.let { readPrimitive(it, world) }
            }
            for (c in list(node["children"])) visit(int(c), world, depth + 1, seen)
            seen.remove(index)
        }

        val identity = identity()
        val scenes = list(root["scenes"])
        val sceneIdx = (root["scene"] as? Double)?.toInt() ?: 0
        val roots = (scenes.getOrNull(sceneIdx) as? Map<*, *>)?.let { list(it["nodes"]) }
        if (roots != null) for (r in roots) visit(int(r), identity, 0, HashSet())
        else if (nodes.isEmpty()) for (mesh in meshes) for (p in list((mesh as Map<*, *>)["primitives"])) (p as? Map<*, *>)?.let { readPrimitive(it, identity) }
        else for (i in nodes.indices) visit(i, identity, 0, HashSet())

        if (tris.isEmpty()) throw GlbException("the GLB has no triangle meshes")

        val raw = MeshSpec(positions.toFloatArray(), tris.toIntArray(), false, true)
        // Scale first, so the weld tolerance and the clustering grid do not depend on the file's units.
        val scaled = normalise(raw)
        val placed = fit(scaled)
        return ImportResult(placed, raw.vertexCount, raw.triangleCount, placed !== scaled, color)
    }

    /** Keeps [m] as is when it fits the mesh limits, otherwise welds and clusters it until it does. */
    internal fun fit(m: MeshSpec): MeshSpec {
        fun ok(s: MeshSpec) = s.vertexCount <= CustomMesh.MAX_VERTICES && s.triangleCount <= CustomMesh.MAX_TRIANGLES && s.triangleCount > 0
        if (ok(m)) return m
        val welded = MeshOps.weld(m)
        if (ok(welded)) return MeshSpec(welded.positions, welded.triangles, true, true)
        val lo = FloatArray(3) { Float.MAX_VALUE }; val hi = FloatArray(3) { -Float.MAX_VALUE }
        for (i in welded.positions.indices) { val a = i % 3; lo[a] = minOf(lo[a], welded.positions[i]); hi[a] = maxOf(hi[a], welded.positions[i]) }
        val size = max(max(hi[0] - lo[0], hi[1] - lo[1]), max(hi[2] - lo[2], 1e-6f))
        var cells = 64
        while (cells >= 2) {
            val r = cluster(welded, lo, size, cells)
            if (ok(r)) return r
            cells = (cells * 0.85f).toInt().coerceAtMost(cells - 1)
        }
        throw GlbException("the model cannot be reduced to fit the mesh limits")
    }

    private fun cluster(m: MeshSpec, lo: FloatArray, size: Float, cells: Int): MeshSpec {
        val cellOf = HashMap<Long, Int>()
        val sum = ArrayList<DoubleArray>()
        val remap = IntArray(m.vertexCount)
        for (i in 0 until m.vertexCount) {
            val cx = floor((m.positions[i * 3] - lo[0]) / size * cells).toLong().coerceIn(0, cells - 1L)
            val cy = floor((m.positions[i * 3 + 1] - lo[1]) / size * cells).toLong().coerceIn(0, cells - 1L)
            val cz = floor((m.positions[i * 3 + 2] - lo[2]) / size * cells).toLong().coerceIn(0, cells - 1L)
            val key = (cx * cells + cy) * cells + cz
            val id = cellOf.getOrPut(key) { sum += DoubleArray(4); sum.size - 1 }
            val s = sum[id]
            s[0] += m.positions[i * 3].toDouble(); s[1] += m.positions[i * 3 + 1].toDouble(); s[2] += m.positions[i * 3 + 2].toDouble(); s[3] += 1.0
            remap[i] = id
        }
        val pos = FloatArray(sum.size * 3)
        for (i in sum.indices) for (a in 0..2) pos[i * 3 + a] = (sum[i][a] / sum[i][3]).toFloat()
        val seen = HashSet<Triple<Int, Int, Int>>()
        val out = ArrayList<Int>()
        for (t in 0 until m.triangleCount) {
            val a = remap[m.triangles[t * 3]]; val b = remap[m.triangles[t * 3 + 1]]; val c = remap[m.triangles[t * 3 + 2]]
            if (a == b || b == c || a == c) continue
            val key = sorted3(a, b, c)
            if (!seen.add(key)) continue
            out += a; out += b; out += c
        }
        return MeshSpec(pos, out.toIntArray(), true, true)
    }

    private fun sorted3(a: Int, b: Int, c: Int): Triple<Int, Int, Int> {
        val l = intArrayOf(a, b, c); l.sort(); return Triple(l[0], l[1], l[2])
    }

    /** Centres on x and z, sits on y = 0 and scales the longest side to [TARGET_SIZE]. */
    internal fun normalise(m: MeshSpec): MeshSpec {
        val lo = FloatArray(3) { Float.MAX_VALUE }; val hi = FloatArray(3) { -Float.MAX_VALUE }
        for (i in m.positions.indices) { val a = i % 3; lo[a] = minOf(lo[a], m.positions[i]); hi[a] = maxOf(hi[a], m.positions[i]) }
        val longest = max(max(hi[0] - lo[0], hi[1] - lo[1]), hi[2] - lo[2])
        val k = if (longest > 1e-9f) TARGET_SIZE / longest else 1f
        val cx = (lo[0] + hi[0]) / 2f; val cz = (lo[2] + hi[2]) / 2f
        val out = FloatArray(m.positions.size)
        for (i in 0 until m.vertexCount) {
            out[i * 3] = (m.positions[i * 3] - cx) * k
            out[i * 3 + 1] = (m.positions[i * 3 + 1] - lo[1]) * k
            out[i * 3 + 2] = (m.positions[i * 3 + 2] - cz) * k
        }
        return MeshSpec(out, m.triangles, m.smooth, m.doubleSided)
    }

    private class View(val offset: Int, val end: Int, val stride: Int)

    private fun viewOf(views: List<Any?>, acc: Map<*, *>, bytes: ByteArray, binOffset: Int, binLength: Int): View {
        val v = views.getOrNull((acc["bufferView"] as? Double)?.toInt() ?: -1) as? Map<*, *> ?: throw GlbException("an accessor has no buffer view")
        if (int(v["buffer"]) != 0) throw GlbException("only the embedded buffer is supported")
        val vOff = (v["byteOffset"] as? Double)?.toLong() ?: 0L
        val aOff = (acc["byteOffset"] as? Double)?.toLong() ?: 0L
        val vLen = (v["byteLength"] as? Double)?.toLong() ?: throw GlbException("a buffer view has no length")
        if (vOff < 0 || aOff < 0 || vLen < 0 || vOff + vLen > binLength) throw GlbException("a buffer view runs past the binary data")
        val stride = (v["byteStride"] as? Double)?.toInt() ?: 0
        if (stride < 0) throw GlbException("bad byte stride")
        val start = binOffset + vOff + aOff
        if (start > Int.MAX_VALUE) throw GlbException("the file is too large")
        return View(start.toInt(), (binOffset + vOff + vLen).toInt().coerceAtMost(bytes.size), stride)
    }

    private fun list(v: Any?): List<Any?> = (v as? List<*>)?.map { it } ?: emptyList()
    private fun int(v: Any?): Int = (v as? Double)?.toInt() ?: throw GlbException("a number is missing in the GLB")

    private fun identity() = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)

    private fun localMatrix(node: Map<*, *>): FloatArray {
        val m = node["matrix"] as? List<*>
        if (m != null) {
            if (m.size != 16) throw GlbException("bad node matrix")
            return FloatArray(16) { ((m[it] as? Double) ?: throw GlbException("bad node matrix")).toFloat() }
        }
        fun vec(key: String, n: Int, def: FloatArray): FloatArray {
            val l = node[key] as? List<*> ?: return def
            if (l.size != n) throw GlbException("bad node $key")
            return FloatArray(n) { ((l[it] as? Double) ?: throw GlbException("bad node $key")).toFloat() }
        }
        val t = vec("translation", 3, floatArrayOf(0f, 0f, 0f))
        val q = vec("rotation", 4, floatArrayOf(0f, 0f, 0f, 1f))
        val s = vec("scale", 3, floatArrayOf(1f, 1f, 1f))
        val len = sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3])
        if (len < 1e-9f) throw GlbException("bad node rotation")
        val x = q[0] / len; val y = q[1] / len; val z = q[2] / len; val w = q[3] / len
        return floatArrayOf(
            (1 - 2 * (y * y + z * z)) * s[0], (2 * (x * y + z * w)) * s[0], (2 * (x * z - y * w)) * s[0], 0f,
            (2 * (x * y - z * w)) * s[1], (1 - 2 * (x * x + z * z)) * s[1], (2 * (y * z + x * w)) * s[1], 0f,
            (2 * (x * z + y * w)) * s[2], (2 * (y * z - x * w)) * s[2], (1 - 2 * (x * x + y * y)) * s[2], 0f,
            t[0], t[1], t[2], 1f,
        )
    }

    /** Column-major a * b. */
    private fun mul(a: FloatArray, b: FloatArray): FloatArray {
        val o = FloatArray(16)
        for (c in 0..3) for (r in 0..3) {
            var s = 0f
            for (k in 0..3) s += a[k * 4 + r] * b[c * 4 + k]
            o[c * 4 + r] = s
        }
        return o
    }

    private fun linearToSrgb(c: Float): Float =
        if (c <= 0.0031308f) 12.92f * c else (1.055 * Math.pow(c.toDouble(), 1.0 / 2.4) - 0.055).toFloat().coerceIn(0f, 1f)
}
