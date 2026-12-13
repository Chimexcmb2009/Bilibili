package com.example.service.voice

import android.media.MediaPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class AudioPlaybackState(
    val activeTrackId: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val playing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

class ChimexAudioPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun playOrToggleFile(
        file: File,
        trackId: String,
        title: String,
        subtitle: String
    ) {
        val current = _state.value
        if (current.activeTrackId == trackId && mediaPlayer != null) {
            togglePlayPause()
            return
        }

        if (!file.exists() || file.length() <= 0L) {
            _state.update {
                it.copy(
                    activeTrackId = trackId,
                    title = title,
                    subtitle = subtitle,
                    playing = false,
                    errorMessage = "Audio file is not available locally."
                )
            }
            return
        }

        stopInternal()

        try {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.update { state ->
                        state.copy(
                            playing = false,
                            positionMs = state.durationMs
                        )
                    }
                }
                setOnErrorListener { _, what, extra ->
                    progressJob?.cancel()
                    _state.update { state ->
                        state.copy(
                            playing = false,
                            errorMessage = "Playback error ($what/$extra)"
                        )
                    }
                    true
                }
                start()
            }
            mediaPlayer = player
            _state.value = AudioPlaybackState(
                activeTrackId = trackId,
                title = title,
                subtitle = subtitle,
                playing = true,
                positionMs = 0L,
                durationMs = player.duration.toLong().coerceAtLeast(0L),
                errorMessage = null
            )
            startProgressTicker()
        } catch (e: Exception) {
            stopInternal()
            _state.value = AudioPlaybackState(
                activeTrackId = trackId,
                title = title,
                subtitle = subtitle,
                playing = false,
                errorMessage = e.localizedMessage ?: "Unable to play audio file."
            )
        }
    }

    fun playOrToggleUrl(
        url: String,
        trackId: String,
        title: String,
        subtitle: String
    ) {
        val current = _state.value
        if (current.activeTrackId == trackId && mediaPlayer != null) {
            togglePlayPause()
            return
        }
        if (url.isBlank()) {
            _state.update {
                it.copy(
                    activeTrackId = trackId,
                    title = title,
                    subtitle = subtitle,
                    playing = false,
                    errorMessage = "Audio URL is unavailable."
                )
            }
            return
        }
        stopInternal()
        try {
            val player = MediaPlayer().apply {
                setDataSource(url)
                setOnPreparedListener { mp ->
                    mp.start()
                    _state.value = AudioPlaybackState(
                        activeTrackId = trackId,
                        title = title,
                        subtitle = subtitle,
                        playing = true,
                        positionMs = 0L,
                        durationMs = mp.duration.toLong().coerceAtLeast(0L),
                        errorMessage = null
                    )
                    startProgressTicker()
                }
                setOnCompletionListener {
                    progressJob?.cancel()
                    _state.update { state ->
                        state.copy(playing = false, positionMs = state.durationMs)
                    }
                }
                setOnErrorListener { _, what, extra ->
                    progressJob?.cancel()
                    _state.update { state ->
                        state.copy(playing = false, errorMessage = "Audio stream error ($what/$extra)")
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
            _state.value = AudioPlaybackState(
                activeTrackId = trackId,
                title = title,
                subtitle = "Buffering audio...",
                playing = false
            )
        } catch (e: Exception) {
            stopInternal()
            _state.value = AudioPlaybackState(
                activeTrackId = trackId,
                title = title,
                subtitle = subtitle,
                playing = false,
                errorMessage = e.localizedMessage ?: "Unable to stream audio."
            )
        }
    }

    fun togglePlayPause() {
        val player = mediaPlayer ?: return
        try {
            if (player.isPlaying) {
                player.pause()
                progressJob?.cancel()
                _state.update {
                    it.copy(
                        playing = false,
                        positionMs = player.currentPosition.toLong().coerceAtLeast(0L)
                    )
                }
            } else {
                if (player.currentPosition >= player.duration && player.duration > 0) {
                    player.seekTo(0)
                }
                player.start()
                _state.update { it.copy(playing = true, errorMessage = null) }
                startProgressTicker()
            }
        } catch (e: Exception) {
            _state.update { it.copy(playing = false, errorMessage = e.localizedMessage) }
        }
    }

    fun seekToFraction(fraction: Float) {
        val player = mediaPlayer ?: return
        val total = player.duration.coerceAtLeast(0)
        if (total <= 0) return
        val targetMs = (total * fraction.coerceIn(0f, 1f)).toInt()
        runCatching {
            player.seekTo(targetMs)
            _state.update { it.copy(positionMs = targetMs.toLong()) }
        }
    }

    fun stop() {
        stopInternal()
        _state.value = AudioPlaybackState()
    }

    fun release() {
        stopInternal()
        scope.cancel()
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer
                if (player != null && player.isPlaying) {
                    _state.update { state ->
                        state.copy(
                            positionMs = player.currentPosition.toLong().coerceAtLeast(0L),
                            durationMs = player.duration.toLong().coerceAtLeast(state.durationMs)
                        )
                    }
                }
                delay(65L)
            }
        }
    }

    private fun stopInternal() {
        progressJob?.cancel()
        progressJob = null
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
            }
            runCatching { player.reset() }
            runCatching { player.release() }
        }
        mediaPlayer = null
    }
}
