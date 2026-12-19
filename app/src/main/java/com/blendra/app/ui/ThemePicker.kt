package com.blendra.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A small preview of a palette: header, panel and accent bands plus a text sample. */
@Composable
fun PalettePreview(p: Palette, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .width(138.dp)
            .clip(shape)
            .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) p.accent else p.border), shape)
            .background(p.panel)
            .clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().height(18.dp).background(p.header))
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(p.accent))
            Column {
                Box(Modifier.width(44.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(p.text))
                Spacer(Modifier.height(4.dp))
                Box(Modifier.width(30.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(p.textDim))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(p.field))
            Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(p.selected))
            Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(p.orange))
        }
        Text(
            p.name, color = p.text, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 2,
            modifier = Modifier.padding(8.dp),
        )
    }
}

/** First-run screen: pick a colour theme. The choice applies live; it can be changed later in Settings. */
@Composable
fun ThemePicker(currentId: String, onPick: (Palette) -> Unit, onContinue: () -> Unit) {
    val h = homeTextFor(LocalStrings.current)
    Column(
        Modifier.fillMaxSize().background(BlenderColors.Panel).windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(h.chooseTheme, color = BlenderColors.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(h.chooseThemeHint, color = BlenderColors.TextDim, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).wrapContentWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Themes.all.forEach { p -> PalettePreview(p, selected = p.id == currentId, onClick = { onPick(p) }) }
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onContinue, colors = ButtonDefaults.buttonColors(containerColor = BlenderColors.Accent)) {
            Text(h.continueButton)
        }
    }
}
