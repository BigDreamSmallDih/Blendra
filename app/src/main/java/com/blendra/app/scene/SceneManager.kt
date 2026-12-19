package com.blendra.app.scene

import com.blendra.app.transform.Transform

/**
 * Registry of scene objects: unique ids, names, transforms and selection.
 *
 * Pure Kotlin (no Filament types) so it can be unit tested. Other systems
 * react to changes through [SceneListener]; this class never touches rendering.
 * Not thread safe: use from the main thread.
 */
class SceneManager {

    private val objectsById = LinkedHashMap<Int, SceneObject>()
    private val listeners = ArrayList<SceneListener>()
    private var nextId = 1

    var selectedId: Int? = null
        private set

    val objects: List<SceneObject> get() = objectsById.values.toList()

    fun addListener(listener: SceneListener) {
        if (listener !in listeners) listeners.add(listener)
    }

    fun removeListener(listener: SceneListener) {
        listeners.remove(listener)
    }

    /**
     * Registers a new object and returns it. Without [id] a fresh id is allocated; ids are never
     * handed out twice. An explicit [id] (used to restore an object for undo/redo) must be unused.
     */
    fun register(
        name: String,
        transform: Transform,
        entity: Int,
        kind: ObjectKind,
        id: Int? = null,
        visible: Boolean = true,
        material: ObjectMaterial = ObjectMaterial.DEFAULT,
        mesh: CustomMesh? = null,
    ): SceneObject {
        require(id == null || id !in objectsById) { "object id $id is already in use" }
        val assigned = id ?: nextId
        nextId = maxOf(nextId, assigned + 1)
        val obj = SceneObject(assigned, name, transform, entity, kind, visible, material, mesh)
        objectsById[obj.id] = obj
        notify { it.onObjectAdded(obj) }
        return obj
    }

    /** Removes an object, clearing the selection first if it was selected. Returns null if unknown. */
    fun remove(id: Int): SceneObject? {
        if (id !in objectsById) return null
        if (selectedId == id) select(null)
        val obj = objectsById.remove(id) ?: return null
        notify { it.onObjectRemoved(obj) }
        return obj
    }

    operator fun get(id: Int): SceneObject? = objectsById[id]

    fun findByEntity(entity: Int): SceneObject? =
        if (entity == 0) null else objectsById.values.firstOrNull { it.entity == entity }

    fun rename(id: Int, name: String): Boolean {
        val old = objectsById[id] ?: return false
        val updated = old.copy(name = name)
        objectsById[id] = updated
        notify { it.onObjectRenamed(updated) }
        return true
    }

    fun setVisible(id: Int, visible: Boolean): Boolean {
        val old = objectsById[id] ?: return false
        if (old.visible == visible) return true
        val updated = old.copy(visible = visible)
        objectsById[id] = updated
        notify { it.onVisibilityChanged(updated) }
        return true
    }

    fun setMaterial(id: Int, material: ObjectMaterial): Boolean {
        val old = objectsById[id] ?: return false
        if (old.material == material) return true
        val updated = old.copy(material = material)
        objectsById[id] = updated
        notify { it.onMaterialChanged(updated) }
        return true
    }

    /** Replaces the geometry of a mesh object and its transform (the new bounding box) in one step. */
    fun replaceMesh(id: Int, mesh: CustomMesh, transform: Transform): Boolean {
        val old = objectsById[id] ?: return false
        if (old.kind != ObjectKind.MESH) return false
        val updated = old.copy(mesh = mesh, transform = transform)
        objectsById[id] = updated
        notify { it.onMeshChanged(updated) }
        notify { it.onTransformChanged(updated) }
        return true
    }

    fun setTransform(id: Int, transform: Transform): Boolean {
        val old = objectsById[id] ?: return false
        val updated = old.copy(transform = transform)
        objectsById[id] = updated
        notify { it.onTransformChanged(updated) }
        return true
    }

    /** Selects [id], or clears the selection when null. Unknown ids are ignored. */
    fun select(id: Int?) {
        if (id != null && id !in objectsById) return
        val previous = selectedId
        if (previous == id) return
        selectedId = id
        notify { it.onSelectionChanged(previous, id) }
    }

    private inline fun notify(block: (SceneListener) -> Unit) {
        for (l in listeners.toList()) block(l)
    }
}
