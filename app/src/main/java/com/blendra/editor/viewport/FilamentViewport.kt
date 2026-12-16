package com.blendra.editor.viewport

import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.blendra.editor.scene.SceneObject

/**
 * Compose host for the Filament viewport.
 *
 * The [ViewportSession] lives as long as this composable is in the
 * composition and is destroyed on disposal. Rendering follows the
 * lifecycle owner: it runs between ON_RESUME and ON_PAUSE only.
 */
@Composable
fun FilamentViewport(
    modifier: Modifier = Modifier,
    onSelectionChanged: (SceneObject?) -> Unit = {},
) {
    val session = remember { ViewportSession() }
    val currentOnSelectionChanged by rememberUpdatedState(onSelectionChanged)
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(session) {
        session.setOnSelectionChanged { currentOnSelectionChanged(it) }
        onDispose { session.destroy() }
    }

    DisposableEffect(session, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> session.resume()
                Lifecycle.Event.ON_PAUSE -> session.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AndroidView(
        modifier = modifier,
        factory = { context -> SurfaceView(context).also { session.attachTo(it) } },
        onRelease = { session.detachFrom(it) },
    )
}
