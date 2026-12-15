package com.recallai.app.ui.settings

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader

/** Colours of the three plan coins (bronze = Free, silver = Pro, gold = Ultra). Same values as assets/coins. */
data class CoinMetal(val rim: Color, val face: Color, val glow: Color)

val CoinMetals = listOf(
    CoinMetal(Color(0xFFD9946C), Color(0xFF70402B), Color(0xFFFF8A4C)),
    CoinMetal(Color(0xFFF0F3F7), Color(0xFF868D98), Color(0xFF9DBDFF)),
    CoinMetal(Color(0xFFF4D27A), Color(0xFF8F6A1E), Color(0xFFFFC940)),
)

private const val COINS_URL = "https://appassets.androidplatform.net/assets/coins/index.html"

/** Events from the coins page. Called on a WebView thread, so we hop to main. */
private class CoinBridge(
    private val onPick: (Int) -> Unit,
    private val onStep: (Int) -> Unit,
    private val onReady: () -> Unit,
    private val onFail: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    @JavascriptInterface fun onPick(i: Int) { main.post { onPick.invoke(i) } }
    @JavascriptInterface fun onStep(d: Int) { main.post { onStep.invoke(d) } }
    @JavascriptInterface fun onReady() { main.post { onReady.invoke() } }
    @JavascriptInterface fun onFail(reason: String) { main.post { onFail.invoke(reason) } }
}

/**
 * The 3D coin carousel (three.js, bundled locally in assets/coins, no network). Tap a side coin or swipe to change
 * plan, tap the front coin to spin it. Falls back to flat Compose coins if WebGL is not available.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CoinStage(active: Int, celebrate: Int, reducedMotion: Boolean, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val pick by rememberUpdatedState(onPick)
    val current by rememberUpdatedState(active)
    val fade by animateFloatAsState(if (ready) 1f else 0f, tween(if (reducedMotion) 0 else 420), label = "coinsFade")

    Box(modifier.fillMaxWidth().aspectRatio(4f / 3f), contentAlignment = Alignment.Center) {
        if (failed) {
            FlatCoins(active, onPick)
        } else {
            // While three.js starts, a soft glow in the picked coin's colour holds the space.
            if (fade < 1f) {
                Box(
                    Modifier.fillMaxWidth(0.62f).aspectRatio(1f).alpha(1f - fade)
                        .background(Brush.radialGradient(listOf(CoinMetals[active].glow.copy(alpha = 0.35f), CoinMetals[active].glow.copy(alpha = 0.08f), Color.Transparent)), CircleShape),
                )
            }
            AndroidView(
                modifier = Modifier.fillMaxSize().alpha(fade),
                factory = { ctx ->
                    val loader = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx)).build()
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        isVerticalScrollBarEnabled = false
                        isHorizontalScrollBarEnabled = false
                        overScrollMode = View.OVER_SCROLL_NEVER
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.domStorageEnabled = false
                        addJavascriptInterface(
                            CoinBridge(
                                onPick = { i -> pick(i) },
                                onStep = { d -> pick(((current + d) % 3 + 3) % 3) },
                                onReady = { ready = true },
                                onFail = { failed = true },
                            ),
                            "Android",
                        )
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = loader.shouldInterceptRequest(request.url)
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                                failed = true
                                return true
                            }
                        }
                        loadUrl("$COINS_URL?active=$active&calm=${if (reducedMotion) 1 else 0}")
                        webView = this
                    }
                },
            )
        }
    }

    LaunchedEffect(active, ready) { if (ready) webView?.evaluateJavascript("window.coins.setActive($active)", null) }
    LaunchedEffect(celebrate) { if (celebrate > 0 && ready) webView?.evaluateJavascript("window.coins.celebrate()", null) }

    // Stop drawing while the app is in the background.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_PAUSE -> { webView?.evaluateJavascript("window.coins.pause(true)", null); webView?.onPause() }
                Lifecycle.Event.ON_RESUME -> { webView?.onResume(); webView?.evaluateJavascript("window.coins.pause(false)", null) }
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            webView?.destroy()
            webView = null
        }
    }
}

/** Flat fallback: three shaded discs, the chosen one bigger. */
@Composable
private fun FlatCoins(active: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        CoinMetals.forEachIndexed { i, m ->
            val size by animateDpAsState(if (i == active) 128.dp else 80.dp, spring(dampingRatio = 0.6f, stiffness = 300f), label = "coin$i")
            Box(
                Modifier.size(size)
                    .border(6.dp, m.rim.copy(alpha = 0.6f), CircleShape)
                    .background(Brush.radialGradient(listOf(Color.White, m.rim, m.face)), CircleShape)
                    .clickable(role = Role.RadioButton) { onPick(i) },
            )
        }
    }
}
