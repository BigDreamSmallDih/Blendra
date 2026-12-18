package com.blendra.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendra.app.modo.ModoSprite
import com.blendra.app.scene.ObjectKind
import com.blendra.app.viewport.RemoteActivity
import com.blendra.app.viewport.RemoteVerb
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ModoForm { BLOB, CUBE, SPHERE, CYLINDER }

private val CELL = 3.dp
private val ModoWidth = CELL * ModoSprite.columns
private val ModoHeight = CELL * ModoSprite.height
private val BodyFill = Color(0xFF17171A)
private val Ink = Color(0xFFFFFFFF)

/**
 * Modo, the mascot. He waits in the bottom-left corner. When an AI changes the scene through MCP he walks to the
 * object it touched, turns into the shape being made (cube, sphere, cylinder) and goes home when the work stops.
 */
@Composable
fun ModoOverlay(events: Channel<RemoteActivity>, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val dens = LocalDensity.current
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val bodyW = with(dens) { ModoWidth.toPx() }
        val bodyH = with(dens) { ModoHeight.toPx() }
        val margin = with(dens) { 12.dp.toPx() }
        val home = Offset(margin, h - bodyH - margin)

        val pos = remember { Animatable(home, Offset.VectorConverter) }
        val morph = remember { Animatable(1f) }
        var form by remember { mutableStateOf(ModoForm.BLOB) }
        var label by remember { mutableStateOf<String?>(null) }
        var working by remember { mutableStateOf(false) }
        var facing by remember { mutableStateOf(1f) }
        var stamp by remember { mutableIntStateOf(0) }

        // Stay in the corner while idle, also after the size changes.
        androidx.compose.runtime.LaunchedEffect(w, h) { if (!working) pos.snapTo(home) }

        // Go home 4 seconds after the last thing the AI did.
        androidx.compose.runtime.LaunchedEffect(stamp) {
            if (stamp == 0) return@LaunchedEffect
            delay(4_000)
            working = false
            label = null
            facing = if (home.x < pos.value.x) -1f else 1f
            pos.animateTo(home, spring(stiffness = Spring.StiffnessLow))
        }

        androidx.compose.runtime.LaunchedEffect(Unit) {
            for (ev in events) {
                working = true
                stamp++
                label = when (ev.verb) {
                    RemoteVerb.CREATE -> ev.name?.let { s.modoCreatingNamed(it) } ?: s.modoCreating
                    RemoteVerb.MOVE -> s.modoMoving
                    RemoteVerb.PAINT -> s.modoPainting
                    RemoteVerb.DELETE -> s.modoDeleting
                    RemoteVerb.OTHER -> s.modoWorking
                }
                val shape = when (ev.kind) {
                    ObjectKind.CUBE -> ModoForm.CUBE
                    ObjectKind.SPHERE -> ModoForm.SPHERE
                    ObjectKind.CYLINDER -> ModoForm.CYLINDER
                    null -> ModoForm.BLOB
                }
                if (ev.verb == RemoteVerb.CREATE && shape != ModoForm.BLOB) {
                    launch {
                        morph.animateTo(0f, tween(90)); form = shape; morph.animateTo(1f, tween(120))
                        delay(800)
                        morph.animateTo(0f, tween(90)); form = ModoForm.BLOB; morph.animateTo(1f, tween(120))
                    }
                }
                val x = ev.screenX
                val y = ev.screenY
                if (x != null && y != null) {
                    // Stand just above the object, kept inside the view.
                    val target = Offset(
                        (x - bodyW / 2).coerceIn(0f, (w - bodyW).coerceAtLeast(0f)),
                        (y - bodyH * 1.1f).coerceIn(0f, (h - bodyH).coerceAtLeast(0f)),
                    )
                    facing = if (target.x >= pos.value.x) 1f else -1f
                    pos.animateTo(target, spring(stiffness = Spring.StiffnessMediumLow))
                }
                delay(260) // a short pause so a batch of objects is visible as a walk
            }
        }

        val bob = rememberInfiniteTransition(label = "modo-bob")
        val phase by bob.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(if (working) 450 else 1500, easing = LinearEasing), RepeatMode.Restart),
            label = "phase",
        )
        val wave = sin(phase * 2 * PI).toFloat()
        val moving = pos.isRunning

        Column(
            Modifier.offset { IntOffset(pos.value.x.roundToInt(), pos.value.y.roundToInt()) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            label?.let {
                Text(
                    it,
                    color = Color.White,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(bottom = 3.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xCC17171A))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Canvas(
                Modifier
                    .size(ModoWidth, ModoHeight)
                    .graphicsLayer {
                        // Squash and stretch, lean into the walking direction, little hop while working.
                        scaleX = morph.value * (1f + 0.04f * wave) * (if (moving) 1.06f else 1f)
                        scaleY = morph.value * (1f - 0.04f * wave) * (if (moving) 0.94f else 1f)
                        rotationZ = if (moving) 8f * facing else 0f
                        translationY = if (working && !moving) -3f * dens.density * (wave * 0.5f + 0.5f) else 0f
                    },
            ) {
                when (form) {
                    ModoForm.BLOB -> drawBlob(CELL.toPx(), wiggle = if (working) phase else 0f)
                    else -> drawShape(form)
                }
                if (working && !moving) drawSparkles(phase)
            }
        }
    }
}

private fun DrawScope.drawBlob(cell: Float, wiggle: Float) {
    for ((c, r) in ModoSprite.fillCells) drawRect(BodyFill, Offset(c * cell, r * cell), Size(cell, cell))
    // Legs shuffle one cell sideways in turns while working.
    val shift = if (wiggle > 0.5f) cell else 0f
    for (r in 0 until ModoSprite.height) for (c in 0 until ModoSprite.columns) {
        if (!ModoSprite.isWhite(c, r)) continue
        val isLeg = r >= 12
        val dx = if (isLeg && (c / 4) % 2 == 0) shift else 0f
        drawRect(Ink, Offset(c * cell + dx, r * cell), Size(cell + 0.5f, cell + 0.5f))
    }
}

/** Modo as the 3D shape he is making: a simple outline with the same two eyes. */
private fun DrawScope.drawShape(form: ModoForm) {
    val stroke = Stroke(width = 3.dp.toPx())
    val pad = 4.dp.toPx()
    val w = size.width
    val h = size.height
    when (form) {
        ModoForm.CUBE -> {
            val side = h - 2 * pad
            val left = (w - side) / 2
            drawRect(BodyFill, Offset(left, pad), Size(side, side))
            drawRect(Ink, Offset(left, pad), Size(side, side), style = stroke)
        }
        ModoForm.SPHERE -> {
            val d = h - 2 * pad
            drawCircle(BodyFill, d / 2, Offset(w / 2, h / 2))
            drawCircle(Ink, d / 2, Offset(w / 2, h / 2), style = stroke)
        }
        ModoForm.CYLINDER -> {
            val cw = w * 0.62f
            val left = (w - cw) / 2
            val r = androidx.compose.ui.geometry.CornerRadius(cw / 2, cw / 2)
            drawRoundRect(BodyFill, Offset(left, pad), Size(cw, h - 2 * pad), r)
            drawRoundRect(Ink, Offset(left, pad), Size(cw, h - 2 * pad), r, style = stroke)
        }
        ModoForm.BLOB -> Unit
    }
    val eyeW = 3.dp.toPx()
    val eyeH = h * 0.26f
    for (x in listOf(w * 0.38f, w * 0.62f)) drawRect(Ink, Offset(x - eyeW / 2, h * 0.34f), Size(eyeW, eyeH))
}

private fun DrawScope.drawSparkles(phase: Float) {
    val c = Ink.copy(alpha = if (phase > 0.5f) 1f else 0.25f)
    val d = 3.dp.toPx()
    drawRect(c, Offset(size.width * 0.05f, -d * 1.5f), Size(d, d))
    drawRect(c.copy(alpha = if (phase > 0.5f) 0.25f else 1f), Offset(size.width * 0.9f, -d * 3f), Size(d, d))
    drawRect(c, Offset(size.width * 0.5f, -d * 4f), Size(d, d))
}
