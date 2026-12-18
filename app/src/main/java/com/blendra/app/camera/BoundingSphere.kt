package com.blendra.app.camera

import com.blendra.app.scene.SceneObject
import com.blendra.app.transform.Vec3
import kotlin.math.max
import kotlin.math.sqrt

/** A sphere that contains a set of objects; used to frame the whole scene. */
object BoundingSphere {
    /** Half the diagonal of a unit primitive (sqrt(3) / 2). */
    private const val UNIT_HALF_DIAGONAL = 0.8660254f

    /** Returns centre and radius containing every object (each treated as a unit box scaled by its transform). */
    fun of(objects: List<SceneObject>): Pair<Vec3, Float> {
        require(objects.isNotEmpty()) { "no objects" }
        var cx = 0f; var cy = 0f; var cz = 0f
        for (o in objects) { cx += o.transform.position.x; cy += o.transform.position.y; cz += o.transform.position.z }
        val n = objects.size
        val center = Vec3(cx / n, cy / n, cz / n)
        var radius = 0f
        for (o in objects) {
            val p = o.transform.position
            val dx = p.x - center.x; val dy = p.y - center.y; val dz = p.z - center.z
            val s = o.transform.scale
            radius = max(radius, sqrt(dx * dx + dy * dy + dz * dz) + UNIT_HALF_DIAGONAL * max(s.x, max(s.y, s.z)))
        }
        return center to radius
    }
}
