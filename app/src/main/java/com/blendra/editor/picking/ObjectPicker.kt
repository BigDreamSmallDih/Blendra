package com.blendra.editor.picking

import android.os.Handler
import android.os.Looper
import com.blendra.editor.scene.SceneManager
import com.google.android.filament.View

/**
 * Selects objects with Filament's GPU picking (`View.pick`).
 *
 * Picking is asynchronous: the query is answered after a following frame has
 * been rendered, and the callback is delivered on the main thread. If the hit
 * entity belongs to a scene object it becomes selected; anything else (empty
 * space, grid lines) clears the selection.
 */
class ObjectPicker(
    private val view: View,
    private val sceneManager: SceneManager,
    private val handler: Handler = Handler(Looper.getMainLooper()),
) {
    private var destroyed = false

    /** [xPx], [yPx] are view coordinates with the origin at the top-left. */
    fun pickAt(xPx: Int, yPx: Int) {
        if (destroyed) return
        val height = view.viewport.height
        if (xPx < 0 || yPx < 0 || yPx >= height) return
        // Filament's picking origin is the bottom-left corner.
        view.pick(xPx, height - 1 - yPx, handler) { result ->
            if (!destroyed) sceneManager.select(sceneManager.findByEntity(result.renderable)?.id)
        }
    }

    fun destroy() {
        destroyed = true
    }
}
