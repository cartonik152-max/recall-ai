package com.recallai.core.ads

import com.recallai.core.billing.Feature
import com.recallai.core.billing.Entitlements
import com.recallai.core.billing.Plan

/** Where an ad slot may exist at all. */
enum class AdPlacement { AFTER_QUIZ, AFTER_FLASHCARDS, LIBRARY }

/** What the student is doing right now. */
enum class StudyContext {
    QUIZ_IN_PROGRESS, FLASHCARDS_IN_PROGRESS, TEACHER, PANIC_MODE,
    QUIZ_RESULTS, FLASHCARD_SUMMARY, LIBRARY, OTHER,
}

/**
 * Rules from the spec: ads never interrupt learning, never appear for Pro/Ultra, and only at the
 * three allowed placements. A frequency cap keeps completion screens mostly ad-free.
 */
object AdPolicy {
    const val MIN_COMPLETIONS_BETWEEN_ADS = 2

    private val allowedContext = mapOf(
        AdPlacement.AFTER_QUIZ to StudyContext.QUIZ_RESULTS,
        AdPlacement.AFTER_FLASHCARDS to StudyContext.FLASHCARD_SUMMARY,
        AdPlacement.LIBRARY to StudyContext.LIBRARY,
    )

    fun canShow(
        plan: Plan,
        placement: AdPlacement,
        context: StudyContext,
        completionsSinceLastAd: Int,
        /** False when the user's age or consent status doesn't permit ads in their region. */
        adsPermittedForUser: Boolean,
    ): Boolean {
        if (Entitlements.has(plan, Feature.AD_FREE)) return false
        if (!adsPermittedForUser) return false
        if (allowedContext[placement] != context) return false
        if (placement != AdPlacement.LIBRARY && completionsSinceLastAd < MIN_COMPLETIONS_BETWEEN_ADS) return false
        return true
    }
}
