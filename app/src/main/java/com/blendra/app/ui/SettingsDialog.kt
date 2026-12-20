package com.blendra.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsDialog(
    language: Language,
    showBlen: Boolean,
    themeId: String,
    onLanguage: (Language) -> Unit,
    onShowBlen: (Boolean) -> Unit,
    onTheme: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.settings.removeSuffix("…"), fontSize = 16.sp) },
        text = {
            Column {
                Text(s.language, fontSize = 12.sp)
                Language.values().forEach { lang ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onLanguage(lang) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = lang == language, onClick = { onLanguage(lang) })
                        Text(lang.label, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(homeTextFor(s).theme, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Themes.all.forEach { p -> PalettePreview(p, selected = p.id == themeId, onClick = { onTheme(p.id) }) }
                }
                Spacer(Modifier.height(8.dp))
                FontRow()
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.showBlen, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = showBlen, onCheckedChange = onShowBlen)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s.close) } },
    )
}

/** Choose your own font files (for example Google Sans) instead of the built-in Plus Jakarta Sans. */
@androidx.compose.runtime.Composable
private fun FontRow() {
    val s = LocalStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var bad by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val store = FontStore(context)
            if (store.import(uris) > 0) { FontState.set(store.load()); bad = false } else bad = true
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (FontState.custom != null) "${s.fontLabel}: ${s.fontCustom}" else "${s.fontLabel}: Plus Jakarta Sans",
            fontSize = 14.sp, modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.TextButton(onClick = { picker.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream")) }) {
            Text(s.fontImport, fontSize = 12.sp)
        }
    }
    if (FontState.custom != null) {
        androidx.compose.material3.TextButton(onClick = { FontStore(context).clear(); FontState.set(null) }) { Text(s.fontReset, fontSize = 12.sp) }
    }
    if (bad) Text(s.fontBad, fontSize = 11.sp, color = androidx.compose.material3.MaterialTheme.colorScheme.error)
}
