package com.recallai.app.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.recallai.app.R
import com.recallai.app.data.LibraryKind
import com.recallai.app.data.StudyData
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.Routes
import com.recallai.app.ui.components.AdSlot
import com.recallai.app.ui.components.Badge
import com.recallai.app.ui.components.EmptyState
import com.recallai.app.ui.components.IconBubble
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.RecallCard
import com.recallai.app.ui.components.RecallTextField
import com.recallai.app.ui.components.ScreenHeader
import com.recallai.app.ui.components.SectionLabel
import com.recallai.app.ui.components.SelectChip
import com.recallai.app.ui.flashcards.DeckSummaryLine
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.ads.AdPlacement
import com.recallai.core.ads.StudyContext
import com.recallai.core.model.Verdict
import kotlinx.coroutines.launch

private enum class Filter { ALL, QUIZZES, DECKS, NOTES }

private data class Item(val kind: LibraryKind, val id: String, val title: String, val subtitle: String, val lastActivity: Long)

@Composable
fun LibraryScreen(nav: NavController) {
    val c = LocalContainer.current
    val data by c.repo.data.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var renaming by remember { mutableStateOf<Item?>(null) }
    var deleting by remember { mutableStateOf<Item?>(null) }
    val scope = rememberCoroutineScope()

    val items = buildItems(data)
    val q = query.trim().lowercase()
    val visible = items.filter { (filter == Filter.ALL || it.kind == filter.kind()) && (q.isEmpty() || it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)) }
        .sortedByDescending { it.lastActivity }
    val recent = data.events.sortedByDescending { it.startedAt }.map { it.topic.ifBlank { it.subject } }.filter { it.isNotBlank() }.distinct().take(5)

    RecallBackground {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.library_title))
            LazyColumn(Modifier.fillMaxSize(), state = rememberLazyListState(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                item {
                    Column(Modifier.widthIn(max = 720.dp)) {
                        RecallTextField(query, { query = it }, stringResource(R.string.library_search), maxLength = 80)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Filter.entries.forEach { f ->
                                SelectChip(stringResource(when (f) { Filter.ALL -> R.string.filter_all; Filter.QUIZZES -> R.string.filter_quizzes; Filter.DECKS -> R.string.filter_decks; Filter.NOTES -> R.string.filter_notes }), filter == f, { filter = f })
                            }
                        }
                        if (recent.isNotEmpty() && q.isEmpty()) {
                            SectionLabel(stringResource(R.string.library_recent), Modifier.padding(top = 12.dp))
                            Text(recent.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                        }
                    }
                }
                if (items.isEmpty()) item { EmptyState(RecallIcons.Library, stringResource(R.string.library_empty)) }
                else if (visible.isEmpty()) item { EmptyState(RecallIcons.Search, stringResource(R.string.library_no_results)) }
                items(visible, key = { it.kind.name + it.id }) { item ->
                    LibraryRow(item, data, Modifier.widthIn(max = 720.dp), onOpen = {
                        when (item.kind) {
                            LibraryKind.QUIZ -> nav.navigate(Routes.quizPlay(item.id))
                            LibraryKind.DECK -> nav.navigate(Routes.cardsReview(item.id, all = false))
                            LibraryKind.PANIC -> nav.navigate(Routes.panicSession(item.id))
                        }
                    }, onRename = { renaming = item }, onDelete = { deleting = item }, onEdit = { nav.navigate(Routes.cardsEdit(item.id)) })
                }
                item { Box(Modifier.widthIn(max = 720.dp).padding(top = 8.dp)) { AdSlot(AdPlacement.LIBRARY, StudyContext.LIBRARY, onUpgrade = { nav.navigate(Routes.PAYWALL) }) } }
            }
        }
    }

    renaming?.let { item ->
        var text by remember(item.id) { mutableStateOf(item.title) }
        AlertDialog(
            onDismissRequest = { renaming = null }, containerColor = RecallColors.Card,
            title = { Text(stringResource(R.string.library_rename_title)) },
            text = { RecallTextField(text, { text = it }, stringResource(R.string.cards_deck_title), maxLength = 120) },
            confirmButton = { TextButton({ scope.launch { c.repo.rename(item.kind, item.id, text) }; renaming = null }) { Text(stringResource(R.string.action_save), color = RecallColors.GreenText) } },
            dismissButton = { TextButton({ renaming = null }) { Text(stringResource(R.string.action_cancel), color = RecallColors.TextSecondary) } },
        )
    }
    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null }, containerColor = RecallColors.Card,
            title = { Text(stringResource(R.string.library_delete_title)) },
            text = { Text(item.title + "\n\n" + stringResource(R.string.library_delete_body)) },
            confirmButton = {
                TextButton({
                    scope.launch {
                        when (item.kind) {
                            LibraryKind.QUIZ -> c.repo.deleteQuiz(item.id)
                            LibraryKind.DECK -> c.repo.deleteDeck(item.id)
                            LibraryKind.PANIC -> c.repo.deletePanic(item.id)
                        }
                    }
                    deleting = null
                }) { Text(stringResource(R.string.action_delete), color = RecallColors.CoralText) }
            },
            dismissButton = { TextButton({ deleting = null }) { Text(stringResource(R.string.action_cancel), color = RecallColors.TextSecondary) } },
        )
    }
}

private fun Filter.kind() = when (this) { Filter.QUIZZES -> LibraryKind.QUIZ; Filter.DECKS -> LibraryKind.DECK; Filter.NOTES -> LibraryKind.PANIC; Filter.ALL -> null }

private fun buildItems(d: StudyData): List<Item> {
    val quizzes = d.quizzes.map { q ->
        val last = d.attemptsFor(q.id).firstOrNull()
        Item(LibraryKind.QUIZ, q.id, q.title, q.subject.ifBlank { q.topic }, maxOf(q.createdAt, last?.startedAt ?: 0))
    }
    val decks = d.decks.map { Item(LibraryKind.DECK, it.id, it.title, it.subject.ifBlank { it.topic }, maxOf(it.updatedAt, it.cards.maxOfOrNull { c -> c.srs.lastReviewedAt ?: 0 } ?: 0)) }
    val notes = d.panics.map { Item(LibraryKind.PANIC, it.id, it.topic, it.subject, it.completedAt ?: it.createdAt) }
    return quizzes + decks + notes
}

@Composable
private fun LibraryRow(item: Item, data: StudyData, modifier: Modifier, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit, onEdit: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val (icon, bg, fg) = when (item.kind) {
        LibraryKind.QUIZ -> Triple(RecallIcons.Quiz, RecallColors.SoftGreen, RecallColors.GreenText)
        LibraryKind.DECK -> Triple(RecallIcons.Cards, RecallColors.SoftGreen, RecallColors.GreenText)
        LibraryKind.PANIC -> Triple(RecallIcons.Panic, RecallColors.SoftYellow, RecallColors.YellowText)
    }
    RecallCard(modifier.fillMaxWidth(), onClick = onOpen, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(icon, bg, fg, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                if (item.subtitle.isNotBlank()) Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                when (item.kind) {
                    LibraryKind.QUIZ -> QuizStatus(item.id, data)
                    LibraryKind.DECK -> data.deck(item.id)?.let { DeckSummaryLine(it) }
                    LibraryKind.PANIC -> {
                        val p = data.panic(item.id)
                        Badge(stringResource(if (p?.completedAt != null) R.string.library_completed else R.string.library_in_progress))
                    }
                }
            }
            Box {
                IconButton({ menu = true }) { Icon(RecallIcons.More, stringResource(R.string.action_more), tint = RecallColors.TextSecondary) }
                DropdownMenu(menu, { menu = false }, containerColor = RecallColors.Card) {
                    if (item.kind == LibraryKind.DECK) DropdownMenuItem({ Text(stringResource(R.string.action_edit)) }, { menu = false; onEdit() }, leadingIcon = { Icon(RecallIcons.Edit, null) })
                    DropdownMenuItem({ Text(stringResource(R.string.action_rename)) }, { menu = false; onRename() }, leadingIcon = { Icon(RecallIcons.Edit, null) })
                    DropdownMenuItem({ Text(stringResource(R.string.action_delete), color = RecallColors.CoralText) }, { menu = false; onDelete() }, leadingIcon = { Icon(RecallIcons.Trash, null, tint = RecallColors.CoralText) })
                }
            }
        }
    }
}

@Composable
private fun QuizStatus(quizId: String, data: StudyData) {
    val quiz = data.quiz(quizId) ?: return
    val attempts = data.attemptsFor(quizId)
    val unfinished = attempts.firstOrNull { !it.isFinished }
    val best = attempts.filter { it.isFinished }.maxOfOrNull { a -> a.answers.count { it.verdict == Verdict.CORRECT } }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(pluralStringResource(R.plurals.count_questions, quiz.questions.size, quiz.questions.size), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
        when {
            unfinished != null -> Badge(stringResource(R.string.library_in_progress))
            best != null -> Badge(stringResource(R.string.library_quiz_best, best, quiz.questions.size), RecallColors.SoftGreen, RecallColors.GreenText)
            else -> Badge(stringResource(R.string.library_not_started), RecallColors.Secondary, RecallColors.TextSecondary)
        }
    }
}
