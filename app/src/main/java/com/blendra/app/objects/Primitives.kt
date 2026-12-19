package com.blendra.app.objects

import com.blendra.app.scene.ObjectKind

/** Mesh and default display name for each [ObjectKind]. */
object Primitives {
    fun mesh(kind: ObjectKind): MeshData = when (kind) {
        ObjectKind.CUBE -> CubeGeometry.mesh()
        ObjectKind.SPHERE -> SphereGeometry.mesh()
        ObjectKind.CYLINDER -> CylinderGeometry.mesh()
        ObjectKind.CONE -> ConeGeometry.mesh()
        ObjectKind.TORUS -> TorusGeometry.mesh()
        ObjectKind.PLANE -> PlaneGeometry.mesh()
        ObjectKind.CAPSULE -> CapsuleGeometry.mesh()
        ObjectKind.WEDGE -> WedgeGeometry.mesh()
        ObjectKind.MESH -> error("custom meshes carry their own geometry")
    }

    fun baseName(kind: ObjectKind): String = when (kind) {
        ObjectKind.CUBE -> "Cube"
        ObjectKind.SPHERE -> "Sphere"
        ObjectKind.CYLINDER -> "Cylinder"
        ObjectKind.CONE -> "Cone"
        ObjectKind.TORUS -> "Torus"
        ObjectKind.PLANE -> "Plane"
        ObjectKind.CAPSULE -> "Capsule"
        ObjectKind.WEDGE -> "Wedge"
        ObjectKind.MESH -> "Mesh"
    }
}
