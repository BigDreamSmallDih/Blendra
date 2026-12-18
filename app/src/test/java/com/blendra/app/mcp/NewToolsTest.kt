package com.blendra.app.mcp

import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.storage.Json
import com.blendra.app.transform.Transform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewToolsParserTest {
    private fun ok(text: String) = (CommandParser.parse(text) as? CommandParser.Result.Ok)?.command ?: error("rejected: $text")
    private fun bad(text: String) = (CommandParser.parse(text) as? CommandParser.Result.Invalid)?.message ?: error("accepted: $text")

    @Test fun setMaterialNormalisesTheColour() {
        assertEquals(
            Command.SetMaterial(3, MaterialPatch("#FF8800", 0.2f, null)),
            ok("""{"tool":"set_material","args":{"id":3,"color":"ff8800","roughness":0.2}}"""),
        )
    }

    @Test fun createCanCarryAColour() {
        val c = ok("""{"tool":"create_object","args":{"kind":"cube","color":"#00FF00","metallic":1}}""") as Command.CreateObject
        assertEquals(MaterialPatch("#00FF00", null, 1f), c.material)
        assertNull((ok("""{"tool":"create_object","args":{"kind":"cube"}}""") as Command.CreateObject).material)
    }

    @Test fun badMaterialInputIsRejected() {
        bad("""{"tool":"set_material","args":{"id":1}}""")
        bad("""{"tool":"set_material","args":{"id":1,"color":"red"}}""")
        bad("""{"tool":"set_material","args":{"id":1,"color":"#12345"}}""")
        bad("""{"tool":"set_material","args":{"id":1,"roughness":1.5}}""")
        bad("""{"tool":"set_material","args":{"id":1,"metallic":-0.1}}""")
        bad("""{"tool":"set_material","args":{"id":1,"color":"#112233","emissive":1}}""")
        bad("""{"tool":"create_object","args":{"kind":"cube","color":"#GGGGGG"}}""")
    }

    @Test fun parsesTheOtherNewTools() {
        assertEquals(Command.RenameObject(2, "Head"), ok("""{"tool":"rename_object","args":{"id":2,"name":"Head"}}"""))
        assertEquals(Command.SetVisibility(2, false), ok("""{"tool":"set_visibility","args":{"id":2,"visible":false}}"""))
        assertEquals(Command.DuplicateObject(5), ok("""{"tool":"duplicate_object","args":{"id":5}}"""))
        assertEquals(Command.SelectObject(5), ok("""{"tool":"select_object","args":{"id":5}}"""))
        assertEquals(Command.SelectObject(null), ok("""{"tool":"select_object","args":{}}"""))
        assertEquals(Command.SetCamera(45f, 30f, null), ok("""{"tool":"set_camera","args":{"yaw":45,"pitch":30}}"""))
        assertEquals(Command.SetCamera(0f, 0f, 4), ok("""{"tool":"set_camera","args":{"yaw":0,"pitch":0,"focus_id":4}}"""))
        assertEquals(Command.Undo, ok("""{"tool":"undo"}"""))
        assertEquals(Command.Redo, ok("""{"tool":"redo","args":{}}"""))
        assertEquals(Command.Screenshot(hideGrid = false, hideSelection = true), ok("""{"tool":"screenshot"}"""))
        assertEquals(
            Command.Screenshot(hideGrid = true, hideSelection = false),
            ok("""{"tool":"screenshot","args":{"hide_grid":true,"hide_selection":false}}"""),
        )
        bad("""{"tool":"screenshot","args":{"hide_grid":"yes"}}""")
    }

    @Test fun rejectsBadValuesForTheOtherNewTools() {
        bad("""{"tool":"rename_object","args":{"id":2}}""")
        bad("""{"tool":"rename_object","args":{"id":2,"name":""}}""")
        bad("""{"tool":"set_visibility","args":{"id":2,"visible":"no"}}""")
        bad("""{"tool":"set_camera","args":{"yaw":0}}""")
        bad("""{"tool":"set_camera","args":{"yaw":0,"pitch":90}}""")
        bad("""{"tool":"set_camera","args":{"yaw":0,"pitch":0,"focus_id":0}}""")
        bad("""{"tool":"screenshot","args":{"path":"/sdcard/a.png"}}""")
        bad("""{"tool":"undo","args":{"steps":5}}""")
    }
}

class NewToolsRunnerTest {
    private val scene = TestScene()
    private val runner = CommandRunner(scene)
    private fun success(o: CommandRunner.Outcome) = (o as CommandRunner.Outcome.Success).json
    private fun add(name: String = "A") = scene.create(ObjectKind.CUBE, name, Transform(), ObjectMaterial.DEFAULT)

    @Test fun setMaterialChangesOnlyTheGivenFields() {
        val o = add()
        success(runner.run(Command.SetMaterial(o.id, MaterialPatch("#FF0000", null, 1f))))
        val m = scene.objects[0].material
        assertEquals("#FF0000", m.hex()); assertEquals(1f, m.metallic); assertEquals(ObjectMaterial.DEFAULT.roughness, m.roughness)
        success(runner.run(Command.SetMaterial(o.id, MaterialPatch(null, 0.1f, null))))
        assertEquals("#FF0000", scene.objects[0].material.hex())
        assertEquals(0.1f, scene.objects[0].material.roughness)
    }

    @Test fun createWithColourAndInspectShowsMaterial() {
        success(runner.run(Command.CreateObject(ObjectKind.SPHERE, "Ball", null, null, null, MaterialPatch("#0000FF", 0.9f, null))))
        val obj = ((Json.parse(success(runner.run(Command.InspectScene))) as Map<*, *>)["objects"] as List<*>)[0] as Map<*, *>
        val m = obj["material"] as Map<*, *>
        assertEquals("#0000FF", m["color"]); assertEquals(0.9, m["roughness"] as Double, 1e-6)
    }

    @Test fun inspectReportsTheSelection() {
        val o = add(); scene.selected = o.id
        assertEquals(o.id.toDouble(), (Json.parse(success(runner.run(Command.InspectScene))) as Map<*, *>)["selected"])
    }

    @Test fun renameVisibilityDuplicateSelect() {
        val o = add()
        success(runner.run(Command.RenameObject(o.id, "Head")))
        assertEquals("Head", scene.objects[0].name)
        success(runner.run(Command.SetVisibility(o.id, false)))
        assertFalse(scene.objects[0].visible)
        success(runner.run(Command.DuplicateObject(o.id)))
        assertEquals(2, scene.objects.size)
        success(runner.run(Command.SelectObject(o.id)))
        assertEquals(o.id, scene.selected)
        success(runner.run(Command.SelectObject(null)))
        assertNull(scene.selected)
        for (c in listOf(Command.RenameObject(99, "x"), Command.SetVisibility(99, true), Command.DuplicateObject(99), Command.SelectObject(99))) {
            assertTrue("$c", runner.run(c) is CommandRunner.Outcome.Failure)
        }
    }

    @Test fun duplicateStopsAtTheObjectLimit() {
        val o = add()
        repeat(CommandLimits.MAX_OBJECTS - 1) { add() }
        assertTrue(runner.run(Command.DuplicateObject(o.id)) is CommandRunner.Outcome.Failure)
    }

    @Test fun undoRedoAndCamera() {
        assertEquals("""{"undone":true}""", success(runner.run(Command.Undo)))
        assertEquals("""{"redone":false}""", success(runner.run(Command.Redo)))
        val o = add()
        success(runner.run(Command.SetCamera(10f, 20f, o.id)))
        assertEquals(Triple(10f, 20f, o.id), scene.camera)
        assertTrue(runner.run(Command.SetCamera(0f, 0f, 77)) is CommandRunner.Outcome.Failure)
    }

    @Test fun screenshotIsDeferredAndReturnsBase64() {
        val outcome = runner.run(Command.Screenshot()) as CommandRunner.Outcome.Deferred
        var result: CommandRunner.Outcome? = null
        outcome.start { result = it }
        val json = Json.parse(success(result!!)) as Map<*, *>
        assertEquals("jpeg", json["format"]); assertEquals("AQID", json["base64"]); assertEquals(2.0, json["width"])
    }

    @Test fun screenshotFailuresAreReported() {
        scene.shot = null
        var result: CommandRunner.Outcome? = null
        (runner.run(Command.Screenshot()) as CommandRunner.Outcome.Deferred).start { result = it }
        assertTrue(result is CommandRunner.Outcome.Failure)
        scene.shot = Screenshot(1, 1, ByteArray(CommandLimits.MAX_SCREENSHOT_BYTES + 1))
        (runner.run(Command.Screenshot()) as CommandRunner.Outcome.Deferred).start { result = it }
        assertTrue(result is CommandRunner.Outcome.Failure)
    }
}
