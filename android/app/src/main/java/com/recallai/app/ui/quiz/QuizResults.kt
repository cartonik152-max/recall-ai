package com.recallai.app.ui.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.recallai.app.AppContainer
import com.recallai.app.R
import com.recallai.app.ui.components.bottomBar
import com.recallai.app.ui.components.appear
import com.recallai.app.data.RecallApi
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.Routes
import com.recallai.app.ui.StudyOps
import com.recallai.app.ui.appViewModel
import com.recallai.app.ads.AdAfterSession
import com.recallai.app.ui.components.Badge
import com.recallai.app.ui.components.Celebration
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.LoadingPane
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.RecallCard
import com.recallai.app.ui.components.ScoreRing
import com.recallai.app.ui.components.ScreenHeader
import com.recallai.app.ui.components.SecondaryButton
import com.recallai.app.ui.components.SectionLabel
import com.recallai.app.ui.components.Tone
import com.recallai.app.ui.errorText
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.adaptive.AdaptivePlanner
import com.recallai.core.adaptive.WeaknessAnalyzer
import com.recallai.core.ads.AdPlacement
import com.recallai.core.ads.StudyContext
import com.recallai.core.model.QuestionType
import com.recallai.core.model.Verdict
import kotlinx.coroutines.launch
import java.util.UUID

class QuizResultsViewModel(private val c: AppContainer, val attemptId: String) : ViewModel() {
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<Throwable?>(null); private set

    private fun context() = c.repo.data.value.let { d -> d.attempts.firstOrNull { it.id == attemptId }?.let { a -> d.quiz(a.quizId)?.let { it to a } } }

    fun retryMistakes(onReady: (String) -> Unit) {
        val (quiz, attempt) = context() ?: return
        val subset = AdaptivePlanner.mistakesOnly(quiz, attempt)
        if (subset.questions.isEmpty()) return
        viewModelScope.launch {
            val retry = subset.copy(id = UUID.randomUUID().toString(), title = quiz.title, createdAt = System.currentTimeMillis(), parentQuizId = quiz.id, notes = emptyList())
            c.repo.saveQuiz(retry)
            onReady(retry.id)
        }
    }

    /** New, different questions on the concepts the student missed (never the same questions again). */
    fun targetedPractice(onReady: (String) -> Unit) {
        val (quiz, attempt) = context() ?: return
        val plan = AdaptivePlanner.targetedPractice(quiz, attempt, c.repo.data.value.events)
        busy = true; error = null
        viewModelScope.launch {
            runCatching {
                c.api.generateQuiz(
                    RecallApi.QuizParams(
                        topic = quiz.topic, subject = quiz.subject, difficulty = quiz.difficulty, count = 5, level = quiz.level,
                        mode = quiz.mode, types = quiz.questions.map { it.type }.toSet(), material = null, lang = quiz.language,
                        ageBand = c.settings.settings.value.ageBand, focusConcepts = plan.focusConcepts, avoidPrompts = plan.avoidPrompts, parentQuizId = quiz.id,
                    ),
                )
            }.onSuccess { c.repo.saveQuiz(it); busy = false; onReady(it.id) }
                .onFailure { error = it; busy = false }
        }
    }

    fun selfGrade(questionId: String, right: Boolean) {
        val (quiz, attempt) = context() ?: return
        viewModelScope.launch {
            val updated = attempt.copy(answers = attempt.answers.map { if (it.questionId == questionId) it.copy(verdict = if (right) Verdict.CORRECT else Verdict.INCORRECT, gradedBy = "self") else it })
            c.repo.saveAttempt(updated)
            c.repo.saveEvent(StudyOps.quizEvent(quiz, updated))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizResultsScreen(nav: NavController, attemptId: String) {
    val c = LocalContainer.current
    val vm = appViewModel(key = "results-$attemptId") { QuizResultsViewModel(it, attemptId) }
    val data by c.repo.data.collectAsStateWithLifecycle()
    val attempt = data.attempts.firstOrNull { it.id == attemptId }
    val quiz = attempt?.let { data.quiz(it.quizId) }
    var showReview by remember { mutableStateOf(false) }
    var reportingId by remember { mutableStateOf<String?>(null) }

    RecallBackground {
        if (attempt == null || quiz == null) return@RecallBackground
        if (vm.busy) { LoadingPane(listOf(stringResource(R.string.generating_quiz), stringResource(R.string.generating_verify))); return@RecallBackground }

        val total = quiz.questions.size
        val correct = attempt.answers.count { it.verdict == Verdict.CORRECT }
        val wrong = attempt.answers.count { it.verdict == Verdict.INCORRECT }
        val unverified = attempt.answers.count { it.verdict == Verdict.UNVERIFIED }
        val weakSpots = WeaknessAnalyzer.missedIn(StudyOps.quizEvent(quiz, attempt).conceptResults)

        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.results_title), onBack = { nav.popBackStack() })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                ContentColumn {
                    Box(Modifier.fillMaxWidth().appear(0), contentAlignment = Alignment.Center) {
                        ScoreRing(if (total == 0) 0f else correct.toFloat() / total, "$correct/$total")
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.results_score, correct, total), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.appear(1), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CountChip(stringResource(R.string.results_correct), correct, Verdict.CORRECT, Modifier.weight(1f))
                        CountChip(stringResource(R.string.results_incorrect), wrong + unverified, Verdict.INCORRECT, Modifier.weight(1f))
                    }
                    quiz.notes.forEach { note ->
                        val text = when {
                            note.startsWith("fewer_verified:") -> stringResource(R.string.results_note_fewer, note.substringAfter(':').toIntOrNull() ?: total)
                            note == "material_limited" -> stringResource(R.string.results_note_material)
                            else -> null
                        }
                        if (text != null) { Spacer(Modifier.height(10.dp)); MessageCard(text, tone = Tone.INFO) }
                    }

                    SectionLabel(stringResource(R.string.results_weaknesses), Modifier.padding(top = 18.dp))
                    if (weakSpots.isEmpty()) Text(stringResource(R.string.results_no_weakness), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                    else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        weakSpots.forEach { Badge(it, RecallColors.SoftCoral, RecallColors.CoralText) }
                    }

                    vm.error?.let { Spacer(Modifier.height(12.dp)); MessageCard(errorText(it), tone = Tone.ERROR) }

                    Spacer(Modifier.height(18.dp))
                    if (wrong + unverified > 0) {
                        PrimaryButton(stringResource(R.string.results_targeted), { vm.targetedPractice { nav.navigate(Routes.quizPlay(it)) } }, icon = RecallIcons.Target)
                        Text(stringResource(R.string.results_targeted_desc), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                        SecondaryButton(stringResource(R.string.results_retry), { vm.retryMistakes { nav.navigate(Routes.quizPlay(it)) } }, icon = RecallIcons.Retry)
                        Spacer(Modifier.height(10.dp))
                        if (wrong > 0) {
                            SecondaryButton(stringResource(R.string.results_make_cards), { nav.navigate(Routes.cardsNew(quiz.id, attempt.id)) }, icon = RecallIcons.Cards)
                            Spacer(Modifier.height(10.dp))
                        }
                        SecondaryButton(stringResource(R.string.results_ask_teacher), { nav.navigate(Routes.teacher(weakSpots.firstOrNull(), StudyOps.subjectOf(quiz.subject, quiz.topic))) }, icon = RecallIcons.Teacher)
                        Spacer(Modifier.height(10.dp))
                    }
                    SecondaryButton(stringResource(R.string.results_review), { showReview = !showReview }, icon = RecallIcons.Quiz)

                    if (showReview) {
                        Spacer(Modifier.height(12.dp))
                        quiz.questions.forEachIndexed { i, q ->
                            val a = attempt.answers.firstOrNull { it.questionId == q.id }
                            val v = a?.verdict ?: Verdict.UNVERIFIED
                            val (bg, fg) = verdictColors(v)
                            RecallCard(Modifier.padding(bottom = 10.dp), padding = 14.dp) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Badge("${i + 1}", bg, fg)
                                    Spacer(Modifier.width(8.dp))
                                    Text(q.prompt, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                }
                                Spacer(Modifier.height(6.dp))
                                if (a != null && (q.type == QuestionType.SHORT_ANSWER || v != Verdict.CORRECT)) {
                                    Text(stringResource(R.string.results_your_answer, a.givenAnswer.ifBlank { "—" }), style = MaterialTheme.typography.bodyMedium, color = fg)
                                }
                                Text(stringResource(R.string.quiz_correct_answer, q.displayAnswer()), style = MaterialTheme.typography.bodyMedium)
                                if (q.explanation.isNotBlank()) Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary, modifier = Modifier.padding(top = 4.dp))
                                if (v == Verdict.UNVERIFIED && a != null) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(stringResource(R.string.quiz_unverified_body), style = MaterialTheme.typography.bodySmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton({ vm.selfGrade(q.id, true) }) { Text(stringResource(R.string.quiz_self_right), color = RecallColors.GreenText) }
                                        TextButton({ vm.selfGrade(q.id, false) }) { Text(stringResource(R.string.quiz_self_wrong), color = RecallColors.CoralText) }
                                    }
                                }
                                TextButton({ reportingId = q.id }, modifier = Modifier.align(Alignment.End)) {
                                    Text(stringResource(R.string.quiz_report), style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Spacer(Modifier.height(16.dp))
                }
            }
            Column(Modifier.bottomBar().padding(horizontal = 20.dp, vertical = 12.dp)) {
                PrimaryButton(stringResource(R.string.action_done), { nav.popBackStack(Routes.HOME, inclusive = false).also { ok -> if (!ok) nav.popBackStack() } })
            }
        }
        Celebration(trigger = total > 0 && correct.toFloat() / total >= 0.7f)
        AdAfterSession(AdPlacement.AFTER_QUIZ, StudyContext.QUIZ_RESULTS, attempt.id)
        reportingId?.let { id -> quiz.questions.firstOrNull { it.id == id }?.let { ReportDialog(quiz.id, it) { reportingId = null } } }
    }
}

@Composable
private fun CountChip(label: String, count: Int, v: Verdict, modifier: Modifier) {
    val (bg, fg) = verdictColors(v)
    RecallCard(modifier, color = bg, borderColor = bg, padding = 12.dp) {
        Text(count.toString(), style = MaterialTheme.typography.titleLarge, color = fg)
        Text(label, style = MaterialTheme.typography.bodySmall, color = fg)
    }
}
