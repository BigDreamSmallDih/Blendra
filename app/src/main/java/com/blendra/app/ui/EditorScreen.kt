package com.blendra.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.blendra.app.gizmo.EditorTool
import com.blendra.app.material.MaterialBinaries
import com.blendra.app.scene.ObjectKind
import com.blendra.app.transform.TransformEditor
import com.blendra.app.transform.TransformMode
import com.blendra.app.viewport.FilamentViewport
import com.blendra.app.viewport.SceneSnapshot
import com.blendra.app.viewport.ViewInfo
import com.blendra.app.viewport.ViewportSession

/** Which transform field is being typed into. */
private data class EditTarget(val mode: TransformMode, val axis: Int)

/**
 * Blender-style editor layout for landscape: header with menus on top, tool
 * bar on the left, the 3D viewport in the middle (with overlays) and an
 * outliner + properties panel on the right.
 */
@Composable
fun EditorScreen(binaries: MaterialBinaries) {
    var session by remember { mutableStateOf<ViewportSession?>(null) }
    var scene by remember { mutableStateOf(SceneSnapshot(emptyList(), null)) }
    var view by remember { mutableStateOf<ViewInfo?>(null) }
    var tool by remember { mutableStateOf(EditorTool.SELECT) }
    var showPanel by remember { mutableStateOf(true) }
    var showGrid by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<EditTarget?>(null) }

    LaunchedEffect(session, tool) { session?.tool = tool }
    LaunchedEffect(session, showGrid) { session?.setGridVisible(showGrid) }

    val selected = scene.selected

    Column(
        Modifier
            .fillMaxSize()
            .background(BlenderColors.Header)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Header(
            hasSelection = selected != null,
            canUndo = scene.canUndo,
            canRedo = scene.canRedo,
            onUndo = { session?.undo() },
            onRedo = { session?.redo() },
            showGrid = showGrid,
            showPanel = showPanel,
            onAdd = { session?.addObject(it) },
            onDuplicate = { session?.duplicateSelected() },
            onDelete = { confirmDelete = true },
            onSelectNone = { session?.select(null) },
            onResetView = { session?.resetView() },
            onFrameSelected = { session?.frameSelected() },
            onToggleGrid = { showGrid = !showGrid },
            onTogglePanel = { showPanel = !showPanel },
        )
        Row(Modifier.weight(1f).fillMaxWidth()) {
            ToolBar(tool = tool, onTool = { tool = it })
            Box(Modifier.weight(1f).fillMaxHeight()) {
                FilamentViewport(
                    binaries = binaries,
                    modifier = Modifier.fillMaxSize(),
                    onSessionChanged = { s ->
                        session = s
                        s?.setOnSceneChanged { scene = it }
                        s?.setOnViewChanged { view = it }
                    },
                )
                ViewportInfo(selectedName = selected?.name, modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
                GizmoOverlay(view?.gizmo)
                view?.let { info ->
                    NavigationGizmo(
                        basis = info.basis,
                        onSnap = { yaw, pitch -> session?.snapView(yaw, pitch) },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    )
                }
            }
            if (showPanel) {
                SidePanel(
                    scene = scene,
                    onSelect = { session?.select(it) },
                    onToggleVisible = { id, visible -> session?.setVisible(id, visible) },
                    onRename = { id, name -> session?.rename(id, name) },
                    onStep = { mode, axis, dir ->
                        selected?.let { session?.setTransform(it.id, TransformEditor.step(it.transform, mode, axis, dir)) }
                    },
                    onEdit = { mode, axis -> editing = EditTarget(mode, axis) },
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${selected?.name ?: "object"}?", fontSize = 16.sp) },
            text = { Text("This cannot be undone yet.", fontSize = 13.sp) },
            confirmButton = { TextButton(onClick = { session?.deleteSelected(); confirmDelete = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    val target = editing
    if (target != null && selected != null) {
        NumberDialog(
            title = "${fieldTitle(target.mode)} ${"XYZ"[target.axis]}",
            initial = TransformEditor.value(selected.transform, target.mode, target.axis),
            onConfirm = { value ->
                session?.setTransform(selected.id, TransformEditor.set(selected.transform, target.mode, target.axis, value))
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

internal fun fieldTitle(mode: TransformMode) = when (mode) {
    TransformMode.MOVE -> "Location"
    TransformMode.ROTATE -> "Rotation"
    TransformMode.SCALE -> "Scale"
}

@Composable
private fun NumberDialog(title: String, initial: Float, onConfirm: (Float) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(java.lang.String.format(java.util.Locale.US, "%.3f", initial).trimEnd('0').trimEnd('.')) }
    val parsed = text.replace(',', '.').toFloatOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontSize = 16.sp) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                isError = parsed == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = { TextButton(onClick = { parsed?.let(onConfirm) }, enabled = parsed != null) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
