package com.example.ui.studio

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.UiState
import com.example.core.unwrapFirestoreError
import com.example.data.repository.VoiceLibraryRepository
import com.example.domain.model.AudioGenerationRecord
import com.example.domain.model.CustomVoiceRecord
import com.example.domain.model.LibraryFilter
import com.example.domain.model.LibrarySort
import com.example.domain.model.SavedVoiceRecord
import com.example.domain.model.SynthesisProgress
import com.example.domain.model.VoiceCatalogItem
import com.example.domain.model.VoiceProviderId
import com.example.domain.model.VoiceSynthesisRequest
import com.example.domain.voice.AiVoiceProvider
import com.example.domain.voice.TextChunker
import com.example.service.voice.AudioPlaybackState
import com.example.service.voice.ChimexAudioPlayer
import com.example.service.voice.GeminiAiVoiceProvider
import com.example.service.voice.Mp3AudioExporter
import com.example.service.voice.PcmWavCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class StudioActiveClip(
    val generationId: String,
    val title: String,
    val voiceName: String,
    val providerId: VoiceProviderId,
    val languageCode: String,
    val durationMs: Long,
    val fileName: String,
    val fileSizeBytes: Long,
    val waveformPeaks: List<Float>,
    val favorite: Boolean = false,
    val downloaded: Boolean = false
)

data class StudioEditorUiState(
    val selectedProvider: VoiceProviderId = VoiceProviderId.GEMINI_AI_LOGIC,
    val scriptText: String = "",
    val selectedLanguageCode: String = "en-US",
    val selectedVoice: VoiceCatalogItem = GeminiAiVoiceProvider.GeminiPrebuiltVoices.first(),
    val styleDirection: String = "",
    val speechSpeed: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val geminiVoices: List<VoiceCatalogItem> = GeminiAiVoiceProvider.GeminiPrebuiltVoices,
    val deviceVoices: List<VoiceCatalogItem> = emptyList(),
    val customClonedVoices: List<VoiceCatalogItem> = emptyList(),
    val loadingDeviceVoices: Boolean = false,
    val deviceVoicesNotice: String? = null,
    val isSynthesizing: Boolean = false,
    val previewingVoiceId: String? = null,
    val synthesisProgress: SynthesisProgress? = null,
    val activeClip: StudioActiveClip? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null
) {
    val currentProviderVoices: List<VoiceCatalogItem>
        get() = when (selectedProvider) {
            VoiceProviderId.GEMINI_AI_LOGIC -> geminiVoices
            VoiceProviderId.ANDROID_TTS -> deviceVoices
            VoiceProviderId.CUSTOM_CLONE -> customClonedVoices
        }

    val allCatalogVoices: List<VoiceCatalogItem>
        get() = customClonedVoices + geminiVoices + deviceVoices

    val estimatedChunkCount: Int
        get() = TextChunker.splitForSynthesis(
            scriptText,
            maxCharsPerChunk = if (selectedProvider == VoiceProviderId.ANDROID_TTS) 500 else 420
        ).size
}

class VoiceStudioViewModel(
    private val appContext: Context,
    private val providers: Map<VoiceProviderId, AiVoiceProvider>,
    private val libraryRepository: VoiceLibraryRepository,
    private val audioPlayer: ChimexAudioPlayer,
    private val currentUserId: String,
    initialLanguageCode: String,
    private val onVoiceGenerationCompleted: ((clipTitle: String, generationId: String) -> Unit)? = null
) : ViewModel() {

    private val _editorState = MutableStateFlow(
        StudioEditorUiState(
            selectedLanguageCode = initialLanguageCode.ifBlank { "en-US" }
        )
    )
    val editorState: StateFlow<StudioEditorUiState> = _editorState.asStateFlow()

    val playbackState: StateFlow<AudioPlaybackState> = audioPlayer.state

    val generationsState: StateFlow<UiState<List<AudioGenerationRecord>>> =
        libraryRepository.observeGenerations(currentUserId)
            .map<List<AudioGenerationRecord>, UiState<List<AudioGenerationRecord>>> { records ->
                UiState.Success(records)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(
                    UiState.Error(
                        firestoreError?.localizedMessage
                            ?: error.localizedMessage
                            ?: "Unable to load generation history."
                    )
                )
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = UiState.Loading
            )

    val savedVoicesState: StateFlow<UiState<List<SavedVoiceRecord>>> =
        libraryRepository.observeSavedVoices(currentUserId)
            .map<List<SavedVoiceRecord>, UiState<List<SavedVoiceRecord>>> { records ->
                UiState.Success(records)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(
                    UiState.Error(
                        firestoreError?.localizedMessage
                            ?: error.localizedMessage
                            ?: "Unable to load saved voices."
                    )
                )
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = UiState.Loading
            )

    val customVoicesState: StateFlow<UiState<List<CustomVoiceRecord>>> =
        libraryRepository.observeCustomVoices(currentUserId)
            .map<List<CustomVoiceRecord>, UiState<List<CustomVoiceRecord>>> { records ->
                UiState.Success(records)
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                emit(
                    UiState.Error(
                        firestoreError?.localizedMessage
                            ?: error.localizedMessage
                            ?: "Unable to load custom cloned voices."
                    )
                )
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = UiState.Loading
            )

    private val _librarySearch = MutableStateFlow("")
    val librarySearch: StateFlow<String> = _librarySearch.asStateFlow()

    private val _libraryFilter = MutableStateFlow(LibraryFilter.ALL)
    val libraryFilter: StateFlow<LibraryFilter> = _libraryFilter.asStateFlow()

    private val _librarySort = MutableStateFlow(LibrarySort.NEWEST)
    val librarySort: StateFlow<LibrarySort> = _librarySort.asStateFlow()

    private var activeSynthesisJob: Job? = null

    init {
        refreshDeviceVoices()
        viewModelScope.launch {
            customVoicesState.collect { uiState ->
                if (uiState is UiState.Success) {
                    val catalogItems = uiState.data.map { it.toVoiceCatalogItem() }
                    _editorState.update { state ->
                        val updatedSelected = if (state.selectedProvider == VoiceProviderId.CUSTOM_CLONE) {
                            catalogItems.firstOrNull { it.id == state.selectedVoice.id }
                                ?: catalogItems.firstOrNull()
                                ?: state.selectedVoice
                        } else {
                            state.selectedVoice
                        }
                        state.copy(
                            customClonedVoices = catalogItems,
                            selectedVoice = updatedSelected
                        )
                    }
                }
            }
        }
    }

    fun refreshDeviceVoices() {
        val deviceProvider = providers[VoiceProviderId.ANDROID_TTS] ?: return
        viewModelScope.launch {
            _editorState.update { it.copy(loadingDeviceVoices = true, deviceVoicesNotice = null) }
            val result = deviceProvider.getAvailableVoices()
            result.onSuccess { voices ->
                _editorState.update { state ->
                    val updatedSelection = if (state.selectedProvider == VoiceProviderId.ANDROID_TTS &&
                        voices.none { it.id == state.selectedVoice.id }
                    ) {
                        voices.firstOrNull() ?: state.selectedVoice
                    } else {
                        state.selectedVoice
                    }
                    state.copy(
                        deviceVoices = voices,
                        selectedVoice = updatedSelection,
                        loadingDeviceVoices = false,
                        deviceVoicesNotice = if (voices.isEmpty()) {
                            "No on-device TTS voice packs were reported by this Android image. Use Gemini Cloud TTS for studio speech."
                        } else null
                    )
                }
            }.onFailure { err ->
                _editorState.update { state ->
                    state.copy(
                        loadingDeviceVoices = false,
                        deviceVoicesNotice = err.localizedMessage
                            ?: "Device TTS engine is unavailable on this device."
                    )
                }
            }
        }
    }

    fun selectProvider(providerId: VoiceProviderId) {
        _editorState.update { state ->
            val targetVoices = when (providerId) {
                VoiceProviderId.GEMINI_AI_LOGIC -> state.geminiVoices
                VoiceProviderId.ANDROID_TTS -> state.deviceVoices
                VoiceProviderId.CUSTOM_CLONE -> state.customClonedVoices
            }
            val nextVoice = targetVoices.firstOrNull() ?: state.selectedVoice
            val nextLang = if (targetVoices.isNotEmpty() && providerId != VoiceProviderId.GEMINI_AI_LOGIC) {
                nextVoice.defaultLanguageCode
            } else {
                state.selectedLanguageCode
            }
            state.copy(
                selectedProvider = providerId,
                selectedVoice = nextVoice,
                selectedLanguageCode = nextLang,
                errorMessage = null
            )
        }
        if (providerId == VoiceProviderId.ANDROID_TTS && _editorState.value.deviceVoices.isEmpty()) {
            refreshDeviceVoices()
        }
    }

    fun updateScriptText(text: String) {
        if (text.length <= 10_000) {
            _editorState.update { it.copy(scriptText = text, errorMessage = null) }
        }
    }

    fun appendInlineTag(tag: String) {
        _editorState.update { state ->
            val current = state.scriptText
            val separator = if (current.isBlank() || current.endsWith(" ") || current.endsWith("\n")) "" else " "
            val updated = (current + separator + tag).take(10_000)
            state.copy(scriptText = updated)
        }
    }

    fun selectVoice(voice: VoiceCatalogItem) {
        _editorState.update { state ->
            state.copy(
                selectedProvider = voice.providerId,
                selectedVoice = voice,
                selectedLanguageCode = if (voice.providerId == VoiceProviderId.ANDROID_TTS) {
                    voice.defaultLanguageCode
                } else {
                    state.selectedLanguageCode
                },
                errorMessage = null
            )
        }
    }

    fun selectLanguageCode(code: String) {
        _editorState.update { it.copy(selectedLanguageCode = code) }
    }

    fun updateStyleDirection(style: String) {
        if (style.length <= 160) {
            _editorState.update { it.copy(styleDirection = style) }
        }
    }

    fun updateSpeed(speed: Float) {
        _editorState.update { it.copy(speechSpeed = speed.coerceIn(0.5f, 2.0f)) }
    }

    fun updatePitch(pitch: Float) {
        _editorState.update { it.copy(speechPitch = pitch.coerceIn(0.5f, 2.0f)) }
    }

    fun clearMessages() {
        _editorState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun cancelSynthesis() {
        activeSynthesisJob?.cancel()
        activeSynthesisJob = null
        _editorState.update {
            it.copy(
                isSynthesizing = false,
                previewingVoiceId = null,
                synthesisProgress = null,
                statusMessage = "Synthesis cancelled."
            )
        }
    }

    private fun resolveSynthesisProvider(providerId: VoiceProviderId): AiVoiceProvider? =
        when (providerId) {
            VoiceProviderId.CUSTOM_CLONE -> providers[VoiceProviderId.GEMINI_AI_LOGIC]
            else -> providers[providerId]
        }

    fun previewVoice(voice: VoiceCatalogItem? = null) {
        val state = _editorState.value
        val targetVoice = voice ?: state.selectedVoice
        val provider = resolveSynthesisProvider(targetVoice.providerId)
        if (provider == null) {
            _editorState.update { it.copy(errorMessage = "Voice provider is not registered.") }
            return
        }

        val lang = if (targetVoice.providerId != VoiceProviderId.GEMINI_AI_LOGIC) {
            targetVoice.defaultLanguageCode
        } else {
            state.selectedLanguageCode
        }

        val sampleText = targetVoice.samplePreviewText
        activeSynthesisJob?.cancel()
        activeSynthesisJob = viewModelScope.launch {
            _editorState.update {
                it.copy(
                    previewingVoiceId = targetVoice.id,
                    isSynthesizing = false,
                    errorMessage = null,
                    statusMessage = "Generating live preview for ${targetVoice.name}..."
                )
            }

            try {
                val request = VoiceSynthesisRequest(
                    text = sampleText,
                    voice = targetVoice,
                    languageCode = lang,
                    styleDirection = if (targetVoice.supportsStyleDirection) state.styleDirection else "",
                    speed = state.speechSpeed,
                    pitch = state.speechPitch,
                    isPreview = true
                )
                val synthesized = provider.synthesize(request).getOrThrow()
                val previewFile = withContext(Dispatchers.IO) {
                    val tempWav = File(appContext.cacheDir, "preview_${UUID.randomUUID()}.wav")
                    val targetMp3 = File(appContext.cacheDir, "chimex_preview_latest.mp3")
                    try {
                        tempWav.writeBytes(
                            PcmWavCodec.createWavBytes(
                                synthesized.pcmData,
                                synthesized.sampleRateHz,
                                synthesized.channels,
                                synthesized.bitsPerSample
                            )
                        )
                        Mp3AudioExporter.encodeWavFileToMp3File(tempWav, targetMp3)
                        targetMp3
                    } finally {
                        tempWav.delete()
                    }
                }
                audioPlayer.playOrToggleFile(
                    file = previewFile,
                    trackId = "preview_${targetVoice.id}",
                    title = "${targetVoice.name} Preview",
                    subtitle = "${targetVoice.providerId.badgeLabel} • $lang"
                )
                _editorState.update {
                    it.copy(
                        previewingVoiceId = null,
                        statusMessage = "Playing preview for ${targetVoice.name}."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _editorState.update {
                    it.copy(
                        previewingVoiceId = null,
                        errorMessage = e.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
                            ?: "Voice preview failed (${e.javaClass.simpleName})."
                    )
                }
            }
        }
    }

    fun generateSpeech() {
        val state = _editorState.value
        val trimmed = state.scriptText.trim()
        if (trimmed.isEmpty()) {
            _editorState.update { it.copy(errorMessage = "Enter text in the studio editor before generating speech.") }
            return
        }
        val provider = resolveSynthesisProvider(state.selectedProvider)
        if (provider == null) {
            _editorState.update { it.copy(errorMessage = "Selected TTS provider is unavailable.") }
            return
        }
        if (state.selectedProvider == VoiceProviderId.ANDROID_TTS &&
            state.deviceVoices.isEmpty() &&
            !state.loadingDeviceVoices
        ) {
            _editorState.update {
                it.copy(errorMessage = "No device TTS voices available on this ROM. Switch to Gemini Cloud TTS.")
            }
            return
        }
        if (state.selectedProvider == VoiceProviderId.CUSTOM_CLONE && state.customClonedVoices.isEmpty()) {
            _editorState.update {
                it.copy(errorMessage = "Create a custom cloned voice first in Voice Cloning Studio.")
            }
            return
        }

        activeSynthesisJob?.cancel()
        activeSynthesisJob = viewModelScope.launch {
            _editorState.update {
                it.copy(
                    isSynthesizing = true,
                    previewingVoiceId = null,
                    synthesisProgress = SynthesisProgress(0, state.estimatedChunkCount.coerceAtLeast(1), "Preparing synthesis..."),
                    errorMessage = null,
                    statusMessage = null
                )
            }

            try {
                val request = VoiceSynthesisRequest(
                    text = trimmed,
                    voice = state.selectedVoice,
                    languageCode = state.selectedLanguageCode,
                    styleDirection = if (state.selectedVoice.supportsStyleDirection) state.styleDirection else "",
                    speed = state.speechSpeed,
                    pitch = state.speechPitch,
                    isPreview = false
                )

                val audio = provider.synthesize(request) { progress ->
                    _editorState.update { it.copy(synthesisProgress = progress) }
                }.getOrThrow()

                val generationId = "gen_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
                val exported = Mp3AudioExporter.saveSynthesizedAsMp3(
                    context = appContext,
                    audio = audio,
                    generationId = generationId
                ).getOrThrow()

                val title = buildClipTitle(trimmed)
                val record = AudioGenerationRecord(
                    docId = generationId,
                    userId = currentUserId,
                    title = title,
                    text = trimmed,
                    providerId = state.selectedProvider.id,
                    voiceId = state.selectedVoice.voiceId,
                    voiceName = state.selectedVoice.name,
                    languageCode = state.selectedLanguageCode,
                    styleDirection = if (state.selectedVoice.supportsStyleDirection) state.styleDirection else "",
                    speed = state.speechSpeed.toDouble(),
                    pitch = state.speechPitch.toDouble(),
                    durationMs = audio.durationMs,
                    format = exported.format,
                    fileName = exported.fileName,
                    fileSizeBytes = exported.sizeBytes,
                    favorite = false,
                    downloaded = false
                )

                val saveResult = libraryRepository.saveGeneration(generationId, record)
                val activeClip = StudioActiveClip(
                    generationId = generationId,
                    title = title,
                    voiceName = state.selectedVoice.name,
                    providerId = state.selectedProvider,
                    languageCode = state.selectedLanguageCode,
                    durationMs = audio.durationMs,
                    fileName = exported.fileName,
                    fileSizeBytes = exported.sizeBytes,
                    waveformPeaks = audio.waveformPeaks
                )

                audioPlayer.playOrToggleFile(
                    file = exported.file,
                    trackId = generationId,
                    title = title,
                    subtitle = "${state.selectedVoice.name} • ${state.selectedLanguageCode}"
                )

                onVoiceGenerationCompleted?.invoke(title, generationId)

                _editorState.update {
                    it.copy(
                        isSynthesizing = false,
                        synthesisProgress = null,
                        activeClip = activeClip,
                        statusMessage = if (saveResult.isSuccess) {
                            "MP3 generated and saved to Personal Library."
                        } else {
                            "MP3 generated locally (cloud sync warning: ${saveResult.exceptionOrNull()?.localizedMessage})."
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _editorState.update {
                    it.copy(
                        isSynthesizing = false,
                        synthesisProgress = null,
                        errorMessage = e.localizedMessage ?: "Speech generation failed."
                    )
                }
            }
        }
    }

    fun playOrToggleActiveClip() {
        val clip = _editorState.value.activeClip ?: return
        val file = Mp3AudioExporter.resolveAudioFile(appContext, clip.fileName)
        audioPlayer.playOrToggleFile(
            file = file,
            trackId = clip.generationId,
            title = clip.title,
            subtitle = "${clip.voiceName} • ${clip.languageCode}"
        )
    }

    fun playOrToggleGeneration(record: AudioGenerationRecord) {
        val file = Mp3AudioExporter.resolveAudioFile(appContext, record.fileName)
        audioPlayer.playOrToggleFile(
            file = file,
            trackId = record.docId,
            title = record.title,
            subtitle = "${record.voiceName} • ${record.languageCode}"
        )
    }

    fun seekToFraction(fraction: Float) {
        audioPlayer.seekToFraction(fraction)
    }

    fun downloadClipToDevice(generationId: String, fileName: String, title: String) {
        viewModelScope.launch {
            val file = Mp3AudioExporter.resolveAudioFile(appContext, fileName)
            val result = Mp3AudioExporter.exportMp3ToPublicDownloads(appContext, file, title)
            result.onSuccess { message ->
                libraryRepository.markDownloaded(generationId)
                _editorState.update { state ->
                    val updatedClip = state.activeClip?.let {
                        if (it.generationId == generationId) it.copy(downloaded = true) else it
                    }
                    state.copy(
                        activeClip = updatedClip,
                        statusMessage = message,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _editorState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Could not export MP3 to Downloads.")
                }
            }
        }
    }

    fun buildShareIntent(fileName: String, title: String): Intent? {
        val file = Mp3AudioExporter.resolveAudioFile(appContext, fileName)
        if (!file.exists() || file.length() <= 0L) {
            _editorState.update {
                it.copy(errorMessage = "Audio file is unavailable locally for sharing.")
            }
            return null
        }
        return Mp3AudioExporter.createShareAudioIntent(appContext, file, title)
    }

    fun toggleFavorite(generationId: String, currentFavorite: Boolean) {
        viewModelScope.launch {
            val result = libraryRepository.setFavorite(generationId, !currentFavorite)
            result.onSuccess {
                _editorState.update { state ->
                    val updatedClip = state.activeClip?.let {
                        if (it.generationId == generationId) it.copy(favorite = !currentFavorite) else it
                    }
                    state.copy(activeClip = updatedClip)
                }
            }.onFailure { err ->
                _editorState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Failed to update favorite.")
                }
            }
        }
    }

    fun renameGeneration(generationId: String, newTitle: String) {
        viewModelScope.launch {
            libraryRepository.renameGeneration(generationId, newTitle)
                .onSuccess {
                    _editorState.update { state ->
                        val updatedClip = state.activeClip?.let {
                            if (it.generationId == generationId) it.copy(title = newTitle.trim()) else it
                        }
                        state.copy(activeClip = updatedClip, statusMessage = "Clip renamed.")
                    }
                }
                .onFailure { err ->
                    _editorState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Could not rename clip.")
                    }
                }
        }
    }

    fun deleteGeneration(record: AudioGenerationRecord) {
        viewModelScope.launch {
            if (audioPlayer.state.value.activeTrackId == record.docId) {
                audioPlayer.stop()
            }
            libraryRepository.deleteGeneration(record)
                .onSuccess {
                    _editorState.update { state ->
                        val nextClip = if (state.activeClip?.generationId == record.docId) null else state.activeClip
                        state.copy(activeClip = nextClip, statusMessage = "Deleted from Library.")
                    }
                }
                .onFailure { err ->
                    _editorState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Failed to delete clip.")
                    }
                }
        }
    }

    fun toggleSavedVoice(voice: VoiceCatalogItem, currentlySaved: Boolean) {
        viewModelScope.launch {
            val res = if (currentlySaved) {
                libraryRepository.removeSavedVoice(voice.id)
            } else {
                libraryRepository.saveVoice(voice)
            }
            res.onFailure { err ->
                _editorState.update {
                    it.copy(errorMessage = err.localizedMessage ?: "Could not update saved voices.")
                }
            }
        }
    }

    fun removeSavedVoiceRecord(record: SavedVoiceRecord) {
        viewModelScope.launch {
            libraryRepository.removeSavedVoice(record.docId)
                .onFailure { err ->
                    _editorState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Could not remove saved voice.")
                    }
                }
        }
    }

    fun playCustomVoiceRawSample(record: CustomVoiceRecord) {
        val file = Mp3AudioExporter.resolveAudioFile(appContext, record.sampleFileName)
        audioPlayer.playOrToggleFile(
            file = file,
            trackId = "sample_${record.docId}",
            title = "${record.name} (Original Sample)",
            subtitle = "${record.qualityLabel} (${record.qualityScore}/100)"
        )
    }

    fun renameCustomVoice(voiceId: String, newName: String) {
        viewModelScope.launch {
            libraryRepository.renameCustomVoice(voiceId, newName)
                .onSuccess {
                    _editorState.update { it.copy(statusMessage = "Custom voice renamed.") }
                }
                .onFailure { err ->
                    _editorState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Could not rename custom voice.")
                    }
                }
        }
    }

    fun deleteCustomVoice(record: CustomVoiceRecord) {
        viewModelScope.launch {
            if (audioPlayer.state.value.activeTrackId == "sample_${record.docId}" ||
                audioPlayer.state.value.activeTrackId == "preview_clone_${record.docId}"
            ) {
                audioPlayer.stop()
            }
            libraryRepository.deleteCustomVoice(record)
                .onSuccess {
                    _editorState.update { it.copy(statusMessage = "Deleted custom voice '${record.name}'.") }
                }
                .onFailure { err ->
                    _editorState.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Could not delete custom voice.")
                    }
                }
        }
    }

    fun updateLibrarySearch(query: String) {
        _librarySearch.value = query
    }

    fun updateLibraryFilter(filter: LibraryFilter) {
        _libraryFilter.value = filter
    }

    fun updateLibrarySort(sort: LibrarySort) {
        _librarySort.value = sort
    }

    override fun onCleared() {
        super.onCleared()
        activeSynthesisJob?.cancel()
        audioPlayer.stop()
    }

    companion object {
        fun buildClipTitle(text: String): String {
            val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() } ?: text
            val words = firstLine.trim().split(Regex("\\s+")).take(6).joinToString(" ")
            return words.take(64).ifBlank { "Chimex Voice Clip" }
        }
    }
}
