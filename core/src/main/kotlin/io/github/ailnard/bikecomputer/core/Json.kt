package io.github.ailnard.bikecomputer.core

/**
 * Kleiner JSON-Leser für die Antworten von BRouter (AP13), damit `core` ohne Bibliothek auskommt.
 * Ergebnis: `Map<String, Any?>`, `List<Any?>`, `String`, `Double`, `Boolean` oder `null`.
 */
object Json {
    fun parse(text: String): Any? {
        val r = Reader(text)
        r.skipWs()
        val v = r.value(0)
        r.skipWs()
        if (r.pos != text.length) throw JsonException("Zeichen nach dem Ende bei ${r.pos}")
        return v
    }

    private const val MAX_DEPTH = 64

    private class Reader(val s: String) {
        var pos = 0

        fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) throw JsonException("Zu tief verschachtelt")
            if (pos >= s.length) throw JsonException("Unerwartetes Ende")
            return when (val c = s[pos]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> str()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) num() else throw JsonException("Unerwartetes Zeichen '$c' bei $pos")
            }
        }

        private fun obj(depth: Int): Map<String, Any?> {
            pos++
            val m = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek() == '}') { pos++; return m }
            while (true) {
                skipWs()
                if (peek() != '"') throw JsonException("Schlüssel erwartet bei $pos")
                val k = str()
                skipWs()
                expect(':')
                skipWs()
                m[k] = value(depth + 1)
                skipWs()
                when (next()) {
                    ',' -> continue
                    '}' -> return m
                    else -> throw JsonException("',' oder '}' erwartet bei ${pos - 1}")
                }
            }
        }

        private fun arr(depth: Int): List<Any?> {
            pos++
            val l = ArrayList<Any?>()
            skipWs()
            if (peek() == ']') { pos++; return l }
            while (true) {
                skipWs()
                l += value(depth + 1)
                skipWs()
                when (next()) {
                    ',' -> continue
                    ']' -> return l
                    else -> throw JsonException("',' oder ']' erwartet bei ${pos - 1}")
                }
            }
        }

        private fun str(): String {
            pos++
            val sb = StringBuilder()
            while (true) {
                val c = next()
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> when (val e = next()) {
                        '"', '\\', '/' -> sb.append(e)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > s.length) throw JsonException("Unerwartetes Ende")
                            sb.append(s.substring(pos, pos + 4).toIntOrNull(16)?.toChar() ?: throw JsonException("Falsches \\u bei $pos"))
                            pos += 4
                        }
                        else -> throw JsonException("Falsches Escape '\\$e' bei ${pos - 1}")
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun num(): Double {
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] in "+-.eE")) pos++
            return s.substring(start, pos).toDoubleOrNull() ?: throw JsonException("Falsche Zahl bei $start")
        }

        private fun literal(word: String, v: Any?): Any? {
            if (!s.startsWith(word, pos)) throw JsonException("'$word' erwartet bei $pos")
            pos += word.length
            return v
        }

        private fun peek(): Char? = s.getOrNull(pos)

        private fun next(): Char {
            if (pos >= s.length) throw JsonException("Unerwartetes Ende")
            return s[pos++]
        }

        private fun expect(c: Char) {
            if (next() != c) throw JsonException("'$c' erwartet bei ${pos - 1}")
        }
    }
}

class JsonException(message: String) : Exception(message)
