package com.recallai.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.recallai.app.R
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.Routes
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.IconBubble
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.ProgressBar
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.RecallCard
import com.recallai.app.ui.components.SectionLabel
import com.recallai.app.ui.components.appear
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.billing.Plan
import com.recallai.core.progress.ProgressCalculator
import java.time.LocalTime

/** Something the student opened before: a deck or a quiz, newest first. */
private data class RecentItem(val title: String, val subtitle: String, val icon: ImageVector, val at: Long, val open: () -> Unit)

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

    val decks = data.decks.map { d ->
        RecentItem(d.title, pluralStringResource(R.plurals.count_cards, d.cards.size, d.cards.size) + " · " + d.subject, RecallIcons.Cards, d.updatedAt) { nav.navigate(Routes.cardsReview(d.id, all = false)) }
    }
    val quizzes = data.quizzes.filter { it.parentQuizId == null }.map { q ->
        RecentItem(q.title, pluralStringResource(R.plurals.count_questions, q.questions.size, q.questions.size) + " · " + q.subject, RecallIcons.Quiz, q.createdAt) { nav.navigate(Routes.quizPlay(q.id)) }
    }
    val recent = (decks + quizzes).sortedByDescending { it.at }.take(3)

    RecallBackground {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
            ContentColumn {
                // Greeting + plan pill
                Row(Modifier.appear(0), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.home_subtitle), style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
                        Text(
                            stringResource(if (hour < 12) R.string.home_morning else if (hour < 18) R.string.home_afternoon else R.string.home_evening),
                            style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() },
                        )
                    }
                    PlanPill(plan) { nav.navigate(Routes.PAYWALL) }
                }
                if (streak > 1) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.clip(com.recallai.app.ui.components.RecallShapes.Small).background(RecallColors.SoftYellow).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(RecallIcons.Flame, null, tint = RecallColors.YellowText, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(pluralStringResource(R.plurals.streak_days, streak, streak), style = MaterialTheme.typography.labelMedium, color = RecallColors.YellowText)
                    }
                }

                // "Back to it": the one recommended next step, from real activity.
                SectionLabel(stringResource(R.string.home_recommended), Modifier.padding(top = 18.dp))
                Box(Modifier.appear(1)) {
                    BackToItCard(rec, data.decks.firstOrNull { (rec as? ProgressCalculator.Recommendation.ReviewDeck)?.deckId == it.id }) {
                        when (rec) {
                            is ProgressCalculator.Recommendation.ReviewWeakness -> nav.navigate(Routes.quizNew(rec.concept, rec.subject))
                            is ProgressCalculator.Recommendation.ReviewDeck -> nav.navigate(Routes.cardsReview(rec.deckId, all = false))
                            ProgressCalculator.Recommendation.StartSomething -> nav.navigate(Routes.quizNew())
                        }
                    }
                }

                if (resume != null) {
                    Spacer(Modifier.height(10.dp))
                    ListRow(
                        stringResource(R.string.home_resume_quiz, resume.first.title), stringResource(R.string.home_resume), RecallIcons.Retry,
                        Modifier.appear(2),
                    ) { nav.navigate(Routes.quizPlay(resume.first.id)) }
                }

                // Study tools
                SectionLabel(stringResource(R.string.home_tools), Modifier.padding(top = 18.dp))
                BoxWithConstraints {
                    val cols = if (maxWidth > 600.dp) 4 else 2
                    val tiles = listOf(
                        Tile(R.string.feature_quiz, R.string.feature_quiz_desc, RecallIcons.Quiz) { nav.navigate(Routes.quizNew()) },
                        Tile(R.string.feature_flashcards, R.string.feature_flashcards_desc, RecallIcons.Cards) { nav.navigate(Routes.cardsNew()) },
                        Tile(R.string.feature_teacher, R.string.feature_teacher_desc, RecallIcons.Teacher) { nav.navigate(Routes.teacher()) },
                        Tile(R.string.feature_panic, R.string.feature_panic_desc, RecallIcons.Panic, highlight = true) { nav.navigate(Routes.panic()) },
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        tiles.chunked(cols).forEachIndexed { r, row ->
                            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEachIndexed { i, t -> FeatureTile(t, Modifier.weight(1f).fillMaxHeight().appear(3 + r * cols + i).testTag("tile_${t.title}")) }
                            }
                        }
                    }
                }

                if (recent.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.home_recent), Modifier.padding(top = 18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recent.forEachIndexed { i, r -> ListRow(r.title, r.subtitle, r.icon, Modifier.appear(7 + i), onClick = r.open) }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

private data class Tile(val title: Int, val desc: Int, val icon: ImageVector, val highlight: Boolean = false, val onClick: () -> Unit)

@Composable
private fun FeatureTile(t: Tile, modifier: Modifier) {
    RecallCard(modifier.heightIn(min = 118.dp), color = if (t.highlight) RecallColors.SoftYellow else RecallColors.Card, onClick = t.onClick, padding = 14.dp) {
        IconBubble(t.icon, if (t.highlight) RecallColors.Yellow else RecallColors.SoftGreen, if (t.highlight) RecallColors.Ink else RecallColors.GreenText, 38.dp)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(t.title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(2.dp))
        Text(stringResource(t.desc), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
    }
}

/** Big white card with the next step and one clear button, like a study app's "Back to it". */
@Composable
private fun BackToItCard(rec: ProgressCalculator.Recommendation, deck: com.recallai.core.model.Deck?, onGo: () -> Unit) {
    val (title, body) = when (rec) {
        is ProgressCalculator.Recommendation.ReviewWeakness -> stringResource(R.string.home_recommend_weak, rec.concept) to stringResource(R.string.home_recommend_weak_body)
        is ProgressCalculator.Recommendation.ReviewDeck -> stringResource(R.string.home_recommend_deck, rec.deckTitle) to pluralStringResource(R.plurals.count_due, rec.dueCards, rec.dueCards)
        ProgressCalculator.Recommendation.StartSomething -> stringResource(R.string.home_recommend_start) to stringResource(R.string.home_recommend_start_body)
    }
    RecallCard(padding = 18.dp) {
        Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
        if (deck != null && deck.cards.isNotEmpty()) {
            // Cards reviewed at least once: a real count, not an estimate.
            val seen = deck.cards.count { it.srs.reps > 0 }
            Spacer(Modifier.height(14.dp))
            ProgressBar(seen.toFloat() / deck.cards.size)
            Spacer(Modifier.height(6.dp))
            Text("$seen/${deck.cards.size}", style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton(stringResource(if (rec == ProgressCalculator.Recommendation.StartSomething) R.string.home_start else R.string.home_keep_going), onGo)
    }
}

@Composable
private fun ListRow(title: String, subtitle: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    RecallCard(modifier, onClick = onClick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(RecallColors.SoftGreen), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = RecallColors.GreenText, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(RecallIcons.Chevron, null, tint = RecallColors.TextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

/** Always-visible plan status in the header; on Free it is the upgrade entry point. */
@Composable
private fun PlanPill(plan: Plan, onClick: () -> Unit) {
    val free = plan == Plan.FREE
    val face = if (free) RecallColors.DeepGreen else RecallColors.SoftGreen
    com.recallai.app.ui.components.Tactile(
        Modifier, com.recallai.app.ui.components.RecallShapes.Chip, face = face,
        lip = if (free) com.recallai.app.ui.components.darken(face, 0.32f) else RecallColors.Green,
        border = if (free) null else RecallColors.Green, depth = 3.dp, onClick = onClick,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(RecallIcons.Star, null, tint = if (free) RecallColors.Yellow else RecallColors.GreenText, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(if (free) R.string.home_upgrade else when (plan) { Plan.PRO -> R.string.plan_pro; else -> R.string.plan_ultra }).uppercase(),
                style = com.recallai.app.ui.components.buttonLabelStyle(), color = if (free) Color.White else RecallColors.GreenText,
            )
        }
    }
}
