package com.recallai.core.ads

import com.recallai.core.billing.Entitlements
import com.recallai.core.billing.Feature
import com.recallai.core.billing.Plan

/** Where an ad may ever appear. */
enum class AdPlacement { AFTER_QUIZ, AFTER_FLASHCARDS, LIBRARY }

/** What the student is doing right now. */
enum class StudyContext {
    QUIZ_IN_PROGRESS, FLASHCARDS_IN_PROGRESS, TEACHER, PANIC_MODE,
    QUIZ_RESULTS, FLASHCARD_SUMMARY, LIBRARY, OTHER,
}

/**
 * Ad rules:
 *  - a full-screen ad after a finished quiz or flashcard session (100% chance),
 *  - at most [MAX_INTERSTITIALS_PER_DAY] full-screen ads per day,
 *  - never while studying, in the AI Teacher or in Panic Mode, never for Pro/Ultra.
 * The Library placement is Recall's own upgrade card and isn't counted toward the daily cap.
 */
object AdPolicy {
    const val MAX_INTERSTITIALS_PER_DAY = 4
    /** Probability of showing an ad after a finished session (1.0 = always, within the daily cap). */
    const val SHOW_CHANCE = 1.0

    private val allowedContext = mapOf(
        AdPlacement.AFTER_QUIZ to StudyContext.QUIZ_RESULTS,
        AdPlacement.AFTER_FLASHCARDS to StudyContext.FLASHCARD_SUMMARY,
        AdPlacement.LIBRARY to StudyContext.LIBRARY,
    )

    fun canShow(
        plan: Plan,
        placement: AdPlacement,
        context: StudyContext,
        /** Full-screen ads already shown today. */
        shownToday: Int,
        /** False when the user's age or consent status doesn't permit ads. */
        adsPermittedForUser: Boolean,
        /** Random value in [0, 1) for the show chance; injectable for tests. */
        roll: Double = 0.0,
    ): Boolean {
        if (Entitlements.has(plan, Feature.AD_FREE)) return false
        if (!adsPermittedForUser) return false
        if (allowedContext[placement] != context) return false
        if (placement == AdPlacement.LIBRARY) return true
        if (shownToday >= MAX_INTERSTITIALS_PER_DAY) return false
        return roll < SHOW_CHANCE
    }
}
