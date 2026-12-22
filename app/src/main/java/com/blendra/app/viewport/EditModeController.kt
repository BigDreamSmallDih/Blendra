package com.blendra.app.viewport

import com.blendra.app.camera.CameraBasis
import com.blendra.app.camera.ScreenProjection
import com.blendra.app.edit.EditCommand
import com.blendra.app.edit.MeshChange
import com.blendra.app.mcp.MeshEdit
import com.blendra.app.mcp.MeshOpException
import com.blendra.app.mcp.MeshOps
import com.blendra.app.mcp.MeshSpec
import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.SceneManager
import com.blendra.app.transform.Vec3
import kotlin.math.abs
import kotlin.math.max

enum class EditSelectMode { VERTEX, EDGE, FACE }

/** What the Edit Mode buttons need to know. */
data class EditState(
    val active: Boolean = false,
    val mode: EditSelectMode = EditSelectMode.VERTEX,
    val grab: Boolean = false,
    val vertices: Int = 0,
    val faces: Int = 0,
)

/** Projected mesh for the overlay; coordinates are viewport pixels. Compared by identity on purpose. */
class EditOverlay(
    val xs: FloatArray, val ys: FloatArray, val ok: BooleanArray,
    val edges: IntArray, val vertexSelected: BooleanArray, val selectedTriangles: IntArray,
)

/**
 * Edit Mode (DraMesh 1.3) for one custom mesh. It works on the world-space [MeshSpec] of the object and
 * writes every change back through [SceneManager.replaceMesh] plus an undoable [MeshChange].
 * Selection is kept as vertex indices and face (triangle) indices; both stay in sync.
 * Indices stay valid across moves; after topology changes the selection is rebuilt or cleared.
 */
class EditModeController(
    private val scene: SceneManager,
    private val projection: () -> ScreenProjection?,
    private val basis: () -> CameraBasis,
    private val record: (EditCommand) -> Unit,
    private val onChanged: (EditState) -> Unit,
    private val message: (String) -> Unit,
    private val density: () -> Float,
    private val onAction: () -> Unit = {},
) {
    var active = false
        private set
    private var objectId = -1
    private var mode = EditSelectMode.VERTEX
    private var grab = false
    private var spec: MeshSpec? = null
    private var edges = IntArray(0)
    private var selVerts = LinkedHashSet<Int>()
    private var selFaces = LinkedHashSet<Int>()

    // Grab drag
    private var dragBase: MeshSpec? = null
    private var dragStartMesh: CustomMesh? = null
    private var dragStartTransform: com.blendra.app.transform.Transform? = null
    private var dragDx = 0f
    private var dragDy = 0f

    private fun state() = EditState(active, mode, grab, selVerts.size, selFaces.size)
    private fun publish() = onChanged(state())

    /** Starts Edit Mode on the selected object. Returns an error message, or null on success. */
    fun enter(): String? {
        val obj = scene.selectedId?.let { scene[it] } ?: return "select a mesh object first"
        if (obj.kind != ObjectKind.MESH || obj.mesh == null) return "convert it to a mesh first (Object > Convert to Mesh)"
        objectId = obj.id
        load()
        active = true
        grab = false
        mode = EditSelectMode.VERTEX
        publish()
        return null
    }

    fun exit() {
        if (!active) return
        active = false
        grab = false
        spec = null
        selVerts.clear(); selFaces.clear()
        publish()
    }

    /** Re-reads the mesh after something else changed it (undo, redo). Leaves Edit Mode if the object is gone. */
    fun refresh() {
        if (!active) return
        val obj = scene[objectId]
        if (obj == null || obj.mesh == null) { exit(); return }
        load()
        selVerts.clear(); selFaces.clear()
        publish()
    }

    private fun load() {
        val obj = scene[objectId] ?: return
        val s = MeshOps.worldMesh(obj)
        spec = s
        edges = EditPicker.uniqueEdges(s.triangles)
        selVerts = LinkedHashSet(); selFaces = LinkedHashSet()
    }

    fun setMode(m: EditSelectMode) {
        if (!active) return
        mode = m
        syncFaces()
        publish()
    }

    fun toggleGrab() {
        if (!active) return
        grab = !grab
        publish()
    }

    fun selectAll() {
        val s = spec ?: return
        selVerts = LinkedHashSet((0 until s.vertexCount).toList())
        selFaces = LinkedHashSet((0 until s.triangleCount).toList())
        publish()
    }

    fun selectNone() {
        selVerts.clear(); selFaces.clear()
        publish()
    }

    private fun syncFaces() {
        val s = spec ?: return
        if (mode != EditSelectMode.FACE) selFaces = LinkedHashSet(MeshEdit.facesOfVertices(s, selVerts))
        else selVerts = LinkedHashSet(MeshEdit.verticesOfFaces(s, selFaces))
    }

    // ---- projection and picking --------------------------------------------------------------

    private class Projected(val xs: FloatArray, val ys: FloatArray, val depth: FloatArray, val ok: BooleanArray)

    private fun project(): Projected? {
        val s = spec ?: return null
        val p = projection() ?: return null
        val n = s.vertexCount
        val xs = FloatArray(n); val ys = FloatArray(n); val depth = FloatArray(n); val ok = BooleanArray(n)
        for (i in 0 until n) {
            val sp = p.project(Vec3(s.positions[i * 3], s.positions[i * 3 + 1], s.positions[i * 3 + 2])) ?: continue
            xs[i] = sp.x; ys[i] = sp.y; depth[i] = sp.depth; ok[i] = true
        }
        return Projected(xs, ys, depth, ok)
    }

    /** What the viewport overlay draws this frame. */
    fun overlay(): EditOverlay? {
        if (!active) return null
        val s = spec ?: return null
        val p = project() ?: return null
        val sel = BooleanArray(s.vertexCount)
        for (v in selVerts) if (v < sel.size) sel[v] = true
        val tris = IntArray(selFaces.size * 3)
        var i = 0
        for (f in selFaces) for (k in 0..2) tris[i++] = s.triangles[f * 3 + k]
        return EditOverlay(p.xs, p.ys, p.ok, edges, sel, tris)
    }

    /** A tap in the viewport: select (or toggle) the vertex, edge or face under the finger; empty space clears. */
    fun tap(x: Float, y: Float) {
        val s = spec ?: return
        val p = project() ?: return
        val r = 22f * density().coerceAtLeast(1f)
        when (mode) {
            EditSelectMode.VERTEX -> {
                val v = EditPicker.nearestVertex(p.xs, p.ys, p.ok, x, y, r)
                if (v < 0) { selVerts.clear() } else if (!selVerts.add(v)) selVerts.remove(v)
            }
            EditSelectMode.EDGE -> {
                val e = EditPicker.nearestEdge(p.xs, p.ys, p.ok, edges, x, y, r)
                if (e < 0) { selVerts.clear() } else {
                    val a = edges[e * 2]; val b = edges[e * 2 + 1]
                    if (a in selVerts && b in selVerts) { selVerts.remove(a); selVerts.remove(b) } else { selVerts.add(a); selVerts.add(b) }
                }
            }
            EditSelectMode.FACE -> {
                val f = EditPicker.frontFace(p.xs, p.ys, p.depth, p.ok, s.triangles, x, y)
                if (f < 0) { selFaces.clear() } else if (!selFaces.add(f)) selFaces.remove(f)
            }
        }
        syncFaces()
        publish()
    }

    // ---- grab (move the selection in the screen plane) ---------------------------------------

    fun grabDown(): Boolean {
        if (!active || !grab || selVerts.isEmpty()) return false
        val obj = scene[objectId] ?: return false
        dragBase = spec
        dragStartMesh = obj.mesh
        dragStartTransform = obj.transform
        dragDx = 0f; dragDy = 0f
        return dragStartMesh != null
    }

    fun grabDrag(dxPx: Float, dyPx: Float) {
        val base = dragBase ?: return
        dragDx += dxPx; dragDy += dyPx
        val proj = projection() ?: return
        var cx = 0f; var cy = 0f; var cz = 0f
        for (v in selVerts) { cx += base.positions[v * 3]; cy += base.positions[v * 3 + 1]; cz += base.positions[v * 3 + 2] }
        val k = 1f / selVerts.size
        val depth = proj.project(Vec3(cx * k, cy * k, cz * k))?.depth ?: return
        val ppu = proj.pixelsPerUnit(depth)
        if (ppu <= 0f) return
        val b = basis()
        val mx = dragDx / ppu; val my = -dragDy / ppu
        val dx = b.right.x * mx + b.up.x * my
        val dy = b.right.y * mx + b.up.y * my
        val dz = b.right.z * mx + b.up.z * my
        val moved = try { MeshEdit.translate(base, selVerts, dx, dy, dz) } catch (e: MeshOpException) { return }
        if (outOfBounds(moved)) return
        val placed = CustomMesh.place(moved.positions, moved.triangles, moved.smooth, moved.doubleSided)
        scene.replaceMesh(objectId, placed.mesh, placed.transform)
        spec = moved
    }

    fun grabUp() {
        val before = dragStartMesh ?: return
        val beforeT = dragStartTransform ?: return
        dragBase = null; dragStartMesh = null; dragStartTransform = null
        val obj = scene[objectId] ?: return
        val after = obj.mesh ?: return
        if (after !== before) record(MeshChange(objectId, before, beforeT, after, obj.transform))
        publish()
    }

    // ---- operations --------------------------------------------------------------------------

    private fun outOfBounds(m: MeshSpec) = m.positions.any { !it.isFinite() || abs(it) > CustomMesh.MAX_COORD }

    private fun commit(newSpec: MeshSpec, faces: Set<Int>? = null) {
        val obj = scene[objectId] ?: return
        val before = obj.mesh ?: return
        if (outOfBounds(newSpec)) { message("the result reaches outside the work area"); return }
        if (newSpec.vertexCount > CustomMesh.MAX_VERTICES || newSpec.triangleCount > CustomMesh.MAX_TRIANGLES) {
            message("the result is too big (${newSpec.vertexCount} vertices, ${newSpec.triangleCount} triangles)"); return
        }
        val placed = CustomMesh.place(newSpec.positions, newSpec.triangles, newSpec.smooth, newSpec.doubleSided)
        val beforeT = obj.transform
        scene.replaceMesh(objectId, placed.mesh, placed.transform)
        record(MeshChange(objectId, before, beforeT, placed.mesh, placed.transform))
        spec = newSpec
        onAction()
        edges = EditPicker.uniqueEdges(newSpec.triangles)
        selVerts = LinkedHashSet(); selFaces = LinkedHashSet()
        if (faces != null) {
            selFaces = LinkedHashSet(faces)
            selVerts = LinkedHashSet(MeshEdit.verticesOfFaces(newSpec, selFaces))
            mode = EditSelectMode.FACE
        }
        publish()
    }

    private fun size(s: MeshSpec): Float {
        var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
        var best = 0f
        for (a in 0..2) {
            lo = Float.MAX_VALUE; hi = -Float.MAX_VALUE
            for (i in 0 until s.vertexCount) { val v = s.positions[i * 3 + a]; if (v < lo) lo = v; if (v > hi) hi = v }
            best = max(best, hi - lo)
        }
        return best
    }

    private inline fun op(block: (MeshSpec) -> Unit) {
        val s = spec ?: return
        try { block(s) } catch (e: MeshOpException) { message(e.message ?: "edit failed") }
    }

    fun extrude() = op { s -> val r = MeshEdit.extrudeFaces(s, selFaces, size(s) * 0.15f); commit(r.spec, r.selectedFaces) }
    fun inset() = op { s -> val r = MeshEdit.insetFaces(s, selFaces, 0.25f); commit(r.spec, r.selectedFaces) }
    fun delete() = op { s ->
        commit(if (mode == EditSelectMode.FACE) MeshEdit.deleteFaces(s, selFaces) else MeshEdit.deleteVertices(s, selVerts))
    }
    fun merge() = op { s -> commit(MeshEdit.mergeVertices(s, selVerts)) }
    fun subdivide() = op { s -> val r = MeshEdit.subdivideFaces(s, selFaces); commit(r.spec, r.selectedFaces) }
    fun flip() = op { s -> commit(MeshEdit.flipFaces(s, selFaces)) }

    /** Scales the selection about its centre; the selection stays (indices do not change). */
    fun scale(factor: Float) = op { s ->
        val verts = LinkedHashSet(selVerts); val faces = LinkedHashSet(selFaces)
        commit(MeshEdit.scaleVertices(s, verts, factor))
        selVerts = verts; selFaces = faces
        publish()
    }

    fun invert() {
        val s = spec ?: return
        selVerts = LinkedHashSet((0 until s.vertexCount).filter { it !in selVerts })
        selFaces = LinkedHashSet(MeshEdit.facesOfVertices(s, selVerts))
        if (mode == EditSelectMode.FACE) {
            selFaces = LinkedHashSet((0 until s.triangleCount).filter { it !in selFaces })
            selVerts = LinkedHashSet(MeshEdit.verticesOfFaces(s, selFaces))
        }
        publish()
    }
}
