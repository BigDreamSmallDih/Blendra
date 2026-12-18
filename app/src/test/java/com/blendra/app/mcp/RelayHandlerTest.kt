package com.blendra.app.mcp

import com.blendra.app.scene.ObjectKind
import com.blendra.app.scene.SceneObject
import com.blendra.app.storage.Json
import com.blendra.app.transform.Transform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class MemScene : SceneControl {
    val list = ArrayList<SceneObject>()
    private var next = 1
    override val objects get() = list.toList()
    override fun create(kind: ObjectKind, name: String?, transform: Transform): SceneObject {
        val o = SceneObject(next, name ?: kind.name, transform, 100 + next, kind); next++; list += o; return o
    }
    override fun delete(id: Int) = list.removeAll { it.id == id }
    override fun setTransform(id: Int, transform: Transform): Boolean {
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return false
        list[i] = list[i].copy(transform = transform); return true
    }
    override fun exportGlb(): ByteArray? = null
}

class RelayHandlerTest {
    private val scene = MemScene()
    private val asked = ArrayList<Pair<String, (Boolean) -> Unit>>()
    private val handler = RelayHandler(CommandRunner(scene)) { prompt, answer -> asked += prompt to answer }
    private val sent = ArrayList<String>()

    private fun feed(text: String) = handler.onMessage(text) { sent += it }
    private fun last() = Json.parse(sent.last()) as Map<*, *>

    @Test fun commandRunsAndAnswersWithTheSameId() {
        feed("""{"type":"command","id":"abc","tool":"create_object","args":{"kind":"cube","name":"Box"}}""")
        val r = last()
        assertEquals("result", r["type"]); assertEquals("abc", r["id"]); assertEquals(true, r["ok"])
        assertEquals("Box", ((r["result"] as Map<*, *>)["created"] as Map<*, *>)["name"])
        assertEquals(1, scene.list.size)
    }

    @Test fun invalidCommandsGetAnErrorAndChangeNothing() {
        feed("""{"type":"command","id":"1","tool":"run_shell","args":{"cmd":"ls"}}""")
        assertEquals(false, last()["ok"]); assertTrue((last()["error"] as String).contains("unknown tool"))
        feed("""{"type":"command","id":"2","tool":"create_object","args":{"kind":"cube","position":[9999,0,0]}}""")
        assertEquals(false, last()["ok"])
        feed("""{"type":"command","id":"3","tool":"create_object","args":"nope"}""")
        assertEquals(false, last()["ok"])
        assertEquals(3, sent.size)
        assertTrue(scene.list.isEmpty())
    }

    @Test fun missingToolIsAnError() {
        feed("""{"type":"command","id":"1"}""")
        assertEquals(false, last()["ok"])
    }

    @Test fun otherFramesAndGarbageAreIgnored() {
        feed("not json"); feed("[]"); feed("""{"type":"hello"}""")
        feed("""{"type":"command","tool":"inspect_scene"}""")           // no id
        feed("""{"type":"command","id":5,"tool":"inspect_scene"}""")    // id not a string
        feed("""{"type":"command","id":"${"x".repeat(65)}","tool":"inspect_scene"}""")
        feed("x".repeat(30_000))
        assertTrue(sent.isEmpty())
    }

    @Test fun deleteWaitsForTheUserAndCanBeDenied() {
        scene.create(ObjectKind.CUBE, "Keep", Transform())
        feed("""{"type":"command","id":"d1","tool":"delete_object","args":{"id":1}}""")
        assertTrue("nothing is sent before the user answers", sent.isEmpty())
        assertEquals(1, asked.size); assertTrue(asked[0].first.contains("Keep"))
        asked[0].second(false)
        assertEquals(false, last()["ok"]); assertEquals("The user declined.", last()["error"])
        assertEquals(1, scene.list.size)
        asked[0].second(true) // a second answer is ignored
        assertEquals(1, sent.size); assertEquals(1, scene.list.size)
    }

    @Test fun deleteRunsAfterTheUserAllows() {
        scene.create(ObjectKind.CUBE, "Gone", Transform())
        feed("""{"type":"command","id":"d2","tool":"delete_object","args":{"id":1}}""")
        asked[0].second(true)
        assertEquals(true, last()["ok"]); assertEquals("d2", last()["id"])
        assertTrue(scene.list.isEmpty())
    }

    @Test fun idsWithQuotesAreEscaped() {
        feed("""{"type":"command","id":"a\"b","tool":"inspect_scene"}""")
        assertEquals("a\"b", last()["id"])
        assertNull(last()["error"])
    }

    @Test fun onlyWssAddressesAreAccepted() {
        assertNull(RelaySettings.validateUrl("wss://blendra-mcp.me.workers.dev/device"))
        assertTrue(RelaySettings.validateUrl("ws://x.dev/device") != null)
        assertTrue(RelaySettings.validateUrl("https://x.dev/device") != null)
        assertTrue(RelaySettings.validateUrl("wss://") != null)
        assertTrue(RelaySettings.validateUrl("wss:// bad host/device") != null)
    }
}
