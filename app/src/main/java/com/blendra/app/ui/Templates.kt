package com.blendra.app.ui

import com.blendra.app.edit.ObjectSpec
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.storage.ProjectFile
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3

/** Starter scenes offered on the start menu. Each one is a normal project file. */
enum class Template { EMPTY, STUDIO, PLAYGROUND }

object Templates {
    private fun spec(id: Int, name: String, kind: ObjectKind, pos: Vec3, scale: Vec3, color: Triple<Float, Float, Float>, rough: Float = 0.5f, metal: Float = 0f) =
        ObjectSpec(id, name, kind, Transform(pos, Vec3.ZERO, scale), true, ObjectMaterial(color.first, color.second, color.third, rough, metal))

    fun specs(t: Template): List<ObjectSpec> = when (t) {
        Template.EMPTY -> emptyList()
        Template.STUDIO -> listOf(
            spec(1, "Floor", ObjectKind.PLANE, Vec3(0f, 0f, 0f), Vec3(12f, 1f, 12f), Triple(0.55f, 0.55f, 0.58f), 0.8f),
            spec(2, "Cube", ObjectKind.CUBE, Vec3(-2f, 0.5f, 0f), Vec3(1f, 1f, 1f), Triple(0.80f, 0.30f, 0.25f)),
            spec(3, "Sphere", ObjectKind.SPHERE, Vec3(0f, 0.5f, 0f), Vec3(1f, 1f, 1f), Triple(0.85f, 0.70f, 0.20f), 0.25f, 1f),
            spec(4, "Cylinder", ObjectKind.CYLINDER, Vec3(2f, 0.5f, 0f), Vec3(1f, 1f, 1f), Triple(0.25f, 0.55f, 0.80f)),
        )
        Template.PLAYGROUND -> listOf(
            ObjectKind.CUBE, ObjectKind.SPHERE, ObjectKind.CYLINDER, ObjectKind.CONE,
            ObjectKind.TORUS, ObjectKind.CAPSULE, ObjectKind.WEDGE,
        ).mapIndexed { i, kind ->
            val hue = i / 7f
            val (r, g, b) = hsv(hue)
            spec(i + 1, kind.name.lowercase().replaceFirstChar { it.uppercase() }, kind, Vec3(-4.5f + i * 1.5f, 0.5f, 0f), Vec3(1f, 1f, 1f), Triple(r, g, b))
        }
    }

    fun json(t: Template): String = ProjectFile.encode(specs(t))

    /** Plain HSV to RGB (saturation 0.55, value 0.85), so templates build without Android classes. */
    private fun hsv(h: Float): Triple<Float, Float, Float> {
        val sat = 0.55f; val v = 0.85f
        val x = h * 6f
        val i = x.toInt() % 6
        val f = x - x.toInt()
        val p = v * (1f - sat); val q = v * (1f - sat * f); val t = v * (1f - sat * (1f - f))
        return when (i) {
            0 -> Triple(v, t, p); 1 -> Triple(q, v, p); 2 -> Triple(p, v, t)
            3 -> Triple(p, q, v); 4 -> Triple(t, p, v); else -> Triple(v, p, q)
        }
    }
}
