package com.recallai.app.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import com.recallai.core.model.EducationLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

enum class AgeBand(val api: String) { UNDER_13("UNDER_13"), AGE_13_15("13_15"), AGE_16_17("16_17"), ADULT("ADULT"), UNKNOWN("UNKNOWN") }

data class AppSettings(
    val termsVersion: String? = null,
    val termsAcceptedAt: Long = 0,
    val privacyAcknowledgedAt: Long = 0,
    val ageBand: AgeBand = AgeBand.UNKNOWN,
    val parentalConsentAt: Long = 0,
    val parentalConsentTermsVersion: String? = null,
    val reducedMotion: Boolean = false,
    val haptics: Boolean = true,
    /** Always on: connected learning is the core of the product (disclosed in the privacy policy). */
    val learningMemory: Boolean = true,
    val levelChosen: Boolean = false,
    val defaultLevel: EducationLevel = EducationLevel.HIGH_SCHOOL,
    val voiceSpeed: Float = 1.0f,
    val language: String = "pl",
    val persona: String = "anna",
    val adsDay: String = "",
    val adsShownOnDay: Int = 0,
    val debugPlan: String = "",
    /** The one free 5-minute video lesson has been used (the server is the source of truth). */
    val videoTrialUsed: Boolean = false,
) {
    /**
     * Age at or below which parental consent is required before AI features process the student's
     * content. 16 is the GDPR maximum (and Poland's choice). Applied everywhere as the safe default
     * until a lawyer confirms per-country rules — see docs/LEGAL_REVIEW.md.
     */
    val needsParentalConsent: Boolean get() = ageBand == AgeBand.UNDER_13 || ageBand == AgeBand.AGE_13_15
    val hasParentalConsent: Boolean get() = parentalConsentAt > 0 && parentalConsentTermsVersion == termsVersion
    val aiAllowed: Boolean get() = termsVersion != null && (!needsParentalConsent || hasParentalConsent)
    fun onboardingDone(currentTerms: String) = termsVersion == currentTerms && privacyAcknowledgedAt > 0 && ageBand != AgeBand.UNKNOWN && levelChosen
}

/** Small preferences store. No personal data beyond an age band; no birthday, name or email. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("recall_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /** Random per-install identifier used only for rate limits and quotas. Reset when data is deleted. */
    val installId: String
        get() = prefs.getString("install_id", null) ?: UUID.randomUUID().toString().also { prefs.edit { putString("install_id", it) } }

    private fun read() = AppSettings(
        termsVersion = prefs.getString("terms_version", null),
        termsAcceptedAt = prefs.getLong("terms_accepted_at", 0),
        privacyAcknowledgedAt = prefs.getLong("privacy_ack_at", 0),
        ageBand = runCatching { AgeBand.valueOf(prefs.getString("age_band", "UNKNOWN")!!) }.getOrDefault(AgeBand.UNKNOWN),
        parentalConsentAt = prefs.getLong("parent_consent_at", 0),
        parentalConsentTermsVersion = prefs.getString("parent_consent_terms", null),
        reducedMotion = prefs.getBoolean("reduced_motion", false),
        haptics = prefs.getBoolean("haptics", true),
        learningMemory = true,
        levelChosen = prefs.getBoolean("level_chosen", false),
        defaultLevel = runCatching { EducationLevel.valueOf(prefs.getString("level", "HIGH_SCHOOL")!!) }.getOrDefault(EducationLevel.HIGH_SCHOOL),
        voiceSpeed = prefs.getFloat("voice_speed", 1.0f),
        language = prefs.getString("language", null) ?: "pl",
        persona = prefs.getString("persona", "anna") ?: "anna",
        adsDay = prefs.getString("ads_day", "") ?: "",
        adsShownOnDay = prefs.getInt("ads_shown", 0),
        debugPlan = prefs.getString("debug_plan", "") ?: "",
        videoTrialUsed = prefs.getBoolean("video_trial_used", false),
    )

    private fun update(block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs.edit(commit = true, action = block)
        _settings.value = read()
    }

    /** Versioned, timestamped acceptance records (unchecked by default in the UI). */
    fun acceptTerms(version: String, now: Long) = update { putString("terms_version", version); putLong("terms_accepted_at", now) }
    fun acknowledgePrivacy(now: Long) = update { putLong("privacy_ack_at", now) }
    fun setAgeBand(band: AgeBand) = update { putString("age_band", band.name) }
    fun recordParentalConsent(termsVersion: String, now: Long) = update { putLong("parent_consent_at", now); putString("parent_consent_terms", termsVersion) }
    fun setReducedMotion(v: Boolean) = update { putBoolean("reduced_motion", v) }
    fun setHaptics(v: Boolean) = update { putBoolean("haptics", v) }
    fun setDefaultLevel(v: EducationLevel) = update { putString("level", v.name); putBoolean("level_chosen", true) }
    fun setVoiceSpeed(v: Float) = update { putFloat("voice_speed", v.coerceIn(0.6f, 1.4f)) }
    fun setPersona(id: String) = update { putString("persona", id) }
    fun setDebugPlan(v: String) = update { putString("debug_plan", v) }
    fun markVideoTrialUsed() { if (!_settings.value.videoTrialUsed) update { putBoolean("video_trial_used", true) } }
    /** Full-screen ads shown on [day] (yyyy-MM-dd, device time zone). */
    fun adsShownOn(day: String): Int = if (_settings.value.adsDay == day) _settings.value.adsShownOnDay else 0
    fun recordAdShown(day: String) = update { putString("ads_day", day); putInt("ads_shown", adsShownOn(day) + 1) }

    /** Recall is made for Polish students: Polish unless the student picks English. */
    fun setLanguage(tag: String) {
        val t = if (tag == "en") "en" else "pl"
        update { putString("language", t) }
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(t))
    }

    /** Applies the saved (or default Polish) language at startup. */
    fun applyLanguage() {
        val t = _settings.value.language
        if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != t) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(t))
    }

    /** Language used for AI content: explicit app language, else the device language if supported. */
    fun contentLanguage(): String = if (_settings.value.language == "en") "en" else "pl"

    /** Clears study settings but keeps legal acceptance records (they're needed as evidence). */
    fun resetAfterDataDeletion() = update {
        remove("install_id"); remove("persona")
    }
}
