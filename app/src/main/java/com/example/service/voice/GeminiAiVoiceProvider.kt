package com.example.service.voice

import android.util.Log
import com.example.core.FirebaseAiDiagnostics
import com.example.domain.model.SynthesisProgress
import com.example.domain.model.SynthesizedAudio
import com.example.domain.model.VoiceCatalogItem
import com.example.domain.model.VoiceProviderId
import com.example.domain.model.VoiceSynthesisRequest
import com.example.domain.voice.AiVoiceProvider
import com.example.domain.voice.TextChunker
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.SpeechMetadata
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream

class GeminiAiVoiceProvider : AiVoiceProvider {
    override val providerId: VoiceProviderId = VoiceProviderId.GEMINI_AI_LOGIC
    override val displayName: String = providerId.displayName
    override val supportsStyleDirection: Boolean = true
    override val supportsRateAndPitch: Boolean = false

    private val aiBackend by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
    }

    override suspend fun getAvailableVoices(): Result<List<VoiceCatalogItem>> =
        Result.success(GeminiPrebuiltVoices)

    @OptIn(PublicPreviewAPI::class)
    override suspend fun synthesize(
        request: VoiceSynthesisRequest,
        onProgress: (SynthesisProgress) -> Unit
    ): Result<SynthesizedAudio> {
        return try {
            val synthesized = withContext(Dispatchers.IO) {
                val chunks = TextChunker.splitForSynthesis(request.text, maxCharsPerChunk = 420)
                require(chunks.isNotEmpty()) { "Enter text to generate speech." }

                val styleNotes = buildEffectiveStyleDirection(request)
                val config = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(
                        voice = Voice(request.voice.voiceId),
                        languageCode = request.languageCode
                    )
                }

                val combinedPcm = ByteArrayOutputStream()
                var sampleRate = PcmWavCodec.DEFAULT_GEMINI_SAMPLE_RATE
                var channels = PcmWavCodec.DEFAULT_CHANNELS
                var bitsPerSample = PcmWavCodec.DEFAULT_BITS_PER_SAMPLE

                chunks.forEachIndexed { index, chunkText ->
                    currentCoroutineContext().ensureActive()
                    onProgress(
                        SynthesisProgress(
                            completedChunks = index,
                            totalChunks = chunks.size,
                            statusLabel = if (chunks.size > 1) {
                                "Streaming AI audio chunk ${index + 1} of ${chunks.size}..."
                            } else {
                                "Generating studio voice with Gemini..."
                            }
                        )
                    )

                    val prompt = content {
                        if (styleNotes.isNotBlank()) {
                            text(text = chunkText, speechMetadata = SpeechMetadata(style = styleNotes))
                        } else {
                            text(text = chunkText)
                        }
                    }

                    val chunkResult = runWithFallback(
                        primaryFactory = {
                            aiBackend.generativeModel(
                                modelName = PRIMARY_TTS_MODEL,
                                generationConfig = config
                            )
                        },
                        fallbackFactory = {
                            aiBackend.generativeModel(
                                modelName = FALLBACK_TTS_MODEL,
                                generationConfig = config
                            )
                        }
                    ) { model ->
                        synthesizeChunkWithModel(model, prompt)
                    }

                    if (chunkResult.pcmBytes.isNotEmpty()) {
                        sampleRate = chunkResult.sampleRateHz
                        channels = chunkResult.channels
                        bitsPerSample = chunkResult.bitsPerSample
                        combinedPcm.write(chunkResult.pcmBytes)
                    }
                }

                val finalPcm = combinedPcm.toByteArray()
                if (finalPcm.isEmpty()) {
                    throw IllegalStateException("Gemini TTS returned an empty audio response. Try shortening or rephrasing the text.")
                }

                onProgress(
                    SynthesisProgress(
                        completedChunks = chunks.size,
                        totalChunks = chunks.size,
                        statusLabel = "Encoding MP3 & waveform..."
                    )
                )

                val durationMs = PcmWavCodec.computeDurationMs(
                    pcmByteCount = finalPcm.size,
                    sampleRateHz = sampleRate,
                    channels = channels,
                    bitsPerSample = bitsPerSample
                )
                val peaks = PcmWavCodec.computeWaveformPeaks(finalPcm)

                SynthesizedAudio(
                    pcmData = finalPcm,
                    sampleRateHz = sampleRate,
                    channels = channels,
                    bitsPerSample = bitsPerSample,
                    durationMs = durationMs,
                    waveformPeaks = peaks
                )
            }
            Result.success(synthesized)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini TTS timed out after fallback", e)
            Result.failure(
                IllegalStateException("Voice synthesis timed out. Please shorten the text or retry.", e)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(FirebaseAiDiagnostics.formatAiError(e, "Gemini Text-to-Speech"))
        }
    }

    private suspend fun synthesizeChunkWithModel(
        model: GenerativeModel,
        prompt: com.google.firebase.ai.type.Content
    ): ChunkAudioResult {
        val chunkBuffer = ByteArrayOutputStream()
        var carryByte: Byte? = null
        var sampleRate = PcmWavCodec.DEFAULT_GEMINI_SAMPLE_RATE
        var channels = PcmWavCodec.DEFAULT_CHANNELS
        var bitsPerSample = PcmWavCodec.DEFAULT_BITS_PER_SAMPLE

        fun collectParts(response: GenerateContentResponse) {
            val inlineParts = response.inlineDataParts.ifEmpty {
                response.candidates
                    .firstOrNull()
                    ?.content
                    ?.parts
                    ?.filterIsInstance<InlineDataPart>()
                    .orEmpty()
            }
            for (part in inlineParts) {
                val bytes = part.inlineData
                if (bytes.isEmpty()) continue
                val mime = part.mimeType.lowercase()
                if (mime.contains("wav")) {
                    val parsed = PcmWavCodec.extractPcmFromWavOrRaw(bytes)
                    sampleRate = parsed.sampleRateHz
                    channels = parsed.channels
                    bitsPerSample = parsed.bitsPerSample
                    val evenLen = parsed.pcmBytes.size and 1.inv()
                    if (evenLen > 0) {
                        chunkBuffer.write(parsed.pcmBytes, 0, evenLen)
                    }
                } else {
                    parseSampleRateFromMime(mime)?.let { parsedRate ->
                        sampleRate = parsedRate
                    }
                    carryByte = appendEvenAlignedPcm(chunkBuffer, bytes, carryByte)
                }
            }
        }

        // 1. Primary path: low-latency streaming raw PCM (audio/l16) or WAV
        var streamError: Exception? = null
        try {
            model.generateContentStream(prompt).collect { response ->
                collectParts(response)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e) && !isStreamFallbackCandidate(e)) {
                throw e
            }
            streamError = e
            Log.w(TAG, "Streaming TTS chunk hit recoverable issue, checking unary generateContent", e)
        }

        // 2. Unary fallback if stream yielded zero PCM bytes or hit a stream-only issue
        if (chunkBuffer.size() == 0) {
            try {
                val unaryResponse = model.generateContent(prompt)
                carryByte = null
                collectParts(unaryResponse)
            } catch (e: CancellationException) {
                throw e
            } catch (unaryErr: Exception) {
                throw streamError ?: unaryErr
            }
        }

        return ChunkAudioResult(
            pcmBytes = chunkBuffer.toByteArray(),
            sampleRateHz = sampleRate,
            channels = channels,
            bitsPerSample = bitsPerSample
        )
    }

    private suspend fun <T> runWithFallback(
        primaryFactory: () -> GenerativeModel,
        fallbackFactory: () -> GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primaryFactory())
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary TTS model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary TTS model hit transient failure; failing over", e)
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallbackFactory())
        }
    }

    private fun isStreamFallbackCandidate(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return "stream" in msg || "empty" in msg || "serialization" in msg
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun buildEffectiveStyleDirection(request: VoiceSynthesisRequest): String {
        val parts = mutableListOf<String>()
        val clonedPrompt = request.voice.customVoiceStylePrompt?.trim().orEmpty()
        if (clonedPrompt.isNotEmpty()) {
            parts.add(clonedPrompt)
        }
        when {
            request.speed <= 0.85f -> parts.add("speaking slowly and deliberately")
            request.speed >= 1.2f -> parts.add("speaking briskly and energetically")
        }
        val cleanStyle = request.styleDirection.trim()
        if (cleanStyle.isNotEmpty()) {
            parts.add(cleanStyle)
        }
        return parts.joinToString(", ").take(150)
    }

    private data class ChunkAudioResult(
        val pcmBytes: ByteArray,
        val sampleRateHz: Int,
        val channels: Int,
        val bitsPerSample: Int
    )

    companion object {
        private const val TAG = "GeminiAiVoiceProvider"
        const val PRIMARY_TTS_MODEL = "gemini-3.8-flash-tts"
        const val FALLBACK_TTS_MODEL = "gemini-3.8-flash-lite-tts"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val MIME_RATE_REGEX = Regex("rate=(\\d{4,6})")
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        internal fun parseSampleRateFromMime(mimeType: String): Int? {
            val raw = MIME_RATE_REGEX.find(mimeType.lowercase())?.groupValues?.getOrNull(1)?.toIntOrNull()
            return raw?.takeIf { it in 8_000..96_000 }
        }

        internal fun appendEvenAlignedPcm(
            out: ByteArrayOutputStream,
            incoming: ByteArray,
            pendingCarry: Byte?
        ): Byte? {
            if (incoming.isEmpty()) return pendingCarry
            var offset = 0
            if (pendingCarry != null) {
                out.write(pendingCarry.toInt() and 0xFF)
                out.write(incoming[0].toInt() and 0xFF)
                offset = 1
            }
            val remaining = incoming.size - offset
            val evenRemaining = remaining and 1.inv()
            if (evenRemaining > 0) {
                out.write(incoming, offset, evenRemaining)
            }
            return if ((remaining and 1) == 1) incoming[incoming.size - 1] else null
        }

        private fun geminiVoice(
            name: String,
            characteristic: String,
            gender: String,
            defaultLang: String = "en-US"
        ): VoiceCatalogItem = VoiceCatalogItem(
            id = "gemini_${name.lowercase()}",
            providerId = VoiceProviderId.GEMINI_AI_LOGIC,
            voiceId = name,
            name = name,
            toneLabel = "$characteristic • $gender",
            gender = gender,
            defaultLanguageCode = defaultLang,
            accentLabel = "Multilingual (130+ languages)",
            description = "Gemini 3.8 Neural Voice ($characteristic, $gender) with turn-level style & vocal expression control.",
            supportsStyleDirection = true,
            supportsRateAndPitch = false
        )

        val GeminiPrebuiltVoices: List<VoiceCatalogItem> = listOf(
            geminiVoice("Kore", "Firm & Crisp", "Female"),
            geminiVoice("Puck", "Upbeat & Expressive", "Male"),
            geminiVoice("Zephyr", "Bright & Engaging", "Female"),
            geminiVoice("Charon", "Informative & Steady", "Male"),
            geminiVoice("Fenrir", "Excitable & Dynamic", "Male"),
            geminiVoice("Aoede", "Breezy & Natural", "Female"),
            geminiVoice("Sulafat", "Warm & Conversational", "Female"),
            geminiVoice("Achird", "Friendly & Approachable", "Male"),
            geminiVoice("Achernar", "Soft & Calm", "Female"),
            geminiVoice("Algenib", "Gravelly & Textured", "Male"),
            geminiVoice("Algieba", "Smooth & Polished", "Male"),
            geminiVoice("Alnilam", "Firm & Authoritative", "Male"),
            geminiVoice("Autonoe", "Bright & Clear", "Female"),
            geminiVoice("Callirrhoe", "Easy-going", "Female"),
            geminiVoice("Despina", "Smooth & Melodic", "Female"),
            geminiVoice("Enceladus", "Breathy & Intimate", "Male"),
            geminiVoice("Erinome", "Clear & Articulate", "Female"),
            geminiVoice("Gacrux", "Mature & Poised", "Female"),
            geminiVoice("Iapetus", "Clear & Balanced", "Male"),
            geminiVoice("Laomedeia", "Upbeat & Radiant", "Female"),
            geminiVoice("Leda", "Youthful & Fresh", "Female"),
            geminiVoice("Orus", "Firm & Direct", "Male"),
            geminiVoice("Pulcherrima", "Forward & Vibrant", "Female"),
            geminiVoice("Rasalgethi", "Informative", "Male"),
            geminiVoice("Sadachbia", "Lively & Animated", "Male"),
            geminiVoice("Sadaltager", "Knowledgeable", "Male"),
            geminiVoice("Schedar", "Even & Documentary", "Male"),
            geminiVoice("Umbriel", "Easy-going & Relaxed", "Male"),
            geminiVoice("Vindemiatrix", "Gentle & Soothing", "Female"),
            geminiVoice("Zubenelgenubi", "Casual & Grounded", "Male")
        )
    }
}
