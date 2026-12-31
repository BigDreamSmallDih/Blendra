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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendra.app.storage.ProjectFile
import java.io.File

/** What the editor should do when it opens. */
sealed interface StartAction {
    data object New : StartAction
    data object Continue : StartAction
    class Open(val uri: Uri) : StartAction
    class FromTemplate(val template: Template) : StartAction
}

private class LastSession(val modified: Long, val objects: Int)

private fun lastSession(context: Context): LastSession? {
    val f = File(context.filesDir, "autosave.blendra.json")
    if (!f.isFile || f.length() > ProjectFile.MAX_BYTES) return null
    val n = runCatching { ProjectFile.decode(f.readText()).size }.getOrNull() ?: return null
    return LastSession(f.lastModified(), n)
}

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

/** The start menu: continue, start something new, open a file, learn, and meet the contributors. */
@Composable
fun HomeScreen(onStart: (StartAction) -> Unit, onSettings: () -> Unit) {
    val s = LocalStrings.current
    val h = homeTextFor(s)
    val context = LocalContext.current
    val last = remember { lastSession(context) }
    var tab by remember { mutableIntStateOf(0) }
    var showTutorial by remember { mutableStateOf(false) }
    var showContributors by remember { mutableStateOf(false) }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onStart(StartAction.Open(uri))
    }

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
                    Column(Modifier.semantics { role = Role.Tab; selected = tab == i; contentDescription = label }.clickable { tab = i }.padding(vertical = 8.dp)) {
                        Text(
                            label, fontSize = 16.sp, fontWeight = FontWeight.Medium,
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
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (tab == 0) {
                    if (last != null) {
                        val date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                            .format(java.util.Date(last.modified))
                        Card(h.lastSession, "${h.objectCount(last.objects)} · $date") { onStart(StartAction.Continue) }
                    } else {
                        Text(h.noRecent, color = BlenderColors.TextDim, fontSize = 13.sp)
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
}
