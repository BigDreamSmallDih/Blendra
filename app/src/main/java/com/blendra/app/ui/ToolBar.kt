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
import androidx.compose.ui.unit.dp
import com.blendra.app.gizmo.EditorTool

/** Left tool bar: Select, Move, Rotate, Scale. The active tool is highlighted in the accent colour. */
@Composable
fun ToolBar(tool: EditorTool, onTool: (EditorTool) -> Unit) {
    Column(
        Modifier.width(40.dp).fillMaxHeight().background(BlenderColors.Header).padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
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
                    .size(32.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (t == tool) BlenderColors.Accent else BlenderColors.Header)
                    .clickable { onTool(t) },
                contentAlignment = Alignment.Center,
            ) {
                BlenderIcon(icon, BlenderColors.Text, 20.dp)
            }
        }
    }
}
