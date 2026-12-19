package com.blendra.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Step-by-step tour of the app. */
@Composable
fun TutorialDialog(onClose: () -> Unit) {
    val s = LocalStrings.current
    val h = homeTextFor(s)
    val steps = remember(s) { tutorialSteps(s) }
    var index by remember { mutableIntStateOf(0) }
    val step = steps[index]
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .width(520.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, BlenderColors.Border, RoundedCornerShape(14.dp))
                .background(BlenderColors.Header)
                .padding(20.dp),
        ) {
            Text("${index + 1} ${h.stepOf} ${steps.size}", color = BlenderColors.TextDim, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Text(step.title, color = BlenderColors.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(step.body, color = BlenderColors.Text, fontSize = 14.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                steps.indices.forEach { i ->
                    Box(
                        Modifier.size(7.dp).clip(CircleShape)
                            .background(if (i == index) BlenderColors.Accent else BlenderColors.Field),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onClose) { Text(h.skip, color = BlenderColors.TextDim) }
                Spacer(Modifier.weight(1f))
                if (index > 0) TextButton(onClick = { index-- }) { Text(h.back) }
                Button(
                    onClick = { if (index == steps.lastIndex) onClose() else index++ },
                    colors = ButtonDefaults.buttonColors(containerColor = BlenderColors.Accent),
                ) { Text(if (index == steps.lastIndex) h.done else h.next) }
            }
        }
    }
}
