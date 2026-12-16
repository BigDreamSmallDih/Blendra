package com.blendra.app.mcp

import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.SceneObject
import com.blendra.app.storage.Json
import com.blendra.app.transform.Transform
import java.util.Base64

/** The scene operations remote commands may use; implemented by the viewport session. */
interface SceneControl {
    val objects: List<SceneObject>
    fun create(kind: ObjectKind, name: String?, transform: Transform): SceneObject
    fun delete(id: Int): Boolean
    fun setTransform(id: Int, transform: Transform): Boolean
    /** Binary glTF of the visible objects, or null when there is nothing to export. */
    fun exportGlb(): ByteArray?
}

/**
 * Executes validated [Command]s. Destructive commands do not run directly: they return
 * [Outcome.NeedsConfirmation], and nothing changes until the user accepts on the device.
 */
class CommandRunner(private val scene: SceneControl) {

    sealed interface Outcome {
        /** [json] is the JSON text returned to the client. */
        data class Success(val json: String) : Outcome
        data class Failure(val message: String) : Outcome
        /** Show [prompt] to the user; run [onConfirm] if they accept, report a refusal otherwise. */
        class NeedsConfirmation(val prompt: String, val onConfirm: () -> Outcome) : Outcome
    }

    fun run(command: Command): Outcome = when (command) {
        is Command.CreateObject -> create(command)
        is Command.DeleteObject -> delete(command)
        is Command.TransformObject -> transform(command)
        Command.InspectScene -> Outcome.Success(inspect())
        Command.ExportScene -> export()
    }

    private fun create(c: Command.CreateObject): Outcome {
        if (scene.objects.size >= CommandLimits.MAX_OBJECTS) {
            return Outcome.Failure("the scene is full (${CommandLimits.MAX_OBJECTS} objects)")
        }
        val t = Transform(
            position = c.position ?: com.blendra.app.transform.Vec3.ZERO,
            rotationDegrees = c.rotationDegrees ?: com.blendra.app.transform.Vec3.ZERO,
            scale = c.scale ?: com.blendra.app.transform.Vec3.ONE,
        )
        val obj = scene.create(c.kind, c.name, t)
        return Outcome.Success("{\"created\":${describe(obj)}}")
    }

    private fun delete(c: Command.DeleteObject): Outcome {
        val obj = scene.objects.firstOrNull { it.id == c.id } ?: return Outcome.Failure("no object with id ${c.id}")
        return Outcome.NeedsConfirmation("Claude wants to delete \"${obj.name}\".") {
            if (scene.delete(c.id)) Outcome.Success("{\"deleted\":${c.id}}") else Outcome.Failure("object ${c.id} no longer exists")
        }
    }

    private fun transform(c: Command.TransformObject): Outcome {
        val obj = scene.objects.firstOrNull { it.id == c.id } ?: return Outcome.Failure("no object with id ${c.id}")
        val t = obj.transform
        val next = Transform(c.position ?: t.position, c.rotationDegrees ?: t.rotationDegrees, c.scale ?: t.scale)
        scene.setTransform(c.id, next)
        val updated = scene.objects.firstOrNull { it.id == c.id } ?: obj
        return Outcome.Success("{\"updated\":${describe(updated)}}")
    }

    private fun inspect(): String =
        scene.objects.joinToString(",", "{\"objects\":[", "]}") { describe(it) }

    private fun export(): Outcome {
        val glb = scene.exportGlb() ?: return Outcome.Failure("nothing visible to export")
        if (glb.size > CommandLimits.MAX_EXPORT_BYTES) return Outcome.Failure("the scene is too large to send")
        val b64 = Base64.getEncoder().encodeToString(glb)
        return Outcome.Success("{\"format\":\"glb\",\"bytes\":${glb.size},\"base64\":${Json.quote(b64)}}")
    }

    private fun describe(o: SceneObject): String {
        val t = o.transform
        fun v(a: Float, b: Float, c: Float) = "[${Json.number(a)},${Json.number(b)},${Json.number(c)}]"
        return "{\"id\":${o.id},\"name\":${Json.quote(o.name)},\"kind\":${Json.quote(o.kind.name.lowercase())}," +
            "\"position\":${v(t.position.x, t.position.y, t.position.z)}," +
            "\"rotation\":${v(t.rotationDegrees.x, t.rotationDegrees.y, t.rotationDegrees.z)}," +
            "\"scale\":${v(t.scale.x, t.scale.y, t.scale.z)},\"visible\":${o.visible}}"
    }
}
