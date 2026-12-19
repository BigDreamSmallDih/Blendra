package com.blendra.app.mcp

import com.blendra.app.camera.BoundingSphere
import com.blendra.app.camera.OrbitCameraState
import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.ObjectMaterial
import com.blendra.app.scene.SceneObject
import com.blendra.app.storage.Json
import com.blendra.app.transform.Transform
import com.blendra.app.transform.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchAndBoundsTest {
    private fun ok(text: String) = (CommandParser.parse(text) as? CommandParser.Result.Ok)?.command ?: error("rejected: $text")
    private fun bad(text: String) = (CommandParser.parse(text) as? CommandParser.Result.Invalid)?.message ?: error("accepted: $text")

    @Test fun limitValuesAreAccepted() {
        // 0.1 and 200 are the documented ends of the scale range; they must not be rejected by float rounding.
        ok("""{"tool":"create_object","args":{"kind":"cube","scale":[0.1,0.1,0.1]}}""")
        ok("""{"tool":"create_object","args":{"kind":"cube","scale":[200,200,200]}}""")
        ok("""{"tool":"create_object","args":{"kind":"cube","position":[-1000,1000,0]}}""")
        ok("""{"tool":"set_material","args":{"id":1,"roughness":0,"metallic":1}}""")
        ok("""{"tool":"set_camera","args":{"yaw":-360,"pitch":85,"distance":1.5}}""")
        bad("""{"tool":"create_object","args":{"kind":"cube","scale":[0.09,1,1]}}""")
        bad("""{"tool":"create_object","args":{"kind":"cube","scale":[200.1,1,1]}}""")
    }

    @Test fun batchParsesAndNamesTheBadEntry() {
        val c = ok("""{"tool":"create_objects","args":{"objects":[{"kind":"cube","color":"#FF0000"},{"kind":"sphere","name":"B"}]}}""") as Command.CreateObjects
        assertEquals(2, c.objects.size)
        assertEquals("#FF0000", c.objects[0].material!!.color)
        assertTrue(bad("""{"tool":"create_objects","args":{"objects":[{"kind":"cube"},{"kind":"teapot"}]}}""").startsWith("objects[1]"))
        bad("""{"tool":"create_objects","args":{"objects":[]}}""")
        bad("""{"tool":"create_objects","args":{"objects":"x"}}""")
        val many = (1..CommandLimits.MAX_BATCH + 1).joinToString(",") { """{"kind":"cube"}""" }
        bad("""{"tool":"create_objects","args":{"objects":[$many]}}""")
    }

    @Test fun batchCreatesAllOrNothing() {
        val scene = TestScene()
        val runner = CommandRunner(scene)
        val cube = Command.CreateObject(ObjectKind.CUBE, null, null, null, null)
        val out = runner.run(Command.CreateObjects(listOf(cube, cube, cube))) as CommandRunner.Outcome.Success
        assertEquals(3, ((Json.parse(out.json) as Map<*, *>)["created"] as List<*>).size)
        repeat(CommandLimits.MAX_OBJECTS - 4) { scene.create(ObjectKind.CUBE, null, Transform(), ObjectMaterial.DEFAULT) }
        assertEquals(CommandLimits.MAX_OBJECTS - 1, scene.objects.size)
        assertTrue(runner.run(Command.CreateObjects(listOf(cube, cube))) is CommandRunner.Outcome.Failure)
        assertEquals("nothing is created when the batch does not fit", CommandLimits.MAX_OBJECTS - 1, scene.objects.size)
    }

    @Test fun cameraDistanceAndFrameAll() {
        val scene = TestScene()
        val runner = CommandRunner(scene)
        assertEquals(Command.SetCamera(0f, 10f, null, 12f), ok("""{"tool":"set_camera","args":{"yaw":0,"pitch":10,"distance":12}}"""))
        bad("""{"tool":"set_camera","args":{"yaw":0,"pitch":10,"distance":100}}""")
        runner.run(Command.SetCamera(0f, 10f, null, 12f))
        assertEquals(12f, scene.cameraDistance)
        assertEquals(Command.FrameAll, ok("""{"tool":"frame_all"}"""))
        assertEquals("""{"framed":false}""", (runner.run(Command.FrameAll) as CommandRunner.Outcome.Success).json)
        bad("""{"tool":"frame_all","args":{"x":1}}""")
    }

    private fun obj(x: Float, y: Float, z: Float, s: Float) =
        SceneObject(1, "o", Transform(Vec3(x, y, z), scale = Vec3(s, s, s)), 1, ObjectKind.CUBE)

    @Test fun boundingSphereContainsEveryObject() {
        val items = listOf(obj(-4f, 0f, 0f, 1f), obj(4f, 0f, 0f, 2f), obj(0f, 3f, 0f, 1f))
        val (c, r) = BoundingSphere.of(items)
        for (o in items) {
            val p = o.transform.position
            val d = kotlin.math.sqrt((p.x - c.x) * (p.x - c.x) + (p.y - c.y) * (p.y - c.y) + (p.z - c.z) * (p.z - c.z))
            assertTrue(d + 0.866f * o.transform.scale.x <= r + 1e-4f)
        }
    }

    @Test fun fitSphereBacksOffFarEnoughAndClamps() {
        val cam = OrbitCameraState()
        cam.fitSphere(Vec3.ZERO, 3f)
        repeat(200) { cam.step(0.05f) }
        // radius / tan(22.5 deg) = 7.24; with margin 9.05
        assertEquals(9.05f, cam.distance, 0.1f)
        cam.fitSphere(Vec3.ZERO, 1000f)
        repeat(200) { cam.step(0.05f) }
        assertEquals(OrbitCameraState.MAX_DISTANCE, cam.distance, 1e-3f)
        cam.setDistanceGoal(0.1f)
        repeat(200) { cam.step(0.05f) }
        assertEquals(OrbitCameraState.MIN_DISTANCE, cam.distance, 1e-3f)
    }
}
