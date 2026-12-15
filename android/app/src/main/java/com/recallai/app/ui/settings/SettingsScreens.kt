package com.recallai.app.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.recallai.app.BuildConfig
import com.recallai.app.R
import com.recallai.app.ui.components.appear
import com.recallai.app.billing.BillingAvailability
import com.recallai.app.billing.PlanOffer
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.Routes
import com.recallai.app.ui.components.Badge
import com.recallai.app.ui.components.ChoiceRow
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.IconBubble
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.RecallCard
import com.recallai.app.ui.components.ScreenHeader
import com.recallai.app.ui.components.SectionLabel
import com.recallai.app.ui.components.SelectChip
import com.recallai.app.ui.components.Tone
import com.recallai.app.ui.levelLabel
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.billing.Plan
import com.recallai.core.model.EducationLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* ================================================================ settings */

@Composable
fun SettingsScreen(nav: NavController) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val s by c.settings.settings.collectAsStateWithLifecycle()
    val plan by c.plan.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    RecallBackground {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.settings_title))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                ContentColumn {
                    // Plan
                    // Plan is the most prominent card in Settings.
                    RecallCard(Modifier.appear(0).testTag("settings_plan"), onClick = { nav.navigate(Routes.PAYWALL) }, color = RecallColors.DeepGreen, borderColor = RecallColors.DeepGreen) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(RecallIcons.Star, RecallColors.SoftYellow, RecallColors.YellowText, 48.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_plan), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
                                Text(stringResource(planName(plan)), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                                Text(stringResource(if (plan == Plan.FREE) R.string.home_plan_free_hint else R.string.home_plan_paid_hint), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                            }
                            if (plan == Plan.FREE) Badge(stringResource(R.string.home_upgrade), RecallColors.SoftYellow, RecallColors.YellowText)
                            else Icon(RecallIcons.Chevron, null, tint = Color.White)
                        }
                    }
                    if (plan != Plan.FREE) {
                        Spacer(Modifier.height(8.dp))
                        LinkRow(stringResource(R.string.settings_manage), RecallIcons.Settings) {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")))
                        }
                    }

                    SectionLabel(stringResource(R.string.settings_study), Modifier.padding(top = 18.dp))
                    Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    ChoiceRow(listOf("pl", "en"), s.language, { stringResource(if (it == "en") R.string.lang_en else R.string.lang_pl) }, { c.settings.setLanguage(it) })
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.settings_level), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    ChoiceRow(EducationLevel.entries, s.defaultLevel, { levelLabel(it) }, { c.settings.setDefaultLevel(it) })

                    SectionLabel(stringResource(R.string.settings_comfort), Modifier.padding(top = 18.dp))
                    ToggleRow(stringResource(R.string.settings_reduced_motion), null, s.reducedMotion) { c.settings.setReducedMotion(it) }
                    ToggleRow(stringResource(R.string.settings_haptics), null, s.haptics) { c.settings.setHaptics(it) }

                    SectionLabel(stringResource(R.string.settings_privacy_section), Modifier.padding(top = 18.dp))
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 8.dp)) {
                        Icon(RecallIcons.Shield, null, tint = RecallColors.GreenText, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.settings_memory), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.settings_memory_desc), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    LinkRow(stringResource(R.string.settings_delete_data), RecallIcons.Trash, danger = true) { confirmDelete = true }
                    if (deleted) { Spacer(Modifier.height(8.dp)); MessageCard(stringResource(R.string.settings_deleted), tone = Tone.SUCCESS) }

                    SectionLabel(stringResource(R.string.settings_legal), Modifier.padding(top = 18.dp))
                    LinkRow(stringResource(R.string.settings_terms), RecallIcons.Document) { nav.navigate(Routes.legal("terms")) }
                    LinkRow(stringResource(R.string.settings_privacy), RecallIcons.Shield) { nav.navigate(Routes.legal("privacy")) }
                    LinkRow(stringResource(R.string.settings_ai), RecallIcons.Sparkle) { nav.navigate(Routes.legal("ai")) }
                    LinkRow(stringResource(R.string.settings_licenses), RecallIcons.Library) { nav.navigate(Routes.legal("licenses")) }

                    if (BuildConfig.DEBUG) {
                        // Debug builds only: preview paid screens. The server still verifies real purchases.
                        SectionLabel("Debug build: simulate plan (UI only)", Modifier.padding(top = 18.dp))
                        ChoiceRow(listOf("", "FREE", "PRO", "ULTRA"), s.debugPlan, { it.ifEmpty { "Play" } }, { c.settings.setDebugPlan(it) })
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
                    AppIdRow(c.settings.installId)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = RecallColors.Card,
        title = { Text(stringResource(R.string.settings_delete_data)) },
        text = { Text(stringResource(R.string.settings_delete_data_body)) },
        confirmButton = {
            TextButton({
                confirmDelete = false
                scope.launch { c.repo.deleteAll(); c.settings.resetAfterDataDeletion(); deleted = true }
            }) { Text(stringResource(R.string.action_delete), color = RecallColors.CoralText) }
        },
        dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.action_cancel), color = RecallColors.TextSecondary) } },
    )
}

fun planName(p: Plan) = when (p) { Plan.FREE -> R.string.plan_free; Plan.PRO -> R.string.plan_pro; Plan.ULTRA -> R.string.plan_ultra }

@Composable
private fun ToggleRow(title: String, desc: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (desc != null) Text(desc, style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, null, colors = SwitchDefaults.colors(checkedTrackColor = RecallColors.DeepGreen, checkedThumbColor = Color.White, uncheckedTrackColor = RecallColors.Secondary, uncheckedBorderColor = RecallColors.Border))
    }
}

@Composable
private fun LinkRow(title: String, icon: ImageVector, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (danger) RecallColors.CoralText else RecallColors.GreenText, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = if (danger) RecallColors.CoralText else RecallColors.Text, modifier = Modifier.weight(1f))
        Icon(RecallIcons.Chevron, null, tint = RecallColors.TextSecondary, modifier = Modifier.size(18.dp))
    }
}

/* ================================================================ paywall */

@Composable
fun PaywallScreen(nav: NavController) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val plan by c.plan.collectAsStateWithLifecycle()
    val offers by c.billing.offers.collectAsStateWithLifecycle()
    val availability by c.billing.availability.collectAsStateWithLifecycle()

    RecallBackground {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.paywall_title), onBack = { nav.popBackStack() })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                ContentColumn {
                    Text(stringResource(R.string.paywall_subtitle), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                    Spacer(Modifier.height(14.dp))
                    if (availability == BillingAvailability.UNAVAILABLE) { MessageCard(stringResource(R.string.paywall_unavailable), tone = Tone.WARN); Spacer(Modifier.height(12.dp)) }

                    Box(Modifier.appear(0)) { PlanCard(Plan.FREE, plan, listOfNotNull(R.string.pf_quiz_limited, R.string.pf_practice, R.string.pf_text_teacher, R.string.pf_video_trial.takeIf { BuildConfig.VIDEO_TRIAL }, R.string.pf_panic, R.string.pf_ads), emptyList(), availability, null) }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.appear(1)) { PlanCard(Plan.PRO, plan, listOf(R.string.pf_more_ai, R.string.pf_voice, R.string.pf_photo_pdf, R.string.pf_personal, R.string.pf_no_ads), offers.filter { it.plan == Plan.PRO }, availability) { o ->
                        (context as? Activity)?.let { c.billing.launchPurchase(it, o) }
                    } }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.appear(2)) { PlanCard(Plan.ULTRA, plan, listOf(R.string.pf_all_pro, R.string.pf_video, R.string.pf_highest, R.string.pf_no_ads), offers.filter { it.plan == Plan.ULTRA }, availability) { o ->
                        (context as? Activity)?.let { c.billing.launchPurchase(it, o) }
                    } }
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.paywall_terms), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun PlanCard(p: Plan, current: Plan, features: List<Int>, offers: List<PlanOffer>, availability: BillingAvailability, onBuy: ((PlanOffer) -> Unit)?) {
    val highlight = p == Plan.PRO
    RecallCard(color = if (highlight) RecallColors.SoftGreen.copy(alpha = 0.45f) else RecallColors.Card, borderColor = if (highlight) RecallColors.Green else RecallColors.Border) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(planName(p)), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            if (p == current) Badge(stringResource(R.string.paywall_current), RecallColors.SoftGreen, RecallColors.GreenText)
        }
        if (p == Plan.FREE) Text(stringResource(R.string.paywall_price_free), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(10.dp))
        features.forEach { f ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(RecallIcons.Check, null, tint = RecallColors.GreenText, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(f), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (onBuy != null && p != current) {
            Spacer(Modifier.height(12.dp))
            when {
                availability != BillingAvailability.AVAILABLE -> Unit
                offers.isEmpty() -> Text(stringResource(R.string.paywall_loading), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    offers.forEach { o ->
                        // Price text comes from Google Play (localised, tax-inclusive). Never hard-coded.
                        val period = stringResource(if (o.billingPeriod == "P1Y") R.string.paywall_yearly else R.string.paywall_monthly)
                        PrimaryButton("${stringResource(R.string.paywall_subscribe)} · ${o.formattedPrice} / $period", { onBuy(o) },
                            color = if (p == Plan.ULTRA) RecallColors.Yellow else RecallColors.DeepGreen, contentColor = if (p == Plan.ULTRA) RecallColors.Text else Color.White)
                    }
                }
            }
        }
    }
}

/* ================================================================ legal */

/**
 * Renders bundled legal texts (assets/legal/<doc>_<lang>.md) and licence notices.
 * Supports '#' headings, '-' bullets and paragraphs.
 */
@Composable
fun LegalScreen(onBack: () -> Unit, doc: String) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val lang = c.settings.contentLanguage()
    val text by produceState("", doc, lang) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (doc == "licenses") {
                    val files = context.assets.list("licenses").orEmpty().sorted()
                    buildString {
                        append("# Open-source licences\n\nRecall AI includes the following open-source components. AndroidX, Jetpack Compose, Kotlin and kotlinx.coroutines are licensed under the Apache License 2.0. Google Play Billing Library and ML Kit are provided under the Android Software Development Kit License / Google APIs Terms of Service.\n\n")
                        files.forEach { f -> append("# ").append(f.removeSuffix(".txt")).append("\n\n").append(context.assets.open("licenses/$f").bufferedReader().use { it.readText() }).append("\n\n") }
                    }
                } else {
                    val name = if (context.assets.list("legal").orEmpty().contains("${doc}_$lang.md")) "${doc}_$lang.md" else "${doc}_en.md"
                    context.assets.open("legal/$name").bufferedReader().use { it.readText() }
                }
            }.getOrDefault("")
        }
    }
    val title = stringResource(when (doc) { "terms" -> R.string.settings_terms; "privacy" -> R.string.settings_privacy; "ai" -> R.string.settings_ai; else -> R.string.settings_licenses })
    RecallBackground {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title, onBack = onBack)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp)) {
                ContentColumn {
                    text.lines().forEach { line ->
                        when {
                            line.startsWith("# ") -> Text(line.removePrefix("# "), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                            line.startsWith("## ") -> Text(line.removePrefix("## "), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                            line.startsWith("- ") -> Row(Modifier.padding(vertical = 2.dp)) { Text("•  ", style = MaterialTheme.typography.bodyMedium); Text(line.removePrefix("- "), style = MaterialTheme.typography.bodyMedium) }
                            line.isBlank() -> Spacer(Modifier.height(6.dp))
                            else -> Text(line, style = MaterialTheme.typography.bodyMedium, color = RecallColors.Text)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

/** The random app identifier, tap to copy (support and tester access). Not linked to the student's identity. */
@Composable
private fun AppIdRow(id: String) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Text(
        stringResource(if (copied) R.string.settings_app_id_copied else R.string.settings_app_id, id),
        style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClickLabel = stringResource(R.string.settings_app_id_copy)) {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Recall app ID", id))
                copied = true
            }
            .padding(vertical = 6.dp),
    )
}
