package com.example.ui.messaging

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.MessagingRepository
import com.example.domain.model.AudioGenerationRecord
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatThread
import com.example.domain.model.PresenceRecord
import com.example.domain.model.UserPrivateProfile
import com.example.service.voice.AudioPlaybackState
import com.example.service.voice.ChimexAudioPlayer
import com.example.service.voice.Mp3AudioExporter
import com.example.service.voice.RecordingLiveMeter
import com.example.service.voice.VoiceSampleRecorder
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MessagingUiState(
    val activeChatId: String? = null,
    val isSending: Boolean = false,
    val micPermissionDenied: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class MessagingViewModel(
    private val appContext: Context,
    private val messagingRepository: MessagingRepository,
    private val audioPlayer: ChimexAudioPlayer,
    private val voiceRecorder: VoiceSampleRecorder,
    val currentUserId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(MessagingUiState())
    val uiState: StateFlow<MessagingUiState> = _uiState.asStateFlow()

    val recorderMeter: StateFlow<RecordingLiveMeter> = voiceRecorder.meter
    val playbackState: StateFlow<AudioPlaybackState> = audioPlayer.state

    val chats: StateFlow<List<ChatThread>> = messagingRepository.observeMyChats()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val presenceMap: StateFlow<Map<String, PresenceRecord>> = messagingRepository.observePresenceMap()
        .catch { emit(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<ChatMessage>> = _uiState
        .flatMapLatest { state ->
            val chatId = state.activeChatId
            if (chatId.isNullOrBlank()) flowOf(emptyList())
            else messagingRepository.observeChatMessages(chatId).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var typingDebounceJob: Job? = null

    init {
        viewModelScope.launch {
            activeMessages.collect { msgs ->
                val chatId = _uiState.value.activeChatId ?: return@collect
                if (msgs.isNotEmpty()) {
                    messagingRepository.markMessagesAsRead(chatId, msgs)
                }
            }
        }
    }

    fun openChat(chatId: String?) {
        _uiState.update { it.copy(activeChatId = chatId, errorMessage = null) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun startOrOpenDirectChat(
        targetUid: String,
        targetName: String,
        areFriends: Boolean,
        onOpened: (String) -> Unit
    ) {
        viewModelScope.launch {
            messagingRepository.getOrCreateDirectChat(targetUid, targetName, areFriends)
                .onSuccess { chatId ->
                    _uiState.update { it.copy(activeChatId = chatId, errorMessage = null) }
                    onOpened(chatId)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Cannot start chat.") }
                }
        }
    }

    fun createGroupChat(
        name: String,
        description: String,
        memberUids: List<String>,
        avatarUri: Uri?,
        onlyAdminsCanMessage: Boolean,
        onlyAdminsCanAddMembers: Boolean,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, errorMessage = null) }
            messagingRepository.createGroupChat(
                name = name,
                description = description,
                memberUids = memberUids,
                avatarUri = avatarUri,
                onlyAdminsCanMessage = onlyAdminsCanMessage,
                onlyAdminsCanAddMembers = onlyAdminsCanAddMembers
            ).onSuccess { chatId ->
                _uiState.update {
                    it.copy(isSending = false, activeChatId = chatId, statusMessage = "Group created.")
                }
                onCreated(chatId)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSending = false, errorMessage = err.localizedMessage ?: "Group creation failed.")
                }
            }
        }
    }

    fun sendTextMessage(chat: ChatThread, profile: UserPrivateProfile, text: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, errorMessage = null) }
            messagingRepository.sendMessage(
                chat = chat,
                senderName = profile.fullName,
                messageType = "text",
                text = text
            ).onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage) }
            }
            _uiState.update { it.copy(isSending = false) }
        }
    }

    fun sendImageMessage(chat: ChatThread, profile: UserPrivateProfile, imageUri: Uri, caption: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, errorMessage = null) }
            messagingRepository.sendMessage(
                chat = chat,
                senderName = profile.fullName,
                messageType = "image",
                text = caption,
                mediaUri = imageUri
            ).onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage) }
            }
            _uiState.update { it.copy(isSending = false) }
        }
    }

    fun sendAudioAttachment(
        chat: ChatThread,
        profile: UserPrivateProfile,
        audioUri: Uri? = null,
        libraryClip: AudioGenerationRecord? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, errorMessage = null) }
            val localFile = libraryClip?.let { Mp3AudioExporter.resolveAudioFile(appContext, it.fileName) }
            messagingRepository.sendMessage(
                chat = chat,
                senderName = profile.fullName,
                messageType = "audio",
                text = libraryClip?.title ?: "Shared audio",
                mediaUri = audioUri,
                localAudioFile = localFile?.takeIf { it.exists() },
                audioDurationMs = libraryClip?.durationMs ?: 0L
            ).onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage) }
            }
            _uiState.update { it.copy(isSending = false) }
        }
    }

    fun onMicPermissionDenied() {
        _uiState.update {
            it.copy(
                micPermissionDenied = true,
                errorMessage = "Microphone permission is required to record voice messages."
            )
        }
    }

    fun startVoiceNote(chat: ChatThread, profile: UserPrivateProfile) {
        audioPlayer.stop()
        voiceRecorder.startRecording {
            stopAndSendVoiceNote(chat, profile)
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Mic recording error.") }
        }
    }

    fun stopAndSendVoiceNote(chat: ChatThread, profile: UserPrivateProfile) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, errorMessage = null) }
            val sampleRes = voiceRecorder.stopAndBuildSample(appContext)
            sampleRes.onSuccess { sample ->
                val mp3File = Mp3AudioExporter.resolveAudioFile(appContext, sample.mp3FileName)
                messagingRepository.sendMessage(
                    chat = chat,
                    senderName = profile.fullName,
                    messageType = "voice",
                    text = "Voice note",
                    localAudioFile = mp3File,
                    audioDurationMs = sample.durationMs
                ).onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage) }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage ?: "Failed to record voice note.") }
            }
            _uiState.update { it.copy(isSending = false) }
        }
    }

    fun notifyTyping(chatId: String, hasText: Boolean) {
        typingDebounceJob?.cancel()
        typingDebounceJob = viewModelScope.launch {
            messagingRepository.setTyping(chatId, hasText)
            if (hasText) {
                delay(4_000L)
                messagingRepository.setTyping(chatId, false)
            }
        }
    }

    fun toggleReaction(chatId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            messagingRepository.toggleReaction(chatId, message, emoji)
        }
    }

    fun deleteMessage(chatId: String, messageId: String) {
        viewModelScope.launch {
            messagingRepository.deleteMessage(chatId, messageId)
        }
    }

    fun updateGroupSettings(
        chatId: String,
        name: String,
        description: String,
        onlyAdminsCanMessage: Boolean,
        onlyAdminsCanAddMembers: Boolean
    ) {
        viewModelScope.launch {
            messagingRepository.updateGroupDetails(
                chatId, name, description, onlyAdminsCanMessage, onlyAdminsCanAddMembers
            ).onSuccess {
                _uiState.update { it.copy(statusMessage = "Group settings updated.") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage) }
            }
        }
    }

    fun updateGroupMembersAndAdmins(chatId: String, memberUids: List<String>, adminUids: List<String>) {
        viewModelScope.launch {
            messagingRepository.updateGroupMembersAndAdmins(chatId, memberUids, adminUids)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Group members & roles updated.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage) }
                }
        }
    }

    fun playAudioMessage(message: ChatMessage) {
        audioPlayer.playOrToggleUrl(
            url = message.mediaUrl,
            trackId = "msg_${message.docId}",
            title = if (message.messageType == "voice") "Voice Note" else message.text.ifBlank { "Audio Clip" },
            subtitle = message.senderName
        )
    }

    override fun onCleared() {
        super.onCleared()
        voiceRecorder.release()
        audioPlayer.stop()
    }
}
