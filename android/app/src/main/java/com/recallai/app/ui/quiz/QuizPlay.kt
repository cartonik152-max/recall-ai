package com.recallai.app.ui.quiz

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.recallai.app.AppContainer
import com.recallai.app.R
import com.recallai.app.ui.components.bottomBar
import com.recallai.app.ui.Routes
import com.recallai.app.ui.StudyOps
import com.recallai.app.ui.appViewModel
import com.recallai.app.ui.components.Badge
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.LoadingPane
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.ProgressBar
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.RecallCard
import com.recallai.app.ui.components.RecallTextField
import com.recallai.app.ui.components.RoundIconButton
import com.recallai.app.ui.components.SecondaryButton
import com.recallai.app.ui.components.rememberHaptics
import com.recallai.app.ui.components.popOnChange
import com.recallai.app.ui.components.shakeOnChange
import com.recallai.app.ui.theme.LocalRecallPrefs
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.grading.AnswerGrader
import com.recallai.core.model.QuestionAttempt
import com.recallai.core.model.QuestionType
import com.recallai.core.model.Quiz
import com.recallai.core.model.QuizAttempt
import com.recallai.core.model.QuizMode
import com.recallai.core.model.Verdict
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

enum class Phase { LOADING, ANSWERING, CHECKING, FEEDBACK, SELF_GRADE, FINISHING, MISSING }

class QuizPlayViewModel(private val c: AppContainer, private val quizId: String) : ViewModel() {
    var quiz by mutableStateOf<Quiz?>(null); private set
    var attempt by mutableStateOf<QuizAttempt?>(null); private set
    var phase by mutableStateOf(Phase.LOADING); private set
    var selected by mutableIntStateOf(-1)
    var text by mutableStateOf("")
    var last by mutableStateOf<QuestionAttempt?>(null); private set
    private var shownAt = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            val data = c.repo.data.first { it.loaded }
            val q = data.quiz(quizId)
            if (q == null || q.questions.isEmpty()) { phase = Phase.MISSING; return@launch }
            quiz = q
            attempt = data.unfinishedAttempt(quizId) ?: QuizAttempt(UUID.randomUUID().toString(), quizId, System.currentTimeMillis()).also { c.repo.saveAttempt(it) }
            phase = Phase.ANSWERING
            shownAt = System.currentTimeMillis()
        }
    }

    val index get() = attempt?.currentIndex ?: 0
    val current get() = quiz?.questions?.getOrNull(index)
    val total get() = quiz?.questions?.size ?: 0
    val isLast get() = index >= total - 1
    val canCheck get() = current?.let { if (it.type == QuestionType.MULTIPLE_CHOICE) selected >= 0 else text.isNotBlank() } == true

    private suspend fun record(a: QuestionAttempt) {
        val at = attempt ?: return
        // Active time per question is capped so an idle screen can't inflate "time studied".
        val spent = ((System.currentTimeMillis() - shownAt) / 1000).coerceIn(0, 180)
        val updated = at.copy(answers = at.answers.filterNot { it.questionId == a.questionId } + a, activeSeconds = at.activeSeconds + spent)
        attempt = updated
        c.repo.saveAttempt(updated)
    }

    /** Grades the current answer. In exam mode feedback is hidden: [onExamFinished] runs after the last answer is saved. */
    fun check(onFeedback: (Verdict) -> Unit, onExamFinished: () -> Unit) {
        val q = current ?: return
        val now = System.currentTimeMillis()
        val exam = quiz?.mode == QuizMode.EXAM
        viewModelScope.launch {
            val local = if (q.type == QuestionType.MULTIPLE_CHOICE) AnswerGrader.gradeChoice(q, selected) else AnswerGrader.gradeText(q, text)
            var answer = QuestionAttempt(q.id, if (q.type == QuestionType.MULTIPLE_CHOICE) q.options.getOrElse(selected) { "" } else text.trim(), selected, local.toVerdict(), local.method, "", now)
            if (local.outcome == AnswerGrader.Outcome.UNCERTAIN && !exam) {
                phase = Phase.CHECKING
                answer = gradeOnServer(q.id, answer)
            }
            record(answer)
            last = answer
            if (exam) { if (isLast) onExamFinished() else advance(); return@launch }
            phase = if (answer.verdict == Verdict.UNVERIFIED) Phase.SELF_GRADE else Phase.FEEDBACK
            onFeedback(answer.verdict)
        }
    }

    /** Semantic check on the server; if unreachable the answer stays UNVERIFIED for self-grading. */
    private suspend fun gradeOnServer(questionId: String, a: QuestionAttempt): QuestionAttempt {
        val q = quiz?.questions?.firstOrNull { it.id == questionId } ?: return a
        if (!c.settings.settings.value.aiAllowed) return a
        return runCatching { c.api.grade(q, a.givenAnswer, c.settings.contentLanguage()) }.fold(
            onSuccess = { r -> a.copy(verdict = if (r.verdict == "correct") Verdict.CORRECT else Verdict.INCORRECT, gradedBy = "server", feedback = r.feedback) },
            onFailure = { a },
        )
    }

    fun selfGrade(right: Boolean) {
        val a = last ?: return
        viewModelScope.launch {
            val updated = a.copy(verdict = if (right) Verdict.CORRECT else Verdict.INCORRECT, gradedBy = "self")
            record(updated); last = updated; phase = Phase.FEEDBACK
        }
    }

    fun advance() {
        val at = attempt ?: return
        if (isLast) return
        viewModelScope.launch {
            val updated = at.copy(currentIndex = at.currentIndex + 1)
            attempt = updated
            c.repo.saveAttempt(updated)
            selected = -1; text = ""; last = null; phase = Phase.ANSWERING
            shownAt = System.currentTimeMillis()
        }
    }

    fun finish(onDone: (String) -> Unit) {
        val q = quiz ?: return
        phase = Phase.FINISHING
        viewModelScope.launch {
            var at = attempt ?: return@launch
            // Exam mode: resolve uncertain short answers now (results stay hidden until the end).
            val resolved = at.answers.map { if (it.verdict == Verdict.UNVERIFIED && it.gradedBy != "self") gradeOnServer(it.questionId, it) else it }
            at = at.copy(answers = resolved, finishedAt = System.currentTimeMillis())
            c.repo.saveAttempt(at)
            c.repo.saveEvent(StudyOps.quizEvent(q, at))
                attempt = at
            onDone(at.id)
        }
    }
}

@Composable
fun QuizPlayScreen(nav: NavController, quizId: String) {
    val vm = appViewModel(key = "play-$quizId") { QuizPlayViewModel(it, quizId) }
    val haptics = rememberHaptics()
    val reduced = LocalRecallPrefs.current.reducedMotion
    var confirmExit by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }

    BackHandler(enabled = vm.phase != Phase.MISSING) { confirmExit = true }

    RecallBackground(accent = RecallColors.SoftGreen) {
        when (vm.phase) {
            Phase.LOADING -> return@RecallBackground
            Phase.MISSING -> { LaunchedEffect(Unit) { nav.popBackStack() }; return@RecallBackground }
            Phase.FINISHING -> { LoadingPane(listOf(stringResource(R.string.quiz_checking))); return@RecallBackground }
            else -> Unit
        }
        val quiz = vm.quiz ?: return@RecallBackground
        val q = vm.current ?: return@RecallBackground
        val exam = quiz.mode == QuizMode.EXAM
        val revealed = vm.phase == Phase.FEEDBACK || vm.phase == Phase.SELF_GRADE

        Column(Modifier.fillMaxSize()) {
            // Header: close + progress
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(RecallIcons.Close, stringResource(R.string.action_close), { confirmExit = true })
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.quiz_progress, vm.index + 1, vm.total), style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    ProgressBar((vm.index + if (revealed) 1 else 0).toFloat() / vm.total)
                }
            }

            AnimatedContent(
                targetState = vm.index,
                transitionSpec = { if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0)) else (slideInHorizontally(tween(280)) { it / 6 } + fadeIn(tween(280))) togetherWith fadeOut(tween(140)) },
                modifier = Modifier.weight(1f), label = "question",
            ) { shownIndex ->
                // Render the question this content slot belongs to (old and new slide independently).
                val shown = quiz.questions.getOrNull(shownIndex) ?: q
                val live = shownIndex == vm.index
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(20.dp)) {
                    ContentColumn {
                        if (quiz.groundedInMaterial) { Badge(stringResource(R.string.quiz_grounded), RecallColors.SoftGreen, RecallColors.GreenText); Spacer(Modifier.height(10.dp)) }
                        Text(shown.prompt, style = MaterialTheme.typography.headlineSmall, color = RecallColors.Text)
                        Spacer(Modifier.height(20.dp))
                        if (shown.type == QuestionType.MULTIPLE_CHOICE) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                shown.options.forEachIndexed { i, opt ->
                                    OptionRow(i, opt, live && vm.selected == i, live && revealed && !exam, i == shown.correctIndex, enabled = live && vm.phase == Phase.ANSWERING) { vm.selected = i }
                                }
                            }
                        } else {
                            RecallTextField(if (live) vm.text else "", { if (live && vm.phase == Phase.ANSWERING) vm.text = it }, stringResource(R.string.quiz_answer_hint), singleLine = false, maxLength = 500)
                        }

                        AnimatedVisibility(live && revealed, enter = if (reduced) fadeIn(tween(0)) else fadeIn() + slideInVertically { it / 4 }) {
                            Column(Modifier.padding(top = 18.dp)) { FeedbackPanel(vm, onReport = { reporting = true }) }
                        }
                    }
                }
            }

            Column(Modifier.bottomBar().padding(20.dp)) {
                when (vm.phase) {
                    Phase.ANSWERING -> PrimaryButton(stringResource(if (exam && vm.isLast) R.string.quiz_finish else if (exam) R.string.quiz_next else R.string.quiz_check), {
                        vm.check(onFeedback = { v -> haptics(v == Verdict.INCORRECT) }) {
                            vm.finish { nav.navigate(Routes.quizResults(it)) { popUpTo(Routes.QUIZ_PLAY) { inclusive = true } } }
                        }
                    }, enabled = vm.canCheck)
                    Phase.CHECKING -> PrimaryButton(stringResource(R.string.quiz_checking), {}, loading = true)
                    Phase.SELF_GRADE -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(stringResource(R.string.quiz_self_wrong), { vm.selfGrade(false) }, Modifier.weight(1f))
                        PrimaryButton(stringResource(R.string.quiz_self_right), { vm.selfGrade(true) }, Modifier.weight(1f))
                    }
                    Phase.FEEDBACK -> PrimaryButton(stringResource(if (vm.isLast) R.string.quiz_finish else R.string.quiz_next), {
                        if (vm.isLast) vm.finish { nav.navigate(Routes.quizResults(it)) { popUpTo(Routes.QUIZ_PLAY) { inclusive = true } } } else vm.advance()
                    })
                    else -> Unit
                }
            }
        }

        if (confirmExit) AlertDialog(
            onDismissRequest = { confirmExit = false },
            containerColor = RecallColors.Card,
            title = { Text(stringResource(R.string.quiz_exit_title)) },
            text = { Text(stringResource(R.string.quiz_exit_body)) },
            confirmButton = { TextButton({ confirmExit = false; nav.popBackStack() }) { Text(stringResource(R.string.quiz_exit_confirm), color = RecallColors.CoralText) } },
            dismissButton = { TextButton({ confirmExit = false }) { Text(stringResource(R.string.quiz_keep_going), color = RecallColors.GreenText) } },
        )
        if (reporting) ReportDialog(quiz.id, q) { reporting = false }
    }
}

@Composable
private fun FeedbackPanel(vm: QuizPlayViewModel, onReport: () -> Unit) {
    val q = vm.current ?: return
    val a = vm.last ?: return
    val selfGrade = vm.phase == Phase.SELF_GRADE
    val (bg, fg) = verdictColors(a.verdict)
    val motion = if (a.verdict == Verdict.INCORRECT) Modifier.shakeOnChange(a.questionId) else Modifier.popOnChange(a.questionId + a.verdict)
    RecallCard(motion, color = bg, borderColor = bg) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Icon(if (a.verdict == Verdict.CORRECT) RecallIcons.Check else if (selfGrade) RecallIcons.Bulb else RecallIcons.Cross, null, tint = fg, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(when { selfGrade -> R.string.quiz_unverified_title; a.verdict == Verdict.CORRECT -> R.string.quiz_correct; else -> R.string.quiz_incorrect }),
                style = MaterialTheme.typography.titleMedium, color = fg,
            )
        }
        if (selfGrade) { Spacer(Modifier.height(4.dp)); Text(stringResource(R.string.quiz_unverified_body), style = MaterialTheme.typography.bodyMedium, color = RecallColors.Text) }
        if (a.verdict != Verdict.CORRECT || q.type == QuestionType.SHORT_ANSWER) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.quiz_correct_answer, q.displayAnswer()), style = MaterialTheme.typography.titleSmall, color = RecallColors.Text)
        }
        if (a.feedback.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(a.feedback, style = MaterialTheme.typography.bodyMedium, color = RecallColors.Text) }
        if (q.explanation.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(q.explanation, style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary) }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onReport, modifier = Modifier.align(Alignment.End)) {
            Icon(RecallIcons.Flag, null, Modifier.size(16.dp), tint = RecallColors.TextSecondary)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.quiz_report), style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
        }
    }
}
