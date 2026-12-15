package com.recallai.app.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.recallai.app.ui.theme.Fraunces
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.recallai.app.R
import com.recallai.app.ui.components.appear
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.Routes
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.EmptyState
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.ProgressBar
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.RecallCard
import com.recallai.app.ui.components.ScreenHeader
import com.recallai.app.ui.components.SectionLabel
import com.recallai.app.ui.components.StatTile
import com.recallai.app.ui.formatDuration
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.progress.ProgressCalculator
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Every number here is computed from recorded activity; nothing is estimated or predicted. */
@Composable
fun ProgressScreen(nav: NavController) {
    val c = LocalContainer.current
    val data by c.repo.data.collectAsStateWithLifecycle()
    val s = ProgressCalculator.summarize(data.events, data.decks, System.currentTimeMillis(), ZoneId.systemDefault())
    val locale = Locale.getDefault()

    RecallBackground {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.progress_title))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                ContentColumn {
                    if (data.events.isEmpty()) {
                        EmptyState(RecallIcons.Progress, stringResource(R.string.progress_empty))
                        PrimaryButton(stringResource(R.string.home_recommend_start), { nav.navigate(Routes.quizNew()) })
                        return@ContentColumn
                    }
                    // Streak hero card (dark), like the reference dashboard.
                    StreakCard(s.studyDaysStreak, Modifier.appear(0))
                    Spacer(Modifier.height(12.dp))

                    // This week: teal overview card with white bars.
                    val minutes = s.last7Days.map { it.seconds / 60f }
                    RecallCard(Modifier.appear(1), color = RecallColors.DeepGreen, padding = 18.dp) {
                        Text(stringResource(R.string.progress_week), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.progress_week_minutes, minutes.sum().roundToInt()), style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        Text(stringResource(R.string.progress_total_time, formatDuration(s.totalActiveSeconds)), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                        Spacer(Modifier.height(14.dp))
                        WeekBars(
                            minutes, s.last7Days.map { it.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale) },
                            s.last7Days.joinToString { "${it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} ${it.seconds / 60} min" },
                        )
                    }
                    Spacer(Modifier.height(12.dp))

                    // Three solid tiles.
                    Row(Modifier.appear(2).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(stringResource(R.string.stat_accuracy), s.quizAccuracy?.let { "${(it * 100).roundToInt()}%" } ?: stringResource(R.string.stat_none), RecallIcons.Target, Modifier.weight(1f).fillMaxHeight(), RecallColors.Orange)
                        StatTile(stringResource(R.string.stat_questions), s.questionsAnswered.toString(), RecallIcons.Quiz, Modifier.weight(1f).fillMaxHeight(), RecallColors.Ink)
                        StatTile(stringResource(R.string.stat_mastered), "${s.flashcardsMastered}/${s.totalFlashcards}", RecallIcons.Cards, Modifier.weight(1f).fillMaxHeight(), RecallColors.Green)
                    }

                    if (s.subjects.isNotEmpty()) {
                        SectionLabel(stringResource(R.string.progress_subjects), Modifier.padding(top = 18.dp))
                        RecallCard(Modifier.appear(3), padding = 18.dp) {
                            s.subjects.take(8).forEachIndexed { i, sub ->
                                if (i > 0) Spacer(Modifier.height(14.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(sub.subject, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Text(sub.accuracy?.let { "${(it * 100).roundToInt()}%" } ?: "", style = MaterialTheme.typography.labelMedium, color = RecallColors.GreenText)
                                }
                                Spacer(Modifier.height(6.dp))
                                val acc = sub.accuracy
                                if (acc != null) ProgressBar(acc.toFloat())
                                else Text(stringResource(R.string.progress_not_enough), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
                                Text(formatDuration(sub.activeSeconds) + " · " + pluralStringResource(R.plurals.count_questions, sub.answered, sub.answered), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
                            }
                        }
                    }

                    if (s.frequentlyMissed.isNotEmpty()) {
                        SectionLabel(stringResource(R.string.progress_misunderstood), Modifier.padding(top = 18.dp))
                        RecallCard(Modifier.appear(4), padding = 18.dp) {
                            s.frequentlyMissed.forEachIndexed { i, m ->
                                if (i > 0) Spacer(Modifier.height(10.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(m.concept, style = MaterialTheme.typography.titleSmall)
                                        Text(stringResource(R.string.progress_missed_times, m.misses) + " · " + m.subject, style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.go), style = MaterialTheme.typography.labelLarge, color = RecallColors.GreenText,
                                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { nav.navigate(Routes.quizNew(m.concept, m.subject)) }
                                            .background(RecallColors.SoftGreen).padding(horizontal = 14.dp, vertical = 10.dp))
                                }
                            }
                        }
                    }

                    SectionLabel(stringResource(R.string.progress_next), Modifier.padding(top = 18.dp))
                    when (val r = s.recommendation) {
                        is ProgressCalculator.Recommendation.ReviewWeakness -> PrimaryButton(stringResource(R.string.home_recommend_weak, r.concept), { nav.navigate(Routes.quizNew(r.concept, r.subject)) }, icon = RecallIcons.Target)
                        is ProgressCalculator.Recommendation.ReviewDeck -> PrimaryButton(stringResource(R.string.home_recommend_deck, r.deckTitle), { nav.navigate(Routes.cardsReview(r.deckId, false)) }, icon = RecallIcons.Cards)
                        ProgressCalculator.Recommendation.StartSomething -> PrimaryButton(stringResource(R.string.home_recommend_start), { nav.navigate(Routes.quizNew()) }, icon = RecallIcons.Sparkle)
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun StreakCard(days: Int, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Box(modifier.fillMaxWidth().clip(shape).background(RecallColors.Ink).semantics(mergeDescendants = true) {}) {
        // Two soft colour blobs, drawn once.
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Brush.radialGradient(listOf(RecallColors.Green.copy(alpha = 0.55f), Color.Transparent), center = Offset(size.width * 0.12f, size.height * 1.05f), radius = size.width * 0.45f), radius = size.width * 0.45f, center = Offset(size.width * 0.12f, size.height * 1.05f))
            drawCircle(Brush.radialGradient(listOf(RecallColors.Orange.copy(alpha = 0.55f), Color.Transparent), center = Offset(size.width * 0.9f, size.height * 0.95f), radius = size.width * 0.38f), radius = size.width * 0.38f, center = Offset(size.width * 0.9f, size.height * 0.95f))
        }
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(RecallIcons.Flame, null, tint = RecallColors.Yellow, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.progress_streak), style = MaterialTheme.typography.titleSmall, color = Color.White)
            }
            Spacer(Modifier.height(6.dp))
            Text(days.toString(), fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = 64.sp, lineHeight = 68.sp, color = Color.White)
            Text(pluralStringResource(R.plurals.days_word, days), style = MaterialTheme.typography.titleMedium, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.progress_streak_hint), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center)
        }
    }
}

/** Minutes per day as white bars on the teal card; today in amber. */
@Composable
private fun WeekBars(values: List<Float>, labels: List<String>, description: String) {
    val max = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
    Column(Modifier.semantics { contentDescription = description }) {
        Row(Modifier.fillMaxWidth().height(84.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i, v ->
                Box(Modifier.weight(1f).padding(horizontal = 6.dp).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().height((80 * v / max).dp.coerceAtLeast(4.dp)).clip(RoundedCornerShape(6.dp))
                            .background(if (i == values.lastIndex) RecallColors.Yellow else Color.White.copy(alpha = if (v > 0) 0.85f else 0.25f)),
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f), modifier = Modifier.weight(1f), textAlign = TextAlign.Center) }
        }
    }
}
