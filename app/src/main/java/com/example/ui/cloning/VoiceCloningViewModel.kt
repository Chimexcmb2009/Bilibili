package com.example.ui.cloning

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.VoiceLibraryRepository
import com.example.domain.model.CapturedVoiceSample
import com.example.domain.model.CustomVoiceRecord
import com.example.service.voice.AudioPlaybackState
import com.example.service.voice.ChimexAudioPlayer
import com.example.service.voice.MediaAudioExtractor
import com.example.service.voice.Mp3AudioExporter
import com.example.service.voice.RecordingLiveMeter
import com.example.service.voice.SelectedMediaMetadata
import com.example.service.voice.VoiceCloningAnalyzer
import com.example.service.voice.VoiceSampleRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class VoiceCloningUiState(
    val voiceName: String = "",
    val selectedLanguageCode: String = "en-US",
    val ownsVoiceOrAuthorized: Boolean = false,
    val pledgesNoImpersonation: Boolean = false,
    val micPermissionDenied: Boolean = false,
    val selectedMedia: SelectedMediaMetadata? = null,
    val isExtractingMedia: Boolean = false,
    val extractionStatus: String? = null,
    val capturedSample: CapturedVoiceSample? = null,
    val isAnalyzingAndSaving: Boolean = false,
    val analysisStatus: String? = null,
    val createdVoice: CustomVoiceRecord? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null
) {
    val consentComplete: Boolean
        get() = ownsVoiceOrAuthorized && pledgesNoImpersonation
}

class VoiceCloningViewModel(
    private val appContext: Context,
    private val sampleRecorder: VoiceSampleRecorder,
    private val voiceCloningAnalyzer: VoiceCloningAnalyzer,
    private val libraryRepository: VoiceLibraryRepository,
    private val audioPlayer: ChimexAudioPlayer,
    private val currentUserId: String,
    initialLanguageCode: String,
    private val onVoiceCloneCompleted: ((voiceName: String, voiceId: String) -> Unit)? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        VoiceCloningUiState(selectedLanguageCode = initialLanguageCode.ifBlank { "en-US" })
    )
    val uiState: StateFlow<VoiceCloningUiState> = _uiState.asStateFlow()

    val recorderMeter: StateFlow<RecordingLiveMeter> = sampleRecorder.meter
    val playbackState: StateFlow<AudioPlaybackState> = audioPlayer.state

    fun updateVoiceName(name: String) {
        if (name.length <= 80) {
            _uiState.update { it.copy(voiceName = name, errorMessage = null) }
        }
    }

    fun selectLanguageCode(code: String) {
        _uiState.update { it.copy(selectedLanguageCode = code) }
    }

    fun setOwnsVoiceOrAuthorized(checked: Boolean) {
        _uiState.update { it.copy(ownsVoiceOrAuthorized = checked, errorMessage = null) }
    }

    fun setPledgesNoImpersonation(checked: Boolean) {
        _uiState.update { it.copy(pledgesNoImpersonation = checked, errorMessage = null) }
    }

    fun onMicPermissionDenied() {
        _uiState.update {
            it.copy(
                micPermissionDenied = true,
                errorMessage = "Microphone permission is required to record a voice sample. You can also upload an audio or video clip."
            )
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun startMicrophoneCapture() {
        val state = _uiState.value
        if (!state.consentComplete) {
            _uiState.update {
                it.copy(errorMessage = "Confirm both authorization and anti-impersonation consent checks before recording.")
            }
            return
        }
        audioPlayer.stop()
        val started = sampleRecorder.startRecording {
            stopMicrophoneCapture()
        }
        started.onSuccess {
            _uiState.update {
                it.copy(
                    micPermissionDenied = false,
                    createdVoice = null,
                    errorMessage = null,
                    statusMessage = "Recording microphone sample... Speak clearly for 6–20 seconds."
                )
            }
        }.onFailure { err ->
            _uiState.update {
                it.copy(errorMessage = err.localizedMessage ?: "Could not start microphone capture.")
            }
        }
    }

    fun stopMicrophoneCapture() {
        viewModelScope.launch {
            val result = sampleRecorder.stopAndBuildSample(appContext)
            result.onSuccess { sample ->
                _uiState.update {
                    it.copy(
                        capturedSample = sample,
                        selectedMedia = null,
                        createdVoice = null,
                        errorMessage = null,
                        statusMessage = if (sample.quality.isAcceptable) {
                            "Sample validated (${sample.quality.qualityLabel}, ${sample.quality.qualityScore}/100)."
                        } else {
                            "Sample captured — review the audio quality recommendations below."
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Failed to finalize microphone sample.")
                }
            }
        }
    }

    fun discardSample() {
        sampleRecorder.cancelRecording()
        audioPlayer.stop()
        _uiState.value.capturedSample?.let { old ->
            Mp3AudioExporter.resolveAudioFile(appContext, old.mp3FileName).delete()
        }
        _uiState.update {
            it.copy(
                capturedSample = null,
                selectedMedia = null,
                createdVoice = null,
                statusMessage = null,
                errorMessage = null
            )
        }
    }

    fun handleMediaPicked(uri: Uri, forceVideoHint: Boolean?) {
        val state = _uiState.value
        if (!state.consentComplete) {
            _uiState.update {
                it.copy(errorMessage = "Confirm consent verification in Voice Cloning Studio before importing a voice sample.")
            }
            return
        }

        audioPlayer.stop()
        val metadata = MediaAudioExtractor.inspectSelectedMedia(appContext, uri, forceVideoHint)
        _uiState.update {
            it.copy(
                selectedMedia = metadata,
                isExtractingMedia = true,
                extractionStatus = if (metadata.isVideo) "Extracting speech track from video..." else "Decoding uploaded audio...",
                createdVoice = null,
                errorMessage = null,
                statusMessage = null
            )
        }

        viewModelScope.launch {
            try {
                val res = MediaAudioExtractor.extractAndValidateSample(
                    context = appContext,
                    metadata = metadata,
                    onStatus = { status ->
                        _uiState.update { it.copy(extractionStatus = status) }
                    }
                )
                res.onSuccess { sample ->
                    val suggestedName = _uiState.value.voiceName.ifBlank {
                        metadata.displayName.substringBeforeLast('.').take(40).ifBlank { "Custom Studio Voice" }
                    }
                    _uiState.update {
                        it.copy(
                            voiceName = suggestedName,
                            isExtractingMedia = false,
                            extractionStatus = null,
                            capturedSample = sample,
                            statusMessage = if (sample.extractedViaBackend) {
                                "Audio extracted via Chimex backend (${sample.quality.qualityLabel}, ${sample.quality.qualityScore}/100)."
                            } else {
                                "Audio track extracted & validated (${sample.quality.qualityLabel}, ${sample.quality.qualityScore}/100)."
                            }
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isExtractingMedia = false,
                            extractionStatus = null,
                            errorMessage = err.localizedMessage ?: "Could not extract speech audio from selected file."
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun toggleSamplePlayback() {
        val sample = _uiState.value.capturedSample ?: return
        val file = Mp3AudioExporter.resolveAudioFile(appContext, sample.mp3FileName)
        audioPlayer.playOrToggleFile(
            file = file,
            trackId = sample.sampleId,
            title = sample.sourceDisplayName,
            subtitle = "${sample.quality.qualityLabel} • ${sample.quality.qualityScore}/100"
        )
    }

    fun seekSamplePlayback(fraction: Float) {
        audioPlayer.seekToFraction(fraction)
    }

    fun analyzeAndCreateVoiceProfile() {
        val state = _uiState.value
        if (!state.consentComplete) {
            _uiState.update {
                it.copy(errorMessage = "Please confirm voice rights & anti-impersonation consent first.")
            }
            return
        }
        val cleanName = state.voiceName.trim()
        if (cleanName.length < 2) {
            _uiState.update {
                it.copy(errorMessage = "Enter a name (at least 2 characters) for your custom voice profile.")
            }
            return
        }
        val sample = state.capturedSample
        if (sample == null) {
            _uiState.update {
                it.copy(errorMessage = "Record a microphone sample or upload an audio/video clip first.")
            }
            return
        }
        if (!sample.quality.isAcceptable) {
            _uiState.update {
                it.copy(
                    errorMessage = sample.quality.recommendations.firstOrNull()
                        ?: "Sample audio quality is too low. Please recapture in a quiet environment."
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzingAndSaving = true,
                    analysisStatus = "Analyzing speaker timbre & cadence with Gemini...",
                    errorMessage = null,
                    statusMessage = null
                )
            }

            try {
                val sampleFile = Mp3AudioExporter.resolveAudioFile(appContext, sample.mp3FileName)
                val analysis = voiceCloningAnalyzer.analyzeSample(
                    mp3File = sampleFile,
                    preferredLanguageCode = state.selectedLanguageCode
                ).getOrThrow()

                _uiState.update {
                    it.copy(analysisStatus = "Saving encrypted custom voice profile to cloud library...")
                }

                val voiceDocId = "clone_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
                val record = CustomVoiceRecord(
                    docId = voiceDocId,
                    userId = currentUserId,
                    name = cleanName.take(80),
                    sourceType = sample.sourceType.id,
                    baseVoiceId = analysis.baseVoiceId,
                    languageCode = analysis.languageCode,
                    accent = analysis.accent,
                    gender = analysis.gender,
                    vocalTimbre = analysis.vocalTimbre,
                    stylePrompt = analysis.stylePrompt,
                    sampleFileName = sample.mp3FileName,
                    sampleDurationMs = sample.durationMs.coerceAtLeast(1_000L),
                    qualityScore = sample.quality.qualityScore,
                    qualityLabel = sample.quality.qualityLabel,
                    snrDb = sample.quality.snrDb,
                    consentAttested = true
                )

                libraryRepository.saveCustomVoice(voiceDocId, record).getOrThrow()
                onVoiceCloneCompleted?.invoke(cleanName, voiceDocId)

                _uiState.update {
                    it.copy(
                        isAnalyzingAndSaving = false,
                        analysisStatus = null,
                        createdVoice = record,
                        statusMessage = "Custom voice '$cleanName' is ready in My Voices & Voice Studio!"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val firestoreErr = com.example.core.unwrapFirestoreError(e)
                val clearMessage = if (firestoreErr != null) {
                    firestoreErr.localizedMessage
                        ?: "Cloud Firestore rejected saving your custom voice. Check authentication & rules."
                } else {
                    com.example.core.FirebaseAiDiagnostics
                        .formatAiError(e, "Voice Cloning")
                        .localizedMessage
                        ?: e.localizedMessage
                        ?: "Voice cloning analysis failed."
                }
                _uiState.update {
                    it.copy(
                        isAnalyzingAndSaving = false,
                        analysisStatus = null,
                        errorMessage = clearMessage
                    )
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        sampleRecorder.release()
        audioPlayer.stop()
    }
}
