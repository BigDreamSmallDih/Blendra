package com.blendra.app.auth

import com.blendra.app.storage.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** What the server gives back after a Google sign-in. */
data class Account(val email: String, val name: String, val deviceToken: String, val deviceUrl: String)

class AuthException(message: String) : Exception(message)

/** Trades a Google ID token for this account's device token. No password is ever sent or stored. */
object AuthClient {
    const val DEFAULT_RELAY_URL = "wss://blendra.yosiznz4.workers.dev/device"

    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    /** `wss://host/device` becomes `https://host`; null when the address is not a wss:// address. */
    fun httpBase(relayUrl: String): String? {
        val u = relayUrl.trim()
        if (!u.startsWith("wss://")) return null
        val host = u.removePrefix("wss://").substringBefore('/')
        return if (host.isEmpty() || host.any { it.isWhitespace() }) null else "https://$host"
    }

    fun parseAccount(text: String): Account {
        val m = try { Json.parse(text) as? Map<*, *> } catch (e: Json.ParseException) { null }
            ?: throw AuthException("The server sent an unreadable answer")
        (m["error"] as? String)?.let { throw AuthException(it) }
        val token = m["deviceToken"] as? String
        val url = m["deviceUrl"] as? String
        if (token.isNullOrBlank() || url.isNullOrBlank() || token.length < 24) throw AuthException("The server answer is incomplete")
        if (httpBase(url) == null) throw AuthException("The server gave an invalid address")
        return Account((m["email"] as? String).orEmpty(), (m["name"] as? String).orEmpty(), token, url)
    }

    /** Blocking; call it off the main thread. */
    fun exchange(relayUrl: String, idToken: String): Account {
        val base = httpBase(relayUrl) ?: throw AuthException("Check the server address (it must start with wss://)")
        val body = "{\"idToken\":${Json.quote(idToken)}}".toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url("$base/auth/google").post(body).build()
        try {
            http.newCall(request).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (text.length > 10_000) throw AuthException("The server answer is too large")
                return parseAccount(text)
            }
        } catch (e: java.io.IOException) {
            throw AuthException("Could not reach the server: ${e.message ?: "network error"}")
        }
    }
}
