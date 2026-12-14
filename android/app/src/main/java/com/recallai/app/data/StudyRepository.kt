package com.recallai.app.data

import android.util.AtomicFile
import android.util.Log
import com.recallai.core.json.Codecs
import com.recallai.core.json.Json
import com.recallai.core.json.JsonValue
import com.recallai.core.json.obj
import com.recallai.core.model.Deck
import com.recallai.core.model.PanicSession
import com.recallai.core.model.Quiz
import com.recallai.core.model.QuizAttempt
import com.recallai.core.model.StudyEvent
import com.recallai.core.model.TeacherConversation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class StudyData(
    val loaded: Boolean = false,
    val quizzes: List<Quiz> = emptyList(),
    val attempts: List<QuizAttempt> = emptyList(),
    val decks: List<Deck> = emptyList(),
    val panics: List<PanicSession> = emptyList(),
    val events: List<StudyEvent> = emptyList(),
    val chats: List<TeacherConversation> = emptyList(),
) {
    fun quiz(id: String) = quizzes.firstOrNull { it.id == id }
    fun deck(id: String) = decks.firstOrNull { it.id == id }
    fun panic(id: String) = panics.firstOrNull { it.id == id }
    fun attemptsFor(quizId: String) = attempts.filter { it.quizId == quizId }.sortedByDescending { it.startedAt }
    fun unfinishedAttempt(quizId: String) = attemptsFor(quizId).firstOrNull { !it.isFinished }
}

/**
 * Local-first storage. Each collection is one JSON file written atomically (AtomicFile), so a crash
 * mid-write can never corrupt saved study materials. Everything works offline; nothing here
 * touches the network.
 */
class StudyRepository(private val dir: File) {
    private val mutex = Mutex()
    private val _data = MutableStateFlow(StudyData())
    val data: StateFlow<StudyData> = _data.asStateFlow()

    private enum class Col(val file: String) { QUIZZES("quizzes.json"), ATTEMPTS("attempts.json"), DECKS("decks.json"), PANICS("panic.json"), EVENTS("events.json"), CHATS("chats.json") }

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            dir.mkdirs()
            _data.value = StudyData(
                loaded = true,
                quizzes = read(Col.QUIZZES).map { Codecs.quiz(it) },
                attempts = read(Col.ATTEMPTS).map { Codecs.attempt(it) },
                decks = read(Col.DECKS).map { Codecs.deck(it) },
                panics = read(Col.PANICS).map { Codecs.panic(it) },
                events = read(Col.EVENTS).map { Codecs.event(it) },
                chats = read(Col.CHATS).map { Codecs.conversation(it) },
            )
        }
    }

    private fun read(col: Col): List<JsonValue> {
        val f = File(dir, col.file)
        if (!f.exists()) return emptyList()
        return try {
            val text = AtomicFile(f).readFully().toString(Charsets.UTF_8)
            Json.parse(text)["items"]?.arrayOrEmpty ?: emptyList()
        } catch (e: Exception) {
            // Keep the damaged file for recovery instead of silently discarding it.
            Log.e("Recall", "Could not read ${col.file}", e)
            f.renameTo(File(dir, "${col.file}.corrupt-${System.currentTimeMillis()}"))
            emptyList()
        }
    }

    private fun write(col: Col, items: List<JsonValue>) {
        val af = AtomicFile(File(dir, col.file))
        val out = af.startWrite()
        try {
            out.write(obj { "version" to 1; "items" to items }.toJsonString().toByteArray(Charsets.UTF_8))
            af.finishWrite(out)
        } catch (e: Exception) {
            af.failWrite(out)
            throw e
        }
    }

    private suspend fun mutate(vararg cols: Col, change: (StudyData) -> StudyData) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _data.update(change)
            val d = _data.value
            for (c in cols) when (c) {
                Col.QUIZZES -> write(c, d.quizzes.map { Codecs.quiz(it) })
                Col.ATTEMPTS -> write(c, d.attempts.map { Codecs.attempt(it) })
                Col.DECKS -> write(c, d.decks.map { Codecs.deck(it) })
                Col.PANICS -> write(c, d.panics.map { Codecs.panic(it) })
                Col.EVENTS -> write(c, d.events.map { Codecs.event(it) })
                Col.CHATS -> write(c, d.chats.map { Codecs.conversation(it) })
            }
        }
    }

    private fun <T> List<T>.upsert(item: T, id: (T) -> String): List<T> {
        val i = indexOfFirst { id(it) == id(item) }
        return if (i >= 0) toMutableList().also { it[i] = item } else listOf(item) + this
    }

    suspend fun saveQuiz(q: Quiz) = mutate(Col.QUIZZES) { it.copy(quizzes = it.quizzes.upsert(q) { x -> x.id }) }
    suspend fun saveAttempt(a: QuizAttempt) = mutate(Col.ATTEMPTS) { it.copy(attempts = it.attempts.upsert(a) { x -> x.id }) }
    suspend fun saveDeck(d: Deck) = mutate(Col.DECKS) { it.copy(decks = it.decks.upsert(d) { x -> x.id }) }
    suspend fun savePanic(p: PanicSession) = mutate(Col.PANICS) { it.copy(panics = it.panics.upsert(p) { x -> x.id }) }
    suspend fun saveChat(c: TeacherConversation) = mutate(Col.CHATS) { it.copy(chats = it.chats.upsert(c) { x -> x.id }.take(30)) }

    /** Activity log used for every statistic (upsert by id). Capped to keep files small on old phones. */
    suspend fun saveEvent(e: StudyEvent) = mutate(Col.EVENTS) { it.copy(events = it.events.upsert(e) { x -> x.id }.take(5000)) }

    suspend fun deleteQuiz(id: String) = mutate(Col.QUIZZES, Col.ATTEMPTS) { d ->
        d.copy(quizzes = d.quizzes.filterNot { it.id == id }, attempts = d.attempts.filterNot { it.quizId == id })
    }
    suspend fun deleteDeck(id: String) = mutate(Col.DECKS) { d -> d.copy(decks = d.decks.filterNot { it.id == id }) }
    suspend fun deletePanic(id: String) = mutate(Col.PANICS) { d -> d.copy(panics = d.panics.filterNot { it.id == id }) }
    suspend fun deleteChat(id: String) = mutate(Col.CHATS) { d -> d.copy(chats = d.chats.filterNot { it.id == id }) }

    suspend fun rename(kind: LibraryKind, id: String, title: String) {
        val t = title.trim().take(120)
        if (t.isEmpty()) return
        when (kind) {
            LibraryKind.QUIZ -> mutate(Col.QUIZZES) { d -> d.copy(quizzes = d.quizzes.map { if (it.id == id) it.copy(title = t) else it }) }
            LibraryKind.DECK -> mutate(Col.DECKS) { d -> d.copy(decks = d.decks.map { if (it.id == id) it.copy(title = t, updatedAt = System.currentTimeMillis()) else it }) }
            LibraryKind.PANIC -> mutate(Col.PANICS) { d -> d.copy(panics = d.panics.map { if (it.id == id) it.copy(topic = t) else it }) }
        }
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            dir.listFiles()?.forEach { it.delete() }
            _data.value = StudyData(loaded = true)
        }
    }
}

enum class LibraryKind { QUIZ, DECK, PANIC }
