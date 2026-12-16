package com.blendra.editor.objects

import com.blendra.editor.material.MaterialLibrary
import com.blendra.editor.render.BufferUtil
import com.blendra.editor.scene.ObjectKind
import com.blendra.editor.scene.SceneListener
import com.blendra.editor.scene.SceneManager
import com.blendra.editor.scene.SceneObject
import com.blendra.editor.transform.Transform
import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.VertexBuffer
import com.google.android.filament.Scene as FilamentScene

/**
 * Creates and removes renderable objects and owns their Filament resources
 * (entity + material instance per object; one shared cube mesh).
 *
 * Registration and ids belong to [SceneManager]. This class listens to it:
 * removing an object from the SceneManager releases its Filament resources
 * here, and transform changes are pushed to Filament's TransformManager.
 */
class ObjectManager(
    private val engine: Engine,
    private val scene: FilamentScene,
    private val materials: MaterialLibrary,
    private val sceneManager: SceneManager,
) : SceneListener {

    private class Resources(val entity: Int, val material: MaterialInstance)

    private val resources = HashMap<Int, Resources>()
    private val cubeVertices: VertexBuffer
    private val cubeIndices: IndexBuffer
    private var destroyed = false

    init {
        cubeVertices = VertexBuffer.Builder()
            .bufferCount(2)
            .vertexCount(CubeGeometry.VERTEX_COUNT)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.SHORT4, 0, 8)
            .normalized(VertexBuffer.VertexAttribute.TANGENTS)
            .build(engine)
        cubeVertices.setBufferAt(engine, 0, BufferUtil.floats(CubeGeometry.positions()))
        cubeVertices.setBufferAt(engine, 1, BufferUtil.shorts(CubeGeometry.tangentFrames()))

        cubeIndices = IndexBuffer.Builder()
            .indexCount(CubeGeometry.INDEX_COUNT)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        cubeIndices.setBuffer(engine, BufferUtil.shorts(CubeGeometry.indices()))

        sceneManager.addListener(this)
    }

    /** Creates a unit cube, adds it to the Filament scene and registers it. */
    fun createCube(name: String, transform: Transform = Transform()): SceneObject {
        check(!destroyed) { "ObjectManager destroyed" }
        val entity = EntityManager.get().create()
        val material = materials.lit.createInstance()
        setColor(material, DEFAULT_COLOR)
        material.setParameter("roughness", 0.55f)
        material.setParameter("metallic", 0.0f)

        RenderableManager.Builder(1)
            .boundingBox(Box(0f, 0f, 0f, 0.5f, 0.5f, 0.5f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, cubeVertices, cubeIndices)
            .material(0, material)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, entity)

        val tm = engine.transformManager
        tm.create(entity)
        tm.setTransform(tm.getInstance(entity), transform.toMatrix())
        scene.addEntity(entity)

        val obj = sceneManager.register(name, transform, entity, ObjectKind.CUBE)
        resources[obj.id] = Resources(entity, material)
        return obj
    }

    /** Removes the object from the scene and releases its Filament resources. */
    fun remove(id: Int): Boolean = sceneManager.remove(id) != null

    /** Tints the object with the selection colour (or restores the default). */
    fun setHighlighted(id: Int, highlighted: Boolean) {
        val r = resources[id] ?: return
        setColor(r.material, if (highlighted) HIGHLIGHT_COLOR else DEFAULT_COLOR)
    }

    override fun onTransformChanged(obj: SceneObject) {
        val r = resources[obj.id] ?: return
        val tm = engine.transformManager
        tm.setTransform(tm.getInstance(r.entity), obj.transform.toMatrix())
    }

    override fun onObjectRemoved(obj: SceneObject) {
        val r = resources.remove(obj.id) ?: return
        scene.removeEntity(r.entity)
        engine.destroyEntity(r.entity)
        EntityManager.get().destroy(r.entity)
        engine.destroyMaterialInstance(r.material)
    }

    /** Removes all objects, then frees the shared mesh. Call before destroying the Engine. */
    fun destroy() {
        if (destroyed) return
        sceneManager.objects.forEach { sceneManager.remove(it.id) }
        sceneManager.removeListener(this)
        destroyed = true
        engine.destroyVertexBuffer(cubeVertices)
        engine.destroyIndexBuffer(cubeIndices)
    }

    private fun setColor(mi: MaterialInstance, c: FloatArray) = mi.setParameter("baseColor", c[0], c[1], c[2], c[3])

    private companion object {
        val DEFAULT_COLOR = floatArrayOf(0.62f, 0.64f, 0.70f, 1f)
        val HIGHLIGHT_COLOR = floatArrayOf(1.0f, 0.50f, 0.12f, 1f)
    }
}
