package com.recallai.core.validation

import kotlin.math.abs
import kotlin.math.max

/**
 * Safe arithmetic evaluator used to check generated calculations programmatically
 * (no reflection, no scripting engine). Supports + - * / ^, parentheses, unary minus,
 * constants pi and e, and sqrt, abs, sin, cos, tan (radians), ln, log (base 10), exp.
 */
object MathChecker {

    class MathException(message: String) : RuntimeException(message)

    fun evaluate(expression: String): Double {
        val p = P(expression.replace('×', '*').replace('÷', '/').replace('−', '-').replace(',', '.'))
        val v = p.expr()
        p.ws()
        if (p.i < p.s.length) throw MathException("Unexpected '${p.s[p.i]}'")
        if (!v.isFinite()) throw MathException("Result is not finite")
        return v
    }

    fun evaluateOrNull(expression: String): Double? = try { evaluate(expression) } catch (_: Exception) { null }

    /** True when [expression] evaluates to [expected] within a relative tolerance. */
    fun matches(expression: String, expected: Double, relTol: Double = 1e-3): Boolean {
        val v = evaluateOrNull(expression) ?: return false
        return abs(v - expected) <= max(abs(expected) * relTol, 1e-9)
    }

    private class P(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i] == ' ') i++ }
        fun peek(): Char? { ws(); return if (i < s.length) s[i] else null }

        fun expr(): Double {
            var v = term()
            while (true) {
                when (peek()) {
                    '+' -> { i++; v += term() }
                    '-' -> { i++; v -= term() }
                    else -> return v
                }
            }
        }

        fun term(): Double {
            var v = unary()
            while (true) {
                when (peek()) {
                    '*' -> { i++; v *= unary() }
                    '/' -> {
                        i++
                        val d = unary()
                        if (d == 0.0) throw MathException("Division by zero")
                        v /= d
                    }
                    else -> return v
                }
            }
        }

        fun unary(): Double = when (peek()) {
            '-' -> { i++; -unary() }
            '+' -> { i++; unary() }
            else -> power()
        }

        fun power(): Double {
            val base = atom()
            if (peek() == '^') {
                i++
                return Math.pow(base, unary())
            }
            return base
        }

        fun atom(): Double {
            val c = peek() ?: throw MathException("Unexpected end")
            if (c == '(') {
                i++
                val v = expr()
                if (peek() != ')') throw MathException("Missing ')'")
                i++
                return v
            }
            if (c.isDigit() || c == '.') {
                val start = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                if (i < s.length && (s[i] == 'e' || s[i] == 'E') && i + 1 < s.length &&
                    (s[i + 1].isDigit() || s[i + 1] == '-' || s[i + 1] == '+')
                ) {
                    i += 2
                    while (i < s.length && s[i].isDigit()) i++
                }
                return s.substring(start, i).toDoubleOrNull() ?: throw MathException("Bad number")
            }
            if (c.isLetter()) {
                val start = i
                while (i < s.length && s[i].isLetter()) i++
                val name = s.substring(start, i).lowercase()
                when (name) {
                    "pi" -> return Math.PI
                    "e" -> return Math.E
                }
                if (peek() != '(') throw MathException("Unknown name '$name'")
                i++
                val arg = expr()
                if (peek() != ')') throw MathException("Missing ')'")
                i++
                return when (name) {
                    "sqrt" -> { if (arg < 0) throw MathException("sqrt of negative"); Math.sqrt(arg) }
                    "abs" -> abs(arg)
                    "sin" -> Math.sin(arg)
                    "cos" -> Math.cos(arg)
                    "tan" -> Math.tan(arg)
                    "ln" -> { if (arg <= 0) throw MathException("ln domain"); Math.log(arg) }
                    "log" -> { if (arg <= 0) throw MathException("log domain"); Math.log10(arg) }
                    "exp" -> Math.exp(arg)
                    else -> throw MathException("Unknown function '$name'")
                }
            }
            throw MathException("Unexpected '$c'")
        }
    }
}
