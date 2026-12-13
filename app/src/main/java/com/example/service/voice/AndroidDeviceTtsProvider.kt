package com.example.service.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice as AndroidTtsVoice
import com.example.domain.model.SynthesisProgress
import com.example.domain.model.SynthesizedAudio
import com.example.domain.model.VoiceCatalogItem
import com.example.domain.model.VoiceProviderId
import com.example.domain.model.VoiceSynthesisRequest
import com.example.domain.voice.AiVoiceProvider
import com.example.domain.voice.TextChunker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class AndroidDeviceTtsProvider(
    private val context: Context
) : AiVoiceProvider {
    override val providerId: VoiceProviderId = VoiceProviderId.ANDROID_TTS
    override val displayName: String = providerId.displayName
    override val supportsStyleDirection: Boolean = false
    override val supportsRateAndPitch: Boolean = true

    private val ttsMutex = Mutex()
    private var engine: TextToSpeech? = null
    private var cachedVoicesById: Map<String, AndroidTtsVoice> = emptyMap()

    private suspend fun getReadyEngine(): TextToSpeech = withTimeout(12_000L) {
        engine?.let { return@withTimeout it }
        withContext(Dispatchers.Main.immediate) {
            engine?.let { return@withContext it }
            suspendCancellableCoroutine { cont ->
                var createdEngine: TextToSpeech? = null
                val tts = TextToSpeech(context.applicationContext) { status ->
                    if (!cont.isActive) return@TextToSpeech
                    if (status == TextToSpeech.SUCCESS) {
                        val instance = createdEngine
                        if (instance != null) {
                            engine = instance
                            cont.resume(instance)
                        } else {
                            cont.resumeWithException(IllegalStateException("Device TextToSpeech engine did not initialize."))
                        }
                    } else {
                        cont.resumeWithException(IllegalStateException("Device TextToSpeech initialization failed (code $status)."))
                    }
                }
                createdEngine = tts
                cont.invokeOnCancellation {
                    runCatching { tts.shutdown() }
                }
            }
        }
    }

    override suspend fun getAvailableVoices(): Result<List<VoiceCatalogItem>> = runCatching {
        ttsMutex.withLock {
            val tts = getReadyEngine()
            val rawVoices = tts.voices.orEmpty().toMutableList()
            if (rawVoices.isEmpty()) {
                tts.defaultVoice?.let { rawVoices.add(it) }
            }
            val systemVoices = rawVoices
                .filter { it.locale != null && it.name.isNotBlank() }
                .sortedWith(
                    compareBy<AndroidTtsVoice>(
                        { it.locale.language != Locale.getDefault().language },
                        { it.isNetworkConnectionRequired },
                        { -it.quality },
                        { it.locale.toLanguageTag() },
                        { it.name }
                    )
                )
                .take(48)

            cachedVoicesById = systemVoices.associateBy { it.name }

            val mappedVoices = systemVoices.map { voice ->
                val locale = voice.locale
                val langTag = locale.toLanguageTag()
                val qualityText = when {
                    voice.quality >= AndroidTtsVoice.QUALITY_VERY_HIGH -> "Studio Quality"
                    voice.quality >= AndroidTtsVoice.QUALITY_HIGH -> "High Quality"
                    voice.quality >= AndroidTtsVoice.QUALITY_NORMAL -> "Standard"
                    else -> "Compact"
                }
                val modeText = if (voice.isNetworkConnectionRequired) "Network" else "Offline"
                val readableName = buildReadableVoiceName(voice.name, locale)
                VoiceCatalogItem(
                    id = "android_${voice.name.replace(Regex("[^a-zA-Z0-9_-]"), "_")}",
                    providerId = VoiceProviderId.ANDROID_TTS,
                    voiceId = voice.name,
                    name = readableName,
                    toneLabel = "$qualityText • $modeText",
                    gender = "Device",
                    defaultLanguageCode = langTag,
                    accentLabel = locale.displayName.ifBlank { langTag },
                    description = "System TTS voice (${locale.displayName}) • $qualityText ($modeText)",
                    supportsStyleDirection = false,
                    supportsRateAndPitch = true
                )
            }
            if (mappedVoices.isNotEmpty()) {
                mappedVoices
            } else {
                val activeLocale = Locale.getDefault()
                val langAvail = tts.isLanguageAvailable(activeLocale)
                if (langAvail >= TextToSpeech.LANG_AVAILABLE) {
                    listOf(
                        VoiceCatalogItem(
                            id = "android_system_default",
                            providerId = VoiceProviderId.ANDROID_TTS,
                            voiceId = SYSTEM_DEFAULT_VOICE_ID,
                            name = "System Default (${activeLocale.displayLanguage})",
                            toneLabel = "Standard • Device",
                            gender = "Device",
                            defaultLanguageCode = activeLocale.toLanguageTag(),
                            accentLabel = activeLocale.displayName.ifBlank { activeLocale.toLanguageTag() },
                            description = "Active system TextToSpeech engine voice (${activeLocale.displayName})",
                            supportsStyleDirection = false,
                            supportsRateAndPitch = true
                        )
                    )
                } else {
                    emptyList()
                }
            }
        }
    }.recoverCatching { throwable ->
        if (throwable is CancellationException) throw throwable
        throw IllegalStateException(
            throwable.localizedMessage ?: "No on-device TextToSpeech engine is available on this device.",
            throwable
        )
    }

    override suspend fun synthesize(
        request: VoiceSynthesisRequest,
        onProgress: (SynthesisProgress) -> Unit
    ): Result<SynthesizedAudio> {
        return try {
            val result = ttsMutex.withLock {
                val tts = getReadyEngine()
                val chunks = TextChunker.splitForSynthesis(request.text, maxCharsPerChunk = 500)
                require(chunks.isNotEmpty()) { "Enter text to synthesize." }

                val targetVoice = if (request.voice.voiceId == SYSTEM_DEFAULT_VOICE_ID) {
                    null
                } else {
                    cachedVoicesById[request.voice.voiceId]
                        ?: tts.voices.orEmpty().firstOrNull { it.name == request.voice.voiceId }
                }
                if (targetVoice != null) {
                    tts.voice = targetVoice
                } else {
                    tts.language = Locale.forLanguageTag(request.languageCode)
                }

                tts.setSpeechRate(request.speed.coerceIn(0.5f, 2.0f))
                tts.setPitch(request.pitch.coerceIn(0.5f, 2.0f))

                val combinedPcm = ByteArrayOutputStream()
                var sampleRateHz = PcmWavCodec.DEFAULT_GEMINI_SAMPLE_RATE
                var channels = PcmWavCodec.DEFAULT_CHANNELS
                var bitsPerSample = PcmWavCodec.DEFAULT_BITS_PER_SAMPLE

                chunks.forEachIndexed { index, chunkText ->
                    currentCoroutineContext().ensureActive()
                    onProgress(
                        SynthesisProgress(
                            completedChunks = index,
                            totalChunks = chunks.size,
                            statusLabel = if (chunks.size > 1) {
                                "Synthesizing device chunk ${index + 1} of ${chunks.size}..."
                            } else {
                                "Synthesizing on device..."
                            }
                        )
                    )

                    val chunkFile = File(context.cacheDir, "tts_chunk_${UUID.randomUUID()}.wav")
                    try {
                        synthesizeChunkToFile(tts, chunkText, chunkFile)
                        val wavBytes = chunkFile.readBytes()
                        if (wavBytes.isNotEmpty()) {
                            val pcm = PcmWavCodec.extractPcmFromWavOrRaw(wavBytes)
                            sampleRateHz = pcm.sampleRateHz
                            channels = pcm.channels
                            bitsPerSample = pcm.bitsPerSample
                            combinedPcm.write(pcm.pcmBytes)
                        }
                    } finally {
                        chunkFile.delete()
                    }
                }

                val allPcm = combinedPcm.toByteArray()
                require(allPcm.isNotEmpty()) {
                    "Device TTS produced no audio bytes. Ensure a voice pack is installed for ${request.languageCode}."
                }

                onProgress(
                    SynthesisProgress(
                        completedChunks = chunks.size,
                        totalChunks = chunks.size,
                        statusLabel = "Finalizing audio..."
                    )
                )

                val durationMs = PcmWavCodec.computeDurationMs(
                    pcmByteCount = allPcm.size,
                    sampleRateHz = sampleRateHz,
                    channels = channels,
                    bitsPerSample = bitsPerSample
                )
                val peaks = PcmWavCodec.computeWaveformPeaks(allPcm)

                SynthesizedAudio(
                    pcmData = allPcm,
                    sampleRateHz = sampleRateHz,
                    channels = channels,
                    bitsPerSample = bitsPerSample,
                    durationMs = durationMs,
                    waveformPeaks = peaks
                )
            }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun synthesizeChunkToFile(
        tts: TextToSpeech,
        text: String,
        outputFile: File
    ) = withTimeout(25_000L) {
        suspendCancellableCoroutine<Unit> { cont ->
            val utteranceId = "chimex_${UUID.randomUUID()}"
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit

                override fun onDone(id: String?) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resume(Unit)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resumeWithException(IllegalStateException("Device TTS synthesis failed."))
                    }
                }

                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId && cont.isActive) {
                        cont.resumeWithException(
                            IllegalStateException("Device TTS synthesis failed (error code $errorCode).")
                        )
                    }
                }
            })

            val params = Bundle()
            val result = tts.synthesizeToFile(text, params, outputFile, utteranceId)
            if (result != TextToSpeech.SUCCESS && cont.isActive) {
                cont.resumeWithException(
                    IllegalStateException("Device TextToSpeech rejected synthesis request (code $result).")
                )
            }

            cont.invokeOnCancellation {
                runCatching { tts.stop() }
            }
        }
    }

    fun release() {
        runCatching {
            engine?.stop()
            engine?.shutdown()
        }
        engine = null
    }

    private fun buildReadableVoiceName(rawName: String, locale: Locale): String {
        val compact = rawName
            .substringAfterLast('#')
            .replace("-local", "")
            .replace("-network", "")
            .uppercase(Locale.ROOT)
        return "${locale.language.uppercase(Locale.ROOT)} • $compact".take(42)
    }

    companion object {
        const val SYSTEM_DEFAULT_VOICE_ID = "__system_default__"
    }
}
