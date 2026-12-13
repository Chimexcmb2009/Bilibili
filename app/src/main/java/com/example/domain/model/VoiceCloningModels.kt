package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VoiceSampleSourceType(
    val id: String,
    val label: String
) {
    MICROPHONE("microphone", "Microphone Sample"),
    AUDIO_UPLOAD("audio_upload", "Uploaded Audio"),
    VIDEO_EXTRACTION("video_extraction", "Extracted Video Audio");

    companion object {
        fun fromId(raw: String): VoiceSampleSourceType =
            entries.firstOrNull { it.id == raw } ?: MICROPHONE
    }
}

data class VoiceQualityReport(
    val durationMs: Long,
    val rmsDbfs: Double,
    val peakDbfs: Double,
    val clippedSamplePercent: Double,
    val snrDb: Double,
    val silencePercent: Double,
    val qualityScore: Int,
    val qualityLabel: String,
    val isAcceptable: Boolean,
    val recommendations: List<String>
)

data class CapturedVoiceSample(
    val sampleId: String,
    val sourceType: VoiceSampleSourceType,
    val sourceDisplayName: String,
    val sampleRateHz: Int,
    val channels: Int,
    val bitsPerSample: Int,
    val pcmBytes: ByteArray,
    val mp3FileName: String,
    val mp3SizeBytes: Long,
    val durationMs: Long,
    val waveformPeaks: List<Float>,
    val quality: VoiceQualityReport,
    val extractedViaBackend: Boolean = false
)

data class VoiceProfileAnalysis(
    val baseVoiceId: String,
    val gender: String,
    val languageCode: String,
    val accent: String,
    val vocalTimbre: String,
    val stylePrompt: String,
    val qualityNotes: String
)

@Keep
@IgnoreExtraProperties
data class CustomVoiceRecord(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val name: String = "",
    val sourceType: String = VoiceSampleSourceType.MICROPHONE.id,
    val baseVoiceId: String = "Kore",
    val languageCode: String = "en-US",
    val accent: String = "",
    val gender: String = "Neutral",
    val vocalTimbre: String = "",
    val stylePrompt: String = "",
    val sampleFileName: String = "",
    val sampleDurationMs: Long = 0L,
    val qualityScore: Int = 0,
    val qualityLabel: String = "Good",
    val snrDb: Double = 0.0,
    val consentAttested: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toVoiceCatalogItem(): VoiceCatalogItem = VoiceCatalogItem(
        id = "clone_$docId",
        providerId = VoiceProviderId.CUSTOM_CLONE,
        voiceId = baseVoiceId.ifBlank { "Kore" },
        name = name.ifBlank { "Custom Voice" },
        toneLabel = "${vocalTimbre.ifBlank { "Custom Timbre" }} • $gender",
        gender = gender.ifBlank { "Neutral" },
        defaultLanguageCode = languageCode.ifBlank { "en-US" },
        accentLabel = accent.ifBlank { "Authorized Voice Clone" },
        description = "Custom cloned voice (${VoiceSampleSourceType.fromId(sourceType).label}) • Quality $qualityScore/100 ($qualityLabel)",
        supportsStyleDirection = true,
        supportsRateAndPitch = false,
        customVoiceStylePrompt = stylePrompt.ifBlank { null },
        samplePreviewText = "Hello! This is my authorized Chimex custom voice speaking cleanly in studio quality."
    )
}
