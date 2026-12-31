package com.blendra.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.scene.SceneObject
import com.blendra.app.transform.TransformEditor
import com.blendra.app.transform.TransformMode
import com.blendra.app.viewport.SceneSnapshot
import java.util.Locale

/** Right panel: outliner on top, properties of the active object below. */
@Composable
fun SidePanel(
    scene: SceneSnapshot,
    onSelect: (Int) -> Unit,
    onToggleVisible: (id: Int, visible: Boolean) -> Unit,
    onRename: (id: Int, name: String) -> Unit,
    onStep: (mode: TransformMode, axis: Int, direction: Int) -> Unit,
    onEdit: (mode: TransformMode, axis: Int) -> Unit,
    onMaterial: (id: Int, material: ObjectMaterial) -> Unit,
) {
    Column(
        Modifier
            .padding(6.dp)
            .width(216.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(BlenderColors.Panel)
            .border(1.dp, BlenderColors.Border, RoundedCornerShape(16.dp)),
    ) {
        Outliner(scene, onSelect, onToggleVisible)
        Box(Modifier.fillMaxWidth().height(1.dp).background(BlenderColors.Border))
        val selected = scene.selected
        if (selected == null) {
            Text(LocalStrings.current.noActiveObject, color = BlenderColors.TextDim, fontSize = 12.sp, modifier = Modifier.padding(10.dp))
        } else {
            Properties(selected, onRename, onStep, onEdit, onMaterial)
        }
    }
}

@Composable
private fun Outliner(scene: SceneSnapshot, onSelect: (Int) -> Unit, onToggleVisible: (Int, Boolean) -> Unit) {
    val s = LocalStrings.current
    Column(Modifier.fillMaxWidth().background(BlenderColors.PanelAlt)) {
        Text(LocalStrings.current.sceneCollection, color = BlenderColors.Text, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 2.dp))
        Text(LocalStrings.current.collection, color = BlenderColors.TextDim, fontSize = 11.sp, modifier = Modifier.padding(start = 20.dp, bottom = 2.dp))
        if (scene.objects.isEmpty()) {
            Text(s.emptyScene, color = BlenderColors.TextDim, fontSize = 11.sp, modifier = Modifier.padding(start = 20.dp, end = 8.dp, bottom = 6.dp))
        }
        LazyColumn(Modifier.heightIn(max = 96.dp)) {
            items(scene.objects, key = { it.id }) { obj ->
                val isSelected = obj.id == scene.selectedId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) BlenderColors.Selected else BlenderColors.PanelAlt)
                        .semantics { role = Role.Button; selected = isSelected; contentDescription = obj.name }
                        .clickable { onSelect(obj.id) }
                        .padding(start = 24.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BlenderIcon(kindIcon(obj), BlenderColors.Orange, 14.dp)
                    Text(
                        obj.name,
                        color = if (obj.visible) BlenderColors.Text else BlenderColors.TextDim,
                        fontSize = 12.sp,
                        maxLines = 1,
                        modifier = Modifier.weight(1f).padding(start = 6.dp),
                    )
                    Box(Modifier.size(32.dp).semantics { role = Role.Button; contentDescription = if (obj.visible) s.hideObject else s.showObject }.clickable { onToggleVisible(obj.id, !obj.visible) }, contentAlignment = Alignment.Center) {
                        BlenderIcon(if (obj.visible) IconKind.EYE else IconKind.EYE_OFF, BlenderColors.Text, 14.dp)
                    }
                }
            }
        }
    }
}

private fun kindIcon(obj: SceneObject) = when (obj.kind) {
    ObjectKind.CUBE -> IconKind.CUBE
    ObjectKind.SPHERE -> IconKind.SPHERE
    ObjectKind.CYLINDER, ObjectKind.CAPSULE, ObjectKind.CONE -> IconKind.CYLINDER
    ObjectKind.TORUS -> IconKind.SPHERE
    ObjectKind.PLANE, ObjectKind.WEDGE, ObjectKind.MESH -> IconKind.CUBE
}

@Composable
private fun Properties(
    obj: SceneObject,
    onRename: (Int, String) -> Unit,
    onStep: (TransformMode, Int, Int) -> Unit,
    onEdit: (TransformMode, Int) -> Unit,
    onMaterial: (Int, ObjectMaterial) -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(8.dp)) {
        var name by remember(obj.id) { mutableStateOf(obj.name) }
        // Refresh the field when the name changes from outside (undo/redo).
        LaunchedEffect(obj.name) { if (obj.name != name.trim()) name = obj.name }
        BasicTextField(
            value = name,
            onValueChange = { name = it; onRename(obj.id, it) },
            singleLine = true,
            textStyle = TextStyle(color = BlenderColors.Text, fontSize = 12.sp),
            cursorBrush = SolidColor(BlenderColors.Text),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(3.dp))
                .background(BlenderColors.PanelAlt)
                .padding(horizontal = 8.dp, vertical = 5.dp),
        )
        MaterialSection(obj.material) { onMaterial(obj.id, it) }
        TransformMode.values().forEach { mode ->
            Text(fieldTitle(mode, LocalStrings.current), color = BlenderColors.TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
            for (axis in 0..2) {
                Row(Modifier.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("XYZ"[axis].toString(), color = BlenderColors.TextDim, fontSize = 11.sp, modifier = Modifier.width(16.dp))
                    NumberField(
                        text = format(TransformEditor.value(obj.transform, mode, axis), mode),
                        onMinus = { onStep(mode, axis, -1) },
                        onPlus = { onStep(mode, axis, +1) },
                        onEdit = { onEdit(mode, axis) },
                    )
                }
            }
        }
    }
}

private val PALETTE = listOf(
    "#E53935", "#FB8C00", "#FDD835", "#43A047", "#00ACC1", "#1E88E5",
    "#8E24AA", "#EC407A", "#6D4C41", "#FFFFFF", "#9E9E9E", "#212121",
)

/** Colour swatches plus roughness and metallic steppers. */
@Composable
private fun MaterialSection(material: ObjectMaterial, onChange: (ObjectMaterial) -> Unit) {
    Text(LocalStrings.current.material, color = BlenderColors.TextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
    val current = material.hex()
    PALETTE.chunked(6).forEach { row ->
        Row(Modifier.padding(bottom = 4.dp)) {
            row.forEach { hex ->
                val rgb = ObjectMaterial.parseHex(hex)!!
                Box(
                    Modifier
                        .padding(end = 4.dp)
                        .size(30.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(rgb[0], rgb[1], rgb[2]))
                        .border(if (hex == current) 2.dp else 1.dp, if (hex == current) BlenderColors.Text else BlenderColors.Border, RoundedCornerShape(4.dp))
                        .semantics { role = Role.RadioButton; selected = hex == current; contentDescription = hex }
                        .clickable { material.withColor(hex)?.let(onChange) },
                )
            }
        }
    }
    Text(current, color = BlenderColors.TextDim, fontSize = 11.sp, modifier = Modifier.padding(bottom = 4.dp))
    fun step(v: Float, dir: Int) = (Math.round((v + dir * 0.1f) * 10f) / 10f).coerceIn(0f, 1f)
    Row(Modifier.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(LocalStrings.current.rough, color = BlenderColors.TextDim, fontSize = 11.sp, modifier = Modifier.width(44.dp))
        NumberField(
            text = String.format(Locale.US, "%.1f", material.roughness),
            onMinus = { onChange(material.copy(roughness = step(material.roughness, -1))) },
            onPlus = { onChange(material.copy(roughness = step(material.roughness, +1))) },
        )
    }
    Row(Modifier.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(LocalStrings.current.metal, color = BlenderColors.TextDim, fontSize = 11.sp, modifier = Modifier.width(44.dp))
        NumberField(
            text = String.format(Locale.US, "%.1f", material.metallic),
            onMinus = { onChange(material.copy(metallic = step(material.metallic, -1))) },
            onPlus = { onChange(material.copy(metallic = step(material.metallic, +1))) },
        )
    }
}

/** Blender-style number field: ‹ value › with the value tappable for typing an exact number. */
@Composable
private fun NumberField(text: String, onMinus: () -> Unit, onPlus: () -> Unit, onEdit: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(3.dp)).background(BlenderColors.Field),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(28.dp).fillMaxHeight().clickable(onClick = onMinus), contentAlignment = Alignment.Center) {
            Text("‹", color = BlenderColors.Text, fontSize = 15.sp)
        }
        Box(Modifier.weight(1f).fillMaxHeight().then(if (onEdit != null) Modifier.clickable(onClick = onEdit) else Modifier), contentAlignment = Alignment.Center) {
            Text(text, color = BlenderColors.Text, fontSize = 12.sp, maxLines = 1)
        }
        Box(Modifier.width(28.dp).fillMaxHeight().clickable(onClick = onPlus), contentAlignment = Alignment.Center) {
            Text("›", color = BlenderColors.Text, fontSize = 15.sp)
        }
    }
}

private fun format(v: Float, mode: TransformMode): String = when (mode) {
    TransformMode.MOVE -> String.format(Locale.US, "%.3f m", v)
    TransformMode.ROTATE -> String.format(Locale.US, "%.1f°", v)
    TransformMode.SCALE -> String.format(Locale.US, "%.3f", v)
}
