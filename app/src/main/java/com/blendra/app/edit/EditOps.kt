package com.blendra.app.edit

import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.scene.SceneObject
import com.blendra.app.transform.Transform

/** Everything needed to recreate an object exactly, including its id, so later history entries still refer to it. */
data class ObjectSpec(
    val id: Int,
    val name: String,
    val kind: ObjectKind,
    val transform: Transform,
    val visible: Boolean,
    val material: ObjectMaterial = ObjectMaterial.DEFAULT,
    val mesh: CustomMesh? = null,
)

fun SceneObject.toSpec() = ObjectSpec(id, name, kind, transform, visible, material, mesh)

/** The scene operations history commands are expressed in; implemented by the viewport session. */
interface EditOps {
    /** Creates an object with exactly [spec]'s id, name, transform and visibility. */
    fun create(spec: ObjectSpec)
    fun remove(id: Int)
    fun setTransform(id: Int, transform: Transform)
    fun rename(id: Int, name: String)
    fun setVisible(id: Int, visible: Boolean)
    fun setMaterial(id: Int, material: ObjectMaterial)
    fun replaceMesh(id: Int, mesh: CustomMesh, transform: Transform)
    fun select(id: Int?)
}
