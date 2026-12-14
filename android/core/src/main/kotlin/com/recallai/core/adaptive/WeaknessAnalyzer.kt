package com.recallai.core.adaptive

import com.recallai.core.grading.AnswerGrader
import com.recallai.core.model.ConceptResult
import com.recallai.core.model.StudyEvent
import kotlin.math.exp
import kotlin.math.min

/**
 * Turns real answer history into concept-level statistics and weaknesses. This is the heart of the
 * connected learning system: quizzes write concept results, and flashcards, the AI Teacher and Panic
 * Mode all read the weaknesses computed here. Nothing is estimated beyond the recorded answers.
 */
object WeaknessAnalyzer {

    data class ConceptStat(
        val concept: String,
        val subject: String,
        val attempts: Int,
        val correct: Int,
        val lastSeen: Long,
        /** Recency-weighted accuracy in [0,1]; recent answers count more. */
        val weightedAccuracy: Double,
        /** Correct answers in a row at the end of the history. */
        val currentStreak: Int,
    ) {
        val misses: Int get() = attempts - correct
        val accuracy: Double get() = if (attempts == 0) 0.0 else correct.toDouble() / attempts
    }

    data class Weakness(val concept: String, val subject: String, val score: Double, val stat: ConceptStat)

    /** Concept keys are compared case- and accent-insensitively so "Gravitational force" == "gravitational  force". */
    fun key(concept: String): String = AnswerGrader.normalize(concept)

    fun allResults(events: List<StudyEvent>): List<ConceptResult> =
        events.flatMap { it.conceptResults }.filter { it.concept.isNotBlank() }

    fun stats(results: List<ConceptResult>, halfLifeDays: Double = 14.0): List<ConceptStat> {
        if (results.isEmpty()) return emptyList()
        val newest = results.maxOf { it.at }
        return results.groupBy { key(it.concept) }.map { (_, rs) ->
            val sorted = rs.sortedBy { it.at }
            var wSum = 0.0
            var wCorrect = 0.0
            for (r in sorted) {
                val ageDays = (newest - r.at).toDouble() / 86_400_000.0
                val w = exp(-ageDays * Math.log(2.0) / halfLifeDays)
                wSum += w
                if (r.correct) wCorrect += w
            }
            val streak = sorted.asReversed().takeWhile { it.correct }.size
            val label = sorted.last().concept.trim()
            ConceptStat(
                concept = label,
                subject = sorted.last().subject,
                attempts = sorted.size,
                correct = sorted.count { it.correct },
                lastSeen = sorted.last().at,
                weightedAccuracy = if (wSum == 0.0) 0.0 else wCorrect / wSum,
                currentStreak = streak,
            )
        }
    }

    /**
     * A concept is weak when it has at least one miss, recent accuracy is below 70% and the student
     * has not since answered it correctly three times in a row. Score grows with evidence.
     */
    fun weaknesses(results: List<ConceptResult>, subject: String? = null, limit: Int = 10): List<Weakness> =
        stats(results)
            .filter { subject == null || it.subject.equals(subject, ignoreCase = true) }
            .filter { it.misses > 0 && it.weightedAccuracy < 0.7 && it.currentStreak < 3 }
            .map { s ->
                val confidence = min(1.0, s.attempts / 4.0)
                Weakness(s.concept, s.subject, (1.0 - s.weightedAccuracy) * (0.5 + 0.5 * confidence), s)
            }
            .sortedWith(compareByDescending<Weakness> { it.score }.thenByDescending { it.stat.lastSeen })
            .take(limit)

    /** Concepts missed in one specific set of results (e.g. the quiz just finished), most-missed first. */
    fun missedIn(results: List<ConceptResult>): List<String> =
        results.filter { !it.correct && it.concept.isNotBlank() }
            .groupBy { key(it.concept) }
            .entries.sortedByDescending { it.value.size }
            .map { it.value.first().concept.trim() }

    /** Concepts answered wrongly most often overall (for the Progress screen). */
    fun frequentlyMissed(results: List<ConceptResult>, limit: Int = 5): List<ConceptStat> =
        stats(results).filter { it.misses >= 2 }
            .sortedWith(compareByDescending<ConceptStat> { it.misses }.thenBy { it.accuracy })
            .take(limit)
}
