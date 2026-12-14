package com.recallai.core.json

import com.recallai.core.model.*

/**
 * Converters between domain models and JSON. Used for local persistence and for decoding
 * (already server-validated) API responses. Decoding is defensive: unknown enum values fall back
 * to safe defaults and missing optional fields get defaults.
 */
object Codecs {

    // ---------- Question / Quiz ----------
    fun question(q: Question) = obj {
        "id" to q.id; "type" to q.type; "prompt" to q.prompt; "options" to q.options
        "correctIndex" to q.correctIndex; "answer" to q.answer; "acceptableAnswers" to q.acceptableAnswers
        "numericAnswer" to q.numericAnswer; "tolerance" to q.tolerance; "explanation" to q.explanation
        "concept" to q.concept; "sourceQuote" to q.sourceQuote
    }

    fun question(j: JsonValue) = Question(
        id = j.str("id"),
        type = j.enumOr("type", QuestionType.SHORT_ANSWER),
        prompt = j.str("prompt"),
        options = j.strings("options"),
        correctIndex = j.int("correctIndex", -1),
        answer = j.str("answer"),
        acceptableAnswers = j.strings("acceptableAnswers"),
        numericAnswer = j.dblOrNull("numericAnswer"),
        tolerance = j.dblOrNull("tolerance"),
        explanation = j.str("explanation"),
        concept = j.str("concept"),
        sourceQuote = j.strOrNull("sourceQuote"),
    )

    fun quiz(q: Quiz) = obj {
        "id" to q.id; "title" to q.title; "topic" to q.topic; "subject" to q.subject
        "level" to q.level; "difficulty" to q.difficulty; "mode" to q.mode; "language" to q.language
        "questions" to q.questions.map { question(it) }; "createdAt" to q.createdAt
        "groundedInMaterial" to q.groundedInMaterial; "notes" to q.notes; "parentQuizId" to q.parentQuizId
    }

    fun quiz(j: JsonValue) = Quiz(
        id = j.str("id"), title = j.str("title"), topic = j.str("topic"), subject = j.str("subject"),
        level = j.enumOr("level", EducationLevel.HIGH_SCHOOL),
        difficulty = j.enumOr("difficulty", Difficulty.MEDIUM),
        mode = j.enumOr("mode", QuizMode.LEARN),
        language = j.str("language", "en"),
        questions = j.arr("questions").map { question(it) },
        createdAt = j.long("createdAt"),
        groundedInMaterial = j.bool("groundedInMaterial"),
        notes = j.strings("notes"),
        parentQuizId = j.strOrNull("parentQuizId"),
    )

    fun attempt(a: QuizAttempt) = obj {
        "id" to a.id; "quizId" to a.quizId; "startedAt" to a.startedAt; "finishedAt" to a.finishedAt
        "currentIndex" to a.currentIndex; "activeSeconds" to a.activeSeconds
        "answers" to a.answers.map {
            obj {
                "questionId" to it.questionId; "givenAnswer" to it.givenAnswer; "selectedIndex" to it.selectedIndex
                "verdict" to it.verdict; "gradedBy" to it.gradedBy; "feedback" to it.feedback; "answeredAt" to it.answeredAt
            }
        }
    }

    fun attempt(j: JsonValue) = QuizAttempt(
        id = j.str("id"), quizId = j.str("quizId"), startedAt = j.long("startedAt"),
        finishedAt = j.longOrNull("finishedAt"), currentIndex = j.int("currentIndex"),
        activeSeconds = j.long("activeSeconds"),
        answers = j.arr("answers").map {
            QuestionAttempt(
                questionId = it.str("questionId"), givenAnswer = it.str("givenAnswer"),
                selectedIndex = it.int("selectedIndex", -1), verdict = it.enumOr("verdict", Verdict.UNVERIFIED),
                gradedBy = it.str("gradedBy"), feedback = it.str("feedback"), answeredAt = it.long("answeredAt"),
            )
        },
    )

    // ---------- Flashcards ----------
    fun srs(s: SrsState) = obj {
        "intervalDays" to s.intervalDays; "ease" to s.ease; "dueAt" to s.dueAt; "reps" to s.reps
        "lapses" to s.lapses; "lastReviewedAt" to s.lastReviewedAt; "totalReviews" to s.totalReviews
    }

    fun srs(j: JsonValue?) = SrsState(
        intervalDays = j.dbl("intervalDays"), ease = j.dbl("ease", 2.5), dueAt = j.long("dueAt"),
        reps = j.int("reps"), lapses = j.int("lapses"), lastReviewedAt = j.longOrNull("lastReviewedAt"),
        totalReviews = j.int("totalReviews"),
    )

    fun card(c: Flashcard) = obj {
        "id" to c.id; "front" to c.front; "back" to c.back; "concept" to c.concept; "srs" to srs(c.srs)
    }

    fun card(j: JsonValue) = Flashcard(
        id = j.str("id"), front = j.str("front"), back = j.str("back"), concept = j.str("concept"), srs = srs(j?.get("srs")),
    )

    fun deck(d: Deck) = obj {
        "id" to d.id; "title" to d.title; "subject" to d.subject; "topic" to d.topic
        "cards" to d.cards.map { card(it) }; "createdAt" to d.createdAt; "updatedAt" to d.updatedAt
        "sourceQuizId" to d.sourceQuizId; "language" to d.language
    }

    fun deck(j: JsonValue) = Deck(
        id = j.str("id"), title = j.str("title"), subject = j.str("subject"), topic = j.str("topic"),
        cards = j.arr("cards").map { card(it) }, createdAt = j.long("createdAt"), updatedAt = j.long("updatedAt"),
        sourceQuizId = j.strOrNull("sourceQuizId"), language = j.str("language", "en"),
    )

    // ---------- Panic Mode ----------
    fun panic(p: PanicSession) = obj {
        "id" to p.id; "topic" to p.topic; "subject" to p.subject; "minutes" to p.minutes; "level" to p.level
        "sections" to p.sections.map { s ->
            obj { "kind" to s.kind; "items" to s.items.map { obj { "title" to it.title; "body" to it.body } } }
        }
        "finalQuestion" to question(p.finalQuestion); "createdAt" to p.createdAt; "language" to p.language
        "completedAt" to p.completedAt; "finalAnswer" to p.finalAnswer; "finalVerdict" to p.finalVerdict
        "prioritizedConcepts" to p.prioritizedConcepts; "notes" to p.notes
    }

    fun panic(j: JsonValue) = PanicSession(
        id = j.str("id"), topic = j.str("topic"), subject = j.str("subject"), minutes = j.int("minutes", 10),
        level = j.enumOr("level", EducationLevel.HIGH_SCHOOL),
        sections = j.arr("sections").map { s ->
            PanicSection(
                kind = s.enumOr("kind", PanicSectionKind.KEY_FACTS),
                items = s.arr("items").map { PanicItem(it.str("title"), it.str("body")) },
            )
        },
        finalQuestion = question(j?.get("finalQuestion") ?: JsonValue.Null),
        createdAt = j.long("createdAt"), language = j.str("language", "en"),
        completedAt = j.longOrNull("completedAt"), finalAnswer = j.strOrNull("finalAnswer"),
        finalVerdict = j.strOrNull("finalVerdict")?.let { v -> Verdict.entries.firstOrNull { it.name == v } },
        prioritizedConcepts = j.strings("prioritizedConcepts"), notes = j.strings("notes"),
    )

    // ---------- Activity ----------
    fun event(e: StudyEvent) = obj {
        "id" to e.id; "kind" to e.kind; "subject" to e.subject; "topic" to e.topic; "startedAt" to e.startedAt
        "activeSeconds" to e.activeSeconds; "questionsAnswered" to e.questionsAnswered; "correct" to e.correct
        "cardsReviewed" to e.cardsReviewed; "refId" to e.refId
        "conceptResults" to e.conceptResults.map {
            obj { "concept" to it.concept; "subject" to it.subject; "correct" to it.correct; "at" to it.at }
        }
    }

    fun event(j: JsonValue) = StudyEvent(
        id = j.str("id"), kind = j.enumOr("kind", ActivityKind.QUIZ), subject = j.str("subject"), topic = j.str("topic"),
        startedAt = j.long("startedAt"), activeSeconds = j.long("activeSeconds"),
        questionsAnswered = j.int("questionsAnswered"), correct = j.int("correct"), cardsReviewed = j.int("cardsReviewed"),
        refId = j.strOrNull("refId"),
        conceptResults = j.arr("conceptResults").map {
            ConceptResult(it.str("concept"), it.str("subject"), it.bool("correct"), it.long("at"))
        },
    )

    fun conversation(c: TeacherConversation) = obj {
        "id" to c.id; "subject" to c.subject; "updatedAt" to c.updatedAt
        "messages" to c.messages.map { obj { "role" to it.role; "text" to it.text; "at" to it.at } }
    }

    fun conversation(j: JsonValue) = TeacherConversation(
        id = j.str("id"), subject = j.str("subject"), updatedAt = j.long("updatedAt"),
        messages = j.arr("messages").map { ChatMessage(it.enumOr("role", ChatRole.USER), it.str("text"), it.long("at")) },
    )
}
