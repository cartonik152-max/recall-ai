package com.recallai.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.recallai.app.R
import com.recallai.app.ui.components.IconBubble
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.RecallCard
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons

/**
 * AI features are shown only when the legal preconditions are met (terms accepted and, for younger
 * students, recorded parental consent). Saved materials keep working regardless.
 */
@Composable
fun ColumnScope.AiConsentGate(nav: NavController, content: @Composable ColumnScope.() -> Unit) {
    val settings by LocalContainer.current.settings.settings.collectAsStateWithLifecycle()
    if (settings.aiAllowed) {
        content()
    } else {
        Column(Modifier.padding(20.dp)) {
            RecallCard {
                IconBubble(RecallIcons.Lock, RecallColors.SoftYellow, RecallColors.YellowText)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.ai_locked_title), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.ai_locked_body), style = MaterialTheme.typography.bodyMedium, color = RecallColors.TextSecondary)
                Spacer(Modifier.height(16.dp))
                PrimaryButton(stringResource(R.string.ai_locked_action), { nav.navigate(Routes.ONBOARDING) })
            }
        }
    }
}
