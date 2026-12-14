package com.recallai.app.ui.progress

import androidx.compose.foundation.background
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
import com.recallai.app.ui.components.BarChart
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
                    Row(Modifier.appear(0), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(stringResource(R.string.stat_time), formatDuration(s.totalActiveSeconds), RecallIcons.Clock, Modifier.weight(1f))
                        StatTile(stringResource(R.string.stat_accuracy), s.quizAccuracy?.let { "${(it * 100).roundToInt()}%" } ?: stringResource(R.string.stat_none), RecallIcons.Target, Modifier.weight(1f), RecallColors.SoftYellow, RecallColors.YellowText)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.appear(1), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(stringResource(R.string.stat_questions), s.questionsAnswered.toString(), RecallIcons.Quiz, Modifier.weight(1f), RecallColors.SoftYellow, RecallColors.YellowText)
                        StatTile(stringResource(R.string.stat_mastered), "${s.flashcardsMastered}/${s.totalFlashcards}", RecallIcons.Cards, Modifier.weight(1f))
                    }

                    SectionLabel(stringResource(R.string.progress_week), Modifier.padding(top = 18.dp))
                    RecallCard(Modifier.appear(2)) {
                        val minutes = s.last7Days.map { it.seconds / 60f }
                        BarChart(
                            minutes, s.last7Days.map { it.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale) },
                            description = s.last7Days.joinToString { "${it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} ${it.seconds / 60} min" },
                        )
                        if (s.studyDaysStreak > 0) {
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.progress_streak) + ": " + pluralStringResource(R.plurals.streak_days, s.studyDaysStreak, s.studyDaysStreak), style = MaterialTheme.typography.labelMedium, color = RecallColors.YellowText)
                        }
                    }

                    if (s.subjects.isNotEmpty()) {
                        SectionLabel(stringResource(R.string.progress_subjects), Modifier.padding(top = 18.dp))
                        RecallCard(Modifier.appear(3)) {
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
                        RecallCard(Modifier.appear(4)) {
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
