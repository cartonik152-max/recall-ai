package com.recallai.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recallai.app.AppContainer
import com.recallai.app.R
import com.recallai.app.data.ApiException
import com.recallai.core.model.Difficulty
import com.recallai.core.model.EducationLevel

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }

/** ViewModel with access to the app container, without a DI framework. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val container = LocalContainer.current
    return viewModel(
        key = key,
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = create(container) as T
        },
    )
}

/** Friendly, translated text for any failure. Never shows raw errors or JSON. */
@Composable
fun errorText(e: Throwable?): String = stringResource(
    when ((e as? ApiException)?.kind) {
        ApiException.Kind.OFFLINE -> R.string.error_offline
        ApiException.Kind.NOT_CONFIGURED -> R.string.error_not_configured
        ApiException.Kind.RATE_LIMITED -> R.string.error_rate_limited
        ApiException.Kind.QUOTA -> R.string.error_quota
        ApiException.Kind.PLAN_REQUIRED -> R.string.error_plan
        ApiException.Kind.BUDGET -> R.string.error_budget
        ApiException.Kind.TIMEOUT -> R.string.error_timeout
        ApiException.Kind.GENERATION -> R.string.error_generation
        ApiException.Kind.SERVICE -> R.string.error_service
        else -> R.string.error_generic
    },
)

@Composable
fun levelLabel(l: EducationLevel): String = stringResource(
    when (l) {
        EducationLevel.PRIMARY -> R.string.level_primary
        EducationLevel.MIDDLE_SCHOOL -> R.string.level_middle
        EducationLevel.HIGH_SCHOOL -> R.string.level_high
        EducationLevel.UNIVERSITY -> R.string.level_university
        EducationLevel.OTHER -> R.string.level_other
    },
)

@Composable
fun difficultyLabel(d: Difficulty): String = stringResource(
    when (d) {
        Difficulty.EASY -> R.string.difficulty_easy
        Difficulty.MEDIUM -> R.string.difficulty_medium
        Difficulty.HARD -> R.string.difficulty_hard
    },
)

/** Fictional, subject-specialised AI teacher personas (clearly labelled as AI everywhere). */
data class Persona(val id: String, val nameRes: Int, val subjectRes: Int, val subjectKey: String)

val PERSONAS = listOf(
    Persona("ada", R.string.persona_ada, R.string.persona_ada_subject, "math"),
    Persona("leo", R.string.persona_leo, R.string.persona_leo_subject, "science"),
    Persona("mira", R.string.persona_mira, R.string.persona_mira_subject, "humanities"),
)

fun persona(id: String) = PERSONAS.firstOrNull { it.id == id } ?: PERSONAS.first()

@Composable
fun formatDuration(seconds: Long): String {
    val m = (seconds / 60).toInt()
    return if (m >= 60) stringResource(R.string.duration_hm, m / 60, m % 60) else stringResource(R.string.duration_m, m)
}
