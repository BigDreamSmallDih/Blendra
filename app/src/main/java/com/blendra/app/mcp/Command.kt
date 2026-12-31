package com.blendra.app.mcp

import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.transform.Vec3

/** Only the fields that are not null change. [color] is `#RRGGBB`. */
data class MaterialPatch(val color: String?, val roughness: Float?, val metallic: Float?) {
    val isEmpty: Boolean get() = color == null && roughness == null && metallic == null

    fun applyTo(base: ObjectMaterial): ObjectMaterial {
        var m = base
        if (color != null) m = m.withColor(color) ?: m
        return m.copy(roughness = roughness ?: m.roughness, metallic = metallic ?: m.metallic)
    }
}

/**
 * The only operations a remote client (Claude through MCP) can ask the app to perform.
 * There is deliberately no command that touches files, runs code or reaches outside the scene.
 */
sealed interface Command {
    data class CreateObject(
        val kind: ObjectKind,
        val name: String?,
        val position: Vec3?,
        val rotationDegrees: Vec3?,
        val scale: Vec3?,
        val material: MaterialPatch? = null,
    ) : Command

    /** Several objects in one go (at most [CommandLimits.MAX_BATCH]). */
    data class CreateObjects(val objects: List<CreateObject>) : Command

    /** Destructive: the user must confirm on the device. */
    data class DeleteObject(val id: Int) : Command

    /** Only the fields that are not null change. */
    data class TransformObject(
        val id: Int,
        val position: Vec3?,
        val rotationDegrees: Vec3?,
        val scale: Vec3?,
    ) : Command

    data class SetMaterial(val id: Int, val patch: MaterialPatch) : Command

    /**
     * Moves/rotates/scales several objects as one group (at most [CommandLimits.MAX_BATCH]):
     * positions are scaled by [scaleFactor] and turned by [rotationDegrees] about [pivot]
     * (the objects' centre when null), then shifted by [offset]. Each object's own rotation
     * turns with the group and its scale multiplies by [scaleFactor]. All or nothing, one undo step.
     */
    data class TransformObjects(
        val ids: List<Int>,
        val offset: Vec3?,
        val rotationDegrees: Vec3?,
        val scaleFactor: Float?,
        val pivot: Vec3?,
    ) : Command

    /** Applies a [MaterialPresets] look to several objects at once; [color] overrides the preset colour. One undo step. */
    data class ApplyMaterialPreset(val ids: List<Int>, val preset: String, val color: String?) : Command

    /**
     * Editor lighting (view state, like the camera: not part of the scene, not undoable).
     * Only the fields that are not null change; intensities are multipliers of the defaults.
     */
    data class SetLighting(
        val sunIntensity: Float?,
        val sunDirection: Vec3?,
        val ambientIntensity: Float?,
        val shadows: Boolean?,
    ) : Command
    data class RenameObject(val id: Int, val name: String) : Command
    data class SetVisibility(val id: Int, val visible: Boolean) : Command
    data class DuplicateObject(val id: Int) : Command

    /** Selects an object, or clears the selection when [id] is null. */
    data class SelectObject(val id: Int?) : Command

    /** Orbits the camera to [yawDegrees]/[pitchDegrees] and, when [focusId] is given, centres it on that object. */
    data class SetCamera(
        val yawDegrees: Float,
        val pitchDegrees: Float,
        val focusId: Int?,
        val distance: Float? = null,
    ) : Command

    /** Centres the camera on everything visible and zooms out until it all fits. */
    data object FrameAll : Command

    data object Undo : Command
    data object Redo : Command
    data object InspectScene : Command
    data object ExportScene : Command

    /** DraMesh 1.0: a free-form mesh described in world coordinates. */
    class CreateMesh(val name: String?, val mesh: MeshSpec, val material: MaterialPatch?) : Command

    /** Replaces the geometry of an existing mesh object (world coordinates, as `get_mesh` reports them). */
    class UpdateMesh(val id: Int, val mesh: MeshSpec) : Command

    /** Reads a mesh object's geometry back (world coordinates). */
    data class GetMesh(val id: Int) : Command

    // ---- DraMesh 1.1 -------------------------------------------------------------------------------
    /** Merges objects into one new mesh (the first object's material); the sources are hidden, not deleted. */
    data class JoinObjects(val ids: List<Int>, val name: String?, val hideSources: Boolean) : Command

    /** Mirrors an object across the plane axis = about (axis 0, 1, 2 = x, y, z) into a new mesh, optionally joined with the original. */
    data class MirrorObject(val id: Int, val axis: Int, val about: Float, val join: Boolean, val name: String?) : Command

    /** Bakes a primitive into an editable mesh object. */
    data class ConvertToMesh(val id: Int, val hideSource: Boolean) : Command

    data class SubdivideMesh(val id: Int, val levels: Int) : Command
    data class SmoothMesh(val id: Int, val iterations: Int, val strength: Float, val shading: Boolean) : Command
    data class ArrayObject(
        val id: Int, val mode: String, val count: Int, val offset: FloatArray, val axis: Int, val center: FloatArray, val name: String?,
    ) : Command
    data class DeformMesh(val id: Int, val mode: String, val axis: Int, val amount: Float) : Command
    data class BevelMesh(val id: Int, val amount: Float, val angle: Float) : Command

    /** A picture of the 3D viewport, as the user sees it. */
    data class Screenshot(val hideGrid: Boolean = false, val hideSelection: Boolean = true) : Command
}

/** Limits applied to every remote command. */
object CommandLimits {
    const val MAX_NAME_LENGTH = 100
    const val MAX_OBJECTS = 500
    /** Objects per `create_objects` call. */
    const val MAX_BATCH = 50
    const val MAX_ROTATION_DEGREES = 36_000f
    /** Largest GLB (bytes) that is returned to a remote client. */
    const val MAX_EXPORT_BYTES = 2 * 1024 * 1024
    const val MAX_REQUEST_CHARS = 256 * 1024
    /** Screenshots are scaled to at most this many pixels wide and sent as JPEG. */
    const val SCREENSHOT_MAX_WIDTH = 1024
    const val MAX_SCREENSHOT_BYTES = 1536 * 1024
}
