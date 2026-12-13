package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CreatorDirectoryEntry(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val fullName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val verified: Boolean = false,
    val privateAccount: Boolean = true,
    val allowVoiceSharing: Boolean = true,
    val ageConfirmed: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocialPost(
    @DocumentId val docId: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatarUrl: String = "",
    val postType: String = "text", // text, image, audio, voice_share, repost
    val visibility: String = "public", // public, followers, friends, private
    val text: String = "",
    val imageUrl: String = "",
    val audioUrl: String = "",
    val audioTitle: String = "",
    val audioDurationMs: Long = 0L,
    val sharedVoiceId: String = "",
    val sharedVoiceName: String = "",
    val sharedVoiceLanguage: String = "",
    val repostOfPostId: String = "",
    val repostOfAuthorName: String = "",
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val repostsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val docId: String = "",
    val postId: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val text: String = "",
    val parentCommentId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowRelation(
    @DocumentId val docId: String = "",
    val followerUid: String = "",
    val targetUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequestRecord(
    @DocumentId val docId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderUsername: String = "",
    val receiverUid: String = "",
    val receiverName: String = "",
    val receiverUsername: String = "",
    val status: String = "pending", // pending, accepted, declined
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendPair(
    @DocumentId val docId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PresenceRecord(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val online: Boolean = false,
    val showOnlineStatus: Boolean = true,
    @ServerTimestamp val lastSeenAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val docId: String = "",
    val isGroup: Boolean = false,
    val name: String = "",
    val description: String = "",
    val avatarUrl: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val onlyAdminsCanMessage: Boolean = false,
    val onlyAdminsCanAddMembers: Boolean = false,
    val typingUids: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastMessageType: String = "text",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val docId: String = "",
    val chatId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val messageType: String = "text", // text, voice, image, audio
    val text: String = "",
    val mediaUrl: String = "",
    val audioDurationMs: Long = 0L,
    val reactions: Map<String, String> = emptyMap(), // uid -> emoji
    val readByUids: List<String> = emptyList(),
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val docId: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val calleeUid: String = "",
    val calleeName: String = "",
    val participantUids: List<String> = emptyList(),
    val callType: String = "audio", // audio, video
    val status: String = "ringing", // ringing, accepted, rejected, ended, missed
    val offerSdp: String = "",
    val answerSdp: String = "",
    val durationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val endedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateRecord(
    @DocumentId val docId: String = "",
    val senderUid: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = ""
)

@Keep
@IgnoreExtraProperties
data class CommunityChannel(
    @DocumentId val docId: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val name: String = "",
    val description: String = "",
    val avatarUrl: String = "",
    val isPrivate: Boolean = false,
    val adminUids: List<String> = emptyList(),
    val subscriberCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelMember(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val username: String = "",
    val role: String = "subscriber", // owner, admin, subscriber
    @ServerTimestamp val joinedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelPost(
    @DocumentId val docId: String = "",
    val channelId: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val title: String = "",
    val body: String = "",
    val isAnnouncement: Boolean = false,
    val audioUrl: String = "",
    val audioDurationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InAppNotification(
    @DocumentId val docId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val targetUid: String = "",
    val type: String = "like",
    val title: String = "",
    val body: String = "",
    val referenceId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AbuseReport(
    @DocumentId val docId: String = "",
    val reporterUid: String = "",
    val targetType: String = "user",
    val targetId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "submitted",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserBlockRecord(
    @DocumentId val docId: String = "",
    val blockerUid: String = "",
    val blockedUid: String = "",
    val blockedName: String = "",
    val blockedUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionRecord(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val planId: String = "free",
    val status: String = "active",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class SubscriptionPlan(
    val id: String,
    val title: String,
    val priceLabel: String,
    val summary: String,
    val adFree: Boolean
) {
    FREE(
        id = "free",
        title = "Chimex Free",
        priceLabel = "$0 / mo",
        summary = "Full AI Voice Studio, social feed, messaging, channels & WebRTC calls (ad-supported).",
        adFree = false
    ),
    CREATOR_PRO_MONTHLY(
        id = "creator_pro_monthly",
        title = "Creator Pro",
        priceLabel = "$9.99 / mo",
        summary = "Ad-free studio, priority cloud voice synthesis queue, extended channel broadcasts.",
        adFree = true
    ),
    STUDIO_ANNUAL(
        id = "studio_annual",
        title = "Studio Annual",
        priceLabel = "$89.99 / yr",
        summary = "Everything in Creator Pro + 2 months free and early access to voice models.",
        adFree = true
    )
}
