package com.example

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.core.UiState
import com.example.domain.model.AudioGenerationRecord
import com.example.domain.model.CapturedVoiceSample
import com.example.domain.model.CustomVoiceRecord
import com.example.domain.model.LibraryFilter
import com.example.domain.model.LibrarySort
import com.example.domain.model.PublicCreatorProfile
import com.example.domain.model.SavedVoiceRecord
import com.example.domain.model.UserPrivacySettings
import com.example.domain.model.UserPrivateProfile
import com.example.domain.model.VoiceProviderId
import com.example.domain.model.VoiceQualityReport
import com.example.domain.model.VoiceSampleSourceType
import com.example.service.voice.AudioPlaybackState
import com.example.service.voice.GeminiAiVoiceProvider
import com.example.service.voice.RecordingLiveMeter
import com.example.ui.auth.AuthUiState
import com.example.ui.auth.EmailVerificationScreen
import com.example.ui.auth.LoginScreen
import com.example.ui.auth.OnboardingScreen
import com.example.ui.auth.RegistrationScreen
import com.example.ui.cloning.AudioVideoUploadScreen
import com.example.ui.cloning.VoiceCloningScreen
import com.example.ui.cloning.VoiceCloningUiState
import com.example.ui.library.PersonalLibraryScreen
import com.example.ui.main.HomeScreen
import com.example.ui.profile.AboutScreen
import com.example.ui.profile.PrivacySecurityScreen
import com.example.ui.profile.ProfileMutationState
import com.example.ui.profile.ProfileScreen
import com.example.ui.studio.StudioActiveClip
import com.example.ui.studio.StudioEditorUiState
import com.example.ui.studio.VoiceStudioScreen
import com.example.ui.theme.ChimexVoiceTheme
import com.example.ui.voices.VoicesScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleProfile = UserPrivateProfile(
        userId = "uid_test_1",
        fullName = "Ada Chimex",
        username = "ada_chimex",
        email = "ada@chimexvoice.com",
        bio = "Voice studio pioneer",
        preferredLanguage = "en-US",
        emailVerified = true,
        onboardingCompleted = true
    )

    private val samplePublic = PublicCreatorProfile(
        userId = "uid_test_1",
        fullName = "Ada Chimex",
        username = "ada_chimex",
        bio = "Voice studio pioneer",
        verified = false,
        followersCount = 12L,
        followingCount = 4L,
        voicesCount = 0L
    )

    @Test
    fun `app branding and copyright strings match Chimex Voice spec`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Chimex Voice", context.getString(R.string.app_name))
        assertEquals("ChimexCMB", context.getString(R.string.brand_creator))
        assertEquals("© 2026 ChimexCMB. All rights reserved.", context.getString(R.string.brand_copyright))
    }

    @Test
    fun `onboarding skip triggers completion callback`() {
        var finished = false
        composeTestRule.setContent {
            ChimexVoiceTheme {
                OnboardingScreen(onFinished = { finished = true })
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("onboarding_skip_button").assertIsDisplayed().performClick()
        assertTrue(finished)
    }

    @Test
    fun `login screen displays Google Sign-In and email auth actions`() {
        var googleClicked = false
        var registerClicked = false
        var recoveryClicked = false

        composeTestRule.setContent {
            ChimexVoiceTheme {
                LoginScreen(
                    uiState = AuthUiState(isEmailBackendConfigured = false),
                    onGoogleSignIn = { googleClicked = true },
                    onEmailSignIn = { _, _ -> },
                    onNavigateToRegister = { registerClicked = true },
                    onNavigateToRecovery = { recoveryClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("google_signin_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(googleClicked)

        composeTestRule.onNodeWithTag("forgot_password_button").performScrollTo().performClick()
        assertTrue(recoveryClicked)

        composeTestRule.onNodeWithTag("create_account_button").performScrollTo().performClick()
        assertTrue(registerClicked)
    }

    @Test
    fun `registration screen renders required controls`() {
        composeTestRule.setContent {
            ChimexVoiceTheme {
                RegistrationScreen(
                    uiState = AuthUiState(),
                    onAvatarSelected = {},
                    onSubmitRegistration = { _, _, _, _, _ -> },
                    onGoogleSignIn = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("register_fullname_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("register_username_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("register_email_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("register_submit_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `email otp verification screen displays 6-digit input and resend control`() {
        composeTestRule.setContent {
            ChimexVoiceTheme {
                EmailVerificationScreen(
                    uiState = AuthUiState(pendingOtpEmail = "creator@chimexvoice.com", resendSecondsRemaining = 45),
                    onVerifyOtp = {},
                    onResendOtp = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("otp_code_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("verify_otp_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Resend code in 45s").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `home screen renders personalized greeting and quick actions`() {
        composeTestRule.setContent {
            ChimexVoiceTheme {
                HomeScreen(
                    profile = sampleProfile,
                    libraryClipsCount = 3,
                    onOpenStudioTab = {},
                    onOpenLibrary = {},
                    onOpenEditProfile = {},
                    onOpenPrivacy = {},
                    onOpenSettings = {},
                    bottomPadding = PaddingValues(0.dp)
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Welcome, Ada").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_open_studio_cta").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_quick_library").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_quick_profile").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `profile screen renders creator details and menu rows`() {
        composeTestRule.setContent {
            ChimexVoiceTheme {
                ProfileScreen(
                    privateProfile = sampleProfile,
                    publicProfile = samplePublic,
                    onEditProfile = {},
                    onOpenLibrary = {},
                    onOpenSettings = {},
                    onOpenPrivacy = {},
                    onOpenAbout = {},
                    onSignOut = {},
                    bottomPadding = PaddingValues(0.dp)
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("@ada_chimex").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_library_row").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_settings_row").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `privacy screen renders private account control`() {
        composeTestRule.setContent {
            ChimexVoiceTheme {
                PrivacySecurityScreen(
                    settingsState = UiState.Success(UserPrivacySettings(userId = "uid_test_1")),
                    mutationState = ProfileMutationState(),
                    onUpdateSettings = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("privacy_private_account_switch").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `about screen displays ChimexCMB attribution`() {
        composeTestRule.setContent {
            ChimexVoiceTheme {
                AboutScreen(onBack = {})
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Created by ChimexCMB").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `voice studio screen renders controls and active audio player card`() {
        var generateClicked = false
        val activeClip = StudioActiveClip(
            generationId = "gen_ui_1",
            title = "Studio Welcome Clip",
            voiceName = "Kore",
            providerId = VoiceProviderId.GEMINI_AI_LOGIC,
            languageCode = "en-US",
            durationMs = 4200L,
            fileName = "chimex_gen_ui_1.mp3",
            fileSizeBytes = 64_000L,
            waveformPeaks = listOf(0.25f, 0.65f, 0.85f, 0.40f)
        )

        composeTestRule.setContent {
            ChimexVoiceTheme {
                VoiceStudioScreen(
                    editorState = StudioEditorUiState(
                        scriptText = "Welcome to Chimex Voice Studio.",
                        activeClip = activeClip
                    ),
                    playbackState = AudioPlaybackState(activeTrackId = "gen_ui_1", durationMs = 4200L),
                    onSelectProvider = {},
                    onScriptChange = {},
                    onAppendTag = {},
                    onSelectVoice = {},
                    onSelectLanguage = {},
                    onStyleChange = {},
                    onSpeedChange = {},
                    onPitchChange = {},
                    onPreviewVoice = {},
                    onGenerateSpeech = { generateClicked = true },
                    onCancelSynthesis = {},
                    onPlayPauseActive = {},
                    onSeekAudio = {},
                    onToggleFavorite = { _, _ -> },
                    onDownloadMp3 = { _, _, _ -> },
                    onShareAudio = { _, _ -> },
                    onOpenVoicesTab = {},
                    onOpenLibrary = {},
                    onDismissMessages = {},
                    bottomPadding = PaddingValues(0.dp)
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("studio_open_library_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("studio_script_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("studio_generate_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(generateClicked)
        composeTestRule.onNodeWithTag("studio_audio_player_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `voices screen renders real Gemini voices catalog and discovery controls`() {
        val sampleSaved = listOf(
            SavedVoiceRecord(
                docId = "gemini_kore",
                userId = "uid_test_1",
                voiceId = "Kore",
                providerId = VoiceProviderId.GEMINI_AI_LOGIC.id,
                name = "Kore",
                languageCode = "en-US",
                accent = "Multilingual",
                toneLabel = "Firm & Crisp • Female"
            )
        )

        val sampleCustomVoices = listOf(
            CustomVoiceRecord(
                docId = "custom_1",
                userId = "uid_test_1",
                name = "Chimex Studio Host",
                sourceType = VoiceSampleSourceType.MICROPHONE.id,
                baseVoiceId = "Kore",
                languageCode = "en-US",
                accent = "Warm West African English",
                gender = "Male",
                vocalTimbre = "Warm & Confident Baritone",
                stylePrompt = "Warm, grounded studio cadence",
                sampleFileName = "sample_custom_1.mp3",
                sampleDurationMs = 9_200L,
                qualityScore = 91,
                qualityLabel = "Excellent",
                snrDb = 24.0,
                consentAttested = true
            )
        )

        composeTestRule.setContent {
            ChimexVoiceTheme {
                VoicesScreen(
                    editorState = StudioEditorUiState(geminiVoices = GeminiAiVoiceProvider.GeminiPrebuiltVoices),
                    savedVoicesState = UiState.Success(sampleSaved),
                    customVoicesState = UiState.Success(sampleCustomVoices),
                    playbackState = AudioPlaybackState(),
                    onPreviewVoice = {},
                    onToggleSaveVoice = { _, _ -> },
                    onRemoveSavedVoice = {},
                    onUseVoiceInStudio = {},
                    onRefreshDeviceVoices = {},
                    bottomPadding = PaddingValues(0.dp)
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voices_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_card_gemini_kore").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voices_tab_my_voices").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Authorized Voice Cloning").assertIsDisplayed()
        composeTestRule.onNodeWithTag("custom_voice_card_custom_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("custom_voice_rename_custom_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("custom_voice_delete_custom_1").assertIsDisplayed()
    }

    @Test
    fun `personal library screen renders saved recordings and filters`() {
        val sampleGenerations = listOf(
            AudioGenerationRecord(
                docId = "gen_101",
                userId = "uid_test_1",
                title = "Podcast Intro",
                text = "Welcome to our creator showcase on Chimex Voice.",
                providerId = VoiceProviderId.GEMINI_AI_LOGIC.id,
                voiceId = "Puck",
                voiceName = "Puck",
                languageCode = "en-US",
                durationMs = 5400L,
                format = "mp3",
                fileName = "chimex_gen_101.mp3",
                fileSizeBytes = 82_000L,
                favorite = true,
                downloaded = false
            )
        )

        composeTestRule.setContent {
            ChimexVoiceTheme {
                PersonalLibraryScreen(
                    generationsState = UiState.Success(sampleGenerations),
                    savedVoicesState = UiState.Success(emptyList()),
                    playbackState = AudioPlaybackState(),
                    searchQuery = "",
                    activeFilter = LibraryFilter.ALL,
                    activeSort = LibrarySort.NEWEST,
                    statusMessage = null,
                    errorMessage = null,
                    onSearchChange = {},
                    onFilterChange = {},
                    onSortChange = {},
                    onPlayOrToggle = {},
                    onSeekAudio = {},
                    onToggleFavorite = {},
                    onDownloadMp3 = {},
                    onShareAudio = {},
                    onRenameGeneration = { _, _ -> },
                    onDeleteGeneration = {},
                    onRemoveSavedVoice = {},
                    onOpenStudio = {},
                    onDismissMessages = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("library_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("library_card_gen_101").assertIsDisplayed()
        composeTestRule.onNodeWithTag("library_download_gen_101").assertIsDisplayed()
    }

    @Test
    fun `voice cloning screen gates mic capture on consent and renders quality card`() {
        val sampleQuality = VoiceQualityReport(
            durationMs = 8_500L,
            rmsDbfs = -19.0,
            peakDbfs = -3.0,
            clippedSamplePercent = 0.0,
            snrDb = 22.0,
            silencePercent = 12.0,
            qualityScore = 92,
            qualityLabel = "Excellent",
            isAcceptable = true,
            recommendations = listOf("Clean studio speech level (-19 dBFS, SNR 22 dB).")
        )
        val capturedSample = CapturedVoiceSample(
            sampleId = "sample_test_1",
            sourceType = VoiceSampleSourceType.MICROPHONE,
            sourceDisplayName = "Studio Mic Sample",
            sampleRateHz = 24_000,
            channels = 1,
            bitsPerSample = 16,
            pcmBytes = ByteArray(16),
            mp3FileName = "sample_test_1.mp3",
            mp3SizeBytes = 64_000L,
            durationMs = 8_500L,
            waveformPeaks = listOf(0.3f, 0.7f, 0.5f, 0.8f),
            quality = sampleQuality
        )

        // 1. Without consent, recording & creation controls must be disabled
        composeTestRule.setContent {
            ChimexVoiceTheme {
                VoiceCloningScreen(
                    uiState = VoiceCloningUiState(
                        ownsVoiceOrAuthorized = false,
                        pledgesNoImpersonation = false,
                        capturedSample = capturedSample
                    ),
                    meter = RecordingLiveMeter(),
                    playbackState = AudioPlaybackState(),
                    onVoiceNameChange = {},
                    onSelectLanguage = {},
                    onOwnsVoiceChange = {},
                    onNoImpersonationChange = {},
                    onStartRecording = {},
                    onStopRecording = {},
                    onMicPermissionDenied = {},
                    onOpenMediaUpload = {},
                    onToggleSamplePlayback = {},
                    onSeekSample = {},
                    onDiscardSample = {},
                    onAnalyzeAndCreate = {},
                    onUseCreatedVoiceInStudio = {},
                    onDismissMessages = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("cloning_start_record_button").performScrollTo().assertIsNotEnabled()
        composeTestRule.onNodeWithTag("cloning_create_profile_button").performScrollTo().assertIsNotEnabled()
        composeTestRule.onNodeWithTag("cloning_quality_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `audio video upload screen renders zero-permission pickers when consent verified`() {
        composeTestRule.setContent {
            ChimexVoiceTheme {
                AudioVideoUploadScreen(
                    uiState = VoiceCloningUiState(
                        ownsVoiceOrAuthorized = true,
                        pledgesNoImpersonation = true
                    ),
                    playbackState = AudioPlaybackState(),
                    onMediaPicked = { _, _ -> },
                    onToggleSamplePlayback = {},
                    onSeekSample = {},
                    onDiscardSample = {},
                    onDismissMessages = {},
                    onContinueToCloning = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("upload_pick_video_button").performScrollTo().assertIsEnabled().assertIsDisplayed()
        composeTestRule.onNodeWithTag("upload_pick_audio_button").performScrollTo().assertIsEnabled().assertIsDisplayed()
    }
}
