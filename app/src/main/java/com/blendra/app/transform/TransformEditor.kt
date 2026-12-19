package com.blendra.app.transform

enum class TransformMode { MOVE, ROTATE, SCALE }

/** Step-wise editing of a [Transform] for the property panel. Pure Kotlin. */
object TransformEditor {
    const val MOVE_STEP = 0.25f
    const val ROTATE_STEP = 15f
    const val SCALE_STEP = 0.1f
    const val MIN_SCALE = 0.1f
    const val MAX_SCALE = 200f
    const val MAX_POSITION = 1000f

    /** Value of [axis] (0 = X, 1 = Y, 2 = Z) for the given [mode]. */
    fun value(t: Transform, mode: TransformMode, axis: Int): Float = component(vector(t, mode), axis)

    /** Sets one component to an exact [value] (typed by the user), clamped to the valid range. */
    fun set(t: Transform, mode: TransformMode, axis: Int, value: Float): Transform {
        if (value.isNaN() || value.isInfinite()) return t
        return when (mode) {
            TransformMode.MOVE -> t.copy(position = with(t.position, axis) { value.coerceIn(-MAX_POSITION, MAX_POSITION) })
            TransformMode.ROTATE -> t.copy(rotationDegrees = with(t.rotationDegrees, axis) { wrapDegrees(value) })
            TransformMode.SCALE -> t.copy(scale = with(t.scale, axis) { value.coerceIn(MIN_SCALE, MAX_SCALE) })
        }
    }

    /** Moves/rotates/scales along [axis] by one step in [direction] (+1 or -1). */
    fun step(t: Transform, mode: TransformMode, axis: Int, direction: Int): Transform {
        val dir = if (direction >= 0) 1f else -1f
        return when (mode) {
            TransformMode.MOVE -> t.copy(
                position = with(t.position, axis) { (it + dir * MOVE_STEP).coerceIn(-MAX_POSITION, MAX_POSITION) },
            )
            TransformMode.ROTATE -> t.copy(
                rotationDegrees = with(t.rotationDegrees, axis) { wrapDegrees(it + dir * ROTATE_STEP) },
            )
            TransformMode.SCALE -> t.copy(
                scale = with(t.scale, axis) { (round2(it + dir * SCALE_STEP)).coerceIn(MIN_SCALE, MAX_SCALE) },
            )
        }
    }

    /** Maps any angle into (-180, 180]. */
    fun wrapDegrees(d: Float): Float {
        var r = d % 360f
        if (r > 180f) r -= 360f
        if (r <= -180f) r += 360f
        return r
    }

    private fun round2(v: Float) = Math.round(v * 100f) / 100f

    private fun vector(t: Transform, mode: TransformMode) = when (mode) {
        TransformMode.MOVE -> t.position
        TransformMode.ROTATE -> t.rotationDegrees
        TransformMode.SCALE -> t.scale
    }

    private fun component(v: Vec3, axis: Int) = when (axis) {
        0 -> v.x
        1 -> v.y
        2 -> v.z
        else -> throw IllegalArgumentException("axis must be 0..2")
    }

    private inline fun with(v: Vec3, axis: Int, f: (Float) -> Float): Vec3 = when (axis) {
        0 -> v.copy(x = f(v.x))
        1 -> v.copy(y = f(v.y))
        2 -> v.copy(z = f(v.z))
        else -> throw IllegalArgumentException("axis must be 0..2")
    }
}
