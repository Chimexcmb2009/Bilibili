package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserPrivateProfile(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val fullName: String = "",
    val username: String = "",
    val email: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val preferredLanguage: String = "en-US",
    val emailVerified: Boolean = false,
    val onboardingCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicCreatorProfile(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val fullName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val verified: Boolean = false,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val voicesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserPrivacySettings(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val privateAccount: Boolean = true,
    val allowStrangerMessages: Boolean = false,
    val friendsOnlyCalls: Boolean = true,
    val personalizedAdsEligible: Boolean = false,
    val themeMode: String = "system",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class PhaseState(val label: String) {
    COMPLETED("Active"),
    PLANNED("Scheduled")
}

data class RoadmapPhase(
    val number: Int,
    val title: String,
    val subtitle: String,
    val status: PhaseState
)

val ChimexRoadmap: List<RoadmapPhase> = listOf(
    RoadmapPhase(1, "Foundation & Identity", "Design system, Firebase Auth, Google Sign-In, Email OTP backend, Firestore profiles", PhaseState.COMPLETED),
    RoadmapPhase(2, "AI Voice Studio", "Multi-provider TTS, language/accent controls, waveform player, MP3 export, library", PhaseState.COMPLETED),
    RoadmapPhase(3, "Authorized Voice Cloning", "Mic capture, video audio extraction, consent verification, custom voice models", PhaseState.COMPLETED),
    RoadmapPhase(4, "Social Voice Network", "Audio posts, creator feeds, followers, friends, likes, comments, moderation", PhaseState.PLANNED),
    RoadmapPhase(5, "Messaging & WebRTC Calls", "Encrypted chats, voice notes, group rooms, channels, WebRTC audio/video calls", PhaseState.PLANNED),
    RoadmapPhase(6, "Finalization & Scale", "FCM push notifications, age-safe AdMob layer, release hardening", PhaseState.PLANNED)
)
