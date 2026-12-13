package com.example.service.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.example.domain.model.CapturedVoiceSample
import com.example.domain.model.VoiceSampleSourceType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class RecordingLiveMeter(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val levelDbfs: Double = -60.0,
    val normalizedLevel: Float = 0f,
    val recentLevels: List<Float> = List(28) { 0.14f }
)

class VoiceSampleRecorder {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private val pcmStream = ByteArrayOutputStream()
    private val streamLock = Any()
    private var activeSampleRate = 16_000
    private var startedAtMs = 0L

    private val _meter = MutableStateFlow(RecordingLiveMeter())
    val meter: StateFlow<RecordingLiveMeter> = _meter.asStateFlow()

    @SuppressLint("MissingPermission")
    fun startRecording(onAutoStopped: ((Result<CapturedVoiceSample>) -> Unit)? = null): Result<Unit> {
        if (_meter.value.isRecording) return Result.success(Unit)

        return try {
            // 16 kHz mono 16-bit is CDD-guaranteed across all Android OEM HALs (XOS, One UI, MagicOS, HyperOS)
            val candidateRates = listOf(16_000, 44_100, 24_000)
            var chosenRate = 16_000
            var minBuffer = AudioRecord.ERROR_BAD_VALUE

            for (rate in candidateRates) {
                val size = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (size > 0) {
                    chosenRate = rate
                    minBuffer = size
                    break
                }
            }
            if (minBuffer <= 0) {
                return Result.failure(IllegalStateException("Microphone AudioRecord buffer unavailable on this device."))
            }

            val recorder = createBestAudioRecord(chosenRate, minBuffer * 2)
                ?: return Result.failure(IllegalStateException("Unable to initialize microphone hardware."))

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder.release() }
                return Result.failure(IllegalStateException("Microphone initialization failed."))
            }

            synchronized(streamLock) {
                pcmStream.reset()
            }
            activeSampleRate = chosenRate
            startedAtMs = System.currentTimeMillis()
            audioRecord = recorder
            recorder.startRecording()

            _meter.value = RecordingLiveMeter(
                isRecording = true,
                elapsedMs = 0L,
                levelDbfs = -54.0,
                normalizedLevel = 0.08f,
                recentLevels = List(28) { 0.14f }
            )

            captureJob?.cancel()
            captureJob = scope.launch {
                val readBuffer = ByteArray(minBuffer.coerceAtLeast(2048))
                val maxRecordingMs = 60_000L
                val bars = ArrayDeque<Float>(28)
                repeat(28) { bars.addLast(0.14f) }

                try {
                    while (isActive && _meter.value.isRecording) {
                        val read = recorder.read(readBuffer, 0, readBuffer.size)
                        if (read > 0) {
                            val validEven = read and 1.inv()
                            if (validEven > 0) {
                                synchronized(streamLock) {
                                    pcmStream.write(readBuffer, 0, validEven)
                                }
                                val (db, amp) = measureBufferLevel(readBuffer, validEven)
                                if (bars.size >= 28) bars.removeFirst()
                                bars.addLast(amp)
                                val elapsed = System.currentTimeMillis() - startedAtMs
                                _meter.value = RecordingLiveMeter(
                                    isRecording = true,
                                    elapsedMs = elapsed,
                                    levelDbfs = db,
                                    normalizedLevel = amp,
                                    recentLevels = bars.toList()
                                )
                                if (elapsed >= maxRecordingMs && onAutoStopped != null) {
                                    break
                                }
                            }
                        } else if (read < 0) {
                            break
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                }
            }

            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("Microphone permission is required to record your voice sample.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun stopAndBuildSample(context: Context): Result<CapturedVoiceSample> {
        // Flip state first and stop AudioRecord so blocking read() exits cleanly before we drain pcmStream
        _meter.value = _meter.value.copy(isRecording = false)
        val runningJob = captureJob
        captureJob = null
        releaseRecorderInternal()
        withTimeoutOrNull(500L) {
            runningJob?.join()
        }
        runningJob?.cancel()

        val capturedBytes = synchronized(streamLock) {
            val copy = pcmStream.toByteArray()
            pcmStream.reset()
            copy
        }
        val sampleRate = activeSampleRate
        _meter.value = RecordingLiveMeter()

        return withContext(Dispatchers.IO) {
            runCatching {
                require(capturedBytes.size >= 64) {
                    "Microphone captured no audio frames. Check microphone hardware/permissions and try again."
                }
                val quality = VoiceQualityValidator.analyzePcm16Mono(
                    pcmBytes = capturedBytes,
                    sampleRateHz = sampleRate,
                    channels = 1,
                    bitsPerSample = 16
                )
                val peaks = PcmWavCodec.computeWaveformPeaks(capturedBytes)
                val synthesized = com.example.domain.model.SynthesizedAudio(
                    pcmData = capturedBytes,
                    sampleRateHz = sampleRate,
                    channels = 1,
                    bitsPerSample = 16,
                    durationMs = quality.durationMs,
                    waveformPeaks = peaks
                )
                val sampleId = "sample_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
                val exported = Mp3AudioExporter.saveSynthesizedAsMp3(
                    context = context,
                    audio = synthesized,
                    generationId = sampleId
                ).getOrThrow()

                CapturedVoiceSample(
                    sampleId = sampleId,
                    sourceType = VoiceSampleSourceType.MICROPHONE,
                    sourceDisplayName = "Microphone Recording",
                    sampleRateHz = sampleRate,
                    channels = 1,
                    bitsPerSample = 16,
                    pcmBytes = capturedBytes,
                    mp3FileName = exported.fileName,
                    mp3SizeBytes = exported.sizeBytes,
                    durationMs = quality.durationMs,
                    waveformPeaks = peaks,
                    quality = quality,
                    extractedViaBackend = false
                )
            }
        }
    }

    fun cancelRecording() {
        captureJob?.cancel()
        captureJob = null
        releaseRecorderInternal()
        synchronized(streamLock) {
            pcmStream.reset()
        }
        _meter.value = RecordingLiveMeter()
    }

    fun release() {
        cancelRecording()
        scope.cancel()
    }

    @SuppressLint("MissingPermission")
    private fun createBestAudioRecord(sampleRateHz: Int, bufferBytes: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (src in sources) {
            val candidate = runCatching {
                AudioRecord(
                    src,
                    sampleRateHz,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                return candidate
            }
            candidate?.release()
        }
        return null
    }

    private fun releaseRecorderInternal() {
        audioRecord?.let { rec ->
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            }
            runCatching { rec.release() }
        }
        audioRecord = null
    }

    private fun measureBufferLevel(bytes: ByteArray, length: Int): Pair<Double, Float> {
        val sampleCount = (length / 2).coerceAtLeast(1)
        val bb = ByteBuffer.wrap(bytes, 0, length).order(ByteOrder.LITTLE_ENDIAN)
        var sqSum = 0.0
        var peak = 0
        for (i in 0 until sampleCount) {
            val s = bb.getShort(i * 2).toInt()
            val absS = abs(s)
            if (absS > peak) peak = absS
            val norm = s / 32768.0
            sqSum += norm * norm
        }
        val rms = sqrt(sqSum / sampleCount).coerceAtLeast(1e-5)
        val db = (20.0 * log10(rms)).coerceIn(-60.0, 0.0)
        val normalized = ((db + 54.0) / 50.0).toFloat().coerceIn(0.10f, 1.0f)
        return db to normalized
    }
}
