package com.recallai.core

import com.recallai.core.adaptive.AdaptivePlanner
import com.recallai.core.adaptive.WeaknessAnalyzer
import com.recallai.core.ads.AdPlacement
import com.recallai.core.ads.AdPolicy
import com.recallai.core.ads.StudyContext
import com.recallai.core.billing.Entitlements
import com.recallai.core.billing.Feature
import com.recallai.core.billing.Plan
import com.recallai.core.grading.AnswerGrader
import com.recallai.core.grading.AnswerGrader.Outcome
import com.recallai.core.json.Codecs
import com.recallai.core.json.Json
import com.recallai.core.json.obj
import com.recallai.core.json.JsonException
import com.recallai.core.model.*
import com.recallai.core.progress.ProgressCalculator
import com.recallai.core.srs.ReviewSession
import com.recallai.core.srs.Scheduler
import com.recallai.core.validation.ContentValidator
import com.recallai.core.validation.MathChecker
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DAY = 86_400_000L
private val T0 = 1_765_000_000_000L

private fun sa(answer: String, vararg alt: String, numeric: Double? = null) = Question(
    id = "q", type = QuestionType.SHORT_ANSWER, prompt = "What is the answer here?", answer = answer,
    acceptableAnswers = alt.toList(), numericAnswer = numeric, explanation = "x", concept = "c",
)

private fun mcq(id: String, prompt: String, options: List<String>, correct: Int, concept: String = "c") = Question(
    id = id, type = QuestionType.MULTIPLE_CHOICE, prompt = prompt, options = options, correctIndex = correct,
    answer = options.getOrElse(correct) { "" }, explanation = "because", concept = concept,
)

class JsonTests {
    @Test fun roundTripsNestedValuesAndEscapes() {
        val text = """{"a":[1,2.5,-3e2,true,null],"s":"line\nquote\" ł A","o":{}}"""
        val v = Json.parse(text)
        assertEquals("line\nquote\" ł A", v["s"]?.stringOrNull)
        assertEquals(-300.0, v["a"]!!.arrayOrEmpty[2].doubleOrNull)
        assertEquals(v, Json.parse(v.toJsonString()))
    }

    @Test fun builderLeavesOutNullValues() {
        // The server rejects "material": null, so a missing value must be left out entirely.
        val body = obj { "topic" to "Fotosynteza"; "material" to null; "count" to 5 }.toJsonString()
        assertEquals("""{"topic":"Fotosynteza","count":5}""", body)
    }

    @Test fun rejectsMalformedInput() {
        assertFailsWith<JsonException> { Json.parse("{\"a\":1,}") }
        assertFailsWith<JsonException> { Json.parse("[1 2]") }
        assertFailsWith<JsonException> { Json.parse("{\"a\":1} x") }
        assertNull(Json.parseOrNull("\"unterminated"))
    }

    @Test fun quizCodecRoundTrip() {
        val quiz = Quiz(
            "id1", "Gravity", "gravity", "Physics", EducationLevel.HIGH_SCHOOL, Difficulty.HARD, QuizMode.EXAM, "pl",
            listOf(mcq("1", "Which force keeps planets in orbit?", listOf("Gravity", "Friction", "Magnetism"), 0, "gravitational force"),
                sa("9.81 m/s^2", numeric = 9.81)),
            T0, groundedInMaterial = true, notes = listOf("note"),
        )
        assertEquals(quiz, Codecs.quiz(Json.parse(Codecs.quiz(quiz).toJsonString())))
    }

    @Test fun deckAndPanicCodecRoundTrip() {
        val deck = Deck("d", "Cells", "Biology", "cells", listOf(Flashcard("c1", "Mitochondria", "Makes ATP", "organelles",
            SrsState(3.0, 2.3, T0, 2, 1, T0 - DAY, 4))), T0, T0, "quiz1", "en")
        assertEquals(deck, Codecs.deck(Json.parse(Codecs.deck(deck).toJsonString())))
        val panic = PanicSession("p", "Algebra", "Maths", 10, EducationLevel.MIDDLE_SCHOOL,
            listOf(PanicSection(PanicSectionKind.FORMULAS, listOf(PanicItem("Square", "(a+b)^2 = a^2+2ab+b^2")))),
            sa("4"), T0, "en", finalVerdict = Verdict.INCORRECT, prioritizedConcepts = listOf("squares"))
        assertEquals(panic, Codecs.panic(Json.parse(Codecs.panic(panic).toJsonString())))
    }
}

class GraderTests {
    @Test fun acceptsAlternativeWordingAndTypos() {
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("Photosynthesis"), "photosynthesis.").outcome)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("Photosynthesis"), "photosynthsis").outcome)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("the mitochondria"), "Mitochondria").outcome)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("Warsaw", "Warszawa"), "warszawa").outcome)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("Mikołaj Kopernik"), "mikolaj kopernik").outcome)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("carbon dioxide and water"), "water and carbon dioxide").outcome)
    }

    @Test fun neverMarksDifferentTextIncorrectLocally() {
        // Could be a valid synonym: must go to semantic check, not be marked wrong.
        assertEquals(Outcome.UNCERTAIN, AnswerGrader.gradeText(sa("the powerhouse of the cell"), "it makes energy (ATP) for the cell").outcome)
        assertEquals(Outcome.INCORRECT, AnswerGrader.gradeText(sa("Warsaw"), "   ").outcome)
    }

    @Test fun gradesNumbersWithTolerance() {
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("9.81 m/s^2"), "9,81").outcome)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("9.81 m/s^2"), "9.8 m/s²").outcome) // within 0.5%
        assertEquals(Outcome.INCORRECT, AnswerGrader.gradeText(sa("9.81 m/s^2"), "10.5").outcome)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("0.5", numeric = 0.5), "1/2").outcome)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("300000000", numeric = 3e8), "3 × 10^8").outcome)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(sa("1000000"), "1,000,000").outcome)
        assertEquals(Outcome.UNCERTAIN, AnswerGrader.gradeText(sa("0.5", numeric = 0.5), "one half").outcome)
    }

    @Test fun respectsExplicitTolerance() {
        val q = sa("9.81", numeric = 9.81).copy(tolerance = 0.05)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeText(q, "9.8").outcome)
        assertEquals(Outcome.INCORRECT, AnswerGrader.gradeText(q, "9.7").outcome)
    }

    @Test fun parsesNumbers() {
        assertEquals(-3.5, AnswerGrader.parseNumber("−3,5 kg"))
        assertEquals(2500.0, AnswerGrader.parseNumber("2.5e3"))
        assertNull(AnswerGrader.parseNumber("about five"))
    }

    @Test fun gradesMultipleChoice() {
        val q = mcq("1", "Pick the noble gas please", listOf("Neon", "Sodium", "Iron"), 0)
        assertEquals(Outcome.CORRECT, AnswerGrader.gradeChoice(q, 0).outcome)
        assertEquals(Outcome.INCORRECT, AnswerGrader.gradeChoice(q, 2).outcome)
    }
}

class MathCheckerTests {
    @Test fun evaluatesExpressions() {
        assertEquals(14.0, MathChecker.evaluate("2 + 3 * 4"))
        assertEquals(20.0, MathChecker.evaluate("(2 + 3) * 4"))
        assertEquals(-8.0, MathChecker.evaluate("-2^3"))
        assertEquals(512.0, MathChecker.evaluate("2^3^2"))
        assertEquals(3.0, MathChecker.evaluate("sqrt(9)"))
        assertTrue(MathChecker.matches("6.674e-11 * 5.972e24 / (6.371e6)^2", 9.82, 1e-2))
        assertTrue(MathChecker.matches("2 × 3,5", 7.0))
    }

    @Test fun rejectsUnsafeOrInvalidInput() {
        assertNull(MathChecker.evaluateOrNull("1/0"))
        assertNull(MathChecker.evaluateOrNull("System.exit(0)"))
        assertNull(MathChecker.evaluateOrNull("2 +"))
        assertNull(MathChecker.evaluateOrNull("sqrt(-1)"))
        assertFalse(MathChecker.matches("2+2", 5.0))
    }
}

class ValidatorTests {
    @Test fun blocksBrokenMultipleChoice() {
        assertTrue(ContentValidator.check(mcq("1", "Which one is the right one?", listOf("A", "A", "B"), 0)).any { it.code == "duplicate_options" })
        assertTrue(ContentValidator.check(mcq("1", "Which one is the right one?", listOf("A", "B", "C"), 5)).any { it.code == "correct_index_out_of_range" })
        assertTrue(ContentValidator.check(mcq("1", "Which one is the right one?", listOf("A", "B"), 0)).any { it.code == "option_count" })
        val meta = mcq("1", "Which statements are true?", listOf("X", "All of the above", "None of the above"), 1)
        assertTrue(ContentValidator.check(meta).any { it.code == "conflicting_meta_options" })
    }

    @Test fun dropsDuplicatesAndContradictions() {
        val a = sa("Paris").copy(id = "1", prompt = "What is the capital city of France?")
        val b = sa("Lyon").copy(id = "2", prompt = "What is the capital city of France")
        val c = sa("Berlin").copy(id = "3", prompt = "What is the capital of Germany?")
        val report = ContentValidator.validateSet(listOf(a, b, c))
        assertEquals(listOf("1", "3"), report.accepted.map { it.id })
        assertTrue(report.issues.any { it.code == "contradictory_duplicate" && it.questionId == "2" })
    }
}

class SchedulerTests {
    @Test fun knownGrowsIntervalAndNotYetResets() {
        var s = SrsState()
        s = Scheduler.review(s, true, T0); assertEquals(1.0, s.intervalDays)
        s = Scheduler.review(s, true, T0); assertEquals(3.0, s.intervalDays)
        s = Scheduler.review(s, true, T0); assertTrue(s.intervalDays > 7.0)
        val lapsed = Scheduler.review(s, false, T0)
        assertEquals(0.0, lapsed.intervalDays)
        assertEquals(1, lapsed.lapses)
        assertEquals(T0 + Scheduler.RELEARN_DELAY, lapsed.dueAt)
        assertTrue(lapsed.ease < s.ease)
        var e = SrsState(); repeat(20) { e = Scheduler.review(e, false, T0) }
        assertEquals(1.3, e.ease, 1e-9)
    }

    @Test fun dueQueuePrioritisesDifficultCards() {
        val easy = Flashcard("easy", "f", "b", srs = SrsState(intervalDays = 3.0, ease = 2.7, dueAt = T0 - DAY, totalReviews = 3))
        val hard = Flashcard("hard", "f", "b", srs = SrsState(intervalDays = 1.0, ease = 1.5, lapses = 3, dueAt = T0 - DAY, totalReviews = 6))
        val notDue = Flashcard("later", "f", "b", srs = SrsState(intervalDays = 5.0, dueAt = T0 + DAY, totalReviews = 2))
        val new = Flashcard("new", "f", "b")
        assertEquals(listOf("hard", "easy", "new"), Scheduler.dueQueue(listOf(easy, notDue, new, hard), T0).map { it.id })
        assertEquals(4, Scheduler.practiceQueue(listOf(easy, notDue, new, hard), T0).size) // unlimited practice includes everything
    }

    @Test fun sessionReshowsMissedCardsButTerminates() {
        val session = ReviewSession(listOf(Flashcard("a", "1", "1"), Flashcard("b", "2", "2")), reinsertGap = 1)
        var steps = 0
        while (!session.isFinished && steps < 50) { session.answer(known = false, now = T0); steps++ }
        assertTrue(session.isFinished)
        assertEquals(6, steps) // each card shown once + re-shown twice
        assertTrue(Scheduler.isMastered(SrsState(intervalDays = 21.0)))
    }
}

class WeaknessTests {
    private fun r(concept: String, correct: Boolean, day: Int, subject: String = "Physics") =
        ConceptResult(concept, subject, correct, T0 + day * DAY)

    private fun ev(vararg rs: ConceptResult, kind: ActivityKind = ActivityKind.QUIZ, seconds: Long = 600) = StudyEvent(
        id = rs.hashCode().toString(), kind = kind, subject = rs.firstOrNull()?.subject ?: "Physics", topic = "t",
        startedAt = rs.firstOrNull()?.at ?: T0, activeSeconds = seconds, questionsAnswered = rs.size,
        correct = rs.count { it.correct }, conceptResults = rs.toList(),
    )

    @Test fun findsWeakConceptsAndRecognisesRecovery() {
        val results = listOf(
            r("Gravitational force", false, 0), r("gravitational  force", false, 1), r("Gravitational Force", true, 2),
            r("Inertia", true, 0), r("Inertia", true, 1),
            r("Momentum", false, 0), r("Momentum", true, 3), r("Momentum", true, 4), r("Momentum", true, 5),
        )
        val weak = WeaknessAnalyzer.weaknesses(results)
        assertEquals(listOf("Gravitational Force"), weak.map { it.concept })
        assertEquals(3, weak.first().stat.attempts)
        assertTrue(WeaknessAnalyzer.weaknesses(results, subject = "Biology").isEmpty())
    }

    @Test fun connectedLearningScenario() {
        // A physics quiz scored 6/10 with misses on gravitational force feeds every other feature.
        val qs = (1..10).map { i -> mcq("$i", "Physics question number $i?", listOf("a", "b", "c"), 0,
            if (i <= 3) "gravitational force" else "kinematics $i") }
        val quiz = Quiz("q1", "Physics", "forces", "Physics", EducationLevel.HIGH_SCHOOL, Difficulty.MEDIUM, QuizMode.LEARN, "en", qs, T0)
        val answers = qs.mapIndexed { i, q ->
            QuestionAttempt(q.id, "", if (i < 3 || i == 9) 1 else 0, if (i < 3 || i == 9) Verdict.INCORRECT else Verdict.CORRECT, answeredAt = T0)
        }
        val attempt = QuizAttempt("a1", "q1", T0, T0 + 600_000, answers)
        assertEquals(6, attempt.answers.count { it.verdict == Verdict.CORRECT })
        val event = ev(*qs.zip(answers).map { (q, a) -> ConceptResult(q.concept, "Physics", a.verdict == Verdict.CORRECT, T0) }.toTypedArray())

        val practice = AdaptivePlanner.targetedPractice(quiz, attempt, listOf(event))
        assertEquals("gravitational force", practice.focusConcepts.first())
        assertEquals(10, practice.avoidPrompts.size)
        assertEquals(4, AdaptivePlanner.mistakesOnly(quiz, attempt).questions.size)
        assertEquals("gravitational force", AdaptivePlanner.flashcardFocus(quiz, attempt).first())

        val profile = AdaptivePlanner.learnerProfile(listOf(event), emptyList(), memoryEnabled = true, depth = 3)
        assertNotNull(profile)
        assertEquals("gravitational force", profile["weakConcepts"]!!.arrayOrEmpty.first()["concept"]?.stringOrNull)
        assertNull(AdaptivePlanner.learnerProfile(listOf(event), emptyList(), memoryEnabled = false, depth = 3))
    }
}

class ProgressTests {
    private val zone = ZoneId.of("Europe/Warsaw")

    @Test fun computesStatsOnlyFromRecordedActivity() {
        val empty = ProgressCalculator.summarize(emptyList(), emptyList(), T0, zone)
        assertNull(empty.quizAccuracy)
        assertEquals(0L, empty.totalActiveSeconds)
        assertEquals(ProgressCalculator.Recommendation.StartSomething, empty.recommendation)

        val events = listOf(
            StudyEvent("1", ActivityKind.QUIZ, "Physics", "forces", T0, 600, 10, 6,
                conceptResults = listOf(ConceptResult("gravity", "Physics", false, T0), ConceptResult("gravity", "Physics", false, T0))),
            StudyEvent("2", ActivityKind.FLASHCARDS, "Biology", "cells", T0 - DAY, 300, cardsReviewed = 20),
            StudyEvent("3", ActivityKind.QUIZ, "Biology", "cells", T0 - 2 * DAY, 99_999, 3, 3),
        )
        val deck = Deck("d", "Cells", "Biology", "cells", listOf(
            Flashcard("m", "a", "b", srs = SrsState(intervalDays = 30.0, totalReviews = 6)),
            Flashcard("n", "a", "b")), T0, T0)
        val s = ProgressCalculator.summarize(events, listOf(deck), T0, zone)
        assertEquals(13, s.questionsAnswered)
        assertEquals(9.0 / 13, s.quizAccuracy!!, 1e-9)
        assertEquals(600 + 300 + ProgressCalculator.MAX_EVENT_SECONDS, s.totalActiveSeconds) // idle time capped
        assertEquals(1, s.flashcardsMastered)
        assertEquals(20, s.cardsReviewed)
        assertEquals(3, s.studyDaysStreak)
        val physics = s.subjects.first { it.subject == "Physics" }
        assertEquals(0.6, physics.accuracy!!, 1e-9)
        assertNull(s.subjects.first { it.subject == "Biology" }.accuracy) // only 3 answers: not enough data
        assertEquals(ProgressCalculator.Recommendation.ReviewWeakness("gravity", "Physics"), s.recommendation)
        assertEquals(7, s.last7Days.size)
    }
}

class EntitlementAndAdTests {
    @Test fun planFeatures() {
        assertTrue(Entitlements.has(Plan.FREE, Feature.PANIC_MODE))
        assertTrue(Entitlements.has(Plan.FREE, Feature.PRACTICE_SAVED_MATERIALS))
        assertFalse(Entitlements.has(Plan.FREE, Feature.VOICE_TEACHER))
        assertFalse(Entitlements.has(Plan.PRO, Feature.VIDEO_TEACHER))
        assertTrue(Entitlements.has(Plan.ULTRA, Feature.VIDEO_TEACHER))
        assertEquals(Plan.ULTRA, Entitlements.requiredPlan(Feature.VIDEO_TEACHER))
        assertEquals(Plan.ULTRA, Entitlements.resolve(listOf("recall_pro", "recall_ultra")))
        assertEquals(Plan.FREE, Entitlements.resolve(emptyList()))
        Plan.entries.forEach { assertTrue(Entitlements.quota(it).quizGenerationsPerDay in 1..1000) } // never "unlimited"
    }

    @Test fun adsNeverInterruptLearning() {
        for (ctx in listOf(StudyContext.QUIZ_IN_PROGRESS, StudyContext.FLASHCARDS_IN_PROGRESS, StudyContext.TEACHER, StudyContext.PANIC_MODE)) {
            for (p in AdPlacement.entries) assertFalse(AdPolicy.canShow(Plan.FREE, p, ctx, 0, true))
        }
        assertTrue(AdPolicy.canShow(Plan.FREE, AdPlacement.AFTER_QUIZ, StudyContext.QUIZ_RESULTS, 0, true))
        assertTrue(AdPolicy.canShow(Plan.FREE, AdPlacement.AFTER_FLASHCARDS, StudyContext.FLASHCARD_SUMMARY, 3, true, roll = 0.99)) // 100% chance
        assertFalse(AdPolicy.canShow(Plan.FREE, AdPlacement.AFTER_QUIZ, StudyContext.QUIZ_RESULTS, 4, true)) // daily cap of 4
        assertFalse(AdPolicy.canShow(Plan.PRO, AdPlacement.AFTER_QUIZ, StudyContext.QUIZ_RESULTS, 0, true))
        assertFalse(AdPolicy.canShow(Plan.ULTRA, AdPlacement.AFTER_QUIZ, StudyContext.QUIZ_RESULTS, 0, true))
        assertFalse(AdPolicy.canShow(Plan.FREE, AdPlacement.AFTER_QUIZ, StudyContext.QUIZ_RESULTS, 0, adsPermittedForUser = false))
        assertTrue(AdPolicy.canShow(Plan.FREE, AdPlacement.LIBRARY, StudyContext.LIBRARY, 10, true)) // own upgrade card, not capped
    }
}
