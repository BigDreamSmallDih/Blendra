package com.blendra.app.edit

import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.transform.Transform

/** A reversible user action. Commands hold plain data and refer to objects by id. */
sealed interface EditCommand {
    fun undo(ops: EditOps)
    fun redo(ops: EditOps)

    /** Combines [next] into this command when they are one logical edit (e.g. repeated steps), else null. */
    fun mergeWith(next: EditCommand): EditCommand? = null
}

class AddObject(private val spec: ObjectSpec) : EditCommand {
    override fun undo(ops: EditOps) = ops.remove(spec.id)
    override fun redo(ops: EditOps) {
        ops.create(spec)
        ops.select(spec.id)
    }
}

class DeleteObject(private val spec: ObjectSpec) : EditCommand {
    override fun undo(ops: EditOps) {
        ops.create(spec)
        ops.select(spec.id)
    }
    override fun redo(ops: EditOps) = ops.remove(spec.id)
}

class TransformChange(val id: Int, val before: Transform, val after: Transform) : EditCommand {
    override fun undo(ops: EditOps) {
        ops.setTransform(id, before)
        ops.select(id)
    }
    override fun redo(ops: EditOps) {
        ops.setTransform(id, after)
        ops.select(id)
    }
    override fun mergeWith(next: EditCommand): EditCommand? =
        if (next is TransformChange && next.id == id) TransformChange(id, before, next.after) else null
}

class RenameChange(val id: Int, val before: String, val after: String) : EditCommand {
    override fun undo(ops: EditOps) {
        ops.rename(id, before)
        ops.select(id)
    }
    override fun redo(ops: EditOps) {
        ops.rename(id, after)
        ops.select(id)
    }
    override fun mergeWith(next: EditCommand): EditCommand? =
        if (next is RenameChange && next.id == id) RenameChange(id, before, next.after) else null
}

class VisibilityChange(val id: Int, val before: Boolean, val after: Boolean) : EditCommand {
    override fun undo(ops: EditOps) = ops.setVisible(id, before)
    override fun redo(ops: EditOps) = ops.setVisible(id, after)
}

class MaterialChange(val id: Int, val before: ObjectMaterial, val after: ObjectMaterial) : EditCommand {
    override fun undo(ops: EditOps) {
        ops.setMaterial(id, before)
        ops.select(id)
    }
    override fun redo(ops: EditOps) {
        ops.setMaterial(id, after)
        ops.select(id)
    }
    override fun mergeWith(next: EditCommand): EditCommand? =
        if (next is MaterialChange && next.id == id) MaterialChange(id, before, next.after) else null
}

/** Replaced the geometry of a mesh object (DraMesh `update_mesh`). */
class MeshChange(
    val id: Int,
    val beforeMesh: CustomMesh, val beforeTransform: Transform,
    val afterMesh: CustomMesh, val afterTransform: Transform,
) : EditCommand {
    override fun undo(ops: EditOps) {
        ops.replaceMesh(id, beforeMesh, beforeTransform)
        ops.select(id)
    }
    override fun redo(ops: EditOps) {
        ops.replaceMesh(id, afterMesh, afterTransform)
        ops.select(id)
    }
}

/** Several changes made as one logical edit (e.g. an MCP batch transform): one undo step for all of them. */
class BatchChange(private val changes: List<EditCommand>) : EditCommand {
    override fun undo(ops: EditOps) = changes.asReversed().forEach { it.undo(ops) }
    override fun redo(ops: EditOps) = changes.forEach { it.redo(ops) }
}
