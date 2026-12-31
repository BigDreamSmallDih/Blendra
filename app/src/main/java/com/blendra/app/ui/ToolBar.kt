package com.blendra.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.blendra.app.gizmo.EditorTool

/** Left tool bar: Select, Move, Rotate, Scale. The active tool is highlighted in the accent colour. */
@Composable
fun ToolBar(tool: EditorTool, onTool: (EditorTool) -> Unit) {
    val s = LocalStrings.current
    val tools = listOf(
        Triple(EditorTool.SELECT, IconKind.SELECT, s.select),
        Triple(EditorTool.MOVE, IconKind.MOVE, s.moveTool),
        Triple(EditorTool.ROTATE, IconKind.ROTATE, s.rotateTool),
        Triple(EditorTool.SCALE, IconKind.SCALE, s.scaleTool),
    )
    Column(
        Modifier.padding(6.dp).width(52.dp).fillMaxHeight().clip(RoundedCornerShape(16.dp))
            .background(BlenderColors.Panel)
            .border(1.dp, BlenderColors.Border, RoundedCornerShape(16.dp))
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        tools.forEach { (t, icon, label) ->
            val active = t == tool
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) BlenderColors.Accent else Color.Transparent)
                    .semantics {
                        role = Role.RadioButton
                        selected = active
                        contentDescription = label
                    }
                    .clickable { onTool(t) },
                contentAlignment = Alignment.Center,
            ) {
                val iconColor = if (active) BlenderColors.OnAccent else BlenderColors.Text
                BlenderIcon(icon, iconColor, 20.dp)
            }
        }
    }
}
