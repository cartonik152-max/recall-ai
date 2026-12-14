package com.recallai.core.srs

import com.recallai.core.model.Flashcard
import com.recallai.core.model.SrsState
import kotlin.math.max
import kotlin.math.min

/**
 * Two-button spaced repetition (Known / Not yet), adapted from SM-2.
 *  - Known: interval grows 1 → 3 days → interval × ease. Ease rises slightly.
 *  - Not yet: card lapses, comes back in 10 minutes, ease drops (floor 1.3).
 * Difficult cards (low ease, many lapses) are automatically prioritised in the review queue.
 */
object Scheduler {
    const val MINUTE = 60_000L
    const val DAY = 86_400_000L
    const val MASTERED_INTERVAL_DAYS = 21.0
    const val RELEARN_DELAY = 10 * MINUTE

    fun review(state: SrsState, known: Boolean, now: Long): SrsState =
        if (known) {
            val reps = state.reps + 1
            val interval = when (reps) {
                1 -> 1.0
                2 -> 3.0
                else -> max(state.intervalDays * state.ease, state.intervalDays + 1.0)
            }
            state.copy(
                reps = reps,
                intervalDays = interval,
                ease = min(3.0, state.ease + 0.05),
                dueAt = now + (interval * DAY).toLong(),
                lastReviewedAt = now,
                totalReviews = state.totalReviews + 1,
            )
        } else {
            state.copy(
                reps = 0,
                intervalDays = 0.0,
                lapses = state.lapses + 1,
                ease = max(1.3, state.ease - 0.2),
                dueAt = now + RELEARN_DELAY,
                lastReviewedAt = now,
                totalReviews = state.totalReviews + 1,
            )
        }

    fun isMastered(state: SrsState) = state.intervalDays >= MASTERED_INTERVAL_DAYS
    fun isNew(state: SrsState) = state.totalReviews == 0
    fun isDue(state: SrsState, now: Long) = isNew(state) || state.dueAt <= now

    /** Higher = more urgent. Combines overdue time with how hard the card has been. */
    fun priority(state: SrsState, now: Long): Double {
        val overdueDays = max(0.0, (now - state.dueAt).toDouble() / DAY)
        val difficulty = state.lapses * 2.0 + (2.5 - state.ease) * 4.0
        return overdueDays + difficulty
    }

    /**
     * Scheduled review queue: due cards first (hardest / most overdue first), then new cards.
     */
    fun dueQueue(cards: List<Flashcard>, now: Long, limit: Int = 50): List<Flashcard> {
        val due = cards.filter { !isNew(it.srs) && it.srs.dueAt <= now }
            .sortedByDescending { priority(it.srs, now) }
        val fresh = cards.filter { isNew(it.srs) }
        return (due + fresh).take(limit)
    }

    /**
     * Free practice of everything in a deck regardless of schedule (unlimited practice is free for
     * every plan). Hard cards come first so practice time goes where it is most useful.
     */
    fun practiceQueue(cards: List<Flashcard>, now: Long): List<Flashcard> =
        cards.sortedWith(compareByDescending<Flashcard> { priority(it.srs, now) }.thenBy { it.srs.intervalDays })

    fun dueCount(cards: List<Flashcard>, now: Long) = cards.count { isDue(it.srs, now) }
}

/**
 * In-session queue: cards answered "Not yet" are re-inserted a few positions later so the student
 * sees them again before the session ends, without immediate repetition.
 */
class ReviewSession(initial: List<Flashcard>, private val reinsertGap: Int = 3) {
    private val queue = ArrayDeque(initial)
    private val seenIds = mutableSetOf<String>()
    private val sessionMisses = mutableMapOf<String, Int>()
    private companion object { const val MAX_RESHOWS = 2 }
    var knownCount = 0; private set
    var notYetCount = 0; private set
    val reviewedIds: Set<String> get() = seenIds

    val current: Flashcard? get() = queue.firstOrNull()
    val remaining: Int get() = queue.size
    val isFinished: Boolean get() = queue.isEmpty()

    /** Applies the answer to the current card and returns its updated version. */
    fun answer(known: Boolean, now: Long): Flashcard? {
        val card = queue.removeFirstOrNull() ?: return null
        seenIds += card.id
        val updated = card.copy(srs = Scheduler.review(card.srs, known, now))
        if (known) knownCount++ else {
            notYetCount++
            val misses = (sessionMisses[card.id] ?: 0) + 1
            sessionMisses[card.id] = misses
            // Re-show up to twice per session; after that the schedule takes over (avoids endless loops).
            if (misses <= MAX_RESHOWS) queue.add(min(reinsertGap, queue.size), updated)
        }
        return updated
    }
}
