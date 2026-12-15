package com.recallai.app.data

import com.recallai.core.billing.Plan
import com.recallai.core.json.Codecs
import com.recallai.core.json.Json
import com.recallai.core.json.JsonValue
import com.recallai.core.json.obj
import com.recallai.core.json.str
import com.recallai.core.json.bool
import com.recallai.core.json.int
import com.recallai.core.json.arr
import com.recallai.core.json.strings
import com.recallai.core.model.Deck
import com.recallai.core.model.Difficulty
import com.recallai.core.model.EducationLevel
import com.recallai.core.model.Flashcard
import com.recallai.core.model.PanicItem
import com.recallai.core.model.PanicSection
import com.recallai.core.model.PanicSectionKind
import com.recallai.core.model.PanicSession
import com.recallai.core.model.Question
import com.recallai.core.model.QuestionType
import com.recallai.core.model.Quiz
import com.recallai.core.model.QuizMode
import com.recallai.core.validation.ContentValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.UUID

class ApiException(val kind: Kind, message: String? = null) : Exception(message ?: kind.name) {
    enum class Kind { OFFLINE, NOT_CONFIGURED, RATE_LIMITED, QUOTA, PLAN_REQUIRED, BUDGET, TIMEOUT, GENERATION, SERVICE, BAD_REQUEST, GENERIC }
}

data class GradeResult(val verdict: String, val feedback: String)
data class TeacherReply(val text: String, val safety: String)
data class ReportResult(val confirmed: Boolean, val explanation: String, val answer: String?, val correctIndex: Int, val correctedExplanation: String?)
/** [trial] = the free 5-minute lesson (no Ultra); [maxSeconds] = how long this call may last. */
data class VideoSession(val token: String, val iceServersJson: String, val maxMinutes: Int, val resolution: Int, val trial: Boolean, val maxSeconds: Int)

/**
 * Client for the Recall backend. The app never holds AI provider keys: every AI call goes through
 * our server, which validates, verifies and rate-limits. Uses HttpURLConnection to avoid a large
 * networking dependency.
 */
class RecallApi(
    private val baseUrl: String,
    private val installId: () -> String,
    private val purchaseToken: () -> String?,
    /** Firebase ID token of the signed-in account (null when accounts are off or signed out). */
    private val idToken: suspend () -> String? = { null },
) {
    val isConfigured: Boolean get() = baseUrl.isNotBlank()

    private suspend fun call(path: String, body: JsonValue?, readTimeoutMs: Int = 90_000): JsonValue = withContext(Dispatchers.IO) {
        if (!isConfigured) throw ApiException(ApiException.Kind.NOT_CONFIGURED)
        val bearer = idToken()
        val conn = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = if (body == null) "GET" else "POST"
            connectTimeout = 15_000
            readTimeout = readTimeoutMs
            setRequestProperty("content-type", "application/json; charset=utf-8")
            setRequestProperty("accept", "application/json")
            setRequestProperty("x-install-id", installId())
            purchaseToken()?.let { setRequestProperty("x-purchase-token", it) }
            bearer?.let { setRequestProperty("authorization", "Bearer $it") }
            doInput = true
            if (body != null) doOutput = true
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body.toJsonString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code in 200..299) {
                Json.parseOrNull(text) ?: throw ApiException(ApiException.Kind.GENERIC, "Invalid response")
            } else {
                val err = Json.parseOrNull(text)?.get("error")
                throw mapError(code, err?.str("code"), err?.str("message"))
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw ApiException(ApiException.Kind.TIMEOUT)
        } catch (e: UnknownHostException) {
            throw ApiException(ApiException.Kind.OFFLINE)
        } catch (e: ConnectException) {
            throw ApiException(ApiException.Kind.OFFLINE)
        } catch (e: IOException) {
            throw ApiException(ApiException.Kind.OFFLINE)
        } finally {
            conn.disconnect()
        }
    }

    private fun mapError(status: Int, code: String?, message: String? = null): ApiException = ApiException(
        when (code) {
            "not_configured" -> ApiException.Kind.NOT_CONFIGURED
            "rate_limited" -> ApiException.Kind.RATE_LIMITED
            "quota_exceeded" -> ApiException.Kind.QUOTA
            "plan_required" -> ApiException.Kind.PLAN_REQUIRED
            "budget_exhausted" -> ApiException.Kind.BUDGET
            "ai_timeout" -> ApiException.Kind.TIMEOUT
            "generation_failed", "content_blocked" -> ApiException.Kind.GENERATION
            "ai_unavailable" -> ApiException.Kind.SERVICE
            "bad_request" -> ApiException.Kind.BAD_REQUEST
            else -> if (status >= 500) ApiException.Kind.SERVICE else ApiException.Kind.GENERIC
        },
        message?.takeIf { it.isNotBlank() }?.let { "HTTP $status: $it" } ?: "HTTP $status",
    )

    // ------------------------------------------------------------------ typed calls

    data class QuizParams(
        val topic: String, val subject: String, val difficulty: Difficulty, val count: Int, val level: EducationLevel,
        val mode: QuizMode, val types: Set<QuestionType>, val material: String?, val lang: String, val ageBand: AgeBand,
        val focusConcepts: List<String> = emptyList(), val avoidPrompts: List<String> = emptyList(), val parentQuizId: String? = null,
    )

    suspend fun generateQuiz(p: QuizParams): Quiz {
        val res = call("/v1/quiz", obj {
            "topic" to p.topic; "subject" to p.subject; "difficulty" to p.difficulty; "count" to p.count
            "level" to p.level; "lang" to p.lang; "ageBand" to p.ageBand.api; "types" to p.types.map { it.name }
            "material" to p.material?.takeIf { it.isNotBlank() }; "focusConcepts" to p.focusConcepts.take(12)
            "avoidPrompts" to p.avoidPrompts.take(60)
        })
        // Defence in depth: re-validate on the device and drop anything malformed.
        val questions = ContentValidator.validateSet(res.arr("questions").map { Codecs.question(it) }).accepted
        if (questions.isEmpty()) throw ApiException(ApiException.Kind.GENERATION)
        return Quiz(
            id = UUID.randomUUID().toString(), title = res.str("title", p.topic).ifBlank { p.topic }, topic = p.topic,
            subject = p.subject, level = p.level, difficulty = p.difficulty, mode = p.mode, language = p.lang,
            questions = questions, createdAt = System.currentTimeMillis(), groundedInMaterial = res.bool("groundedInMaterial"),
            notes = res.strings("notes"), parentQuizId = p.parentQuizId,
        )
    }

    suspend fun generateFlashcards(topic: String, subject: String, count: Int, level: EducationLevel, material: String?, lang: String, ageBand: AgeBand, focus: List<String>, sourceQuizId: String? = null): Deck {
        val res = call("/v1/flashcards", obj {
            "topic" to topic; "subject" to subject; "count" to count; "level" to level; "lang" to lang; "ageBand" to ageBand.api
            "material" to material?.takeIf { it.isNotBlank() }; "focusConcepts" to focus.take(12)
        })
        val cards = res.arr("cards").map { Flashcard(id = it.str("id").ifBlank { UUID.randomUUID().toString() }, front = it.str("front"), back = it.str("back"), concept = it.str("concept")) }
            .filter { it.front.isNotBlank() && it.back.isNotBlank() }
        if (cards.isEmpty()) throw ApiException(ApiException.Kind.GENERATION)
        val now = System.currentTimeMillis()
        return Deck(UUID.randomUUID().toString(), res.str("title", topic).ifBlank { topic.ifBlank { subject } }, subject, topic, cards, now, now, sourceQuizId, lang)
    }

    suspend fun generatePanic(topic: String, subject: String, minutes: Int, level: EducationLevel, material: String?, lang: String, ageBand: AgeBand, focus: List<String>): PanicSession {
        val res = call("/v1/panic", obj {
            "topic" to topic; "subject" to subject; "minutes" to minutes; "level" to level; "lang" to lang; "ageBand" to ageBand.api
            "material" to material?.takeIf { it.isNotBlank() }; "focusConcepts" to focus.take(12)
        }, readTimeoutMs = 75_000)
        val sections = res.arr("sections").mapNotNull { s ->
            val kind = PanicSectionKind.entries.firstOrNull { it.name == s.str("kind") } ?: return@mapNotNull null
            PanicSection(kind, s.arr("items").map { PanicItem(it.str("title"), it.str("body")) })
        }
        val q = Codecs.question(res["finalQuestion"] ?: JsonValue.Null)
        if (sections.isEmpty() || q.prompt.isBlank()) throw ApiException(ApiException.Kind.GENERATION)
        return PanicSession(
            id = UUID.randomUUID().toString(), topic = res.str("title", topic).ifBlank { topic }, subject = subject, minutes = minutes,
            level = level, sections = sections, finalQuestion = q, createdAt = System.currentTimeMillis(), language = lang,
            prioritizedConcepts = res.strings("prioritizedConcepts"), notes = res.strings("notes"),
        )
    }

    suspend fun grade(q: Question, given: String, lang: String): GradeResult {
        val res = call("/v1/grade", obj {
            "question" to q.prompt; "expectedAnswer" to q.answer; "acceptableAnswers" to q.acceptableAnswers
            "studentAnswer" to given.take(1000); "lang" to lang
        }, readTimeoutMs = 25_000)
        return GradeResult(res.str("verdict"), res.str("feedback"))
    }

    suspend fun teacher(
        messages: List<Pair<String, String>>, subject: String, teacherName: String, level: EducationLevel,
        lang: String, ageBand: AgeBand, mode: String, profile: JsonValue?,
    ): TeacherReply {
        val res = call("/v1/teacher", obj {
            "messages" to messages.takeLast(30).map { (role, text) -> obj { "role" to role; "text" to text.take(4000) } }
            "subject" to subject; "teacherName" to teacherName; "level" to level; "lang" to lang
            "ageBand" to ageBand.api; "mode" to mode; "learnerProfile" to profile
        }, readTimeoutMs = 40_000)
        return TeacherReply(res.str("reply"), res.str("safety", "ok"))
    }

    suspend fun report(q: Question, reason: String, lang: String): ReportResult {
        val res = call("/v1/report", obj {
            "itemType" to "question"; "lang" to lang; "reason" to reason.take(500)
            "item" to obj { "prompt" to q.prompt; "options" to q.options; "answer" to q.answer; "explanation" to q.explanation }
        })
        val c = res["corrected"]
        return ReportResult(
            confirmed = res.bool("confirmedError"), explanation = res.str("explanation"),
            answer = c?.str("answer")?.takeIf { it.isNotBlank() }, correctIndex = c.int("correctIndex", -1),
            correctedExplanation = c?.str("explanation")?.takeIf { it.isNotBlank() },
        )
    }

    /** Natural teacher voice (server-side Gemini TTS): 16-bit mono PCM and its sample rate. */
    suspend fun tts(text: String, lang: String, persona: String): Pair<ByteArray, Int> {
        val res = call("/v1/tts", obj { "text" to text.take(1500); "lang" to lang; "persona" to persona }, readTimeoutMs = 30_000)
        val pcm = java.util.Base64.getDecoder().decode(res.str("audio"))
        if (pcm.isEmpty()) throw ApiException(ApiException.Kind.SERVICE, "empty audio")
        return pcm to res.int("sampleRate", 24_000)
    }

    /** The plan the server grants this install (verified purchase, or a tester listed on the server). */
    suspend fun serverPlan(): Plan = call("/v1/account", null, readTimeoutMs = 15_000).str("plan").let { p ->
        Plan.entries.firstOrNull { it.name == p } ?: Plan.FREE
    }

    /** Deletes everything the server keeps for this account and this app install (usage counters, memory). */
    suspend fun deleteAccountData() {
        call("/v1/account/delete", obj { "confirm" to true }, readTimeoutMs = 20_000)
    }

    suspend fun videoSession(subject: String, lowQuality: Boolean): VideoSession {
        val res = call("/v1/video/session", obj { "subject" to subject; "quality" to if (lowQuality) "low" else "high" }, readTimeoutMs = 20_000)
        return VideoSession(res.str("sessionToken"), (res["iceServers"] ?: JsonValue.Arr(emptyList())).toJsonString(), res.int("maxMinutes", 10), res.int("resolution", 768), res.bool("trial"), res.int("maxSeconds", res.int("maxMinutes", 10) * 60))
    }
}
