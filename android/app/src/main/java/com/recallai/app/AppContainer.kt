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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** Manual dependency wiring: small, explicit, no DI framework or annotation processing. */
class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings = SettingsStore(app)
    val repo = StudyRepository(File(app.filesDir, "study"))
    val billing = BillingManager(app, scope)
    val auth = com.recallai.app.auth.AuthManager(app)
    val api = RecallApi(BuildConfig.API_BASE_URL, { settings.installId }, { billing.activePurchaseToken }, { auth.idToken() })
    val materials = MaterialReader(app)
    val ads = AdsManager(app, settings, scope)

    /**
     * Plan shown in the UI. Debug builds can simulate a plan for screen testing; the server still
     * treats such requests as Free because it verifies purchases itself.
     */
    private val serverPlan = MutableStateFlow(Plan.FREE)

    val plan: StateFlow<Plan> = combine(billing.plan, serverPlan, settings.settings) { p, server, s ->
        val real = if (server.ordinal > p.ordinal) server else p
        if (BuildConfig.DEBUG && s.debugPlan.isNotEmpty()) runCatching { Plan.valueOf(s.debugPlan) }.getOrDefault(real) else real
    }.stateIn(scope, SharingStarted.Eagerly, Plan.FREE)

    /** Asks the server which plan it grants (e.g. testers listed in TESTER_IDS). Only after AI consent. */
    fun refreshServerPlan() {
        if (!api.isConfigured || !settings.settings.value.aiAllowed) return
        scope.launch { runCatching { api.serverPlan() }.onSuccess { serverPlan.value = it } }
    }

    /** A screen a home-screen widget asked to open ("quiz", "cards", "panic", "teacher"); consumed by RecallRoot. */
    val pendingOpen = MutableStateFlow<String?>(null)

    fun start() {
        scope.launch { repo.load() }
        billing.start()
        // Keep home-screen widgets in step with real study activity (new sessions, deletions).
        scope.launch {
            repo.data.map { d -> d.loaded to d.events.size }.distinctUntilChanged().collect { (loaded, _) ->
                if (loaded) com.recallai.app.widget.RecallWidgets.refresh(app)
            }
        }
    }
}

class RecallApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.start()
    }
}
