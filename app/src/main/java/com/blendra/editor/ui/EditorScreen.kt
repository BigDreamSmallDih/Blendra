package com.blendra.editor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.blendra.editor.scene.ObjectKind
import com.blendra.editor.scene.SceneObject
import com.blendra.editor.transform.TransformEditor
import com.blendra.editor.transform.TransformMode
import com.blendra.editor.viewport.FilamentViewport
import com.blendra.editor.viewport.ViewportSession
import java.util.Locale

/** Main editor screen: the 3D viewport plus selection label, add/delete toolbar and transform panel. */
@Composable
fun EditorScreen() {
    var session by remember { mutableStateOf<ViewportSession?>(null) }
    var selected by remember { mutableStateOf<SceneObject?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(TransformMode.MOVE) }

    Box(modifier = Modifier.fillMaxSize()) {
        FilamentViewport(
            modifier = Modifier.fillMaxSize(),
            onSessionChanged = { session = it },
            onSelectedObjectChanged = { selected = it },
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(12.dp),
        ) {
            Text("BLENDRA", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(
                text = selected?.let { "Selected: ${it.name} (id ${it.id})" } ?: "Nothing selected",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            selected?.let { obj ->
                TransformPanel(
                    obj = obj,
                    mode = mode,
                    onModeChange = { mode = it },
                    onStep = { axis, dir ->
                        session?.setTransform(obj.id, TransformEditor.step(obj.transform, mode, axis, dir))
                    },
                )
            }
            Toolbar(
                hasSelection = selected != null,
                onAdd = { session?.addObject(it) },
                onDelete = { confirmDelete = true },
            )
            Text(
                text = "Drag: orbit   Pinch: zoom   Tap: select",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${selected?.name ?: "object"}?") },
            text = { Text("This cannot be undone yet.") },
            confirmButton = {
                TextButton(onClick = { session?.deleteSelected(); confirmDelete = false }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Toolbar(hasSelection: Boolean, onAdd: (ObjectKind) -> Unit, onDelete: () -> Unit) {
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = { onAdd(ObjectKind.CUBE) }) { Text("Cube") }
            FilledTonalButton(onClick = { onAdd(ObjectKind.SPHERE) }) { Text("Sphere") }
            FilledTonalButton(onClick = { onAdd(ObjectKind.CYLINDER) }) { Text("Cylinder") }
            Button(onClick = onDelete, enabled = hasSelection) { Text("Delete") }
        }
    }
}

@Composable
private fun TransformPanel(
    obj: SceneObject,
    mode: TransformMode,
    onModeChange: (TransformMode) -> Unit,
    onStep: (axis: Int, direction: Int) -> Unit,
) {
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TransformMode.values().forEach { m ->
                    FilterChip(
                        selected = m == mode,
                        onClick = { onModeChange(m) },
                        label = { Text(m.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            listOf("X", "Y", "Z").forEachIndexed { axis, label ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(label, color = MaterialTheme.colorScheme.primary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onStep(axis, -1) }) { Text("−") }
                        Text(
                            text = format(TransformEditor.value(obj.transform, mode, axis), mode),
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        OutlinedButton(onClick = { onStep(axis, +1) }) { Text("+") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.padding(8.dp)) { content() }
    }
}

private fun format(v: Float, mode: TransformMode): String = when (mode) {
    TransformMode.ROTATE -> String.format(Locale.US, "%.0f°", v)
    else -> String.format(Locale.US, "%.2f", v)
}
