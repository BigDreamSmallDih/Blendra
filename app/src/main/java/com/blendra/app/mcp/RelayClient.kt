package com.blendra.app.mcp

import android.os.Handler
import android.os.Looper
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Outbound, authenticated WebSocket to the relay. Nothing listens on the phone.
 * Reconnects with a growing delay until [stop] is called. Frames are delivered on the main thread.
 */
class RelayClient(
    private val onFrame: (text: String, send: (String) -> Unit) -> Unit,
    private val onStatus: (Status) -> Unit,
) {
    sealed interface Status {
        data object Off : Status
        data object Connecting : Status
        data object Connected : Status
        data class Retrying(val reason: String) : Status
    }

    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var socket: WebSocket? = null
    private var url = ""
    private var token = ""
    private var running = false
    private var attempt = 0
    private var generation = 0

    fun start(url: String, token: String) {
        stop()
        this.url = url
        this.token = token
        running = true
        attempt = 0
        connect()
    }

    fun isIdle() = !running

    fun stop() {
        running = false
        generation++
        main.removeCallbacksAndMessages(null)
        socket?.close(1000, "bye")
        socket = null
        onStatus(Status.Off)
    }

    private fun connect() {
        if (!running) return
        val gen = ++generation
        onStatus(Status.Connecting)
        val request = Request.Builder().url(url.replaceFirst("wss://", "https://"))
            .header("Authorization", "Bearer $token").build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                main.post {
                    if (gen != generation) return@post
                    attempt = 0
                    onStatus(Status.Connected)
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                main.post {
                    if (gen != generation) return@post
                    onFrame(text) { reply -> webSocket.send(reply) }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = retry(gen, "closed ($code)")

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val why = if (response?.code == 401) "wrong token" else t.message?.take(80) ?: "connection failed"
                retry(gen, why, giveUp = response?.code == 401)
            }
        })
    }

    private fun retry(gen: Int, reason: String, giveUp: Boolean = false) {
        main.post {
            if (gen != generation || !running) return@post
            socket = null
            if (giveUp) {
                running = false
                onStatus(Status.Retrying("$reason; check the token"))
                return@post
            }
            attempt++
            val delay = minOf(30_000L, 1_000L shl minOf(attempt - 1, 5))
            onStatus(Status.Retrying(reason))
            main.postDelayed({ connect() }, delay)
        }
    }
}
