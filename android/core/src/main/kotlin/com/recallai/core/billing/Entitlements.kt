package com.recallai.core.billing

/**
 * Subscription plans and what they unlock. The server enforces quotas; the app uses the same table
 * to show limits honestly and to hide features the plan doesn't include.
 *
 * IMPORTANT: quota numbers are provisional. They must be re-derived from verified provider prices
 * before launch (see docs/COSTS.md). They are deliberately finite: no plan advertises unlimited AI.
 */
enum class Plan { FREE, PRO, ULTRA }

enum class Feature {
    QUIZ_GENERATION,
    FLASHCARD_GENERATION,
    PRACTICE_SAVED_MATERIALS,
    TEXT_TEACHER,
    VOICE_TEACHER,
    VIDEO_TEACHER,
    PHOTO_PDF_IMPORT,
    PANIC_MODE,
    LEARNING_PROGRESS,
    ANSWER_VERIFICATION,
    FULL_PERSONALIZATION,
    AD_FREE,
}

data class Quota(
    val quizGenerationsPerDay: Int,
    val flashcardGenerationsPerDay: Int,
    val teacherMessagesPerDay: Int,
    val panicSessionsPerDay: Int,
    val voiceMinutesPerDay: Int,
    val videoMinutesPerMonth: Int,
    /** How many weak concepts the AI receives as context (connected learning). */
    val personalizationDepth: Int,
)

object Entitlements {
    const val PRODUCT_PRO = "recall_pro"
    const val PRODUCT_ULTRA = "recall_ultra"
    const val BASE_PRO_MONTHLY = "pro-monthly"
    const val BASE_PRO_YEARLY = "pro-yearly"
    const val BASE_ULTRA_MONTHLY = "ultra-monthly"

    private val features: Map<Plan, Set<Feature>> = run {
        val free = setOf(
            Feature.QUIZ_GENERATION, Feature.FLASHCARD_GENERATION, Feature.PRACTICE_SAVED_MATERIALS,
            Feature.TEXT_TEACHER, Feature.PANIC_MODE, Feature.LEARNING_PROGRESS, Feature.ANSWER_VERIFICATION,
        )
        val pro = free + setOf(Feature.VOICE_TEACHER, Feature.PHOTO_PDF_IMPORT, Feature.FULL_PERSONALIZATION, Feature.AD_FREE)
        val ultra = pro + Feature.VIDEO_TEACHER
        mapOf(Plan.FREE to free, Plan.PRO to pro, Plan.ULTRA to ultra)
    }

    private val quotas = mapOf(
        Plan.FREE to Quota(5, 5, 25, 5, 0, 0, 3),
        Plan.PRO to Quota(40, 40, 200, 30, 60, 0, 10),
        Plan.ULTRA to Quota(80, 80, 400, 60, 120, 300, 10),
    )

    fun has(plan: Plan, feature: Feature): Boolean = feature in features.getValue(plan)
    fun quota(plan: Plan): Quota = quotas.getValue(plan)

    /** Lowest plan that unlocks a feature, for upgrade prompts. */
    fun requiredPlan(feature: Feature): Plan = Plan.entries.first { has(it, feature) }

    fun planForProduct(productId: String?): Plan = when (productId) {
        PRODUCT_ULTRA -> Plan.ULTRA
        PRODUCT_PRO -> Plan.PRO
        else -> Plan.FREE
    }

    /** With several active purchases (e.g. during an upgrade) the highest plan wins. */
    fun resolve(activeProductIds: Collection<String>): Plan =
        activeProductIds.map { planForProduct(it) }.maxByOrNull { it.ordinal } ?: Plan.FREE
}
