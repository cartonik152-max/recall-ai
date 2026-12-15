package com.recallai.app.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.recallai.app.BuildConfig
import com.recallai.app.R
import com.recallai.app.billing.BillingAvailability
import com.recallai.app.billing.PlanOffer
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.components.ContentColumn
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.ScreenHeader
import com.recallai.app.ui.components.Tactile
import com.recallai.app.ui.components.Tone
import com.recallai.app.ui.components.appear
import com.recallai.app.ui.components.rememberHaptics
import com.recallai.app.ui.theme.LocalRecallPrefs
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.billing.Plan
import java.text.NumberFormat
import java.util.Currency
import kotlin.math.roundToInt

private data class Feature(val text: Int, val icon: ImageVector)

private fun featuresOf(p: Plan): List<Feature> = when (p) {
    Plan.FREE -> listOfNotNull(
        Feature(R.string.pf_quiz_limited, RecallIcons.Quiz),
        Feature(R.string.pf_practice, RecallIcons.Cards),
        Feature(R.string.pf_text_teacher, RecallIcons.Teacher),
        Feature(R.string.pf_video_trial, RecallIcons.Video).takeIf { BuildConfig.VIDEO_TRIAL },
        Feature(R.string.pf_panic, RecallIcons.Panic),
        Feature(R.string.pf_ads, RecallIcons.Flag),
    )
    Plan.PRO -> listOf(
        Feature(R.string.pf_more_ai, RecallIcons.Sparkle),
        Feature(R.string.pf_voice, RecallIcons.Mic),
        Feature(R.string.pf_photo_pdf, RecallIcons.Camera),
        Feature(R.string.pf_personal, RecallIcons.Target),
        Feature(R.string.pf_no_ads, RecallIcons.Shield),
    )
    Plan.ULTRA -> listOf(
        Feature(R.string.pf_all_pro, RecallIcons.Star),
        Feature(R.string.pf_video, RecallIcons.Video),
        Feature(R.string.pf_highest, RecallIcons.Flame),
        Feature(R.string.pf_no_ads, RecallIcons.Shield),
    )
}

private fun descOf(p: Plan) = when (p) { Plan.FREE -> R.string.plan_desc_free; Plan.PRO -> R.string.plan_desc_pro; Plan.ULTRA -> R.string.plan_desc_ultra }

/** Readable text colour tinted towards a coin's glow. */
private fun tint(glow: Color, amount: Float = 0.5f) = lerp(glow, RecallColors.Text, amount)

/**
 * Plan picker with 3D coins (bronze Free, silver Pro, gold Ultra). Prices always come from Google Play; nothing
 * here invents a discount, a timer or a price. The renewal and cancellation terms stay visible under the button.
 */
@Composable
fun PaywallScreen(nav: NavController) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val current by c.plan.collectAsStateWithLifecycle()
    val offers by c.billing.offers.collectAsStateWithLifecycle()
    val availability by c.billing.availability.collectAsStateWithLifecycle()
    val reduced = LocalRecallPrefs.current.reducedMotion
    val haptics = rememberHaptics()

    // Start on the plan you have, or on Pro (the recommended one) if you are on Free.
    var selected by rememberSaveable { mutableIntStateOf(if (current == Plan.FREE) Plan.PRO.ordinal else current.ordinal) }
    var yearly by rememberSaveable { mutableStateOf(false) }
    var celebrate by remember { mutableIntStateOf(0) }
    val plan = Plan.entries[selected]
    val metal = CoinMetals[selected]

    val planOffers = offers.filter { it.plan == plan }
    val monthly = planOffers.firstOrNull { it.billingPeriod == "P1M" }
    val annual = planOffers.firstOrNull { it.billingPeriod == "P1Y" }
    val useYearly = yearly && annual != null
    val offer: PlanOffer? = if (useYearly) annual else monthly ?: annual
    val savePercent = if (monthly != null && annual != null && monthly.currencyCode == annual.currencyCode && monthly.priceMicros > 0) {
        ((1.0 - annual.priceMicros.toDouble() / (monthly.priceMicros * 12.0)) * 100).roundToInt().takeIf { it > 0 }
    } else null

    fun choose(i: Int) { if (i != selected) { selected = i; haptics(false) } }

    RecallBackground {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(stringResource(R.string.paywall_title), onBack = { nav.popBackStack() })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                ContentColumn(Modifier.padding(bottom = 24.dp)) {
                    if (availability == BillingAvailability.UNAVAILABLE) {
                        MessageCard(stringResource(R.string.paywall_unavailable), tone = Tone.WARN); Spacer(Modifier.height(12.dp))
                    }
                    Column(
                        Modifier.appear(0).testTag("paywall_card")
                            .shadow(24.dp, RoundedCornerShape(24.dp), ambientColor = RecallColors.Shadow, spotColor = RecallColors.Shadow)
                            .clip(RoundedCornerShape(24.dp)).background(RecallColors.Card)
                            .border(1.dp, RecallColors.Border, RoundedCornerShape(24.dp))
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(R.string.paywall_eyebrow), style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
                        Spacer(Modifier.height(2.dp))
                        PlanTitle(plan, current, metal.glow, reduced)

                        CoinStage(
                            active = selected, celebrate = celebrate, reducedMotion = reduced, onPick = ::choose,
                        )

                        PlanTabs(selected, ::choose)
                        Spacer(Modifier.height(12.dp))

                        // details
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(RecallColors.Background).border(1.dp, RecallColors.Border, RoundedCornerShape(20.dp)).padding(18.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                                PriceBlock(plan, offer, availability, Modifier.weight(1f), reduced)
                                if (annual != null) {
                                    YearlySwitch(yearly, savePercent, metal.glow) { yearly = it; haptics(false) }
                                } else if (plan == Plan.ULTRA && monthly != null) {
                                    Text(stringResource(R.string.paywall_monthly_only), style = MaterialTheme.typography.labelSmall, color = RecallColors.TextSecondary)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            AnimatedContent(plan, transitionSpec = { riseIn(reduced) togetherWith fadeOut(tween(90)) }, label = "desc") { p ->
                                Text(stringResource(descOf(p)), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                            }
                            Spacer(Modifier.height(14.dp))
                            key(plan) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    featuresOf(plan).forEachIndexed { i, f ->
                                        Row(Modifier.appear(i + 1), verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(28.dp).clip(CircleShape).background(metal.glow.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                                                Icon(f.icon, null, tint = tint(metal.glow, 0.45f), modifier = Modifier.size(16.dp))
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Text(stringResource(f.text), style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Cta(plan, current, offer, availability, metal.glow) {
                            when {
                                plan == current && current == Plan.FREE -> Unit
                                plan == current || plan == Plan.FREE -> context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions?package=${context.packageName}")),
                                )
                                offer != null -> {
                                    celebrate++
                                    (context as? Activity)?.let { c.billing.launchPurchase(it, offer) }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            stringResource(R.string.paywall_terms), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun riseIn(reduced: Boolean) =
    if (reduced) fadeIn(tween(0)) else fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 3 }

@Composable
private fun PlanTitle(plan: Plan, current: Plan, glow: Color, reduced: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(plan, transitionSpec = { riseIn(reduced) togetherWith fadeOut(tween(90)) }, label = "planName") { p ->
            Text(
                stringResource(planName(p)).uppercase(), fontSize = 38.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp, color = RecallColors.Text, fontFamily = com.recallai.app.ui.theme.Nunito,
            )
        }
        val badge = when {
            plan == current -> R.string.paywall_current
            plan == Plan.PRO -> R.string.paywall_badge_recommended
            else -> null
        }
        AnimatedContent(badge to plan, transitionSpec = {
            (if (reduced) fadeIn(tween(0)) else fadeIn(tween(200)) + scaleIn(spring(dampingRatio = 0.45f, stiffness = 500f), initialScale = 0.6f)) togetherWith fadeOut(tween(80))
        }, label = "badge") { (b, _) ->
            if (b != null) {
                Text(
                    stringResource(b), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = tint(glow, 0.55f),
                    modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(8.dp)).background(glow.copy(alpha = 0.22f)).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** Free / Pro / Ultra pill switch with a sliding knob and a tiny metal dot per plan. */
@Composable
private fun PlanTabs(selected: Int, onSelect: (Int) -> Unit) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(RecallColors.Background).border(2.dp, RecallColors.BorderDark, RoundedCornerShape(16.dp)).padding(4.dp),
    ) {
        val w = maxWidth / 3
        val x by animateDpAsState(w * selected, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "knob")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(RecallColors.Card).border(2.dp, RecallColors.BorderDark, RoundedCornerShape(12.dp)))
        Row(Modifier.fillMaxSize().selectableGroup()) {
            Plan.entries.forEachIndexed { i, p ->
                val m = CoinMetals[i]
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                        .selectable(selected = i == selected, role = Role.Tab, onClick = { onSelect(i) })
                        .testTag("paywall_tab_${p.name.lowercase()}"),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color.White, m.rim, m.face))))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(planName(p)), style = MaterialTheme.typography.titleSmall,
                        color = if (i == selected) RecallColors.Text else RecallColors.TextSecondary,
                        fontWeight = if (i == selected) FontWeight.Bold else FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

private data class PriceState(val plan: Plan, val offer: PlanOffer?, val loading: Boolean)

@Composable
private fun PriceBlock(plan: Plan, offer: PlanOffer?, availability: BillingAvailability, modifier: Modifier, reduced: Boolean) {
    val state = PriceState(plan, offer, plan != Plan.FREE && offer == null && availability != BillingAvailability.UNAVAILABLE)
    AnimatedContent(state, modifier, transitionSpec = { riseIn(reduced) togetherWith fadeOut(tween(90)) }, label = "price") { st ->
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                val o = st.offer
                val (price, period) = when {
                    st.plan == Plan.FREE -> stringResource(R.string.paywall_price_free) to stringResource(R.string.paywall_per_month)
                    o != null -> o.formattedPrice to stringResource(if (o.billingPeriod == "P1Y") R.string.paywall_per_year else R.string.paywall_per_month)
                    else -> "—" to ""
                }
                Text(price, fontSize = 34.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, color = RecallColors.Text)
                if (period.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Text(period, style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary, modifier = Modifier.padding(bottom = 5.dp))
                }
            }
            val o = st.offer
            if (st.loading) {
                Text(stringResource(R.string.paywall_loading), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
            } else if (o != null && o.billingPeriod == "P1Y" && o.priceMicros > 0 && o.currencyCode.isNotEmpty()) {
                // The same Google Play price split over 12 months, for comparison only. Billed once a year.
                val perMonth = runCatching {
                    NumberFormat.getCurrencyInstance().apply { currency = Currency.getInstance(o.currencyCode) }.format(o.priceMicros / 12.0 / 1_000_000.0)
                }.getOrNull()
                if (perMonth != null) Text(stringResource(R.string.paywall_yearly_equiv, perMonth), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun YearlySwitch(checked: Boolean, savePercent: Int?, glow: Color, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.paywall_yearly), style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
        if (savePercent != null) {
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.paywall_save, savePercent), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = tint(glow, 0.55f))
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked, null,
            colors = SwitchDefaults.colors(checkedTrackColor = tint(glow, 0.35f), checkedThumbColor = Color.White, uncheckedTrackColor = RecallColors.Border, uncheckedBorderColor = RecallColors.BorderDark, uncheckedThumbColor = Color.White),
        )
    }
}

@Composable
private fun Cta(plan: Plan, current: Plan, offer: PlanOffer?, availability: BillingAvailability, glow: Color, onClick: () -> Unit) {
    val name = stringResource(planName(plan))
    val (label, enabled) = when {
        plan == current && current == Plan.FREE -> stringResource(R.string.paywall_cta_current) to false
        plan == current || plan == Plan.FREE -> stringResource(R.string.paywall_cta_manage) to true
        availability != BillingAvailability.AVAILABLE -> stringResource(R.string.paywall_cta_get, name) to false
        offer == null -> stringResource(R.string.paywall_loading) to false
        else -> stringResource(R.string.paywall_cta_get, name) to true
    }
    val face = if (enabled) RecallColors.Text else lerp(RecallColors.Text, RecallColors.Background, 0.6f)
    Tactile(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("paywall_cta")
            .shadow(if (enabled) 16.dp else 0.dp, RoundedCornerShape(16.dp), ambientColor = glow, spotColor = glow),
        RoundedCornerShape(16.dp), face = face, lip = if (enabled) Color.Black else lerp(Color.Black, RecallColors.Background, 0.6f),
        depth = 4.dp, enabled = enabled, onClick = onClick,
    ) {
        AnimatedContent(label, label = "cta") { l ->
            Text(l.uppercase(), style = com.recallai.app.ui.components.buttonLabelStyle(), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp))
        }
    }
}
