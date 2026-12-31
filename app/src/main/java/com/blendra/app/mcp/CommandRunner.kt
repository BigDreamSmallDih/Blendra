package com.blendra.app.mcp

import com.blendra.app.render.LightingSettings
import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.scene.SceneObject
import com.blendra.app.storage.Json
import com.blendra.app.transform.RotationMath
import com.blendra.app.transform.Transform
import com.blendra.app.transform.TransformEditor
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
    /** Applies every transform as ONE undo step. False (nothing applied) when an id is unknown. */
    fun applyTransforms(changes: List<Pair<Int, Transform>>): Boolean
    /** Applies every material as ONE undo step. False (nothing applied) when an id is unknown. */
    fun applyMaterials(changes: List<Pair<Int, ObjectMaterial>>): Boolean
    /** Current editor lighting (view state). */
    val lighting: LightingSettings
    /** Applies editor lighting. Not recorded in undo history, like camera moves. */
    fun setLighting(settings: LightingSettings): Boolean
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
        is Command.TransformObjects -> transformObjects(command)
        is Command.ApplyMaterialPreset -> applyMaterialPreset(command)
        is Command.SetLighting -> setLighting(command)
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
        is Command.JoinObjects -> joinObjects(command)
        is Command.MirrorObject -> mirrorObject(command)
        is Command.ConvertToMesh -> convertToMesh(command)
        is Command.SubdivideMesh -> subdivideMesh(command)
        is Command.SmoothMesh -> smoothMesh(command)
        is Command.BevelMesh -> bevelMesh(command)
        is Command.ArrayObject -> arrayObject(command)
        is Command.DeformMesh -> deformMesh(command)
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

    /** Runs a mesh operation, turning its failure into an error message for the client. */
    private inline fun meshOp(block: () -> Outcome): Outcome = try {
        block()
    } catch (e: MeshOpException) {
        Outcome.Failure(e.message ?: "mesh operation failed")
    }

    /** Checks a result against the mesh limits. Returns an error message, or null when it is fine. */
    private fun tooBig(spec: MeshSpec): String? = when {
        spec.triangleCount == 0 -> "the result has no faces"
        spec.vertexCount > CustomMesh.MAX_VERTICES || spec.triangleCount > CustomMesh.MAX_TRIANGLES ->
            "the result is too big (${spec.vertexCount} vertices, ${spec.triangleCount} triangles; max ${CustomMesh.MAX_VERTICES} and ${CustomMesh.MAX_TRIANGLES})"
        spec.positions.any { !it.isFinite() || kotlin.math.abs(it) > CustomMesh.MAX_COORD } -> "the result reaches outside the +-${CustomMesh.MAX_COORD.toInt()} unit work area"
        else -> null
    }

    private fun emit(spec: MeshSpec, name: String?, material: ObjectMaterial, extra: String = ""): Outcome {
        tooBig(spec)?.let { return Outcome.Failure(it) }
        if (scene.objects.size >= CommandLimits.MAX_OBJECTS) return Outcome.Failure("the scene is full (${CommandLimits.MAX_OBJECTS} objects)")
        val placed = CustomMesh.place(spec.positions, spec.triangles, spec.smooth, spec.doubleSided)
        return Outcome.Success("{\"created\":${describe(scene.createMesh(name, placed.mesh, placed.transform, material))}$extra}")
    }

    private fun rewrite(id: Int, spec: MeshSpec): Outcome {
        tooBig(spec)?.let { return Outcome.Failure(it) }
        val placed = CustomMesh.place(spec.positions, spec.triangles, spec.smooth, spec.doubleSided)
        return if (scene.replaceMesh(id, placed.mesh, placed.transform)) updated(id) else Outcome.Failure("could not update mesh $id")
    }

    private fun joinObjects(c: Command.JoinObjects): Outcome = meshOp {
        val objs = c.ids.map { find(it) ?: return noObject(it) }
        val spec = MeshOps.join(objs.map { MeshOps.worldMesh(it) })
        val out = emit(spec, c.name, objs.first().material, ",\"joined\":${c.ids}")
        if (out is Outcome.Success && c.hideSources) c.ids.forEach { scene.setVisible(it, false) }
        out
    }

    private fun mirrorObject(c: Command.MirrorObject): Outcome = meshOp {
        val obj = find(c.id) ?: return noObject(c.id)
        val src = MeshOps.worldMesh(obj)
        val mirrored = MeshOps.mirror(src, c.axis, c.about)
        val spec = if (c.join) MeshOps.weld(MeshOps.join(listOf(src, mirrored))) else mirrored
        emit(spec, c.name, obj.material)
    }

    private fun convertToMesh(c: Command.ConvertToMesh): Outcome = meshOp {
        val obj = find(c.id) ?: return noObject(c.id)
        if (obj.mesh != null) return Outcome.Failure("object ${c.id} is already a mesh")
        val out = emit(MeshOps.worldMesh(obj), null, obj.material)
        if (out is Outcome.Success && c.hideSource) scene.setVisible(c.id, false)
        out
    }

    private fun subdivideMesh(c: Command.SubdivideMesh): Outcome = meshOp {
        val obj = find(c.id) ?: return noObject(c.id)
        if (obj.mesh == null) return Outcome.Failure("object ${c.id} is not a custom mesh; use convert_to_mesh first")
        val src = MeshOps.weld(MeshOps.worldMesh(obj))
        val grown = src.triangleCount.toLong() shl (2 * c.levels)
        if (grown > CustomMesh.MAX_TRIANGLES) return Outcome.Failure("subdividing ${c.levels} time(s) would make $grown triangles (max ${CustomMesh.MAX_TRIANGLES}); use fewer levels")
        val result = MeshOps.subdivide(src, c.levels)
        rewrite(c.id, MeshSpec(result.positions, result.triangles, true, result.doubleSided))
    }

    private fun smoothMesh(c: Command.SmoothMesh): Outcome = meshOp {
        val obj = find(c.id) ?: return noObject(c.id)
        if (obj.mesh == null) return Outcome.Failure("object ${c.id} is not a custom mesh; use convert_to_mesh first")
        val smoothed = MeshOps.smooth(MeshOps.worldMesh(obj), c.iterations, c.strength)
        rewrite(c.id, MeshSpec(smoothed.positions, smoothed.triangles, c.shading || smoothed.smooth, smoothed.doubleSided))
    }

    private fun arrayObject(c: Command.ArrayObject): Outcome = meshOp {
        val obj = find(c.id) ?: return noObject(c.id)
        val src = MeshOps.worldMesh(obj)
        if (src.vertexCount * c.count > CustomMesh.MAX_VERTICES || src.triangleCount * c.count > CustomMesh.MAX_TRIANGLES) {
            return Outcome.Failure("${c.count} copies would be too big (${src.triangleCount} triangles each; max ${CustomMesh.MAX_TRIANGLES} in total)")
        }
        val spec = if (c.mode == "linear") MeshOps.arrayLinear(src, c.count, c.offset[0], c.offset[1], c.offset[2])
        else MeshOps.arrayRadial(src, c.count, c.axis, c.center[0], c.center[1], c.center[2])
        emit(spec, c.name, obj.material)
    }

    private fun deformMesh(c: Command.DeformMesh): Outcome = meshOp {
        val obj = find(c.id) ?: return noObject(c.id)
        if (obj.mesh == null) return Outcome.Failure("object ${c.id} is not a custom mesh; use convert_to_mesh first")
        val src = MeshOps.worldMesh(obj)
        rewrite(c.id, if (c.mode == "taper") MeshOps.taper(src, c.axis, c.amount) else MeshOps.twist(src, c.axis, c.amount))
    }

    private fun bevelMesh(c: Command.BevelMesh): Outcome = meshOp {
        val obj = find(c.id) ?: return noObject(c.id)
        if (obj.mesh == null) return Outcome.Failure("object ${c.id} is not a custom mesh; use convert_to_mesh first")
        rewrite(c.id, MeshOps.bevel(MeshOps.worldMesh(obj), c.amount, c.angle))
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

    /**
     * Group transform: scale and rotate every position about the pivot, shift by the offset,
     * turn each object's own rotation with the group and multiply its scale. Computed and
     * validated for every object first, so a bad result changes nothing.
     */
    private fun transformObjects(c: Command.TransformObjects): Outcome {
        val objs = c.ids.map { find(it) ?: return noObject(it) }
        val pivot = c.pivot ?: Vec3(
            objs.map { it.transform.position.x }.average().toFloat(),
            objs.map { it.transform.position.y }.average().toFloat(),
            objs.map { it.transform.position.z }.average().toFloat(),
        )
        val factor = c.scaleFactor ?: 1f
        val group = c.rotationDegrees?.let { RotationMath.fromEuler(it) }
        val offset = c.offset ?: Vec3.ZERO
        val changes = ArrayList<Pair<Int, Transform>>(objs.size)
        for (obj in objs) {
            val t = obj.transform
            var rel = floatArrayOf(
                (t.position.x - pivot.x) * factor,
                (t.position.y - pivot.y) * factor,
                (t.position.z - pivot.z) * factor,
            )
            if (group != null) {
                rel = floatArrayOf(
                    group[0] * rel[0] + group[1] * rel[1] + group[2] * rel[2],
                    group[3] * rel[0] + group[4] * rel[1] + group[5] * rel[2],
                    group[6] * rel[0] + group[7] * rel[1] + group[8] * rel[2],
                )
            }
            val position = Vec3(pivot.x + rel[0] + offset.x, pivot.y + rel[1] + offset.y, pivot.z + rel[2] + offset.z)
            val scale = Vec3(t.scale.x * factor, t.scale.y * factor, t.scale.z * factor)
            val eps = 1e-4f
            fun inRange(v: Float, min: Float, max: Float) = v.isFinite() && v >= min - eps && v <= max + eps
            if (!inRange(position.x, -TransformEditor.MAX_POSITION, TransformEditor.MAX_POSITION) ||
                !inRange(position.y, -TransformEditor.MAX_POSITION, TransformEditor.MAX_POSITION) ||
                !inRange(position.z, -TransformEditor.MAX_POSITION, TransformEditor.MAX_POSITION)
            ) {
                return Outcome.Failure("moving object ${obj.id} would take it outside the +-${TransformEditor.MAX_POSITION.toInt()} unit work area; nothing was moved")
            }
            if (!inRange(scale.x, TransformEditor.MIN_SCALE, TransformEditor.MAX_SCALE) ||
                !inRange(scale.y, TransformEditor.MIN_SCALE, TransformEditor.MAX_SCALE) ||
                !inRange(scale.z, TransformEditor.MIN_SCALE, TransformEditor.MAX_SCALE)
            ) {
                return Outcome.Failure("scaling object ${obj.id} by $factor would take its scale outside ${TransformEditor.MIN_SCALE} to ${TransformEditor.MAX_SCALE}; nothing was moved")
            }
            val rotation = if (group == null) t.rotationDegrees
                else RotationMath.toEulerDegrees(RotationMath.multiply(group, RotationMath.fromEuler(t.rotationDegrees)))
            changes += obj.id to Transform(
                position = position,
                rotationDegrees = rotation,
                scale = Vec3(
                    scale.x.coerceIn(TransformEditor.MIN_SCALE, TransformEditor.MAX_SCALE),
                    scale.y.coerceIn(TransformEditor.MIN_SCALE, TransformEditor.MAX_SCALE),
                    scale.z.coerceIn(TransformEditor.MIN_SCALE, TransformEditor.MAX_SCALE),
                ),
            )
        }
        if (!scene.applyTransforms(changes)) return Outcome.Failure("could not transform the objects; nothing was moved")
        return updatedMany(c.ids)
    }

    private fun applyMaterialPreset(c: Command.ApplyMaterialPreset): Outcome {
        val objs = c.ids.map { find(it) ?: return noObject(it) }
        val patch = MaterialPresets.patch(c.preset, c.color)
            ?: return Outcome.Failure("unknown material preset '${c.preset}'")
        val changes = objs.map { it.id to patch.applyTo(it.material) }
        if (!scene.applyMaterials(changes)) return Outcome.Failure("could not apply the material preset; nothing was changed")
        return updatedMany(c.ids, extra = ",\"preset\":${Json.quote(c.preset)}")
    }

    private fun setLighting(c: Command.SetLighting): Outcome {
        val before = scene.lighting
        val after = LightingSettings(
            sunIntensity = c.sunIntensity ?: before.sunIntensity,
            sunDirection = c.sunDirection ?: before.sunDirection,
            ambientIntensity = c.ambientIntensity ?: before.ambientIntensity,
            shadows = c.shadows ?: before.shadows,
        )
        if (!scene.setLighting(after)) return Outcome.Failure("could not change the lighting")
        return Outcome.Success("{\"lighting\":${describeLighting(scene.lighting)}}")
    }

    private fun describeLighting(l: LightingSettings): String {
        val d = l.sunDirection
        return "{\"sun_intensity\":${Json.number(l.sunIntensity)},\"sun_direction\":[${Json.number(d.x)},${Json.number(d.y)},${Json.number(d.z)}]," +
            "\"ambient_intensity\":${Json.number(l.ambientIntensity)},\"shadows\":${l.shadows}}"
    }

    private fun updatedMany(ids: List<Int>, extra: String = ""): Outcome {
        val updated = ids.map { find(it) ?: return noObject(it) }
        return Outcome.Success(updated.joinToString(",", "{\"updated\":[", "],\"count\":${ids.size}$extra}") { describe(it) })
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
        scene.objects.joinToString(
            ",", "{\"selected\":${scene.selectedId ?: "null"},\"lighting\":${describeLighting(scene.lighting)},\"objects\":[", "]}",
        ) { describe(it) }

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
