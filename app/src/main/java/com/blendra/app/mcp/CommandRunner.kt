package com.blendra.app.mcp

import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.scene.SceneObject
import com.blendra.app.storage.Json
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3
import java.util.Base64

/** A picture of the viewport, already scaled and compressed. */
class Screenshot(val width: Int, val height: Int, val jpeg: ByteArray)

/** The scene operations remote commands may use; implemented by the viewport session. */
interface SceneControl {
    val objects: List<SceneObject>
    val selectedId: Int?
    fun create(kind: ObjectKind, name: String?, transform: Transform, material: ObjectMaterial): SceneObject
    fun createMesh(name: String?, mesh: CustomMesh, transform: Transform, material: ObjectMaterial): SceneObject
    fun replaceMesh(id: Int, mesh: CustomMesh, transform: Transform): Boolean
    fun delete(id: Int): Boolean
    fun setTransform(id: Int, transform: Transform): Boolean
    fun setMaterial(id: Int, material: ObjectMaterial): Boolean
    fun rename(id: Int, name: String): Boolean
    fun setVisible(id: Int, visible: Boolean): Boolean
    fun duplicate(id: Int): SceneObject?
    fun select(id: Int?): Boolean
    fun undo(): Boolean
    fun redo(): Boolean
    fun setCamera(yawDegrees: Float, pitchDegrees: Float, focusId: Int?, distance: Float?): Boolean
    fun frameAll(): Boolean
    /** Binary glTF of the visible objects, or null when there is nothing to export. */
    fun exportGlb(): ByteArray?
    /** Captures the viewport; calls [done] once (with null on failure), possibly later and on the main thread. */
    fun screenshot(hideGrid: Boolean, hideSelection: Boolean, done: (Screenshot?) -> Unit)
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
        class NeedsConfirmation(val prompt: String, val subject: String, val onConfirm: () -> Outcome) : Outcome
        /** The answer is not ready yet: [start] must call its callback exactly once. */
        class Deferred(val start: (done: (Outcome) -> Unit) -> Unit) : Outcome
    }

    fun run(command: Command): Outcome = when (command) {
        is Command.CreateObject -> create(command)
        is Command.CreateObjects -> createMany(command)
        Command.FrameAll -> Outcome.Success("{\"framed\":${scene.frameAll()}}")
        is Command.DeleteObject -> delete(command)
        is Command.TransformObject -> transform(command)
        is Command.SetMaterial -> setMaterial(command)
        is Command.RenameObject -> withObject(command.id) { scene.rename(command.id, command.name); updated(command.id) }
        is Command.SetVisibility -> withObject(command.id) { scene.setVisible(command.id, command.visible); updated(command.id) }
        is Command.DuplicateObject -> duplicate(command)
        is Command.SelectObject -> select(command)
        is Command.SetCamera -> camera(command)
        Command.Undo -> Outcome.Success("{\"undone\":${scene.undo()}}")
        Command.Redo -> Outcome.Success("{\"redone\":${scene.redo()}}")
        Command.InspectScene -> Outcome.Success(inspect())
        Command.ExportScene -> export()
        is Command.Screenshot -> screenshot(command)
        is Command.CreateMesh -> createMesh(command)
        is Command.UpdateMesh -> updateMesh(command)
        is Command.GetMesh -> getMesh(command)
    }

    private fun createMany(c: Command.CreateObjects): Outcome {
        if (scene.objects.size + c.objects.size > CommandLimits.MAX_OBJECTS) {
            return Outcome.Failure("the scene would exceed ${CommandLimits.MAX_OBJECTS} objects; nothing was created")
        }
        val created = c.objects.map { build(it) }
        return Outcome.Success(created.joinToString(",", "{\"created\":[", "]}") { describe(it) })
    }

    private fun create(c: Command.CreateObject): Outcome {
        if (scene.objects.size >= CommandLimits.MAX_OBJECTS) {
            return Outcome.Failure("the scene is full (${CommandLimits.MAX_OBJECTS} objects)")
        }
        return Outcome.Success("{\"created\":${describe(build(c))}}")
    }

    private fun build(c: Command.CreateObject): SceneObject {        val t = Transform(
            position = c.position ?: Vec3.ZERO,
            rotationDegrees = c.rotationDegrees ?: Vec3.ZERO,
            scale = c.scale ?: Vec3.ONE,
        )
        val material = c.material?.applyTo(ObjectMaterial.DEFAULT) ?: ObjectMaterial.DEFAULT
        return scene.create(c.kind, c.name, t, material)
    }

    private fun createMesh(c: Command.CreateMesh): Outcome {
        if (scene.objects.size >= CommandLimits.MAX_OBJECTS) {
            return Outcome.Failure("the scene is full (${CommandLimits.MAX_OBJECTS} objects)")
        }
        val placed = CustomMesh.place(c.mesh.positions, c.mesh.triangles, c.mesh.smooth, c.mesh.doubleSided)
        val material = c.material?.applyTo(ObjectMaterial.DEFAULT) ?: ObjectMaterial.DEFAULT
        return Outcome.Success("{\"created\":${describe(scene.createMesh(c.name, placed.mesh, placed.transform, material))}}")
    }

    private fun updateMesh(c: Command.UpdateMesh): Outcome = withObject(c.id) { obj ->
        if (obj.mesh == null) return Outcome.Failure("object ${c.id} is not a custom mesh")
        val placed = CustomMesh.place(c.mesh.positions, c.mesh.triangles, c.mesh.smooth, c.mesh.doubleSided)
        if (!scene.replaceMesh(c.id, placed.mesh, placed.transform)) Outcome.Failure("could not update mesh ${c.id}") else updated(c.id)
    }

    private fun getMesh(c: Command.GetMesh): Outcome = withObject(c.id) { obj ->
        val mesh = obj.mesh ?: return Outcome.Failure("object ${c.id} is not a custom mesh")
        val w = mesh.worldPositions(obj.transform)
        val sb = StringBuilder("{\"id\":${obj.id},\"vertices\":[")
        for (i in 0 until mesh.vertexCount) {
            if (i > 0) sb.append(',')
            sb.append('[').append(Json.number(w[i * 3])).append(',').append(Json.number(w[i * 3 + 1])).append(',').append(Json.number(w[i * 3 + 2])).append(']')
        }
        sb.append("],\"faces\":[")
        for (t in 0 until mesh.triangleCount) {
            if (t > 0) sb.append(',')
            sb.append('[').append(mesh.triangles[t * 3]).append(',').append(mesh.triangles[t * 3 + 1]).append(',').append(mesh.triangles[t * 3 + 2]).append(']')
        }
        sb.append("],\"smooth\":${mesh.smooth},\"double_sided\":${mesh.doubleSided}}")
        Outcome.Success(sb.toString())
    }

    private fun delete(c: Command.DeleteObject): Outcome {
        val obj = find(c.id) ?: return noObject(c.id)
        return Outcome.NeedsConfirmation("MCP wants to delete \"${obj.name}\".", obj.name) {
            if (scene.delete(c.id)) Outcome.Success("{\"deleted\":${c.id}}") else Outcome.Failure("object ${c.id} no longer exists")
        }
    }

    private fun transform(c: Command.TransformObject): Outcome = withObject(c.id) { obj ->
        val t = obj.transform
        scene.setTransform(c.id, Transform(c.position ?: t.position, c.rotationDegrees ?: t.rotationDegrees, c.scale ?: t.scale))
        updated(c.id)
    }

    private fun setMaterial(c: Command.SetMaterial): Outcome = withObject(c.id) { obj ->
        scene.setMaterial(c.id, c.patch.applyTo(obj.material))
        updated(c.id)
    }

    private fun duplicate(c: Command.DuplicateObject): Outcome {
        if (find(c.id) == null) return noObject(c.id)
        if (scene.objects.size >= CommandLimits.MAX_OBJECTS) {
            return Outcome.Failure("the scene is full (${CommandLimits.MAX_OBJECTS} objects)")
        }
        val copy = scene.duplicate(c.id) ?: return Outcome.Failure("could not duplicate object ${c.id}")
        return Outcome.Success("{\"created\":${describe(copy)}}")
    }

    private fun select(c: Command.SelectObject): Outcome {
        if (c.id != null && find(c.id) == null) return noObject(c.id)
        scene.select(c.id)
        return Outcome.Success("{\"selected\":${c.id ?: "null"}}")
    }

    private fun camera(c: Command.SetCamera): Outcome {
        if (c.focusId != null && find(c.focusId) == null) return noObject(c.focusId)
        scene.setCamera(c.yawDegrees, c.pitchDegrees, c.focusId, c.distance)
        return Outcome.Success("{\"camera\":{\"yaw\":${Json.number(c.yawDegrees)},\"pitch\":${Json.number(c.pitchDegrees)}}}")
    }

    private fun screenshot(c: Command.Screenshot): Outcome = Outcome.Deferred { done ->
        scene.screenshot(c.hideGrid, c.hideSelection) { shot ->
            done(
                when {
                    shot == null -> Outcome.Failure("could not capture the viewport (is the app in the foreground?)")
                    shot.jpeg.size > CommandLimits.MAX_SCREENSHOT_BYTES -> Outcome.Failure("the screenshot is too large to send")
                    else -> Outcome.Success(
                        "{\"format\":\"jpeg\",\"width\":${shot.width},\"height\":${shot.height}," +
                            "\"base64\":${Json.quote(Base64.getEncoder().encodeToString(shot.jpeg))}}",
                    )
                },
            )
        }
    }

    private fun inspect(): String =
        scene.objects.joinToString(",", "{\"selected\":${scene.selectedId ?: "null"},\"objects\":[", "]}") { describe(it) }

    private fun export(): Outcome {
        val glb = scene.exportGlb() ?: return Outcome.Failure("nothing visible to export")
        if (glb.size > CommandLimits.MAX_EXPORT_BYTES) return Outcome.Failure("the scene is too large to send")
        val b64 = Base64.getEncoder().encodeToString(glb)
        return Outcome.Success("{\"format\":\"glb\",\"bytes\":${glb.size},\"base64\":${Json.quote(b64)}}")
    }

    private fun find(id: Int) = scene.objects.firstOrNull { it.id == id }

    private fun noObject(id: Int) = Outcome.Failure("no object with id $id")

    private inline fun withObject(id: Int, block: (SceneObject) -> Outcome): Outcome {
        val obj = find(id) ?: return noObject(id)
        return block(obj)
    }

    private fun updated(id: Int): Outcome =
        find(id)?.let { Outcome.Success("{\"updated\":${describe(it)}}") } ?: noObject(id)

    private fun describe(o: SceneObject): String {
        val t = o.transform
        fun v(a: Float, b: Float, c: Float) = "[${Json.number(a)},${Json.number(b)},${Json.number(c)}]"
        return "{\"id\":${o.id},\"name\":${Json.quote(o.name)},\"kind\":${Json.quote(o.kind.name.lowercase())}," +
            "\"position\":${v(t.position.x, t.position.y, t.position.z)}," +
            "\"rotation\":${v(t.rotationDegrees.x, t.rotationDegrees.y, t.rotationDegrees.z)}," +
            "\"scale\":${v(t.scale.x, t.scale.y, t.scale.z)},\"visible\":${o.visible}," +
            "\"material\":{\"color\":${Json.quote(o.material.hex())},\"roughness\":${Json.number(o.material.roughness)}," +
            "\"metallic\":${Json.number(o.material.metallic)}}" +
            (o.mesh?.let { ",\"vertices\":${it.vertexCount},\"triangles\":${it.triangleCount}" } ?: "") + "}"
    }
}
