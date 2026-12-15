package com.recallai.core.json

/**
 * A small, dependency-free JSON implementation. It keeps the APK lean and lets the domain module
 * be tested without Android or third-party libraries. It is strict: malformed input throws
 * [JsonException] rather than producing partial data.
 */
sealed class JsonValue {
    data class Obj(val map: Map<String, JsonValue>) : JsonValue()
    data class Arr(val list: List<JsonValue>) : JsonValue()
    data class Str(val value: String) : JsonValue()
    data class Num(val value: Double) : JsonValue()
    data class Bool(val value: Boolean) : JsonValue()
    object Null : JsonValue()

    operator fun get(key: String): JsonValue? = (this as? Obj)?.map?.get(key)

    val stringOrNull: String? get() = (this as? Str)?.value
    val doubleOrNull: Double? get() = (this as? Num)?.value
    val intOrNull: Int? get() = (this as? Num)?.value?.let { if (it.isFinite()) it.toInt() else null }
    val longOrNull: Long? get() = (this as? Num)?.value?.let { if (it.isFinite()) it.toLong() else null }
    val boolOrNull: Boolean? get() = (this as? Bool)?.value
    val arrayOrEmpty: List<JsonValue> get() = (this as? Arr)?.list ?: emptyList()

    fun toJsonString(): String = StringBuilder().also { write(it) }.toString()

    private fun write(sb: StringBuilder) {
        when (this) {
            is Obj -> {
                sb.append('{')
                var first = true
                for ((k, v) in map) {
                    if (!first) sb.append(',')
                    first = false
                    writeString(sb, k)
                    sb.append(':')
                    v.write(sb)
                }
                sb.append('}')
            }
            is Arr -> {
                sb.append('[')
                list.forEachIndexed { i, v ->
                    if (i > 0) sb.append(',')
                    v.write(sb)
                }
                sb.append(']')
            }
            is Str -> writeString(sb, value)
            is Num -> {
                if (!value.isFinite()) sb.append("null")
                else if (value == Math.rint(value) && kotlin.math.abs(value) < 9.007199254740992E15) sb.append(value.toLong())
                else sb.append(value)
            }
            is Bool -> sb.append(value)
            Null -> sb.append("null")
        }
    }

    companion object {
        private fun writeString(sb: StringBuilder, s: String) {
            sb.append('"')
            for (c in s) {
                when (c) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    else -> if (c < ' ') sb.append(String.format("\\u%04x", c.code)) else sb.append(c)
                }
            }
            sb.append('"')
        }
    }
}

class JsonException(message: String) : RuntimeException(message)

object Json {
    fun parse(text: String): JsonValue {
        val p = Parser(text)
        p.skipWs()
        val v = p.readValue(0)
        p.skipWs()
        if (!p.atEnd()) throw JsonException("Trailing characters at ${p.pos}")
        return v
    }

    fun parseOrNull(text: String): JsonValue? = try { parse(text) } catch (_: JsonException) { null }

    private class Parser(val s: String) {
        var pos = 0
        fun atEnd() = pos >= s.length
        fun skipWs() { while (pos < s.length && s[pos].isWhitespace()) pos++ }

        fun readValue(depth: Int): JsonValue {
            if (depth > 64) throw JsonException("Nesting too deep")
            if (atEnd()) throw JsonException("Unexpected end of input")
            return when (val c = s[pos]) {
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                '"' -> JsonValue.Str(readString())
                't' -> expectWord("true", JsonValue.Bool(true))
                'f' -> expectWord("false", JsonValue.Bool(false))
                'n' -> expectWord("null", JsonValue.Null)
                else -> if (c == '-' || c.isDigit()) readNumber() else throw JsonException("Unexpected '$c' at $pos")
            }
        }

        private fun expectWord(word: String, v: JsonValue): JsonValue {
            if (!s.startsWith(word, pos)) throw JsonException("Expected $word at $pos")
            pos += word.length
            return v
        }

        private fun readObject(depth: Int): JsonValue {
            pos++ // {
            val map = LinkedHashMap<String, JsonValue>()
            skipWs()
            if (!atEnd() && s[pos] == '}') { pos++; return JsonValue.Obj(map) }
            while (true) {
                skipWs()
                if (atEnd() || s[pos] != '"') throw JsonException("Expected key at $pos")
                val key = readString()
                skipWs()
                if (atEnd() || s[pos] != ':') throw JsonException("Expected ':' at $pos")
                pos++
                skipWs()
                map[key] = readValue(depth + 1)
                skipWs()
                if (atEnd()) throw JsonException("Unterminated object")
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return JsonValue.Obj(map) }
                    else -> throw JsonException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun readArray(depth: Int): JsonValue {
            pos++ // [
            val list = ArrayList<JsonValue>()
            skipWs()
            if (!atEnd() && s[pos] == ']') { pos++; return JsonValue.Arr(list) }
            while (true) {
                skipWs()
                list.add(readValue(depth + 1))
                skipWs()
                if (atEnd()) throw JsonException("Unterminated array")
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return JsonValue.Arr(list) }
                    else -> throw JsonException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun readString(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (atEnd()) throw JsonException("Unterminated string")
                val c = s[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (atEnd()) throw JsonException("Bad escape")
                        when (val e = s[pos++]) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) throw JsonException("Bad unicode escape")
                                val hex = s.substring(pos, pos + 4)
                                sb.append(hex.toIntOrNull(16)?.toChar() ?: throw JsonException("Bad unicode escape"))
                                pos += 4
                            }
                            else -> throw JsonException("Bad escape \\$e")
                        }
                    }
                    c < ' ' -> throw JsonException("Control character in string")
                    else -> sb.append(c)
                }
            }
        }

        private fun readNumber(): JsonValue {
            val start = pos
            if (s[pos] == '-') pos++
            while (pos < s.length && (s[pos].isDigit() || s[pos] in ".eE+-")) pos++
            val d = s.substring(start, pos).toDoubleOrNull() ?: throw JsonException("Bad number at $start")
            return JsonValue.Num(d)
        }
    }
}

/** Tiny builder DSL: obj { "a" to 1; "b" to listOf("x") } */
class ObjBuilder {
    internal val map = LinkedHashMap<String, JsonValue>()
    /** A null value leaves the key out: absent and null mean the same to us, and servers often only accept "absent". */
    infix fun String.to(value: Any?) { if (value != null) map[this] = toJsonValue(value) }
}

fun obj(block: ObjBuilder.() -> Unit): JsonValue.Obj = JsonValue.Obj(ObjBuilder().apply(block).map)

fun toJsonValue(value: Any?): JsonValue = when (value) {
    null -> JsonValue.Null
    is JsonValue -> value
    is String -> JsonValue.Str(value)
    is Boolean -> JsonValue.Bool(value)
    is Int -> JsonValue.Num(value.toDouble())
    is Long -> JsonValue.Num(value.toDouble())
    is Double -> JsonValue.Num(value)
    is Float -> JsonValue.Num(value.toDouble())
    is Enum<*> -> JsonValue.Str(value.name)
    is Iterable<*> -> JsonValue.Arr(value.map { toJsonValue(it) })
    is Map<*, *> -> JsonValue.Obj(value.entries.associate { it.key.toString() to toJsonValue(it.value) })
    else -> throw IllegalArgumentException("Unsupported JSON value: ${value::class}")
}

fun JsonValue?.str(key: String, default: String = ""): String = this?.get(key)?.stringOrNull ?: default
fun JsonValue?.strOrNull(key: String): String? = this?.get(key)?.stringOrNull
fun JsonValue?.int(key: String, default: Int = 0): Int = this?.get(key)?.intOrNull ?: default
fun JsonValue?.long(key: String, default: Long = 0): Long = this?.get(key)?.longOrNull ?: default
fun JsonValue?.longOrNull(key: String): Long? = this?.get(key)?.longOrNull
fun JsonValue?.dbl(key: String, default: Double = 0.0): Double = this?.get(key)?.doubleOrNull ?: default
fun JsonValue?.dblOrNull(key: String): Double? = this?.get(key)?.doubleOrNull
fun JsonValue?.bool(key: String, default: Boolean = false): Boolean = this?.get(key)?.boolOrNull ?: default
fun JsonValue?.arr(key: String): List<JsonValue> = this?.get(key)?.arrayOrEmpty ?: emptyList()
fun JsonValue?.strings(key: String): List<String> = arr(key).mapNotNull { it.stringOrNull }

inline fun <reified E : Enum<E>> JsonValue?.enumOr(key: String, default: E): E {
    val raw = this.strOrNull(key) ?: return default
    return enumValues<E>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default
}
