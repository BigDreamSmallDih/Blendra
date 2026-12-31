package com.blendra.app.mcp

/**
 * Named material looks for MCP `apply_material_preset`, built on the colour /
 * roughness / metallic the renderer already supports (no glass or emissive yet).
 *
 * Each preset carries a colour so it looks like itself straight away; a client
 * may override just the colour and keep the finish (e.g. red plastic, blue
 * ceramic). Metals start at roughness 0.05 to 0.35, per the guide's advice.
 */
object MaterialPresets {
    val all: Map<String, MaterialPatch> = linkedMapOf(
        "plastic" to MaterialPatch("#D8D8DC", 0.35f, 0f),
        "rubber" to MaterialPatch("#2B2B2E", 0.9f, 0f),
        "wood" to MaterialPatch("#9A6B45", 0.75f, 0f),
        "skin" to MaterialPatch("#E0AC8A", 0.55f, 0f),
        "ceramic" to MaterialPatch("#F2F0EB", 0.15f, 0f),
        "matte_paint" to MaterialPatch("#7A7F87", 0.6f, 0f),
        "chrome" to MaterialPatch("#FFFFFF", 0.05f, 1f),
        "steel" to MaterialPatch("#B8BCC2", 0.35f, 1f),
        "gold" to MaterialPatch("#D4AF37", 0.25f, 1f),
        "copper" to MaterialPatch("#B87333", 0.3f, 1f),
    )

    val names: List<String> get() = all.keys.toList()

    /** The patch for [preset], with [colorOverride] replacing the preset colour when given. Null if unknown. */
    fun patch(preset: String, colorOverride: String?): MaterialPatch? =
        all[preset]?.let { if (colorOverride == null) it else it.copy(color = colorOverride) }
}
