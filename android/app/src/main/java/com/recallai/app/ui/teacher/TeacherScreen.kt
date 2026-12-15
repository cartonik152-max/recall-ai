package com.recallai.app.ui.teacher

import com.recallai.app.BuildConfig
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.recallai.app.AppContainer
import com.recallai.app.R
import com.recallai.app.ui.AiConsentGate
import com.recallai.app.ui.LocalContainer
import com.recallai.app.ui.Persona
import com.recallai.app.ui.PERSONAS
import com.recallai.app.ui.Routes
import com.recallai.app.ui.StudyOps
import com.recallai.app.ui.appViewModel
import com.recallai.app.ui.components.Badge
import com.recallai.app.ui.components.DisclosureBanner
import com.recallai.app.ui.components.MessageCard
import com.recallai.app.ui.components.RecallBackground
import com.recallai.app.ui.components.RecallTextField
import com.recallai.app.ui.components.RoundIconButton
import com.recallai.app.ui.components.ScreenHeader
import com.recallai.app.ui.components.SelectChip
import com.recallai.app.ui.components.Tone
import com.recallai.app.ui.errorText
import com.recallai.app.ui.persona
import com.recallai.app.ui.theme.LocalRecallPrefs
import com.recallai.app.ui.theme.RecallColors
import com.recallai.app.ui.theme.RecallIcons
import com.recallai.app.voice.VoiceEngine
import com.recallai.app.voice.VoiceState
import com.recallai.core.adaptive.WeaknessAnalyzer
import com.recallai.core.billing.Entitlements
import com.recallai.core.billing.Feature
import com.recallai.core.model.ActivityKind
import com.recallai.core.model.ChatMessage
import com.recallai.core.model.ChatRole
import com.recallai.core.model.StudyEvent
import com.recallai.core.model.TeacherConversation
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

enum class TeacherMode { TEXT, VOICE, VIDEO }

class TeacherViewModel(val c: AppContainer, val concept: String, subject: String) : ViewModel() {
    val conversationId = UUID.randomUUID().toString()
    val messages = mutableStateListOf<ChatMessage>()
    var input by mutableStateOf("")
    var mode by mutableStateOf(TeacherMode.TEXT)
    var thinking by mutableStateOf(false); private set
    var error by mutableStateOf<Throwable?>(null); private set
    var subject by mutableStateOf(subject)
    val voice = VoiceEngine(c.app)
    private val openedAt = System.currentTimeMillis()

    val locale: Locale get() = Locale.forLanguageTag(if (c.settings.contentLanguage() == "pl") "pl-PL" else "en-US")

    fun welcome(text: String) { if (messages.isEmpty()) messages += ChatMessage(ChatRole.TEACHER, text, System.currentTimeMillis()) }

    /** Sends the student's message; the reply is spoken in voice mode, or passed to [onReply] (video). */
    /** Natural server voice first; the phone's own voice if that isn't available. */
    fun speakNatural(text: String) {
        val s = c.settings.settings.value
        voice.setThinking()
        viewModelScope.launch {
            runCatching { c.api.tts(text, c.settings.contentLanguage(), s.persona) }
                .onSuccess { (pcm, rate) -> voice.playPcm(pcm, rate) {} }
                .onFailure { voice.speak(text, locale, s.voiceSpeed) {} }
        }
    }

    fun send(text: String, personaName: String, onReply: ((String) -> Unit)? = null) {
        val t = text.trim()
        if (t.isEmpty() || thinking) return
        messages += ChatMessage(ChatRole.USER, t, System.currentTimeMillis())
        input = ""
        thinking = true; error = null
        if (mode != TeacherMode.TEXT) voice.setThinking()
        viewModelScope.launch {
            val s = c.settings.settings.value
            runCatching {
                c.api.teacher(
                    messages = messages.map { (if (it.role == ChatRole.USER) "user" else "teacher") to it.text },
                    subject = subject, teacherName = personaName, level = s.defaultLevel, lang = c.settings.contentLanguage(),
                    ageBand = s.ageBand, mode = mode.name.lowercase(), profile = StudyOps.learnerProfile(c, subject),
                )
            }.onSuccess { reply ->
                messages += ChatMessage(ChatRole.TEACHER, reply.text, System.currentTimeMillis())
                thinking = false
                when {
                    onReply != null -> onReply(reply.text)
                    mode == TeacherMode.VOICE -> speakNatural(reply.text)
                }
                persist()
            }.onFailure {
                error = it; thinking = false
                voice.setIdle()
            }
        }
    }

    private suspend fun persist() {
        c.repo.saveChat(TeacherConversation(conversationId, subject, messages.toList(), System.currentTimeMillis()))
        // Tutoring time counts toward "time studied" (capped like everything else).
        c.repo.saveEvent(
            StudyEvent(conversationId, ActivityKind.TEACHER, StudyOps.subjectOf(subject, concept), concept, openedAt,
                ((System.currentTimeMillis() - openedAt) / 1000).coerceAtMost(60 * 60)),
        )
    }

    override fun onCleared() {
        voice.release()
    }
}

@Composable
fun TeacherScreen(nav: NavController, concept: String, subject: String) {
    val c = LocalContainer.current
    val vm = appViewModel(key = "teacher-$concept-$subject") { TeacherViewModel(it, concept, subject) }
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val plan by c.plan.collectAsStateWithLifecycle()
    val persona = persona(settings.persona)
    val personaName = stringResource(persona.nameRes)
    var choosingPersona by remember { mutableStateOf(false) }

    val weak = remember { WeaknessAnalyzer.weaknesses(WeaknessAnalyzer.allResults(c.repo.data.value.events), limit = 3).map { it.concept } }
    val welcome = if (concept.isNotBlank()) stringResource(R.string.teacher_welcome_weak, personaName, concept) else stringResource(R.string.teacher_welcome, personaName)
    LaunchedEffect(Unit) { vm.welcome(welcome) }

    RecallBackground(accent = RecallColors.SoftGreen) {
        Column(Modifier.fillMaxSize().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 840.dp)) {
            ScreenHeader(stringResource(R.string.teacher_title), onBack = { nav.popBackStack() }, trailing = {
                SelectChip(personaName, false, { choosingPersona = true }, icon = RecallIcons.Teacher)
            })
            AiConsentGate(nav) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModeChip(R.string.teacher_mode_text, TeacherMode.TEXT, vm, unlocked = true, lockLabel = "") {}
                        ModeChip(R.string.teacher_mode_voice, TeacherMode.VOICE, vm, Entitlements.has(plan, Feature.VOICE_TEACHER), stringResource(R.string.plan_pro)) { nav.navigate(Routes.PAYWALL) }
                        val hasVideo = Entitlements.has(plan, Feature.VIDEO_TEACHER)
                        val trialOpen = BuildConfig.VIDEO_TRIAL && !hasVideo && !settings.videoTrialUsed
                        ModeChip(
                            R.string.teacher_mode_video, TeacherMode.VIDEO, vm, hasVideo || trialOpen, stringResource(R.string.plan_ultra),
                            freeBadge = if (trialOpen) stringResource(R.string.video_trial_badge) else null,
                        ) { nav.navigate(Routes.PAYWALL) }
                    }
                    Spacer(Modifier.height(8.dp))
                    DisclosureBanner(stringResource(if (vm.mode == TeacherMode.VIDEO) R.string.video_disclosure else R.string.teacher_disclosure))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (weak.isEmpty()) "" else stringResource(R.string.teacher_knows, weak.joinToString(", ")),
                        style = MaterialTheme.typography.bodySmall, color = RecallColors.GreenText,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
                Box(Modifier.weight(1f)) {
                    when (vm.mode) {
                        TeacherMode.TEXT -> ChatList(vm)
                        TeacherMode.VOICE -> VoicePanel(vm, personaName)
                        TeacherMode.VIDEO -> VideoTeacherPanel(vm, persona, personaName, onEnd = { vm.mode = TeacherMode.TEXT }, onUpgrade = { nav.navigate(Routes.PAYWALL) })
                    }
                }
                vm.error?.let { Box(Modifier.padding(horizontal = 16.dp)) { MessageCard(errorText(it), tone = Tone.ERROR) } }
                if (vm.mode == TeacherMode.TEXT) InputBar(vm, personaName)
            }
        }
    }

    if (choosingPersona) AlertDialog(
        onDismissRequest = { choosingPersona = false },
        containerColor = RecallColors.Card,
        title = { Text(stringResource(R.string.teacher_choose)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PERSONAS.forEach { p -> PersonaRow(p, p.id == persona.id) { c.settings.setPersona(p.id); choosingPersona = false } }
            }
        },
        confirmButton = { TextButton({ choosingPersona = false }) { Text(stringResource(R.string.action_close), color = RecallColors.GreenText) } },
    )
}

@Composable
private fun ModeChip(label: Int, mode: TeacherMode, vm: TeacherViewModel, unlocked: Boolean, lockLabel: String, freeBadge: String? = null, onLocked: () -> Unit) {
    SelectChip(
        stringResource(label), vm.mode == mode,
        { if (unlocked) { vm.voice.stopSpeaking(); vm.mode = mode } else onLocked() },
        icon = if (!unlocked) RecallIcons.Lock else when (mode) { TeacherMode.TEXT -> RecallIcons.Teacher; TeacherMode.VOICE -> RecallIcons.Mic; TeacherMode.VIDEO -> RecallIcons.Video },
        badge = if (unlocked) freeBadge else lockLabel,
    )
}

@Composable
private fun PersonaRow(p: Persona, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (selected) RecallColors.SoftGreen else RecallColors.Card)
            .border(2.dp, if (selected) RecallColors.Green else RecallColors.BorderDark, RoundedCornerShape(16.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(RecallColors.SoftYellow), contentAlignment = Alignment.Center) {
            Text(stringResource(p.nameRes).substringAfterLast(' ').take(1), style = MaterialTheme.typography.titleMedium, color = RecallColors.YellowText)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(p.nameRes), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(p.subjectRes), style = MaterialTheme.typography.bodySmall, color = RecallColors.TextSecondary)
        }
        Badge(stringResource(R.string.teacher_ai_badge), RecallColors.SoftGreen, RecallColors.GreenText)
    }
}

@Composable
private fun ChatList(vm: TeacherViewModel) {
    val state = rememberLazyListState()
    LaunchedEffect(vm.messages.size, vm.thinking) { if (vm.messages.isNotEmpty()) state.animateScrollToItem(vm.messages.size - 1 + if (vm.thinking) 1 else 0) }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        itemsIndexed(vm.messages) { _, m -> Bubble(m) }
        if (vm.thinking) item { Bubble(ChatMessage(ChatRole.TEACHER, stringResource(R.string.teacher_thinking), 0)) }
    }
}

@Composable
private fun Bubble(m: ChatMessage) {
    val mine = m.role == ChatRole.USER
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 560.dp).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (mine) 20.dp else 6.dp, bottomEnd = if (mine) 6.dp else 20.dp))
                .background(if (mine) RecallColors.SoftYellow else RecallColors.Card)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (!mine) { Badge(stringResource(R.string.teacher_ai_badge), RecallColors.SoftGreen, RecallColors.GreenText); Spacer(Modifier.height(4.dp)) }
            Text(m.text, style = MaterialTheme.typography.bodyLarge, color = RecallColors.Text)
        }
    }
}

@Composable
private fun InputBar(vm: TeacherViewModel, personaName: String) {
    Row(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { RecallTextField(vm.input, { vm.input = it }, stringResource(R.string.teacher_hint), singleLine = false, maxLength = 4000) }
        Spacer(Modifier.width(8.dp))
        RoundIconButton(RecallIcons.Send, stringResource(R.string.teacher_send), { vm.send(vm.input, personaName) }, tint = androidx.compose.ui.graphics.Color.White, background = RecallColors.DeepGreen)
    }
}

/** Voice tutoring: tap to talk; tapping while the teacher speaks interrupts it. */
@Composable
private fun VoicePanel(vm: TeacherViewModel, personaName: String) {
    val c = LocalContainer.current
    val context = LocalContext.current
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val state by vm.voice.state.collectAsStateWithLifecycle()
    val partial by vm.voice.partial.collectAsStateWithLifecycle()
    var notHeard by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }

    fun listen() {
        notHeard = false
        vm.voice.listen(vm.locale, onResult = { vm.send(it, personaName) }, onError = { notHeard = true })
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) listen() else permissionDenied = true }

    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (!vm.voice.recognitionAvailable) { MessageCard(stringResource(R.string.voice_unavailable), tone = Tone.WARN); return@Column }
        val lastTeacher = vm.messages.lastOrNull { it.role == ChatRole.TEACHER }?.text.orEmpty()
        Text(
            if (state == VoiceState.LISTENING && partial.isNotBlank()) partial else lastTeacher,
            style = MaterialTheme.typography.bodyLarge, color = RecallColors.Text, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 560.dp).semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 8,
        )
        Spacer(Modifier.height(28.dp))
        VoiceOrb(state) {
            when {
                state == VoiceState.SPEAKING -> { vm.voice.stopSpeaking(); listen() } // interrupt
                state == VoiceState.LISTENING -> vm.voice.stopListening()
                state == VoiceState.THINKING -> Unit
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listen()
                else -> permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(when (state) { VoiceState.LISTENING -> R.string.voice_listening; VoiceState.SPEAKING -> R.string.voice_speaking; VoiceState.THINKING -> R.string.teacher_thinking; else -> R.string.voice_tap_to_talk }),
            style = MaterialTheme.typography.titleSmall, color = RecallColors.TextSecondary,
        )
        if (notHeard) { Spacer(Modifier.height(10.dp)); Text(stringResource(R.string.voice_not_heard), style = MaterialTheme.typography.bodySmall, color = RecallColors.CoralText) }
        if (permissionDenied) { Spacer(Modifier.height(10.dp)); MessageCard(stringResource(R.string.voice_permission), tone = Tone.WARN) }
        Spacer(Modifier.height(24.dp))
        SpeedChooser(settings.voiceSpeed) { c.settings.setVoiceSpeed(it) }
    }
}

@Composable
fun SpeedChooser(current: Float, onSelect: (Float) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.voice_speed), style = MaterialTheme.typography.labelMedium, color = RecallColors.TextSecondary)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.8f to R.string.voice_speed_slow, 1.0f to R.string.voice_speed_normal, 1.2f to R.string.voice_speed_fast).forEach { (v, l) ->
                SelectChip(stringResource(l), kotlin.math.abs(current - v) < 0.05f, { onSelect(v) })
            }
        }
    }
}

@Composable
fun VoiceOrb(state: VoiceState, onClick: () -> Unit) {
    val reduced = LocalRecallPrefs.current.reducedMotion
    val t = rememberInfiniteTransition(label = "orb")
    val pulse by t.animateFloat(1f, 1.12f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "p")
    val active = state == VoiceState.LISTENING || state == VoiceState.SPEAKING
    val desc = stringResource(if (state == VoiceState.SPEAKING) R.string.voice_speaking else R.string.voice_tap_to_talk)
    Box(
        Modifier.size(132.dp).scale(if (active && !reduced) pulse else 1f).clip(CircleShape)
            .background(when (state) { VoiceState.LISTENING -> RecallColors.DeepGreen; VoiceState.SPEAKING -> RecallColors.Yellow; else -> RecallColors.SoftGreen })
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (state == VoiceState.SPEAKING) RecallIcons.Speaker else RecallIcons.Mic, null, Modifier.size(52.dp),
            tint = if (state == VoiceState.LISTENING) androidx.compose.ui.graphics.Color.White else RecallColors.GreenText,
        )
    }
}
