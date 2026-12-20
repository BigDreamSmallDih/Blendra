package com.blendra.app.mcp

import com.blendra.app.auth.AuthClient
import com.blendra.app.auth.AuthException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AuthClientTest {
    private val token = "u.123.${"A".repeat(43)}"

    @Test fun derivesTheHttpAddressFromTheRelayAddress() {
        assertEquals("https://blendra.example.workers.dev", AuthClient.httpBase("wss://blendra.example.workers.dev/device"))
        assertEquals("https://host:8443", AuthClient.httpBase(" wss://host:8443 "))
        assertNull(AuthClient.httpBase("ws://host/device"))
        assertNull(AuthClient.httpBase("https://host"))
        assertNull(AuthClient.httpBase("wss:///device"))
        assertNull(AuthClient.httpBase("wss://ho st/device"))
        assertEquals("https://blendra.yosiznz4.workers.dev", AuthClient.httpBase(AuthClient.DEFAULT_RELAY_URL))
    }

    @Test fun readsASuccessfulAnswer() {
        val a = AuthClient.parseAccount("""{"email":"a@gmail.com","name":"Ada","deviceToken":"$token","deviceUrl":"wss://h.dev/device","mcpUrl":"https://h.dev/mcp"}""")
        assertEquals("a@gmail.com", a.email)
        assertEquals(token, a.deviceToken)
        assertEquals("wss://h.dev/device", a.deviceUrl)
    }

    @Test fun refusesBrokenAnswers() {
        fun fails(text: String, part: String) = try { AuthClient.parseAccount(text); fail("accepted: $text") } catch (e: AuthException) {
            assertTrue(e.message, e.message!!.contains(part))
        }
        fails("not json", "unreadable")
        fails("[1]", "unreadable")
        fails("""{"error":"Google sign-in was refused (token expired)."}""", "refused")
        fails("""{"deviceToken":"short","deviceUrl":"wss://h.dev/device"}""", "incomplete")
        fails("""{"deviceToken":"$token"}""", "incomplete")
        fails("""{"deviceToken":"$token","deviceUrl":"http://evil.example/device"}""", "invalid address")
    }
}
