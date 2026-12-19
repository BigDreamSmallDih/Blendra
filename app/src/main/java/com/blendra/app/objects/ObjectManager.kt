package com.blendra.app.objects

import com.blendra.app.material.MaterialLibrary
import com.blendra.app.render.BufferUtil
import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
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

    private class Resources(val entity: Int, val material: MaterialInstance, var owned: MeshBuffers?)
    private class MeshBuffers(val vertices: VertexBuffer, val indices: IndexBuffer)

    private val resources = HashMap<Int, Resources>()
    private val meshes = HashMap<ObjectKind, MeshBuffers>()
    private val names = NameGenerator()
    private val selected = HashSet<Int>()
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
        surface: ObjectMaterial = ObjectMaterial.DEFAULT,
        mesh: CustomMesh? = null,
    ): SceneObject {
        check(!destroyed) { "ObjectManager destroyed" }
        require(id == null || sceneManager[id] == null) { "object id $id is already in use" }
        require((kind == ObjectKind.MESH) == (mesh != null)) { "only mesh objects carry a custom mesh" }
        val owned = mesh?.let { upload(CustomMeshGeometry.toMeshData(it)) }
        val buffers = owned ?: meshes.getOrPut(kind) { upload(Primitives.mesh(kind)) }
        val entity = EntityManager.get().create()
        val material = materials.lit.createInstance()
        apply(material, surface, highlighted = false)

        buildRenderable(entity, buffers, material)

        val tm = engine.transformManager
        tm.create(entity)
        tm.setTransform(tm.getInstance(entity), transform.toMatrix())
        if (visible) scene.addEntity(entity)

        val obj = sceneManager.register(name ?: names.next(Primitives.baseName(kind)), transform, entity, kind, id, visible, surface, mesh)
        resources[obj.id] = Resources(entity, material, owned)
        return obj
    }

    private fun buildRenderable(entity: Int, buffers: MeshBuffers, material: MaterialInstance) {
        RenderableManager.Builder(1)
            .boundingBox(Box(0f, 0f, 0f, 0.5f, 0.5f, 0.5f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, buffers.vertices, buffers.indices)
            .material(0, material)
            .castShadows(true)
            .receiveShadows(true)
            .build(engine, entity)
    }

    override fun onMeshChanged(obj: SceneObject) {
        val r = resources[obj.id] ?: return
        val mesh = obj.mesh ?: return
        val fresh = upload(CustomMeshGeometry.toMeshData(mesh))
        engine.renderableManager.destroy(r.entity)
        buildRenderable(r.entity, fresh, r.material)
        r.owned?.let { releaseBuffers(it) }
        r.owned = fresh
    }

    private fun releaseBuffers(b: MeshBuffers) {
        engine.destroyVertexBuffer(b.vertices)
        engine.destroyIndexBuffer(b.indices)
    }

    /** Makes generated names avoid [name] (after loading a project). */
    fun reserveName(name: String) = names.reserve(name)

    fun resetNames() = names.clear()

    /** Removes the object from the scene and releases its Filament resources. */
    fun remove(id: Int): Boolean = sceneManager.remove(id) != null

    /** Tints the object with the selection colour (or restores the default). */
    fun setHighlighted(id: Int, highlighted: Boolean) {
        if (highlighted) selected.add(id) else selected.remove(id)
        refresh(id)
    }

    override fun onMaterialChanged(obj: SceneObject) = refresh(obj.id)

    private fun refresh(id: Int) {
        val r = resources[id] ?: return
        val obj = sceneManager[id] ?: return
        apply(r.material, obj.material, id in selected)
    }

    /** Pushes colour, roughness and metallic to the material instance; selected objects get a warm tint. */
    private fun apply(mi: MaterialInstance, m: ObjectMaterial, highlighted: Boolean) {
        val c = m.linear()
        if (highlighted) for (i in 0..2) c[i] = c[i] * (1f - TINT_AMOUNT) + HIGHLIGHT_TINT[i] * TINT_AMOUNT
        mi.setParameter("baseColor", c[0], c[1], c[2], 1f)
        mi.setParameter("roughness", m.roughness)
        mi.setParameter("metallic", m.metallic)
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
        selected.remove(obj.id)
        val r = resources.remove(obj.id) ?: return
        scene.removeEntity(r.entity) // a no-op if the object was hidden
        engine.destroyEntity(r.entity)
        EntityManager.get().destroy(r.entity)
        engine.destroyMaterialInstance(r.material)
        r.owned?.let { releaseBuffers(it) }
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

    private companion object {
        val HIGHLIGHT_TINT = floatArrayOf(0.90f, 0.55f, 0.20f)
        const val TINT_AMOUNT = 0.30f
    }
}
