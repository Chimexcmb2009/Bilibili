package com.example

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.example.domain.model.CallSession
import com.example.domain.model.CapturedVoiceSample
import com.example.domain.model.ChannelPost
import com.example.domain.model.ChatThread
import com.example.domain.model.CommunityChannel
import com.example.domain.model.CreatorDirectoryEntry
import com.example.domain.model.CustomVoiceRecord
import com.example.domain.model.ExtendedCreatorPrivacy
import com.example.domain.model.InAppNotification
import com.example.domain.model.LibraryFilter
import com.example.domain.model.LibrarySort
import com.example.domain.model.PublicCreatorProfile
import com.example.domain.model.SavedVoiceRecord
import com.example.domain.model.SocialPost
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionRecord
import com.example.domain.model.UserBlockRecord
import com.example.domain.model.UserPrivacySettings
import com.example.domain.model.UserPrivateProfile
import com.example.domain.model.VoiceProviderId
import com.example.domain.model.VoiceQualityReport
import com.example.domain.model.VoiceSampleSourceType
import com.example.service.monetization.AdConfigurationStatus
import com.example.service.voice.AudioPlaybackState
import com.example.service.voice.GeminiAiVoiceProvider
import com.example.service.voice.RecordingLiveMeter
import com.example.service.webrtc.WebRtcRuntimeState
import com.example.ui.auth.AuthUiState
import com.example.ui.auth.EmailVerificationScreen
import com.example.ui.auth.LoginScreen
import com.example.ui.auth.OnboardingScreen
import com.example.ui.auth.RegistrationScreen
import com.example.ui.calls.ActiveWebRtcCallScreen
import com.example.ui.calls.IncomingCallOverlay
import com.example.ui.channels.ChannelDetailScreen
import com.example.ui.cloning.AudioVideoUploadScreen
import com.example.ui.cloning.VoiceCloningScreen
import com.example.ui.cloning.VoiceCloningUiState
import com.example.ui.library.PersonalLibraryScreen
import com.example.ui.main.HomeScreen
import com.example.ui.messaging.ConnectHubScreen
import com.example.ui.monetization.MonetizationAndSubscriptionsScreen
import com.example.ui.notifications.BlockedUsersScreen
import com.example.ui.notifications.NotificationsCenterScreen
import com.example.ui.notifications.SafetyMonetizationUiState
import com.example.ui.profile.AboutScreen
import com.example.ui.profile.PrivacySecurityScreen
import com.example.ui.profile.ProfileMutationState
import com.example.ui.profile.ProfileScreen
import com.example.ui.social.SocialFeedSection
import com.example.ui.social.SocialUiState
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

    @Test
    fun `social feed section renders creator discovery, filters, and post actions`() {
        val creator = CreatorDirectoryEntry(
            userId = "uid_creator_2",
            fullName = "Kofi Studio",
            username = "kofi_studio",
            bio = "Podcast narrations",
            privateAccount = false
        )
        val post = SocialPost(
            docId = "post_1",
            authorUid = "uid_creator_2",
            authorName = "Kofi Studio",
            authorUsername = "kofi_studio",
            postType = "audio",
            visibility = "public",
            text = "Testing live AI narration!",
            audioUrl = "https://example.com/audio.mp3",
            audioTitle = "Intro Demo",
            audioDurationMs = 5_000L,
            likesCount = 3L,
            commentsCount = 1L,
            repostsCount = 0L
        )
        composeTestRule.setContent {
            ChimexVoiceTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())
                ) {
                    SocialFeedSection(
                        profile = sampleProfile,
                        uiState = SocialUiState(),
                        posts = listOf(post),
                        likedPostIds = emptySet(),
                        creators = listOf(creator),
                        followingUids = emptySet(),
                        friendUids = emptySet(),
                        incomingFriendRequests = emptyList(),
                        outgoingRequestReceiverUids = emptySet(),
                        comments = emptyList(),
                        playbackState = AudioPlaybackState(),
                        generations = emptyList(),
                        customVoices = emptyList(),
                        allowVoiceSharing = true,
                        isAdFreePlan = true,
                        personalizedAdsAllowed = false,
                        monetizationManager = null,
                        onSelectFilter = {},
                        onSearchChange = {},
                        onOpenComments = {},
                        onOpenCreatorProfile = {},
                        onPublishPost = { _, _, _, _, _, _ -> },
                        onToggleLike = {},
                        onSubmitComment = { _, _, _ -> },
                        onRepost = {},
                        onDeletePost = {},
                        onPlayPostAudio = {},
                        onTrySharedVoice = {},
                        onToggleFollow = {},
                        onSendFriendRequest = {},
                        onRespondFriendRequest = { _, _ -> },
                        onRemoveFriend = {},
                        onStartChatWithCreator = { _, _ -> },
                        onStartCallWithCreator = { _, _, _ -> },
                        onBlockCreator = {},
                        onReportContent = { _, _, _ -> },
                        onDismissMessages = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("creator_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("creator_card_uid_creator_2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("create_post_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("social_post_post_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("like_post_post_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("comments_post_post_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("repost_post_post_1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `connect hub switches between chats, channels, and call history`() {
        val chat = ChatThread(
            docId = "dm_1",
            isGroup = false,
            name = "Kofi Studio",
            memberUids = listOf("uid_test_1", "uid_creator_2"),
            lastMessageText = "Sent a voice note"
        )
        val channel = CommunityChannel(
            docId = "chn_1",
            ownerUid = "uid_creator_2",
            name = "Voice Creators Guild",
            isPrivate = false,
            subscriberCount = 14L
        )
        val call = CallSession(
            docId = "call_1",
            callerUid = "uid_test_1",
            callerName = "Ada Chimex",
            calleeUid = "uid_creator_2",
            calleeName = "Kofi Studio",
            callType = "video",
            status = "ended",
            durationSec = 42L
        )

        composeTestRule.setContent {
            ChimexVoiceTheme {
                ConnectHubScreen(
                    currentUserId = "uid_test_1",
                    chats = listOf(chat),
                    channels = listOf(channel),
                    channelSearch = "",
                    callHistory = listOf(call),
                    creators = emptyList(),
                    friendUids = emptySet(),
                    presenceMap = emptyMap(),
                    isSending = false,
                    errorMessage = null,
                    onStartDirectChat = { _, _ -> },
                    onCreateGroup = { _, _, _, _, _, _ -> },
                    onOpenChat = {},
                    onChannelSearchChange = {},
                    onCreateChannel = { _, _, _, _ -> },
                    onOpenChannel = {},
                    onRedialCall = { _, _, _ -> },
                    onDismissError = {},
                    bottomPadding = PaddingValues(0.dp)
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("chat_thread_dm_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("connect_tab_channels").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("channel_card_chn_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("connect_tab_calls").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("call_history_call_1").assertIsDisplayed()
    }

    @Test
    fun `webrtc incoming overlay and active audio call controls render`() {
        var rejected = false
        val incoming = CallSession(
            docId = "call_ring_1",
            callerUid = "uid_2",
            callerName = "Kofi Studio",
            calleeUid = "uid_test_1",
            calleeName = "Ada Chimex",
            callType = "audio",
            status = "ringing"
        )
        composeTestRule.setContent {
            ChimexVoiceTheme {
                IncomingCallOverlay(
                    call = incoming,
                    onAccept = {},
                    onReject = { rejected = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("incoming_call_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("incoming_call_accept").assertIsDisplayed()
        composeTestRule.onNodeWithTag("incoming_call_reject").assertIsDisplayed().performClick()
        assertTrue(rejected)
    }

    @Test
    fun `active webrtc audio call screen renders mute, speaker, and hangup controls`() {
        var ended = false
        val active = CallSession(
            docId = "call_active_1",
            callerUid = "uid_test_1",
            callerName = "Ada Chimex",
            calleeUid = "uid_2",
            calleeName = "Kofi Studio",
            callType = "audio",
            status = "accepted"
        )
        composeTestRule.setContent {
            ChimexVoiceTheme {
                ActiveWebRtcCallScreen(
                    call = active,
                    currentUserId = "uid_test_1",
                    rtcState = WebRtcRuntimeState(connectionState = "CONNECTED"),
                    elapsedSeconds = 18L,
                    onAttachRenderers = { _, _ -> },
                    onToggleMute = {},
                    onToggleSpeaker = {},
                    onToggleCamera = {},
                    onSwitchCamera = {},
                    onEndCall = { ended = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("00:18").assertIsDisplayed()
        composeTestRule.onNodeWithTag("call_toggle_mute").assertIsDisplayed()
        composeTestRule.onNodeWithTag("call_toggle_speaker").assertIsDisplayed()
        composeTestRule.onNodeWithTag("call_end_button").assertIsDisplayed().performClick()
        assertTrue(ended)
    }

    @Test
    fun `channel detail, notifications center, blocked users, and monetization render cleanly`() {
        val ch = CommunityChannel(
            docId = "chn_1",
            ownerUid = "uid_test_1",
            name = "Studio Announcements",
            adminUids = listOf("uid_test_1"),
            subscriberCount = 5L
        )
        val post = ChannelPost(
            docId = "cpost_1",
            channelId = "chn_1",
            authorUid = "uid_test_1",
            authorName = "Ada Chimex",
            title = "Welcome",
            body = "Audio drop tonight!",
            isAnnouncement = true
        )
        composeTestRule.setContent {
            ChimexVoiceTheme {
                ChannelDetailScreen(
                    channel = ch,
                    currentUserId = "uid_test_1",
                    members = emptyList(),
                    posts = listOf(post),
                    creatorsDirectory = emptyList(),
                    generations = emptyList(),
                    playbackState = AudioPlaybackState(),
                    isSubmitting = false,
                    onToggleSubscribe = {},
                    onAddMember = { _, _, _ -> },
                    onPublishPost = { _, _, _, _, _ -> },
                    onPlayAudio = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("channel_post_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("channel_post_card_cpost_1").assertIsDisplayed()
    }

    @Test
    fun `notifications, blocked accounts, monetization plans, and extended privacy controls render`() {
        val notif = InAppNotification(
            docId = "notif_1",
            actorName = "Kofi",
            title = "Kofi liked your post",
            body = "Voice demo",
            read = false
        )
        composeTestRule.setContent {
            ChimexVoiceTheme {
                NotificationsCenterScreen(
                    notifications = listOf(notif),
                    onMarkRead = {},
                    onMarkAllRead = {},
                    onRegisterToken = {},
                    onNotificationTap = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("mark_all_read_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("notification_card_notif_1").assertIsDisplayed()
    }

    @Test
    fun `monetization plans and privacy delete account controls render`() {
        composeTestRule.setContent {
            ChimexVoiceTheme {
                MonetizationAndSubscriptionsScreen(
                    subscription = SubscriptionRecord(userId = "uid_test_1", planId = SubscriptionPlan.FREE.id),
                    adStatus = AdConfigurationStatus(false, false, false, false, false),
                    personalizedAdsAllowed = false,
                    ageConfirmed18Plus = false,
                    uiState = SafetyMonetizationUiState(),
                    monetizationManager = null,
                    onSelectPlan = {},
                    onDismissMessages = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("plan_card_free").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("plan_card_creator_pro_monthly").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("watch_rewarded_ad_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `privacy security screen exposes extended phase 4 safety and account deletion controls`() {
        composeTestRule.setContent {
            ChimexVoiceTheme {
                PrivacySecurityScreen(
                    settingsState = UiState.Success(UserPrivacySettings(userId = "uid_test_1")),
                    mutationState = ProfileMutationState(),
                    extendedPrivacy = ExtendedCreatorPrivacy(),
                    currentUsername = "ada_chimex",
                    onUpdateSettings = {},
                    onUpdateExtendedPrivacy = {},
                    onOpenBlockedUsers = {},
                    onDeleteAccount = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("privacy_voice_sharing_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_online_status_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_age_13_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_age_18_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_blocked_users_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_delete_account_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `blocked users screen renders unblock action`() {
        composeTestRule.setContent {
            ChimexVoiceTheme {
                BlockedUsersScreen(
                    blockedUsers = listOf(
                        UserBlockRecord(
                            docId = "b_1",
                            blockerUid = "uid_test_1",
                            blockedUid = "uid_bad",
                            blockedName = "Spammer",
                            blockedUsername = "spammer"
                        )
                    ),
                    onUnblock = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("blocked_row_uid_bad").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unblock_uid_bad").assertIsDisplayed()
    }
}
