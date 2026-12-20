package com.blendra.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** One colour theme for the whole interface (the 3D viewport background stays dark in every theme). */
class Palette(
    val id: String,
    val name: String,
    val dark: Boolean,
    val header: Color,
    val panel: Color,
    val panelAlt: Color,
    val field: Color,
    val border: Color,
    val text: Color,
    val textDim: Color,
    val accent: Color,
    val selected: Color,
    val orange: Color,
)

private fun c(hex: Long) = Color(0xFF000000 or hex)

object Themes {
    const val DEFAULT_ID = "studio_dark"

    val all: List<Palette> = listOf(
        Palette(
            "studio_dark", "Studio Dark (Default)", true,
            header = c(0x303030), panel = c(0x282828), panelAlt = c(0x1D1D1D), field = c(0x545454), border = c(0x181818),
            text = c(0xE6E6E6), textDim = c(0x9D9D9D), accent = c(0x4772B3), selected = c(0x334D80), orange = c(0xF5A742),
        ),
        Palette(
            "studio_light", "Studio Light", false,
            header = c(0xDCDCDC), panel = c(0xEDEDED), panelAlt = c(0xFAFAFA), field = c(0xC8C8C8), border = c(0xB4B4B4),
            text = c(0x1F1F1F), textDim = c(0x626262), accent = c(0x3E6AAE), selected = c(0xB5C9E8), orange = c(0xC96F12),
        ),
        Palette(
            "dark_high_contrast", "Dark High Contrast", true,
            header = c(0x000000), panel = c(0x000000), panelAlt = c(0x0A0A0A), field = c(0x2E2E2E), border = c(0x7A7A7A),
            text = c(0xFFFFFF), textDim = c(0xD2D2D2), accent = c(0x3FA9FF), selected = c(0x00508F), orange = c(0xFFB000),
        ),
        Palette(
            "catppuccin_mocha", "Catppuccin Mocha", true,
            header = c(0x181825), panel = c(0x1E1E2E), panelAlt = c(0x11111B), field = c(0x45475A), border = c(0x11111B),
            text = c(0xCDD6F4), textDim = c(0xA6ADC8), accent = c(0x89B4FA), selected = c(0x3B4261), orange = c(0xFAB387),
        ),
        Palette(
            "catppuccin_latte", "Catppuccin Latte", false,
            header = c(0xE6E9EF), panel = c(0xEFF1F5), panelAlt = c(0xF7F8FB), field = c(0xCCD0DA), border = c(0xBCC0CC),
            text = c(0x4C4F69), textDim = c(0x6C6F85), accent = c(0x1E66F5), selected = c(0xC5D4F7), orange = c(0xFE640B),
        ),
        Palette(
            "rose_pine", "Ros\u00E9 Pine", true,
            header = c(0x1F1D2E), panel = c(0x191724), panelAlt = c(0x14121D), field = c(0x403D52), border = c(0x110F1A),
            text = c(0xE0DEF4), textDim = c(0x908CAA), accent = c(0xC4A7E7), selected = c(0x3A3452), orange = c(0xF6C177),
        ),
        Palette(
            "gruvbox_dark", "Gruvbox Dark", true,
            header = c(0x3C3836), panel = c(0x282828), panelAlt = c(0x1D2021), field = c(0x504945), border = c(0x1D2021),
            text = c(0xEBDBB2), textDim = c(0xA89984), accent = c(0x83A598), selected = c(0x45585E), orange = c(0xFE8019),
        ),
        Palette(
            "cozy_cocoa", "Cozy Cocoa", true,
            header = c(0x2B2420), panel = c(0x241E1A), panelAlt = c(0x1C1714), field = c(0x4A3F38), border = c(0x3A312B),
            text = c(0xF0E6DA), textDim = c(0xB8A898), accent = c(0xE0A96D), selected = c(0x4F3D2E), orange = c(0xF2A65A),
        ),
        Palette(
            "cozy_cream", "Cozy Cream", false,
            header = c(0xE9DECD), panel = c(0xF3EADB), panelAlt = c(0xFBF5EA), field = c(0xD8C9B3), border = c(0xD2C2A9),
            text = c(0x3B3128), textDim = c(0x6E6052), accent = c(0xB8693A), selected = c(0xEBCFB2), orange = c(0xC4631A),
        ),
        Palette(
            "nord", "Nord", true,
            header = c(0x3B4252), panel = c(0x2E3440), panelAlt = c(0x262B35), field = c(0x4C566A), border = c(0x20242C),
            text = c(0xD8DEE9), textDim = c(0x9AA5B8), accent = c(0x88C0D0), selected = c(0x445468), orange = c(0xEBCB8B),
        ),
    )

    fun byId(id: String?): Palette = all.firstOrNull { it.id == id } ?: all.first()
}

/** The active theme. Reading [palette] inside a composable makes it recompose when the theme changes. */
object ThemeState {
    var palette: Palette by mutableStateOf(Themes.all.first())
        private set

    fun set(p: Palette) { palette = p }
}
