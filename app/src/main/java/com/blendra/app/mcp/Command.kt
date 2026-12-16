package com.blendra.app.mcp

import com.blendra.app.scene.ObjectKind
import com.blendra.app.transform.Vec3

/**
 * The only operations a remote client (Claude through MCP) can ask the app to perform.
 * There is deliberately no command that touches files, runs code or reaches outside the scene.
 */
sealed interface Command {
    data class CreateObject(
        val kind: ObjectKind,
        val name: String?,
        val position: Vec3?,
        val rotationDegrees: Vec3?,
        val scale: Vec3?,
    ) : Command

    /** Destructive: the user must confirm on the device. */
    data class DeleteObject(val id: Int) : Command

    /** Only the fields that are not null change. */
    data class TransformObject(
        val id: Int,
        val position: Vec3?,
        val rotationDegrees: Vec3?,
        val scale: Vec3?,
    ) : Command

    data object InspectScene : Command

    data object ExportScene : Command
}

/** Limits applied to every remote command. */
object CommandLimits {
    const val MAX_NAME_LENGTH = 100
    const val MAX_OBJECTS = 500
    const val MAX_ROTATION_DEGREES = 36_000f
    /** Largest GLB (bytes) that is returned to a remote client. */
    const val MAX_EXPORT_BYTES = 2 * 1024 * 1024
    const val MAX_REQUEST_CHARS = 16 * 1024
}
