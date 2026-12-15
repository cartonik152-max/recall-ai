package com.recallai.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.RecallRoot
import com.recallai.app.ui.theme.RecallTheme

/** AppCompatActivity so per-app language works on Android 12 and lower. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as RecallApplication).container
        // Polish by default. Must run with an activity alive: AppCompat ignores it in Application.onCreate.
        container.settings.applyLanguage()
        if (savedInstanceState == null) takeWidgetTarget(intent)
        enableEdgeToEdge()
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalContainer provides container) {
                RecallTheme(reducedMotionSetting = settings.reducedMotion, haptics = settings.haptics) {
                    RecallRoot()
                }
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        takeWidgetTarget(intent)
    }

    /** Only the fixed widget targets are accepted; anything else in the extra is ignored. */
    private fun takeWidgetTarget(intent: android.content.Intent?) {
        val target = intent?.getStringExtra(com.recallai.app.widget.RecallWidgets.EXTRA_OPEN) ?: return
        if (target in com.recallai.app.widget.RecallWidgets.TARGETS) (application as RecallApplication).container.pendingOpen.value = target
        intent.removeExtra(com.recallai.app.widget.RecallWidgets.EXTRA_OPEN)
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        val c = (application as RecallApplication).container
        // Ads (and the EU consent form) only after onboarding, so the age band is known.
        if (c.settings.settings.value.onboardingDone(BuildConfig.TERMS_VERSION)) c.ads.initialize(this)
    }

    override fun onResume() {
        super.onResume()
        // Picks up purchases made or cancelled outside the app.
        (application as RecallApplication).container.billing.refreshPurchases()
        (application as RecallApplication).container.refreshServerPlan()
    }
}
