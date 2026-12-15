package com.recallai.app.ui.quiz

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.recallai.app.ui.components.appear
import com.recallai.app.ui.components.Tactile
import com.recallai.app.ui.components.darken
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import com.recallai.app.ui.components.pressScale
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

    // Quizlet-style focus screen: plain background, centred content, nothing stretched.
    Box(Modifier.fillMaxSize().background(RecallColors.Background)) {
        when (vm.phase) {
            Phase.LOADING -> return@Box
            Phase.MISSING -> { LaunchedEffect(Unit) { nav.popBackStack() }; return@Box }
            Phase.FINISHING -> { LoadingPane(listOf(stringResource(R.string.quiz_checking))); return@Box }
            else -> Unit
        }
        val quiz = vm.quiz ?: return@Box
        val q = vm.current ?: return@Box
        val exam = quiz.mode == QuizMode.EXAM
        val revealed = vm.phase == Phase.FEEDBACK || vm.phase == Phase.SELF_GRADE
        val finish: () -> Unit = { vm.finish { nav.navigate(Routes.quizResults(it)) { popUpTo(Routes.QUIZ_PLAY) { inclusive = true } } } }
        val check: () -> Unit = { vm.check(onFeedback = { v -> haptics(v == Verdict.INCORRECT) }) { finish() } }

        Column(Modifier.fillMaxSize()) {
            // Header: close · "3 / 10" · progress line
            Column(Modifier.fillMaxWidth().statusBarsPadding().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 440.dp).padding(horizontal = 16.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ confirmExit = true }) { Icon(RecallIcons.Close, stringResource(R.string.action_close), tint = RecallColors.TextSecondary) }
                    Text("${vm.index + 1} / ${vm.total}", style = MaterialTheme.typography.titleMedium, color = RecallColors.Text, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Spacer(Modifier.size(48.dp))
                }
                ProgressBar((vm.index + if (revealed) 1 else 0).toFloat() / vm.total, Modifier.padding(horizontal = 8.dp), height = 6.dp)
            }

            AnimatedContent(
                targetState = vm.index,
                transitionSpec = { if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0)) else (slideInHorizontally(tween(300)) { it / 5 } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(tween(220)) { -it / 5 } + fadeOut(tween(160))) },
                modifier = Modifier.weight(1f), label = "question",
            ) { shownIndex ->
                val shown = quiz.questions.getOrNull(shownIndex) ?: q
                val live = shownIndex == vm.index
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()
                        .wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 440.dp).padding(horizontal = 28.dp, vertical = 16.dp),
                ) {
                    // Question: large serif text straight on the page (no box), like the reference quiz.
                    Column(Modifier.fillMaxWidth().appear(0)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.quiz_label_question).uppercase(), style = MaterialTheme.typography.labelSmall, color = RecallColors.TextSecondary, modifier = Modifier.weight(1f))
                            if (quiz.groundedInMaterial) Badge(stringResource(R.string.quiz_grounded), RecallColors.SoftGreen, RecallColors.GreenText)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(shown.prompt, style = MaterialTheme.typography.headlineMedium, color = RecallColors.Text)
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(
                        stringResource(if (shown.type == QuestionType.MULTIPLE_CHOICE) R.string.quiz_choose_answer else R.string.quiz_type_answer),
                        style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    if (shown.type == QuestionType.MULTIPLE_CHOICE) {
                        BoxWithConstraints {
                            val cols = if (shown.options.all { it.length <= 22 } || maxWidth >= 560.dp) 2 else 1
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                shown.options.withIndex().chunked(cols).forEach { row ->
                                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { (i, opt) ->
                                            AnswerTile(
                                                text = opt, selected = live && vm.selected == i,
                                                reveal = live && revealed && !exam, isCorrect = i == shown.correctIndex,
                                                enabled = live && vm.phase == Phase.ANSWERING,
                                                modifier = Modifier.weight(1f).fillMaxHeight().appear(1 + i),
                                            ) {
                                                vm.selected = i
                                                // Learn mode: one tap answers (like Quizlet). Exam mode: pick, then "Next".
                                                if (!exam) check()
                                            }
                                        }
                                        if (row.size < cols) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        RecallTextField(if (live) vm.text else "", { if (live && vm.phase == Phase.ANSWERING) vm.text = it }, stringResource(R.string.quiz_answer_hint), singleLine = false, maxLength = 500)
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Bottom: action button, or the feedback banner sliding up after an answer.
            Box(Modifier.bottomBar()) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = revealed,
                    enter = if (reduced) fadeIn(tween(0)) else slideInVertically(tween(280)) { it } + fadeIn(tween(200)),
                    exit = fadeOut(tween(120)),
                ) { FeedbackBanner(vm, onReport = { reporting = true }, onContinue = { if (vm.isLast) finish() else vm.advance() }) }
                if (!revealed) Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val needsButton = exam || q.type == QuestionType.SHORT_ANSWER || vm.phase == Phase.CHECKING
                    if (needsButton) PrimaryButton(
                        stringResource(when { vm.phase == Phase.CHECKING -> R.string.quiz_checking; exam && vm.isLast -> R.string.quiz_finish; exam -> R.string.quiz_next; else -> R.string.quiz_check }),
                        check, Modifier.widthIn(max = 240.dp), enabled = vm.canCheck && vm.phase == Phase.ANSWERING, loading = vm.phase == Phase.CHECKING,
                    )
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

/** Answer row: white, rounded, a radio dot on the left; teal / coral with an icon once checked. */
@Composable
private fun AnswerTile(text: String, selected: Boolean, reveal: Boolean, isCorrect: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val state = when {
        reveal && isCorrect -> 2
        reveal && selected -> 3
        selected -> 1
        else -> 0
    }
    val border by animateColorAsState(when (state) { 2 -> RecallColors.DeepGreen; 3 -> RecallColors.Coral; 1 -> RecallColors.DeepGreen; else -> RecallColors.Border }, tween(200), label = "tileBorder")
    val bg by animateColorAsState(when (state) { 2 -> RecallColors.SoftGreen; 3 -> RecallColors.SoftCoral; 1 -> RecallColors.SoftGreen; else -> RecallColors.Card }, tween(200), label = "tileBg")
    val motion = when (state) { 3 -> Modifier.shakeOnChange(state); 2 -> Modifier.popOnChange(if (reveal) state else null); else -> Modifier }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.then(motion).heightIn(min = 54.dp).pressScale(interaction, enabled).semantics { this.selected = selected }
            .clip(shape).background(bg).border(if (state == 0) 1.dp else 1.5.dp, border, shape)
            .clickable(interaction, androidx.compose.material3.ripple(), enabled = enabled, role = Role.RadioButton) { haptics(false); onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(20.dp).clip(CircleShape)
                .border(1.5.dp, when (state) { 0 -> RecallColors.BorderDark; 3 -> RecallColors.Coral; else -> RecallColors.DeepGreen }, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (state == 1 || state == 2) Box(Modifier.size(10.dp).clip(CircleShape).background(RecallColors.DeepGreen))
            if (state == 3) Box(Modifier.size(10.dp).clip(CircleShape).background(RecallColors.Coral))
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp), color = RecallColors.Text, modifier = Modifier.weight(1f))
        if (state == 2) Icon(RecallIcons.Check, null, tint = RecallColors.GreenText, modifier = Modifier.size(18.dp))
        if (state == 3) Icon(RecallIcons.Cross, null, tint = RecallColors.CoralText, modifier = Modifier.size(18.dp))
    }
}

/** Feedback banner that slides up from the bottom (green / coral / yellow for "check yourself"). */
@Composable
private fun FeedbackBanner(vm: QuizPlayViewModel, onReport: () -> Unit, onContinue: () -> Unit) {
    val q = vm.current ?: return
    val a = vm.last ?: return
    val selfGrade = vm.phase == Phase.SELF_GRADE
    val (bg, fg) = if (selfGrade) RecallColors.SoftYellow to RecallColors.YellowText else verdictColors(a.verdict)
    Column(
        Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 440.dp)
            .padding(horizontal = 20.dp, vertical = 14.dp)
            .shadow(8.dp, RoundedCornerShape(20.dp), ambientColor = RecallColors.Shadow, spotColor = RecallColors.Shadow)
            .clip(RoundedCornerShape(20.dp)).background(bg)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(RecallColors.Card), contentAlignment = Alignment.Center) {
                Icon(if (a.verdict == Verdict.CORRECT) RecallIcons.Check else if (selfGrade) RecallIcons.Bulb else RecallIcons.Cross, null, tint = fg, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                stringResource(when { selfGrade -> R.string.quiz_unverified_title; a.verdict == Verdict.CORRECT -> R.string.quiz_correct; else -> R.string.quiz_incorrect }),
                style = MaterialTheme.typography.titleMedium, color = fg, modifier = Modifier.weight(1f),
            )
            IconButton(onReport) { Icon(RecallIcons.Flag, stringResource(R.string.quiz_report), tint = fg.copy(alpha = 0.7f), modifier = Modifier.size(20.dp)) }
        }
        if (selfGrade) Text(stringResource(R.string.quiz_unverified_body), style = MaterialTheme.typography.bodyMedium, color = RecallColors.Text, modifier = Modifier.padding(top = 6.dp))
        if (a.verdict != Verdict.CORRECT || q.type == QuestionType.SHORT_ANSWER) {
            Text(stringResource(R.string.quiz_correct_answer, q.displayAnswer()), style = MaterialTheme.typography.titleSmall, color = RecallColors.Text, modifier = Modifier.padding(top = 8.dp))
        }
        if (a.feedback.isNotBlank()) Text(a.feedback, style = MaterialTheme.typography.bodyMedium, color = RecallColors.Text, modifier = Modifier.padding(top = 6.dp))
        if (q.explanation.isNotBlank()) Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary, modifier = Modifier.padding(top = 4.dp), maxLines = 4)
        Spacer(Modifier.height(12.dp))
        if (selfGrade) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(stringResource(R.string.quiz_self_wrong), { vm.selfGrade(false) }, Modifier.weight(1f))
            PrimaryButton(stringResource(R.string.quiz_self_right), { vm.selfGrade(true) }, Modifier.weight(1f))
        } else PrimaryButton(
            stringResource(if (vm.isLast) R.string.quiz_finish else R.string.action_continue), onContinue,
            Modifier.align(Alignment.End).widthIn(max = 170.dp),
            color = if (a.verdict == Verdict.CORRECT) RecallColors.DeepGreen else RecallColors.CoralText,
        )
    }
}
