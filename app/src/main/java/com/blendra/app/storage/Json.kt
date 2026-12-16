package com.blendra.app.storage

/**
 * Minimal JSON reader/writer (objects, arrays, strings, numbers, booleans, null).
 *
 * Kept in-house so the project and glTF code runs in plain JVM unit tests without the
 * Android stub `org.json`. Parsed values are `Map<String, Any?>`, `List<Any?>`, `Double`,
 * `String`, `Boolean` or `null`. Nesting depth is limited so hostile input cannot overflow the stack.
 */
object Json {
    class ParseException(message: String) : Exception(message)

    private const val MAX_DEPTH = 64

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.skipWs()
        val v = p.value(0)
        p.skipWs()
        if (!p.atEnd) throw ParseException("unexpected data after the JSON value at ${p.pos}")
        return v
    }

    /** Quotes and escapes [s] as a JSON string literal. */
    fun quote(s: String): String {
        val sb = StringBuilder(s.length + 2).append('"')
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' -> sb.append("\\u%04x".format(c.code))
                else -> sb.append(c)
            }
        }
        return sb.append('"').toString()
    }

    /** A finite float as a JSON number (NaN/Infinity are not valid JSON). */
    fun number(f: Float): String {
        require(f.isFinite()) { "cannot write a non-finite number" }
        return f.toString()
    }

    private class Parser(val s: String) {
        var pos = 0
        val atEnd get() = pos >= s.length

        fun skipWs() { while (pos < s.length && s[pos].let { it == ' ' || it == '\n' || it == '\r' || it == '\t' }) pos++ }

        fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw ParseException("JSON is nested too deeply")
            if (atEnd) throw ParseException("unexpected end of JSON")
            return when (val c = s[pos]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> str()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c in '0'..'9') num() else throw ParseException("unexpected '$c' at $pos")
            }
        }

        fun literal(word: String, v: Any?): Any? {
            if (!s.startsWith(word, pos)) throw ParseException("unexpected token at $pos")
            pos += word.length
            return v
        }

        fun obj(depth: Int): Map<String, Any?> {
            pos++ // {
            val m = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek() == '}') { pos++; return m }
            while (true) {
                skipWs()
                if (peek() != '"') throw ParseException("expected a key at $pos")
                val k = str()
                skipWs()
                expect(':')
                skipWs()
                m[k] = value(depth + 1)
                skipWs()
                when (next()) { ',' -> continue; '}' -> return m; else -> throw ParseException("expected , or } near $pos") }
            }
        }

        fun arr(depth: Int): List<Any?> {
            pos++ // [
            val l = ArrayList<Any?>()
            skipWs()
            if (peek() == ']') { pos++; return l }
            while (true) {
                skipWs()
                l += value(depth + 1)
                skipWs()
                when (next()) { ',' -> continue; ']' -> return l; else -> throw ParseException("expected , or ] near $pos") }
            }
        }

        fun str(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (atEnd) throw ParseException("unterminated string")
                val c = s[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (atEnd) throw ParseException("unterminated escape")
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000c'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) throw ParseException("bad \\u escape")
                                val code = s.substring(pos, pos + 4).toIntOrNull(16) ?: throw ParseException("bad \\u escape")
                                sb.append(code.toChar()); pos += 4
                            }
                            else -> throw ParseException("bad escape \\$e")
                        }
                    }
                    c < ' ' -> throw ParseException("control character in string")
                    else -> sb.append(c)
                }
            }
        }

        fun num(): Double {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && (s[pos] in '0'..'9' || s[pos] in ".eE+-")) pos++
            val d = s.substring(start, pos).toDoubleOrNull() ?: throw ParseException("bad number at $start")
            if (!d.isFinite()) throw ParseException("bad number at $start")
            return d
        }

        fun peek(): Char = if (atEnd) throw ParseException("unexpected end of JSON") else s[pos]
        fun next(): Char = peek().also { pos++ }
        fun expect(c: Char) { if (next() != c) throw ParseException("expected '$c' near $pos") }
    }
}
