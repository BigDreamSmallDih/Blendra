package com.blendra.editor.viewport

import android.view.SurfaceView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import android.util.Log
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

private const val TAG = "BlendraViewport"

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
    onSessionChanged: (ViewportSession?) -> Unit = {},
    onSelectedObjectChanged: (SceneObject?) -> Unit = {},
) {
    val sessionResult = remember {
        runCatching { ViewportSession() }.onFailure { Log.e(TAG, "Viewport failed to start", it) }
    }
    val session = sessionResult.getOrNull()
    if (session == null) {
        val error = sessionResult.exceptionOrNull()
        Box(modifier = modifier.fillMaxSize()) {
            Text(
                text = "3D viewport failed to start:\n${error?.javaClass?.simpleName}: ${error?.message}",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(24.dp),
            )
        }
        return
    }
    val currentOnSelectionChanged by rememberUpdatedState(onSelectedObjectChanged)
    val currentOnSessionChanged by rememberUpdatedState(onSessionChanged)
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(session) {
        session.setOnSelectedObjectChanged { currentOnSelectionChanged(it) }
        currentOnSessionChanged(session)
        onDispose {
            currentOnSessionChanged(null)
            session.destroy()
        }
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
