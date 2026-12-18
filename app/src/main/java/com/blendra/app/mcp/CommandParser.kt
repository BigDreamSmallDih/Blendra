package com.blendra.app.mcp

import com.blendra.app.scene.ObjectKind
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
            "create_object" -> {
                only(args, "kind", "name", "position", "rotation", "scale")
                Command.CreateObject(
                    kind = kind(args["kind"]),
                    name = name(args["name"]),
                    position = vec(args, "position", -TransformEditor.MAX_POSITION, TransformEditor.MAX_POSITION),
                    rotationDegrees = vec(args, "rotation", -CommandLimits.MAX_ROTATION_DEGREES, CommandLimits.MAX_ROTATION_DEGREES),
                    scale = vec(args, "scale", TransformEditor.MIN_SCALE, TransformEditor.MAX_SCALE),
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
            "inspect_scene" -> { only(args); Command.InspectScene }
            "export_scene" -> { only(args); Command.ExportScene }
            else -> throw Bad("unknown tool '${tool.take(40)}'")
        }
    }

    private fun only(args: Map<*, *>, vararg allowed: String) {
        val extra = args.keys.firstOrNull { it !in allowed }
        if (extra != null) throw Bad("unknown argument '${extra.toString().take(40)}'")
    }

    private fun kind(v: Any?): ObjectKind {
        val s = (v as? String)?.uppercase() ?: throw Bad("kind must be cube, sphere or cylinder")
        return ObjectKind.values().firstOrNull { it.name == s } ?: throw Bad("kind must be cube, sphere or cylinder")
    }

    private fun name(v: Any?): String? {
        if (v == null) return null
        val s = (v as? String)?.trim() ?: throw Bad("name must be text")
        if (s.isEmpty() || s.length > CommandLimits.MAX_NAME_LENGTH || s.any { it < ' ' }) throw Bad("name is invalid")
        return s
    }

    private fun id(args: Map<*, *>): Int {
        val d = args["id"] as? Double ?: throw Bad("id must be a number")
        if (d < 1 || d > Int.MAX_VALUE || d != Math.floor(d)) throw Bad("id must be a positive integer")
        return d.toInt()
    }

    private fun vec(args: Map<*, *>, key: String, min: Float, max: Float): Vec3? {
        val raw = args[key] ?: return null
        val l = raw as? List<*> ?: throw Bad("$key must be [x, y, z]")
        if (l.size != 3) throw Bad("$key must be [x, y, z]")
        val n = l.map {
            val d = it as? Double ?: throw Bad("$key must contain numbers")
            if (d < min || d > max) throw Bad("$key is out of range ($min to $max)")
            d.toFloat()
        }
        return Vec3(n[0], n[1], n[2])
    }
}
