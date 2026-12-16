package com.blendra.editor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.blendra.editor.viewport.FilamentViewport

/**
 * Main editor screen. Today it only hosts the viewport and a title label;
 * toolbars, outliner and property panels are added in later tasks.
 */
@Composable
fun EditorScreen() {
    Box(modifier = Modifier.fillMaxSize()) {
        FilamentViewport(modifier = Modifier.fillMaxSize())
        Text(
            text = "BLENDRA",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(12.dp),
        )
    }
}
