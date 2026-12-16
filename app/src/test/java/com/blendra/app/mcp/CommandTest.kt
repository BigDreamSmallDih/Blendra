package com.blendra.app.mcp

import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.SceneObject
import com.blendra.app.storage.Json
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {
    private fun ok(text: String): Command =
        (CommandParser.parse(text) as? CommandParser.Result.Ok)?.command ?: error("rejected: $text")

    private fun bad(text: String): String =
        (CommandParser.parse(text) as? CommandParser.Result.Invalid)?.message ?: error("accepted: $text")

    @Test fun parsesCreate() {
        val c = ok("""{"tool":"create_object","args":{"kind":"sphere","name":"Ball","position":[1,2,3],"scale":[2,2,2]}}""")
        assertEquals(Command.CreateObject(ObjectKind.SPHERE, "Ball", Vec3(1f, 2f, 3f), null, Vec3(2f, 2f, 2f)), c)
    }

    @Test fun parsesTransformDeleteInspectExport() {
        assertEquals(
            Command.TransformObject(4, Vec3(0f, 1f, 0f), null, null),
            ok("""{"tool":"transform_object","args":{"id":4,"position":[0,1,0]}}"""),
        )
        assertEquals(Command.DeleteObject(9), ok("""{"tool":"delete_object","args":{"id":9}}"""))
        assertEquals(Command.InspectScene, ok("""{"tool":"inspect_scene"}"""))
        assertEquals(Command.ExportScene, ok("""{"tool":"export_scene","args":{}}"""))
    }

    @Test fun rejectsAnythingOutsideTheAllowList() {
        assertTrue(bad("""{"tool":"run_shell","args":{"cmd":"ls"}}""").contains("unknown tool"))
        assertTrue(bad("""{"tool":"read_file","args":{"path":"/sdcard/x"}}""").contains("unknown tool"))
        assertTrue(bad("""{"tool":"inspect_scene","args":{"path":"/x"}}""").contains("unknown argument"))
        bad("""{"tool":"create_object","args":{"kind":"cube","script":"x"}}""")
        bad("""{"args":{}}""")
    }

    @Test fun rejectsBadValues() {
        bad("not json")
        bad("[]")
        bad("""{"tool":"create_object","args":{"kind":"teapot"}}""")
        bad("""{"tool":"create_object","args":{"kind":"cube","position":[0,0]}}""")
        bad("""{"tool":"create_object","args":{"kind":"cube","position":[5000,0,0]}}""")
        bad("""{"tool":"create_object","args":{"kind":"cube","scale":[0,1,1]}}""")
        bad("""{"tool":"create_object","args":{"kind":"cube","scale":[1,1,99]}}""")
        bad("""{"tool":"create_object","args":{"kind":"cube","name":""}}""")
        bad("""{"tool":"create_object","args":{"kind":"cube","name":"${"x".repeat(101)}"}}""")
        bad("""{"tool":"create_object","args":{"kind":"cube","position":["a",0,0]}}""")
        bad("""{"tool":"delete_object","args":{"id":0}}""")
        bad("""{"tool":"delete_object","args":{"id":1.5}}""")
        bad("""{"tool":"delete_object","args":{"id":"1"}}""")
        bad("""{"tool":"transform_object","args":{"id":1}}""")
        bad("{\"tool\":\"inspect_scene\",\"pad\":\"" + "x".repeat(CommandLimits.MAX_REQUEST_CHARS) + "\"}")
    }
}

private class FakeScene : SceneControl {
    private val list = ArrayList<SceneObject>()
    private var next = 1
    var glb: ByteArray? = byteArrayOf(1, 2, 3)
    override val objects get() = list.toList()
    override fun create(kind: ObjectKind, name: String?, transform: Transform): SceneObject {
        val o = SceneObject(next, name ?: kind.name, transform, 100 + next, kind)
        next++; list += o
        return o
    }
    override fun delete(id: Int) = list.removeAll { it.id == id }
    override fun setTransform(id: Int, transform: Transform): Boolean {
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return false
        list[i] = list[i].copy(transform = transform)
        return true
    }
    override fun exportGlb() = glb
}

class CommandRunnerTest {
    private val scene = FakeScene()
    private val runner = CommandRunner(scene)

    private fun success(o: CommandRunner.Outcome) = (o as CommandRunner.Outcome.Success).json

    @Test fun createReturnsValidJsonAndAddsTheObject() {
        val json = success(runner.run(Command.CreateObject(ObjectKind.CUBE, "My \"cube\"", Vec3(1f, 0f, 0f), null, null)))
        val created = (Json.parse(json) as Map<*, *>)["created"] as Map<*, *>
        assertEquals("My \"cube\"", created["name"])
        assertEquals("cube", created["kind"])
        assertEquals(1, scene.objects.size)
    }

    @Test fun createStopsAtTheObjectLimit() {
        repeat(CommandLimits.MAX_OBJECTS) { scene.create(ObjectKind.CUBE, null, Transform()) }
        assertTrue(runner.run(Command.CreateObject(ObjectKind.CUBE, null, null, null, null)) is CommandRunner.Outcome.Failure)
        assertEquals(CommandLimits.MAX_OBJECTS, scene.objects.size)
    }

    @Test fun transformChangesOnlyGivenFields() {
        val o = scene.create(ObjectKind.CUBE, null, Transform(Vec3(1f, 1f, 1f), Vec3(0f, 45f, 0f), Vec3(2f, 2f, 2f)))
        runner.run(Command.TransformObject(o.id, Vec3(5f, 0f, 0f), null, null))
        val t = scene.objects[0].transform
        assertEquals(Vec3(5f, 0f, 0f), t.position)
        assertEquals(Vec3(0f, 45f, 0f), t.rotationDegrees)
        assertEquals(Vec3(2f, 2f, 2f), t.scale)
    }

    @Test fun unknownIdsFail() {
        assertTrue(runner.run(Command.TransformObject(42, Vec3.ZERO, null, null)) is CommandRunner.Outcome.Failure)
        assertTrue(runner.run(Command.DeleteObject(42)) is CommandRunner.Outcome.Failure)
    }

    @Test fun deleteDoesNothingUntilTheUserConfirms() {
        val o = scene.create(ObjectKind.CUBE, "Keep me", Transform())
        val outcome = runner.run(Command.DeleteObject(o.id))
        assertTrue(outcome is CommandRunner.Outcome.NeedsConfirmation)
        assertTrue((outcome as CommandRunner.Outcome.NeedsConfirmation).prompt.contains("Keep me"))
        assertEquals("a refused delete must leave the object alone", 1, scene.objects.size)
        success(outcome.onConfirm())
        assertTrue(scene.objects.isEmpty())
    }

    @Test fun inspectListsObjects() {
        scene.create(ObjectKind.SPHERE, "A", Transform())
        scene.create(ObjectKind.CYLINDER, "B", Transform())
        val list = (Json.parse(success(runner.run(Command.InspectScene))) as Map<*, *>)["objects"] as List<*>
        assertEquals(2, list.size)
        assertEquals("cylinder", (list[1] as Map<*, *>)["kind"])
    }

    @Test fun exportReturnsBase64WithinTheLimit() {
        val json = Json.parse(success(runner.run(Command.ExportScene))) as Map<*, *>
        assertEquals("glb", json["format"])
        assertEquals("AQID", json["base64"])
        scene.glb = ByteArray(CommandLimits.MAX_EXPORT_BYTES + 1)
        assertTrue(runner.run(Command.ExportScene) is CommandRunner.Outcome.Failure)
        scene.glb = null
        assertTrue(runner.run(Command.ExportScene) is CommandRunner.Outcome.Failure)
        assertNotNull(json)
        assertFalse(json.isEmpty())
    }
}
