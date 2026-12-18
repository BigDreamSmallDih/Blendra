package com.blendra.app.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.blendra.app.material.MaterialBinaries
import com.blendra.app.material.MaterialCompiler

private sealed interface StartupState {
    data class Loading(val percent: Int) : StartupState
    data class Ready(val binaries: MaterialBinaries) : StartupState
    data class Failed(val message: String) : StartupState
}

/**
 * Startup flow: prepare materials on a background thread (cached after the
 * first launch) while showing real progress, then open the editor.
 */
@Composable
fun BlendraApp() {
    val context = LocalContext.current.applicationContext
    var state by remember { mutableStateOf<StartupState>(StartupState.Loading(0)) }
    val settings = remember { AppSettings(context) }
    var language by remember { mutableStateOf(settings.language) }

    LaunchedEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        Thread({
            try {
                val binaries = MaterialCompiler.load(context) { p ->
                    // The compiler reports 0..66; the rest is engine/scene setup.
                    main.post { state = StartupState.Loading(p * 90 / 66) }
                }
                main.post { state = StartupState.Loading(95) }
                main.post { state = StartupState.Ready(binaries) }
            } catch (t: Throwable) {
                main.post { state = StartupState.Failed("${t.javaClass.simpleName}: ${t.message}") }
            }
        }, "blendra-materials").start()
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalStrings provides stringsFor(language)) {
        when (val s = state) {
            is StartupState.Loading -> LoadingScreen(s.percent)
            is StartupState.Failed -> StartupError(s.message)
            is StartupState.Ready -> EditorScreen(s.binaries, settings, language) { language = it; settings.language = it }
        }
    }
}
