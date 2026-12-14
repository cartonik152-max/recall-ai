package com.recallai.app.ui.panic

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.recallai.app.AppContainer
import com.recallai.app.R
import com.recallai.app.ui.components.bottomBar
import com.recallai.app.ui.components.appear
import com.recallai.app.ui.AiConsentGate
import com.recallai.app.ui.MaterialInput
import com.recallai.app.ui.Routes
import com.recallai.app.ui.StudyOps
import com.recallai.app.ui.appViewModel
import com.recallai.app.ui.components.Badge
import com.recallai.app.ui.components.ChoiceRow
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.IconBubble
import com.recallai.app.ui.components.LoadingPane
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.RecallCard
import com.recallai.app.ui.components.RecallTextField
import com.recallai.app.ui.components.ScreenHeader
import com.recallai.app.ui.components.SecondaryButton
import com.recallai.app.ui.components.SectionLabel
import com.recallai.app.ui.components.Tone
import com.recallai.app.ui.components.rememberHaptics
import com.recallai.app.ui.errorText
import com.recallai.app.ui.levelLabel
import com.recallai.app.ui.quiz.OptionRow
import com.recallai.app.ui.quiz.displayAnswer
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.grading.AnswerGrader
import com.recallai.core.model.ActivityKind
import com.recallai.core.model.ConceptResult
import com.recallai.core.model.EducationLevel
import com.recallai.core.model.PanicSectionKind
import com.recallai.core.model.PanicSession
import com.recallai.core.model.QuestionType
import com.recallai.core.model.StudyEvent
import com.recallai.core.model.Verdict
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/* ================================================================ setup */

class PanicSetupViewModel(private val c: AppContainer, topic: String, subject: String) : ViewModel() {
    var topic by mutableStateOf(topic)
    var subject by mutableStateOf(subject)
    var minutes by mutableIntStateOf(10)
    var level by mutableStateOf(c.settings.settings.value.defaultLevel)
    var material by mutableStateOf("")
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<Throwable?>(null); private set

    /** Known weak spots for this subject (learning memory). Recomputed as the student types. */
    val focus: List<String> get() = StudyOps.focusConcepts(c, StudyOps.subjectOf(subject, topic).takeIf { it.isNotBlank() })

    fun start(onReady: (String) -> Unit) {
        if (topic.isBlank() || loading) return
        loading = true; error = null
        viewModelScope.launch {
            val s = c.settings.settings.value
            runCatching { c.api.generatePanic(topic.trim(), subject.trim(), minutes, level, material, c.settings.contentLanguage(), s.ageBand, focus) }
                .onSuccess { p -> c.repo.savePanic(p); loading = false; onReady(p.id) }
                .onFailure { error = it; loading = false }
        }
    }
}

@Composable
fun PanicSetupScreen(nav: NavController, topic: String, subject: String) {
    val vm = appViewModel { PanicSetupViewModel(it, topic, subject) }
    RecallBackground(accent = RecallColors.SoftYellow) {
        if (vm.loading) { LoadingPane(listOf(stringResource(R.string.generating_panic), stringResource(R.string.generating_verify))); return@RecallBackground }
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.panic_title), onBack = { nav.popBackStack() })
            AiConsentGate(nav) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp)) {
                    ContentColumn {
                        Text(stringResource(R.string.panic_subtitle), style = MaterialTheme.typography.bodyLarge, color = RecallColors.TextSecondary)
                        Spacer(Modifier.height(16.dp))
                        RecallTextField(vm.topic, { vm.topic = it }, stringResource(R.string.label_topic), placeholder = stringResource(R.string.hint_topic_quiz))
                        Spacer(Modifier.height(12.dp))
                        RecallTextField(vm.subject, { vm.subject = it }, stringResource(R.string.label_subject), placeholder = stringResource(R.string.hint_subject), maxLength = 80)
                        SectionLabel(stringResource(R.string.panic_time), Modifier.padding(top = 16.dp))
                        ChoiceRow(listOf(5, 10, 15, 30), vm.minutes, { stringResource(R.string.panic_minutes, it) }, { vm.minutes = it })
                        SectionLabel(stringResource(R.string.label_level), Modifier.padding(top = 12.dp))
                        ChoiceRow(EducationLevel.entries, vm.level, { levelLabel(it) }, { vm.level = it })
                        val focus = vm.focus
                        if (focus.isNotEmpty()) { Spacer(Modifier.height(14.dp)); MessageCard(stringResource(R.string.panic_focus, focus.take(3).joinToString(", ")), tone = Tone.WARN) }
                        Spacer(Modifier.height(16.dp))
                        MaterialInput(vm.material, { vm.material = it }, onNeedUpgrade = { nav.navigate(Routes.PAYWALL) })
                        vm.error?.let { Spacer(Modifier.height(12.dp)); MessageCard(errorText(it), tone = Tone.ERROR) }
                        Spacer(Modifier.height(20.dp))
                    }
                }
                Column(Modifier.bottomBar().padding(20.dp)) {
                    PrimaryButton(stringResource(R.string.panic_start), { vm.start { id -> nav.navigate(Routes.panicSession(id)) { popUpTo(Routes.PANIC) { inclusive = true } } } },
                        enabled = vm.topic.isNotBlank(), icon = RecallIcons.Panic, color = RecallColors.Yellow, contentColor = RecallColors.Text)
                }
            }
        }
    }
}

/* ================================================================ session */

class PanicSessionViewModel(private val c: AppContainer, private val panicId: String) : ViewModel() {
    var session by mutableStateOf<PanicSession?>(null); private set
    var selected by mutableIntStateOf(-1)
    var text by mutableStateOf("")
    var checking by mutableStateOf(false); private set
    var verdict by mutableStateOf<Verdict?>(null); private set
    var feedback by mutableStateOf(""); private set
    var secondsLeft by mutableLongStateOf(0L); private set
    private val openedAt = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            val p = c.repo.data.first { it.loaded }.panic(panicId) ?: return@launch
            session = p
            verdict = p.finalVerdict
            text = p.finalAnswer.orEmpty()
            secondsLeft = if (p.completedAt == null) p.minutes * 60L else 0L
            while (secondsLeft > 0 && session?.completedAt == null) { delay(1000); secondsLeft-- }
        }
    }

    val answered get() = verdict != null && verdict != Verdict.UNVERIFIED

    fun check() {
        val p = session ?: return
        val q = p.finalQuestion
        checking = true
        viewModelScope.launch {
            val local = if (q.type == QuestionType.MULTIPLE_CHOICE) AnswerGrader.gradeChoice(q, selected) else AnswerGrader.gradeText(q, text)
            var v = local.toVerdict()
            if (local.outcome == AnswerGrader.Outcome.UNCERTAIN) {
                runCatching { c.api.grade(q, text, p.language) }.onSuccess { r ->
                    v = if (r.verdict == "correct") Verdict.CORRECT else Verdict.INCORRECT
                    feedback = r.feedback
                }
            }
            verdict = v
            checking = false
            if (v != Verdict.UNVERIFIED) complete(v)
        }
    }

    fun selfGrade(right: Boolean) = complete(if (right) Verdict.CORRECT else Verdict.INCORRECT)

    private fun complete(v: Verdict) {
        val p = session ?: return
        verdict = v
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val answer = if (p.finalQuestion.type == QuestionType.MULTIPLE_CHOICE) p.finalQuestion.options.getOrElse(selected) { "" } else text
            val done = p.copy(completedAt = now, finalAnswer = answer, finalVerdict = v)
            session = done
            c.repo.savePanic(done)
            val subject = StudyOps.subjectOf(p.subject, p.topic)
            c.repo.saveEvent(
                StudyEvent(
                    id = p.id, kind = ActivityKind.PANIC, subject = subject, topic = p.topic, startedAt = openedAt,
                    activeSeconds = ((now - openedAt) / 1000).coerceAtMost(p.minutes * 60L + 300),
                    questionsAnswered = 1, correct = if (v == Verdict.CORRECT) 1 else 0,
                    conceptResults = p.finalQuestion.concept.takeIf { it.isNotBlank() }?.let { listOf(ConceptResult(it, subject, v == Verdict.CORRECT, now)) } ?: emptyList(),
                    refId = p.id,
                ),
            )
        }
    }
}

/** Panic Mode never shows ads: there is deliberately no AdSlot on this screen. */
@Composable
fun PanicSessionScreen(nav: NavController, panicId: String) {
    val vm = appViewModel(key = "panic-$panicId") { PanicSessionViewModel(it, panicId) }
    val haptics = rememberHaptics()
    LaunchedEffect(vm.verdict) { vm.verdict?.let { if (it != Verdict.UNVERIFIED) haptics(it == Verdict.INCORRECT) } }
    RecallBackground(accent = RecallColors.SoftYellow) {
        val p = vm.session ?: return@RecallBackground
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(p.topic, onBack = { nav.popBackStack() }, trailing = {
                if (p.completedAt == null) {
                    val m = vm.secondsLeft / 60
                    val s = vm.secondsLeft % 60
                    Badge(
                        if (vm.secondsLeft > 0) stringResource(R.string.panic_time_left, "%d:%02d".format(m, s)) else stringResource(R.string.panic_time_up),
                        if (vm.secondsLeft in 1..59) RecallColors.SoftCoral else RecallColors.SoftYellow,
                        if (vm.secondsLeft in 1..59) RecallColors.CoralText else RecallColors.YellowText,
                    )
                }
            })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp)) {
                ContentColumn {
                    if (p.prioritizedConcepts.isNotEmpty()) {
                        MessageCard(stringResource(R.string.panic_focus, p.prioritizedConcepts.take(3).joinToString(", ")), tone = Tone.WARN)
                        Spacer(Modifier.height(12.dp))
                    }
                    p.sections.forEachIndexed { si, section ->
                        val (title, icon) = when (section.kind) {
                            PanicSectionKind.THEORY -> R.string.panic_theory to RecallIcons.Bulb
                            PanicSectionKind.DEFINITIONS -> R.string.panic_definitions to RecallIcons.Library
                            PanicSectionKind.FORMULAS -> R.string.panic_formulas to RecallIcons.Sparkle
                            PanicSectionKind.COMMON_MISTAKES -> R.string.panic_mistakes to RecallIcons.Flag
                            PanicSectionKind.KEY_FACTS -> R.string.panic_facts to RecallIcons.Star
                        }
                        RecallCard(Modifier.fillMaxWidth().padding(bottom = 12.dp).appear(si)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBubble(icon, RecallColors.SoftYellow, RecallColors.YellowText, 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                            }
                            section.items.forEach { item ->
                                Spacer(Modifier.height(10.dp))
                                Text(item.title, style = MaterialTheme.typography.titleSmall, color = RecallColors.Text)
                                Text(item.body, style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                            }
                        }
                    }

                    // Exactly one final practice question.
                    val q = p.finalQuestion
                    RecallCard(Modifier.fillMaxWidth(), color = RecallColors.Card, borderColor = RecallColors.Yellow) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(RecallIcons.Target, RecallColors.SoftGreen, RecallColors.GreenText, 34.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.panic_final), style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(q.prompt, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(12.dp))
                        val locked = vm.answered || vm.checking
                        if (q.type == QuestionType.MULTIPLE_CHOICE) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                q.options.forEachIndexed { i, o ->
                                    val wasChosen = vm.selected == i || (vm.selected < 0 && p.finalAnswer == o)
                                    OptionRow(i, o, wasChosen, vm.answered, i == q.correctIndex, enabled = !locked) { vm.selected = i }
                                }
                            }
                        } else {
                            RecallTextField(vm.text, { if (!locked) vm.text = it }, stringResource(R.string.quiz_answer_hint), singleLine = false, maxLength = 500)
                        }
                        val v = vm.verdict
                        if (v != null) {
                            Spacer(Modifier.height(12.dp))
                            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                                when (v) {
                                    Verdict.CORRECT -> MessageCard(stringResource(R.string.quiz_correct), tone = Tone.SUCCESS)
                                    Verdict.INCORRECT -> MessageCard(
                                        stringResource(R.string.panic_correction) + ": " + stringResource(R.string.quiz_correct_answer, q.displayAnswer()) +
                                            (if (q.explanation.isNotBlank()) "\n" + q.explanation else "") + (if (vm.feedback.isNotBlank()) "\n" + vm.feedback else ""),
                                        tone = Tone.ERROR,
                                    )
                                    Verdict.UNVERIFIED -> {
                                        MessageCard(stringResource(R.string.quiz_unverified_body) + "\n" + stringResource(R.string.quiz_correct_answer, q.displayAnswer()), tone = Tone.WARN)
                                        Spacer(Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            SecondaryButton(stringResource(R.string.quiz_self_wrong), { vm.selfGrade(false) }, Modifier.weight(1f))
                                            SecondaryButton(stringResource(R.string.quiz_self_right), { vm.selfGrade(true) }, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(RecallIcons.Shield, null, tint = RecallColors.TextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.panic_disclaimer), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
            Column(Modifier.bottomBar().padding(20.dp)) {
                val q = p.finalQuestion
                if (!vm.answered) {
                    PrimaryButton(stringResource(R.string.quiz_check), { vm.check() }, loading = vm.checking,
                        enabled = vm.verdict != Verdict.UNVERIFIED && (if (q.type == QuestionType.MULTIPLE_CHOICE) vm.selected >= 0 else vm.text.isNotBlank()))
                } else {
                    PrimaryButton(stringResource(R.string.panic_finish), { nav.popBackStack() })
                }
            }
        }
    }
}
