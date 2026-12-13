package com.rtvance.commission.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.rtvance.commission.data.repo.TtsRepository
import com.rtvance.commission.domain.SpeakItem
import com.rtvance.commission.domain.ttsText
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

enum class SpeakState { IDLE, LOADING, PLAYING }

/** Which button is speaking ([key]) and what it is doing; every other button shows idle. */
data class Speaking(val key: String? = null, val state: SpeakState = SpeakState.IDLE, val index: Int = -1) {
    fun of(k: String) = if (key == k) state else SpeakState.IDLE
}

/**
 * utils/api.js speakPlaylist. Reads a list of clips one after another, using Grandpa's server voice or the phone's own
 * voice (a setting), and falls back to the phone's voice for any clip the server can't supply. Only one thing speaks at a time.
 */
class Speaker(
    private val context: Context,
    private val tts: TtsRepository,
    private val grandpaVoice: () -> Boolean,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var player: MediaPlayer? = null
    private var system: TextToSpeech? = null
    private var systemReady: CompletableDeferred<Boolean>? = null

    private val _now = MutableStateFlow(Speaking())
    val now: StateFlow<Speaking> = _now.asStateFlow()

    /** Tap behaviour of every 🔊 button: playing → stop, loading → ignore, idle → start. */
    fun toggle(key: String, items: List<SpeakItem>) {
        when (_now.value.of(key)) {
            SpeakState.PLAYING -> stop()
            SpeakState.LOADING -> Unit
            SpeakState.IDLE -> speak(key, items)
        }
    }

    fun speak(key: String, items: List<SpeakItem>) {
        stop()
        if (items.isEmpty()) return
        _now.value = Speaking(key, SpeakState.LOADING)
        job = scope.launch {
            try {
                val useGrandpa = grandpaVoice()
                var queue = items
                for (i in queue.indices) {
                    val item = queue[i]
                    if (_now.value.key == key) _now.value = _now.value.copy(index = i)
                    if (useGrandpa) {
                        // Resolve the next clip while this one plays, as the PWA does.
                        val next = queue.getOrNull(i + 1)?.let { n -> async { tts.resolveUrl(n.text, n.url, this, n.speaker) } }
                        val url = tts.resolveUrl(item.text, item.url, this, item.speaker)
                        val bytes = url?.let { tts.bytes(it) }
                        if (bytes == null || !playBytes(bytes)) speakSystem(item.text)
                        next?.await()?.let { u -> queue = queue.toMutableList().also { it[i + 1] = it[i + 1].copy(url = u) } }
                    } else speakSystem(item.text)
                }
            } finally {
                if (_now.value.key == key) _now.value = Speaking()
            }
        }
    }

    fun stop() {
        job?.cancel(); job = null
        releasePlayer()
        system?.stop()
        _now.value = Speaking()
    }

    private fun releasePlayer() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }

    /** Plays one MP3 to the end; false if it could not be played at all (then the caller uses the phone voice). */
    private suspend fun playBytes(bytes: ByteArray): Boolean = withContext(Dispatchers.Main.immediate) {
        val file = withContext(Dispatchers.IO) {
            File(File(context.cacheDir, "audio").apply { mkdirs() }, "speak-${System.nanoTime()}.mp3").apply { writeBytes(bytes) }
        }
        try {
            suspendCancellableCoroutine { cont: CancellableContinuation<Boolean> ->
                val mp = MediaPlayer()
                player = mp
                mp.setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).setUsage(AudioAttributes.USAGE_MEDIA).build())
                mp.setOnCompletionListener { if (cont.isActive) cont.resume(true) {} }
                mp.setOnErrorListener { _, _, _ -> if (cont.isActive) cont.resume(false) {}; true }
                try {
                    mp.setDataSource(file.absolutePath); mp.prepare(); mp.start()
                    _now.value = _now.value.copy(state = SpeakState.PLAYING)
                } catch (e: Exception) { if (cont.isActive) cont.resume(false) {} }
                cont.invokeOnCancellation { runCatching { mp.stop() }; runCatching { mp.release() } }
            }
        } finally { releasePlayer(); file.delete() }
    }

    private suspend fun ensureSystem(): TextToSpeech? {
        system?.let { if (systemReady?.await() == true) return it }
        val ready = CompletableDeferred<Boolean>().also { systemReady = it }
        system = TextToSpeech(context) { status -> ready.complete(status == TextToSpeech.SUCCESS) }
        if (!ready.await()) { system = null; return null }
        system?.language = Locale.getDefault()
        system?.setSpeechRate(0.9f)
        return system
    }

    /** The phone's own voice; currency is spoken as "Daddy Dollars". Returns when the clip finishes. */
    private suspend fun speakSystem(text: String) {
        val engine = ensureSystem() ?: return
        suspendCancellableCoroutine { cont: CancellableContinuation<Unit> ->
            val id = "utt-${System.nanoTime()}"
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { _now.value = _now.value.copy(state = SpeakState.PLAYING) }
                override fun onDone(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) {} }
                @Deprecated("Deprecated in Java") override fun onError(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) {} }
            })
            if (engine.speak(ttsText(text), TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS && cont.isActive) cont.resume(Unit) {}
            cont.invokeOnCancellation { engine.stop() }
        }
    }
}
