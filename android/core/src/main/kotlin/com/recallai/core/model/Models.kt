package com.recallai.core.model

/**
 * Domain model for Recall AI. Everything here is plain Kotlin so it can be unit-tested on the JVM
 * and shared by the Android app without Android dependencies.
 */

enum class Difficulty { EASY, MEDIUM, HARD }

enum class QuestionType { MULTIPLE_CHOICE, SHORT_ANSWER }

/** LEARN = immediate feedback after each question; EXAM = results revealed at the end. */
enum class QuizMode { LEARN, EXAM }

enum class EducationLevel { PRIMARY, MIDDLE_SCHOOL, HIGH_SCHOOL, UNIVERSITY, OTHER }

data class Question(
    val id: String,
    val type: QuestionType,
    val prompt: String,
    /** Multiple-choice options. Empty for short answer questions. */
    val options: List<String> = emptyList(),
    /** Index into [options] for multiple-choice questions, -1 otherwise. */
    val correctIndex: Int = -1,
    /** Canonical answer text (short answer) or the text of the correct option (multiple choice). */
    val answer: String = "",
    /** Other wordings that must also be accepted. */
    val acceptableAnswers: List<String> = emptyList(),
    /** When the answer is a number, the value used for tolerant numeric grading. */
    val numericAnswer: Double? = null,
    /** Absolute tolerance for [numericAnswer]. Null means the default relative tolerance. */
    val tolerance: Double? = null,
    val explanation: String = "",
    /** Short concept label used by the adaptive learning system, e.g. "gravitational force". */
    val concept: String = "",
    /** Exact supporting quote when the question was grounded in uploaded material. */
    val sourceQuote: String? = null,
)

data class Quiz(
    val id: String,
    val title: String,
    val topic: String,
    val subject: String,
    val level: EducationLevel,
    val difficulty: Difficulty,
    val mode: QuizMode,
    val language: String,
    val questions: List<Question>,
    val createdAt: Long,
    /** True when questions were generated from (and checked against) material the student supplied. */
    val groundedInMaterial: Boolean = false,
    /** Honest notes from generation, e.g. "material did not cover 2 requested questions". */
    val notes: List<String> = emptyList(),
    /** Id of the quiz this practice set was generated from, if any. */
    val parentQuizId: String? = null,
)

enum class Verdict { CORRECT, INCORRECT, UNVERIFIED }

data class QuestionAttempt(
    val questionId: String,
    val givenAnswer: String,
    val selectedIndex: Int = -1,
    val verdict: Verdict,
    /** How the verdict was reached: "exact", "numeric", "fuzzy", "server", "self", "choice". */
    val gradedBy: String = "",
    val feedback: String = "",
    val answeredAt: Long,
)

data class QuizAttempt(
    val id: String,
    val quizId: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val answers: List<QuestionAttempt> = emptyList(),
    val currentIndex: Int = 0,
    val activeSeconds: Long = 0,
) {
    val isFinished: Boolean get() = finishedAt != null
}

data class SrsState(
    val intervalDays: Double = 0.0,
    val ease: Double = 2.5,
    val dueAt: Long = 0L,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReviewedAt: Long? = null,
    val totalReviews: Int = 0,
)

data class Flashcard(
    val id: String,
    val front: String,
    val back: String,
    val concept: String = "",
    val srs: SrsState = SrsState(),
)

data class Deck(
    val id: String,
    val title: String,
    val subject: String,
    val topic: String,
    val cards: List<Flashcard>,
    val createdAt: Long,
    val updatedAt: Long,
    val sourceQuizId: String? = null,
    val language: String = "en",
)

enum class PanicSectionKind { THEORY, DEFINITIONS, FORMULAS, COMMON_MISTAKES, KEY_FACTS }

data class PanicItem(val title: String, val body: String)

data class PanicSection(val kind: PanicSectionKind, val items: List<PanicItem>)

data class PanicSession(
    val id: String,
    val topic: String,
    val subject: String,
    val minutes: Int,
    val level: EducationLevel,
    val sections: List<PanicSection>,
    val finalQuestion: Question,
    val createdAt: Long,
    val language: String = "en",
    val completedAt: Long? = null,
    val finalAnswer: String? = null,
    val finalVerdict: Verdict? = null,
    val prioritizedConcepts: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
)

enum class ActivityKind { QUIZ, FLASHCARDS, TEACHER, PANIC }

data class ConceptResult(
    val concept: String,
    val subject: String,
    val correct: Boolean,
    val at: Long,
)

/** One unit of real study activity. All statistics are derived from these records only. */
data class StudyEvent(
    val id: String,
    val kind: ActivityKind,
    val subject: String,
    val topic: String,
    val startedAt: Long,
    val activeSeconds: Long,
    val questionsAnswered: Int = 0,
    val correct: Int = 0,
    val cardsReviewed: Int = 0,
    val conceptResults: List<ConceptResult> = emptyList(),
    val refId: String? = null,
)

enum class ChatRole { USER, TEACHER }

data class ChatMessage(val role: ChatRole, val text: String, val at: Long)

data class TeacherConversation(
    val id: String,
    val subject: String,
    val messages: List<ChatMessage>,
    val updatedAt: Long,
)
