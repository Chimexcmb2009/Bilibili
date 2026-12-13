package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VoiceProviderId(
    val id: String,
    val displayName: String,
    val badgeLabel: String,
    val subtitle: String
) {
    GEMINI_AI_LOGIC(
        id = "gemini_ai_logic",
        displayName = "Gemini Cloud TTS",
        badgeLabel = "Cloud AI",
        subtitle = "Expressive neural studio speech (gemini-3.8-flash-tts)"
    ),
    ANDROID_TTS(
        id = "android_tts",
        displayName = "Device Neural TTS",
        badgeLabel = "On-Device",
        subtitle = "System voices with continuous speed & pitch controls"
    ),
    CUSTOM_CLONE(
        id = "custom_clone",
        displayName = "Cloned Voices",
        badgeLabel = "Cloned",
        subtitle = "Authorized personal voice profiles & timbre conditioning"
    );

    companion object {
        fun fromId(raw: String): VoiceProviderId =
            entries.firstOrNull { it.id == raw } ?: GEMINI_AI_LOGIC
    }
}

data class VoiceLanguageOption(
    val code: String,
    val label: String,
    val accentLabel: String
)

val ChimexSupportedLanguages: List<VoiceLanguageOption> = listOf(
    VoiceLanguageOption("en-US", "English (US)", "American English"),
    VoiceLanguageOption("en-GB", "English (UK)", "British English"),
    VoiceLanguageOption("en-AU", "English (AU)", "Australian English"),
    VoiceLanguageOption("en-IN", "English (IN)", "Indian English"),
    VoiceLanguageOption("fr-FR", "French (FR)", "Metropolitan French"),
    VoiceLanguageOption("fr-CA", "French (CA)", "Canadian French"),
    VoiceLanguageOption("es-ES", "Spanish (ES)", "Castilian Spanish"),
    VoiceLanguageOption("es-US", "Spanish (US)", "Latin American / US"),
    VoiceLanguageOption("de-DE", "German", "Standard German"),
    VoiceLanguageOption("pt-BR", "Portuguese (BR)", "Brazilian Portuguese"),
    VoiceLanguageOption("it-IT", "Italian", "Standard Italian"),
    VoiceLanguageOption("ja-JP", "Japanese", "Tokyo Standard"),
    VoiceLanguageOption("ko-KR", "Korean", "Seoul Standard"),
    VoiceLanguageOption("hi-IN", "Hindi", "Standard Hindi"),
    VoiceLanguageOption("ar-XA", "Arabic", "Modern Standard Arabic")
)

data class VoiceCatalogItem(
    val id: String,
    val providerId: VoiceProviderId,
    val voiceId: String,
    val name: String,
    val toneLabel: String,
    val gender: String,
    val defaultLanguageCode: String,
    val accentLabel: String,
    val description: String,
    val supportsStyleDirection: Boolean,
    val supportsRateAndPitch: Boolean,
    val customVoiceStylePrompt: String? = null,
    val samplePreviewText: String = "Hello from Chimex Voice Studio. Your creator audio is crystal clear and ready."
)

data class VoiceSynthesisRequest(
    val text: String,
    val voice: VoiceCatalogItem,
    val languageCode: String,
    val styleDirection: String = "",
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val isPreview: Boolean = false
)

data class SynthesisProgress(
    val completedChunks: Int,
    val totalChunks: Int,
    val statusLabel: String
) {
    val fraction: Float
        get() = if (totalChunks <= 0) 0f else (completedChunks.toFloat() / totalChunks.toFloat()).coerceIn(0f, 1f)
}

data class SynthesizedAudio(
    val pcmData: ByteArray,
    val sampleRateHz: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val durationMs: Long,
    val waveformPeaks: List<Float>
)

@Keep
@IgnoreExtraProperties
data class AudioGenerationRecord(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val title: String = "",
    val text: String = "",
    val providerId: String = VoiceProviderId.GEMINI_AI_LOGIC.id,
    val voiceId: String = "",
    val voiceName: String = "",
    val languageCode: String = "en-US",
    val styleDirection: String = "",
    val speed: Double = 1.0,
    val pitch: Double = 1.0,
    val durationMs: Long = 0L,
    val format: String = "mp3",
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val favorite: Boolean = false,
    val downloaded: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedVoiceRecord(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val voiceId: String = "",
    val providerId: String = VoiceProviderId.GEMINI_AI_LOGIC.id,
    val name: String = "",
    val languageCode: String = "en-US",
    val accent: String = "",
    val toneLabel: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class LibraryFilter(val label: String) {
    ALL("All"),
    FAVORITES("Favorites"),
    DOWNLOADED("Downloaded MP3s")
}

enum class LibrarySort(val label: String) {
    NEWEST("Newest"),
    TITLE_ASC("Title A–Z"),
    DURATION_DESC("Longest")
}
