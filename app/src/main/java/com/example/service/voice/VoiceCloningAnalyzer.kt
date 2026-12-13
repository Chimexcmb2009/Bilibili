package com.example.service.voice

import android.util.Log
import com.example.core.FirebaseAiDiagnostics
import com.example.domain.model.ChimexSupportedLanguages
import com.example.domain.model.VoiceProfileAnalysis
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File

class VoiceCloningAnalyzer {
    private val aiBackend by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
    }

    private val allowedVoiceIds = GeminiAiVoiceProvider.GeminiPrebuiltVoices.map { it.voiceId }
    private val allowedLanguageCodes = ChimexSupportedLanguages.map { it.code }

    private val analysisSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "baseVoiceId" to Schema.enumeration(
                    values = allowedVoiceIds,
                    description = "Closest matching neural base voice from the supported catalog"
                ),
                "gender" to Schema.enumeration(
                    values = listOf("Female", "Male", "Neutral"),
                    description = "Perceived speaker vocal register classification"
                ),
                "languageCode" to Schema.enumeration(
                    values = allowedLanguageCodes,
                    description = "Closest matching BCP-47 language tag"
                ),
                "accent" to Schema.string(description = "Short speaker accent or regional dialect label (e.g., West African English, British RP)"),
                "vocalTimbre" to Schema.string(description = "Concise description of speaker pitch, resonance, and vocal texture (under 90 chars)"),
                "stylePrompt" to Schema.string(description = "Rich delivery conditioning prompt capturing speaker pacing, warmth, articulation, and cadence (under 140 chars)"),
                "qualityNotes" to Schema.string(description = "Brief observation of background noise, clarity, and vocal presence")
            )
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        aiBackend.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        aiBackend.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun analyzeSample(
        mp3File: File,
        preferredLanguageCode: String
    ): Result<VoiceProfileAnalysis> = withContext(Dispatchers.IO) {
        try {
            require(mp3File.exists() && mp3File.length() > 0L) {
                "Voice sample audio file does not exist."
            }
            require(mp3File.length() <= MAX_INLINE_AUDIO_BYTES) {
                "Voice sample exceeds the 18 MB multimodal analysis limit."
            }

            val audioBytes = mp3File.readBytes()
            val voiceGuide = GeminiAiVoiceProvider.GeminiPrebuiltVoices.joinToString("\n") {
                "- ${it.voiceId}: ${it.toneLabel}"
            }

            val prompt = content {
                inlineData(bytes = audioBytes, mimeType = "audio/mpeg")
                text(
                    """
                    Analyze the human speaking voice in this authorized studio sample so Chimex Voice can configure a matching neural voice profile.
                    Inspect pitch height, timbre warmth/crispness, cadence speed, articulation, regional accent, and emotional energy.
                    Choose the closest matching baseVoiceId from this exact list:
                    $voiceGuide

                    If uncertain about languageCode, default to $preferredLanguageCode.
                    Write stylePrompt as a direct vocal delivery instruction (no speaker names, under 140 chars) describing pace, warmth, brightness, and cadence so synthesized speech matches this speaker's delivery style.
                    """.trimIndent()
                )
            }

            val jsonText = runWithFallback { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                if (sb.isBlank()) {
                    model.generateContent(prompt).text.orEmpty()
                } else {
                    sb.toString()
                }
            }

            if (jsonText.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Gemini returned an empty voice analysis response.")
                )
            }

            val json = JSONObject(jsonText)
            val baseVoice = json.optString("baseVoiceId", "Kore")
                .takeIf { it in allowedVoiceIds } ?: "Kore"
            val gender = json.optString("gender", "Neutral")
                .takeIf { it in listOf("Female", "Male", "Neutral") } ?: "Neutral"
            val languageCode = json.optString("languageCode", preferredLanguageCode)
                .takeIf { it in allowedLanguageCodes } ?: preferredLanguageCode.ifBlank { "en-US" }
            val accent = json.optString("accent", "Natural Regional Accent")
                .trim().take(64).ifBlank { "Natural Studio" }
            val timbre = json.optString("vocalTimbre", "Balanced warm vocal timbre")
                .trim().take(120).ifBlank { "Balanced Studio Timbre" }
            val stylePrompt = json.optString("stylePrompt", "natural steady studio articulation")
                .trim().take(150).ifBlank { "natural steady studio articulation" }
            val qualityNotes = json.optString("qualityNotes", "Clear speech suitable for studio synthesis.")
                .trim().take(200)

            Result.success(
                VoiceProfileAnalysis(
                    baseVoiceId = baseVoice,
                    gender = gender,
                    languageCode = languageCode,
                    accent = accent,
                    vocalTimbre = timbre,
                    stylePrompt = stylePrompt,
                    qualityNotes = qualityNotes
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Voice analysis timed out after fallback", e)
            Result.failure(
                IllegalStateException("Voice analysis timed out. Please retry with a shorter sample.", e)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(FirebaseAiDiagnostics.formatAiError(e, "Voice Cloning AI Profiling"))
        }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary voice analyzer timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary voice analyzer hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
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

    companion object {
        private const val TAG = "VoiceCloningAnalyzer"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024L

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
    }
}
