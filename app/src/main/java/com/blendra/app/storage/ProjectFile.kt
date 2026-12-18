package com.blendra.app.storage

import com.blendra.app.edit.ObjectSpec
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3

/**
 * The Blendra project format: a small JSON document listing the scene's primitives.
 *
 * ```
 * {"format":"blendra-project","version":1,"objects":[
 *   {"id":1,"name":"Cube","kind":"CUBE","position":[0,0.5,0],"rotation":[0,0,0],"scale":[1,1,1],"visible":true}]}
 * ```
 *
 * Reading is strict: anything malformed is rejected with [ProjectFormatException] and nothing is loaded.
 */
object ProjectFile {
    const val FORMAT = "blendra-project"
    /** Version 2 adds per-object `material`. Version 1 files (no material) still load. */
    const val VERSION = 2
    const val MAX_OBJECTS = 5000
    const val MAX_NAME_LENGTH = 200
    /** Reject files larger than this before parsing. */
    const val MAX_BYTES = 8 * 1024 * 1024

    class ProjectFormatException(message: String) : Exception(message)

    fun encode(objects: List<ObjectSpec>): String {
        val sb = StringBuilder()
        sb.append("{\"format\":").append(Json.quote(FORMAT)).append(",\"version\":").append(VERSION).append(",\"objects\":[")
        objects.forEachIndexed { i, o ->
            if (i > 0) sb.append(',')
            sb.append("{\"id\":").append(o.id)
                .append(",\"name\":").append(Json.quote(o.name))
                .append(",\"kind\":").append(Json.quote(o.kind.name))
                .append(",\"position\":").append(vec(o.transform.position))
                .append(",\"rotation\":").append(vec(o.transform.rotationDegrees))
                .append(",\"scale\":").append(vec(o.transform.scale))
                .append(",\"material\":{\"color\":").append(Json.quote(o.material.hex()))
                .append(",\"roughness\":").append(Json.number(o.material.roughness))
                .append(",\"metallic\":").append(Json.number(o.material.metallic)).append('}')
                .append(",\"visible\":").append(o.visible)
                .append('}')
        }
        return sb.append("]}").toString()
    }

    fun decode(text: String): List<ObjectSpec> {
        val root = try { Json.parse(text) } catch (e: Json.ParseException) {
            throw ProjectFormatException("not a valid project file (${e.message})")
        }
        val map = root as? Map<*, *> ?: throw ProjectFormatException("not a Blendra project file")
        if (map["format"] != FORMAT) throw ProjectFormatException("not a Blendra project file")
        val version = (map["version"] as? Double)?.toInt() ?: throw ProjectFormatException("missing version")
        if (version !in 1..VERSION) throw ProjectFormatException("unsupported project version $version")
        val list = map["objects"] as? List<*> ?: throw ProjectFormatException("missing objects")
        if (list.size > MAX_OBJECTS) throw ProjectFormatException("too many objects (${list.size})")

        val seen = HashSet<Int>()
        return list.mapIndexed { i, item ->
            val o = item as? Map<*, *> ?: throw ProjectFormatException("object $i is not an object")
            val idD = o["id"] as? Double ?: throw ProjectFormatException("object $i has no id")
            val id = idD.toInt()
            if (id < 1 || id.toDouble() != idD) throw ProjectFormatException("object $i has an invalid id")
            if (!seen.add(id)) throw ProjectFormatException("duplicate object id $id")
            val name = (o["name"] as? String)?.trim().orEmpty()
            if (name.isEmpty() || name.length > MAX_NAME_LENGTH) throw ProjectFormatException("object $i has an invalid name")
            val kind = ObjectKind.values().firstOrNull { it.name == o["kind"] }
                ?: throw ProjectFormatException("object $i has an unknown kind")
            val scale = vec(o["scale"], "scale", i)
            if (scale.x <= 0f || scale.y <= 0f || scale.z <= 0f) throw ProjectFormatException("object $i has a non-positive scale")
            val visible = o["visible"] as? Boolean ?: true
            ObjectSpec(id, name, kind, Transform(vec(o["position"], "position", i), vec(o["rotation"], "rotation", i), scale), visible, material(o["material"], i))
        }
    }

    private fun material(raw: Any?, index: Int): ObjectMaterial {
        if (raw == null) return ObjectMaterial.DEFAULT
        val m = raw as? Map<*, *> ?: throw ProjectFormatException("object $index has an invalid material")
        val rgb = (m["color"] as? String)?.let { ObjectMaterial.parseHex(it) }
            ?: throw ProjectFormatException("object $index has an invalid material colour")
        fun unit(key: String, default: Float): Float {
            val v = m[key] ?: return default
            val d = v as? Double ?: throw ProjectFormatException("object $index: $key must be a number")
            if (d < 0.0 || d > 1.0) throw ProjectFormatException("object $index: $key must be 0..1")
            return d.toFloat()
        }
        return ObjectMaterial(rgb[0], rgb[1], rgb[2], unit("roughness", 0.55f), unit("metallic", 0f))
    }

    private fun vec(v: Vec3) = "[${Json.number(v.x)},${Json.number(v.y)},${Json.number(v.z)}]"

    private fun vec(raw: Any?, field: String, index: Int): Vec3 {
        val l = raw as? List<*> ?: throw ProjectFormatException("object $index has no $field")
        if (l.size != 3) throw ProjectFormatException("object $index: $field needs 3 numbers")
        val n = l.map {
            val d = it as? Double ?: throw ProjectFormatException("object $index: $field must be numbers")
            if (kotlin.math.abs(d) > 1.0e6) throw ProjectFormatException("object $index: $field is out of range")
            d.toFloat()
        }
        return Vec3(n[0], n[1], n[2])
    }
}
