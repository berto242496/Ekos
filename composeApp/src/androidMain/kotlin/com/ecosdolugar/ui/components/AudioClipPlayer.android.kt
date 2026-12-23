package com.ecosdolugar.ui.components

import android.content.Context
import android.media.MediaPlayer
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.util.UUID

private const val TAG = "EkosAudio"

@Composable
actual fun rememberAudioClipPlayer(): AudioClipPlayer {
    val context = LocalContext.current.applicationContext
    val player = remember { AndroidAudioClipPlayer(context) }
    DisposableEffect(player) {
        onDispose { player.stop() }
    }
    return player
}

private class AndroidAudioClipPlayer(private val context: Context) : AudioClipPlayer {
    private val playing = mutableStateOf(false)
    private var mediaPlayer: MediaPlayer? = null
    private var tempFile: File? = null

    override val isPlaying: Boolean get() = playing.value

    override fun play(dataUrl: String) {
        stop()

        if (dataUrl.startsWith("http://") || dataUrl.startsWith("https://")) {
            playRemote(dataUrl)
            return
        }
        val base64 = dataUrl.substringAfter("base64,", "")
        if (base64.isEmpty()) {
            Log.e(TAG, "play() data URL sin base64 (prefijo=${dataUrl.take(30)})")
            return
        }
        val file = File(context.cacheDir, "playback-${UUID.randomUUID()}.m4a")
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        file.writeBytes(bytes)

        tempFile = file
        val player = MediaPlayer()
        try {
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener { stop() }
            player.setOnErrorListener { _, what, extra ->
                Log.e(TAG, "MediaPlayer local error what=$what extra=$extra")
                stop()
                true
            }
            player.prepare()
            player.start()

            mediaPlayer = player
            playing.value = true
        } catch (error: Exception) {
            Log.e(TAG, "play() local fallo", error)
            player.release()
            stop()
        }
    }

    private fun playRemote(url: String) {
        val player = MediaPlayer()
        try {
            player.setDataSource(url)
            player.setOnPreparedListener {

                it.start()
                playing.value = true
            }
            player.setOnCompletionListener { stop() }
            player.setOnErrorListener { _, what, extra ->
                // No se registra la URL: las firmadas llevan un token de acceso.
                Log.e(TAG, "MediaPlayer remoto error what=$what extra=$extra")
                stop()
                true
            }
            mediaPlayer = player
            player.prepareAsync()
        } catch (error: Exception) {
            Log.e(TAG, "playRemote() fallo", error)
            player.release()
            stop()
        }
    }

    override fun stop() {
        mediaPlayer?.let { player ->
            runCatching { if (player.isPlaying) player.stop() }
            player.release()
        }
        mediaPlayer = null
        tempFile?.delete()
        tempFile = null
        playing.value = false
    }
}
