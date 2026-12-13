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

data class ExtendedCreatorPrivacy(
    val allowVoiceSharing: Boolean = true,
    val showOnlineStatus: Boolean = true,
    val ageConfirmed13Plus: Boolean = false,
    val ageConfirmed18Plus: Boolean = false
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
    RoadmapPhase(
        1,
        "Foundation & Identity",
        "Glass design system, Firebase Auth, Google Sign-In, Email OTP backend, Firestore profiles",
        PhaseState.COMPLETED
    ),
    RoadmapPhase(
        2,
        "AI Voice Studio",
        "Multi-provider TTS, 130+ language/accent controls, waveform player, MP3 export, library",
        PhaseState.COMPLETED
    ),
    RoadmapPhase(
        3,
        "Authorized Voice Cloning",
        "Mic capture, audio/video extraction, consent verification, custom voice models",
        PhaseState.COMPLETED
    ),
    RoadmapPhase(
        4,
        "Complete Chimex Voice Platform",
        "Social network, 1:1 & group messaging, WebRTC audio/video calls, channels, FCM notifications, safety & AdMob monetization",
        PhaseState.COMPLETED
    )
)
