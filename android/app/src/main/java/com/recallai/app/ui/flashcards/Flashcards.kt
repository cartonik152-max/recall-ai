package com.recallai.app.ui.flashcards

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.recallai.app.AppContainer
import com.recallai.app.R
import com.recallai.app.ui.components.bottomBar
import com.recallai.app.ui.AiConsentGate
import com.recallai.app.ui.MaterialInput
import com.recallai.app.ui.Routes
import com.recallai.app.ui.StudyOps
import com.recallai.app.ui.appViewModel
import com.recallai.app.ads.AdAfterSession
import com.recallai.app.ui.components.Celebration
import com.recallai.app.ui.components.ChoiceRow
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.EmptyState
import com.recallai.app.ui.components.LoadingPane
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.ProgressBar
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
import com.recallai.app.ui.theme.Fraunces
import com.recallai.app.ui.theme.LocalRecallPrefs
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.adaptive.AdaptivePlanner
import com.recallai.core.ads.AdPlacement
import com.recallai.core.ads.StudyContext
import com.recallai.core.model.ActivityKind
import com.recallai.core.model.ConceptResult
import com.recallai.core.model.Deck
import com.recallai.core.model.EducationLevel
import com.recallai.core.model.Flashcard
import com.recallai.core.model.StudyEvent
import com.recallai.core.srs.ReviewSession
import com.recallai.core.srs.Scheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

/* =============================================================== create */

class FlashcardCreateViewModel(private val c: AppContainer, private val quizId: String, private val attemptId: String) : ViewModel() {
    var topic by mutableStateOf("")
    var subject by mutableStateOf("")
    var notes by mutableStateOf("")
    var count by mutableIntStateOf(15)
    var level by mutableStateOf(c.settings.settings.value.defaultLevel)
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<Throwable?>(null); private set
    val fromQuiz get() = quizId.isNotBlank()

    fun generate(onReady: (String) -> Unit) {
        if (loading) return
        loading = true; error = null
        viewModelScope.launch {
            val data = c.repo.data.first { it.loaded }
            val s = c.settings.settings.value
            val lang = c.settings.contentLanguage()
            runCatching {
                if (fromQuiz) {
                    // Targeted cards generated from the concepts missed in a quiz.
                    val quiz = data.quiz(quizId) ?: throw IllegalStateException("quiz missing")
                    val attempt = data.attempts.firstOrNull { it.id == attemptId } ?: throw IllegalStateException("attempt missing")
                    val focus = AdaptivePlanner.flashcardFocus(quiz, attempt)
                    c.api.generateFlashcards(quiz.topic, quiz.subject, (focus.size * 3).coerceIn(5, 15), quiz.level, null, quiz.language, s.ageBand, focus, sourceQuizId = quiz.id)
                } else {
                    c.api.generateFlashcards(topic.trim(), subject.trim(), count, level, notes, lang, s.ageBand, StudyOps.focusConcepts(c, StudyOps.subjectOf(subject, topic)).take(3))
                }
            }.onSuccess { deck -> c.repo.saveDeck(deck); loading = false; onReady(deck.id) }
                .onFailure { error = it; loading = false }
        }
    }
}

@Composable
fun FlashcardCreateScreen(nav: NavController, quizId: String, attemptId: String) {
    val vm = appViewModel(key = "cards-new-$quizId") { FlashcardCreateViewModel(it, quizId, attemptId) }
    val go: (String) -> Unit = { id -> nav.navigate(Routes.cardsReview(id, all = true)) { popUpTo(Routes.CARDS_NEW) { inclusive = true } } }
    LaunchedEffect(vm.fromQuiz) { if (vm.fromQuiz && vm.error == null) vm.generate(go) }

    RecallBackground {
        if (vm.loading) { LoadingPane(listOf(stringResource(R.string.generating_cards), stringResource(R.string.generating_verify))); return@RecallBackground }
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.cards_create_title), onBack = { nav.popBackStack() })
            AiConsentGate(nav) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp)) {
                    ContentColumn {
                        if (vm.fromQuiz) {
                            MessageCard(stringResource(R.string.cards_from_mistakes), tone = Tone.INFO)
                        } else {
                            RecallTextField(vm.topic, { vm.topic = it }, stringResource(R.string.label_topic), placeholder = stringResource(R.string.cards_hint_topic))
                            Spacer(Modifier.height(12.dp))
                            RecallTextField(vm.subject, { vm.subject = it }, stringResource(R.string.label_subject), placeholder = stringResource(R.string.hint_subject), maxLength = 80)
                            SectionLabel(stringResource(R.string.cards_count_label), Modifier.padding(top = 14.dp))
                            ChoiceRow(listOf(10, 15, 20, 30), vm.count, { it.toString() }, { vm.count = it })
                            SectionLabel(stringResource(R.string.label_level), Modifier.padding(top = 12.dp))
                            ChoiceRow(EducationLevel.entries, vm.level, { levelLabel(it) }, { vm.level = it })
                            SectionLabel(stringResource(R.string.cards_notes_label), Modifier.padding(top = 12.dp))
                            MaterialInput(vm.notes, { vm.notes = it }, onNeedUpgrade = { nav.navigate(Routes.PAYWALL) })
                        }
                        vm.error?.let { Spacer(Modifier.height(12.dp)); MessageCard(errorText(it), tone = Tone.ERROR) }
                        Spacer(Modifier.height(20.dp))
                    }
                }
                Column(Modifier.bottomBar().padding(20.dp)) {
                    PrimaryButton(stringResource(if (vm.error != null && vm.fromQuiz) R.string.action_retry else R.string.cards_generate), { vm.generate(go) },
                        enabled = vm.fromQuiz || vm.topic.isNotBlank() || vm.notes.isNotBlank(), icon = RecallIcons.Sparkle)
                }
            }
        }
    }
}

/* =============================================================== review */

class ReviewViewModel(private val c: AppContainer, private val deckId: String, private val practiceAll: Boolean) : ViewModel() {
    var deck by mutableStateOf<Deck?>(null); private set
    var session by mutableStateOf<ReviewSession?>(null); private set
    var flipped by mutableStateOf(false)
    var tick by mutableIntStateOf(0); private set // recomposition trigger for the mutable session
    var finished by mutableStateOf(false); private set
    var totalInSession by mutableIntStateOf(0); private set
    private val results = mutableStateListOf<ConceptResult>()
    private val startedAt = System.currentTimeMillis()
    private var lastAnswerAt = startedAt
    private var activeSeconds = 0L

    init {
        viewModelScope.launch {
            val d = c.repo.data.first { it.loaded }.deck(deckId) ?: return@launch
            deck = d
            val now = System.currentTimeMillis()
            val queue = if (practiceAll || Scheduler.dueCount(d.cards, now) == 0) Scheduler.practiceQueue(d.cards, now) else Scheduler.dueQueue(d.cards, now)
            totalInSession = queue.size
            session = ReviewSession(queue)
        }
    }

    fun answer(known: Boolean) {
        val s = session ?: return
        val d = deck ?: return
        val now = System.currentTimeMillis()
        activeSeconds += ((now - lastAnswerAt) / 1000).coerceIn(0, 120)
        lastAnswerAt = now
        val updated = s.answer(known, now) ?: return
        if (updated.concept.isNotBlank()) results += ConceptResult(updated.concept, StudyOps.subjectOf(d.subject, d.topic), known, now)
        val newDeck = d.copy(cards = d.cards.map { if (it.id == updated.id) updated else it }, updatedAt = now)
        deck = newDeck
        flipped = false
        tick++
        viewModelScope.launch {
            c.repo.saveDeck(newDeck)
            if (s.isFinished) finish(newDeck, s)
        }
    }

    private suspend fun finish(d: Deck, s: ReviewSession) {
        finished = true
        c.repo.saveEvent(
            StudyEvent(
                id = UUID.randomUUID().toString(), kind = ActivityKind.FLASHCARDS, subject = StudyOps.subjectOf(d.subject, d.topic), topic = d.topic,
                startedAt = startedAt, activeSeconds = activeSeconds, cardsReviewed = s.knownCount + s.notYetCount, conceptResults = results.toList(), refId = d.id,
            ),
        )
    }
}

@Composable
fun ReviewScreen(nav: NavController, deckId: String, all: Boolean) {
    val vm = appViewModel(key = "review-$deckId-$all") { ReviewViewModel(it, deckId, all) }
    val haptics = rememberHaptics()
    RecallBackground(accent = RecallColors.SoftGreen) {
        val deck = vm.deck ?: return@RecallBackground
        val session = vm.session ?: return@RecallBackground
        @Suppress("UNUSED_VARIABLE") val t = vm.tick
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(deck.title, onBack = { nav.popBackStack() }, trailing = {
                IconButton({ nav.navigate(Routes.cardsEdit(deck.id)) }) { Icon(RecallIcons.Edit, stringResource(R.string.action_edit), tint = RecallColors.TextSecondary) }
            })
            if (vm.finished || session.isFinished) {
                SessionSummary(nav, deck, session)
                return@Column
            }
            val card = session.current ?: return@Column
            Column(Modifier.weight(1f).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val done = vm.totalInSession - session.remaining
                Text(stringResource(R.string.cards_remaining, session.remaining), style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
                Spacer(Modifier.height(8.dp))
                ProgressBar(if (vm.totalInSession == 0) 0f else done.toFloat() / vm.totalInSession, Modifier.widthIn(max = 520.dp))
                Spacer(Modifier.height(24.dp))
                val reduced = LocalRecallPrefs.current.reducedMotion
                AnimatedContent(
                    targetState = card,
                    contentKey = { it.id + "-" + it.srs.totalReviews },
                    transitionSpec = {
                        if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        else (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(tween(220)) { -it / 3 } + fadeOut(tween(180)))
                    },
                    modifier = Modifier.widthIn(max = 520.dp).weight(1f),
                    label = "card",
                ) { shown ->
                    FlipCard(shown, vm.flipped && shown.id == card.id, { vm.flipped = !vm.flipped; haptics(false) })
                }
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.cards_tap_to_flip), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
            }
            Row(Modifier.bottomBar().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (vm.flipped) {
                    SecondaryButton(stringResource(R.string.cards_not_yet), { haptics(true); vm.answer(false) }, Modifier.weight(1f), icon = RecallIcons.Retry)
                    PrimaryButton(stringResource(R.string.cards_known), { vm.answer(true) }, Modifier.weight(1f), icon = RecallIcons.Check)
                } else {
                    PrimaryButton(stringResource(R.string.cards_tap_to_flip), { vm.flipped = true; haptics(false) }, color = RecallColors.Yellow, contentColor = RecallColors.Text)
                }
            }
        }
    }
}

/** 3D flip (rotationY). With reduced motion the faces swap instantly. */
@Composable
private fun FlipCard(card: Flashcard, flipped: Boolean, onFlip: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = LocalRecallPrefs.current.reducedMotion
    val rotation by animateFloatAsState(if (flipped) 180f else 0f, tween(if (reduced) 0 else 420), label = "flip")
    val showBack = rotation > 90f
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer { rotationY = rotation; cameraDistance = 14f * density }
            .shadow(10.dp, shape, ambientColor = RecallColors.Shadow, spotColor = RecallColors.Shadow)
            .clip(shape)
            .background(if (showBack) RecallColors.SoftGreen else RecallColors.Card)
            .border(1.dp, RecallColors.Border, shape)
            .testTag("flashcard")
            .clickable(role = Role.Button, onClick = onFlip)
            .semantics { contentDescription = if (showBack) card.back else card.front }
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer { rotationY = if (showBack) 180f else 0f }, contentAlignment = Alignment.Center) {
            Text(
                if (showBack) card.back else card.front,
                style = if (showBack) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall.copy(fontFamily = Fraunces),
                color = if (showBack) RecallColors.GreenText else RecallColors.Text,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SessionSummary(nav: NavController, deck: Deck, session: ReviewSession) {
    val mastered = deck.cards.count { Scheduler.isMastered(it.srs) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            ContentColumn {
                RecallCard {
                    Text(stringResource(R.string.cards_session_done), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.cards_session_summary, session.knownCount, session.notYetCount), style = MaterialTheme.typography.bodyLarge, color = RecallColors.TextSecondary)
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.cards_mastered, mastered, deck.cards.size), style = MaterialTheme.typography.labelMedium, color = RecallColors.GreenText)
                    Spacer(Modifier.height(6.dp))
                    ProgressBar(if (deck.cards.isEmpty()) 0f else mastered.toFloat() / deck.cards.size)
                }
                Spacer(Modifier.height(16.dp))
                PrimaryButton(stringResource(R.string.action_done), { nav.popBackStack() })
                Spacer(Modifier.height(10.dp))
                SecondaryButton(stringResource(R.string.cards_practice_all), { nav.navigate(Routes.cardsReview(deck.id, all = true)) { popUpTo(Routes.CARDS_REVIEW) { inclusive = true } } }, icon = RecallIcons.Retry)
                Spacer(Modifier.height(16.dp))
            }
        }
        Celebration(trigger = session.knownCount > 0 && session.notYetCount == 0)
        AdAfterSession(AdPlacement.AFTER_FLASHCARDS, StudyContext.FLASHCARD_SUMMARY, "cards-" + deck.id + "-" + session.hashCode())
    }
}

/* =============================================================== edit */

class DeckEditViewModel(private val c: AppContainer, private val deckId: String) : ViewModel() {
    var title by mutableStateOf("")
    val cards = mutableStateListOf<Flashcard>()
    var loaded by mutableStateOf(false); private set

    init {
        viewModelScope.launch {
            c.repo.data.first { it.loaded }.deck(deckId)?.let { d -> title = d.title; cards.addAll(d.cards) }
            loaded = true
        }
    }

    fun update(i: Int, front: String? = null, back: String? = null) {
        val card = cards.getOrNull(i) ?: return
        cards[i] = card.copy(front = front ?: card.front, back = back ?: card.back)
    }

    fun add() { cards.add(Flashcard(UUID.randomUUID().toString(), "", "")) }
    fun remove(i: Int) { if (i in cards.indices) cards.removeAt(i) }

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            val d = c.repo.data.value.deck(deckId) ?: return@launch
            val clean = cards.map { it.copy(front = it.front.trim(), back = it.back.trim()) }.filter { it.front.isNotEmpty() && it.back.isNotEmpty() }
            c.repo.saveDeck(d.copy(title = title.trim().ifBlank { d.title }, cards = clean, updatedAt = System.currentTimeMillis()))
            onDone()
        }
    }
}

@Composable
fun DeckEditScreen(nav: NavController, deckId: String) {
    val vm = appViewModel(key = "edit-$deckId") { DeckEditViewModel(it, deckId) }
    RecallBackground {
        if (!vm.loaded) return@RecallBackground
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.cards_edit_title), onBack = { nav.popBackStack() })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp)) {
                ContentColumn {
                    RecallTextField(vm.title, { vm.title = it }, stringResource(R.string.cards_deck_title), maxLength = 120)
                    Spacer(Modifier.height(8.dp))
                    Text(pluralStringResource(R.plurals.count_cards, vm.cards.size, vm.cards.size), style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
                    Spacer(Modifier.height(12.dp))
                    if (vm.cards.isEmpty()) EmptyState(RecallIcons.Cards, stringResource(R.string.cards_add))
                    vm.cards.forEachIndexed { i, card ->
                        RecallCard(Modifier.padding(bottom = 12.dp), padding = 14.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary, modifier = Modifier.weight(1f))
                                IconButton({ vm.remove(i) }) { Icon(RecallIcons.Trash, stringResource(R.string.cards_delete_card), tint = RecallColors.CoralText) }
                            }
                            RecallTextField(card.front, { vm.update(i, front = it) }, stringResource(R.string.cards_front), singleLine = false, maxLength = 160)
                            Spacer(Modifier.height(8.dp))
                            RecallTextField(card.back, { vm.update(i, back = it) }, stringResource(R.string.cards_back), singleLine = false, maxLength = 320)
                        }
                    }
                    SecondaryButton(stringResource(R.string.cards_add), { vm.add() }, icon = RecallIcons.Plus)
                    Spacer(Modifier.height(20.dp))
                }
            }
            Column(Modifier.bottomBar().padding(20.dp)) {
                PrimaryButton(stringResource(R.string.action_save), { vm.save { nav.popBackStack() } })
            }
        }
    }
}

/** Compact deck row used by Library and Home. */
@Composable
fun DeckSummaryLine(deck: Deck) {
    val now = System.currentTimeMillis()
    val due = Scheduler.dueCount(deck.cards, now)
    val mastered = deck.cards.count { Scheduler.isMastered(it.srs) }
    Column {
        Text(stringResource(R.string.cards_mastered, mastered, deck.cards.size), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
        if (due > 0) Text(pluralStringResource(R.plurals.count_due, due, due), style = MaterialTheme.typography.bodySmall, color = RecallColors.YellowText)
        Spacer(Modifier.height(6.dp))
        ProgressBar(if (deck.cards.isEmpty()) 0f else mastered.toFloat() / deck.cards.size, height = 6.dp)
    }
}
