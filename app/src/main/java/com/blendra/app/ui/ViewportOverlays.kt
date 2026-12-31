package com.blendra.app.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.blendra.app.camera.CameraBasis
import com.blendra.app.camera.ScreenPoint
import com.blendra.app.gizmo.EditorTool
import com.blendra.app.transform.Vec3
import com.blendra.app.viewport.GizmoFrame
import kotlin.math.atan2
import kotlin.math.hypot

private val AxisColors = listOf(BlenderColors.AxisX, BlenderColors.AxisY, BlenderColors.AxisZ)

/** Top-left text like Blender's "User Perspective / Collection | Cube". */
@Composable
fun ViewportInfo(selectedName: String?, modifier: Modifier = Modifier) {
    // The viewport stays dark in every theme, so this text is always light.
    Column(modifier.widthIn(max = 280.dp)) {
        Text(LocalStrings.current.userPerspective, color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (selectedName != null) "${LocalStrings.current.collection} | $selectedName" else LocalStrings.current.collection,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Draws the Move / Rotate / Scale handles over the viewport. Touches pass through to the viewport. */
@Composable
fun GizmoOverlay(frame: GizmoFrame?) {
    Canvas(Modifier.fillMaxSize()) {
        if (frame == null) return@Canvas
        val layout = frame.layout
        val line = 2.5.dp.toPx()
        fun color(axis: Int) = if (axis == frame.activeAxis) BlenderColors.Orange else AxisColors[axis]
        when (frame.tool) {
            EditorTool.ROTATE -> for (axis in 0..2) {
                val pts = layout.rings[axis]
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                    close()
                }
                drawPath(path, color(axis).copy(alpha = 0.9f), style = Stroke(width = line, cap = StrokeCap.Round))
            }
            EditorTool.MOVE, EditorTool.SCALE -> for (axis in 0..2) {
                val tip = layout.tips[axis]
                val o = layout.origin
                drawLine(color(axis), Offset(o.x, o.y), Offset(tip.x, tip.y), line)
                if (frame.tool == EditorTool.MOVE) arrow(color(axis), o, tip, 12.dp.toPx())
                else drawRect(color(axis), Offset(tip.x - 5.dp.toPx(), tip.y - 5.dp.toPx()), Size(10.dp.toPx(), 10.dp.toPx()))
            }
            EditorTool.SELECT -> Unit
        }
        drawCircle(Color.White, 3.5.dp.toPx(), Offset(layout.origin.x, layout.origin.y))
    }
}

private fun DrawScope.arrow(color: Color, from: ScreenPoint, tip: ScreenPoint, len: Float) {
    val dx = tip.x - from.x; val dy = tip.y - from.y
    val n = hypot(dx, dy)
    if (n < 1f) return
    val ux = dx / n; val uy = dy / n
    val bx = tip.x - ux * len; val by = tip.y - uy * len
    val half = len * 0.45f
    drawPath(
        Path().apply {
            moveTo(tip.x + ux * len * 0.4f, tip.y + uy * len * 0.4f)
            lineTo(bx - uy * half, by + ux * half)
            lineTo(bx + uy * half, by - ux * half)
            close()
        },
        color,
    )
}

private class NavAxis(val axis: Int, val positive: Boolean, val vec: Vec3, val label: String)

private val NavAxes = listOf(
    NavAxis(0, true, Vec3(1f, 0f, 0f), "X"), NavAxis(0, false, Vec3(-1f, 0f, 0f), "-X"),
    NavAxis(1, true, Vec3(0f, 1f, 0f), "Y"), NavAxis(1, false, Vec3(0f, -1f, 0f), "-Y"),
    NavAxis(2, true, Vec3(0f, 0f, 1f), "Z"), NavAxis(2, false, Vec3(0f, 0f, -1f), "-Z"),
)

private fun dot(a: Vec3, b: Vec3) = a.x * b.x + a.y * b.y + a.z * b.z

/**
 * Blender-style navigation gizmo: shows the camera orientation; tapping an axis
 * circle turns the view to look along that axis. (Y is the up axis here, as in glTF.)
 */
@Composable
fun NavigationGizmo(basis: CameraBasis, onSnap: (yawDegrees: Float, pitchDegrees: Float) -> Unit, modifier: Modifier = Modifier) {
    val paint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER; color = android.graphics.Color.BLACK } }
    Canvas(
        modifier
            .size(84.dp)
            .pointerInput(basis) {
                detectTapGestures { tap ->
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = size.width * 0.34f
                    val candidates = NavAxes
                        .map { a -> a to Offset(c.x + dot(a.vec, basis.right) * r, c.y - dot(a.vec, basis.up) * r) }
                        .map { (a, p) -> a to hypot(p.x - tap.x, p.y - tap.y) }
                        .filter { (_, d) -> d <= 16.dp.toPx() }
                    val hit = candidates.minByOrNull { (_, d) -> d }?.first
                    if (hit == null) {
                        // Centre tap returns to the default view, as the tour promises.
                        if (hypot(c.x - tap.x, c.y - tap.y) <= 14.dp.toPx()) onSnap(0f, 0f)
                        return@detectTapGestures
                    }
                    val yaw = Math.toDegrees(atan2(-basis.right.z.toDouble(), basis.right.x.toDouble())).toFloat()
                    when (hit.label) {
                        "X" -> onSnap(90f, 0f)
                        "-X" -> onSnap(-90f, 0f)
                        "Y" -> onSnap(yaw, 85f)
                        "-Y" -> onSnap(yaw, -85f)
                        "Z" -> onSnap(0f, 0f)
                        else -> onSnap(180f, 0f)
                    }
                }
            },
    ) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.width * 0.34f
        drawCircle(Color.White.copy(alpha = 0.08f), size.width * 0.48f, c)
        paint.textSize = 10.dp.toPx()
        // Far axes first so near ones draw on top.
        for (a in NavAxes.sortedByDescending { dot(it.vec, basis.forward) }) {
            val p = Offset(c.x + dot(a.vec, basis.right) * r, c.y - dot(a.vec, basis.up) * r)
            val col = AxisColors[a.axis]
            if (a.positive) {
                drawLine(col, c, p, 2.dp.toPx())
                drawCircle(col, 8.dp.toPx(), p)
                drawIntoCanvas { it.nativeCanvas.drawText(a.label, p.x, p.y + 3.5.dp.toPx(), paint) }
            } else {
                drawCircle(col.copy(alpha = 0.45f), 6.dp.toPx(), p)
            }
        }
    }
}
