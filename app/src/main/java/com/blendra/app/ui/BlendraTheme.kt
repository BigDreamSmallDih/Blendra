package com.blendra.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Neutral dark greys and a single blue accent, close to Blender's default theme. */
object BlenderColors {
    val Header = Color(0xFF303030)
    val Panel = Color(0xFF282828)
    val PanelAlt = Color(0xFF1D1D1D)
    val Field = Color(0xFF545454)
    val Border = Color(0xFF181818)
    val Text = Color(0xFFE6E6E6)
    val TextDim = Color(0xFF9D9D9D)
    val Accent = Color(0xFF4772B3)
    val Selected = Color(0xFF334D80)
    val Orange = Color(0xFFF5A742)
    val AxisX = Color(0xFFFF3352)
    val AxisY = Color(0xFF8BDC00)
    val AxisZ = Color(0xFF2890FF)
}

private val Scheme = darkColorScheme(
    primary = BlenderColors.Accent,
    onPrimary = Color.White,
    background = BlenderColors.Panel,
    onBackground = BlenderColors.Text,
    surface = BlenderColors.Header,
    onSurface = BlenderColors.Text,
    surfaceVariant = BlenderColors.Field,
    onSurfaceVariant = BlenderColors.Text,
    error = Color(0xFFFF6B6B),
)

@Composable
fun BlendraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
