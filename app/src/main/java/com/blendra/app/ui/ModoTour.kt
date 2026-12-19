package com.blendra.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendra.app.modo.ModoSprite
import kotlin.math.roundToInt

/** Where the real buttons are on screen, so the tour can point at them. */
class TourTargets {
    val rects = mutableStateMapOf<String, Rect>()
}

fun Modifier.tourTarget(targets: TourTargets, key: String): Modifier =
    this.onGloballyPositioned { targets.rects[key] = it.boundsInRoot() }

class TourStep(val target: String, val title: String, val body: String)

/** Keys of every place the tour can point at; each one must be registered with [tourTarget] in the editor. */
val TourKeys = listOf("file", "add", "tools", "viewport", "gizmo", "side", "undo", "mcp", "panel")

fun tourLabel(s: Strings): String = if (s === IndonesianStrings) "Tur bareng Modo" else "Tour with Modo"

fun tourSteps(s: Strings): List<TourStep> = if (s === IndonesianStrings) listOf(
    TourStep("file", "Menu File", "Halo, aku Modo! Di sini kamu buka dan simpan project, ekspor model GLB, ganti tema, dan kembali ke menu awal."),
    TourStep("add", "Tambah bentuk", "Ketuk Add untuk memasang kubus, bola, silinder, kerucut, torus, kapsul, bidang, atau baji ke scene."),
    TourStep("tools", "Alat di kiri", "Dari atas: Select untuk memilih, Move untuk menggeser, Rotate untuk memutar, Scale untuk mengubah ukuran. Alat yang aktif berwarna aksen."),
    TourStep("viewport", "Viewport 3D", "Geser satu jari untuk memutar kamera, dua jari untuk menggeser dan zoom. Ketuk benda untuk memilihnya, lalu tarik panah gizmo."),
    TourStep("gizmo", "Gizmo sumbu", "Ketuk huruf X, Y, atau Z untuk melihat dari depan, samping, atau atas. Ketuk bagian tengah untuk kembali ke sudut biasa."),
    TourStep("side", "Daftar objek dan properti", "Di sini ada daftar objek, ikon mata untuk sembunyikan, warna, kekasaran, logam, dan angka posisi, rotasi, skala. Ketuk angka untuk mengetik nilai."),
    TourStep("undo", "Undo dan Redo", "Salah langkah? Ketuk panah ini. Semua perubahan, termasuk yang dibuat AI, bisa dibatalkan."),
    TourStep("mcp", "Sambungkan AI", "Ketuk MCP, isi alamat dan token, lalu tambahkan alamat yang sama sebagai konektor di Claude. Kalau tersambung, aku muncul dan mengerjakan apa yang AI minta."),
    TourStep("panel", "Panel kanan", "Mau layar 3D lebih luas? Ketuk ikon ini untuk menyembunyikan atau menampilkan panel kanan. Selamat berkarya!"),
) else listOf(
    TourStep("file", "File menu", "Hi, I'm Modo! Here you open and save projects, export a GLB model, change the theme, and go back to the start menu."),
    TourStep("add", "Add shapes", "Tap Add to put a cube, sphere, cylinder, cone, torus, capsule, plane or wedge into the scene."),
    TourStep("tools", "Tools on the left", "From the top: Select picks, Move slides, Rotate turns, Scale resizes. The active tool is shown in the accent colour."),
    TourStep("viewport", "The 3D viewport", "Drag with one finger to orbit the camera, with two fingers to pan and zoom. Tap an object to select it, then drag a gizmo arrow."),
    TourStep("gizmo", "Axis gizmo", "Tap X, Y or Z to look from the front, side or top. Tap the middle to go back to the usual angle."),
    TourStep("side", "Objects and properties", "Here are the object list, the eye icon to hide things, colour, roughness, metal, and the position, rotation and scale numbers. Tap a number to type a value."),
    TourStep("undo", "Undo and Redo", "Made a mistake? Tap these arrows. Every change, including the ones the AI makes, can be undone."),
    TourStep("mcp", "Connect an AI", "Tap MCP, enter the address and token, then add the same address as a connector in Claude. Once it connects I show up and work on whatever the AI asks for."),
    TourStep("panel", "The right panel", "Want a bigger 3D view? Tap this icon to hide or show the right panel. Happy building!"),
)

/**
 * Dimmed screen with a hole around the real button being explained, and Modo with a speech bubble next to it.
 * Steps whose target is not on screen (for example the side panel when it is hidden) are skipped.
 */
@Composable
fun ModoTour(targets: TourTargets, onClose: () -> Unit) {
    val s = LocalStrings.current
    val h = homeTextFor(s)
    val all = remember(s) { tourSteps(s) }
    val steps = all.filter { targets.rects[it.target] != null }.ifEmpty { all }
    var index by remember { mutableIntStateOf(0) }
    val step = steps[index.coerceIn(0, steps.lastIndex)]
    val rect = targets.rects[step.target]
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenW = with(density) { config.screenWidthDp.dp.toPx() }
    val screenH = with(density) { config.screenHeightDp.dp.toPx() }
    val bubbleW = with(density) { 300.dp.toPx() }
    val bubbleH = with(density) { 150.dp.toPx() }
    val gap = with(density) { 12.dp.toPx() }
    val pad = with(density) { 4.dp.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.62f))
            if (rect != null) {
                val r = rect.inflate(pad)
                drawRoundRect(Color.Transparent, r.topLeft, r.size, CornerRadius(10.dp.toPx()), blendMode = BlendMode.Clear)
                drawRoundRect(BlenderColors.Accent, r.topLeft, r.size, CornerRadius(10.dp.toPx()), style = Stroke(2.dp.toPx()))
            }
        }
        // The bubble goes beside the highlighted area: below it for things at the top, otherwise on the side with more room.
        val x: Float
        val y: Float
        if (rect == null) {
            x = (screenW - bubbleW) / 2f; y = (screenH - bubbleH) / 2f
        } else if (rect.bottom + gap + bubbleH < screenH && rect.height < screenH * 0.5f && rect.top < screenH * 0.4f) {
            x = (rect.center.x - bubbleW / 2f).coerceIn(gap, screenW - bubbleW - gap); y = rect.bottom + gap + pad
        } else if (rect.left > screenW - rect.right) {
            x = (rect.left - bubbleW - gap - pad).coerceAtLeast(gap); y = (rect.center.y - bubbleH / 2f).coerceIn(gap, screenH - bubbleH - gap)
        } else {
            x = (rect.right + gap + pad).coerceAtMost(screenW - bubbleW - gap); y = (rect.center.y - bubbleH / 2f).coerceIn(gap, screenH - bubbleH - gap)
        }
        Row(
            Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.width(300.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, BlenderColors.Border, RoundedCornerShape(12.dp))
                    .background(BlenderColors.Header)
                    .padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ModoFace(Modifier.size(30.dp, 26.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(step.title, color = BlenderColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("${index + 1} ${h.stepOf} ${steps.size}", color = BlenderColors.TextDim, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(step.body, color = BlenderColors.Text, fontSize = 12.sp, lineHeight = 17.sp)
                Spacer(Modifier.height(4.dp))
                Row(Modifier.width(276.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClose) { Text(h.skip, color = BlenderColors.TextDim, fontSize = 12.sp) }
                    if (index > 0) TextButton(onClick = { index-- }) { Text(h.back, fontSize = 12.sp) }
                    TextButton(onClick = { if (index >= steps.lastIndex) onClose() else index++ }) {
                        Text(if (index >= steps.lastIndex) h.done else h.next, color = BlenderColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Modo's pixel sprite as a small icon (white outline, soft white body). */
@Composable
fun ModoFace(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val cell = minOf(size.width / ModoSprite.columns, size.height / ModoSprite.height)
        val dx = (size.width - cell * ModoSprite.columns) / 2f
        val dy = (size.height - cell * ModoSprite.height) / 2f
        for (r in 0 until ModoSprite.height) for (c in 0 until ModoSprite.columns) {
            val color = when {
                ModoSprite.isWhite(c, r) -> Color.White
                (c to r) in ModoSprite.fillCells -> Color.White.copy(alpha = 0.18f)
                else -> null
            } ?: continue
            drawRect(color, Offset(dx + c * cell, dy + r * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}
