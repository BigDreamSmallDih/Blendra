package com.blendra.app.mcp

import com.blendra.app.render.LightingSettings
import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.storage.Json
import com.blendra.app.transform.TransformEditor
import com.blendra.app.transform.Vec3

/**
 * Turns a request from the relay into a validated [Command].
 *
 * Request shape: `{"tool":"transform_object","args":{...}}`. The tool name must be in the allow-list,
 * unknown argument names are rejected, every number must be finite and in range. Nothing is clamped
 * silently: out-of-range input is an error the client sees.
 */
object CommandParser {
    sealed interface Result {
        data class Ok(val command: Command) : Result
        data class Invalid(val message: String) : Result
    }

    fun parse(text: String): Result {
        if (text.length > CommandLimits.MAX_REQUEST_CHARS) return Result.Invalid("request is too large")
        return try {
            Result.Ok(build(text))
        } catch (e: Json.ParseException) {
            Result.Invalid("request is not valid JSON")
        } catch (e: Bad) {
            Result.Invalid(e.message ?: "invalid request")
        }
    }

    /** Validates a request whose JSON is already split into [tool] and [args] (as the relay sends it). */
    fun parseRequest(tool: String, args: Any?): Result = try {
        Result.Ok(build(mapOf("tool" to tool, "args" to args)))
    } catch (e: Bad) {
        Result.Invalid(e.message ?: "invalid request")
    }

    private class Bad(message: String) : Exception(message)

    private fun build(text: String): Command =
        build(Json.parse(text) as? Map<*, *> ?: throw Bad("request must be an object"))

    private fun build(root: Map<*, *>): Command {
        val tool = root["tool"] as? String ?: throw Bad("missing tool")
        val args = when (val a = root["args"]) {
            null -> emptyMap<Any?, Any?>()
            is Map<*, *> -> a
            else -> throw Bad("args must be an object")
        }
        return when (tool) {
            "create_object" -> createObject(args)
            "create_objects" -> {
                only(args, "objects")
                val list = args["objects"] as? List<*> ?: throw Bad("objects must be a list")
                if (list.isEmpty() || list.size > CommandLimits.MAX_BATCH) throw Bad("objects needs 1 to ${CommandLimits.MAX_BATCH} entries")
                Command.CreateObjects(
                    list.mapIndexed { i, item ->
                        val a = item as? Map<*, *> ?: throw Bad("objects[$i] must be an object")
                        try { createObject(a) } catch (e: Bad) { throw Bad("objects[$i]: ${e.message}") }
                    },
                )
            }
            "frame_all" -> { only(args); Command.FrameAll }
            "set_material" -> {
                only(args, "id", "color", "roughness", "metallic")
                val p = patch(args)
                if (p.isEmpty) throw Bad("set_material needs color, roughness or metallic")
                Command.SetMaterial(id(args), p)
            }
            "transform_objects" -> {
                only(args, "ids", "offset", "rotation", "scale_factor", "pivot")
                val c = Command.TransformObjects(
                    ids = ids(args, min = 1),
                    offset = vec(args, "offset", -2 * TransformEditor.MAX_POSITION, 2 * TransformEditor.MAX_POSITION),
                    rotationDegrees = vec(args, "rotation", -360f, 360f),
                    scaleFactor = number(args, "scale_factor", 0.01f, 100f),
                    pivot = vec(args, "pivot", -TransformEditor.MAX_POSITION, TransformEditor.MAX_POSITION),
                )
                if (c.offset == null && c.rotationDegrees == null && c.scaleFactor == null) {
                    throw Bad("transform_objects needs offset, rotation or scale_factor")
                }
                c
            }
            "apply_material_preset" -> {
                only(args, "ids", "preset", "color")
                val preset = args["preset"] as? String ?: throw Bad("preset must be one of: ${MaterialPresets.names.joinToString(", ")}")
                if (preset !in MaterialPresets.all) throw Bad("preset must be one of: ${MaterialPresets.names.joinToString(", ")}")
                Command.ApplyMaterialPreset(ids(args, min = 1), preset, patch(args).color)
            }
            "set_lighting" -> {
                only(args, "sun_intensity", "sun_direction", "ambient_intensity", "shadows")
                val shadows = if (!args.containsKey("shadows") || args["shadows"] == null) null
                    else args["shadows"] as? Boolean ?: throw Bad("shadows must be true or false")
                val c = Command.SetLighting(
                    sunIntensity = number(args, "sun_intensity", 0f, LightingSettings.MAX_INTENSITY),
                    sunDirection = vec(args, "sun_direction", -10f, 10f)?.let { d ->
                        val len = kotlin.math.sqrt(d.x * d.x + d.y * d.y + d.z * d.z)
                        if (len < 1e-6f) throw Bad("sun_direction must not be [0, 0, 0]")
                        Vec3(d.x / len, d.y / len, d.z / len)
                    },
                    ambientIntensity = number(args, "ambient_intensity", 0f, LightingSettings.MAX_INTENSITY),
                    shadows = shadows,
                )
                if (c.sunIntensity == null && c.sunDirection == null && c.ambientIntensity == null && c.shadows == null) {
                    throw Bad("set_lighting needs sun_intensity, sun_direction, ambient_intensity or shadows")
                }
                c
            }
            "rename_object" -> {
                only(args, "id", "name")
                Command.RenameObject(id(args), name(args["name"]) ?: throw Bad("name is required"))
            }
            "set_visibility" -> {
                only(args, "id", "visible")
                Command.SetVisibility(id(args), args["visible"] as? Boolean ?: throw Bad("visible must be true or false"))
            }
            "duplicate_object" -> { only(args, "id"); Command.DuplicateObject(id(args)) }
            "select_object" -> {
                only(args, "id")
                Command.SelectObject(if (args["id"] == null) null else id(args))
            }
            "set_camera" -> {
                only(args, "yaw", "pitch", "focus_id", "distance")
                Command.SetCamera(
                    yawDegrees = number(args, "yaw", -360f, 360f, required = true)!!,
                    pitchDegrees = number(args, "pitch", -85f, 85f, required = true)!!,
                    focusId = if (args["focus_id"] == null) null else id(args, "focus_id"),
                    distance = number(args, "distance", 1.5f, 40f),
                )
            }
            "undo" -> { only(args); Command.Undo }
            "redo" -> { only(args); Command.Redo }
            "screenshot" -> {
                only(args, "hide_grid", "hide_selection")
                Command.Screenshot(
                    hideGrid = flag(args, "hide_grid", false),
                    hideSelection = flag(args, "hide_selection", true),
                )
            }
            "delete_object" -> {
                only(args, "id")
                Command.DeleteObject(id(args))
            }
            "transform_object" -> {
                only(args, "id", "position", "rotation", "scale")
                val c = Command.TransformObject(
                    id = id(args),
                    position = vec(args, "position", -TransformEditor.MAX_POSITION, TransformEditor.MAX_POSITION),
                    rotationDegrees = vec(args, "rotation", -CommandLimits.MAX_ROTATION_DEGREES, CommandLimits.MAX_ROTATION_DEGREES),
                    scale = vec(args, "scale", TransformEditor.MIN_SCALE, TransformEditor.MAX_SCALE),
                )
                if (c.position == null && c.rotationDegrees == null && c.scale == null) {
                    throw Bad("transform_object needs position, rotation or scale")
                }
                c
            }
            "create_mesh" -> {
                only(args, "name", "vertices", "faces", "smooth", "double_sided", "color", "roughness", "metallic")
                Command.CreateMesh(name(args["name"]), meshSpec(args), patch(args).takeUnless { it.isEmpty })
            }
            "update_mesh" -> {
                only(args, "id", "vertices", "faces", "smooth", "double_sided")
                Command.UpdateMesh(id(args), meshSpec(args))
            }
            "join_objects" -> {
                only(args, "ids", "name", "hide_sources")
                Command.JoinObjects(ids(args, min = 2), name(args["name"]), flag(args, "hide_sources", true))
            }
            "mirror_object" -> {
                only(args, "id", "axis", "about", "join", "name")
                val axis = when (args["axis"]) { "x" -> 0; "y" -> 1; "z" -> 2; else -> throw Bad("axis must be x, y or z") }
                Command.MirrorObject(id(args), axis, number(args, "about", -1000f, 1000f) ?: 0f, flag(args, "join", false), name(args["name"]))
            }
            "convert_to_mesh" -> { only(args, "id", "hide_source"); Command.ConvertToMesh(id(args), flag(args, "hide_source", true)) }
            "subdivide_mesh" -> {
                only(args, "id", "levels")
                val levels = number(args, "levels", 1f, 3f) ?: 1f
                if (levels != Math.floor(levels.toDouble()).toFloat()) throw Bad("levels must be a whole number")
                Command.SubdivideMesh(id(args), levels.toInt())
            }
            "smooth_mesh" -> {
                only(args, "id", "iterations", "strength", "shading")
                val it = number(args, "iterations", 1f, 20f) ?: 3f
                if (it != Math.floor(it.toDouble()).toFloat()) throw Bad("iterations must be a whole number")
                Command.SmoothMesh(id(args), it.toInt(), number(args, "strength", 0.05f, 1f) ?: 0.5f, flag(args, "shading", true))
            }
            "bevel_mesh" -> {
                only(args, "id", "amount", "angle")
                Command.BevelMesh(id(args), number(args, "amount", 0.001f, 50f, required = true)!!, number(args, "angle", 5f, 120f) ?: 30f)
            }
            "array_object" -> {
                only(args, "id", "mode", "count", "offset", "axis", "center", "name")
                val mode = args["mode"] as? String ?: "linear"
                if (mode != "linear" && mode != "radial") throw Bad("mode must be linear or radial")
                val count = number(args, "count", 2f, 50f, required = true)!!
                if (count != Math.floor(count.toDouble()).toFloat()) throw Bad("count must be a whole number")
                fun vec(key: String, def: FloatArray): FloatArray {
                    val raw = args[key] ?: return def
                    val l = raw as? List<*> ?: throw Bad("$key must be [x, y, z]")
                    if (l.size != 3) throw Bad("$key must be [x, y, z]")
                    return FloatArray(3) { pair(l[it], "$key[$it]", -1000f, 1000f) }
                }
                val axisName = args["axis"] as? String ?: "y"
                val axis = "xyz".indexOf(axisName).takeIf { axisName.length == 1 && it >= 0 } ?: throw Bad("axis must be x, y or z")
                val name = (args["name"] as? String)?.also { if (it.isBlank() || it.length > 100) throw Bad("name must be 1 to 100 characters") }
                Command.ArrayObject(id(args), mode, count.toInt(), vec("offset", floatArrayOf(2f, 0f, 0f)), axis, vec("center", floatArrayOf(0f, 0f, 0f)), name)
            }
            "deform_mesh" -> {
                only(args, "id", "mode", "axis", "amount")
                val mode = args["mode"] as? String ?: throw Bad("mode must be taper or twist")
                if (mode != "taper" && mode != "twist") throw Bad("mode must be taper or twist")
                val axisName = args["axis"] as? String ?: "y"
                val axis = "xyz".indexOf(axisName).takeIf { axisName.length == 1 && it >= 0 } ?: throw Bad("axis must be x, y or z")
                val limit = if (mode == "taper") 0.95f else 360f
                Command.DeformMesh(id(args), mode, axis, number(args, "amount", -limit, limit, required = true)!!)
            }
            "get_mesh" -> { only(args, "id"); Command.GetMesh(id(args)) }
            "create_lathe" -> {
                only(args, "name", "profile", "segments", "smooth", "color", "roughness", "metallic")
                val raw = args["profile"] as? List<*> ?: throw Bad("profile must be a list of [radius, y]")
                if (raw.size < 2 || raw.size > MAX_PROFILE_POINTS) throw Bad("profile needs 2 to $MAX_PROFILE_POINTS points")
                val profile = raw.mapIndexed { i, p ->
                    val l = p as? List<*> ?: throw Bad("profile[$i] must be [radius, y]")
                    if (l.size != 2) throw Bad("profile[$i] must be [radius, y]")
                    val r = pair(l[0], "profile[$i] radius", 0f, CustomMesh.MAX_COORD)
                    val y = pair(l[1], "profile[$i] y", -CustomMesh.MAX_COORD, CustomMesh.MAX_COORD)
                    floatArrayOf(r, y)
                }
                val segments = number(args, "segments", 3f, 64f)?.let {
                    if (it != Math.floor(it.toDouble()).toFloat()) throw Bad("segments must be a whole number")
                    it.toInt()
                } ?: 24
                val spec = MeshGenerators.lathe(profile, segments, flag(args, "smooth", true))
                checkSize(spec)
                Command.CreateMesh(name(args["name"]), spec, patch(args).takeUnless { it.isEmpty })
            }
            "create_extrude" -> {
                only(args, "name", "outline", "height", "base_y", "smooth", "color", "roughness", "metallic")
                val raw = args["outline"] as? List<*> ?: throw Bad("outline must be a list of [x, z]")
                if (raw.size < 3 || raw.size > MAX_PROFILE_POINTS) throw Bad("outline needs 3 to $MAX_PROFILE_POINTS points")
                val outline = raw.mapIndexed { i, p ->
                    val l = p as? List<*> ?: throw Bad("outline[$i] must be [x, z]")
                    if (l.size != 2) throw Bad("outline[$i] must be [x, z]")
                    floatArrayOf(
                        pair(l[0], "outline[$i] x", -CustomMesh.MAX_COORD, CustomMesh.MAX_COORD),
                        pair(l[1], "outline[$i] z", -CustomMesh.MAX_COORD, CustomMesh.MAX_COORD),
                    )
                }
                if (kotlin.math.abs(MeshGenerators.area(outline)) < 1e-6f) throw Bad("outline has no area")
                val height = number(args, "height", 0.01f, CustomMesh.MAX_COORD, required = true)!!
                val baseY = number(args, "base_y", -CustomMesh.MAX_COORD, CustomMesh.MAX_COORD) ?: 0f
                val spec = MeshGenerators.extrude(outline, baseY, height, flag(args, "smooth", false))
                checkSize(spec)
                Command.CreateMesh(name(args["name"]), spec, patch(args).takeUnless { it.isEmpty })
            }
            "inspect_scene" -> { only(args); Command.InspectScene }
            "export_scene" -> { only(args); Command.ExportScene }
            else -> throw Bad("unknown tool '${tool.take(40)}'")
        }
    }

    private fun createObject(args: Map<*, *>): Command.CreateObject {
        only(args, "kind", "name", "position", "rotation", "scale", "color", "roughness", "metallic")
        return Command.CreateObject(
            kind = kind(args["kind"]),
            name = name(args["name"]),
            position = vec(args, "position", -TransformEditor.MAX_POSITION, TransformEditor.MAX_POSITION),
            rotationDegrees = vec(args, "rotation", -CommandLimits.MAX_ROTATION_DEGREES, CommandLimits.MAX_ROTATION_DEGREES),
            scale = vec(args, "scale", TransformEditor.MIN_SCALE, TransformEditor.MAX_SCALE),
            material = patch(args).takeUnless { it.isEmpty },
        )
    }

    private const val MAX_PROFILE_POINTS = 64

    private fun pair(v: Any?, label: String, min: Float, max: Float): Float {
        val d = v as? Double ?: throw Bad("$label must be a number")
        if (!d.isFinite()) throw Bad("$label must be a finite number")
        val f = d.toFloat()
        if (f < min || f > max) throw Bad("$label is out of range ($min to $max)")
        return f
    }

    private fun checkSize(spec: MeshSpec) {
        if (spec.vertexCount > CustomMesh.MAX_VERTICES || spec.triangleCount > CustomMesh.MAX_TRIANGLES) {
            throw Bad("the mesh is too big (max ${CustomMesh.MAX_VERTICES} vertices, ${CustomMesh.MAX_TRIANGLES} triangles)")
        }
        if (spec.triangleCount == 0) throw Bad("the mesh has no faces")
    }

    /** vertices: [[x,y,z],...]; faces: [[i,j,k,...],...] (3 to 8 corners, counter-clockwise seen from outside, convex). */
    private fun meshSpec(args: Map<*, *>): MeshSpec {
        val rawV = args["vertices"] as? List<*> ?: throw Bad("vertices must be a list of [x, y, z]")
        if (rawV.size < 3 || rawV.size > CustomMesh.MAX_VERTICES) throw Bad("vertices needs 3 to ${CustomMesh.MAX_VERTICES} points")
        val pos = FloatArray(rawV.size * 3)
        rawV.forEachIndexed { i, v ->
            val l = v as? List<*> ?: throw Bad("vertices[$i] must be [x, y, z]")
            if (l.size != 3) throw Bad("vertices[$i] must be [x, y, z]")
            for (k in 0..2) pos[i * 3 + k] = pair(l[k], "vertices[$i]", -CustomMesh.MAX_COORD, CustomMesh.MAX_COORD)
        }
        val rawF = args["faces"] as? List<*> ?: throw Bad("faces must be a list of index lists")
        if (rawF.isEmpty()) throw Bad("the mesh has no faces")
        val tris = ArrayList<Int>()
        rawF.forEachIndexed { i, f ->
            val l = f as? List<*> ?: throw Bad("faces[$i] must be a list of vertex indices")
            if (l.size < 3 || l.size > CustomMesh.MAX_FACE_SIZE) throw Bad("faces[$i] needs 3 to ${CustomMesh.MAX_FACE_SIZE} indices")
            val idx = l.map {
                val d = it as? Double ?: throw Bad("faces[$i] must contain whole numbers")
                if (d != Math.floor(d) || d < 0 || d >= rawV.size) throw Bad("faces[$i] refers to a vertex that does not exist")
                d.toInt()
            }
            if (idx.toSet().size != idx.size) throw Bad("faces[$i] repeats a vertex")
            for (k in 1 until idx.size - 1) { tris += idx[0]; tris += idx[k]; tris += idx[k + 1] }
            if (tris.size / 3 > CustomMesh.MAX_TRIANGLES) throw Bad("too many triangles (max ${CustomMesh.MAX_TRIANGLES})")
        }
        return MeshSpec(pos, tris.toIntArray(), flag(args, "smooth", false), flag(args, "double_sided", false))
    }

    private fun only(args: Map<*, *>, vararg allowed: String) {
        val extra = args.keys.firstOrNull { it !in allowed }
        if (extra != null) throw Bad("unknown argument '${extra.toString().take(40)}'")
    }

    private fun kind(v: Any?): ObjectKind {
        val s = (v as? String)?.uppercase() ?: throw Bad("kind must be one of: cube, sphere, cylinder, cone, torus, plane, capsule, wedge")
        return ObjectKind.values().firstOrNull { it.name == s && it != ObjectKind.MESH } ?: throw Bad("kind must be one of: cube, sphere, cylinder, cone, torus, plane, capsule, wedge")
    }

    private fun name(v: Any?): String? {
        if (v == null) return null
        val s = (v as? String)?.trim() ?: throw Bad("name must be text")
        if (s.isEmpty() || s.length > CommandLimits.MAX_NAME_LENGTH || s.any { it < ' ' }) throw Bad("name is invalid")
        return s
    }

    private fun patch(args: Map<*, *>): MaterialPatch {
        val color = args["color"]?.let {
            val rgb = (it as? String)?.let(ObjectMaterial::parseHex) ?: throw Bad("color must look like #RRGGBB")
            ObjectMaterial(rgb[0], rgb[1], rgb[2]).hex()
        }
        return MaterialPatch(color, number(args, "roughness", 0f, 1f), number(args, "metallic", 0f, 1f))
    }

    private fun number(args: Map<*, *>, key: String, min: Float, max: Float, required: Boolean = false): Float? {
        val raw = args[key] ?: return if (required) throw Bad("$key is required") else null
        val d = raw as? Double ?: throw Bad("$key must be a number")
        if (!d.isFinite()) throw Bad("$key must be a finite number")
        val f = d.toFloat()
        if (f < min || f > max) throw Bad("$key must be between $min and $max")
        return f
    }

    private fun flag(args: Map<*, *>, key: String, default: Boolean): Boolean {
        if (!args.containsKey(key) || args[key] == null) return default
        return args[key] as? Boolean ?: throw Bad("$key must be true or false")
    }

    /** A list of distinct object ids, [min] to [CommandLimits.MAX_BATCH] of them. */
    private fun ids(args: Map<*, *>, min: Int): List<Int> {
        val raw = args["ids"] as? List<*> ?: throw Bad("ids must be a list of object ids")
        if (raw.size < min || raw.size > CommandLimits.MAX_BATCH) throw Bad("ids needs $min to ${CommandLimits.MAX_BATCH} objects")
        val ids = raw.map { id(mapOf("id" to it)) }
        if (ids.toSet().size != ids.size) throw Bad("ids must not repeat")
        return ids
    }

    private fun id(args: Map<*, *>, key: String = "id"): Int {
        val d = args[key] as? Double ?: throw Bad("$key must be a number")
        if (d < 1 || d > Int.MAX_VALUE || d != Math.floor(d)) throw Bad("$key must be a positive integer")
        return d.toInt()
    }

    private fun vec(args: Map<*, *>, key: String, min: Float, max: Float): Vec3? {
        val raw = args[key] ?: return null
        val l = raw as? List<*> ?: throw Bad("$key must be [x, y, z]")
        if (l.size != 3) throw Bad("$key must be [x, y, z]")
        val n = l.map {
            val d = it as? Double ?: throw Bad("$key must contain numbers")
            if (!d.isFinite()) throw Bad("$key must contain finite numbers")
            val f = d.toFloat()
            if (f < min || f > max) throw Bad("$key is out of range ($min to $max)")
            d.toFloat()
        }
        return Vec3(n[0], n[1], n[2])
    }
}
