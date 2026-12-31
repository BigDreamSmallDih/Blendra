package com.blendra.app.viewport

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.SurfaceView
import com.blendra.app.camera.CameraController
import com.blendra.app.camera.BoundingSphere
import com.blendra.app.camera.ScreenProjection
import com.blendra.app.edit.AddObject
import com.blendra.app.edit.BatchChange
import com.blendra.app.edit.DeleteObject
import com.blendra.app.edit.EditCommand
import com.blendra.app.edit.EditHistory
import com.blendra.app.edit.EditOps
import com.blendra.app.edit.MaterialChange
import com.blendra.app.edit.MeshChange
import com.blendra.app.edit.ObjectSpec
import com.blendra.app.edit.RenameChange
import com.blendra.app.edit.TransformChange
import com.blendra.app.edit.VisibilityChange
import com.blendra.app.edit.toSpec
import com.blendra.app.gizmo.EditorTool
import com.blendra.app.gizmo.GizmoController
import com.blendra.app.material.MaterialBinaries
import com.blendra.app.material.MaterialLibrary
import com.blendra.app.objects.ObjectManager
import com.blendra.app.objects.SpawnPlacement
import com.blendra.app.picking.ObjectPicker
import com.blendra.app.render.EditorLighting
import com.blendra.app.render.GroundGrid
import com.blendra.app.render.LightingSettings
import com.blendra.app.render.RenderEngine
import com.blendra.app.render.SelectionHighlight
import com.blendra.app.mcp.CommandLimits
import com.blendra.app.mcp.SceneControl
import com.blendra.app.mcp.Screenshot
import com.blendra.app.objects.CustomMeshGeometry
import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.scene.SceneListener
import com.blendra.app.scene.SceneManager
import com.blendra.app.scene.SceneObject
import com.blendra.app.objects.MeshData
import com.blendra.app.objects.Primitives
import com.blendra.app.storage.ExportItem
import com.blendra.app.storage.GlbExporter
import com.blendra.app.storage.ProjectFile
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3

/**
 * Composition root of the 3D viewport: creates the render engine and every
 * system that lives in it, wires them together, and tears them down in the
 * right order. UI code talks to this class only.
 */
class ViewportSession(binaries: MaterialBinaries) {

    private val renderEngine = RenderEngine()
    private val materials = MaterialLibrary(renderEngine.engine, binaries)
    private val sceneManager = SceneManager()
    private val lighting = EditorLighting(renderEngine.engine, renderEngine.scene)
    private val grid = GroundGrid(renderEngine.engine, renderEngine.scene, materials.unlit)
    private val objects = ObjectManager(renderEngine.engine, renderEngine.scene, materials, sceneManager)
    private val highlight = SelectionHighlight(
        renderEngine.engine, renderEngine.scene, materials.unlit, sceneManager, objects,
    )
    private val cameraController = CameraController(renderEngine.camera)
    private val picker = ObjectPicker(renderEngine.view, sceneManager)

    private var density = 1f
    private val history = EditHistory(clock = SystemClock::uptimeMillis)
    private val gizmo = GizmoController(
        sceneManager,
        projection = ::projection,
        density = { density },
        onDragFinished = { id, before, after -> record(TransformChange(id, before, after)) },
    )

    /** Applies history commands to the real scene; the gizmo and UI keep working through the same listeners. */
    private val editOps = object : EditOps {
        override fun create(spec: ObjectSpec) {
            objects.create(spec.kind, spec.transform, spec.name, spec.id, spec.visible, spec.material, spec.mesh)
        }
        override fun remove(id: Int) { objects.remove(id) }
        override fun setTransform(id: Int, transform: Transform) { sceneManager.setTransform(id, transform) }
        override fun rename(id: Int, name: String) { sceneManager.rename(id, name) }
        override fun setVisible(id: Int, visible: Boolean) { sceneManager.setVisible(id, visible) }
        override fun setMaterial(id: Int, material: ObjectMaterial) { sceneManager.setMaterial(id, material) }
        override fun replaceMesh(id: Int, mesh: CustomMesh, transform: Transform) { sceneManager.replaceMesh(id, mesh, transform) }
        override fun select(id: Int?) = sceneManager.select(id)
    }

    private var editStateCallback: ((EditState) -> Unit)? = null
    private var editMessageCallback: ((String) -> Unit)? = null

    /** Edit Mode (DraMesh 1.3). */
    val edit = EditModeController(
        scene = sceneManager,
        projection = ::projection,
        basis = { cameraController.state.basis() },
        record = ::record,
        onChanged = { editStateCallback?.invoke(it) },
        message = { editMessageCallback?.invoke(it) },
        density = { density },
        onAction = { activityCallback?.invoke(RemoteActivity(RemoteVerb.EDIT, null, null, null, null)) },
    )

    fun setOnEditChanged(callback: ((EditState) -> Unit)?, messages: ((String) -> Unit)?) {
        editStateCallback = callback
        editMessageCallback = messages
    }

    private var sceneCallback: ((SceneSnapshot) -> Unit)? = null
    private var activityCallback: ((RemoteActivity) -> Unit)? = null

    /** Reports what an AI client does through MCP (for the mascot). Pass null to stop. */
    fun setOnRemoteActivity(callback: ((RemoteActivity) -> Unit)?) { activityCallback = callback }

    private fun announce(verb: RemoteVerb, obj: SceneObject?) {
        val cb = activityCallback ?: return
        val p = obj?.let { projection()?.project(it.transform.position) }
        cb(RemoteActivity(verb, obj?.name, obj?.kind, p?.x, p?.y))
    }

    private var sceneListener: SceneListener? = null
    private var onViewChanged: ((ViewInfo) -> Unit)? = null
    private var lastViewInfo: ViewInfo? = null
    private var destroyed = false
    private var surfaceView: SurfaceView? = null

    private val touchCallbacks = object : ViewportTouchHandler.Callbacks {
        override fun onOrbit(dxPx: Float, dyPx: Float) = cameraController.orbitBy(dxPx, dyPx)
        override fun onZoom(scaleFactor: Float) = cameraController.zoomBy(scaleFactor)
        override fun onPan(dxPx: Float, dyPx: Float) =
            cameraController.panBy(dxPx, dyPx, renderEngine.viewportHeight.toFloat())
        override fun onTap(xPx: Float, yPx: Float) { if (edit.active) edit.tap(xPx, yPx) else picker.pickAt(xPx.toInt(), yPx.toInt()) }
        override fun onGizmoDown(xPx: Float, yPx: Float) = if (edit.active) edit.grabDown() else gizmo.onDown(xPx, yPx)
        override fun onGizmoDrag(dxPx: Float, dyPx: Float) { if (edit.active) edit.grabDrag(dxPx, dyPx) else gizmo.onDrag(dxPx, dyPx) }
        override fun onGizmoUp() { if (edit.active) edit.grabUp() else gizmo.onUp() }
    }

    init {
        // The default cube rests on the grid (its bottom face at y = 0).
        objects.create(ObjectKind.CUBE, Transform(position = SpawnPlacement.positionFor(0)))
        renderEngine.onFrame = { dt ->
            cameraController.update(dt)
            publishView()
        }
    }

    private fun projection(): ScreenProjection? {
        val w = renderEngine.viewportWidth
        val h = renderEngine.viewportHeight
        return if (w > 0 && h > 0) ScreenProjection.of(cameraController.state, w.toFloat(), h.toFloat()) else null
    }

    // ---- observation -------------------------------------------------------------------------

    /** Reports scene content changes (and the current content right away). Pass null to stop. */
    fun setOnSceneChanged(callback: ((SceneSnapshot) -> Unit)?) {
        sceneListener?.let { sceneManager.removeListener(it) }
        sceneListener = null
        sceneCallback = callback
        if (callback == null) return
        val listener = object : SceneListener {
            private fun push() = callback(snapshot())
            override fun onObjectAdded(obj: SceneObject) = push()
            override fun onObjectRemoved(obj: SceneObject) = push()
            override fun onTransformChanged(obj: SceneObject) = push()
            override fun onObjectRenamed(obj: SceneObject) = push()
            override fun onVisibilityChanged(obj: SceneObject) = push()
            override fun onSelectionChanged(previousId: Int?, currentId: Int?) = push()
        }
        sceneListener = listener
        sceneManager.addListener(listener)
        callback(snapshot())
    }

    /** Reports camera axes and gizmo geometry whenever they change (at most once per frame). */
    fun setOnViewChanged(callback: ((ViewInfo) -> Unit)?) {
        onViewChanged = callback
        lastViewInfo = null
    }

    private fun snapshot() = SceneSnapshot(
        sceneManager.objects, sceneManager.selectedId, history.canUndo, history.canRedo,
    )

    private fun pushSnapshot() { sceneCallback?.invoke(snapshot()) }

    private fun record(command: EditCommand) {
        history.record(command)
        pushSnapshot()
    }

    private fun publishView() {
        val callback = onViewChanged ?: return
        val info = ViewInfo(
            basis = cameraController.state.basis(),
            gizmo = if (edit.active) null else gizmo.layout()?.let { GizmoFrame(gizmo.tool, it, gizmo.activeAxis) },
            edit = edit.overlay(),
        )
        if (info != lastViewInfo) {
            lastViewInfo = info
            callback(info)
        }
    }

    // ---- scene commands ----------------------------------------------------------------------

    var tool: EditorTool
        get() = gizmo.tool
        set(value) { gizmo.tool = value }

    /** Adds a primitive next to the existing objects and selects it. */
    fun addObject(kind: ObjectKind): SceneObject {
        val position = SpawnPlacement.positionFor(sceneManager.objects.size)
        val obj = objects.create(kind, Transform(position = position))
        sceneManager.select(obj.id)
        record(AddObject(obj.toSpec()))
        return obj
    }

    /** Copies the selected object next to itself and selects the copy. */
    fun duplicateSelected(): SceneObject? = sceneManager.selectedId?.let { duplicateObject(it) }

    /** Copies an object (including its material) next to itself and selects the copy. */
    fun duplicateObject(id: Int): SceneObject? {
        val src = sceneManager[id] ?: return null
        val p = src.transform.position
        val obj = objects.create(
            src.kind, src.transform.copy(position = Vec3(p.x + DUPLICATE_OFFSET, p.y, p.z)),
            surface = src.material, mesh = src.mesh,
        )
        sceneManager.select(obj.id)
        record(AddObject(obj.toSpec()))
        return obj
    }

    /** Deletes the selected object. Returns false when nothing is selected. */
    fun deleteSelected(): Boolean {
        val id = sceneManager.selectedId ?: return false
        val spec = sceneManager[id]?.toSpec() ?: return false
        if (!objects.remove(id)) return false
        record(DeleteObject(spec))
        return true
    }

    fun select(id: Int?) = sceneManager.select(id)

    fun setTransform(id: Int, transform: Transform) {
        val before = sceneManager[id]?.transform ?: return
        if (before == transform) return
        sceneManager.setTransform(id, transform)
        record(TransformChange(id, before, transform))
    }

    fun rename(id: Int, name: String) {
        if (name.isBlank()) return
        val before = sceneManager[id]?.name ?: return
        val after = name.trim()
        if (before == after) return
        sceneManager.rename(id, after)
        record(RenameChange(id, before, after))
    }

    fun setVisible(id: Int, visible: Boolean) {
        val before = sceneManager[id]?.visible ?: return
        if (before == visible) return
        sceneManager.setVisible(id, visible)
        record(VisibilityChange(id, before, visible))
    }

    fun setMaterial(id: Int, material: ObjectMaterial) {
        val before = sceneManager[id]?.material ?: return
        if (before == material) return
        sceneManager.setMaterial(id, material)
        record(MaterialChange(id, before, material))
    }

    /** Moves the camera to look from the given angles, optionally centred on an object. */
    fun setCamera(yawDegrees: Float, pitchDegrees: Float, focusId: Int?, distance: Float? = null) {
        cameraController.snapTo(yawDegrees, pitchDegrees)
        focusId?.let { sceneManager[it] }?.let { cameraController.focusOn(it.transform.position) }
        distance?.let { cameraController.setDistance(it) }
    }

    /** Centres the camera on all visible objects and zooms out until they fit. False when nothing is visible. */
    fun frameAll(): Boolean {
        val shown = sceneManager.objects.filter { it.visible }
        if (shown.isEmpty()) return false
        val (center, radius) = BoundingSphere.of(shown)
        cameraController.fitSphere(center, radius)
        return true
    }

    /**
     * Captures what the viewport shows, scaled to at most [CommandLimits.SCREENSHOT_MAX_WIDTH] pixels wide and
     * compressed as JPEG. [done] gets null if the surface is not ready. Runs on the main thread.
     */
    fun captureViewport(hideGrid: Boolean = false, hideSelection: Boolean = true, done: (Screenshot?) -> Unit) {
        val view = surfaceView
        if (view == null || destroyed || !view.holder.surface.isValid || view.width <= 0 || view.height <= 0) {
            done(null)
            return
        }
        // Hide the editor overlays, wait two frames so the change reaches the surface, capture, then restore.
        val gridWas = grid.isVisible
        if (hideGrid) grid.isVisible = false
        if (hideSelection) highlight.suppressed = true
        fun restore() {
            if (destroyed) return
            if (hideGrid) grid.isVisible = gridWas
            if (hideSelection) highlight.suppressed = false
        }
        val choreographer = android.view.Choreographer.getInstance()
        var framesLeft = if (hideGrid || hideSelection) 2 else 0
        val step = object : android.view.Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (framesLeft-- > 0 && !destroyed) choreographer.postFrameCallback(this)
                else copyViewport(view, ::restore, done)
            }
        }
        if (framesLeft > 0) choreographer.postFrameCallback(step) else copyViewport(view, ::restore, done)
    }

    private fun copyViewport(view: SurfaceView, restore: () -> Unit, done: (Screenshot?) -> Unit) {
        if (destroyed || !view.holder.surface.isValid) {
            restore()
            done(null)
            return
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val main = Handler(Looper.getMainLooper())
        PixelCopy.request(view, bitmap, { result ->
            restore()
            if (result != PixelCopy.SUCCESS) {
                bitmap.recycle()
                done(null)
                return@request
            }
            val scale = minOf(1f, CommandLimits.SCREENSHOT_MAX_WIDTH.toFloat() / bitmap.width)
            val out = if (scale < 1f) {
                Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
            } else bitmap
            val bytes = java.io.ByteArrayOutputStream()
            val ok = out.compress(Bitmap.CompressFormat.JPEG, 80, bytes)
            val shot = if (ok) Screenshot(out.width, out.height, bytes.toByteArray()) else null
            if (out !== bitmap) out.recycle()
            bitmap.recycle()
            done(shot)
        }, main)
    }

    fun undo(): Boolean = history.undo(editOps).also { pushSnapshot(); edit.refresh() }

    fun redo(): Boolean = history.redo(editOps).also { pushSnapshot(); edit.refresh() }

    /**
     * What remote (MCP) commands may do. Every change goes through the same history as the user's
     * own edits, so anything Claude does can be undone from Edit > Undo.
     */
    val remoteControl: SceneControl = object : SceneControl {
        private val session = this@ViewportSession

        override val objects: List<SceneObject> get() = sceneManager.objects
        override val selectedId: Int? get() = sceneManager.selectedId

        override fun create(kind: ObjectKind, name: String?, transform: Transform, material: ObjectMaterial): SceneObject {
            if (name != null) session.objects.reserveName(name)
            val obj = session.objects.create(kind, transform, name, surface = material)
            sceneManager.select(obj.id)
            record(AddObject(obj.toSpec()))
            announce(RemoteVerb.CREATE, obj)
            return obj
        }

        override fun createMesh(name: String?, mesh: CustomMesh, transform: Transform, material: ObjectMaterial): SceneObject {
            if (name != null) session.objects.reserveName(name)
            val obj = session.objects.create(ObjectKind.MESH, transform, name, surface = material, mesh = mesh)
            sceneManager.select(obj.id)
            record(AddObject(obj.toSpec()))
            announce(RemoteVerb.CREATE, obj)
            return obj
        }

        override fun replaceMesh(id: Int, mesh: CustomMesh, transform: Transform): Boolean {
            val before = sceneManager[id] ?: return false
            val oldMesh = before.mesh ?: return false
            if (!sceneManager.replaceMesh(id, mesh, transform)) return false
            record(MeshChange(id, oldMesh, before.transform, mesh, transform))
            sceneManager.select(id)
            announce(RemoteVerb.OTHER, sceneManager[id])
            return true
        }

        override fun delete(id: Int): Boolean {
            val before = sceneManager[id] ?: return false
            val spec = before.toSpec()
            announce(RemoteVerb.DELETE, before)
            if (!session.objects.remove(id)) return false
            record(DeleteObject(spec))
            return true
        }

        override fun setTransform(id: Int, transform: Transform): Boolean {
            if (sceneManager[id] == null) return false
            session.setTransform(id, transform)
            announce(RemoteVerb.MOVE, sceneManager[id])
            return true
        }

        override fun setMaterial(id: Int, material: ObjectMaterial): Boolean {
            if (sceneManager[id] == null) return false
            session.setMaterial(id, material)
            announce(RemoteVerb.PAINT, sceneManager[id])
            return true
        }

        override fun applyTransforms(changes: List<Pair<Int, Transform>>): Boolean {
            val before = changes.map { (id, _) -> sceneManager[id] ?: return false }
            val edits = ArrayList<EditCommand>()
            changes.forEachIndexed { i, (id, transform) ->
                if (before[i].transform != transform) {
                    sceneManager.setTransform(id, transform)
                    edits += TransformChange(id, before[i].transform, transform)
                }
            }
            if (edits.isNotEmpty()) record(if (edits.size == 1) edits[0] else BatchChange(edits))
            announce(RemoteVerb.MOVE, changes.firstOrNull()?.let { sceneManager[it.first] })
            return true
        }

        override fun applyMaterials(changes: List<Pair<Int, ObjectMaterial>>): Boolean {
            val before = changes.map { (id, _) -> sceneManager[id] ?: return false }
            val edits = ArrayList<EditCommand>()
            changes.forEachIndexed { i, (id, material) ->
                if (before[i].material != material) {
                    sceneManager.setMaterial(id, material)
                    edits += MaterialChange(id, before[i].material, material)
                }
            }
            if (edits.isNotEmpty()) record(if (edits.size == 1) edits[0] else BatchChange(edits))
            announce(RemoteVerb.PAINT, changes.firstOrNull()?.let { sceneManager[it.first] })
            return true
        }

        override val lighting: LightingSettings get() = session.lighting.settings

        override fun setLighting(settings: LightingSettings): Boolean {
            session.lighting.apply(settings)
            announce(RemoteVerb.OTHER, null)
            return true
        }

        override fun rename(id: Int, name: String): Boolean {
            if (sceneManager[id] == null) return false
            session.objects.reserveName(name)
            session.rename(id, name)
            announce(RemoteVerb.OTHER, sceneManager[id])
            return true
        }

        override fun setVisible(id: Int, visible: Boolean): Boolean {
            if (sceneManager[id] == null) return false
            session.setVisible(id, visible)
            announce(RemoteVerb.OTHER, sceneManager[id])
            return true
        }

        override fun duplicate(id: Int): SceneObject? = session.duplicateObject(id)?.also { announce(RemoteVerb.CREATE, it) }

        override fun select(id: Int?): Boolean {
            if (id != null && sceneManager[id] == null) return false
            sceneManager.select(id)
            return true
        }

        override fun undo(): Boolean = session.undo()
        override fun redo(): Boolean = session.redo()

        override fun setCamera(yawDegrees: Float, pitchDegrees: Float, focusId: Int?, distance: Float?): Boolean {
            session.setCamera(yawDegrees, pitchDegrees, focusId, distance)
            announce(RemoteVerb.OTHER, null)
            return true
        }

        override fun frameAll(): Boolean = session.frameAll()

        override fun exportGlb(): ByteArray? = session.exportGlb()
        override fun screenshot(hideGrid: Boolean, hideSelection: Boolean, done: (Screenshot?) -> Unit) =
            session.captureViewport(hideGrid, hideSelection, done)
    }

    // ---- files -------------------------------------------------------------------------------

    /** The scene as a project file (JSON text). */
    fun projectJson(): String = ProjectFile.encode(sceneManager.objects.map { it.toSpec() })

    /**
     * Replaces the whole scene with the project in [text]. The file is fully validated first, so a
     * bad file throws [ProjectFile.ProjectFormatException] and leaves the current scene untouched.
     * Clears the undo history. Returns the number of objects loaded.
     */
    fun loadProject(text: String): Int {
        val specs = ProjectFile.decode(text)
        sceneManager.select(null)
        sceneManager.objects.forEach { objects.remove(it.id) }
        objects.resetNames()
        for (spec in specs) {
            objects.reserveName(spec.name)
            objects.create(spec.kind, spec.transform, spec.name, spec.id, spec.visible, spec.material, spec.mesh)
        }
        history.clear()
        pushSnapshot()
        return specs.size
    }

    /** Replaces the selected primitive with an editable mesh copy (the original is hidden). Returns an error message or null. */
    fun convertSelectedToMesh(): String? {
        val obj = sceneManager.selectedId?.let { sceneManager[it] } ?: return "select an object first"
        if (obj.mesh != null) return "it is already a mesh"
        val spec = com.blendra.app.mcp.MeshOps.worldMesh(obj)
        val placed = CustomMesh.place(spec.positions, spec.triangles, spec.smooth, spec.doubleSided)
        remoteControl.createMesh(null, placed.mesh, placed.transform, obj.material)
        setVisible(obj.id, false)
        return null
    }

    /** Adds an imported GLB as one custom mesh (undoable) and selects it. */
    fun importMesh(r: com.blendra.app.storage.GlbImporter.ImportResult) {
        val placed = CustomMesh.place(r.spec.positions, r.spec.triangles, r.spec.smooth, r.spec.doubleSided)
        val material = r.color?.let { ObjectMaterial(it[0], it[1], it[2]) } ?: ObjectMaterial.DEFAULT
        remoteControl.createMesh("Imported", placed.mesh, placed.transform, material)
        frameSelected()
    }

    /** Visible objects as a binary glTF, or null when there is nothing to export. */
    fun exportGlb(): ByteArray? {
        val meshes = HashMap<ObjectKind, MeshData>()
        val items = sceneManager.objects.filter { it.visible }.map {
            val custom = it.mesh
            if (custom != null) ExportItem(it.name, it.transform, "${it.name}#${it.id}", CustomMeshGeometry.toMeshData(custom), it.material)
            else ExportItem(it.name, it.transform, Primitives.baseName(it.kind), meshes.getOrPut(it.kind) { Primitives.mesh(it.kind) }, it.material)
        }
        return if (items.isEmpty()) null else GlbExporter.export(items)
    }

    // ---- view commands -----------------------------------------------------------------------

    fun setGridVisible(visible: Boolean) {
        grid.isVisible = visible
    }

    fun resetView() = cameraController.reset()

    /** Centres the camera on the selected object (or the origin when nothing is selected). */
    fun frameSelected() {
        val target = sceneManager.selectedId?.let { sceneManager[it] }?.transform?.position ?: Vec3.ZERO
        cameraController.focusOn(target)
    }

    fun snapView(yawDegrees: Float, pitchDegrees: Float) = cameraController.snapTo(yawDegrees, pitchDegrees)

    // ---- lifecycle ---------------------------------------------------------------------------

    fun attachTo(surfaceView: SurfaceView) {
        this.surfaceView = surfaceView
        density = surfaceView.resources.displayMetrics.density
        renderEngine.attachTo(surfaceView)
        surfaceView.setOnTouchListener(ViewportTouchHandler(surfaceView.context, touchCallbacks))
    }

    fun detachFrom(surfaceView: SurfaceView) {
        if (this.surfaceView === surfaceView) this.surfaceView = null
        surfaceView.setOnTouchListener(null)
    }

    fun resume() = renderEngine.resume()

    fun pause() = renderEngine.pause()

    /** Releases everything. Order matters: users of materials/scene first, the Engine last. */
    fun destroy() {
        if (destroyed) return
        destroyed = true
        renderEngine.pause()
        setOnSceneChanged(null)
        setOnViewChanged(null)
        picker.destroy()
        highlight.destroy()
        objects.destroy()
        grid.destroy()
        lighting.destroy()
        materials.destroy()
        renderEngine.destroy()
    }

    private companion object {
        const val DUPLICATE_OFFSET = 0.5f
    }
}
