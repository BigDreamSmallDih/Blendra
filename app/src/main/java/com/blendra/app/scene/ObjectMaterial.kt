package com.blendra.app.scene

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Surface look of an object: base colour (sRGB, 0..1 per channel, like a hex colour), roughness and
 * metallic (0..1). Filament and glTF want linear colour, see [linear].
 */
data class ObjectMaterial(
    val r: Float,
    val g: Float,
    val b: Float,
    val roughness: Float = 0.55f,
    val metallic: Float = 0f,
) {
    init {
        require(r in 0f..1f && g in 0f..1f && b in 0f..1f) { "colour channels must be 0..1" }
        require(roughness in 0f..1f && metallic in 0f..1f) { "roughness and metallic must be 0..1" }
    }

    /** Base colour as linear RGB. */
    fun linear(): FloatArray = floatArrayOf(srgbToLinear(r), srgbToLinear(g), srgbToLinear(b))

    /** `#RRGGBB`. */
    fun hex(): String = "#%02X%02X%02X".format(channel(r), channel(g), channel(b))

    fun withColor(hex: String): ObjectMaterial? {
        val c = parseHex(hex) ?: return null
        return copy(r = c[0], g = c[1], b = c[2])
    }

    companion object {
        /** Neutral grey, close to the editor's original look. */
        val DEFAULT = ObjectMaterial(187 / 255f, 187 / 255f, 190 / 255f)

        /** Parses `#RRGGBB` (the `#` is optional). Returns channels 0..1 or null. */
        fun parseHex(text: String): FloatArray? {
            val s = text.trim().removePrefix("#")
            if (s.length != 6 || s.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
            val v = s.toInt(16)
            return floatArrayOf(((v shr 16) and 255) / 255f, ((v shr 8) and 255) / 255f, (v and 255) / 255f)
        }

        fun srgbToLinear(c: Float): Float =
            if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()

        private fun channel(c: Float) = (c * 255f).roundToInt().coerceIn(0, 255)
    }
}
