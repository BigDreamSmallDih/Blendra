package com.blendra.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
    showModo: Boolean,
    themeId: String,
    onLanguage: (Language) -> Unit,
    onShowModo: (Boolean) -> Unit,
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
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.showModo, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = showModo, onCheckedChange = onShowModo)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s.close) } },
    )
}
