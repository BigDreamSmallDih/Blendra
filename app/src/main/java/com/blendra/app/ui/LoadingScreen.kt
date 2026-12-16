package com.blendra.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shown while the editor starts. [percent] is real progress (materials, then scene setup). */
@Composable
fun LoadingScreen(percent: Int) {
    Box(Modifier.fillMaxSize().background(BlenderColors.Panel), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Blendra", color = BlenderColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            LinearProgressIndicator(
                progress = { percent.coerceIn(0, 100) / 100f },
                modifier = Modifier.width(220.dp),
                color = BlenderColors.Accent,
                trackColor = BlenderColors.Field,
            )
            Text("$percent%", color = BlenderColors.TextDim, fontSize = 12.sp)
        }
    }
}

@Composable
fun StartupError(message: String) {
    Box(Modifier.fillMaxSize().background(BlenderColors.Panel), contentAlignment = Alignment.Center) {
        Text(
            "Blendra could not start\n$message",
            color = BlenderColors.Text,
            fontSize = 13.sp,
            modifier = Modifier.padding(24.dp),
        )
    }
}
