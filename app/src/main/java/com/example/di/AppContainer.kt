package com.example.di

import android.content.Context
import com.example.R
import com.example.data.local.PreferencesDataStore
import com.example.data.repository.AuthRepository
import com.example.data.repository.CallsRepository
import com.example.data.repository.ChannelsRepository
import com.example.data.repository.MessagingRepository
import com.example.data.repository.ModerationAndSafetyRepository
import com.example.data.repository.SocialRepository
import com.example.data.repository.UserProfileRepository
import com.example.data.repository.VoiceLibraryRepository
import com.example.domain.model.VoiceProviderId
import com.example.domain.voice.AiVoiceProvider
import com.example.service.monetization.MonetizationManager
import com.example.service.notifications.ChimexNotificationHelper
import com.example.service.storage.FirebaseMediaStorageService
import com.example.service.voice.AndroidDeviceTtsProvider
import com.example.service.voice.ChimexAudioPlayer
import com.example.service.voice.GeminiAiVoiceProvider
import com.example.service.voice.VoiceCloningAnalyzer
import com.example.service.voice.VoiceSampleRecorder
import com.example.service.webrtc.ChimexWebRtcManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.storage

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val databaseId: String by lazy {
        appContext.getString(R.string.firestore_database_id)
    }

    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(databaseId)
    }

    val preferencesDataStore: PreferencesDataStore by lazy {
        PreferencesDataStore(appContext)
    }

    val authRepository: AuthRepository by lazy {
        AuthRepository(Firebase.auth)
    }

    val userProfileRepository: UserProfileRepository by lazy {
        UserProfileRepository(firestore, Firebase.auth)
    }

    val storageService: FirebaseMediaStorageService by lazy {
        FirebaseMediaStorageService(appContext, Firebase.storage, Firebase.auth)
    }

    val notificationHelper: ChimexNotificationHelper by lazy {
        ChimexNotificationHelper(appContext, firestore, Firebase.auth)
    }

    val geminiAiVoiceProvider: GeminiAiVoiceProvider by lazy {
        GeminiAiVoiceProvider()
    }

    val androidDeviceTtsProvider: AndroidDeviceTtsProvider by lazy {
        AndroidDeviceTtsProvider(appContext)
    }

    val voiceProviders: Map<VoiceProviderId, AiVoiceProvider> by lazy {
        mapOf(
            VoiceProviderId.GEMINI_AI_LOGIC to geminiAiVoiceProvider,
            VoiceProviderId.ANDROID_TTS to androidDeviceTtsProvider
        )
    }

    val voiceLibraryRepository: VoiceLibraryRepository by lazy {
        VoiceLibraryRepository(appContext, firestore, Firebase.auth)
    }

    val voiceCloningAnalyzer: VoiceCloningAnalyzer by lazy {
        VoiceCloningAnalyzer()
    }

    val socialRepository: SocialRepository by lazy {
        SocialRepository(firestore, Firebase.auth, storageService, notificationHelper)
    }

    val messagingRepository: MessagingRepository by lazy {
        MessagingRepository(firestore, Firebase.auth, storageService, notificationHelper)
    }

    val callsRepository: CallsRepository by lazy {
        CallsRepository(firestore, Firebase.auth, notificationHelper)
    }

    val channelsRepository: ChannelsRepository by lazy {
        ChannelsRepository(firestore, Firebase.auth, storageService, notificationHelper)
    }

    val moderationAndSafetyRepository: ModerationAndSafetyRepository by lazy {
        ModerationAndSafetyRepository(firestore, Firebase.auth)
    }

    val monetizationManager: MonetizationManager by lazy {
        MonetizationManager(appContext, firestore, Firebase.auth)
    }

    fun createWebRtcManager(): ChimexWebRtcManager =
        ChimexWebRtcManager(appContext, callsRepository)

    fun createAudioPlayer(): ChimexAudioPlayer = ChimexAudioPlayer()

    fun createVoiceSampleRecorder(): VoiceSampleRecorder = VoiceSampleRecorder()
}
