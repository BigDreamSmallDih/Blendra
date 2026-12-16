package com.blendra.editor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val BlendraColors = darkColorScheme(
    primary = Color(0xFFF28C28),
    background = Color(0xFF1E1E24),
    surface = Color(0xFF26262E),
)

/** Editors are conventionally dark; a light theme can be added later. */
@Composable
fun BlendraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BlendraColors, content = content)
}
