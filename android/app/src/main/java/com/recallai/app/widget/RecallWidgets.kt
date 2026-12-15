package com.recallai.app.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.glance.appwidget.updateAll
import com.recallai.app.MainActivity
import com.recallai.app.RecallApplication
import com.recallai.core.progress.ProgressCalculator
import java.time.ZoneId
import java.util.Locale

/** Shared plumbing for Recall's home-screen widgets. Everything they show comes from the real study log. */
object RecallWidgets {
    const val EXTRA_OPEN = "recall.open"
    val TARGETS = setOf("quiz", "cards", "panic", "teacher")

    /** Today's streak picture, computed exactly like the Progress screen. */
    data class StreakInfo(val days: Int, val studiedToday: Boolean, val week: List<Boolean>)

    suspend fun streak(context: Context): StreakInfo {
        val c = (context.applicationContext as RecallApplication).container
        if (!c.repo.data.value.loaded) c.repo.load()
        val d = c.repo.data.value
        val s = ProgressCalculator.summarize(d.events, d.decks, System.currentTimeMillis(), ZoneId.systemDefault())
        val week = s.last7Days.map { it.seconds > 0 }
        return StreakInfo(s.studyDaysStreak, week.lastOrNull() == true, week)
    }

    /** Widgets render with the application context, which ignores the in-app language on older Android. */
    fun localized(context: Context): Context {
        val c = (context.applicationContext as RecallApplication).container
        val tag = c.settings.settings.value.language.ifBlank { "pl" }
        val cfg = Configuration(context.resources.configuration)
        cfg.setLocale(Locale.forLanguageTag(tag))
        return context.createConfigurationContext(cfg)
    }

    fun openIntent(context: Context, target: String?): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (target != null) putExtra(EXTRA_OPEN, target)
            // Distinct data per target so each button gets its own PendingIntent.
            data = android.net.Uri.parse("recall-widget://open/${target ?: "home"}")
        }

    suspend fun refresh(context: Context) {
        runCatching { StreakWidget().updateAll(context) }
        runCatching { QuickStartWidget().updateAll(context) }
    }
}
