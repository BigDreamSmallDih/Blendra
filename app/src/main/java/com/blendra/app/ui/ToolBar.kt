package com.blendra.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.blendra.app.gizmo.EditorTool

/** Left tool bar: Select, Move, Rotate, Scale. The active tool is highlighted in the accent colour. */
@Composable
fun ToolBar(tool: EditorTool, onTool: (EditorTool) -> Unit) {
    Column(
        Modifier.padding(6.dp).width(44.dp).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(BlenderColors.Panel).padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        listOf(
            EditorTool.SELECT to IconKind.SELECT,
            EditorTool.MOVE to IconKind.MOVE,
            EditorTool.ROTATE to IconKind.ROTATE,
            EditorTool.SCALE to IconKind.SCALE,
        ).forEach { (t, icon) ->
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (t == tool) BlenderColors.Accent else Color.Transparent)
                    .clickable { onTool(t) },
                contentAlignment = Alignment.Center,
            ) {
                BlenderIcon(icon, BlenderColors.Text, 20.dp)
            }
        }
    }
}
