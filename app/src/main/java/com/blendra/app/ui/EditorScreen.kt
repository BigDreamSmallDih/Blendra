package com.blendra.app.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.blendra.app.gizmo.EditorTool
import com.blendra.app.material.MaterialBinaries
import com.blendra.app.mcp.CommandRunner
import com.blendra.app.mcp.RelayClient
import com.blendra.app.mcp.RelayHandler
import com.blendra.app.mcp.RelaySettings
import com.blendra.app.scene.ObjectKind
import com.blendra.app.storage.Autosave
import com.blendra.app.storage.ProjectFile
import com.blendra.app.transform.TransformEditor
import com.blendra.app.transform.TransformMode
import com.blendra.app.viewport.FilamentViewport
import com.blendra.app.viewport.SceneSnapshot
import com.blendra.app.viewport.ViewInfo
import com.blendra.app.viewport.ViewportSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingOpen by remember { mutableStateOf<Uri?>(null) }
    var autosave by remember { mutableStateOf<Autosave?>(null) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) autosave?.flush()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ---- connection to Claude (MCP relay) ----
    val relaySettings = remember { RelaySettings(context) }
    var claudeStatus by remember { mutableStateOf<RelayClient.Status>(RelayClient.Status.Off) }
    var showClaude by remember { mutableStateOf(false) }
    class Ask(val prompt: String, val answer: (Boolean) -> Unit)
    val asks = remember { mutableStateListOf<Ask>() }
    val relayHandler = remember(session) {
        session?.let { s ->
            RelayHandler(CommandRunner(s.remoteControl)) { prompt, answer -> asks.add(Ask(prompt, answer)) }
        }
    }
    val currentHandler by rememberUpdatedState(relayHandler)
    val relay = remember {
        RelayClient(
            onFrame = { text, send -> currentHandler?.onMessage(text, send) },
            onStatus = { claudeStatus = it },
        )
    }
    DisposableEffect(Unit) { onDispose { relay.stop() } }
    LaunchedEffect(session) {
        if (session != null && relaySettings.enabled && relaySettings.url.isNotBlank() && relay.isIdle()) {
            relay.start(relaySettings.url, relaySettings.token)
        }
    }

    fun openProject(uri: Uri) {
        scope.launch {
            val bytes = readLimited(context, uri, ProjectFile.MAX_BYTES)
            val s = session
            if (bytes == null || s == null) {
                toast(context, "Could not read that file (or it is too large)")
                return@launch
            }
            try {
                val n = s.loadProject(String(bytes, Charsets.UTF_8))
                toast(context, "Opened project ($n objects)")
            } catch (e: ProjectFile.ProjectFormatException) {
                toast(context, "Cannot open: ${e.message}")
            }
        }
    }

    // The user picks every file through the system file picker; the app never browses storage itself.
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            if (scene.objects.isEmpty()) openProject(uri) else pendingOpen = uri
        }
    }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = session?.projectJson()
        if (uri != null && text != null) {
            scope.launch {
                val ok = writeTo(context, uri, text.toByteArray(Charsets.UTF_8))
                toast(context, if (ok) "Project saved" else "Could not save the project")
            }
        }
    }
    val glbLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("model/gltf-binary")) { uri ->
        val bytes = session?.exportGlb()
        if (uri != null && bytes != null) {
            scope.launch {
                val ok = writeTo(context, uri, bytes)
                toast(context, if (ok) "Exported GLB" else "Could not export the GLB")
            }
        }
    }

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
            onOpenProject = { openLauncher.launch(arrayOf("*/*")) },
            onSaveProject = { saveLauncher.launch("Untitled.blendra.json") },
            claudeStatus = claudeStatus,
            onClaude = { showClaude = true },
            onExportGlb = {
                if (scene.objects.none { it.visible }) toast(context, "Nothing visible to export")
                else glbLauncher.launch("Untitled.glb")
            },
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
                        if (s != null) {
                            val saver = Autosave(java.io.File(context.filesDir, "autosave.blendra.json")) { s.projectJson() }
                            autosave = saver
                            // Bring back the last scene before listening, so the restore is not saved over itself.
                            saver.read()?.let { text -> runCatching { s.loadProject(text) } }
                            s.setOnSceneChanged { snap -> scene = snap; saver.schedule() }
                        } else {
                            autosave?.cancel()
                            autosave = null
                        }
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
                    onMaterial = { id, m -> session?.setMaterial(id, m) },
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
            text = { Text("You can bring it back with Edit > Undo.", fontSize = 13.sp) },
            confirmButton = { TextButton(onClick = { session?.deleteSelected(); confirmDelete = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    if (showClaude) {
        ClaudeConnectionDialog(
            initialUrl = relaySettings.url,
            initialToken = relaySettings.token,
            status = claudeStatus,
            onConnect = { url, token ->
                relaySettings.url = url; relaySettings.token = token; relaySettings.enabled = true
                relay.start(url, token)
            },
            onDisconnect = {
                relaySettings.enabled = false
                relay.stop()
                // Anything still waiting for an answer is refused.
                asks.toList().forEach { it.answer(false) }
                asks.clear()
            },
            onDismiss = { showClaude = false },
        )
    }

    asks.firstOrNull()?.let { ask ->
        ClaudeConfirmDialog(ask.prompt) { accepted ->
            asks.remove(ask)
            ask.answer(accepted)
        }
    }

    pendingOpen?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingOpen = null },
            title = { Text("Open project?", fontSize = 16.sp) },
            text = { Text("This replaces the current scene. Unsaved changes are lost.", fontSize = 13.sp) },
            confirmButton = { TextButton(onClick = { pendingOpen = null; openProject(uri) }) { Text("Open") } },
            dismissButton = { TextButton(onClick = { pendingOpen = null }) { Text("Cancel") } },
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

private fun toast(context: Context, message: String) =
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

private suspend fun writeTo(context: Context, uri: Uri, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } != null
    }.getOrDefault(false)
}

/** Reads at most [max] bytes; returns null on failure or when the file is larger. */
private suspend fun readLimited(context: Context, uri: Uri, max: Int): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > max) return@runCatching null
            }
            out.toByteArray()
        }
    }.getOrNull()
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
