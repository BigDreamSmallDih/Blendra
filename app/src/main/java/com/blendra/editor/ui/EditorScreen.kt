package com.blendra.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.blendra.editor.scene.SceneObject
import com.blendra.editor.viewport.FilamentViewport

/** Main editor screen: the 3D viewport with a title, the current selection and a controls hint. */
@Composable
fun EditorScreen() {
    var selected by remember { mutableStateOf<SceneObject?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        FilamentViewport(
            modifier = Modifier.fillMaxSize(),
            onSelectionChanged = { selected = it },
        )
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(12.dp),
        ) {
            Text(
                text = "BLENDRA",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = selected?.let { "Selected: ${it.name} (id ${it.id})" } ?: "Nothing selected",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = "Drag: orbit   Pinch: zoom   Tap: select",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(12.dp),
        )
    }
}
