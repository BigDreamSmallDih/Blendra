package com.blendra.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendra.app.scene.ObjectKind

/** Top bar: app name, Blender-like menus (View, Select, Add, Object) and the mode label. */
@Composable
fun Header(
    hasSelection: Boolean,
    showGrid: Boolean,
    showPanel: Boolean,
    onAdd: (ObjectKind) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onSelectNone: () -> Unit,
    onResetView: () -> Unit,
    onFrameSelected: () -> Unit,
    onToggleGrid: () -> Unit,
    onTogglePanel: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(30.dp).background(BlenderColors.Header),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Blendra",
            color = BlenderColors.Text,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        MenuButton("View") { close ->
            Item("Reset View") { onResetView(); close() }
            Item("Frame Selected") { onFrameSelected(); close() }
            Item(check(showGrid, "Grid")) { onToggleGrid(); close() }
            Item(check(showPanel, "Side Panel")) { onTogglePanel(); close() }
        }
        MenuButton("Select") { close ->
            Item("None", enabled = hasSelection) { onSelectNone(); close() }
        }
        MenuButton("Add") { close ->
            Item("Cube") { onAdd(ObjectKind.CUBE); close() }
            Item("Sphere") { onAdd(ObjectKind.SPHERE); close() }
            Item("Cylinder") { onAdd(ObjectKind.CYLINDER); close() }
        }
        MenuButton("Object") { close ->
            Item("Duplicate", enabled = hasSelection) { onDuplicate(); close() }
            Item("Delete", enabled = hasSelection) { onDelete(); close() }
        }
        Spacer(Modifier.weight(1f))
        Text("Object Mode", color = BlenderColors.TextDim, fontSize = 12.sp)
        Box(
            Modifier.padding(horizontal = 6.dp).size(26.dp).clickable(onClick = onTogglePanel),
            contentAlignment = Alignment.Center,
        ) {
            BlenderIcon(IconKind.PANEL, if (showPanel) BlenderColors.Text else BlenderColors.TextDim, 16.dp)
        }
        Spacer(Modifier.width(4.dp))
    }
}

private fun check(on: Boolean, label: String) = if (on) "✓  $label" else "     $label"

@Composable
private fun MenuButton(label: String, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Text(
            label,
            color = BlenderColors.Text,
            fontSize = 12.sp,
            modifier = Modifier
                .clickable { expanded = true }
                .padding(horizontal = 9.dp, vertical = 6.dp),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            content { expanded = false }
        }
    }
}

@Composable
private fun Item(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, fontSize = 13.sp) },
        onClick = onClick,
        enabled = enabled,
    )
}
