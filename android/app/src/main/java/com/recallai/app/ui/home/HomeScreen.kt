package com.recallai.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.recallai.app.R
import com.recallai.app.ui.components.appear
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.Routes
import com.recallai.app.ui.components.Badge
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.IconBubble
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.RecallCard
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.billing.Plan
import com.recallai.core.progress.ProgressCalculator
import java.time.LocalTime

@Composable
fun HomeScreen(nav: NavController) {
    val c = LocalContainer.current
    val data by c.repo.data.collectAsStateWithLifecycle()
    val plan by c.plan.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val rec = ProgressCalculator.recommend(data.events, data.decks, now)
    val resume = data.attempts.filter { !it.isFinished && it.answers.isNotEmpty() }.maxByOrNull { it.startedAt }?.let { a -> data.quiz(a.quizId)?.let { it to a } }
    val streak = ProgressCalculator.summarize(data.events, data.decks, now, java.time.ZoneId.systemDefault()).studyDaysStreak
    val hour = LocalTime.now().hour

    RecallBackground {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 22.dp, vertical = 16.dp)) {
            ContentColumn {
                Row(Modifier.appear(0), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(if (hour < 12) R.string.home_morning else if (hour < 18) R.string.home_afternoon else R.string.home_evening),
                            style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
                        Text(stringResource(R.string.home_subtitle), style = MaterialTheme.typography.bodyLarge, color = RecallColors.TextSecondary)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.appear(1)) { PlanStrip(plan, onClick = { nav.navigate(Routes.PAYWALL) }) }
                if (streak > 1) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(RecallIcons.Flame, null, tint = RecallColors.YellowText, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.progress_streak) + ": " + pluralStringResource(R.plurals.streak_days, streak, streak), style = MaterialTheme.typography.labelMedium, color = RecallColors.YellowText)
                    }
                }
                Spacer(Modifier.height(20.dp))

                // One primary action: the recommended next step from real activity.
                Box(Modifier.appear(2)) { RecommendationCard(rec, onClick = {
                    when (rec) {
                        is ProgressCalculator.Recommendation.ReviewWeakness -> nav.navigate(Routes.quizNew(rec.concept, rec.subject))
                        is ProgressCalculator.Recommendation.ReviewDeck -> nav.navigate(Routes.cardsReview(rec.deckId, all = false))
                        ProgressCalculator.Recommendation.StartSomething -> nav.navigate(Routes.quizNew())
                    }
                }) }

                if (resume != null) {
                    Spacer(Modifier.height(12.dp))
                    RecallCard(onClick = { nav.navigate(Routes.quizPlay(resume.first.id)) }, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(RecallIcons.Retry, RecallColors.Secondary, RecallColors.TextSecondary, 38.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.home_resume), style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
                                Text(stringResource(R.string.home_resume_quiz, resume.first.title), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            }
                            Icon(RecallIcons.Chevron, null, tint = RecallColors.TextSecondary)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                BoxWithConstraints {
                    val cols = if (maxWidth > 600.dp) 4 else 2
                    val tiles = listOf(
                        Tile(R.string.feature_quiz, R.string.feature_quiz_desc, RecallIcons.Quiz, RecallColors.SoftGreen, RecallColors.GreenText) { nav.navigate(Routes.quizNew()) },
                        Tile(R.string.feature_flashcards, R.string.feature_flashcards_desc, RecallIcons.Cards, RecallColors.SoftGreen, RecallColors.GreenText) { nav.navigate(Routes.cardsNew()) },
                        Tile(R.string.feature_teacher, R.string.feature_teacher_desc, RecallIcons.Teacher, RecallColors.SoftGreen, RecallColors.GreenText) { nav.navigate(Routes.teacher()) },
                        Tile(R.string.feature_panic, R.string.feature_panic_desc, RecallIcons.Panic, RecallColors.SoftYellow, RecallColors.YellowText, highlight = true) { nav.navigate(Routes.panic()) },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        tiles.chunked(cols).forEachIndexed { r, row ->
                            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEachIndexed { i, t -> FeatureTile(t, Modifier.weight(1f).fillMaxHeight().appear(3 + r * cols + i).testTag("tile_${t.title}")) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private data class Tile(val title: Int, val desc: Int, val icon: ImageVector, val bg: Color, val fg: Color, val highlight: Boolean = false, val onClick: () -> Unit)

@Composable
private fun FeatureTile(t: Tile, modifier: Modifier) {
    RecallCard(
        modifier.heightIn(min = 112.dp), color = if (t.highlight) RecallColors.SoftYellow.copy(alpha = 0.55f) else RecallColors.Card,
        borderColor = if (t.highlight) RecallColors.Yellow else RecallColors.Border, onClick = t.onClick, padding = 13.dp,
    ) {
        Box(Modifier.fillMaxWidth()) {
            // Small illustrative motif in the corner of each tile.
            Canvas(Modifier.size(34.dp).align(Alignment.TopEnd)) {
                drawCircle(t.bg.copy(alpha = 0.7f), radius = size.minDimension / 2, center = Offset(size.width * 0.75f, size.height * 0.25f))
            }
            IconBubble(t.icon, t.bg, t.fg, 36.dp)
        }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(t.title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(2.dp))
        Text(stringResource(t.desc), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
    }
}

@Composable
private fun RecommendationCard(rec: ProgressCalculator.Recommendation, onClick: () -> Unit) {
    val (title, body, icon) = when (rec) {
        is ProgressCalculator.Recommendation.ReviewWeakness -> Triple(stringResource(R.string.home_recommend_weak, rec.concept), stringResource(R.string.home_recommend_weak_body), RecallIcons.Target)
        is ProgressCalculator.Recommendation.ReviewDeck -> Triple(stringResource(R.string.home_recommend_deck, rec.deckTitle), pluralStringResource(R.plurals.count_due, rec.dueCards, rec.dueCards), RecallIcons.Cards)
        ProgressCalculator.Recommendation.StartSomething -> Triple(stringResource(R.string.home_recommend_start), stringResource(R.string.home_recommend_start_body), RecallIcons.Sparkle)
    }
    RecallCard(color = RecallColors.DeepGreen, borderColor = RecallColors.DeepGreen, onClick = onClick) {
        Text(stringResource(R.string.home_recommended), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(icon, null, tint = RecallColors.SoftYellow, modifier = Modifier.size(26.dp)) }
        }
    }
}

/** Always-visible plan status; on Free it doubles as the upgrade entry point. */
@Composable
private fun PlanStrip(plan: Plan, onClick: () -> Unit) {
    val free = plan == Plan.FREE
    RecallCard(
        color = if (free) RecallColors.SoftYellow else RecallColors.SoftGreen,
        borderColor = if (free) RecallColors.Yellow else RecallColors.Green,
        padding = 12.dp, onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(RecallIcons.Star, RecallColors.Card, if (free) RecallColors.YellowText else RecallColors.GreenText, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(when (plan) { Plan.FREE -> R.string.plan_free; Plan.PRO -> R.string.plan_pro; Plan.ULTRA -> R.string.plan_ultra }), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(if (free) R.string.home_plan_free_hint else R.string.home_plan_paid_hint), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
            }
            if (free) Badge(stringResource(R.string.home_upgrade), RecallColors.DeepGreen, Color.White)
            else Icon(RecallIcons.Chevron, null, tint = RecallColors.TextSecondary)
        }
    }
}
