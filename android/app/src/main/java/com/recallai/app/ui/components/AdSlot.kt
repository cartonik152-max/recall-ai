package com.recallai.app.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.recallai.app.R
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.core.ads.AdPlacement
import com.recallai.core.ads.AdPolicy
import com.recallai.core.ads.StudyContext

/**
 * The only places an ad may ever appear (after a quiz, after a flashcard session, in the Library),
 * gated by [AdPolicy]. No third-party ad SDK is bundled yet (see docs/ADS.md), so the slot shows
 * Recall's own upgrade card — never anything during studying, and never for Pro/Ultra.
 */
@Composable
fun AdSlot(placement: AdPlacement, context: StudyContext, onUpgrade: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalContainer.current
    val plan by c.plan.collectAsStateWithLifecycle()
    // Decide once when the slot appears, so the card doesn't vanish when the counter resets.
    val show = remember(plan) {
        AdPolicy.canShow(plan, placement, context, c.settings.settings.value.completionsSinceAd, adsPermittedForUser = true)
    }
    if (!show) return
    LaunchedEffect(Unit) { if (placement != AdPlacement.LIBRARY) c.settings.resetAdCounter() }
    RecallCard(modifier, color = RecallColors.Secondary, onClick = onUpgrade) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(RecallIcons.Star, RecallColors.SoftYellow, RecallColors.YellowText, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ad_house_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.ad_house_body), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
            }
        }
    }
}
