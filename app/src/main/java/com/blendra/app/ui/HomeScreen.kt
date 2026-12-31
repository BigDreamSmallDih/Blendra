package com.blendra.app.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendra.app.storage.CurrentProjectRef
import com.blendra.app.storage.ProjectFile
import com.blendra.app.storage.ProjectLibrary
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the editor should do when it opens. */
sealed interface StartAction {
    data object New : StartAction
    data object Continue : StartAction
    class Open(val uri: Uri) : StartAction
    class FromTemplate(val template: Template) : StartAction

    /** Reopen a project from the local library (Home > Recent). */
    class FromLibrary(val id: String, val name: String) : StartAction
}

private class LastSession(val modified: Long, val objects: Int)

private fun lastSession(context: Context): LastSession? {
    val f = File(context.filesDir, "autosave.blendra.json")
    if (!f.isFile || f.length() > ProjectFile.MAX_BYTES) return null
    val n = runCatching { ProjectFile.decode(f.readText()).size }.getOrNull() ?: return null
    return LastSession(f.lastModified(), n)
}

/** Everything the Recent tab shows, loaded off the main thread. */
private class HomeData(
    val entries: List<ProjectLibrary.Entry>,
    val last: LastSession?,
    val currentId: String?,
)

private fun formatDate(millis: Long): String =
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
        .format(java.util.Date(millis))

@Composable
private fun HomeButton(text: String, primary: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(if (primary) BlenderColors.Accent else BlenderColors.Panel)
            .border(1.dp, if (primary) BlenderColors.Accent else BlenderColors.Border, shape)
            .semantics { role = Role.Button; contentDescription = text }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            color = if (primary) onAccentColor() else BlenderColors.Text,
            fontSize = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@Composable
private fun onAccentColor(): Color = BlenderColors.OnAccent

@Composable
private fun Card(title: String, subtitle: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(BlenderColors.Header)
            .border(1.dp, BlenderColors.Border, shape)
            .semantics { role = Role.Button; contentDescription = "$title. $subtitle" }
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Text(title, color = BlenderColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, color = BlenderColors.TextDim, fontSize = 12.sp)
    }
}

/** A Recent project: tap to open it in the editor, the small × removes just this entry. */
@Composable
private fun ProjectCard(
    entry: ProjectLibrary.Entry,
    subtitle: String,
    deleteLabel: String,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(BlenderColors.Header)
            .border(1.dp, BlenderColors.Border, shape)
            .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .weight(1f)
                .semantics { role = Role.Button; contentDescription = "${entry.name}. $subtitle" }
                .clickable(onClick = onOpen)
                .padding(vertical = 6.dp),
        ) {
            Text(
                entry.name, color = BlenderColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = BlenderColors.TextDim, fontSize = 12.sp)
        }
        val deleteShape = RoundedCornerShape(8.dp)
        Box(
            Modifier
                .size(36.dp)
                .clip(deleteShape)
                .background(BlenderColors.Panel)
                .border(1.dp, BlenderColors.Border, deleteShape)
                .semantics { role = Role.Button; contentDescription = "$deleteLabel: ${entry.name}" }
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Text("×", color = BlenderColors.TextDim, fontSize = 18.sp)
        }
    }
}

/** The start menu: continue, start something new, open a file, learn, and meet the contributors. */
@Composable
fun HomeScreen(onStart: (StartAction) -> Unit, onSettings: () -> Unit) {
    val s = LocalStrings.current
    val h = homeTextFor(s)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val library = remember { ProjectLibrary(File(context.filesDir, "projects")) }
    val currentRef = remember { CurrentProjectRef(File(context.filesDir, "current-project.txt")) }
    var data by remember { mutableStateOf<HomeData?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var showTutorial by remember { mutableStateOf(false) }
    var showContributors by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ProjectLibrary.Entry?>(null) }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onStart(StartAction.Open(uri))
    }

    suspend fun reload() {
        data = withContext(Dispatchers.IO) {
            HomeData(library.list(), lastSession(context), currentRef.read()?.first)
        }
    }
    LaunchedEffect(Unit) { reload() }

    Row(Modifier.fillMaxSize().background(BlenderColors.Panel).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(
            Modifier.weight(0.4f).fillMaxHeight().background(BlenderColors.Header).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Blendra", color = BlenderColors.Text, fontSize = 38.sp, fontWeight = FontWeight.Bold)
            Text(h.tagline, color = BlenderColors.TextDim, fontSize = 13.sp)
            Text(h.engineLabel, color = BlenderColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(16.dp))
            HomeButton(h.newProject, primary = true) { onStart(StartAction.New) }
            HomeButton(h.openFile, primary = false) { openLauncher.launch(arrayOf("*/*")) }
            HomeButton(h.tutorial, primary = false) { showTutorial = true }
            HomeButton(h.contributors, primary = false) { showContributors = true }
            HomeButton(h.settings, primary = false, onClick = onSettings)
        }
        Column(Modifier.weight(0.6f).fillMaxHeight().padding(24.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                listOf(h.recent, h.templates).forEachIndexed { i, label ->
                    // IntrinsicSize.Max sizes the tab column to its label, so the underline below is
                    // exactly label-wide. Without it the underline's fillMaxWidth() makes the first
                    // tab swallow the row and squeezes the next tab to one character per line.
                    Column(
                        Modifier
                            .width(IntrinsicSize.Max)
                            .semantics { role = Role.Tab; selected = tab == i; contentDescription = label }
                            .clickable { tab = i }
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            label, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
                            color = if (tab == i) BlenderColors.Text else BlenderColors.TextDim,
                        )
                        Box(
                            Modifier.padding(top = 4.dp).height(2.dp).fillMaxWidth()
                                .background(if (tab == i) BlenderColors.Accent else Color.Transparent),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            // weight(1f): the tab content takes the remaining height and scrolls inside it,
            // instead of pushing cards past the bottom edge in landscape.
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (tab == 0) {
                    val d = data
                    if (d != null) {
                        // "Last session" is the top Recent entry once it has been saved into the
                        // library; only show the separate card while it is not (older installs, or
                        // its entry was pruned), so the same project never appears twice.
                        val last = d.last
                        val showLast = last != null && d.entries.none { it.id == d.currentId }
                        if (showLast && last != null) {
                            Card(
                                h.lastSession,
                                "${h.objectCount(last.objects)} · ${formatDate(last.modified)}",
                            ) { onStart(StartAction.Continue) }
                        }
                        d.entries.forEach { entry ->
                            ProjectCard(
                                entry = entry,
                                subtitle = "${h.objectCount(entry.objects)} · ${formatDate(entry.modified)}",
                                deleteLabel = h.deleteProject,
                                onOpen = { onStart(StartAction.FromLibrary(entry.id, entry.name)) },
                                onDelete = { pendingDelete = entry },
                            )
                        }
                        if (!showLast && d.entries.isEmpty()) {
                            Text(h.noRecent, color = BlenderColors.TextDim, fontSize = 13.sp)
                        }
                    }
                } else {
                    Card(h.templateEmpty, h.templateEmptyDesc) { onStart(StartAction.FromTemplate(Template.EMPTY)) }
                    Card(h.templateStudio, h.templateStudioDesc) { onStart(StartAction.FromTemplate(Template.STUDIO)) }
                    Card(h.templatePlayground, h.templatePlaygroundDesc) { onStart(StartAction.FromTemplate(Template.PLAYGROUND)) }
                }
            }
        }
    }
    if (showTutorial) TutorialDialog { showTutorial = false }
    if (showContributors) ContributorsDialog { showContributors = false }
    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(h.deleteProjectTitle(entry.name), fontSize = 16.sp) },
            text = { Text(h.deleteProjectBody, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            library.delete(entry.id)
                            // Deleting the project the autosave belongs to also clears the
                            // autosave, so Continue cannot resurrect a deleted project.
                            if (currentRef.read()?.first == entry.id) {
                                File(context.filesDir, "autosave.blendra.json").delete()
                                currentRef.clear()
                            }
                        }
                        reload()
                    }
                }) { Text(h.deleteProject) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(s.cancel) } },
        )
    }
}
