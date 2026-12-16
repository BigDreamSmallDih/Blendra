package com.blendra.editor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.blendra.editor.ui.BlendraTheme
import com.blendra.editor.ui.EditorScreen

/** Single-activity entry point. All UI is Jetpack Compose. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BlendraTheme {
                EditorScreen()
            }
        }
    }
}
