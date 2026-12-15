package com.recallai.app.ui.quiz

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import com.recallai.app.ui.components.pressScale
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.recallai.app.AppContainer
import com.recallai.app.R
import com.recallai.app.data.ReportResult
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.StudyOps
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.RecallTextField
import com.recallai.app.ui.components.Tone
import com.recallai.app.ui.components.rememberHaptics
import com.recallai.app.ui.components.popOnChange
import com.recallai.app.ui.components.Tactile
import com.recallai.app.ui.components.darken
import com.recallai.app.ui.components.shakeOnChange
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.grading.AnswerGrader
import com.recallai.core.model.Question
import com.recallai.core.model.QuestionType
import com.recallai.core.model.Verdict
import kotlinx.coroutines.launch

/** Option row for multiple-choice questions, with correct/incorrect states after checking. */
@Composable
fun OptionRow(index: Int, text: String, selected: Boolean, reveal: Boolean, isCorrect: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val (bg, border, fg) = when {
        reveal && isCorrect -> Triple(RecallColors.SoftGreen, RecallColors.DeepGreen, RecallColors.GreenText)
        reveal && selected -> Triple(RecallColors.SoftCoral, RecallColors.Coral, RecallColors.CoralText)
        selected -> Triple(RecallColors.SoftGreen, RecallColors.DeepGreen, RecallColors.Text)
        else -> Triple(RecallColors.Card, RecallColors.Border, RecallColors.Text)
    }
    val bgA by animateColorAsState(bg, tween(220), label = "optBg")
    val borderA by animateColorAsState(if (border == RecallColors.Border) RecallColors.BorderDark else border, tween(220), label = "optBorder")
    val revealKey = if (reveal) (if (isCorrect) "ok" else if (selected) "bad" else null) else null
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth()
            .then(if (revealKey == "bad") Modifier.shakeOnChange(revealKey) else Modifier.popOnChange(revealKey))
            .heightIn(min = 52.dp).pressScale(interaction, enabled).semantics { this.selected = selected }
            .clip(shape).background(bgA).border(1.dp, if (borderA == RecallColors.BorderDark) RecallColors.Border else borderA, shape)
            .clickable(interaction, androidx.compose.material3.ripple(), enabled = enabled, role = Role.RadioButton) { haptics(false); onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(if (selected || (reveal && isCorrect)) border.copy(alpha = 0.25f) else RecallColors.Secondary), contentAlignment = Alignment.Center) {
            if (reveal && isCorrect) Icon(RecallIcons.Check, null, tint = RecallColors.GreenText, modifier = Modifier.size(16.dp))
            else if (reveal && selected) Icon(RecallIcons.Cross, null, tint = RecallColors.CoralText, modifier = Modifier.size(16.dp))
            else Text(('A' + index).toString(), style = MaterialTheme.typography.labelSmall, color = RecallColors.TextSecondary)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = fg, modifier = Modifier.weight(1f))
    }
}

/** Correct answer text for display. */
fun Question.displayAnswer(): String = if (type == QuestionType.MULTIPLE_CHOICE) options.getOrElse(correctIndex) { answer } else answer

/**
 * "Report a problem": the server re-checks the item independently. A confirmed mistake is corrected
 * in the saved quiz and the student's answer is re-graded against the corrected key.
 */
@Composable
fun ReportDialog(quizId: String, question: Question, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ReportResult?>(null) }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = RecallColors.Card,
        title = { Text(stringResource(R.string.report_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                val r = result
                when {
                    busy -> Text(stringResource(R.string.report_checking))
                    r != null && r.confirmed -> MessageCard(stringResource(R.string.report_confirmed), tone = Tone.SUCCESS)
                    r != null -> Column {
                        Text(stringResource(R.string.report_rejected), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(r.explanation, style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                    }
                    else -> {
                        Text(question.prompt, style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                        Spacer(Modifier.height(10.dp))
                        RecallTextField(reason, { reason = it }, stringResource(R.string.report_hint), singleLine = false, minLines = 2, maxLength = 500)
                        if (failed) { Spacer(Modifier.height(8.dp)); MessageCard(stringResource(R.string.report_failed), tone = Tone.WARN) }
                    }
                }
            }
        },
        confirmButton = {
            if (result == null) TextButton(enabled = !busy, onClick = {
                busy = true; failed = false
                scope.launch {
                    runCatching { c.api.report(question, reason, c.settings.contentLanguage()) }
                        .onSuccess { r -> result = r; if (r.confirmed) applyCorrection(c, quizId, question, r) }
                        .onFailure { failed = true }
                    busy = false
                }
            }) { Text(stringResource(R.string.report_send), color = RecallColors.GreenText) }
            else TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done), color = RecallColors.GreenText) }
        },
        dismissButton = { if (result == null && !busy) TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = RecallColors.TextSecondary) } },
    )
}

suspend fun applyCorrection(c: AppContainer, quizId: String, q: Question, r: ReportResult) {
    val data = c.repo.data.value
    val quiz = data.quiz(quizId) ?: return
    val corrected = q.copy(
        answer = r.answer ?: q.answer,
        correctIndex = if (q.type == QuestionType.MULTIPLE_CHOICE && r.correctIndex in q.options.indices) r.correctIndex else q.correctIndex,
        explanation = r.correctedExplanation ?: q.explanation,
        numericAnswer = if (r.answer != null) AnswerGrader.parseNumber(r.answer).takeIf { q.numericAnswer != null } else q.numericAnswer,
    ).let { fixed -> if (fixed.type == QuestionType.MULTIPLE_CHOICE) fixed.copy(answer = fixed.options.getOrElse(fixed.correctIndex) { fixed.answer }) else fixed }
    val newQuiz = quiz.copy(questions = quiz.questions.map { if (it.id == q.id) corrected else it })
    c.repo.saveQuiz(newQuiz)
    // Re-grade every attempt's answer to this question against the corrected key.
    for (a in data.attempts.filter { it.quizId == quizId }) {
        val answers = a.answers.map { ans ->
            if (ans.questionId != q.id) ans else {
                val verdict = if (corrected.type == QuestionType.MULTIPLE_CHOICE) AnswerGrader.gradeChoice(corrected, ans.selectedIndex).toVerdict()
                else AnswerGrader.gradeText(corrected, ans.givenAnswer).toVerdict()
                ans.copy(verdict = verdict, gradedBy = "corrected")
            }
        }
        val updated = a.copy(answers = answers)
        c.repo.saveAttempt(updated)
        if (updated.isFinished) c.repo.saveEvent(StudyOps.quizEvent(newQuiz, updated))
    }
}

/** Verdict colours for small badges. */
fun verdictColors(v: Verdict): Pair<Color, Color> = when (v) {
    Verdict.CORRECT -> RecallColors.SoftGreen to RecallColors.GreenText
    Verdict.INCORRECT -> RecallColors.SoftCoral to RecallColors.CoralText
    Verdict.UNVERIFIED -> RecallColors.SoftYellow to RecallColors.YellowText
}
