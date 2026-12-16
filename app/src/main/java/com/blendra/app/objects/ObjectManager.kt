package com.blendra.app.objects

import com.blendra.app.material.MaterialLibrary
import com.blendra.app.render.BufferUtil
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.SceneListener
import com.blendra.app.scene.SceneManager
import com.blendra.app.scene.SceneObject
import com.blendra.app.transform.Transform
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
 * (entity + material instance per object; one shared vertex/index buffer pair
 * per primitive kind, created on first use).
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
    private class MeshBuffers(val vertices: VertexBuffer, val indices: IndexBuffer)

    private val resources = HashMap<Int, Resources>()
    private val meshes = HashMap<ObjectKind, MeshBuffers>()
    private val names = NameGenerator()
    private var destroyed = false

    init {
        sceneManager.addListener(this)
    }

    /**
     * Creates a primitive, adds it to the Filament scene (unless hidden) and registers it.
     * [name], [id] and [visible] are only given when restoring an object (undo/redo);
     * otherwise a unique name and a fresh id are generated.
     */
    fun create(
        kind: ObjectKind,
        transform: Transform = Transform(),
        name: String? = null,
        id: Int? = null,
        visible: Boolean = true,
    ): SceneObject {
        check(!destroyed) { "ObjectManager destroyed" }
        require(id == null || sceneManager[id] == null) { "object id $id is already in use" }
        val buffers = meshes.getOrPut(kind) { upload(Primitives.mesh(kind)) }
        val entity = EntityManager.get().create()
        val material = materials.lit.createInstance()
        setColor(material, DEFAULT_COLOR)
        material.setParameter("roughness", 0.55f)
        material.setParameter("metallic", 0.0f)

        RenderableManager.Builder(1)
            .boundingBox(Box(0f, 0f, 0f, 0.5f, 0.5f, 0.5f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, buffers.vertices, buffers.indices)
            .material(0, material)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, entity)

        val tm = engine.transformManager
        tm.create(entity)
        tm.setTransform(tm.getInstance(entity), transform.toMatrix())
        if (visible) scene.addEntity(entity)

        val obj = sceneManager.register(name ?: names.next(Primitives.baseName(kind)), transform, entity, kind, id, visible)
        resources[obj.id] = Resources(entity, material)
        return obj
    }

    /** Makes generated names avoid [name] (after loading a project). */
    fun reserveName(name: String) = names.reserve(name)

    fun resetNames() = names.clear()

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

    override fun onVisibilityChanged(obj: SceneObject) {
        val r = resources[obj.id] ?: return
        if (obj.visible) scene.addEntity(r.entity) else scene.removeEntity(r.entity)
    }

    override fun onObjectRemoved(obj: SceneObject) {
        val r = resources.remove(obj.id) ?: return
        scene.removeEntity(r.entity) // a no-op if the object was hidden
        engine.destroyEntity(r.entity)
        EntityManager.get().destroy(r.entity)
        engine.destroyMaterialInstance(r.material)
    }

    /** Removes all objects, then frees the shared meshes. Call before destroying the Engine. */
    fun destroy() {
        if (destroyed) return
        sceneManager.objects.forEach { sceneManager.remove(it.id) }
        sceneManager.removeListener(this)
        destroyed = true
        for (m in meshes.values) {
            engine.destroyVertexBuffer(m.vertices)
            engine.destroyIndexBuffer(m.indices)
        }
        meshes.clear()
    }

    private fun upload(mesh: MeshData): MeshBuffers {
        val vb = VertexBuffer.Builder()
            .bufferCount(2)
            .vertexCount(mesh.vertexCount)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.SHORT4, 0, 8)
            .normalized(VertexBuffer.VertexAttribute.TANGENTS)
            .build(engine)
        vb.setBufferAt(engine, 0, BufferUtil.floats(mesh.positions))
        vb.setBufferAt(engine, 1, BufferUtil.shorts(mesh.tangentFrames))
        val ib = IndexBuffer.Builder()
            .indexCount(mesh.indices.size)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, BufferUtil.shorts(mesh.indices))
        return MeshBuffers(vb, ib)
    }

    private fun setColor(mi: MaterialInstance, c: FloatArray) = mi.setParameter("baseColor", c[0], c[1], c[2], c[3])

    private companion object {
        val DEFAULT_COLOR = floatArrayOf(0.50f, 0.50f, 0.52f, 1f)
        val HIGHLIGHT_COLOR = floatArrayOf(0.62f, 0.52f, 0.42f, 1f)
    }
}
