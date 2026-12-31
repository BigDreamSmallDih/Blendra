package com.blendra.app.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendra.app.viewport.EditOverlay
import com.blendra.app.viewport.EditSelectMode
import com.blendra.app.viewport.EditState

class EditText(
    val editMode: String, val exitEditMode: String, val convertToMesh: String,
    val vertex: String, val edge: String, val face: String, val grab: String,
    val extrude: String, val inset: String, val delete: String, val merge: String, val all: String, val none: String,
    val selected: String,
    val subdivide: String, val flip: String, val scaleUp: String, val scaleDown: String, val invert: String,
)

private val EnglishEdit = EditText(
    "Edit Mode", "Exit Edit Mode", "Convert to Mesh", "Vertex", "Edge", "Face", "Grab",
    "Extrude", "Inset", "Delete", "Merge", "All", "None", "selected",
    "Subdivide", "Flip", "Scale +", "Scale −", "Invert",
)
private val IndonesianEdit = EditText(
    "Mode Edit", "Keluar Mode Edit", "Ubah ke Mesh", "Vertex", "Edge", "Face", "Geser",
    "Extrude", "Inset", "Hapus", "Gabung", "Semua", "Tidak", "terpilih",
    "Bagi", "Balik", "Besar +", "Kecil −", "Balik pilihan",
)

fun editTextFor(s: Strings): EditText = if (s === IndonesianStrings) IndonesianEdit else EnglishEdit

private val OrangeLine = Color(0xFFFF9D26)

/** Draws the mesh as x-ray vertices, edges and selected faces over the 3D view while Edit Mode is on. */
@Composable
fun EditOverlayCanvas(overlay: EditOverlay?) {
    if (overlay == null) return
    val density = LocalDensity.current.density
    Canvas(Modifier.fillMaxSize()) {
        val o = overlay
        // Selected faces, filled.
        if (o.selectedTriangles.isNotEmpty()) {
            val path = Path()
            for (f in 0 until o.selectedTriangles.size / 3) {
                val a = o.selectedTriangles[f * 3]; val b = o.selectedTriangles[f * 3 + 1]; val c = o.selectedTriangles[f * 3 + 2]
                if (!o.ok[a] || !o.ok[b] || !o.ok[c]) continue
                path.moveTo(o.xs[a], o.ys[a]); path.lineTo(o.xs[b], o.ys[b]); path.lineTo(o.xs[c], o.ys[c]); path.close()
            }
            drawPath(path, OrangeLine.copy(alpha = 0.28f))
        }
        val plain = FloatArray(o.edges.size * 2)
        val hot = FloatArray(o.edges.size * 2)
        var np = 0; var nh = 0
        for (e in 0 until o.edges.size / 2) {
            val a = o.edges[e * 2]; val b = o.edges[e * 2 + 1]
            if (!o.ok[a] || !o.ok[b]) continue
            val arr = if (o.vertexSelected[a] && o.vertexSelected[b]) hot else plain
            val n = if (arr === hot) nh else np
            arr[n] = o.xs[a]; arr[n + 1] = o.ys[a]; arr[n + 2] = o.xs[b]; arr[n + 3] = o.ys[b]
            if (arr === hot) nh += 4 else np += 4
        }
        val pts = FloatArray(o.xs.size * 2)
        val sel = FloatArray(o.xs.size * 2)
        var nv = 0; var ns = 0
        for (i in o.xs.indices) {
            if (!o.ok[i]) continue
            if (o.vertexSelected[i]) { sel[ns++] = o.xs[i]; sel[ns++] = o.ys[i] } else { pts[nv++] = o.xs[i]; pts[nv++] = o.ys[i] }
        }
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            val line = Paint().apply { isAntiAlias = true; strokeWidth = 1f * density; color = 0x99C8C8D0.toInt() }
            n.drawLines(plain, 0, np, line)
            line.strokeWidth = 2.2f * density; line.color = OrangeLine.toArgb()
            n.drawLines(hot, 0, nh, line)
            val dot = Paint().apply { isAntiAlias = true; strokeCap = Paint.Cap.ROUND; strokeWidth = 5f * density; color = 0xFF202024.toInt() }
            n.drawPoints(pts, 0, nv, dot)
            dot.strokeWidth = 3.2f * density; dot.color = 0xFFE8E8F0.toInt()
            n.drawPoints(pts, 0, nv, dot)
            dot.strokeWidth = 8f * density; dot.color = OrangeLine.toArgb()
            n.drawPoints(sel, 0, ns, dot)
        }
    }
}

/** Bottom bar with the Edit Mode tools. */
@Composable
fun EditBar(
    state: EditState,
    t: EditText,
    onMode: (EditSelectMode) -> Unit,
    onGrab: () -> Unit,
    onExtrude: () -> Unit,
    onInset: () -> Unit,
    onDelete: () -> Unit,
    onMerge: () -> Unit,
    onAll: () -> Unit,
    onNone: () -> Unit,
    onExit: () -> Unit,
    onSubdivide: () -> Unit,
    onFlip: () -> Unit,
    onScaleUp: () -> Unit,
    onScaleDown: () -> Unit,
    onInvert: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).background(BlenderColors.Panel).horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Chip(t.vertex, state.mode == EditSelectMode.VERTEX) { onMode(EditSelectMode.VERTEX) }
        Chip(t.edge, state.mode == EditSelectMode.EDGE) { onMode(EditSelectMode.EDGE) }
        Chip(t.face, state.mode == EditSelectMode.FACE) { onMode(EditSelectMode.FACE) }
        Chip(t.grab, state.grab) { onGrab() }
        Chip(t.extrude, false, state.faces > 0) { onExtrude() }
        Chip(t.inset, false, state.faces > 0) { onInset() }
        Chip(t.subdivide, false, state.faces > 0) { onSubdivide() }
        Chip(t.flip, false, state.faces > 0) { onFlip() }
        Chip(t.scaleUp, false, state.vertices > 0) { onScaleUp() }
        Chip(t.scaleDown, false, state.vertices > 0) { onScaleDown() }
        Chip(t.merge, false, state.vertices > 1) { onMerge() }
        Chip(t.delete, false, state.vertices > 0 || state.faces > 0) { onDelete() }
        Chip(t.all, false) { onAll() }
        Chip(t.none, false) { onNone() }
        Chip(t.invert, false) { onInvert() }
        Text("${state.vertices}v ${state.faces}f ${t.selected}", color = BlenderColors.TextDim, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 4.dp))
        Chip(t.exitEditMode, false) { onExit() }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        label,
        color = if (on) BlenderColors.OnAccent else if (enabled) BlenderColors.Text else BlenderColors.TextDim,
        fontSize = 12.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (on) BlenderColors.Accent else BlenderColors.Field)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp),
    )
}

class BlenText(val editing: String, val tips: List<String>)

private val EnglishBlen = BlenText(
    "Blen is editing the mesh",
    listOf(
        "Tap a point, edge or face to select it. Tap again to deselect.",
        "Turn on Grab, then drag to move what you selected.",
        "Extrude pulls a face out. Inset makes a smaller face inside it.",
        "Subdivide cuts faces into smaller ones, so you can shape more detail.",
        "Made a mistake? Undo is always at the top right.",
    ),
)
private val IndonesianBlen = BlenText(
    "Blen sedang mengedit mesh",
    listOf(
        "Ketuk titik, sisi, atau muka untuk memilih. Ketuk lagi untuk batal.",
        "Nyalakan Geser, lalu seret untuk memindahkan yang kamu pilih.",
        "Extrude menarik muka keluar. Inset membuat muka lebih kecil di dalamnya.",
        "Bagi memotong muka jadi lebih kecil, supaya detailnya bisa dibentuk.",
        "Salah? Undo selalu ada di kanan atas.",
    ),
)

fun blenTextFor(s: Strings): BlenText = if (s === IndonesianStrings) IndonesianBlen else EnglishBlen
