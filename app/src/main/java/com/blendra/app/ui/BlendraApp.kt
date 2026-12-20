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

private sealed interface Screen {
    data object Theme : Screen
    data object Home : Screen
    class Editor(val action: StartAction) : Screen
}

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
    var themeId by remember { mutableStateOf(settings.themeId) }
    var homeSettings by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf<Screen>(if (settings.themeChosen) Screen.Home else Screen.Theme) }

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
            is StartupState.Ready -> when (val sc = screen) {
                Screen.Theme -> ThemePicker(
                    currentId = themeId,
                    onPick = { ThemeState.set(it); themeId = it.id; settings.themeId = it.id },
                    onContinue = { settings.themeChosen = true; screen = Screen.Home },
                )
                Screen.Home -> {
                    HomeScreen(onStart = { screen = Screen.Editor(it) }, onSettings = { homeSettings = true })
                    if (homeSettings) {
                        SettingsDialog(
                            language = language, showBlen = settings.showBlen, themeId = themeId,
                            onLanguage = { language = it; settings.language = it },
                            onShowBlen = { settings.showBlen = it },
                            onTheme = { ThemeState.set(Themes.byId(it)); themeId = it; settings.themeId = it },
                            onDismiss = { homeSettings = false },
                        )
                    }
                }
                is Screen.Editor -> EditorScreen(
                    binaries = s.binaries, settings = settings, language = language,
                    onLanguage = { language = it; settings.language = it },
                    themeId = themeId,
                    onTheme = { ThemeState.set(Themes.byId(it)); themeId = it; settings.themeId = it },
                    start = sc.action,
                    onHome = { screen = Screen.Home },
                )
            }
        }
    }
}
