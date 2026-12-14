package com.recallai.core.progress

import com.recallai.core.adaptive.WeaknessAnalyzer
import com.recallai.core.model.ActivityKind
import com.recallai.core.model.Deck
import com.recallai.core.model.StudyEvent
import com.recallai.core.srs.Scheduler
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * All statistics are computed from recorded activity. Where there is not enough data the result
 * says so (null / hasEnoughData = false) instead of inventing a percentage.
 */
object ProgressCalculator {

    /** Minimum answered questions before a subject accuracy is shown. */
    const val MIN_ANSWERS_FOR_ACCURACY = 5

    /** A single event can't add more than this to "time studied" (guards against an app left open). */
    const val MAX_EVENT_SECONDS = 3 * 60 * 60L

    data class DayBucket(val date: LocalDate, val seconds: Long)

    data class SubjectProgress(
        val subject: String,
        val answered: Int,
        val correct: Int,
        val activeSeconds: Long,
    ) {
        val hasEnoughData: Boolean get() = answered >= MIN_ANSWERS_FOR_ACCURACY
        val accuracy: Double? get() = if (hasEnoughData) correct.toDouble() / answered else null
    }

    sealed class Recommendation {
        data class ReviewWeakness(val concept: String, val subject: String) : Recommendation()
        data class ReviewDeck(val deckId: String, val deckTitle: String, val dueCards: Int) : Recommendation()
        object StartSomething : Recommendation()
    }

    data class Summary(
        val totalActiveSeconds: Long,
        val questionsAnswered: Int,
        val correctAnswers: Int,
        val quizAccuracy: Double?,
        val flashcardsMastered: Int,
        val totalFlashcards: Int,
        val cardsReviewed: Int,
        val last7Days: List<DayBucket>,
        val subjects: List<SubjectProgress>,
        val frequentlyMissed: List<WeaknessAnalyzer.ConceptStat>,
        val recommendation: Recommendation,
        val studyDaysStreak: Int,
    )

    fun summarize(events: List<StudyEvent>, decks: List<Deck>, now: Long, zone: ZoneId): Summary {
        val answeringEvents = events.filter { it.kind == ActivityKind.QUIZ || it.kind == ActivityKind.PANIC }
        val answered = answeringEvents.sumOf { it.questionsAnswered }
        val correct = answeringEvents.sumOf { it.correct }
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

        val perDay = events.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
            .mapValues { (_, es) -> es.sumOf { capped(it) } }
        val last7 = (6 downTo 0).map { d -> today.minusDays(d.toLong()).let { DayBucket(it, perDay[it] ?: 0L) } }

        var streak = 0
        var day = today
        if ((perDay[day] ?: 0L) == 0L) day = day.minusDays(1) // today not studied yet doesn't break the streak
        while ((perDay[day] ?: 0L) > 0L) { streak++; day = day.minusDays(1) }

        val subjects = events.filter { it.subject.isNotBlank() }
            .groupBy { it.subject.trim().lowercase() }
            .map { (_, es) ->
                val ans = es.filter { it.kind == ActivityKind.QUIZ || it.kind == ActivityKind.PANIC }
                SubjectProgress(
                    subject = es.maxBy { it.startedAt }.subject.trim(),
                    answered = ans.sumOf { it.questionsAnswered },
                    correct = ans.sumOf { it.correct },
                    activeSeconds = es.sumOf { capped(it) },
                )
            }
            .sortedByDescending { it.activeSeconds }

        val results = WeaknessAnalyzer.allResults(events)
        val allCards = decks.flatMap { it.cards }

        return Summary(
            totalActiveSeconds = events.sumOf { capped(it) },
            questionsAnswered = answered,
            correctAnswers = correct,
            quizAccuracy = if (answered > 0) correct.toDouble() / answered else null,
            flashcardsMastered = allCards.count { Scheduler.isMastered(it.srs) },
            totalFlashcards = allCards.size,
            cardsReviewed = events.sumOf { it.cardsReviewed },
            last7Days = last7,
            subjects = subjects,
            frequentlyMissed = WeaknessAnalyzer.frequentlyMissed(results),
            recommendation = recommend(events, decks, now),
            studyDaysStreak = streak,
        )
    }

    fun recommend(events: List<StudyEvent>, decks: List<Deck>, now: Long): Recommendation {
        val weak = WeaknessAnalyzer.weaknesses(WeaknessAnalyzer.allResults(events), limit = 1).firstOrNull()
        if (weak != null) return Recommendation.ReviewWeakness(weak.concept, weak.subject)
        val deck = decks.map { it to Scheduler.dueCount(it.cards, now) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
        if (deck != null) return Recommendation.ReviewDeck(deck.first.id, deck.first.title, deck.second)
        return Recommendation.StartSomething
    }

    private fun capped(e: StudyEvent) = e.activeSeconds.coerceIn(0, MAX_EVENT_SECONDS)
}
