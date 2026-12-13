package com.rtvance.commission.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.rtvance.commission.data.repo.AdminRepository
import com.rtvance.commission.data.repo.ApiResult
import java.io.File

/**
 * Plays server audio. The audio URLs sit behind the same session cookie as the API, so the bytes are fetched
 * through the app's HTTP client into the cache and played from there (new Audio(url) in the PWA).
 * Starting one clip stops the previous one.
 */
class AudioPlayer(private val context: Context, private val repo: AdminRepository) {
    private var player: MediaPlayer? = null

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }

    /** Returns true if playback started; [onDone] fires when the clip ends or fails. */
    suspend fun play(url: String, usage: Int = AudioAttributes.USAGE_MEDIA, onDone: () -> Unit): Boolean {
        stop()
        val bytes = (repo.fetchBytes(url) as? ApiResult.Ok)?.value ?: return false
        val file = File(context.cacheDir, "audio").apply { mkdirs() }.let { File(it, "clip-${url.hashCode()}") }
        file.writeBytes(bytes)
        return runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).setUsage(usage).build())
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener { stop(); onDone() }
            mp.setOnErrorListener { _, _, _ -> stop(); onDone(); true }
            mp.prepare()
            mp.start()
            player = mp
            true
        }.getOrDefault(false)
    }
}
