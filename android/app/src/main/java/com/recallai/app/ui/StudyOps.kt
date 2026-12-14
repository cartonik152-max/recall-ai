package com.recallai.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.recallai.app.AppContainer
import com.recallai.app.R
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.RecallTextField
import com.recallai.app.ui.components.SelectChip
import com.recallai.app.ui.components.Tone
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.adaptive.AdaptivePlanner
import com.recallai.core.adaptive.WeaknessAnalyzer
import com.recallai.core.billing.Entitlements
import com.recallai.core.billing.Feature
import com.recallai.core.json.JsonValue
import com.recallai.core.model.ActivityKind
import com.recallai.core.model.ConceptResult
import com.recallai.core.model.Quiz
import com.recallai.core.model.QuizAttempt
import com.recallai.core.model.StudyEvent
import com.recallai.core.model.Verdict
import kotlinx.coroutines.launch

/** Operations shared by features: this is where the four features get connected. */
object StudyOps {

    fun subjectOf(subject: String, topic: String) = subject.trim().ifBlank { topic.trim() }

    /** Only verified verdicts count toward statistics and weaknesses. */
    fun quizEvent(quiz: Quiz, attempt: QuizAttempt): StudyEvent {
        val byId = quiz.questions.associateBy { it.id }
        val graded = attempt.answers.filter { it.verdict != Verdict.UNVERIFIED }
        val subject = subjectOf(quiz.subject, quiz.topic)
        return StudyEvent(
            id = attempt.id, kind = ActivityKind.QUIZ, subject = subject, topic = quiz.topic,
            startedAt = attempt.startedAt, activeSeconds = attempt.activeSeconds,
            questionsAnswered = graded.size, correct = graded.count { it.verdict == Verdict.CORRECT },
            conceptResults = graded.mapNotNull { a ->
                val q = byId[a.questionId] ?: return@mapNotNull null
                if (q.concept.isBlank()) null else ConceptResult(q.concept, subject, a.verdict == Verdict.CORRECT, a.answeredAt)
            },
            refId = quiz.id,
        )
    }

    /** Weak concepts to prioritise (empty when the student switched learning memory off). */
    fun focusConcepts(c: AppContainer, subject: String?): List<String> {
        val s = c.settings.settings.value
        if (!s.learningMemory) return emptyList()
        val depth = Entitlements.quota(c.plan.value).personalizationDepth
        val results = WeaknessAnalyzer.allResults(c.repo.data.value.events)
        val forSubject = WeaknessAnalyzer.weaknesses(results, subject = subject?.takeIf { it.isNotBlank() }, limit = depth)
        val list = if (forSubject.isNotEmpty()) forSubject else if (subject.isNullOrBlank()) emptyList() else WeaknessAnalyzer.weaknesses(results, limit = depth)
        return list.map { it.concept }
    }

    fun learnerProfile(c: AppContainer, subject: String?): JsonValue? {
        val s = c.settings.settings.value
        val d = c.repo.data.value
        return AdaptivePlanner.learnerProfile(
            d.events, d.decks.flatMap { it.cards }, s.learningMemory,
            Entitlements.quota(c.plan.value).personalizationDepth, subject?.takeIf { it.isNotBlank() },
        )
    }
}

/**
 * Study material input: paste text (free), or a photo / PDF read on the device (Pro).
 */
@Composable
fun MaterialInput(text: String, onText: (String) -> Unit, onNeedUpgrade: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalContainer.current
    val plan by c.plan.collectAsStateWithLifecycle()
    val canImport = Entitlements.has(plan, Feature.PHOTO_PDF_IMPORT)
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var imported by remember { mutableStateOf(false) }

    fun importFile(uri: Uri?, pdf: Boolean) {
        if (uri == null) return
        reading = true; failed = false
        scope.launch {
            val result = runCatching { if (pdf) c.materials.readPdf(uri) else c.materials.readImage(uri) }
            reading = false
            val t = result.getOrNull().orEmpty().trim()
            if (t.isEmpty()) failed = true else {
                onText((if (text.isBlank()) t else text + "\n\n" + t).take(60_000)); imported = true
            }
        }
    }

    val imageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { importFile(it, pdf = false) }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { importFile(it, pdf = true) }

    Column(modifier) {
        RecallTextField(text, onText, stringResource(R.string.label_materials), placeholder = stringResource(R.string.materials_hint), singleLine = false, minLines = 3, maxLength = 60_000)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip(stringResource(R.string.materials_add_photo), false, {
                if (canImport) imageLauncher.launch("image/*") else onNeedUpgrade()
            }, icon = RecallIcons.Camera, badge = if (canImport) null else stringResource(R.string.materials_pro))
            SelectChip(stringResource(R.string.materials_add_pdf), false, {
                if (canImport) pdfLauncher.launch(arrayOf("application/pdf")) else onNeedUpgrade()
            }, icon = RecallIcons.Document, badge = if (canImport) null else stringResource(R.string.materials_pro))
            if (text.isNotBlank()) SelectChip(stringResource(R.string.materials_remove), false, { onText(""); imported = false }, icon = RecallIcons.Close)
        }
        if (reading) { Spacer(Modifier.height(8.dp)); Text(stringResource(R.string.materials_reading), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary) }
        if (failed) { Spacer(Modifier.height(8.dp)); MessageCard(stringResource(R.string.materials_failed), tone = Tone.WARN) }
        if (imported && !reading) { Spacer(Modifier.height(8.dp)); MessageCard(stringResource(R.string.materials_scanned_note) + " " + stringResource(R.string.materials_added, text.length), tone = Tone.INFO) }
    }
}
