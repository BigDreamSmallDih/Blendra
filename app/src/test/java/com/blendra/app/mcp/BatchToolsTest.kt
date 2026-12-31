package com.blendra.app.mcp

import com.blendra.app.edit.BatchChange
import com.blendra.app.edit.EditOps
import com.blendra.app.edit.ObjectSpec
import com.blendra.app.edit.TransformChange
import com.blendra.app.render.LightingSettings
import com.blendra.app.scene.CustomMesh
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.storage.Json
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchToolsParserTest {
    private fun ok(text: String) = (CommandParser.parse(text) as? CommandParser.Result.Ok)?.command ?: error("rejected: $text")
    private fun bad(text: String) = (CommandParser.parse(text) as? CommandParser.Result.Invalid)?.message ?: error("accepted: $text")

    @Test fun parsesTheBatchTools() {
        assertEquals(
            Command.TransformObjects(listOf(1, 2), Vec3(0f, 1f, 0f), null, null, null),
            ok("""{"tool":"transform_objects","args":{"ids":[1,2],"offset":[0,1,0]}}"""),
        )
        assertEquals(
            Command.TransformObjects(listOf(3), null, Vec3(0f, 90f, 0f), 2f, Vec3(1f, 0f, 0f)),
            ok("""{"tool":"transform_objects","args":{"ids":[3],"rotation":[0,90,0],"scale_factor":2,"pivot":[1,0,0]}}"""),
        )
        assertEquals(
            Command.ApplyMaterialPreset(listOf(1, 2), "gold", null),
            ok("""{"tool":"apply_material_preset","args":{"ids":[1,2],"preset":"gold"}}"""),
        )
        assertEquals(
            Command.ApplyMaterialPreset(listOf(1), "plastic", "#FF0000"),
            ok("""{"tool":"apply_material_preset","args":{"ids":[1],"preset":"plastic","color":"ff0000"}}"""),
        )
        // The sun direction is normalised so the app and the reply agree on it.
        assertEquals(
            Command.SetLighting(1.5f, Vec3(0f, -1f, 0f), null, false),
            ok("""{"tool":"set_lighting","args":{"sun_intensity":1.5,"sun_direction":[0,-2,0],"shadows":false}}"""),
        )
    }

    @Test fun rejectsBadBatchInput() {
        bad("""{"tool":"transform_objects","args":{"ids":[1,2]}}""") // nothing to do
        bad("""{"tool":"transform_objects","args":{"ids":[],"offset":[0,1,0]}}""")
        bad("""{"tool":"transform_objects","args":{"ids":[1,1],"offset":[0,1,0]}}""")
        bad("""{"tool":"transform_objects","args":{"ids":[1],"scale_factor":0}}""")
        bad("""{"tool":"transform_objects","args":{"ids":[1],"rotation":[0,361,0]}}""")
        bad("""{"tool":"transform_objects","args":{"ids":[1],"offset":[0,1,0],"position":[0,0,0]}}""")
        val many = (1..CommandLimits.MAX_BATCH + 1).joinToString(",")
        bad("""{"tool":"transform_objects","args":{"ids":[$many],"offset":[0,1,0]}}""")
        bad("""{"tool":"apply_material_preset","args":{"ids":[1],"preset":"glass"}}""")
        bad("""{"tool":"apply_material_preset","args":{"ids":[1],"preset":"gold","roughness":0.5}}""")
        bad("""{"tool":"apply_material_preset","args":{"ids":[1],"preset":"gold","color":"red"}}""")
        bad("""{"tool":"set_lighting","args":{}}""")
        bad("""{"tool":"set_lighting","args":{"sun_intensity":3.5}}""")
        bad("""{"tool":"set_lighting","args":{"ambient_intensity":-1}}""")
        bad("""{"tool":"set_lighting","args":{"sun_direction":[0,0,0]}}""")
        bad("""{"tool":"set_lighting","args":{"shadows":"off"}}""")
        bad("""{"tool":"set_lighting","args":{"exposure":2}}""")
    }

    @Test fun everyPresetIsAValidMaterial() {
        for ((name, patch) in MaterialPresets.all) {
            val m = patch.applyTo(ObjectMaterial.DEFAULT)
            assertTrue(name, m.roughness in 0f..1f && m.metallic in 0f..1f)
            assertEquals(name, patch.color, m.hex())
        }
        assertEquals(null, MaterialPresets.patch("glass", null))
    }
}

class BatchToolsRunnerTest {
    private val scene = TestScene()
    private val runner = CommandRunner(scene)
    private fun success(o: CommandRunner.Outcome) = (o as CommandRunner.Outcome.Success).json
    private fun add(x: Float, scale: Float = 1f) =
        scene.create(ObjectKind.CUBE, "O", Transform(Vec3(x, 0f, 0f), scale = Vec3(scale, scale, scale)), ObjectMaterial.DEFAULT)

    @Test fun offsetMovesEveryObjectInOneBatch() {
        val a = add(0f); val b = add(2f)
        val json = Json.parse(success(runner.run(
            Command.TransformObjects(listOf(a.id, b.id), Vec3(0f, 1f, 0f), null, null, null),
        ))) as Map<*, *>
        assertEquals(2.0, json["count"])
        assertEquals(1f, scene.objects[0].transform.position.y)
        assertEquals(1f, scene.objects[1].transform.position.y)
        assertEquals(1, scene.transformBatches) // one call, so the session records one undo step
    }

    @Test fun rotationTurnsTheGroupAboutItsCentre() {
        val a = add(0f); val b = add(2f)
        success(runner.run(Command.TransformObjects(listOf(a.id, b.id), null, Vec3(0f, 90f, 0f), null, null)))
        val pa = scene.objects[0].transform.position
        val pb = scene.objects[1].transform.position
        assertEquals(1f, pa.x, 1e-4f); assertEquals(1f, pa.z, 1e-4f)
        assertEquals(1f, pb.x, 1e-4f); assertEquals(-1f, pb.z, 1e-4f)
        // Each object's own rotation turns with the group.
        assertEquals(90f, scene.objects[0].transform.rotationDegrees.y, 1e-3f)
    }

    @Test fun scaleFactorScalesPositionsAndSizesAboutThePivot() {
        val a = add(2f)
        success(runner.run(Command.TransformObjects(listOf(a.id), null, null, 2f, Vec3.ZERO)))
        assertEquals(4f, scene.objects[0].transform.position.x)
        assertEquals(2f, scene.objects[0].transform.scale.x)
    }

    @Test fun aBadBatchChangesNothing() {
        val a = add(0f); val big = add(2f, scale = 150f)
        assertTrue(runner.run(Command.TransformObjects(listOf(a.id, 99), Vec3(0f, 1f, 0f), null, null, null))
            is CommandRunner.Outcome.Failure)
        assertEquals(0f, scene.objects[0].transform.position.y)
        assertTrue(runner.run(Command.TransformObjects(listOf(a.id, big.id), null, null, 2f, null))
            is CommandRunner.Outcome.Failure) // 150 * 2 exceeds the scale limit
        assertEquals(1f, scene.objects[0].transform.scale.x)
        assertTrue(runner.run(Command.TransformObjects(listOf(a.id), Vec3(0f, 2000f, 0f), null, null, null))
            is CommandRunner.Outcome.Failure) // would leave the work area
        assertEquals(0, scene.transformBatches)
    }

    @Test fun presetAppliesToEveryObjectWithOptionalColourOverride() {
        val a = add(0f); val b = add(2f)
        success(runner.run(Command.ApplyMaterialPreset(listOf(a.id, b.id), "gold", null)))
        for (o in scene.objects) {
            assertEquals("#D4AF37", o.material.hex())
            assertEquals(1f, o.material.metallic)
            assertEquals(0.25f, o.material.roughness)
        }
        success(runner.run(Command.ApplyMaterialPreset(listOf(a.id), "plastic", "#FF0000")))
        assertEquals("#FF0000", scene.objects[0].material.hex())
        assertEquals(0f, scene.objects[0].material.metallic)
        assertTrue(runner.run(Command.ApplyMaterialPreset(listOf(a.id, 99), "gold", null))
            is CommandRunner.Outcome.Failure)
        assertEquals("#FF0000", scene.objects[0].material.hex()) // unchanged
    }

    @Test fun lightingChangesOnlyTheGivenFieldsAndShowsInInspect() {
        val json = Json.parse(success(runner.run(Command.SetLighting(2f, null, null, false)))) as Map<*, *>
        val lighting = json["lighting"] as Map<*, *>
        assertEquals(2.0, lighting["sun_intensity"])
        assertEquals(false, lighting["shadows"])
        assertEquals(1.0, lighting["ambient_intensity"]) // untouched default
        assertEquals(LightingSettings.DEFAULT_SUN_DIRECTION.y.toDouble(),
            (lighting["sun_direction"] as List<*>)[1] as Double, 1e-6)
        val inspected = Json.parse(success(runner.run(Command.InspectScene))) as Map<*, *>
        assertEquals(2.0, (inspected["lighting"] as Map<*, *>)["sun_intensity"])
    }

    @Test fun batchChangeUndoesAndRedoesAsOneStep() {
        val applied = HashMap<Int, Transform>()
        val ops = object : EditOps {
            override fun create(spec: ObjectSpec) {}
            override fun remove(id: Int) {}
            override fun setTransform(id: Int, transform: Transform) { applied[id] = transform }
            override fun rename(id: Int, name: String) {}
            override fun setVisible(id: Int, visible: Boolean) {}
            override fun setMaterial(id: Int, material: ObjectMaterial) {}
            override fun replaceMesh(id: Int, mesh: CustomMesh, transform: Transform) {}
            override fun select(id: Int?) {}
        }
        val before = Transform(Vec3(0f, 0f, 0f))
        val afterA = Transform(Vec3(0f, 1f, 0f))
        val afterB = Transform(Vec3(2f, 1f, 0f))
        val batch = BatchChange(listOf(TransformChange(1, before, afterA), TransformChange(2, before, afterB)))
        batch.redo(ops)
        assertEquals(afterA, applied[1]); assertEquals(afterB, applied[2])
        batch.undo(ops)
        assertEquals(before, applied[1]); assertEquals(before, applied[2])
    }
}
