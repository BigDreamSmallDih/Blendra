package com.blendra.app.render

import com.blendra.app.transform.Vec3

/**
 * Editor lighting as the user (or an AI through MCP `set_lighting`) controls it.
 *
 * Intensities are multipliers of the built-in defaults, so 1 is the original
 * look and 0 turns that part off. [sunDirection] is the direction the sunlight
 * travels (normalised), so the default points down and towards -x/-z: the sun
 * itself sits up and towards +x/+z. Pure data, so it can be unit tested and
 * carried by MCP commands without touching Filament.
 */
data class LightingSettings(
    val sunIntensity: Float = 1f,
    val sunDirection: Vec3 = DEFAULT_SUN_DIRECTION,
    val ambientIntensity: Float = 1f,
    val shadows: Boolean = true,
) {
    init {
        require(sunIntensity.isFinite() && sunIntensity in 0f..MAX_INTENSITY) { "sun intensity must be 0 to $MAX_INTENSITY" }
        require(ambientIntensity.isFinite() && ambientIntensity in 0f..MAX_INTENSITY) { "ambient intensity must be 0 to $MAX_INTENSITY" }
        require(sunDirection.x.isFinite() && sunDirection.y.isFinite() && sunDirection.z.isFinite()) { "sun direction must be finite" }
    }

    companion object {
        /** Largest intensity multiplier accepted from a remote client. */
        const val MAX_INTENSITY = 3f

        /** Normalised (-0.45, -1, -0.60): the key light direction the editor started with. */
        val DEFAULT_SUN_DIRECTION = Vec3(-0.36f, -0.8f, -0.48f)

        val DEFAULT = LightingSettings()
    }
}
