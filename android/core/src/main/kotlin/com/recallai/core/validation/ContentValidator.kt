package com.recallai.core.validation

import com.recallai.core.grading.AnswerGrader
import com.recallai.core.model.Question
import com.recallai.core.model.QuestionType

/**
 * Structural checks applied to every generated question on the device, as a second line of defence
 * after the server's verification pass. Questions with blocking issues are dropped; warnings are kept
 * for reporting.
 */
object ContentValidator {

    enum class Severity { BLOCKING, WARNING }
    data class Issue(val questionId: String, val severity: Severity, val code: String)
    data class Report(val accepted: List<Question>, val rejected: List<Question>, val issues: List<Issue>)

    private val AMBIGUOUS_OPTION = Regex("^(all|none|both|neither) of (the )?(above|these|them)$|^(wszystkie|żadne|zadne) (z )?(powyższych|powyzszych)$", RegexOption.IGNORE_CASE)

    fun check(question: Question): List<Issue> {
        val issues = mutableListOf<Issue>()
        fun block(code: String) = issues.add(Issue(question.id, Severity.BLOCKING, code))
        fun warn(code: String) = issues.add(Issue(question.id, Severity.WARNING, code))

        if (question.prompt.trim().length < 8) block("prompt_too_short")
        when (question.type) {
            QuestionType.MULTIPLE_CHOICE -> {
                val opts = question.options
                if (opts.size !in 3..5) block("option_count")
                if (question.correctIndex !in opts.indices) block("correct_index_out_of_range")
                val normalized = opts.map { AnswerGrader.normalize(it) }
                if (normalized.toSet().size != normalized.size) block("duplicate_options")
                if (opts.any { it.isBlank() }) block("blank_option")
                val ambiguous = opts.count { AMBIGUOUS_OPTION.matches(it.trim().trimEnd('.')) }
                if (ambiguous > 1) block("conflicting_meta_options") else if (ambiguous == 1) warn("meta_option")
                if (question.correctIndex in opts.indices && question.answer.isNotBlank() &&
                    AnswerGrader.normalize(question.answer) != normalized[question.correctIndex]
                ) block("answer_option_mismatch")
            }
            QuestionType.SHORT_ANSWER -> {
                if (question.answer.isBlank()) block("missing_answer")
                if (question.answer.length > 160) warn("long_answer")
            }
        }
        if (question.explanation.isBlank()) warn("missing_explanation")
        if (question.concept.isBlank()) warn("missing_concept")
        return issues
    }

    /** Validates a set: drops blocking issues, near-duplicate prompts and contradictory duplicates. */
    fun validateSet(questions: List<Question>): Report {
        val accepted = mutableListOf<Question>()
        val rejected = mutableListOf<Question>()
        val issues = mutableListOf<Issue>()
        for (q in questions) {
            val qi = check(q)
            issues += qi
            if (qi.any { it.severity == Severity.BLOCKING }) { rejected += q; continue }
            val dup = accepted.firstOrNull { isNearDuplicate(it.prompt, q.prompt) }
            if (dup != null) {
                val code = if (AnswerGrader.normalize(dup.answer) != AnswerGrader.normalize(q.answer)) "contradictory_duplicate" else "duplicate"
                issues += Issue(q.id, Severity.BLOCKING, code)
                rejected += q
                continue
            }
            accepted += q
        }
        return Report(accepted, rejected, issues)
    }

    fun isNearDuplicate(a: String, b: String): Boolean {
        val ta = AnswerGrader.normalize(a).split(' ').filter { it.length > 1 }.toSet()
        val tb = AnswerGrader.normalize(b).split(' ').filter { it.length > 1 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return false
        val jaccard = ta.intersect(tb).size.toDouble() / ta.union(tb).size
        return jaccard >= 0.8
    }
}
