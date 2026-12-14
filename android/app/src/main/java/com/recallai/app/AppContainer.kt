package com.recallai.app

import android.app.Application
import com.recallai.app.ads.AdsManager
import com.recallai.app.billing.BillingManager
import com.recallai.app.data.MaterialReader
import com.recallai.app.data.RecallApi
import com.recallai.app.data.SettingsStore
import com.recallai.app.data.StudyRepository
import com.recallai.core.billing.Plan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** Manual dependency wiring: small, explicit, no DI framework or annotation processing. */
class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings = SettingsStore(app)
    val repo = StudyRepository(File(app.filesDir, "study"))
    val billing = BillingManager(app, scope)
    val api = RecallApi(BuildConfig.API_BASE_URL, { settings.installId }, { billing.activePurchaseToken })
    val materials = MaterialReader(app)
    val ads = AdsManager(app, settings, scope)

    /**
     * Plan shown in the UI. Debug builds can simulate a plan for screen testing; the server still
     * treats such requests as Free because it verifies purchases itself.
     */
    val plan: StateFlow<Plan> = combine(billing.plan, settings.settings) { p, s ->
        if (BuildConfig.DEBUG && s.debugPlan.isNotEmpty()) runCatching { Plan.valueOf(s.debugPlan) }.getOrDefault(p) else p
    }.stateIn(scope, SharingStarted.Eagerly, Plan.FREE)

    fun start() {
        scope.launch { repo.load() }
        billing.start()
    }
}

class RecallApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.settings.applyLanguage()
        container.start()
    }
}
