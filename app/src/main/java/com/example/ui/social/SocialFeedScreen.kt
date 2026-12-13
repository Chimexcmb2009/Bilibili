package com.example.ui.social

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.domain.model.AudioGenerationRecord
import com.example.domain.model.CreatorDirectoryEntry
import com.example.domain.model.CustomVoiceRecord
import com.example.domain.model.FriendRequestRecord
import com.example.domain.model.PostComment
import com.example.domain.model.SocialPost
import com.example.domain.model.UserPrivateProfile
import com.example.service.monetization.MonetizationManager
import com.example.service.voice.AudioPlaybackState
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.GlassTextField
import com.example.ui.monetization.AdMobBannerSlot
import com.example.ui.profile.AvatarDisplay

@Composable
fun SocialFeedSection(
    profile: UserPrivateProfile,
    uiState: SocialUiState,
    posts: List<SocialPost>,
    likedPostIds: Set<String>,
    creators: List<CreatorDirectoryEntry>,
    followingUids: Set<String>,
    friendUids: Set<String>,
    incomingFriendRequests: List<FriendRequestRecord>,
    outgoingRequestReceiverUids: Set<String>,
    comments: List<PostComment>,
    playbackState: AudioPlaybackState,
    generations: List<AudioGenerationRecord>,
    customVoices: List<CustomVoiceRecord>,
    allowVoiceSharing: Boolean,
    isAdFreePlan: Boolean,
    personalizedAdsAllowed: Boolean,
    monetizationManager: MonetizationManager?,
    onSelectFilter: (FeedFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenComments: (SocialPost?) -> Unit,
    onOpenCreatorProfile: (CreatorDirectoryEntry?) -> Unit,
    onPublishPost: (
        text: String,
        visibility: String,
        imageUri: android.net.Uri?,
        audioUri: android.net.Uri?,
        generation: AudioGenerationRecord?,
        sharedVoice: CustomVoiceRecord?
    ) -> Unit,
    onToggleLike: (SocialPost) -> Unit,
    onSubmitComment: (SocialPost, String, PostComment?) -> Unit,
    onRepost: (SocialPost) -> Unit,
    onDeletePost: (String) -> Unit,
    onPlayPostAudio: (SocialPost) -> Unit,
    onTrySharedVoice: (SocialPost) -> Unit,
    onToggleFollow: (String) -> Unit,
    onSendFriendRequest: (CreatorDirectoryEntry) -> Unit,
    onRespondFriendRequest: (FriendRequestRecord, Boolean) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onStartChatWithCreator: (CreatorDirectoryEntry, Boolean) -> Unit,
    onStartCallWithCreator: (CreatorDirectoryEntry, Boolean, Boolean) -> Unit,
    onBlockCreator: (CreatorDirectoryEntry) -> Unit,
    onReportContent: (String, String, String) -> Unit,
    onDismissMessages: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    var showCreatePostDialog by remember { mutableStateOf(false) }

    val callPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    if (showCreatePostDialog) {
        CreatePostDialog(
            generations = generations,
            customVoices = customVoices,
            allowVoiceSharing = allowVoiceSharing,
            isPublishing = uiState.isPublishing,
            onPublish = { text, visibility, img, aud, gen, voice ->
                onPublishPost(text, visibility, img, aud, gen, voice)
                showCreatePostDialog = false
            },
            onDismiss = { showCreatePostDialog = false }
        )
    }

    uiState.selectedPostForComments?.let { post ->
        PostCommentsDialog(
            post = post,
            comments = comments,
            onSubmitComment = { txt, replyTo -> onSubmitComment(post, txt, replyTo) },
            onDismiss = { onOpenComments(null) }
        )
    }

    uiState.selectedCreatorForProfile?.let { creator ->
        val isFriend = creator.userId in friendUids
        CreatorProfileDialog(
            creator = creator,
            isFollowing = creator.userId in followingUids,
            isFriend = isFriend,
            hasPendingRequest = creator.userId in outgoingRequestReceiverUids,
            onToggleFollow = { onToggleFollow(creator.userId) },
            onSendFriendRequest = { onSendFriendRequest(creator) },
            onRemoveFriend = { onRemoveFriend(creator.userId) },
            onStartChat = {
                onOpenCreatorProfile(null)
                onStartChatWithCreator(creator, isFriend)
            },
            onStartAudioCall = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    onOpenCreatorProfile(null)
                    onStartCallWithCreator(creator, false, isFriend)
                } else {
                    callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                }
            },
            onStartVideoCall = {
                val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (hasAudio && hasCam) {
                    onOpenCreatorProfile(null)
                    onStartCallWithCreator(creator, true, isFriend)
                } else {
                    callPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                }
            },
            onBlockUser = { onBlockCreator(creator) },
            onReportUser = { reason -> onReportContent("user", creator.userId, reason) },
            onDismiss = { onOpenCreatorProfile(null) }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        uiState.statusMessage?.let { msg ->
            GlassStatusBanner(
                title = "Feed",
                message = msg,
                icon = Icons.Rounded.CheckCircle,
                accentColor = MaterialTheme.colorScheme.tertiary,
                actionLabel = "Dismiss",
                onActionClick = onDismissMessages
            )
        }
        uiState.errorMessage?.let { err ->
            GlassStatusBanner(
                title = "Social Error",
                message = err,
                icon = Icons.Rounded.ErrorOutline,
                accentColor = MaterialTheme.colorScheme.error,
                actionLabel = "Dismiss",
                onActionClick = onDismissMessages
            )
        }

        // Friend Requests Banner
        if (incomingFriendRequests.isNotEmpty()) {
            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Friend Requests (${incomingFriendRequests.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    incomingFriendRequests.forEach { req ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(req.senderName, style = MaterialTheme.typography.labelLarge)
                                Text("@${req.senderUsername}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = { onRespondFriendRequest(req, true) },
                                    modifier = Modifier.size(48.dp).testTag("accept_friend_${req.docId}")
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Accept", tint = MaterialTheme.colorScheme.tertiary)
                                }
                                IconButton(
                                    onClick = { onRespondFriendRequest(req, false) },
                                    modifier = Modifier.size(48.dp).testTag("decline_friend_${req.docId}")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Decline", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Creator Discovery Strip
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Discover Creators", style = MaterialTheme.typography.titleMedium)
                    Text("${friendUids.size} friends • ${followingUids.size} following", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                GlassTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    label = "Search creators by name or @handle",
                    leadingIcon = Icons.Rounded.Search,
                    testTag = "creator_search_input"
                )
                if (creators.isEmpty()) {
                    Text(
                        "No creators matched your search yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        creators.take(15).forEach { creator ->
                            GlassCard(
                                onClick = { onOpenCreatorProfile(creator) },
                                modifier = Modifier
                                    .width(140.dp)
                                    .testTag("creator_card_${creator.userId}"),
                                contentPadding = PaddingValues(10.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    AvatarDisplay(avatarUrl = creator.avatarUrl, sizeDp = 42)
                                    Text(creator.fullName, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                    Text("@${creator.username}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Feed Controls & Create Post
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Voice Social Feed", style = MaterialTheme.typography.titleLarge)
            GlassPrimaryButton(
                text = "Post",
                onClick = { showCreatePostDialog = true },
                leadingIcon = Icons.Rounded.Add,
                modifier = Modifier.widthIn(min = 104.dp),
                testTag = "create_post_button"
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FeedFilter.entries.forEach { filter ->
                FilterChip(
                    selected = uiState.activeFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("feed_filter_${filter.name.lowercase()}")
                )
            }
        }

        if (!isAdFreePlan) {
            AdMobBannerSlot(
                isAdFreePlan = isAdFreePlan,
                personalizedAllowed = personalizedAdsAllowed,
                monetizationManager = monetizationManager
            )
        }

        if (posts.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("No posts in this feed yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Publish your first text, image, AI voice recording, or custom voice showcase to start building the community.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            posts.forEach { post ->
                val isLiked = post.docId in likedPostIds
                val isMine = post.authorUid == profile.userId
                val isTrackPlaying = playbackState.activeTrackId == "post_${post.docId}" && playbackState.playing

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("social_post_${post.docId}"),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (post.repostOfPostId.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "Reposted from ${post.repostOfAuthorName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        if (!isMine) {
                                            creators.firstOrNull { it.userId == post.authorUid }?.let(onOpenCreatorProfile)
                                        }
                                    }
                            ) {
                                AvatarDisplay(avatarUrl = post.authorAvatarUrl, sizeDp = 40)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(post.authorName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "@${post.authorUsername} • ${post.visibility}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isMine) {
                                IconButton(
                                    onClick = { onDeletePost(post.docId) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete post")
                                }
                            } else {
                                IconButton(
                                    onClick = { onReportContent("post", post.docId, "Inappropriate content") },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Flag, contentDescription = "Report post")
                                }
                            }
                        }

                        if (post.text.isNotBlank()) {
                            Text(post.text, style = MaterialTheme.typography.bodyMedium)
                        }

                        if (post.imageUrl.isNotBlank()) {
                            AsyncImage(
                                model = post.imageUrl,
                                contentDescription = "Post image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }

                        if (post.sharedVoiceName.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text("Shared Voice: ${post.sharedVoiceName}", style = MaterialTheme.typography.labelLarge)
                                        Text(post.sharedVoiceLanguage, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                TextButton(onClick = { onTrySharedVoice(post) }) {
                                    Text("Use in Studio")
                                }
                            }
                        }

                        if (post.audioUrl.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onPlayPostAudio(post) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                            .testTag("play_post_audio_${post.docId}")
                                    ) {
                                        Icon(
                                            if (isTrackPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = "Play audio",
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(post.audioTitle.ifBlank { "Voice Audio" }, style = MaterialTheme.typography.labelLarge)
                                        val sec = (post.audioDurationMs / 1000L).coerceAtLeast(1L)
                                        Text("${sec}s clip", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (playbackState.activeTrackId == "post_${post.docId}") {
                                    LinearProgressIndicator(
                                        progress = { playbackState.progress },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { onToggleLike(post) },
                                modifier = Modifier.testTag("like_post_${post.docId}")
                            ) {
                                Icon(
                                    if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "Like",
                                    tint = if (isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("${post.likesCount}")
                            }

                            TextButton(
                                onClick = { onOpenComments(post) },
                                modifier = Modifier.testTag("comments_post_${post.docId}")
                            ) {
                                Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = "Comments", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("${post.commentsCount}")
                            }

                            TextButton(
                                onClick = { onRepost(post) },
                                modifier = Modifier.testTag("repost_post_${post.docId}")
                            ) {
                                Icon(Icons.Rounded.Repeat, contentDescription = "Repost", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("${post.repostsCount}")
                            }
                        }
                    }
                }
            }
        }
    }
}
