package com.example.ui.channels

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ChannelsRepository
import com.example.domain.model.AudioGenerationRecord
import com.example.domain.model.ChannelMember
import com.example.domain.model.ChannelPost
import com.example.domain.model.CommunityChannel
import com.example.domain.model.UserPrivateProfile
import com.example.service.voice.AudioPlaybackState
import com.example.service.voice.ChimexAudioPlayer
import com.example.service.voice.Mp3AudioExporter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChannelsUiState(
    val searchQuery: String = "",
    val selectedChannelId: String? = null,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class ChannelsViewModel(
    private val appContext: Context,
    private val channelsRepository: ChannelsRepository,
    private val audioPlayer: ChimexAudioPlayer,
    val currentUserId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChannelsUiState())
    val uiState: StateFlow<ChannelsUiState> = _uiState.asStateFlow()

    val playbackState: StateFlow<AudioPlaybackState> = audioPlayer.state

    val allChannels: StateFlow<List<CommunityChannel>> = channelsRepository.observeChannels()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredChannels: StateFlow<List<CommunityChannel>> = combine(
        allChannels,
        _uiState.map { it.searchQuery }
    ) { list, q ->
        val clean = q.trim().lowercase()
        list.filter { ch ->
            val visible = !ch.isPrivate || currentUserId in ch.adminUids || ch.ownerUid == currentUserId
            visible && (clean.isEmpty() || ch.name.lowercase().contains(clean) || ch.description.lowercase().contains(clean))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedChannelMembers: StateFlow<List<ChannelMember>> = _uiState
        .map { it.selectedChannelId }
        .flatMapLatest { chId ->
            if (chId.isNullOrBlank()) flowOf(emptyList())
            else channelsRepository.observeChannelMembers(chId).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedChannelPosts: StateFlow<List<ChannelPost>> = _uiState
        .map { it.selectedChannelId }
        .flatMapLatest { chId ->
            if (chId.isNullOrBlank()) flowOf(emptyList())
            else channelsRepository.observeChannelPosts(chId).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectChannel(channelId: String?) {
        _uiState.update { it.copy(selectedChannelId = channelId, errorMessage = null) }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun createChannel(
        profile: UserPrivateProfile,
        name: String,
        description: String,
        isPrivate: Boolean,
        avatarUri: Uri?,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            channelsRepository.createChannel(
                ownerName = profile.fullName,
                ownerUsername = profile.username,
                name = name,
                description = description,
                isPrivate = isPrivate,
                avatarUri = avatarUri
            ).onSuccess { chId ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        selectedChannelId = chId,
                        statusMessage = "Channel '$name' created."
                    )
                }
                onCreated(chId)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = err.localizedMessage ?: "Failed to create channel.")
                }
            }
        }
    }

    fun toggleSubscription(channel: CommunityChannel, profile: UserPrivateProfile, currentlySubscribed: Boolean) {
        viewModelScope.launch {
            channelsRepository.toggleSubscription(channel, profile.username, currentlySubscribed)
                .onSuccess { joined ->
                    _uiState.update {
                        it.copy(statusMessage = if (joined) "Subscribed to ${channel.name}." else "Unsubscribed.")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage) }
                }
        }
    }

    fun addMemberOrAdmin(channel: CommunityChannel, userId: String, username: String, makeAdmin: Boolean) {
        viewModelScope.launch {
            channelsRepository.addChannelMember(channel, userId, username, makeAdmin)
                .onSuccess {
                    _uiState.update {
                        it.copy(statusMessage = if (makeAdmin) "@$username added as admin." else "@$username added to channel.")
                    }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun publishChannelPost(
        channel: CommunityChannel,
        profile: UserPrivateProfile,
        title: String,
        body: String,
        isAnnouncement: Boolean,
        audioUri: Uri? = null,
        libraryClip: AudioGenerationRecord? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            val localFile = libraryClip?.let { Mp3AudioExporter.resolveAudioFile(appContext, it.fileName) }
            channelsRepository.publishChannelPost(
                channel = channel,
                authorName = profile.fullName,
                title = title,
                body = body,
                isAnnouncement = isAnnouncement,
                audioUri = audioUri,
                localAudioFile = localFile?.takeIf { it.exists() },
                audioDurationMs = libraryClip?.durationMs ?: 0L,
                memberUidsToNotify = selectedChannelMembers.value.map { it.userId }
            ).onSuccess {
                _uiState.update {
                    it.copy(isSubmitting = false, statusMessage = "Broadcast published to ${channel.name}.")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = err.localizedMessage)
                }
            }
        }
    }

    fun playChannelAudio(post: ChannelPost) {
        audioPlayer.playOrToggleUrl(
            url = post.audioUrl,
            trackId = "cpost_${post.docId}",
            title = post.title.ifBlank { "Channel Audio" },
            subtitle = post.authorName
        )
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.stop()
    }
}
