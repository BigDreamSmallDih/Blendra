package com.blendra.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class IconKind { SELECT, MOVE, ROTATE, SCALE, EYE, EYE_OFF, CUBE, SPHERE, CYLINDER, PANEL, UNDO, REDO }

/** Small vector icons drawn with Canvas (no icon library needed). */
@Composable
fun BlenderIcon(kind: IconKind, color: Color, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { draw(kind, color) }
}

private fun DrawScope.draw(kind: IconKind, color: Color) {
    val s = size.minDimension
    val w = s * 0.09f
    val stroke = Stroke(width = w, cap = StrokeCap.Round)
    fun p(x: Float, y: Float) = Offset(x * s, y * s)
    when (kind) {
        IconKind.SELECT -> drawPath(
            Path().apply {
                moveTo(p(0.25f, 0.12f).x, p(0.25f, 0.12f).y)
                lineTo(p(0.25f, 0.82f).x, p(0.25f, 0.82f).y)
                lineTo(p(0.43f, 0.66f).x, p(0.43f, 0.66f).y)
                lineTo(p(0.56f, 0.92f).x, p(0.56f, 0.92f).y)
                lineTo(p(0.67f, 0.86f).x, p(0.67f, 0.86f).y)
                lineTo(p(0.55f, 0.61f).x, p(0.55f, 0.61f).y)
                lineTo(p(0.78f, 0.59f).x, p(0.78f, 0.59f).y)
                close()
            },
            color,
        )
        IconKind.MOVE -> {
            drawLine(color, p(0.5f, 0.12f), p(0.5f, 0.88f), w)
            drawLine(color, p(0.12f, 0.5f), p(0.88f, 0.5f), w)
            arrowHead(color, p(0.5f, 0.08f), 0f, -1f, s * 0.14f)
            arrowHead(color, p(0.5f, 0.92f), 0f, 1f, s * 0.14f)
            arrowHead(color, p(0.08f, 0.5f), -1f, 0f, s * 0.14f)
            arrowHead(color, p(0.92f, 0.5f), 1f, 0f, s * 0.14f)
        }
        IconKind.ROTATE -> {
            drawArc(
                color, startAngle = -40f, sweepAngle = 280f, useCenter = false,
                topLeft = p(0.16f, 0.16f), size = Size(s * 0.68f, s * 0.68f), style = stroke,
            )
            arrowHead(color, p(0.80f, 0.27f), 1f, 1f, s * 0.15f)
        }
        IconKind.SCALE -> {
            drawRect(color, p(0.14f, 0.38f), Size(s * 0.48f, s * 0.48f), style = stroke)
            drawLine(color, p(0.40f, 0.60f), p(0.84f, 0.16f), w)
            arrowHead(color, p(0.88f, 0.12f), 1f, -1f, s * 0.16f)
        }
        IconKind.EYE -> {
            drawOval(color, p(0.08f, 0.28f), Size(s * 0.84f, s * 0.44f), style = stroke)
            drawCircle(color, s * 0.11f, p(0.5f, 0.5f))
        }
        IconKind.EYE_OFF -> {
            drawOval(color.copy(alpha = 0.5f), p(0.08f, 0.28f), Size(s * 0.84f, s * 0.44f), style = stroke)
            drawLine(color.copy(alpha = 0.7f), p(0.15f, 0.85f), p(0.85f, 0.15f), w)
        }
        IconKind.CUBE -> {
            drawRect(color, p(0.2f, 0.3f), Size(s * 0.5f, s * 0.5f), style = stroke)
            drawLine(color, p(0.2f, 0.3f), p(0.38f, 0.14f), w)
            drawLine(color, p(0.7f, 0.3f), p(0.88f, 0.14f), w)
            drawLine(color, p(0.38f, 0.14f), p(0.88f, 0.14f), w)
            drawLine(color, p(0.88f, 0.14f), p(0.88f, 0.64f), w)
            drawLine(color, p(0.7f, 0.8f), p(0.88f, 0.64f), w)
        }
        IconKind.SPHERE -> {
            drawCircle(color, s * 0.38f, p(0.5f, 0.5f), style = stroke)
            drawOval(color, p(0.12f, 0.36f), Size(s * 0.76f, s * 0.28f), style = Stroke(width = w * 0.7f))
        }
        IconKind.CYLINDER -> {
            drawOval(color, p(0.22f, 0.12f), Size(s * 0.56f, s * 0.2f), style = stroke)
            drawLine(color, p(0.22f, 0.22f), p(0.22f, 0.78f), w)
            drawLine(color, p(0.78f, 0.22f), p(0.78f, 0.78f), w)
            drawArc(color, 0f, 180f, false, p(0.22f, 0.68f), Size(s * 0.56f, s * 0.2f), style = stroke)
        }
        IconKind.UNDO, IconKind.REDO -> {
            val d = if (kind == IconKind.UNDO) 1f else -1f
            fun q(x: Float, y: Float) = p(0.5f + (x - 0.5f) * d, y)
            drawArc(color, 200f, 250f, false, p(0.22f, 0.3f), Size(s * 0.56f, s * 0.46f), style = stroke)
            arrowHead(color, q(0.2f, 0.4f), -0.8f * d, 0.6f, s * 0.22f)
        }
        IconKind.PANEL -> {
            drawRect(color, p(0.12f, 0.18f), Size(s * 0.76f, s * 0.64f), style = stroke)
            drawLine(color, p(0.6f, 0.18f), p(0.6f, 0.82f), w)
        }
    }
}

private fun DrawScope.arrowHead(color: Color, tip: Offset, dx: Float, dy: Float, len: Float) {
    val n = kotlin.math.hypot(dx, dy)
    val ux = dx / n; val uy = dy / n
    val bx = tip.x - ux * len; val by = tip.y - uy * len
    val half = len * 0.55f
    drawPath(
        Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(bx - uy * half, by + ux * half)
            lineTo(bx + uy * half, by - ux * half)
            close()
        },
        color,
    )
}
