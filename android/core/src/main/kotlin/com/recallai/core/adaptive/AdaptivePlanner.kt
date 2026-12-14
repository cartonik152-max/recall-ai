package com.recallai.core.adaptive

import com.recallai.core.json.JsonValue
import com.recallai.core.json.obj
import com.recallai.core.model.Flashcard
import com.recallai.core.model.Quiz
import com.recallai.core.model.QuizAttempt
import com.recallai.core.model.StudyEvent
import com.recallai.core.model.Verdict

/**
 * Builds the context that connects the four features. The AI receives concept names and simple
 * counts only — never the student's raw answers or uploaded material — and only when the student
 * has learning memory switched on.
 */
object AdaptivePlanner {

    data class PracticeRequest(
        val focusConcepts: List<String>,
        /** Prompts the student has already seen; the generator must write different questions. */
        val avoidPrompts: List<String>,
    )

    /** For "Generate targeted practice": new questions about the concepts missed in this attempt. */
    fun targetedPractice(quiz: Quiz, attempt: QuizAttempt, history: List<StudyEvent>): PracticeRequest {
        val missedIds = attempt.answers.filter { it.verdict == Verdict.INCORRECT }.map { it.questionId }.toSet()
        val missedConcepts = quiz.questions.filter { it.id in missedIds }.map { it.concept }.filter { it.isNotBlank() }
        val historyWeak = WeaknessAnalyzer.weaknesses(WeaknessAnalyzer.allResults(history), subject = quiz.subject, limit = 3)
            .map { it.concept }
        val focus = (missedConcepts + historyWeak).distinctBy { WeaknessAnalyzer.key(it) }.take(6)
        return PracticeRequest(focus, quiz.questions.map { it.prompt })
    }

    /** "Retry mistakes": the same questions the student got wrong (or couldn't verify). */
    fun mistakesOnly(quiz: Quiz, attempt: QuizAttempt): Quiz {
        val wrong = attempt.answers.filter { it.verdict != Verdict.CORRECT }.map { it.questionId }.toSet()
        return quiz.copy(questions = quiz.questions.filter { it.id in wrong })
    }

    /** Cards for concepts the student missed, so flashcards can target them. */
    fun flashcardFocus(quiz: Quiz, attempt: QuizAttempt): List<String> {
        val wrong = attempt.answers.filter { it.verdict == Verdict.INCORRECT }.map { it.questionId }.toSet()
        return quiz.questions.filter { it.id in wrong }.map { it.concept }.filter { it.isNotBlank() }
            .distinctBy { WeaknessAnalyzer.key(it) }
    }

    /** Hard flashcards also count as weak spots for the teacher and Panic Mode. */
    fun difficultCards(cards: List<Flashcard>, limit: Int = 5): List<Flashcard> =
        cards.filter { it.srs.lapses >= 2 || (it.srs.totalReviews >= 3 && it.srs.ease < 2.0) }
            .sortedByDescending { it.srs.lapses }
            .take(limit)

    /**
     * Compact learner profile sent with teacher and Panic Mode requests.
     * Returns null when the student switched learning memory off.
     */
    fun learnerProfile(
        events: List<StudyEvent>,
        cards: List<Flashcard>,
        memoryEnabled: Boolean,
        depth: Int,
        subject: String? = null,
    ): JsonValue? {
        if (!memoryEnabled || depth <= 0) return null
        val weak = WeaknessAnalyzer.weaknesses(WeaknessAnalyzer.allResults(events), subject = subject, limit = depth)
        val hardCards = difficultCards(cards, limit = depth).map { it.concept.ifBlank { it.front.take(60) } }
        if (weak.isEmpty() && hardCards.isEmpty()) return null
        return obj {
            "weakConcepts" to weak.map {
                obj {
                    "concept" to it.concept; "subject" to it.subject
                    "attempts" to it.stat.attempts; "correct" to it.stat.correct
                }
            }
            "difficultFlashcards" to hardCards
        }
    }
}
