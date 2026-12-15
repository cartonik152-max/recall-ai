package com.recallai.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import java.util.UUID

enum class VoiceState { IDLE, LISTENING, THINKING, SPEAKING }

/**
 * Voice tutoring on the device: Android speech recognition in, Android text-to-speech out.
 * Using the platform engines costs nothing per minute and works on most phones; audio is handled
 * by the device's speech services, not by Recall's server. Must be used from the main thread.
 */
class VoiceEngine(private val context: Context) {

    private val _state = MutableStateFlow(VoiceState.IDLE)
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _partial = MutableStateFlow("")
    val partial: StateFlow<String> = _partial.asStateFlow()

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val pendingSpeech = mutableListOf<(Boolean) -> Unit>()

    val recognitionAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun setThinking() { _state.value = VoiceState.THINKING }
    fun setIdle() { _state.value = VoiceState.IDLE }

    /** Starts listening; stops any speech first so the student can interrupt the teacher. */
    fun listen(locale: Locale, onResult: (String) -> Unit, onError: (Int) -> Unit) {
        stopSpeaking()
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { _state.value = VoiceState.LISTENING }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) { _state.value = VoiceState.IDLE; _partial.value = ""; onError(error) }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                _partial.value = ""
                if (text.isBlank()) { _state.value = VoiceState.IDLE; onError(SpeechRecognizer.ERROR_NO_MATCH) } else onResult(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                _partial.value = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        _state.value = VoiceState.LISTENING
        r.startListening(intent)
    }

    fun stopListening() {
        recognizer?.stopListening()
    }

    /** Runs [block] once TTS is ready, or [onUnavailable] if the device has no working TTS engine. */
    private fun withTts(onUnavailable: () -> Unit = {}, block: (TextToSpeech) -> Unit) {
        val t = tts
        if (t != null && ttsReady) { block(t); return }
        pendingSpeech += { ready -> val e = tts; if (ready && e != null) block(e) else onUnavailable() }
        if (t == null) {
            // Prefer "Speech Services by Google": free, offline-capable and far more natural than many
            // manufacturer engines. Falls back to the phone's default engine when it isn't installed.
            val google = "com.google.android.tts"
            val hasGoogle = runCatching { context.packageManager.getPackageInfo(google, 0) }.isSuccess
            val onInit = TextToSpeech.OnInitListener { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (!ttsReady) _state.value = VoiceState.IDLE
                val run = pendingSpeech.toList()
                pendingSpeech.clear()
                run.forEach { it(ttsReady) }
            }
            tts = if (hasGoogle) TextToSpeech(context, onInit, google) else TextToSpeech(context, onInit)
        }
    }

    /**
     * Picks the most natural installed voice for [locale]: highest quality first, then voices that
     * work offline. Phones often default to a low-quality voice even when a better free one exists.
     */
    private fun applyBestVoice(t: TextToSpeech, locale: Locale) {
        t.language = locale
        val best = runCatching {
            t.voices.orEmpty()
                .filter { it.locale.language == locale.language && "notInstalled" !in it.features.orEmpty() }
                .sortedWith(compareByDescending<android.speech.tts.Voice> { it.quality }
                    .thenBy { it.latency }
                    .thenBy { it.isNetworkConnectionRequired })
                .firstOrNull()
        }.getOrNull()
        if (best != null) runCatching { t.voice = best }
    }

    /** Speaks [text] at a comfortable, configurable rate. */
    fun speak(text: String, locale: Locale, rate: Float, onDone: () -> Unit) {
        withTts(onUnavailable = { _state.value = VoiceState.IDLE; onDone() }) { t ->
            applyBestVoice(t, locale)
            t.setSpeechRate(rate)
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { _state.value = VoiceState.SPEAKING }
                override fun onDone(utteranceId: String?) { _state.value = VoiceState.IDLE; onDone() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { _state.value = VoiceState.IDLE; onDone() }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { _state.value = VoiceState.IDLE }
            })
            _state.value = VoiceState.SPEAKING
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        }
    }

    /** Renders speech to a WAV file instead of the speaker (used to drive the video avatar's lips). */
    fun synthesizeToFile(text: String, locale: Locale, rate: Float, out: File, onDone: (Boolean) -> Unit) {
        withTts(onUnavailable = { onDone(false) }) { t ->
            applyBestVoice(t, locale)
            t.setSpeechRate(rate)
            val id = UUID.randomUUID().toString()
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { onDone(true) }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { onDone(false) }
            })
            if (t.synthesizeToFile(text, Bundle(), out, id) != TextToSpeech.SUCCESS) onDone(false)
        }
    }

    private var track: android.media.AudioTrack? = null

    /** Plays 16-bit mono PCM (the natural server voice) and reports SPEAKING while it plays. */
    fun playPcm(pcm: ByteArray, sampleRate: Int, onDone: () -> Unit) {
        stopSpeaking()
        val t = runCatching {
            android.media.AudioTrack.Builder()
                .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(android.media.AudioFormat.Builder().setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sampleRate).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size.coerceAtLeast(2))
                .build()
        }.getOrNull() ?: run { onDone(); return }
        track = t
        t.write(pcm, 0, pcm.size)
        val frames = pcm.size / 2
        t.notificationMarkerPosition = (frames - 1).coerceAtLeast(1)
        t.setPlaybackPositionUpdateListener(object : android.media.AudioTrack.OnPlaybackPositionUpdateListener {
            override fun onMarkerReached(track: android.media.AudioTrack?) {
                _state.value = VoiceState.IDLE
                releaseTrack()
                onDone()
            }
            override fun onPeriodicNotification(track: android.media.AudioTrack?) {}
        })
        _state.value = VoiceState.SPEAKING
        t.play()
    }

    private fun releaseTrack() {
        track?.let { runCatching { it.stop() }; it.release() }
        track = null
    }

    fun stopSpeaking() {
        releaseTrack()
        if (tts?.isSpeaking == true) tts?.stop()
        if (_state.value == VoiceState.SPEAKING) _state.value = VoiceState.IDLE
    }

    fun release() {
        recognizer?.destroy(); recognizer = null
        tts?.stop(); tts?.shutdown(); tts = null; ttsReady = false
        _state.value = VoiceState.IDLE
    }
}
