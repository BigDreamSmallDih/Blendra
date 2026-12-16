package com.blendra.app.edit

/**
 * Undo/redo stacks.
 *
 * - Recording a new command clears the redo stack.
 * - Commands recorded within [mergeWindowMs] of the previous one are merged when
 *   [EditCommand.mergeWith] allows it, so tapping a stepper several times or typing
 *   a name is one undo step.
 * - At most [limit] steps are kept (oldest dropped first).
 *
 * Pure Kotlin; [clock] returns milliseconds and is injectable for tests.
 */
class EditHistory(
    private val limit: Int = 200,
    private val mergeWindowMs: Long = 800L,
    private val clock: () -> Long,
) {
    private val undoStack = ArrayList<EditCommand>()
    private val redoStack = ArrayList<EditCommand>()
    private var lastRecordTime = Long.MIN_VALUE

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun record(command: EditCommand) {
        redoStack.clear()
        val now = clock()
        val top = undoStack.lastOrNull()
        val merged = if (top != null && lastRecordTime != Long.MIN_VALUE && now - lastRecordTime <= mergeWindowMs) {
            top.mergeWith(command)
        } else {
            null
        }
        if (merged != null) {
            undoStack[undoStack.lastIndex] = merged
        } else {
            undoStack += command
            if (undoStack.size > limit) undoStack.removeAt(0)
        }
        lastRecordTime = now
    }

    /** Undoes the latest step. Returns false when there is nothing to undo. */
    fun undo(ops: EditOps): Boolean {
        val command = undoStack.removeLastOrNull() ?: return false
        command.undo(ops)
        redoStack += command
        lastRecordTime = Long.MIN_VALUE // never merge a new edit into an older step
        return true
    }

    /** Redoes the latest undone step. Returns false when there is nothing to redo. */
    fun redo(ops: EditOps): Boolean {
        val command = redoStack.removeLastOrNull() ?: return false
        command.redo(ops)
        undoStack += command
        lastRecordTime = Long.MIN_VALUE
        return true
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        lastRecordTime = Long.MIN_VALUE
    }
}
