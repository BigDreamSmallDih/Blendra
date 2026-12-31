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
    /** Black or white, whichever contrasts more with the accent (break-even luminance is ~0.18, not 0.45). */
    val OnAccent: Color get() = if (p.accent.luminance() > 0.18f) Color(0xFF101010) else Color.White
    val AxisX = Color(0xFFFF3352)
    val AxisY = Color(0xFF8BDC00)
    val AxisZ = Color(0xFF2890FF)
}

/** Plus Jakarta Sans (SIL Open Font License), four weights. */
val AppFont = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
)

private fun typographyFor(AppFont: FontFamily): Typography {
    val t = Typography()
    return Typography(
        displayLarge = t.displayLarge.copy(fontFamily = AppFont),
        displayMedium = t.displayMedium.copy(fontFamily = AppFont),
        displaySmall = t.displaySmall.copy(fontFamily = AppFont),
        headlineLarge = t.headlineLarge.copy(fontFamily = AppFont),
        headlineMedium = t.headlineMedium.copy(fontFamily = AppFont),
        headlineSmall = t.headlineSmall.copy(fontFamily = AppFont),
        titleLarge = t.titleLarge.copy(fontFamily = AppFont),
        titleMedium = t.titleMedium.copy(fontFamily = AppFont),
        titleSmall = t.titleSmall.copy(fontFamily = AppFont),
        bodyLarge = t.bodyLarge.copy(fontFamily = AppFont),
        bodyMedium = t.bodyMedium.copy(fontFamily = AppFont),
        bodySmall = t.bodySmall.copy(fontFamily = AppFont),
        labelLarge = t.labelLarge.copy(fontFamily = AppFont),
        labelMedium = t.labelMedium.copy(fontFamily = AppFont),
        labelSmall = t.labelSmall.copy(fontFamily = AppFont),
    )
}

private val BuiltInTypography = typographyFor(AppFont)

@Composable
fun BlendraTheme(content: @Composable () -> Unit) {
    val p = ThemeState.palette
    val onAccent = BlenderColors.OnAccent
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
    val custom = FontState.custom
    val typography = if (custom == null) BuiltInTypography else androidx.compose.runtime.remember(custom) { typographyFor(custom) }
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
}
