package com.blendra.app.mcp

import com.blendra.app.render.LightingSettings
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.scene.SceneObject
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3

/** In-memory [SceneControl] for tests. */
class TestScene : SceneControl {
    val list = ArrayList<SceneObject>()
    private var next = 1
    var glb: ByteArray? = byteArrayOf(1, 2, 3)
    var shot: Screenshot? = Screenshot(2, 1, byteArrayOf(1, 2, 3))
    var selected: Int? = null
    var undoCalls = 0
    var redoCalls = 0
    var camera: Triple<Float, Float, Int?>? = null

    override val objects get() = list.toList()
    override val selectedId get() = selected

    override fun create(kind: ObjectKind, name: String?, transform: Transform, material: ObjectMaterial): SceneObject {
        val o = SceneObject(next, name ?: kind.name, transform, 100 + next, kind, material = material)
        next++; list += o
        return o
    }
    override fun createMesh(name: String?, mesh: com.blendra.app.scene.CustomMesh, transform: Transform, material: ObjectMaterial): SceneObject {
        val o = SceneObject(next, name ?: "Mesh", transform, 100 + next, ObjectKind.MESH, material = material, mesh = mesh)
        next++; list += o
        return o
    }
    override fun replaceMesh(id: Int, mesh: com.blendra.app.scene.CustomMesh, transform: Transform): Boolean =
        update(id) { it.copy(mesh = mesh, transform = transform) }
    override fun delete(id: Int) = list.removeAll { it.id == id }
    private fun update(id: Int, f: (SceneObject) -> SceneObject): Boolean {
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return false
        list[i] = f(list[i]); return true
    }
    override fun setTransform(id: Int, transform: Transform) = update(id) { it.copy(transform = transform) }
    override fun setMaterial(id: Int, material: ObjectMaterial) = update(id) { it.copy(material = material) }
    var transformBatches = 0
    var materialBatches = 0
    override fun applyTransforms(changes: List<Pair<Int, Transform>>): Boolean {
        if (changes.any { (id, _) -> list.none { it.id == id } }) return false
        transformBatches++
        return changes.all { (id, t) -> setTransform(id, t) }
    }
    override fun applyMaterials(changes: List<Pair<Int, ObjectMaterial>>): Boolean {
        if (changes.any { (id, _) -> list.none { it.id == id } }) return false
        materialBatches++
        return changes.all { (id, m) -> setMaterial(id, m) }
    }
    override var lighting: LightingSettings = LightingSettings.DEFAULT
    override fun setLighting(settings: LightingSettings): Boolean { lighting = settings; return true }
    override fun rename(id: Int, name: String) = update(id) { it.copy(name = name) }
    override fun setVisible(id: Int, visible: Boolean) = update(id) { it.copy(visible = visible) }
    override fun duplicate(id: Int): SceneObject? {
        val src = list.firstOrNull { it.id == id } ?: return null
        return create(src.kind, null, src.transform.copy(position = Vec3(src.transform.position.x + 0.5f, 0f, 0f)), src.material)
    }
    override fun select(id: Int?): Boolean { selected = id; return true }
    override fun undo(): Boolean { undoCalls++; return true }
    override fun redo(): Boolean { redoCalls++; return false }
    var cameraDistance: Float? = null
    var framed = 0
    override fun setCamera(yawDegrees: Float, pitchDegrees: Float, focusId: Int?, distance: Float?): Boolean {
        camera = Triple(yawDegrees, pitchDegrees, focusId); cameraDistance = distance; return true
    }
    override fun frameAll(): Boolean { framed++; return list.isNotEmpty() }
    override fun exportGlb() = glb
    var lastShotHideGrid: Boolean? = null
    var lastShotHideSelection: Boolean? = null
    override fun screenshot(hideGrid: Boolean, hideSelection: Boolean, done: (Screenshot?) -> Unit) {
        lastShotHideGrid = hideGrid
        lastShotHideSelection = hideSelection
        done(shot)
    }
}
