package com.blendra.app.viewport

import com.blendra.app.scene.ObjectKind

enum class RemoteVerb { CREATE, MOVE, PAINT, DELETE, EDIT, OTHER }

/**
 * Something an AI client just did through MCP, for the mascot to react to.
 * [screenX]/[screenY] are viewport pixels of the object involved, or null when there is none on screen.
 */
data class RemoteActivity(
    val verb: RemoteVerb,
    val name: String?,
    val kind: ObjectKind?,
    val screenX: Float?,
    val screenY: Float?,
)
