package com.blendra.editor.render

import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.VertexBuffer
import com.google.android.filament.Scene as FilamentScene

/**
 * One single-colour line-list renderable (grid, axes, selection outline).
 * Owns its vertex/index buffers, material instance and entity.
 *
 * [positions] is xyz per vertex; [indices] lists vertex pairs, one pair per segment.
 */
class LineMesh(
    private val engine: Engine,
    private val scene: FilamentScene,
    unlit: Material,
    positions: FloatArray,
    indices: ShortArray,
    color: FloatArray,
    visible: Boolean = true,
) {
    private val vertexBuffer: VertexBuffer
    private val indexBuffer: IndexBuffer
    private val materialInstance: MaterialInstance = unlit.createInstance()
    val entity: Int = EntityManager.get().create()

    private var destroyed = false
    private var inScene = false

    var isVisible: Boolean = visible
        set(value) {
            if (destroyed || field == value) return
            field = value
            syncScene()
        }

    init {
        val vertexCount = positions.size / 3
        vertexBuffer = VertexBuffer.Builder()
            .bufferCount(1)
            .vertexCount(vertexCount)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .build(engine)
        vertexBuffer.setBufferAt(engine, 0, BufferUtil.floats(positions))

        indexBuffer = IndexBuffer.Builder()
            .indexCount(indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        indexBuffer.setBuffer(engine, BufferUtil.shorts(indices))

        materialInstance.setParameter("color", color[0], color[1], color[2], color[3])

        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        for (i in 0 until vertexCount) {
            val x = positions[i * 3]; val y = positions[i * 3 + 1]; val z = positions[i * 3 + 2]
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
        }
        val pad = 0.001f
        RenderableManager.Builder(1)
            .boundingBox(
                Box(
                    (minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2,
                    (maxX - minX) / 2 + pad, (maxY - minY) / 2 + pad, (maxZ - minZ) / 2 + pad,
                ),
            )
            .geometry(0, RenderableManager.PrimitiveType.LINES, vertexBuffer, indexBuffer)
            .material(0, materialInstance)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, entity)

        engine.transformManager.create(entity)
        syncScene()
    }

    /** [matrix] is a column-major 4x4 local-to-world transform. */
    fun setTransform(matrix: FloatArray) {
        if (destroyed) return
        val tm = engine.transformManager
        tm.setTransform(tm.getInstance(entity), matrix)
    }

    private fun syncScene() {
        if (isVisible && !inScene) {
            scene.addEntity(entity); inScene = true
        } else if (!isVisible && inScene) {
            scene.removeEntity(entity); inScene = false
        }
    }

    fun destroy() {
        if (destroyed) return
        if (inScene) scene.removeEntity(entity)
        inScene = false
        destroyed = true
        engine.destroyEntity(entity)
        EntityManager.get().destroy(entity)
        engine.destroyMaterialInstance(materialInstance)
        engine.destroyVertexBuffer(vertexBuffer)
        engine.destroyIndexBuffer(indexBuffer)
    }
}
