package com.blendra.app.scene

import com.blendra.app.transform.Transform

enum class ObjectKind { CUBE, SPHERE, CYLINDER, CONE, TORUS, PLANE, CAPSULE, WEDGE, MESH }

/**
 * Immutable record of an object in the scene. It deliberately holds only the
 * Filament entity id (an Int), not Filament resources, so the scene model can
 * be unit tested on the JVM. Resource ownership lives in `ObjectManager`.
 */
data class SceneObject(
    val id: Int,
    val name: String,
    val transform: Transform,
    val entity: Int,
    val kind: ObjectKind,
    val visible: Boolean = true,
    val material: ObjectMaterial = ObjectMaterial.DEFAULT,
    /** Geometry of a [ObjectKind.MESH] object; null for primitives. */
    val mesh: CustomMesh? = null,
)
