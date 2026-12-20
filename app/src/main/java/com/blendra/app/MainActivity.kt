package com.blendra.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import com.blendra.app.ui.BlendraApp
import com.blendra.app.ui.BlendraTheme

/** Single-activity entry point (landscape only). All UI is Jetpack Compose. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.blendra.app.ui.ThemeState.set(com.blendra.app.ui.Themes.byId(com.blendra.app.ui.AppSettings(this).themeId))
        com.blendra.app.ui.FontState.set(com.blendra.app.ui.FontStore(this).load())
        setContent {
            BlendraTheme {
                BlendraApp()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /** Immersive mode: bars reappear for a moment when the user swipes from the edge. */
    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
