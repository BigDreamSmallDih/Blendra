package com.blendra.app.render

import com.google.android.filament.Engine
import com.google.android.filament.IndirectLight
import com.google.android.filament.Texture
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A procedural studio sky used for image based lighting, so metallic surfaces have something to
 * reflect and shaded sides are not pitch black. No image file is needed: the sky is a function of
 * direction, evaluated into a small cubemap (reflections) and projected into 3-band spherical
 * harmonics (diffuse light).
 *
 * Pure maths lives in [Sky] so it can be unit tested without Filament.
 */
object Sky {

    /** Linear RGB radiance looking along the unit direction (x, y, z); y is up. */
    fun radiance(x: Float, y: Float, z: Float): FloatArray {
        val up = y.coerceIn(-1f, 1f)
        val out = FloatArray(3)
        if (up >= 0f) {
            val t = sqrt(up) // quick rise from the horizon
            for (i in 0..2) out[i] = HORIZON[i] + (ZENITH[i] - HORIZON[i]) * t
        } else {
            val t = sqrt(-up)
            for (i in 0..2) out[i] = HORIZON_GROUND[i] + (GROUND[i] - HORIZON_GROUND[i]) * t
        }
        // A broad softbox high in front-left gives metals a bright reflection to show.
        val d = x * SOFT_X + y * SOFT_Y + z * SOFT_Z
        if (d > 0.82f) {
            val k = ((d - 0.82f) / 0.18f).coerceIn(0f, 1f)
            val boost = 3.5f * k * k
            for (i in 0..2) out[i] += boost
        }
        return out
    }

    /**
     * 3-band irradiance coefficients in Filament's layout (L00, L1-1, L10, L11, L2-2, L2-1, L20, L21, L22; rgb each),
     * already cosine convolved and divided by pi, so a uniform sky of radiance 1 gives 1 for the first coefficient.
     */
    fun irradianceSh(): FloatArray {
        val sums = Array(9) { DoubleArray(3) }
        val steps = 32
        val dTheta = PI / steps
        val dPhi = 2 * PI / (steps * 2)
        for (a in 0 until steps) {
            val theta = (a + 0.5) * dTheta
            val st = sin(theta)
            val ct = cos(theta)
            for (b in 0 until steps * 2) {
                val phi = (b + 0.5) * dPhi
                val x = (st * cos(phi)).toFloat()
                val y = ct.toFloat()
                val z = (st * sin(phi)).toFloat()
                val l = radiance(x, y, z)
                val w = st * dTheta * dPhi
                val basis = basis(x, y, z)
                for (k in 0 until 9) for (c in 0..2) sums[k][c] += l[c] * basis[k] * w
            }
        }
        val out = FloatArray(27)
        for (k in 0 until 9) for (c in 0..2) out[k * 3 + c] = (sums[k][c] * BAND_SCALE[k]).toFloat()
        return out
    }

    /** Normalised real spherical harmonics Y_lm in the same order as [irradianceSh]. */
    private fun basis(x: Float, y: Float, z: Float): DoubleArray = doubleArrayOf(
        K00,
        K1 * y, K1 * z, K1 * x,
        K2A * x * y, K2A * y * z, K20 * (3 * z * z - 1), K2A * x * z, K22 * (x * x - y * y),
    )

    // Cosine-lobe factor A_l / pi times the SH normalisation constant that Filament folds into its coefficients.
    private val BAND_SCALE = doubleArrayOf(
        1.0 * 0.282095,
        2.0 / 3.0 * 0.488603, 2.0 / 3.0 * 0.488603, 2.0 / 3.0 * 0.488603,
        0.25 * 1.092548, 0.25 * 1.092548, 0.25 * 0.315392, 0.25 * 1.092548, 0.25 * 0.546274,
    )
    private const val K00 = 0.282095
    private const val K1 = 0.488603
    private const val K2A = 1.092548
    private const val K20 = 0.315392
    private const val K22 = 0.546274

    private val HORIZON = floatArrayOf(0.62f, 0.66f, 0.72f)
    private val ZENITH = floatArrayOf(0.22f, 0.34f, 0.58f)
    private val HORIZON_GROUND = floatArrayOf(0.30f, 0.29f, 0.28f)
    private val GROUND = floatArrayOf(0.10f, 0.10f, 0.11f)
    private const val SOFT_X = -0.45f
    private const val SOFT_Z = 0.55f
    private val SOFT_Y: Float = sqrt(max(0f, 1f - SOFT_X * SOFT_X - SOFT_Z * SOFT_Z))

    /** Average radiance over the sphere; reflections blend towards it as roughness grows. */
    fun average(): FloatArray {
        val sh = irradianceSh()
        return floatArrayOf(sh[0], sh[1], sh[2])
    }

    /** Direction through the centre of texel (px, py) on cubemap face [face] of size [size]. */
    fun faceDirection(face: Int, px: Int, py: Int, size: Int): FloatArray {
        val u = 2f * (px + 0.5f) / size - 1f
        val v = 2f * (py + 0.5f) / size - 1f
        val (x, y, z) = when (face) {
            0 -> Triple(1f, -v, -u)
            1 -> Triple(-1f, -v, u)
            2 -> Triple(u, 1f, v)
            3 -> Triple(u, -1f, -v)
            4 -> Triple(u, -v, 1f)
            else -> Triple(-u, -v, -1f)
        }
        val len = sqrt(x * x + y * y + z * z)
        return floatArrayOf(x / len, y / len, z / len)
    }
}

/** Builds the Filament [IndirectLight] for [Sky]. Returns null if the device cannot create the cubemap. */
class SkyEnvironment private constructor(
    private val engine: Engine,
    val light: IndirectLight,
    private val texture: Texture?,
) {
    fun destroy() {
        engine.destroyIndirectLight(light)
        texture?.let { engine.destroyTexture(it) }
    }

    companion object {
        private const val SIZE = 32
        private const val LEVELS = 6 // 32, 16, 8, 4, 2, 1

        /** Overall brightness of the sky light. Tuned so a mid-grey object looks about as bright as before. */
        const val INTENSITY = 30_000f

        fun create(engine: Engine): SkyEnvironment? = try {
            val sh = Sky.irradianceSh()
            val average = Sky.average()
            val texture = Texture.Builder()
                .width(SIZE).height(SIZE)
                .levels(LEVELS)
                .sampler(Texture.Sampler.SAMPLER_CUBEMAP)
                .format(Texture.InternalFormat.R11F_G11F_B10F)
                .build(engine)
            for (level in 0 until LEVELS) {
                val size = SIZE shr level
                val blend = level / (LEVELS - 1f) * 0.85f
                val buf = ByteBuffer.allocateDirect(6 * size * size * 3 * 4).order(ByteOrder.nativeOrder())
                for (face in 0 until 6) for (py in 0 until size) for (px in 0 until size) {
                    val d = Sky.faceDirection(face, px, py, size)
                    val c = Sky.radiance(d[0], d[1], d[2])
                    for (i in 0..2) buf.putFloat(c[i] * (1f - blend) + average[i] * blend)
                }
                buf.flip()
                val offsets = IntArray(6) { it * size * size * 3 * 4 }
                texture.setImage(
                    engine, level,
                    Texture.PixelBufferDescriptor(buf, Texture.Format.RGB, Texture.Type.FLOAT),
                    offsets,
                )
            }
            val light = IndirectLight.Builder()
                .reflections(texture)
                .irradiance(3, sh)
                .intensity(INTENSITY)
                .build(engine)
            SkyEnvironment(engine, light, texture)
        } catch (e: Exception) {
            null
        }
    }
}
