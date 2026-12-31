package com.blendra.app.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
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
import com.blendra.app.auth.AuthClient
import com.blendra.app.auth.AuthException
import com.blendra.app.auth.GoogleSignIn
import com.blendra.app.mcp.RelaySettings
import com.blendra.app.scene.ObjectKind
import com.blendra.app.storage.Autosave
import com.blendra.app.storage.CurrentProjectRef
import com.blendra.app.storage.ProjectFile
import com.blendra.app.storage.ProjectLibrary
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
fun EditorScreen(
    binaries: MaterialBinaries,
    settings: AppSettings,
    language: Language,
    onLanguage: (Language) -> Unit,
    themeId: String,
    onTheme: (String) -> Unit,
    start: StartAction,
    onHome: () -> Unit,
) {
    val str = LocalStrings.current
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
    // The Recent-library entry this editing session belongs to. Null until its first autosave
    // creates the entry; opening another project resets it so that project gets its own entry
    // instead of overwriting this one.
    val home = homeTextFor(str)
    val library = remember { ProjectLibrary(java.io.File(context.filesDir, "projects")) }
    val currentRef = remember { CurrentProjectRef(java.io.File(context.filesDir, "current-project.txt")) }
    var libraryId by remember { mutableStateOf<String?>(null) }
    var libraryName by remember { mutableStateOf("") }
    var libraryInitialized by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var editState by remember { mutableStateOf(com.blendra.app.viewport.EditState()) }
    val editText = editTextFor(str)
    var showTutorial by remember { mutableStateOf(false) }
    var showContributors by remember { mutableStateOf(false) }
    val targets = remember { TourTargets() }
    var showTour by remember { mutableStateOf(!settings.tourSeen) }
    var showBlen by remember { mutableStateOf(settings.showBlen) }
    val blenEvents = remember { kotlinx.coroutines.channels.Channel<com.blendra.app.viewport.RemoteActivity>(32, kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST) }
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
    var signedInEmail by remember { mutableStateOf(relaySettings.email) }
    var signingIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }
    class Ask(val prompt: String, val answer: (Boolean) -> Unit)
    val asks = remember { mutableStateListOf<Ask>() }
    val relayHandler = remember(session) {
        session?.let { s ->
            RelayHandler(CommandRunner(s.remoteControl)) { subject, answer -> asks.add(Ask(subject, answer)) }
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
                toast(context, str.fileUnreadable)
                return@launch
            }
            try {
                val n = s.loadProject(String(bytes, Charsets.UTF_8))
                // An opened file is its own Recent entry, named after the file; the next autosave
                // creates it instead of overwriting the project that was open before.
                libraryId = null
                libraryName = displayName(context, uri) ?: home.untitledProject
                autosave?.schedule()
                toast(context, str.openedProject(n))
            } catch (e: ProjectFile.ProjectFormatException) {
                toast(context, "${str.cannotOpen}: ${e.message}")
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
                toast(context, if (ok) str.projectSaved else str.saveFailed)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val bytes = readLimited(context, uri, com.blendra.app.storage.GlbImporter.MAX_FILE_BYTES)
            val s = session
            if (bytes == null || s == null) { toast(context, str.fileUnreadable); return@launch }
            try {
                val r = withContext(kotlinx.coroutines.Dispatchers.Default) { com.blendra.app.storage.GlbImporter.parse(bytes) }
                if (scene.objects.size >= com.blendra.app.mcp.CommandLimits.MAX_OBJECTS) { toast(context, str.glbImportFailed); return@launch }
                s.importMesh(r)
                toast(context, (if (r.reduced) str.glbImportedReduced else str.glbImported) + " (${r.sourceVertices}v/${r.sourceTriangles}t → ${r.spec.vertexCount}v/${r.spec.triangleCount}t)")
            } catch (e: com.blendra.app.storage.GlbImporter.GlbException) {
                toast(context, "${str.glbImportFailed}: ${e.message}")
            }
        }
    }
    val glbLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("model/gltf-binary")) { uri ->
        val bytes = session?.exportGlb()
        if (uri != null && bytes != null) {
            scope.launch {
                val ok = writeTo(context, uri, bytes)
                toast(context, if (ok) str.glbExported else str.glbFailed)
            }
        }
    }

    LaunchedEffect(session) {
        val st = start
        if (session != null && st is StartAction.Open) openProject(st.uri)
    }
    androidx.activity.compose.BackHandler { autosave?.flush(); onHome() }

    LaunchedEffect(session, tool) { session?.tool = tool }
    LaunchedEffect(session, showGrid) { session?.setGridVisible(showGrid) }

    val selected = scene.selected

    Box(Modifier.fillMaxSize().background(BlenderColors.Header)) {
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
            onSettings = { showSettings = true },
            onHome = { autosave?.flush(); onHome() },
            onTutorial = { showTutorial = true },
            onContributors = { showContributors = true },
            onTour = { showTour = true },
            targets = targets,
            onImportGlb = { importLauncher.launch(arrayOf("model/gltf-binary", "application/octet-stream", "*/*")) },
            onExportGlb = {
                if (scene.objects.none { it.visible }) toast(context, str.nothingToExport)
                else glbLauncher.launch("Untitled.glb")
            },
            showGrid = showGrid,
            showPanel = showPanel,
            onAdd = { session?.addObject(it) },
            onDuplicate = { session?.duplicateSelected() },
            onDelete = { confirmDelete = true },
            editLabel = if (editState.active) editText.exitEditMode else editText.editMode,
            convertLabel = editText.convertToMesh,
            onEditMode = {
                val s = session
                if (s != null) {
                    if (editState.active) s.edit.exit() else s.edit.enter()?.let { toast(context, it) }
                }
            },
            onConvert = { session?.convertSelectedToMesh()?.let { toast(context, it) } },
            onSelectNone = { session?.select(null) },
            onResetView = { session?.resetView() },
            onFrameSelected = { session?.frameSelected() },
            onToggleGrid = { showGrid = !showGrid },
            onTogglePanel = { showPanel = !showPanel },
        )
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.fillMaxHeight().tourTarget(targets, "tools")) { ToolBar(tool = tool, onTool = { tool = it }) }
            Box(Modifier.weight(1f).fillMaxHeight().tourTarget(targets, "viewport")) {
                FilamentViewport(
                    binaries = binaries,
                    modifier = Modifier.fillMaxSize(),
                    onSessionChanged = { s ->
                        session = s
                        if (s != null) {
                            // Which Recent entry this session edits. Set once: if the viewport is
                            // recreated mid-session the entry created meanwhile must not fork.
                            if (!libraryInitialized) {
                                libraryInitialized = true
                                when (start) {
                                    is StartAction.FromLibrary -> {
                                        libraryId = start.id
                                        libraryName = start.name
                                    }
                                    // Continue keeps editing the entry the autosave belongs to;
                                    // without a recorded one (older installs) the first autosave
                                    // creates it, migrating the last session into Recent.
                                    StartAction.Continue -> {
                                        val ref = currentRef.read()
                                        libraryId = ref?.first
                                        libraryName = ref?.second ?: home.lastSession
                                    }
                                    is StartAction.FromTemplate -> libraryName = when (start.template) {
                                        Template.EMPTY -> home.templateEmpty
                                        Template.STUDIO -> home.templateStudio
                                        Template.PLAYGROUND -> home.templatePlayground
                                    }
                                    else -> libraryName = home.untitledProject
                                }
                            }
                            // Every autosave also stores the scene in its Recent entry (creating it
                            // on first save), so each project keeps its own entry in the library
                            // while the autosave file stays the "Last session" mirror.
                            val saver = Autosave(java.io.File(context.filesDir, "autosave.blendra.json")) {
                                val text = s.projectJson()
                                library.save(libraryId, libraryName.ifBlank { home.untitledProject }, text)?.let { entry ->
                                    libraryId = entry.id
                                    libraryName = entry.name
                                    currentRef.write(entry.id, entry.name)
                                }
                                text
                            }
                            autosave = saver
                            // Bring back the last scene before listening, so the restore is not saved over itself.
                            var loaded = false
                            when (start) {
                                StartAction.Continue -> saver.read()?.let { text ->
                                    loaded = runCatching { s.loadProject(text) }.isSuccess
                                }
                                is StartAction.FromTemplate ->
                                    loaded = runCatching { s.loadProject(Templates.json(start.template)) }.isSuccess
                                is StartAction.FromLibrary -> library.read(start.id)?.let { text ->
                                    loaded = runCatching { s.loadProject(text) }.isSuccess
                                }
                                else -> {}
                            }
                            s.setOnSceneChanged { snap -> scene = snap; saver.schedule() }
                            // A new project gets its Recent entry right away, and a restored one is
                            // bumped to the top and mirrored into the autosave. When restoring
                            // failed the autosave/entry is left untouched until the user edits,
                            // and an opened file schedules its own save once it has loaded.
                            if (start == StartAction.New || loaded) saver.schedule()
                        } else {
                            autosave?.cancel()
                            autosave = null
                        }
                        s?.setOnViewChanged { view = it }
                        s?.setOnEditChanged({ editState = it }, { msg -> toast(context, msg) })
                        s?.setOnRemoteActivity { blenEvents.trySend(it) }
                    },
                )
                if (showBlen && (claudeStatus == RelayClient.Status.Connected || editState.active)) {
                    val tips = blenTextFor(str).tips
                    var tipIndex by remember { mutableStateOf(0) }
                    androidx.compose.runtime.LaunchedEffect(editState.active) {
                        while (editState.active) {
                            kotlinx.coroutines.delay(9_000)
                            tipIndex = (tipIndex + 1) % tips.size
                        }
                    }
                    BlenOverlay(blenEvents, Modifier.fillMaxSize(), hint = if (editState.active) tips[tipIndex] else null)
                }
                ViewportInfo(selectedName = selected?.name, modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
                GizmoOverlay(view?.gizmo)
                EditOverlayCanvas(view?.edit)
                if (editState.active) {
                    val ed = session?.edit
                    EditBar(
                        state = editState, t = editText,
                        onMode = { ed?.setMode(it) }, onGrab = { ed?.toggleGrab() },
                        onExtrude = { ed?.extrude() }, onInset = { ed?.inset() },
                        onDelete = { ed?.delete() }, onMerge = { ed?.merge() },
                        onAll = { ed?.selectAll() }, onNone = { ed?.selectNone() }, onExit = { ed?.exit() },
                        onSubdivide = { ed?.subdivide() }, onFlip = { ed?.flip() },
                        onScaleUp = { ed?.scale(1.2f) }, onScaleDown = { ed?.scale(1f / 1.2f) }, onInvert = { ed?.invert() },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
                    )
                }
                view?.let { info ->
                    NavigationGizmo(
                        basis = info.basis,
                        onSnap = { yaw, pitch -> session?.snapView(yaw, pitch) },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).tourTarget(targets, "gizmo"),
                    )
                }
            }
            if (showPanel) {
                Box(Modifier.fillMaxHeight().tourTarget(targets, "side")) {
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
    }
    if (showTour) BlenTour(targets) { showTour = false; settings.tourSeen = true }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(str.deleteTitle(selected?.name ?: str.objectMenu), fontSize = 16.sp) },
            text = { Text(str.deleteBody, fontSize = 13.sp) },
            confirmButton = { TextButton(onClick = { session?.deleteSelected(); confirmDelete = false }) { Text(str.delete) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(str.cancel) } },
        )
    }

    if (showSettings) {
        SettingsDialog(
            language = language,
            showBlen = showBlen,
            themeId = themeId,
            onLanguage = onLanguage,
            onShowBlen = { showBlen = it; settings.showBlen = it },
            onTheme = onTheme,
            onDismiss = { showSettings = false },
        )
    }

    if (showTutorial) TutorialDialog { showTutorial = false }
    if (showContributors) ContributorsDialog { showContributors = false }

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
            signedInEmail = signedInEmail,
            signingIn = signingIn,
            signInError = signInError,
            onSignIn = {
                signingIn = true; signInError = null
                scope.launch {
                    try {
                        val idToken = GoogleSignIn.idToken(context)
                        val serverUrl = relaySettings.url.takeIf { AuthClient.httpBase(it) != null } ?: AuthClient.DEFAULT_RELAY_URL
                        val account = withContext(Dispatchers.IO) { AuthClient.exchange(serverUrl, idToken) }
                        relaySettings.url = account.deviceUrl; relaySettings.token = account.deviceToken
                        relaySettings.email = account.email.ifBlank { account.name }; relaySettings.enabled = true
                        signedInEmail = relaySettings.email
                        relay.start(account.deviceUrl, account.deviceToken)
                    } catch (e: AuthException) {
                        signInError = e.message
                    } finally {
                        signingIn = false
                    }
                }
            },
            onSignOut = {
                relay.stop(); relaySettings.enabled = false
                relaySettings.token = ""; relaySettings.email = ""; signedInEmail = ""
            },
        )
    }

    asks.firstOrNull()?.let { ask ->
        ClaudeConfirmDialog(str.mcpDeletePrompt(ask.prompt)) { accepted ->
            asks.remove(ask)
            ask.answer(accepted)
        }
    }

    pendingOpen?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingOpen = null },
            title = { Text(str.openProjectTitle, fontSize = 16.sp) },
            text = { Text(str.openProjectBody, fontSize = 13.sp) },
            confirmButton = { TextButton(onClick = { pendingOpen = null; openProject(uri) }) { Text(str.open) } },
            dismissButton = { TextButton(onClick = { pendingOpen = null }) { Text(str.cancel) } },
        )
    }

    val target = editing
    if (target != null && selected != null) {
        NumberDialog(
            title = "${fieldTitle(target.mode, str)} ${"XYZ"[target.axis]}",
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

/** The picked file's name without its project extension, for naming its Recent entry. */
private suspend fun displayName(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            cursor.getString(0)
                ?.removeSuffix(".blendra.json")?.removeSuffix(".json")
                ?.trim()?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()
}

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

internal fun fieldTitle(mode: TransformMode, s: Strings) = when (mode) {
    TransformMode.MOVE -> s.location
    TransformMode.ROTATE -> s.rotation
    TransformMode.SCALE -> s.scale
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
        confirmButton = { TextButton(onClick = { parsed?.let(onConfirm) }, enabled = parsed != null) { Text(LocalStrings.current.ok) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(LocalStrings.current.cancel) } },
    )
}
