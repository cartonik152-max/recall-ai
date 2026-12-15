package com.recallai.app

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.compose
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.recallai.app.data.AgeBand
import com.recallai.core.model.*
import kotlinx.coroutines.runBlocking
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File

/**
 * Walks through every main screen and saves screenshots (CI: .github/workflows/screenshots.yml).
 * The study history below is demo data created only inside this test.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ScreenshotTour {

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private val container get() = (instr.targetContext.applicationContext as RecallApplication).container
    private fun s(id: Int) = rule.activity.getString(id)

    private fun shot(name: String) {
        rule.waitForIdle()
        Thread.sleep(700)
        dismissSystemDialogs()
        val dir = File(instr.targetContext.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        UiDevice.getInstance(instr).takeScreenshot(File(dir, "$name.png"))
    }

    private fun tapText(text: String) {
        rule.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick()
    }

    private fun tapTag(tag: String) { dismissSystemDialogs(); rule.onNodeWithTag(tag).performClick() }

    private fun back() { dismissSystemDialogs(); UiDevice.getInstance(instr).pressBack(); rule.waitForIdle() }

    /** The CI emulator sometimes shows "<app> isn't responding" for the launcher; tap "Wait". */
    private fun dismissSystemDialogs() {
        val device = UiDevice.getInstance(instr)
        repeat(3) {
            val wait = device.findObject(androidx.test.uiautomator.By.text("Wait")) ?: return
            wait.click(); device.waitForIdle()
        }
    }

    @Test
    fun a_onboarding() {
        if (container.settings.settings.value.onboardingDone(BuildConfig.TERMS_VERSION)) return
        shot("00_onboarding_welcome")
        tapText(s(R.string.action_continue))
        shot("01_onboarding_age")
        tapText(s(R.string.age_16_17))
        tapText(s(R.string.action_continue))
        shot("02_onboarding_level")
        tapText(s(R.string.level_high))
        tapText(s(R.string.action_continue))
        shot("03_onboarding_terms")
        tapText(s(R.string.onb_terms_check))
        tapText(s(R.string.onb_privacy_check))
        tapText(s(R.string.onb_start))
        shot("04_home_empty")
    }

    @Test
    fun b_tour() {
        seed()
        rule.waitForIdle()
        shot("10_home")
        tapTag("nav_library"); shot("11_library")
        tapTag("nav_progress"); shot("12_progress")
        tapTag("nav_settings"); shot("13_settings")
        tapTag("settings_plan"); Thread.sleep(6000); shot("14_paywall")
        tapTag("paywall_tab_ultra"); Thread.sleep(2500); shot("15_paywall_ultra")
        tapTag("paywall_tab_free"); Thread.sleep(1500); shot("15b_paywall_free"); back()
        rule.onNodeWithTag("debug_signin_preview").performScrollTo().performClick(); shot("16_signin")
        tapTag("auth_password"); shot("17_signin_focus"); back(); back()

        tapTag("nav_home")
        tapTag("tile_${R.string.feature_quiz}"); shot("20_quiz_setup"); back()
        tapTag("tile_${R.string.feature_flashcards}"); shot("21_cards_create"); back()
        tapTag("tile_${R.string.feature_teacher}"); shot("22_teacher"); back()
        tapTag("tile_${R.string.feature_panic}"); shot("23_panic_setup"); back()

        tapTag("nav_library")
        tapText(DECK_TITLE); shot("30_card_front")
        tapTag("flashcard"); shot("31_card_back"); back()

        tapText(PANIC_TOPIC); shot("40_panic_session"); back()

        tapText(QUIZ_TITLE); shot("50_quiz_question")
        tapText("Tarcie"); shot("51_quiz_wrong")          // learn mode: one tap answers
        tapText(s(R.string.action_continue))
        // Results without a full-screen ad covering them.
        container.settings.setDebugPlan("PRO")
        tapText("Niuton (N)"); shot("52_quiz_correct")
        tapText(s(R.string.quiz_finish))
        Thread.sleep(1500)
        shot("53_quiz_results")
        container.settings.setDebugPlan("")
    }

    /** Renders the real home-screen widgets (same RemoteViews the launcher gets) onto a plain wallpaper. */
    @OptIn(androidx.glance.ExperimentalGlanceApi::class)
    @Test
    fun c_widgets() {
        seed()
        val ctx = instr.targetContext
        val dm = ctx.resources.displayMetrics
        fun px(dp: Float) = (dp * dm.density).toInt()
        val items = runBlocking {
            listOf(
                Triple(com.recallai.app.widget.StreakWidget(), 150f, 150f),
                Triple(com.recallai.app.widget.StreakWidget(), 320f, 150f),
                Triple(com.recallai.app.widget.QuickStartWidget(), 320f, 150f),
            ).map { (w, wd, ht) -> Triple(w.compose(ctx, size = androidx.compose.ui.unit.DpSize(wd.dp, ht.dp)), wd, ht) }
        }
        val pad = px(20f)
        val width = px(320f) + pad * 2
        val height = items.sumOf { px(it.third) + pad } + pad
        val bmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(0xFF9FB8B0.toInt())
        instr.runOnMainSync {
            var y = pad
            items.forEach { (rv, wd, ht) ->
                val host = android.widget.FrameLayout(ctx)
                val v = rv.apply(ctx, host)
                val w = px(wd); val h = px(ht)
                v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
                v.layout(0, 0, w, h)
                canvas.save(); canvas.translate(pad.toFloat(), y.toFloat()); v.draw(canvas); canvas.restore()
                y += h + pad
            }
        }
        val dir = File(ctx.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        File(dir, "60_widgets.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun seed() = runBlocking {
        val c = container
        c.settings.setAgeBand(AgeBand.AGE_16_17)
        c.repo.load()
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val quiz = Quiz(
            id = "demo-quiz", title = QUIZ_TITLE, topic = "Siły i grawitacja", subject = "Fizyka",
            level = EducationLevel.HIGH_SCHOOL, difficulty = Difficulty.MEDIUM, mode = QuizMode.LEARN, language = "pl",
            questions = listOf(
                Question("q1", QuestionType.MULTIPLE_CHOICE, "Która siła utrzymuje Księżyc na orbicie wokół Ziemi?",
                    listOf("Grawitacja", "Tarcie", "Magnetyzm", "Siła sprężystości"), 0, "Grawitacja",
                    explanation = "Księżyc krąży wokół Ziemi, bo przyciąga go siła grawitacji.", concept = "siła grawitacji"),
                Question("q2", QuestionType.MULTIPLE_CHOICE, "W jakich jednostkach mierzymy siłę w układzie SI?",
                    listOf("Dżul (J)", "Niuton (N)", "Wat (W)", "Paskal (Pa)"), 1, "Niuton (N)",
                    explanation = "1 N to siła nadająca masie 1 kg przyspieszenie 1 m/s².", concept = "jednostki SI"),
            ),
            createdAt = now - day,
        )
        c.repo.saveQuiz(quiz)
        val cards = listOf(
            "Mitochondrium" to "Wytwarza energię (ATP) w procesie oddychania komórkowego.",
            "Rybosom" to "Miejsce syntezy białek.",
            "Jądro komórkowe" to "Przechowuje materiał genetyczny (DNA).",
            "Chloroplast" to "Miejsce fotosyntezy w komórkach roślin.",
        ).mapIndexed { i, (f, b) ->
            Flashcard("card$i", f, b, "organella", SrsState(intervalDays = if (i == 0) 25.0 else 1.0, dueAt = now - 1000, reps = 2, totalReviews = 3))
        }
        c.repo.saveDeck(Deck("demo-deck", DECK_TITLE, "Biologia", "Komórka", cards, now - 2 * day, now - day))
        c.repo.savePanic(
            PanicSession(
                id = "demo-panic", topic = PANIC_TOPIC, subject = "Biologia", minutes = 10, level = EducationLevel.HIGH_SCHOOL,
                sections = listOf(
                    PanicSection(PanicSectionKind.THEORY, listOf(PanicItem("Na czym polega", "Rośliny zamieniają energię światła w energię chemiczną glukozy."))),
                    PanicSection(PanicSectionKind.FORMULAS, listOf(PanicItem("Równanie", "6CO₂ + 6H₂O → C₆H₁₂O₆ + 6O₂"))),
                    PanicSection(PanicSectionKind.COMMON_MISTAKES, listOf(PanicItem("Uwaga", "Tlen pochodzi z wody, a nie z dwutlenku węgla."))),
                ),
                finalQuestion = Question("pq", QuestionType.MULTIPLE_CHOICE, "Gdzie zachodzi fotosynteza?",
                    listOf("W mitochondriach", "W chloroplastach", "W jądrze"), 1, "W chloroplastach", concept = "fotosynteza"),
                createdAt = now - 3_600_000, language = "pl", prioritizedConcepts = listOf("siła grawitacji"),
            ),
        )
        // A week of activity so Progress and the recommendation have real-looking data.
        for (d in 0..5) {
            val t = now - d * day - 3_600_000
            c.repo.saveEvent(
                StudyEvent(
                    "demo-ev-$d", ActivityKind.QUIZ, if (d % 2 == 0) "Fizyka" else "Biologia", "demo", t, 600L + d * 240, 6, 4,
                    conceptResults = listOf(
                        ConceptResult("siła grawitacji", "Fizyka", d % 3 == 0, t),
                        ConceptResult("jednostki SI", "Fizyka", true, t),
                    ),
                ),
            )
        }
    }

    private companion object {
        const val QUIZ_TITLE = "Siły i grawitacja"
        const val DECK_TITLE = "Budowa komórki"
        const val PANIC_TOPIC = "Fotosynteza"
    }
}
