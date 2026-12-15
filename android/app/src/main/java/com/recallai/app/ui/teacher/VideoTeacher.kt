package com.recallai.app.ui.teacher

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebViewAssetLoader
import com.recallai.app.R
import com.recallai.app.data.ApiException
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.Persona
import com.recallai.app.ui.components.Badge
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.PrimaryButton
import com.recallai.app.ui.components.Tone
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.voice.Pcm
import com.recallai.app.voice.VoiceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.layout.onSizeChanged
import com.recallai.app.ui.components.SecondaryButton
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import android.os.SystemClock
import java.io.File

enum class CallState { CONNECTING, CONNECTED, RECONNECTING, FAILED, NOT_CONFIGURED, TRIAL_OVER, BUSY }

/** Receives events from the video page. Methods run on a WebView thread, so we hop to main. */
class VideoBridge(private val onEvent: (String, String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    @JavascriptInterface
    fun onEvent(type: String, detail: String) { main.post { onEvent.invoke(type, detail) } }
}

private const val ASSET_URL = "https://appassets.androidplatform.net/assets/video/index.html"
private const val MAX_RECONNECTS = 3

/**
 * Live AI video teacher (Ultra). Speech recognition and the tutor run natively; the teacher's
 * reply is synthesised on the device and streamed as 16 kHz PCM to a Simli avatar, which lip-syncs
 * it. On a weak or dropped connection we reconnect with a lower resolution instead of silently
 * downgrading to audio-only, and explain clearly if the call can't be restored.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VideoTeacherPanel(vm: TeacherViewModel, persona: Persona, personaName: String, onEnd: () -> Unit, onUpgrade: () -> Unit) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appSettings by c.settings.settings.collectAsStateWithLifecycle()
    val voiceState by vm.voice.state.collectAsStateWithLifecycle()
    var call by remember { mutableStateOf(CallState.CONNECTING) }
    var lowQuality by remember { mutableStateOf(false) }
    var reconnects by remember { mutableIntStateOf(0) }
    var avatarSpeaking by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var ended by remember { mutableStateOf(false) }
    /** Free lesson only: when the call must end (elapsedRealtime ms), and the seconds left for the badge. */
    var trialDeadline by remember { mutableLongStateOf(0L) }
    var trialLeft by remember { mutableIntStateOf(0) }
    /** Short technical reason shown under the error, so problems can be reported and fixed. */
    var failDetail by remember { mutableStateOf<String?>(null) }
    /** Set when the call connected but no video frames arrived (helps tell rendering from network problems). */
    var videoNote by remember { mutableStateOf<String?>(null) }
    // Temporary on-screen diagnostics while the video teacher is being tested (remove before release).
    var wvSize by remember { mutableStateOf("?") }
    var pageDiag by remember { mutableStateOf("") }
    val eventLog = remember { mutableStateListOf<String>() }

    fun js(code: String) { webView?.evaluateJavascript(code, null) }

    fun connect() {
        scope.launch {
            runCatching { c.api.videoSession(persona.subjectKey, lowQuality) }
                .onSuccess { s ->
                    if (s.trial) trialDeadline = SystemClock.elapsedRealtime() + s.maxSeconds * 1000L
                    val ice = s.iceServersJson.replace("\\", "\\\\").replace("'", "\\'")
                    js("window.recall.start('${s.token.replace("'", "")}', '$ice')")
                }
                .onFailure { e ->
                    failDetail = (e.message ?: e.javaClass.simpleName).take(200)
                    call = when ((e as? ApiException)?.kind) {
                        ApiException.Kind.NOT_CONFIGURED -> CallState.NOT_CONFIGURED
                        ApiException.Kind.PLAN_REQUIRED -> { c.settings.markVideoTrialUsed(); CallState.TRIAL_OVER }
                        ApiException.Kind.QUOTA -> CallState.BUSY
                        else -> CallState.FAILED
                    }
                }
        }
    }

    fun onEvent(type: String, detail: String = "") {
        if (type == "diag") { pageDiag = detail.take(160); return }
        eventLog.add(type); if (eventLog.size > 6) eventLog.removeAt(0)
        if (ended) return
        if (type == "error" && detail.isNotBlank()) failDetail = "Simli: " + detail.take(200)
        if (type == "videoinfo") { videoNote = if (detail == "none") "brak obrazu z Simli (połączono, ale bez wideo)" else null; return }
        when (type) {
            "ready" -> connect()
            "connected" -> call = CallState.CONNECTED
            "speaking" -> avatarSpeaking = true
            "silent" -> avatarSpeaking = false
            "error", "disconnected" -> {
                if (call == CallState.NOT_CONFIGURED || call == CallState.TRIAL_OVER || call == CallState.BUSY) return
                if (reconnects < MAX_RECONNECTS) {
                    reconnects++
                    lowQuality = true // adaptive quality: lower resolution, keep video
                    call = CallState.RECONNECTING
                    connect()
                } else call = CallState.FAILED
            }
        }
    }

    /** Phone voice fallback: on-device TTS (WAV) → 16 kHz PCM → avatar. */
    fun speakWithDeviceVoice(text: String) {
        val out = File(context.cacheDir, "teacher_reply.wav")
        vm.voice.synthesizeToFile(text, vm.locale, appSettings.voiceSpeed, out) { ok ->
            if (!ok) { vm.voice.setIdle(); return@synthesizeToFile }
            scope.launch {
                val b64 = withContext(Dispatchers.Default) {
                    Pcm.parseWav(out.readBytes())?.let { Base64.encodeToString(Pcm.toMono16k(it), Base64.NO_WRAP) }
                }
                vm.voice.setIdle()
                if (b64 != null) b64.chunked(48_000).forEach { js("window.recall.sendAudio('$it')") }
            }
        }
    }

    /** Teacher reply → natural voice (or the phone's) → 16 kHz PCM → avatar. */
    fun speakThroughAvatar(text: String) {
        // Natural server voice first; fall back to the phone's own voice.
        scope.launch {
            val natural = runCatching { c.api.tts(text, c.settings.contentLanguage(), persona.id) }.getOrNull()
            if (natural != null) {
                val b64 = withContext(Dispatchers.Default) {
                    Base64.encodeToString(Pcm.toMono16k(Pcm.fromPcm16(natural.first, natural.second)), Base64.NO_WRAP)
                }
                vm.voice.setIdle()
                b64.chunked(48_000).forEach { js("window.recall.sendAudio('$it')") }
            } else speakWithDeviceVoice(text)
        }
    }


    fun listen() {
        js("window.recall.interrupt()") // student can interrupt the teacher
        vm.voice.listen(vm.locale, onResult = { vm.send(it, personaName) { reply -> speakThroughAvatar(reply) } }, onError = {})
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) listen() }

    // Free lesson countdown: ends the call at five minutes and offers Ultra.
    LaunchedEffect(trialDeadline) {
        if (trialDeadline == 0L) return@LaunchedEffect
        while (true) {
            trialLeft = ((trialDeadline - SystemClock.elapsedRealtime()) / 1000).toInt().coerceAtLeast(0)
            if (trialLeft == 0) break
            delay(1000)
        }
        ended = true
        vm.voice.stopListening(); vm.voice.stopSpeaking()
        js("window.recall.stop()")
        c.settings.markVideoTrialUsed()
        call = CallState.TRIAL_OVER
    }

    DisposableEffect(Unit) {
        onDispose { ended = true; webView?.evaluateJavascript("window.recall.stop()", null); webView?.destroy(); webView = null }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (call == CallState.NOT_CONFIGURED) { MessageCard(stringResource(R.string.video_not_configured), tone = Tone.WARN); return@Column }
        if (call == CallState.TRIAL_OVER) {
            MessageCard(stringResource(R.string.video_trial_over), tone = Tone.INFO, actionLabel = stringResource(R.string.video_trial_cta), onAction = onUpgrade)
            Spacer(Modifier.height(12.dp))
            SecondaryButton(stringResource(R.string.video_back_to_chat), onEnd)
            return@Column
        }
        if (call == CallState.BUSY) { MessageCard(stringResource(R.string.video_trial_busy), tone = Tone.WARN); return@Column }
        // Square video box that fits the space left (tablets in landscape keep the controls on screen).
        Box(Modifier.weight(1f, fill = false).widthIn(max = 520.dp).aspectRatio(1f, matchHeightConstraintsFirst = true).background(RecallColors.Background)) {
            AndroidView(
                modifier = Modifier.fillMaxSize().onSizeChanged { wvSize = "${it.width}x${it.height}" },
                factory = { ctx ->
                    val loader = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx)).build()
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.domStorageEnabled = false
                        // Solid background, no clipping around the WebView: the page paints the avatar on a canvas
                        // and draws its own rounded corners (video layers vanish inside clipped/transparent views).
                        setBackgroundColor(android.graphics.Color.rgb(0xFF, 0xFD, 0xF7))
                        addJavascriptInterface(VideoBridge { t, d -> onEvent(t, d) }, "Android")
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = loader.shouldInterceptRequest(request.url)
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true // no navigation away
                        }
                        loadUrl(ASSET_URL)
                        webView = this
                    }
                },
            )
            Box(Modifier.align(Alignment.TopStart).padding(12.dp)) { Badge(personaName + " · " + stringResource(R.string.teacher_ai_badge), RecallColors.Card, RecallColors.GreenText) }
            if (trialDeadline != 0L && call == CallState.CONNECTED) Box(Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                Badge(stringResource(R.string.video_trial_left, "%d:%02d".format(trialLeft / 60, trialLeft % 60)))
            }
            if (lowQuality && call == CallState.CONNECTED) Box(Modifier.align(Alignment.BottomCenter).padding(12.dp)) { Badge(stringResource(R.string.video_low_quality)) }
            if (call != CallState.CONNECTED && call != CallState.FAILED) {
                Box(Modifier.fillMaxSize().background(Color(0x99FFFDF7)), contentAlignment = Alignment.Center) {
                    Text(stringResource(if (call == CallState.RECONNECTING) R.string.video_reconnecting else R.string.video_connecting), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Text(
            "diag · wv $wvSize · $call · ${eventLog.joinToString(",")} · $pageDiag",
            style = MaterialTheme.typography.labelSmall, color = RecallColors.TextSecondary, maxLines = 3,
        )
        videoNote?.takeIf { call == CallState.CONNECTED }?.let {
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.video_failed_detail, it), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
        }
        Spacer(Modifier.height(12.dp))
        if (call == CallState.FAILED) {
            MessageCard(stringResource(R.string.video_failed), tone = Tone.ERROR, actionLabel = stringResource(R.string.action_retry)) {
                reconnects = 0; failDetail = null; call = CallState.CONNECTING; connect()
            }
            failDetail?.let {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.video_failed_detail, it), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            VoiceOrb(if (avatarSpeaking) VoiceState.SPEAKING else voiceState) {
                if (call != CallState.CONNECTED) return@VoiceOrb
                if (voiceState == VoiceState.LISTENING) vm.voice.stopListening()
                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
                else permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(stringResource(R.string.video_end), { ended = true; js("window.recall.stop()"); onEnd() }, color = RecallColors.Coral)
    }
}
