package com.example.di

import android.content.Context
import com.example.R
import com.example.data.local.PreferencesDataStore
import com.example.data.repository.AuthRepository
import com.example.data.repository.UserProfileRepository
import com.example.data.repository.VoiceLibraryRepository
import com.example.domain.model.VoiceProviderId
import com.example.domain.voice.AiVoiceProvider
import com.example.service.voice.AndroidDeviceTtsProvider
import com.example.service.voice.ChimexAudioPlayer
import com.example.service.voice.GeminiAiVoiceProvider
import com.example.service.voice.VoiceCloningAnalyzer
import com.example.service.voice.VoiceSampleRecorder
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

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

    fun createAudioPlayer(): ChimexAudioPlayer = ChimexAudioPlayer()

    fun createVoiceSampleRecorder(): VoiceSampleRecorder = VoiceSampleRecorder()
}
