package com.blendra.app.mcp

import com.blendra.app.storage.Json

/**
 * Handles frames from the relay server and produces the answers. Pure Kotlin (no sockets), so it is unit tested.
 *
 * In: `{"type":"command","id":"..","tool":"..","args":{..}}`.
 * Out: `{"type":"result","id":"..","ok":true,"result":{..}}` or `{"type":"result","id":"..","ok":false,"error":".."}`.
 *
 * Everything that arrives is treated as untrusted: it goes through [CommandParser] before it can touch the scene,
 * and destructive commands wait for the user via [askUser]. Call from the main thread (the scene is not thread safe).
 *
 * @param askUser asks the user whether the AI may delete the object named `subject`, and later calls the given
 *   callback with their answer.
 */
class RelayHandler(
    private val runner: CommandRunner,
    private val askUser: (subject: String, answer: (Boolean) -> Unit) -> Unit,
) {
    fun onMessage(text: String, send: (String) -> Unit) {
        if (text.length > MAX_FRAME_CHARS) return
        val msg = try { Json.parse(text) as? Map<*, *> } catch (e: Json.ParseException) { null } ?: return
        if (msg["type"] != "command") return
        val id = msg["id"] as? String ?: return
        if (id.isEmpty() || id.length > MAX_ID_CHARS) return
        val tool = msg["tool"] as? String
        if (tool == null) { send(error(id, "missing tool")); return }

        when (val parsed = CommandParser.parseRequest(tool, msg["args"])) {
            is CommandParser.Result.Invalid -> send(error(id, parsed.message))
            is CommandParser.Result.Ok -> finish(id, runner.run(parsed.command), send)
        }
    }

    private fun finish(id: String, outcome: CommandRunner.Outcome, send: (String) -> Unit) {
        when (outcome) {
            is CommandRunner.Outcome.Success -> send(ok(id, outcome.json))
            is CommandRunner.Outcome.Failure -> send(error(id, outcome.message))
            is CommandRunner.Outcome.Deferred -> outcome.start { next -> finish(id, next, send) }
            is CommandRunner.Outcome.NeedsConfirmation -> {
                var answered = false
                askUser(outcome.subject) { accepted ->
                    if (answered) return@askUser
                    answered = true
                    if (accepted) finish(id, outcome.onConfirm(), send) else send(error(id, "The user declined."))
                }
            }
        }
    }

    private fun ok(id: String, resultJson: String) =
        "{\"type\":\"result\",\"id\":${Json.quote(id)},\"ok\":true,\"result\":$resultJson}"

    private fun error(id: String, message: String) =
        "{\"type\":\"result\",\"id\":${Json.quote(id)},\"ok\":false,\"error\":${Json.quote(message)}}"

    private companion object {
        const val MAX_FRAME_CHARS = 270_000
        const val MAX_ID_CHARS = 64
    }
}
