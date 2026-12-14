package com.recallai.core.grading

import com.recallai.core.model.Question
import com.recallai.core.model.QuestionType
import com.recallai.core.model.Verdict
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max

/**
 * On-device answer grading.
 *
 * Design rule (from the product spec): never mark an answer incorrect just because the wording
 * differs. Text answers are therefore only ever graded CORRECT locally, or left UNCERTAIN for a
 * semantic check by the server (or, offline, by the student themselves). Only numbers and
 * multiple choice can be marked INCORRECT on the device, because those are unambiguous.
 */
object AnswerGrader {

    enum class Outcome { CORRECT, INCORRECT, UNCERTAIN }

    data class Result(val outcome: Outcome, val method: String) {
        fun toVerdict(): Verdict = when (outcome) {
            Outcome.CORRECT -> Verdict.CORRECT
            Outcome.INCORRECT -> Verdict.INCORRECT
            Outcome.UNCERTAIN -> Verdict.UNVERIFIED
        }
    }

    private val STOPWORDS = setOf(
        "a", "an", "the", "of", "to", "is", "are", "it", "its", "and", "in", "on", "for", "by", "with",
        "jest", "to", "sa", "i", "w", "na", "z", "do", "oraz", "sie",
    )

    fun gradeChoice(q: Question, selectedIndex: Int): Result =
        if (selectedIndex == q.correctIndex) Result(Outcome.CORRECT, "choice") else Result(Outcome.INCORRECT, "choice")

    fun gradeText(q: Question, given: String): Result {
        if (q.type == QuestionType.MULTIPLE_CHOICE) {
            val idx = q.options.indexOfFirst { normalize(it) == normalize(given) }
            return gradeChoice(q, idx)
        }
        if (given.isBlank()) return Result(Outcome.INCORRECT, "empty")

        // Numeric answers are graded with tolerance.
        val expectedNumber = q.numericAnswer ?: parseNumber(q.answer)
        if (expectedNumber != null && looksNumeric(q.answer, q.numericAnswer)) {
            val givenNumber = parseNumber(given)
            if (givenNumber != null) {
                val tol = q.tolerance ?: max(abs(expectedNumber) * 0.005, 1e-9)
                return if (abs(givenNumber - expectedNumber) <= tol) Result(Outcome.CORRECT, "numeric")
                else Result(Outcome.INCORRECT, "numeric")
            }
            // Text that does not contain a number: maybe a valid worded answer ("one half"). Ask the server.
            return Result(Outcome.UNCERTAIN, "numeric-unparsed")
        }

        val candidates = (listOf(q.answer) + q.acceptableAnswers).filter { it.isNotBlank() }
        val g = normalize(given)
        for (c in candidates) {
            val n = normalize(c)
            if (n == g) return Result(Outcome.CORRECT, "exact")
            if (tokenSet(n) == tokenSet(g) && tokenSet(n).isNotEmpty()) return Result(Outcome.CORRECT, "reordered")
            if (n.length >= 5 && similarity(n, g) >= 0.85) return Result(Outcome.CORRECT, "typo")
        }
        return Result(Outcome.UNCERTAIN, "needs-semantic-check")
    }

    /** Lower-case, strip accents (incl. Polish ł), punctuation and stop-words; collapse spaces. */
    fun normalize(s: String): String {
        val decomposed = Normalizer.normalize(s.lowercase().replace('ł', 'l'), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return decomposed.replace(Regex("[^\\p{L}\\p{N}.,/\\-+ ]"), " ")
            .replace(Regex("(?<!\\d)[.,](?!\\d)"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in STOPWORDS }
            .joinToString(" ")
    }

    private fun tokenSet(s: String) = s.split(' ').filter { it.isNotBlank() }.toSet()

    private fun looksNumeric(answer: String, numeric: Double?): Boolean {
        if (numeric != null) return true
        val stripped = answer.trim()
        return Regex("^[-+]?\\d[\\d\\s.,/eE^×*-]*\\s*[\\p{L}°%/^0-9·]*$").matches(stripped) && parseNumber(stripped) != null
    }

    /**
     * Extracts the leading number from text like "9.81 m/s²", "9,81", "-3", "1/2", "2.5e3", "3 × 10^8".
     * Returns null when no number is present.
     */
    fun parseNumber(text: String): Double? {
        val t = text.trim().replace('−', '-').replace(" ", "")
        Regex("^([-+]?\\d+)/(\\d+)").find(t)?.let { m ->
            val den = m.groupValues[2].toDouble()
            if (den != 0.0) return m.groupValues[1].toDouble() / den
        }
        Regex("^([-+]?\\d+(?:[.,]\\d+)?)(?:[×x*]10\\^([-+]?\\d+))").find(t)?.let { m ->
            return m.groupValues[1].replace(',', '.').toDouble() * Math.pow(10.0, m.groupValues[2].toDouble())
        }
        val m = Regex("^[-+]?(?:\\d{1,3}(?:[ ,]\\d{3})+|\\d+)?(?:[.,]\\d+)?(?:[eE][-+]?\\d+)?").find(t) ?: return null
        var raw = m.value
        if (raw.isEmpty() || raw == "-" || raw == "+") return null
        // "1,000,000" style grouping vs decimal comma "9,81"
        raw = if (Regex("^[-+]?\\d{1,3}(,\\d{3})+$").matches(raw)) raw.replace(",", "") else raw.replace(',', '.')
        return raw.toDoubleOrNull()
    }

    /** Normalised Levenshtein similarity in [0, 1]. */
    fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val prev = IntArray(b.length + 1) { it }
        val cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            System.arraycopy(cur, 0, prev, 0, cur.size)
        }
        return 1.0 - prev[b.length].toDouble() / max(a.length, b.length)
    }
}
