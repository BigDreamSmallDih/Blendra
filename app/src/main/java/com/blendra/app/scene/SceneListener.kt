package com.blendra.app.scene

/** Observer of [SceneManager]. All callbacks run on the thread that mutated the scene (main). */
interface SceneListener {
    fun onObjectAdded(obj: SceneObject) {}

    /** Called after the object left the registry; its Filament resources must be released here. */
    fun onObjectRemoved(obj: SceneObject) {}

    fun onTransformChanged(obj: SceneObject) {}

    fun onObjectRenamed(obj: SceneObject) {}

    fun onVisibilityChanged(obj: SceneObject) {}

    fun onMaterialChanged(obj: SceneObject) {}

    /** The geometry of a mesh object was replaced; its renderable must be rebuilt. */
    fun onMeshChanged(obj: SceneObject) {}

    /** [previousId] / [currentId] are null when nothing was / is selected. */
    fun onSelectionChanged(previousId: Int?, currentId: Int?) {}
}
