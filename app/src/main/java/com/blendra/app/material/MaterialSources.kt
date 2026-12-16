package com.blendra.app.material

import com.google.android.filament.filamat.MaterialBuilder
import java.security.MessageDigest

/** Definition of one editor material: shader source plus how to configure the builder. */
class MaterialSpec(val name: String, private val source: String, private val configure: (MaterialBuilder) -> MaterialBuilder) {

    fun newBuilder(): MaterialBuilder = configure(MaterialBuilder().name(name).material(source))

    /** Changes whenever the shader, the Filament version or the compile options change. */
    fun cacheFileName(): String {
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$name|$source|$FILAMENT_VERSION|$COMPILE_OPTIONS_VERSION".toByteArray())
        return "$name-${digest.take(6).joinToString("") { "%02x".format(it) }}.filamat"
    }

    companion object {
        /** Keep in sync with `filament` in gradle/libs.versions.toml. */
        const val FILAMENT_VERSION = "1.68.5"

        /** Bump when [MaterialCompiler]'s builder options change. */
        const val COMPILE_OPTIONS_VERSION = "1"
    }
}

object MaterialSources {
    private const val LIT_SHADER = """
        void material(inout MaterialInputs material) {
            prepareMaterial(material);
            material.baseColor = materialParams.baseColor;
            material.roughness = materialParams.roughness;
            material.metallic = materialParams.metallic;
        }
    """

    private const val UNLIT_SHADER = """
        void material(inout MaterialInputs material) {
            prepareMaterial(material);
            material.baseColor = materialParams.color;
        }
    """

    /** Physically based lit material. Parameters: `baseColor` (float4), `roughness`, `metallic`. */
    val LIT = MaterialSpec("BlendraLit", LIT_SHADER) {
        it.shading(MaterialBuilder.Shading.LIT)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "baseColor")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "roughness")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "metallic")
    }

    /** Unlit single-colour material for lines (grid, axes, selection outline). Parameter: `color` (float4). */
    val UNLIT = MaterialSpec("BlendraUnlit", UNLIT_SHADER) {
        it.shading(MaterialBuilder.Shading.UNLIT)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT4, "color")
    }
}
