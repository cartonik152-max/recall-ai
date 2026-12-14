package com.recallai.app.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.recallai.app.BuildConfig
import com.recallai.app.R
import com.recallai.app.data.AgeBand
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.levelLabel
import com.recallai.core.model.EducationLevel
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.SelectChip
import com.recallai.app.ui.theme.LocalRecallPrefs
import com.recallai.app.ui.theme.RecallColors

/**
 * Welcome → age band → (parent/guardian consent where required) → terms.
 * Checkboxes start unchecked; acceptance is stored with the terms version and a timestamp.
 * NOTE: the parental-consent step is a placeholder mechanism that must be reviewed by a lawyer
 * (verifiable consent may require more than an on-device confirmation). See docs/LEGAL_REVIEW.md.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit, openLegal: (String) -> Unit) {
    val c = LocalContainer.current
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val alreadyAcceptedCurrent = settings.termsVersion == BuildConfig.TERMS_VERSION && settings.privacyAcknowledgedAt > 0 && settings.ageBand != AgeBand.UNKNOWN
    // Returning users skip what they've already answered: level (added later) or the consent step.
    var step by rememberSaveable { mutableIntStateOf(if (alreadyAcceptedCurrent) (if (settings.levelChosen) 3 else 2) else 0) }
    var levelPicked by rememberSaveable { mutableStateOf(settings.levelChosen) }
    var terms by rememberSaveable { mutableStateOf(false) }
    var privacy by rememberSaveable { mutableStateOf(false) }
    var parent by rememberSaveable { mutableStateOf(false) }
    val reduced = LocalRecallPrefs.current.reducedMotion

    RecallBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
            AnimatedContent(step, transitionSpec = { fadeIn(tween(if (reduced) 0 else 250)) togetherWith fadeOut(tween(if (reduced) 0 else 150)) }, modifier = Modifier.weight(1f), label = "onb") { s ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                    ContentColumn {
                        when (s) {
                            0 -> {
                                WelcomeArt()
                                Spacer(Modifier.height(28.dp))
                                Text(stringResource(R.string.onb_welcome_title), style = MaterialTheme.typography.headlineLarge)
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.slogan), style = MaterialTheme.typography.titleMedium, color = RecallColors.GreenText)
                                Spacer(Modifier.height(12.dp))
                                Text(stringResource(R.string.onb_welcome_body), style = MaterialTheme.typography.bodyLarge, color = RecallColors.TextSecondary)
                            }
                            1 -> {
                                Text(stringResource(R.string.onb_age_title), style = MaterialTheme.typography.headlineMedium)
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.onb_age_body), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                                Spacer(Modifier.height(18.dp))
                                listOf(AgeBand.UNDER_13 to R.string.age_under13, AgeBand.AGE_13_15 to R.string.age_13_15, AgeBand.AGE_16_17 to R.string.age_16_17, AgeBand.ADULT to R.string.age_adult).forEach { (band, label) ->
                                    SelectChip(stringResource(label), settings.ageBand == band, { c.settings.setAgeBand(band) }, Modifier.fillMaxWidth().padding(bottom = 10.dp))
                                }
                            }
                            2 -> {
                                Text(stringResource(R.string.onb_level_title), style = MaterialTheme.typography.headlineMedium)
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.onb_level_body), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                                Spacer(Modifier.height(18.dp))
                                EducationLevel.entries.forEach { l ->
                                    SelectChip(levelLabel(l), levelPicked && settings.defaultLevel == l, { c.settings.setDefaultLevel(l); levelPicked = true }, Modifier.fillMaxWidth().padding(bottom = 10.dp))
                                }
                            }
                            3 -> {
                                Text(stringResource(R.string.onb_terms_title), style = MaterialTheme.typography.headlineMedium)
                                Spacer(Modifier.height(6.dp))
                                Text(stringResource(R.string.onb_terms_body), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                                Spacer(Modifier.height(18.dp))
                                CheckRow(terms, { terms = it }, stringResource(R.string.onb_terms_check)) { openLegal("terms") }
                                CheckRow(privacy, { privacy = it }, stringResource(R.string.onb_privacy_check)) { openLegal("privacy") }
                                if (settings.needsParentalConsent) {
                                    Spacer(Modifier.height(16.dp))
                                    Text(stringResource(R.string.onb_parent_title), style = MaterialTheme.typography.titleLarge)
                                    Spacer(Modifier.height(4.dp))
                                    Text(stringResource(R.string.onb_parent_body), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                                    Spacer(Modifier.height(8.dp))
                                    CheckRow(parent, { parent = it }, stringResource(R.string.onb_parent_confirm), null)
                                }
                            }
                        }
                    }
                }
            }
            ContentColumn {
                when (step) {
                    0 -> PrimaryButton(stringResource(R.string.action_continue), { step = 1 })
                    1 -> PrimaryButton(stringResource(R.string.action_continue), { step = 2 }, enabled = settings.ageBand != AgeBand.UNKNOWN)
                    2 -> PrimaryButton(stringResource(R.string.action_continue), { if (alreadyAcceptedCurrent && settings.levelChosen) onDone() else step = 3 }, enabled = levelPicked)
                    else -> {
                        PrimaryButton(stringResource(R.string.onb_start), {
                            val now = System.currentTimeMillis()
                            c.settings.acceptTerms(BuildConfig.TERMS_VERSION, now)
                            c.settings.acknowledgePrivacy(now)
                            if (settings.needsParentalConsent && parent) c.settings.recordParentalConsent(BuildConfig.TERMS_VERSION, now)
                            onDone()
                        }, enabled = terms && privacy && (!settings.needsParentalConsent || parent))
                        if (settings.needsParentalConsent && !parent) {
                            TextButton(enabled = terms && privacy, onClick = {
                                val now = System.currentTimeMillis()
                                c.settings.acceptTerms(BuildConfig.TERMS_VERSION, now); c.settings.acknowledgePrivacy(now); onDone()
                            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.onb_parent_later), color = RecallColors.TextSecondary) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(checked: Boolean, onChange: (Boolean) -> Unit, label: String, onRead: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Checkbox) { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, null, colors = CheckboxDefaults.colors(checkedColor = RecallColors.DeepGreen, uncheckedColor = RecallColors.TextSecondary))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (onRead != null) TextButton(onRead) { Text(stringResource(R.string.onb_read), color = RecallColors.GreenText) }
    }
}

/** Simple illustration: two study cards and a check, drawn in the app's palette. */
@Composable
private fun WelcomeArt() {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(180.dp)) {
            val w = size.width
            drawCircle(RecallColors.SoftYellow, radius = w * 0.46f, center = center)
            drawCircle(RecallColors.SoftGreen, radius = w * 0.16f, center = Offset(w * 0.82f, w * 0.2f))
            rotate(8f) {
                drawRoundRect(RecallColors.Yellow, Offset(w * 0.34f, w * 0.2f), Size(w * 0.4f, w * 0.52f), CornerRadius(18f, 18f))
            }
            rotate(-8f) {
                drawRoundRect(RecallColors.DeepGreen, Offset(w * 0.26f, w * 0.26f), Size(w * 0.4f, w * 0.52f), CornerRadius(18f, 18f))
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.35f, w * 0.52f); lineTo(w * 0.44f, w * 0.61f); lineTo(w * 0.58f, w * 0.42f)
                }
                drawPath(p, RecallColors.Background, style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.035f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
    }
}
