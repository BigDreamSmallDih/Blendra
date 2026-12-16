package com.blendra.editor.objects

import com.blendra.editor.scene.ObjectKind

/** Mesh and default display name for each [ObjectKind]. */
object Primitives {
    fun mesh(kind: ObjectKind): MeshData = when (kind) {
        ObjectKind.CUBE -> CubeGeometry.mesh()
        ObjectKind.SPHERE -> SphereGeometry.mesh()
        ObjectKind.CYLINDER -> CylinderGeometry.mesh()
    }

    fun baseName(kind: ObjectKind): String = when (kind) {
        ObjectKind.CUBE -> "Cube"
        ObjectKind.SPHERE -> "Sphere"
        ObjectKind.CYLINDER -> "Cylinder"
    }
}
