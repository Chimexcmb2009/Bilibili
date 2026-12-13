package com.example.ui.social

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ModerationAndSafetyRepository
import com.example.data.repository.SocialRepository
import com.example.domain.model.AudioGenerationRecord
import com.example.domain.model.CreatorDirectoryEntry
import com.example.domain.model.CustomVoiceRecord
import com.example.domain.model.FriendRequestRecord
import com.example.domain.model.PostComment
import com.example.domain.model.SocialPost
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

enum class FeedFilter(val label: String) {
    FOR_YOU("For You"),
    FOLLOWING("Following"),
    FRIENDS("Friends"),
    VOICES("Shared Voices")
}

data class SocialUiState(
    val activeFilter: FeedFilter = FeedFilter.FOR_YOU,
    val searchQuery: String = "",
    val selectedPostForComments: SocialPost? = null,
    val selectedCreatorForProfile: CreatorDirectoryEntry? = null,
    val isPublishing: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class SocialViewModel(
    private val appContext: Context,
    private val socialRepository: SocialRepository,
    private val safetyRepository: ModerationAndSafetyRepository,
    private val audioPlayer: ChimexAudioPlayer,
    val currentUserId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(SocialUiState())
    val uiState: StateFlow<SocialUiState> = _uiState.asStateFlow()

    val playbackState: StateFlow<AudioPlaybackState> = audioPlayer.state

    private val _likedPostIds = MutableStateFlow<Set<String>>(emptySet())
    val likedPostIds: StateFlow<Set<String>> = _likedPostIds.asStateFlow()

    val blockedUids: StateFlow<Set<String>> = safetyRepository.observeBlockedUsers()
        .map { list -> list.map { it.blockedUid }.toSet() }
        .catch { emit(emptySet()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val followingUids: StateFlow<Set<String>> = socialRepository.observeMyFollowing()
        .map { list -> list.map { it.targetUid }.toSet() }
        .catch { emit(emptySet()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val followerCount: StateFlow<Int> = socialRepository.observeMyFollowers()
        .map { it.size }
        .catch { emit(0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val friendUids: StateFlow<Set<String>> = socialRepository.observeFriends()
        .map { pairs ->
            pairs.flatMap { it.memberUids }.filter { it != currentUserId }.toSet()
        }
        .catch { emit(emptySet()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val incomingFriendRequests: StateFlow<List<FriendRequestRecord>> =
        socialRepository.observeIncomingFriendRequests()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val outgoingRequestReceiverUids: StateFlow<Set<String>> =
        socialRepository.observeOutgoingFriendRequests()
            .map { list -> list.map { it.receiverUid }.toSet() }
            .catch { emit(emptySet()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val creatorsDirectory: StateFlow<List<CreatorDirectoryEntry>> = combine(
        socialRepository.observeCreatorDirectory().catch { emit(emptyList()) },
        blockedUids,
        _uiState.map { it.searchQuery }
    ) { creators, blocked, query ->
        val q = query.trim().lowercase()
        creators.filter { entry ->
            entry.userId != currentUserId &&
                entry.userId !in blocked &&
                (q.isEmpty() ||
                    entry.fullName.lowercase().contains(q) ||
                    entry.username.lowercase().contains(q) ||
                    entry.bio.lowercase().contains(q))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val rawPosts: StateFlow<List<SocialPost>> = socialRepository.observeFeedPosts()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val visibleFeedPosts: StateFlow<List<SocialPost>> = combine(
        rawPosts,
        blockedUids,
        followingUids,
        friendUids,
        _uiState
    ) { posts, blocked, following, friends, state ->
        posts.filter { post ->
            if (post.authorUid in blocked) return@filter false
            val privacyAllowed = when (post.visibility) {
                "private" -> post.authorUid == currentUserId
                "friends" -> post.authorUid == currentUserId || post.authorUid in friends
                "followers" -> post.authorUid == currentUserId || post.authorUid in following || post.authorUid in friends
                else -> true
            }
            if (!privacyAllowed) return@filter false
            when (state.activeFilter) {
                FeedFilter.FOR_YOU -> true
                FeedFilter.FOLLOWING -> post.authorUid == currentUserId || post.authorUid in following
                FeedFilter.FRIENDS -> post.authorUid == currentUserId || post.authorUid in friends
                FeedFilter.VOICES -> post.postType == "voice_share" || post.postType == "audio"
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val commentsForSelectedPost: StateFlow<List<PostComment>> =
        _uiState.map { it.selectedPostForComments?.docId }
            .flatMapLatest { postId ->
                if (postId.isNullOrBlank()) flowOf(emptyList())
                else socialRepository.observeComments(postId).catch { emit(emptyList()) }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            rawPosts.collect { posts ->
                if (posts.isNotEmpty()) {
                    _likedPostIds.value = socialRepository.getLikedPostIds(posts.map { it.docId })
                }
            }
        }
    }

    fun selectFilter(filter: FeedFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun openComments(post: SocialPost?) {
        _uiState.update { it.copy(selectedPostForComments = post) }
    }

    fun openCreatorProfile(creator: CreatorDirectoryEntry?) {
        _uiState.update { it.copy(selectedCreatorForProfile = creator) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun publishPost(
        profile: UserPrivateProfile,
        text: String,
        visibility: String,
        imageUri: Uri? = null,
        audioUri: Uri? = null,
        attachedGeneration: AudioGenerationRecord? = null,
        sharedVoice: CustomVoiceRecord? = null,
        allowVoiceSharing: Boolean = true,
        onPublished: () -> Unit = {}
    ) {
        viewModelScope.launch {
            if (sharedVoice != null && !allowVoiceSharing) {
                _uiState.update {
                    it.copy(errorMessage = "Voice sharing is disabled in your Privacy & Security settings.")
                }
                return@launch
            }
            _uiState.update { it.copy(isPublishing = true, errorMessage = null, statusMessage = null) }
            val localFile = attachedGeneration?.let {
                Mp3AudioExporter.resolveAudioFile(appContext, it.fileName)
            } ?: sharedVoice?.let {
                Mp3AudioExporter.resolveAudioFile(appContext, it.sampleFileName)
            }

            val postType = when {
                sharedVoice != null -> "voice_share"
                attachedGeneration != null || audioUri != null -> "audio"
                imageUri != null -> "image"
                else -> "text"
            }

            val res = socialRepository.createPost(
                authorName = profile.fullName,
                authorUsername = profile.username,
                authorAvatarUrl = profile.avatarUrl,
                postType = postType,
                visibility = visibility,
                text = text,
                imageUri = imageUri,
                audioUri = audioUri,
                localAudioFile = localFile?.takeIf { it.exists() },
                audioTitle = attachedGeneration?.title ?: sharedVoice?.name ?: if (audioUri != null) "Audio Post" else "",
                audioDurationMs = attachedGeneration?.durationMs ?: sharedVoice?.sampleDurationMs ?: 0L,
                sharedVoiceId = sharedVoice?.docId ?: "",
                sharedVoiceName = sharedVoice?.name ?: "",
                sharedVoiceLanguage = sharedVoice?.languageCode ?: ""
            )

            res.onSuccess {
                _uiState.update {
                    it.copy(isPublishing = false, statusMessage = "Post published to Chimex Feed.")
                }
                onPublished()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isPublishing = false,
                        errorMessage = err.localizedMessage ?: "Failed to publish post."
                    )
                }
            }
        }
    }

    fun toggleLike(post: SocialPost, profile: UserPrivateProfile) {
        viewModelScope.launch {
            val currentlyLiked = post.docId in _likedPostIds.value
            socialRepository.toggleLike(post, profile.fullName, currentlyLiked)
                .onSuccess { nowLiked ->
                    _likedPostIds.update { set -> if (nowLiked) set + post.docId else set - post.docId }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage) }
                }
        }
    }

    fun submitComment(
        post: SocialPost,
        profile: UserPrivateProfile,
        text: String,
        replyToComment: PostComment? = null
    ) {
        viewModelScope.launch {
            socialRepository.addComment(
                post = post,
                authorName = profile.fullName,
                authorUsername = profile.username,
                text = text,
                parentCommentId = replyToComment?.docId ?: "",
                replyTargetUid = replyToComment?.authorUid ?: ""
            ).onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage) }
            }
        }
    }

    fun repostPost(post: SocialPost, profile: UserPrivateProfile, note: String = "") {
        viewModelScope.launch {
            socialRepository.repost(
                original = post,
                actorName = profile.fullName,
                actorUsername = profile.username,
                actorAvatarUrl = profile.avatarUrl,
                note = note
            ).onSuccess {
                _uiState.update { it.copy(statusMessage = "Reposted to your feed.") }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage) }
            }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            socialRepository.deletePost(postId)
                .onSuccess { _uiState.update { it.copy(statusMessage = "Post deleted.") } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun toggleFollow(targetUid: String, profile: UserPrivateProfile) {
        viewModelScope.launch {
            val isFollowing = targetUid in followingUids.value
            val res = if (isFollowing) {
                socialRepository.unfollowUser(targetUid)
            } else {
                socialRepository.followUser(targetUid, profile.fullName)
            }
            res.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.localizedMessage) }
            }
        }
    }

    fun sendFriendRequest(profile: UserPrivateProfile, target: CreatorDirectoryEntry) {
        viewModelScope.launch {
            socialRepository.sendFriendRequest(profile.fullName, profile.username, target)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Friend request sent to @${target.username}.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.localizedMessage) }
                }
        }
    }

    fun respondToFriendRequest(request: FriendRequestRecord, accept: Boolean, profile: UserPrivateProfile) {
        viewModelScope.launch {
            socialRepository.respondToFriendRequest(request, accept, profile.fullName)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            statusMessage = if (accept) {
                                "You are now friends with ${request.senderName}."
                            } else {
                                "Friend request declined."
                            }
                        )
                    }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun removeFriend(friendUid: String) {
        viewModelScope.launch {
            socialRepository.removeFriend(friendUid)
                .onSuccess { _uiState.update { it.copy(statusMessage = "Friend removed.") } }
        }
    }

    fun blockCreator(creator: CreatorDirectoryEntry) {
        viewModelScope.launch {
            safetyRepository.blockUser(creator.userId, creator.fullName, creator.username)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            selectedCreatorForProfile = null,
                            statusMessage = "Blocked @${creator.username}."
                        )
                    }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun reportContent(targetType: String, targetId: String, reason: String) {
        viewModelScope.launch {
            safetyRepository.submitReport(targetType, targetId, reason)
                .onSuccess {
                    _uiState.update {
                        it.copy(statusMessage = "Report submitted for safety review. Thank you.")
                    }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun playPostAudio(post: SocialPost) {
        if (post.audioUrl.isBlank()) return
        audioPlayer.playOrToggleUrl(
            url = post.audioUrl,
            trackId = "post_${post.docId}",
            title = post.audioTitle.ifBlank { post.sharedVoiceName.ifBlank { "Voice Post" } },
            subtitle = "@${post.authorUsername}"
        )
    }

    fun seekAudio(fraction: Float) {
        audioPlayer.seekToFraction(fraction)
    }

    override fun onCleared() {
        super.onCleared()
        audioPlayer.stop()
    }
}
