package com.recallai.app.ui.quiz

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.recallai.app.AppContainer
import com.recallai.app.R
import com.recallai.app.ui.components.bottomBar
import com.recallai.app.data.RecallApi
import com.recallai.app.ui.MaterialInput
import com.recallai.app.ui.Routes
import com.recallai.app.ui.StudyOps
import com.recallai.app.ui.appViewModel
import com.recallai.app.ui.components.ChoiceRow
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.LoadingPane
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.RecallTextField
import com.recallai.app.ui.components.ScreenHeader
import com.recallai.app.ui.components.SectionLabel
import com.recallai.app.ui.components.SelectChip
import com.recallai.app.ui.components.Tone
import com.recallai.app.ui.difficultyLabel
import com.recallai.app.ui.errorText
import com.recallai.app.ui.levelLabel
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.app.ui.AiConsentGate
import com.recallai.core.model.Difficulty
import com.recallai.core.model.EducationLevel
import com.recallai.core.model.QuestionType
import com.recallai.core.model.QuizMode
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth

class QuizSetupViewModel(private val c: AppContainer, topic: String, subject: String) : ViewModel() {
    var topic by mutableStateOf(topic)
    var subject by mutableStateOf(subject)
    var difficulty by mutableStateOf(Difficulty.MEDIUM)
    var count by mutableStateOf(10)
    var level by mutableStateOf(c.settings.settings.value.defaultLevel)
    var mode by mutableStateOf(QuizMode.LEARN)
    var types by mutableStateOf(setOf(QuestionType.MULTIPLE_CHOICE, QuestionType.SHORT_ANSWER))
    var material by mutableStateOf("")
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<Throwable?>(null); private set

    val canGenerate get() = topic.isNotBlank() && types.isNotEmpty() && !loading

    fun generate(onReady: (String) -> Unit) {
        if (!canGenerate) return
        loading = true; error = null
        viewModelScope.launch {
            val s = c.settings.settings.value
            runCatching {
                c.api.generateQuiz(
                    RecallApi.QuizParams(
                        topic = topic.trim(), subject = subject.trim(), difficulty = difficulty, count = count, level = level,
                        mode = mode, types = types, material = material, lang = c.settings.contentLanguage(), ageBand = s.ageBand,
                        // Connected learning: weave in known weak spots for this subject.
                        focusConcepts = StudyOps.focusConcepts(c, StudyOps.subjectOf(subject, topic)).take(3),
                    ),
                )
            }.onSuccess { quiz ->
                c.repo.saveQuiz(quiz)
                loading = false
                onReady(quiz.id)
            }.onFailure { error = it; loading = false }
        }
    }
}

@Composable
fun QuizSetupScreen(nav: NavController, topic: String, subject: String) {
    val vm = appViewModel { QuizSetupViewModel(it, topic, subject) }
    RecallBackground {
        if (vm.loading) {
            LoadingPane(listOf(stringResource(R.string.generating_quiz), stringResource(R.string.generating_verify)))
            return@RecallBackground
        }
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.quiz_setup_title), onBack = { nav.popBackStack() })
            AiConsentGate(nav) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp)) {
                    ContentColumn {
                        RecallTextField(vm.topic, { vm.topic = it }, stringResource(R.string.label_topic), placeholder = stringResource(R.string.hint_topic_quiz))
                        Spacer(Modifier.height(12.dp))
                        RecallTextField(vm.subject, { vm.subject = it }, stringResource(R.string.label_subject), placeholder = stringResource(R.string.hint_subject), maxLength = 80)

                        SectionLabel(stringResource(R.string.label_difficulty), Modifier.padding(top = 16.dp))
                        ChoiceRow(Difficulty.entries, vm.difficulty, { difficultyLabel(it) }, { vm.difficulty = it })

                        SectionLabel(stringResource(R.string.label_questions), Modifier.padding(top = 12.dp))
                        ChoiceRow(listOf(5, 10, 15, 20), vm.count, { it.toString() }, { vm.count = it })

                        SectionLabel(stringResource(R.string.label_level), Modifier.padding(top = 12.dp))
                        ChoiceRow(EducationLevel.entries, vm.level, { levelLabel(it) }, { vm.level = it })

                        SectionLabel(stringResource(R.string.label_mode), Modifier.padding(top = 12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectChip(stringResource(R.string.mode_learn), vm.mode == QuizMode.LEARN, { vm.mode = QuizMode.LEARN })
                            SelectChip(stringResource(R.string.mode_exam), vm.mode == QuizMode.EXAM, { vm.mode = QuizMode.EXAM })
                        }
                        Text(
                            stringResource(if (vm.mode == QuizMode.LEARN) R.string.mode_learn_desc else R.string.mode_exam_desc),
                            style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary, modifier = Modifier.padding(top = 6.dp),
                        )

                        SectionLabel(stringResource(R.string.label_types), Modifier.padding(top = 12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((t, label) in listOf(QuestionType.MULTIPLE_CHOICE to R.string.type_mcq, QuestionType.SHORT_ANSWER to R.string.type_short)) {
                                val on = t in vm.types
                                SelectChip(stringResource(label), on, { vm.types = if (on && vm.types.size > 1) vm.types - t else vm.types + t }, icon = if (on) RecallIcons.Check else null)
                            }
                        }

                        Spacer(Modifier.height(18.dp))
                        MaterialInput(vm.material, { vm.material = it }, onNeedUpgrade = { nav.navigate(Routes.PAYWALL) })

                        vm.error?.let { Spacer(Modifier.height(12.dp)); MessageCard(errorText(it), tone = Tone.ERROR) }
                        Spacer(Modifier.height(20.dp))
                    }
                }
                Column(Modifier.bottomBar().padding(20.dp)) {
                    PrimaryButton(stringResource(R.string.quiz_generate), {
                        vm.generate { id -> nav.navigate(Routes.quizPlay(id)) { popUpTo(Routes.QUIZ_NEW) { inclusive = true } } }
                    }, enabled = vm.canGenerate, icon = RecallIcons.Sparkle)
                }
            }
        }
    }
}
