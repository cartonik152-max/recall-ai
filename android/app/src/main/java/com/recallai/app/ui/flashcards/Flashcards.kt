package com.recallai.app.ui.flashcards

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import com.recallai.app.ui.components.Tactile
import com.recallai.app.ui.components.darken
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
    // Quizlet-style: plain background, one centred card, counters on both sides, swipe to answer.
    Box(Modifier.fillMaxSize().background(RecallColors.Background)) {
        val deck = vm.deck ?: return@Box
        val session = vm.session ?: return@Box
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
            val done = vm.totalInSession - session.remaining
            Column(
                Modifier.weight(1f).fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 400.dp).padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CountPill(session.notYetCount, RecallColors.SoftCoral, RecallColors.CoralText)
                    Text("${(done + 1).coerceAtMost(vm.totalInSession)} / ${vm.totalInSession}", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    CountPill(session.knownCount, RecallColors.SoftGreen, RecallColors.GreenText)
                }
                Spacer(Modifier.height(10.dp))
                ProgressBar(if (vm.totalInSession == 0) 0f else done.toFloat() / vm.totalInSession, height = 6.dp)
                Spacer(Modifier.height(20.dp))
                val reduced = LocalRecallPrefs.current.reducedMotion
                Box(Modifier.weight(1f).fillMaxWidth().wrapContentHeight(Alignment.CenterVertically).height(270.dp)) {
                // Stacked-deck look: the next cards peek out behind the current one.
                val behind = (session.remaining - 1).coerceIn(0, 2)
                for (k in behind downTo 1) {
                    Box(
                        Modifier.fillMaxWidth().height(250.dp).align(Alignment.TopCenter)
                            .graphicsLayer { translationY = k * 9.dp.toPx(); scaleX = 1f - k * 0.05f }
                            .shadow(3.dp, RoundedCornerShape(20.dp), ambientColor = RecallColors.Shadow, spotColor = RecallColors.Shadow)
                            .clip(RoundedCornerShape(20.dp)).background(if (k == 1) RecallColors.Card else RecallColors.Secondary)
                            .border(1.dp, RecallColors.Border, RoundedCornerShape(20.dp)),
                    )
                }
                AnimatedContent(
                    targetState = card,
                    contentKey = { it.id + "-" + it.srs.totalReviews },
                    transitionSpec = {
                        if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        else (scaleIn(tween(260), initialScale = 0.92f) + fadeIn(tween(260))) togetherWith fadeOut(tween(120))
                    },
                    modifier = Modifier.fillMaxWidth().height(250.dp).align(Alignment.TopCenter),
                    label = "card",
                ) { shown ->
                    SwipeCard(
                        card = shown,
                        flipped = vm.flipped && shown.id == card.id,
                        onFlip = { vm.flipped = !vm.flipped; haptics(false) },
                        onSwiped = { known -> haptics(!known); vm.answer(known) },
                    )
                }
                }
                Text(stringResource(R.string.cards_swipe_hint), style = MaterialTheme.typography.labelSmall, color = RecallColors.TextSecondary, textAlign = TextAlign.Center)
                Spacer(Modifier.height(18.dp))
                // Two chunky answer keys side by side, Duolingo-style.
                Row(Modifier.fillMaxWidth().widthIn(max = 440.dp).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AnswerKey(RecallIcons.Cross, stringResource(R.string.cards_not_yet), RecallColors.Card, RecallColors.CoralText, RecallColors.BorderDark, Modifier.weight(1f)) { haptics(true); vm.answer(false) }
                    AnswerKey(RecallIcons.Check, stringResource(R.string.cards_known), RecallColors.DeepGreen, androidx.compose.ui.graphics.Color.White, null, Modifier.weight(1f)) { haptics(false); vm.answer(true) }
                }
                Spacer(Modifier.navigationBarsPadding().height(28.dp))
            }
        }
    }
}

@Composable
private fun AnswerKey(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, bg: Color, fg: Color, border: Color?, modifier: Modifier, onClick: () -> Unit) {
    Tactile(
        modifier.heightIn(min = 56.dp), com.recallai.app.ui.components.RecallShapes.Button, face = bg,
        lip = border ?: darken(bg, 0.32f), border = border, depth = 4.dp,
        onClick = onClick, onClickLabel = label,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label.uppercase(), style = com.recallai.app.ui.components.buttonLabelStyle(), color = fg, maxLines = 1)
        }
    }
}

@Composable
private fun CountPill(count: Int, bg: Color, fg: Color) {
    Box(Modifier.heightIn(min = 32.dp).widthIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 12.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
        Text(count.toString(), style = MaterialTheme.typography.titleSmall, color = fg)
    }
}

/**
 * Flashcard: tap to flip (3D), drag right = "I knew it", drag left = "Not yet".
 * While dragging, the card tilts and shows a green/coral outline for the answer it will give.
 */
@Composable
private fun SwipeCard(card: Flashcard, flipped: Boolean, onFlip: () -> Unit, onSwiped: (Boolean) -> Unit) {
    val reduced = LocalRecallPrefs.current.reducedMotion
    val scope = rememberCoroutineScope()
    val offset = remember(card.id) { Animatable(0f) }
    val rotation by animateFloatAsState(if (flipped) 180f else 0f, tween(if (reduced) 0 else 420), label = "flip")
    val showBack = rotation > 90f
    val shape = RoundedCornerShape(20.dp)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val width = constraints.maxWidth.toFloat()
        val threshold = width * 0.28f
        val drag = (offset.value / threshold).coerceIn(-1f, 1f)
        val outline = when {
            drag > 0.15f -> RecallColors.DeepGreen.copy(alpha = drag)
            drag < -0.15f -> RecallColors.Coral.copy(alpha = -drag)
            else -> RecallColors.Border
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = offset.value; rotationZ = offset.value / 45f }
                .pointerInput(card.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val v = offset.value
                                if (kotlin.math.abs(v) > threshold) {
                                    offset.animateTo(if (v > 0) width * 1.4f else -width * 1.4f, tween(if (reduced) 0 else 200))
                                    onSwiped(v > 0)
                                } else offset.animateTo(0f, spring(dampingRatio = 0.6f))
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    ) { change, amount -> change.consume(); scope.launch { offset.snapTo(offset.value + amount) } }
                }
                .graphicsLayer { rotationY = rotation; cameraDistance = 14f * density }
                .shadow(8.dp, shape, ambientColor = RecallColors.Shadow, spotColor = RecallColors.Shadow)
                .clip(shape)
                .background(RecallColors.Card)
                .border(if (outline == RecallColors.Border) 1.dp else 3.dp, outline, shape)
                .testTag("flashcard")
                .clickable(role = Role.Button, onClick = onFlip)
                .semantics { contentDescription = if (showBack) card.back else card.front },
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationY = if (showBack) 180f else 0f }.padding(18.dp)) {
                Text(
                    stringResource(if (showBack) R.string.cards_definition else R.string.cards_term).uppercase(),
                    style = MaterialTheme.typography.labelSmall, color = RecallColors.TextSecondary, modifier = Modifier.align(Alignment.TopStart),
                )
                Text(
                    if (showBack) card.back else card.front,
                    style = if (showBack) MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp)
                    else MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 30.sp),
                    color = RecallColors.Text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center),
                )
                Row(Modifier.align(Alignment.BottomCenter), verticalAlignment = Alignment.CenterVertically) {
                    Icon(RecallIcons.Retry, null, tint = RecallColors.TextSecondary.copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cards_tap_to_flip), style = MaterialTheme.typography.labelSmall, color = RecallColors.TextSecondary.copy(alpha = 0.7f))
                }
            }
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
