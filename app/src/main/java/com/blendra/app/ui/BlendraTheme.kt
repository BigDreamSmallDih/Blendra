package com.blendra.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.blendra.app.R

/** The interface colours. Every value follows the active [ThemeState] palette. */
object BlenderColors {
    private val p: Palette get() = ThemeState.palette
    val Header: Color get() = p.header
    val Panel: Color get() = p.panel
    val PanelAlt: Color get() = p.panelAlt
    val Field: Color get() = p.field
    val Border: Color get() = p.border
    val Text: Color get() = p.text
    val TextDim: Color get() = p.textDim
    val Accent: Color get() = p.accent
    val Selected: Color get() = p.selected
    val Orange: Color get() = p.orange
    val AxisX = Color(0xFFFF3352)
    val AxisY = Color(0xFF8BDC00)
    val AxisZ = Color(0xFF2890FF)
}

/** Google Sans, four weights. */
val GoogleSans = FontFamily(
    Font(R.font.google_sans_regular, FontWeight.Normal),
    Font(R.font.google_sans_medium, FontWeight.Medium),
    Font(R.font.google_sans_semibold, FontWeight.SemiBold),
    Font(R.font.google_sans_bold, FontWeight.Bold),
)

private fun googleSansTypography(): Typography {
    val t = Typography()
    return Typography(
        displayLarge = t.displayLarge.copy(fontFamily = GoogleSans),
        displayMedium = t.displayMedium.copy(fontFamily = GoogleSans),
        displaySmall = t.displaySmall.copy(fontFamily = GoogleSans),
        headlineLarge = t.headlineLarge.copy(fontFamily = GoogleSans),
        headlineMedium = t.headlineMedium.copy(fontFamily = GoogleSans),
        headlineSmall = t.headlineSmall.copy(fontFamily = GoogleSans),
        titleLarge = t.titleLarge.copy(fontFamily = GoogleSans),
        titleMedium = t.titleMedium.copy(fontFamily = GoogleSans),
        titleSmall = t.titleSmall.copy(fontFamily = GoogleSans),
        bodyLarge = t.bodyLarge.copy(fontFamily = GoogleSans),
        bodyMedium = t.bodyMedium.copy(fontFamily = GoogleSans),
        bodySmall = t.bodySmall.copy(fontFamily = GoogleSans),
        labelLarge = t.labelLarge.copy(fontFamily = GoogleSans),
        labelMedium = t.labelMedium.copy(fontFamily = GoogleSans),
        labelSmall = t.labelSmall.copy(fontFamily = GoogleSans),
    )
}

private val Fonts = googleSansTypography()

@Composable
fun BlendraTheme(content: @Composable () -> Unit) {
    val p = ThemeState.palette
    val onAccent = if (p.accent.luminance() > 0.45f) Color(0xFF101010) else Color.White
    val scheme = if (p.dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = onAccent, background = p.panel, onBackground = p.text,
            surface = p.header, onSurface = p.text, surfaceVariant = p.field, onSurfaceVariant = p.text,
            error = Color(0xFFFF6B6B),
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = onAccent, background = p.panel, onBackground = p.text,
            surface = p.header, onSurface = p.text, surfaceVariant = p.field, onSurfaceVariant = p.text,
            error = Color(0xFFB3261E),
        )
    }
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp),
        large = RoundedCornerShape(18.dp), extraLarge = RoundedCornerShape(24.dp),
    )
    MaterialTheme(colorScheme = scheme, typography = Fonts, shapes = shapes, content = content)
}
