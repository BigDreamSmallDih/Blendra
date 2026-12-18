package com.blendra.app.storage

import com.blendra.app.objects.MeshData
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.transform.RotationMath
import com.blendra.app.transform.Transform
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.sqrt

/** One object to export: its name, transform and mesh. Objects with the same [meshKey] share one glTF mesh. */
class ExportItem(
    val name: String,
    val transform: Transform,
    val meshKey: String,
    val mesh: MeshData,
    val material: ObjectMaterial = ObjectMaterial.DEFAULT,
)

/**
 * Writes a binary glTF 2.0 (.glb) file: one node per object (translation / rotation quaternion /
 * scale), shared geometry per [ExportItem.meshKey] with POSITION, NORMAL and indices, and one PBR
 * material per distinct [ExportItem.material]. Coordinates stay Y-up, which is what glTF uses.
 */
object GlbExporter {
    private const val MAGIC = 0x46546C67   // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A
    private const val CHUNK_BIN = 0x004E4942

    fun export(items: List<ExportItem>): ByteArray {
        val bin = ByteArrayOutputStream()
        val bufferViews = ArrayList<String>()
        val accessors = ArrayList<String>()
        val meshes = ArrayList<String>()
        val geometry = HashMap<String, Triple<Int, Int, Int>>() // meshKey -> POSITION, NORMAL, indices accessors
        val meshIndex = LinkedHashMap<Pair<String, ObjectMaterial>, Int>()
        val materialIndex = LinkedHashMap<ObjectMaterial, Int>()
        val materials = ArrayList<String>()

        fun align4() { while (bin.size() % 4 != 0) bin.write(0) }

        fun addView(bytes: ByteArray, target: Int): Int {
            align4()
            val offset = bin.size()
            bin.write(bytes)
            bufferViews += "{\"buffer\":0,\"byteOffset\":$offset,\"byteLength\":${bytes.size},\"target\":$target}"
            return bufferViews.lastIndex
        }

        for (item in items) {
            if (item.meshKey in geometry) continue
            val m = item.mesh
            val n = m.vertexCount

            val posBytes = floatBytes(m.positions)
            val normals = FloatArray(n * 3)
            for (v in 0 until n) {
                val x = m.tangentFrames[v * 4] / 32767f
                val y = m.tangentFrames[v * 4 + 1] / 32767f
                val z = m.tangentFrames[v * 4 + 2] / 32767f
                val w = m.tangentFrames[v * 4 + 3] / 32767f
                // The tangent frame quaternion rotates +Z onto the normal.
                var nx = 2f * (x * z + w * y)
                var ny = 2f * (y * z - w * x)
                var nz = 1f - 2f * (x * x + y * y)
                val len = sqrt(nx * nx + ny * ny + nz * nz).let { if (it > 1e-6f) it else 1f }
                nx /= len; ny /= len; nz /= len
                normals[v * 3] = nx; normals[v * 3 + 1] = ny; normals[v * 3 + 2] = nz
            }
            val idxBuf = ByteBuffer.allocate(m.indices.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            m.indices.forEach { idxBuf.putShort(it) }

            val min = FloatArray(3) { Float.POSITIVE_INFINITY }
            val maxv = FloatArray(3) { Float.NEGATIVE_INFINITY }
            for (v in 0 until n) for (c in 0..2) {
                val f = m.positions[v * 3 + c]
                if (f < min[c]) min[c] = f
                if (f > maxv[c]) maxv[c] = f
            }

            val posView = addView(posBytes, 34962)
            val nrmView = addView(floatBytes(normals), 34962)
            val idxView = addView(idxBuf.array(), 34963)

            accessors += "{\"bufferView\":$posView,\"componentType\":5126,\"count\":$n,\"type\":\"VEC3\"," +
                "\"min\":${floats(min)},\"max\":${floats(maxv)}}"
            val posAcc = accessors.lastIndex
            accessors += "{\"bufferView\":$nrmView,\"componentType\":5126,\"count\":$n,\"type\":\"VEC3\"}"
            val nrmAcc = accessors.lastIndex
            accessors += "{\"bufferView\":$idxView,\"componentType\":5123,\"count\":${m.indices.size},\"type\":\"SCALAR\"}"
            val idxAcc = accessors.lastIndex

            geometry[item.meshKey] = Triple(posAcc, nrmAcc, idxAcc)
        }
        align4()

        // One glTF mesh per (geometry, material) pair; the accessors are shared.
        for (item in items) {
            val key = item.meshKey to item.material
            if (key in meshIndex) continue
            val matIdx = materialIndex.getOrPut(item.material) {
                val c = item.material.linear()
                materials += "{\"name\":${Json.quote(item.material.hex())},\"pbrMetallicRoughness\":{" +
                    "\"baseColorFactor\":${floats(floatArrayOf(c[0], c[1], c[2], 1f))}," +
                    "\"metallicFactor\":${Json.number(item.material.metallic)}," +
                    "\"roughnessFactor\":${Json.number(item.material.roughness)}}}"
                materials.lastIndex
            }
            val (posAcc, nrmAcc, idxAcc) = geometry.getValue(item.meshKey)
            meshes += "{\"name\":${Json.quote(item.meshKey)},\"primitives\":[{\"attributes\":" +
                "{\"POSITION\":$posAcc,\"NORMAL\":$nrmAcc},\"indices\":$idxAcc,\"material\":$matIdx,\"mode\":4}]}"
            meshIndex[key] = meshes.lastIndex
        }

        val nodes = items.map { item ->
            val t = item.transform
            val q = quaternion(RotationMath.fromEuler(t.rotationDegrees))
            "{\"name\":${Json.quote(item.name)},\"mesh\":${meshIndex.getValue(item.meshKey to item.material)}," +
                "\"translation\":${floats(floatArrayOf(t.position.x, t.position.y, t.position.z))}," +
                "\"rotation\":${floats(q)}," +
                "\"scale\":${floats(floatArrayOf(t.scale.x, t.scale.y, t.scale.z))}}"
        }

        val json = buildString {
            append("{\"asset\":{\"version\":\"2.0\",\"generator\":\"Blendra\"}")
            append(",\"scene\":0,\"scenes\":[{\"nodes\":[")
            append(nodes.indices.joinToString(","))
            append("]}]")
            if (nodes.isNotEmpty()) {
                append(",\"nodes\":[").append(nodes.joinToString(",")).append(']')
                append(",\"meshes\":[").append(meshes.joinToString(",")).append(']')
                append(",\"accessors\":[").append(accessors.joinToString(",")).append(']')
                append(",\"bufferViews\":[").append(bufferViews.joinToString(",")).append(']')
                append(",\"buffers\":[{\"byteLength\":${bin.size()}}]")
                append(",\"materials\":[").append(materials.joinToString(",")).append(']')
            }
            append('}')
        }

        val jsonBytes = pad(json.toByteArray(Charsets.UTF_8), ' '.code.toByte())
        val binBytes = bin.toByteArray()
        val hasBin = binBytes.isNotEmpty()
        val total = 12 + 8 + jsonBytes.size + if (hasBin) 8 + binBytes.size else 0

        val out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(MAGIC).putInt(2).putInt(total)
        out.putInt(jsonBytes.size).putInt(CHUNK_JSON).put(jsonBytes)
        if (hasBin) out.putInt(binBytes.size).putInt(CHUNK_BIN).put(binBytes)
        return out.array()
    }

    /** Unit quaternion (x, y, z, w) from a row-major 3x3 rotation matrix. */
    internal fun quaternion(r: FloatArray): FloatArray {
        val trace = r[0] + r[4] + r[8]
        val q = FloatArray(4)
        if (trace > 0f) {
            val s = sqrt(trace + 1f) * 2f
            q[3] = 0.25f * s
            q[0] = (r[7] - r[5]) / s; q[1] = (r[2] - r[6]) / s; q[2] = (r[3] - r[1]) / s
        } else if (r[0] > r[4] && r[0] > r[8]) {
            val s = sqrt(1f + r[0] - r[4] - r[8]) * 2f
            q[3] = (r[7] - r[5]) / s; q[0] = 0.25f * s
            q[1] = (r[1] + r[3]) / s; q[2] = (r[2] + r[6]) / s
        } else if (r[4] > r[8]) {
            val s = sqrt(1f + r[4] - r[0] - r[8]) * 2f
            q[3] = (r[2] - r[6]) / s; q[0] = (r[1] + r[3]) / s
            q[1] = 0.25f * s; q[2] = (r[5] + r[7]) / s
        } else {
            val s = sqrt(1f + r[8] - r[0] - r[4]) * 2f
            q[3] = (r[3] - r[1]) / s; q[0] = (r[2] + r[6]) / s
            q[1] = (r[5] + r[7]) / s; q[2] = 0.25f * s
        }
        val len = sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3])
        for (i in 0..3) q[i] /= max(len, 1e-9f)
        return q
    }

    private fun floats(a: FloatArray) = a.joinToString(",", "[", "]") { Json.number(it) }

    private fun floatBytes(a: FloatArray): ByteArray {
        val b = ByteBuffer.allocate(a.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        a.forEach { b.putFloat(it) }
        return b.array()
    }

    private fun pad(bytes: ByteArray, fill: Byte): ByteArray {
        val padded = (bytes.size + 3) / 4 * 4
        return if (padded == bytes.size) bytes else bytes.copyOf(padded).also { for (i in bytes.size until padded) it[i] = fill }
    }
}
