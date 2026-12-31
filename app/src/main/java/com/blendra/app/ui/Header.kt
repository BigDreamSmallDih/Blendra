package com.blendra.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendra.app.mcp.RelayClient
import com.blendra.app.scene.ObjectKind

/** Top bar: app name, Blender-like menus (View, Select, Add, Object) and the mode label. */
@Composable
fun Header(
    hasSelection: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenProject: () -> Unit,
    onSaveProject: () -> Unit,
    onImportGlb: () -> Unit,
    onExportGlb: () -> Unit,
    claudeStatus: RelayClient.Status,
    onClaude: () -> Unit,
    showGrid: Boolean,
    showPanel: Boolean,
    onAdd: (ObjectKind) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    editLabel: String,
    convertLabel: String,
    onEditMode: () -> Unit,
    onConvert: () -> Unit,
    onSelectNone: () -> Unit,
    onResetView: () -> Unit,
    onFrameSelected: () -> Unit,
    onToggleGrid: () -> Unit,
    onTogglePanel: () -> Unit,
    onSettings: () -> Unit,
    onHome: () -> Unit,
    onTutorial: () -> Unit,
    onContributors: () -> Unit,
    onTour: () -> Unit,
    targets: TourTargets,
) {
    val s = LocalStrings.current
    Row(
        Modifier.fillMaxWidth().height(38.dp).background(BlenderColors.Header),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.fillMaxHeight().padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text("Blendra", color = BlenderColors.Accent, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        }
        MenuButton(s.file, Modifier.tourTarget(targets, "file")) { close ->
            Item(tourLabel(s)) { onTour(); close() }
            Item(s.openProject) { onOpenProject(); close() }
            Item(s.saveProject) { onSaveProject(); close() }
            Item(s.importGlb) { onImportGlb(); close() }
            Item(s.exportGlb) { onExportGlb(); close() }
            Item(s.settings) { onSettings(); close() }
            Item(homeTextFor(s).tutorial) { onTutorial(); close() }
            Item(homeTextFor(s).contributors) { onContributors(); close() }
            Item(homeTextFor(s).goHome) { onHome(); close() }
        }
        MenuButton(s.edit) { close ->
            Item(s.undo, enabled = canUndo) { onUndo(); close() }
            Item(s.redo, enabled = canRedo) { onRedo(); close() }
            Item(s.none, enabled = hasSelection) { onSelectNone(); close() }
        }
        MenuButton(s.view) { close ->
            Item(s.resetView) { onResetView(); close() }
            Item(s.frameSelected) { onFrameSelected(); close() }
            Item(check(showGrid, s.grid)) { onToggleGrid(); close() }
            Item(check(showPanel, s.sidePanel)) { onTogglePanel(); close() }
        }
        MenuButton(s.add, Modifier.tourTarget(targets, "add")) { close ->
            Item(s.cube) { onAdd(ObjectKind.CUBE); close() }
            Item(s.sphere) { onAdd(ObjectKind.SPHERE); close() }
            Item(s.cylinder) { onAdd(ObjectKind.CYLINDER); close() }
            Item(s.cone) { onAdd(ObjectKind.CONE); close() }
            Item(s.torus) { onAdd(ObjectKind.TORUS); close() }
            Item(s.capsule) { onAdd(ObjectKind.CAPSULE); close() }
            Item(s.plane) { onAdd(ObjectKind.PLANE); close() }
            Item(s.wedge) { onAdd(ObjectKind.WEDGE); close() }
        }
        MenuButton(s.objectMenu) { close ->
            Item(s.duplicate, enabled = hasSelection) { onDuplicate(); close() }
            Item(s.delete, enabled = hasSelection) { onDelete(); close() }
            Item(editLabel, enabled = hasSelection) { onEditMode(); close() }
            Item(convertLabel, enabled = hasSelection) { onConvert(); close() }
        }
        Box(Modifier.fillMaxHeight().tourTarget(targets, "mcp").semantics { role = Role.Button; contentDescription = s.mcpTitle }.clickable(onClick = onClaude).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
            Text(
                if (claudeStatus == RelayClient.Status.Connected) "${s.mcp} ●" else s.mcp,
                color = if (claudeStatus == RelayClient.Status.Connected) BlenderColors.Text else BlenderColors.TextDim,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.tourTarget(targets, "undo")) {
            HeaderIcon(IconKind.UNDO, canUndo, s.undo, onUndo)
            HeaderIcon(IconKind.REDO, canRedo, s.redo, onRedo)
        }
        Box(
            Modifier.padding(horizontal = 4.dp).size(32.dp).tourTarget(targets, "panel").semantics { role = Role.Button; selected = showPanel; contentDescription = s.sidePanel }.clickable(onClick = onTogglePanel),
            contentAlignment = Alignment.Center,
        ) {
            BlenderIcon(IconKind.PANEL, if (showPanel) BlenderColors.Text else BlenderColors.TextDim, 16.dp)
        }
        Spacer(Modifier.width(4.dp))
    }
}

@Composable
private fun HeaderIcon(kind: IconKind, enabled: Boolean, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).semantics { role = Role.Button; contentDescription = label }.clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BlenderIcon(kind, if (enabled) BlenderColors.Text else BlenderColors.TextDim.copy(alpha = 0.4f), 16.dp)
    }
}

private fun check(on: Boolean, label: String) = if (on) "✓  $label" else "     $label"

@Composable
private fun MenuButton(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxHeight().then(modifier)) {
        Box(
            Modifier.padding(vertical = 5.dp).fillMaxHeight().clip(RoundedCornerShape(9.dp)).semantics { role = Role.Button; contentDescription = label }.clickable { expanded = true }.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, color = BlenderColors.Text, fontSize = 13.sp)
        }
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
