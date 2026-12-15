package com.recallai.app.ui

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.recallai.app.BuildConfig
import com.recallai.app.R
import com.recallai.app.ui.flashcards.DeckEditScreen
import com.recallai.app.ui.flashcards.FlashcardCreateScreen
import com.recallai.app.ui.flashcards.ReviewScreen
import com.recallai.app.ui.home.HomeScreen
import com.recallai.app.ui.library.LibraryScreen
import com.recallai.app.ui.onboarding.OnboardingScreen
import com.recallai.app.ui.panic.PanicSessionScreen
import com.recallai.app.ui.panic.PanicSetupScreen
import com.recallai.app.ui.progress.ProgressScreen
import com.recallai.app.ui.quiz.QuizPlayScreen
import com.recallai.app.ui.quiz.QuizResultsScreen
import com.recallai.app.ui.quiz.QuizSetupScreen
import com.recallai.app.ui.settings.LegalScreen
import com.recallai.app.ui.settings.PaywallScreen
import com.recallai.app.ui.settings.SettingsScreen
import com.recallai.app.ui.teacher.TeacherScreen
import com.recallai.app.ui.theme.LocalRecallPrefs
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val LIBRARY = "library"
    const val PROGRESS = "progress"
    const val SETTINGS = "settings"
    const val QUIZ_NEW = "quiz/new?topic={topic}&subject={subject}"
    const val QUIZ_PLAY = "quiz/play/{quizId}"
    const val QUIZ_RESULTS = "quiz/results/{attemptId}"
    const val CARDS_NEW = "cards/new?quizId={quizId}&attemptId={attemptId}"
    const val CARDS_REVIEW = "cards/review/{deckId}?all={all}"
    const val CARDS_EDIT = "cards/edit/{deckId}"
    const val TEACHER = "teacher?concept={concept}&subject={subject}"
    const val PANIC = "panic?topic={topic}&subject={subject}"
    const val PANIC_SESSION = "panic/session/{panicId}"
    const val PAYWALL = "paywall"
    /** Debug builds only: look at the sign-in screen before Firebase is connected. */
    const val AUTH_PREVIEW = "debug/signin"
    const val LEGAL = "legal/{doc}"

    private fun e(s: String?) = Uri.encode(s ?: "")
    fun quizNew(topic: String? = null, subject: String? = null) = "quiz/new?topic=${e(topic)}&subject=${e(subject)}"
    fun quizPlay(id: String) = "quiz/play/$id"
    fun quizResults(attemptId: String) = "quiz/results/$attemptId"
    fun cardsNew(quizId: String? = null, attemptId: String? = null) = "cards/new?quizId=${e(quizId)}&attemptId=${e(attemptId)}"
    fun cardsReview(deckId: String, all: Boolean) = "cards/review/$deckId?all=$all"
    fun cardsEdit(deckId: String) = "cards/edit/$deckId"
    fun teacher(concept: String? = null, subject: String? = null) = "teacher?concept=${e(concept)}&subject=${e(subject)}"
    fun panic(topic: String? = null, subject: String? = null) = "panic?topic=${e(topic)}&subject=${e(subject)}"
    fun panicSession(id: String) = "panic/session/$id"
    fun legal(doc: String) = "legal/$doc"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.HOME, R.string.nav_home, RecallIcons.Home),
    Tab(Routes.LIBRARY, R.string.nav_library, RecallIcons.Library),
    Tab(Routes.PROGRESS, R.string.nav_progress, RecallIcons.Progress),
    Tab(Routes.SETTINGS, R.string.nav_settings, RecallIcons.Settings),
)

@Composable
fun RecallRoot() {
    val container = LocalContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val showNav = current in TABS.map { it.route }
    // Home is always the root of the graph (tabs pop back to it). First-run onboarding is shown
    // outside the graph, so it can never become a missing start destination.
    val start = Routes.HOME
    if (!settings.onboardingDone(BuildConfig.TERMS_VERSION)) {
        var legalDoc by rememberSaveable { mutableStateOf<String?>(null) }
        val doc = legalDoc
        if (doc != null) {
            BackHandler { legalDoc = null }
            LegalScreen(onBack = { legalDoc = null }, doc = doc)
        } else OnboardingScreen(onDone = {}, openLegal = { legalDoc = it })
        return
    }

    // Accounts are required once the app is built with Firebase (google-services.json). Shown after onboarding,
    // so the age step and parental consent come first.
    val user by container.auth.user.collectAsStateWithLifecycle()
    if (container.auth.enabled && user == null) {
        var legalDoc by rememberSaveable { mutableStateOf<String?>(null) }
        val doc = legalDoc
        if (doc != null) {
            BackHandler { legalDoc = null }
            LegalScreen(onBack = { legalDoc = null }, doc = doc)
        } else com.recallai.app.ui.auth.SignInScreen(openLegal = { legalDoc = it })
        return
    }

    // Shortcut from a home-screen widget: open that tool on top of Home.
    val pending by container.pendingOpen.collectAsStateWithLifecycle()
    val graphReady = entry != null
    LaunchedEffect(pending, graphReady) {
        if (!graphReady) return@LaunchedEffect
        val route = when (pending) {
            "quiz" -> Routes.quizNew()
            "cards" -> Routes.cardsNew()
            "panic" -> Routes.panic()
            "teacher" -> Routes.teacher()
            else -> null
        } ?: return@LaunchedEffect
        container.pendingOpen.value = null
        nav.navigate(route) { launchSingleTop = true }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(RecallColors.Background)) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                if (showNav) RecallRail(nav, current)
                Box(Modifier.weight(1f)) { RecallNavHost(nav, start) }
            }
        } else {
            Scaffold(
                containerColor = RecallColors.Background,
                contentWindowInsets = WindowInsets(0),
                bottomBar = { if (showNav) RecallBottomBar(nav, current) },
            ) { padding ->
                Box(Modifier.padding(bottom = padding.calculateBottomPadding())) { RecallNavHost(nav, start) }
            }
        }
    }
}

private fun isTab(route: String?) = TABS.any { it.route == route }

private fun NavHostController.switchTab(route: String) {
    if (route == Routes.HOME) {
        // Home is the root: just pop everything above it.
        if (!popBackStack(Routes.HOME, inclusive = false)) navigate(Routes.HOME) { launchSingleTop = true }
        return
    }
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Flat tab bar on a hairline, Duolingo-style: the active tab sits in an outlined rounded square. */
@Composable
private fun RecallBottomBar(nav: NavHostController, current: String?) {
    val reduced = LocalRecallPrefs.current.reducedMotion
    Column(Modifier.fillMaxWidth().background(RecallColors.Card)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(RecallColors.Border))
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 480.dp).fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TABS.forEach { tab ->
                val selected = current == tab.route
                val bg by animateColorAsState(if (selected) RecallColors.SoftGreen else Color.Transparent, tween(if (reduced) 0 else 160), label = "navBg")
                val edge by animateColorAsState(if (selected) RecallColors.Green else Color.Transparent, tween(if (reduced) 0 else 160), label = "navEdge")
                val fg by animateColorAsState(if (selected) RecallColors.GreenText else RecallColors.TextSecondary, tween(if (reduced) 0 else 160), label = "navFg")
                val scale by animateFloatAsState(if (selected && !reduced) 1.12f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "navIcon")
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier.weight(1f).clip(shape).background(bg).border(2.dp, edge, shape)
                        .testTag("nav_${tab.route}")
                        .clickable(role = Role.Tab) { nav.switchTab(tab.route) }
                        .semantics { this.selected = selected }
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(tab.icon, null, Modifier.size(24.dp).scale(scale), tint = fg)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(tab.label), style = MaterialTheme.typography.labelSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = fg, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun RecallRail(nav: NavHostController, current: String?) {
    NavigationRail(containerColor = RecallColors.Card, modifier = Modifier.padding(top = 24.dp)) {
        TABS.forEach { tab ->
            NavigationRailItem(
                modifier = Modifier.testTag("nav_${tab.route}"),
                selected = current == tab.route,
                onClick = { nav.switchTab(tab.route) },
                icon = { Icon(tab.icon, null) },
                label = { Text(stringResource(tab.label)) },
                colors = NavigationRailItemDefaults.colors(selectedIconColor = RecallColors.GreenText, indicatorColor = RecallColors.SoftGreen, selectedTextColor = RecallColors.GreenText),
            )
        }
    }
}

@Composable
private fun RecallNavHost(nav: NavHostController, start: String) {
    val reduced = LocalRecallPrefs.current.reducedMotion
    val d = if (reduced) 0 else 260
    fun str(name: String) = navArgument(name) { type = NavType.StringType; defaultValue = "" }
    NavHost(
        nav, startDestination = start,
        enterTransition = {
            if (reduced) fadeIn(tween(0))
            else if (isTab(initialState.destination.route) && isTab(targetState.destination.route)) fadeIn(tween(220))
            else fadeIn(tween(d)) + slideInHorizontally(tween(d)) { it / 12 }
        },
        exitTransition = { fadeOut(tween(if (reduced) 0 else d / 2)) },
        popEnterTransition = { fadeIn(tween(if (reduced) 0 else d)) },
        popExitTransition = { if (reduced) fadeOut(tween(0)) else fadeOut(tween(d / 2)) + slideOutHorizontally(tween(d)) { it / 12 } },
    ) {
        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                onDone = {
                    // Opened from a consent gate: go back to it.
                    if (!nav.popBackStack()) nav.navigate(Routes.HOME)
                },
                openLegal = { nav.navigate(Routes.legal(it)) },
            )
        }
        composable(Routes.HOME) { HomeScreen(nav) }
        composable(Routes.LIBRARY) { LibraryScreen(nav) }
        composable(Routes.PROGRESS) { ProgressScreen(nav) }
        composable(Routes.SETTINGS) { SettingsScreen(nav) }
        composable(Routes.QUIZ_NEW, listOf(str("topic"), str("subject"))) { e ->
            QuizSetupScreen(nav, e.arguments?.getString("topic").orEmpty(), e.arguments?.getString("subject").orEmpty())
        }
        composable(Routes.QUIZ_PLAY, listOf(str("quizId"))) { e -> QuizPlayScreen(nav, e.arguments?.getString("quizId").orEmpty()) }
        composable(Routes.QUIZ_RESULTS, listOf(str("attemptId"))) { e -> QuizResultsScreen(nav, e.arguments?.getString("attemptId").orEmpty()) }
        composable(Routes.CARDS_NEW, listOf(str("quizId"), str("attemptId"))) { e ->
            FlashcardCreateScreen(nav, e.arguments?.getString("quizId").orEmpty(), e.arguments?.getString("attemptId").orEmpty())
        }
        composable(Routes.CARDS_REVIEW, listOf(str("deckId"), navArgument("all") { type = NavType.BoolType; defaultValue = false })) { e ->
            ReviewScreen(nav, e.arguments?.getString("deckId").orEmpty(), e.arguments?.getBoolean("all") ?: false)
        }
        composable(Routes.CARDS_EDIT, listOf(str("deckId"))) { e -> DeckEditScreen(nav, e.arguments?.getString("deckId").orEmpty()) }
        composable(Routes.TEACHER, listOf(str("concept"), str("subject"))) { e ->
            TeacherScreen(nav, e.arguments?.getString("concept").orEmpty(), e.arguments?.getString("subject").orEmpty())
        }
        composable(Routes.PANIC, listOf(str("topic"), str("subject"))) { e ->
            PanicSetupScreen(nav, e.arguments?.getString("topic").orEmpty(), e.arguments?.getString("subject").orEmpty())
        }
        composable(Routes.PANIC_SESSION, listOf(str("panicId"))) { e -> PanicSessionScreen(nav, e.arguments?.getString("panicId").orEmpty()) }
        composable(Routes.PAYWALL) { PaywallScreen(nav) }
        if (BuildConfig.DEBUG) composable(Routes.AUTH_PREVIEW) { com.recallai.app.ui.auth.SignInScreen(openLegal = { nav.navigate(Routes.legal(it)) }) }
        composable(Routes.LEGAL, listOf(str("doc"))) { e -> LegalScreen(onBack = { nav.popBackStack() }, doc = e.arguments?.getString("doc").orEmpty()) }
    }
}
