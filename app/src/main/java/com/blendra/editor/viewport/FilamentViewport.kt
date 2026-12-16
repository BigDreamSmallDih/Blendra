package com.blendra.editor.viewport

import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.blendra.editor.render.RenderEngine

/**
 * Compose wrapper around a Filament-backed [SurfaceView].
 *
 * The [RenderEngine] lives as long as this composable is in the composition
 * and is destroyed on disposal.
 */
@Composable
fun FilamentViewport(modifier: Modifier = Modifier) {
    val renderEngine = remember { RenderEngine() }
    DisposableEffect(renderEngine) {
        onDispose { renderEngine.destroy() }
    }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceView(context).also { renderEngine.attachTo(it) }
        },
    )
}
