package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.core.UiState
import com.example.data.repository.authStateFlow
import com.example.data.repository.findActivity
import com.example.di.AppContainer
import com.example.domain.model.ExtendedCreatorPrivacy
import com.example.domain.model.PublicCreatorProfile
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.UserPrivacySettings
import com.example.domain.model.UserPrivateProfile
import com.example.ui.auth.AuthViewModel
import com.example.ui.auth.ChimexSplashScreen
import com.example.ui.auth.EmailVerificationScreen
import com.example.ui.auth.LoginScreen
import com.example.ui.auth.OnboardingScreen
import com.example.ui.auth.PasswordRecoveryScreen
import com.example.ui.auth.RegistrationScreen
import com.example.ui.calls.ActiveWebRtcCallScreen
import com.example.ui.calls.CallsViewModel
import com.example.ui.calls.IncomingCallOverlay
import com.example.ui.channels.ChannelDetailScreen
import com.example.ui.channels.ChannelsViewModel
import com.example.ui.cloning.AudioVideoUploadScreen
import com.example.ui.cloning.VoiceCloningScreen
import com.example.ui.cloning.VoiceCloningViewModel
import com.example.ui.components.ChimexAmbientBackground
import com.example.ui.components.ChimexFloatingNavBar
import com.example.ui.components.ChimexNavigationRail
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.NavDestinationItem
import com.example.ui.library.PersonalLibraryScreen
import com.example.ui.main.HomeScreen
import com.example.ui.messaging.ChatDetailScreen
import com.example.ui.messaging.ConnectHubScreen
import com.example.ui.messaging.MessagingViewModel
import com.example.ui.monetization.MonetizationAndSubscriptionsScreen
import com.example.ui.notifications.BlockedUsersScreen
import com.example.ui.notifications.NotificationsAndSafetyViewModel
import com.example.ui.notifications.NotificationsCenterScreen
import com.example.ui.profile.AboutScreen
import com.example.ui.profile.EditProfileScreen
import com.example.ui.profile.PrivacySecurityScreen
import com.example.ui.profile.ProfileCompletionScreen
import com.example.ui.profile.ProfileScreen
import com.example.ui.profile.ProfileViewModel
import com.example.ui.profile.SettingsScreen
import com.example.ui.social.SocialFeedSection
import com.example.ui.social.SocialViewModel
import com.example.ui.studio.VoiceStudioScreen
import com.example.ui.studio.VoiceStudioViewModel
import com.example.ui.theme.ChimexVoiceTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.voices.VoicesScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ChimexRoutes {
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val VERIFY_OTP = "verify_otp"
    const val RECOVER = "recover_password"

    const val HOME = "home"
    const val STUDIO = "studio"
    const val VOICES = "voices"
    const val MESSAGES = "messages"
    const val PROFILE = "profile"

    const val LIBRARY = "personal_library"
    const val VOICE_CLONE = "voice_cloning"
    const val MEDIA_UPLOAD = "media_upload"
    const val EDIT_PROFILE = "edit_profile"
    const val SETTINGS = "settings"
    const val PRIVACY = "privacy"
    const val ABOUT = "about"

    const val CHAT_DETAIL = "chat_detail"
    const val CHANNEL_DETAIL = "channel_detail"
    const val NOTIFICATIONS = "notifications"
    const val BLOCKED_USERS = "blocked_users"
    const val MONETIZATION = "monetization"
}

@Composable
fun ChimexVoiceApp(appContainer: AppContainer) {
    val context = LocalContext.current
    val themeMode by appContainer.preferencesDataStore.themeMode
        .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val onboardingSeen by appContainer.preferencesDataStore.onboardingSeen
        .collectAsStateWithLifecycle(initialValue = true)
    val preferredLanguage by appContainer.preferencesDataStore.preferredLanguage
        .collectAsStateWithLifecycle(initialValue = "en-US")

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var splashDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        appContainer.authRepository.attemptAutoSignIn(context)
        delay(550L)
        splashDone = true
    }

    ChimexVoiceTheme(themeMode = themeMode) {
        if (!splashDone) {
            ChimexSplashScreen()
        } else {
            val authViewModel: AuthViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        AuthViewModel(
                            authRepository = appContainer.authRepository,
                            preferencesDataStore = appContainer.preferencesDataStore
                        )
                    }
                }
            )

            if (!onboardingSeen) {
                OnboardingScreen(onFinished = { authViewModel.markOnboardingSeen() })
            } else {
                val user = currentUser
                if (user == null) {
                    AuthNavHost(authViewModel = authViewModel)
                } else {
                    val uid = user.uid
                    key(uid) {
                        AuthenticatedRoot(
                            appContainer = appContainer,
                            firebaseUser = user,
                            themeMode = themeMode,
                            preferredLanguage = preferredLanguage
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthNavHost(authViewModel: AuthViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val uiState by authViewModel.uiState.collectAsStateWithLifecycle()
    var lastRegisterPassword by remember { mutableStateOf("") }

    NavHost(
        navController = navController,
        startDestination = ChimexRoutes.LOGIN
    ) {
        composable(ChimexRoutes.LOGIN) {
            LoginScreen(
                uiState = uiState,
                onGoogleSignIn = { authViewModel.signInWithGoogle(context) },
                onEmailSignIn = { email, password -> authViewModel.signInWithEmail(email, password) },
                onNavigateToRegister = {
                    authViewModel.clearMessages()
                    navController.navigate(ChimexRoutes.REGISTER)
                },
                onNavigateToRecovery = {
                    authViewModel.resetRecoveryFlow()
                    navController.navigate(ChimexRoutes.RECOVER)
                }
            )
        }

        composable(ChimexRoutes.REGISTER) {
            RegistrationScreen(
                uiState = uiState,
                onAvatarSelected = { authViewModel.setPendingAvatar(it) },
                onSubmitRegistration = { fullName, username, email, password, confirm ->
                    lastRegisterPassword = password
                    authViewModel.requestRegistrationOtp(
                        fullName = fullName,
                        username = username,
                        email = email,
                        password = password,
                        confirmPassword = confirm,
                        onOtpSent = { navController.navigate(ChimexRoutes.VERIFY_OTP) }
                    )
                },
                onGoogleSignIn = { authViewModel.signInWithGoogle(context) },
                onBack = {
                    authViewModel.clearMessages()
                    navController.popBackStack()
                }
            )
        }

        composable(ChimexRoutes.VERIFY_OTP) {
            EmailVerificationScreen(
                uiState = uiState,
                onVerifyOtp = { code -> authViewModel.verifyRegistrationOtp(code) },
                onResendOtp = { authViewModel.resendRegistrationOtp(lastRegisterPassword) },
                onBack = {
                    authViewModel.clearMessages()
                    navController.popBackStack()
                }
            )
        }

        composable(ChimexRoutes.RECOVER) {
            PasswordRecoveryScreen(
                uiState = uiState,
                onRequestRecoveryOtp = { email -> authViewModel.requestRecoveryOtp(email) },
                onConfirmReset = { code, newPass, confirmPass ->
                    authViewModel.confirmPasswordRecovery(code, newPass, confirmPass)
                },
                onBackToLogin = {
                    authViewModel.resetRecoveryFlow()
                    navController.popBackStack(ChimexRoutes.LOGIN, inclusive = false)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedRoot(
    appContainer: AppContainer,
    firebaseUser: FirebaseUser,
    themeMode: ThemeMode,
    preferredLanguage: String
) {
    val context = LocalContext.current
    val uid = firebaseUser.uid

    val profileViewModel: ProfileViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                ProfileViewModel(
                    userProfileRepository = appContainer.userProfileRepository,
                    authRepository = appContainer.authRepository,
                    preferencesDataStore = appContainer.preferencesDataStore,
                    currentUserId = uid
                )
            }
        }
    )

    val safetyNotificationsViewModel: NotificationsAndSafetyViewModel = viewModel(
        key = "safety_$uid",
        factory = viewModelFactory {
            initializer {
                NotificationsAndSafetyViewModel(
                    notificationHelper = appContainer.notificationHelper,
                    safetyRepository = appContainer.moderationAndSafetyRepository,
                    userProfileRepository = appContainer.userProfileRepository,
                    monetizationManager = appContainer.monetizationManager,
                    currentUserId = uid
                )
            }
        }
    )

    val studioViewModel: VoiceStudioViewModel = viewModel(
        key = "studio_$uid",
        factory = viewModelFactory {
            initializer {
                VoiceStudioViewModel(
                    appContext = context.applicationContext,
                    providers = appContainer.voiceProviders,
                    libraryRepository = appContainer.voiceLibraryRepository,
                    audioPlayer = appContainer.createAudioPlayer(),
                    currentUserId = uid,
                    initialLanguageCode = preferredLanguage,
                    onVoiceGenerationCompleted = safetyNotificationsViewModel::emitStudioGenerationNotification
                )
            }
        }
    )

    val cloningViewModel: VoiceCloningViewModel = viewModel(
        key = "cloning_$uid",
        factory = viewModelFactory {
            initializer {
                VoiceCloningViewModel(
                    appContext = context.applicationContext,
                    sampleRecorder = appContainer.createVoiceSampleRecorder(),
                    voiceCloningAnalyzer = appContainer.voiceCloningAnalyzer,
                    libraryRepository = appContainer.voiceLibraryRepository,
                    audioPlayer = appContainer.createAudioPlayer(),
                    currentUserId = uid,
                    initialLanguageCode = preferredLanguage,
                    onVoiceCloneCompleted = safetyNotificationsViewModel::emitVoiceCloneReadyNotification
                )
            }
        }
    )

    val socialViewModel: SocialViewModel = viewModel(
        key = "social_$uid",
        factory = viewModelFactory {
            initializer {
                SocialViewModel(
                    appContext = context.applicationContext,
                    socialRepository = appContainer.socialRepository,
                    safetyRepository = appContainer.moderationAndSafetyRepository,
                    audioPlayer = appContainer.createAudioPlayer(),
                    currentUserId = uid
                )
            }
        }
    )

    val messagingViewModel: MessagingViewModel = viewModel(
        key = "msg_$uid",
        factory = viewModelFactory {
            initializer {
                MessagingViewModel(
                    appContext = context.applicationContext,
                    messagingRepository = appContainer.messagingRepository,
                    audioPlayer = appContainer.createAudioPlayer(),
                    voiceRecorder = appContainer.createVoiceSampleRecorder(),
                    currentUserId = uid
                )
            }
        }
    )

    val callsViewModel: CallsViewModel = viewModel(
        key = "calls_$uid",
        factory = viewModelFactory {
            initializer {
                CallsViewModel(
                    callsRepository = appContainer.callsRepository,
                    webRtcManager = appContainer.createWebRtcManager(),
                    currentUserId = uid
                )
            }
        }
    )

    val channelsViewModel: ChannelsViewModel = viewModel(
        key = "channels_$uid",
        factory = viewModelFactory {
            initializer {
                ChannelsViewModel(
                    appContext = context.applicationContext,
                    channelsRepository = appContainer.channelsRepository,
                    audioPlayer = appContainer.createAudioPlayer(),
                    currentUserId = uid
                )
            }
        }
    )

    val privateProfileState by profileViewModel.privateProfileState.collectAsStateWithLifecycle()
    val publicProfileState by profileViewModel.publicProfileState.collectAsStateWithLifecycle()
    val settingsState by profileViewModel.settingsState.collectAsStateWithLifecycle()
    val mutationState by profileViewModel.mutationState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    when (val state = privateProfileState) {
        is UiState.Loading -> {
            ChimexAmbientBackground {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        is UiState.Error -> {
            ChimexAmbientBackground {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassStatusBanner(
                        title = "Profile Sync Error",
                        message = state.message,
                        icon = Icons.Rounded.ErrorOutline,
                        accentColor = MaterialTheme.colorScheme.error,
                        actionLabel = "Sign Out",
                        onActionClick = { profileViewModel.signOut(context) }
                    )
                }
            }
        }

        is UiState.Success -> {
            val profile = state.data
            if (profile == null) {
                val suggestedName = firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: "Chimex Creator"
                val suggestedUsername = deriveDefaultUsername(firebaseUser)
                ProfileCompletionScreen(
                    initialFullName = suggestedName,
                    initialUsername = suggestedUsername,
                    initialAvatarUrl = firebaseUser.photoUrl?.toString(),
                    mutationState = mutationState,
                    onCheckUsername = { profileViewModel.checkUsernameAvailability(it) },
                    onSubmitProfile = { fullName, username, bio, avatarUrl, language ->
                        profileViewModel.createInitialProfile(fullName, username, bio, avatarUrl, language)
                    },
                    onSignOut = {
                        scope.launch { appContainer.authRepository.signOut(context) }
                    }
                )
            } else {
                val publicProfile = (publicProfileState as? UiState.Success<PublicCreatorProfile?>)?.data
                val currentSettings = (settingsState as? UiState.Success<UserPrivacySettings>)?.data

                LaunchedEffect(profile.userId, currentSettings?.privateAccount) {
                    safetyNotificationsViewModel.syncCreatorDirectoryAndPresence(
                        profile = profile,
                        privateAccount = currentSettings?.privateAccount ?: true
                    )
                }

                MainAppShell(
                    appContainer = appContainer,
                    profile = profile,
                    publicProfile = publicProfile,
                    settingsState = settingsState,
                    mutationState = mutationState,
                    studioViewModel = studioViewModel,
                    cloningViewModel = cloningViewModel,
                    socialViewModel = socialViewModel,
                    messagingViewModel = messagingViewModel,
                    callsViewModel = callsViewModel,
                    channelsViewModel = channelsViewModel,
                    safetyNotificationsViewModel = safetyNotificationsViewModel,
                    themeMode = themeMode,
                    preferredLanguage = preferredLanguage,
                    onCheckUsername = { profileViewModel.checkUsernameAvailability(it) },
                    onSaveProfile = { oldUsername, fullName, newUsername, bio, avatarUrl, language, onDone ->
                        profileViewModel.updateProfile(
                            oldUsername, fullName, newUsername, bio, avatarUrl, language, onDone
                        )
                    },
                    onUpdatePrivacySettings = { profileViewModel.updatePrivacySettings(it) },
                    onSelectThemeMode = { profileViewModel.updateThemeMode(it, currentSettings) },
                    onClearMutationMessages = { profileViewModel.clearMutationMessages() },
                    onSignOut = { profileViewModel.signOut(context) }
                )
            }
        }
    }
}

@Composable
private fun MainAppShell(
    appContainer: AppContainer,
    profile: UserPrivateProfile,
    publicProfile: PublicCreatorProfile?,
    settingsState: UiState<UserPrivacySettings>,
    mutationState: com.example.ui.profile.ProfileMutationState,
    studioViewModel: VoiceStudioViewModel,
    cloningViewModel: VoiceCloningViewModel,
    socialViewModel: SocialViewModel,
    messagingViewModel: MessagingViewModel,
    callsViewModel: CallsViewModel,
    channelsViewModel: ChannelsViewModel,
    safetyNotificationsViewModel: NotificationsAndSafetyViewModel,
    themeMode: ThemeMode,
    preferredLanguage: String,
    onCheckUsername: (String) -> Unit,
    onSaveProfile: (String, String, String, String, String?, String, () -> Unit) -> Unit,
    onUpdatePrivacySettings: (UserPrivacySettings) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onClearMutationMessages: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val studioEditorState by studioViewModel.editorState.collectAsStateWithLifecycle()
    val playbackState by studioViewModel.playbackState.collectAsStateWithLifecycle()
    val generationsState by studioViewModel.generationsState.collectAsStateWithLifecycle()
    val savedVoicesState by studioViewModel.savedVoicesState.collectAsStateWithLifecycle()
    val customVoicesState by studioViewModel.customVoicesState.collectAsStateWithLifecycle()
    val librarySearch by studioViewModel.librarySearch.collectAsStateWithLifecycle()
    val libraryFilter by studioViewModel.libraryFilter.collectAsStateWithLifecycle()
    val librarySort by studioViewModel.librarySort.collectAsStateWithLifecycle()

    val cloningState by cloningViewModel.uiState.collectAsStateWithLifecycle()
    val cloningMeter by cloningViewModel.recorderMeter.collectAsStateWithLifecycle()
    val cloningPlayback by cloningViewModel.playbackState.collectAsStateWithLifecycle()

    val socialUiState by socialViewModel.uiState.collectAsStateWithLifecycle()
    val feedPosts by socialViewModel.visibleFeedPosts.collectAsStateWithLifecycle()
    val likedPostIds by socialViewModel.likedPostIds.collectAsStateWithLifecycle()
    val creators by socialViewModel.creatorsDirectory.collectAsStateWithLifecycle()
    val followingUids by socialViewModel.followingUids.collectAsStateWithLifecycle()
    val friendUids by socialViewModel.friendUids.collectAsStateWithLifecycle()
    val incomingRequests by socialViewModel.incomingFriendRequests.collectAsStateWithLifecycle()
    val outgoingReqUids by socialViewModel.outgoingRequestReceiverUids.collectAsStateWithLifecycle()
    val postComments by socialViewModel.commentsForSelectedPost.collectAsStateWithLifecycle()
    val socialPlayback by socialViewModel.playbackState.collectAsStateWithLifecycle()

    val chats by messagingViewModel.chats.collectAsStateWithLifecycle()
    val presenceMap by messagingViewModel.presenceMap.collectAsStateWithLifecycle()
    val messagingUiState by messagingViewModel.uiState.collectAsStateWithLifecycle()
    val activeMessages by messagingViewModel.activeMessages.collectAsStateWithLifecycle()
    val msgMeter by messagingViewModel.recorderMeter.collectAsStateWithLifecycle()
    val msgPlayback by messagingViewModel.playbackState.collectAsStateWithLifecycle()

    val activeCall by callsViewModel.activeCall.collectAsStateWithLifecycle()
    val incomingCall by callsViewModel.incomingRingingCall.collectAsStateWithLifecycle()
    val rtcState by callsViewModel.rtcState.collectAsStateWithLifecycle()
    val callElapsed by callsViewModel.elapsedSeconds.collectAsStateWithLifecycle()
    val callHistory by callsViewModel.callHistory.collectAsStateWithLifecycle()

    val channelsUiState by channelsViewModel.uiState.collectAsStateWithLifecycle()
    val channels by channelsViewModel.filteredChannels.collectAsStateWithLifecycle()
    val channelMembers by channelsViewModel.selectedChannelMembers.collectAsStateWithLifecycle()
    val channelPosts by channelsViewModel.selectedChannelPosts.collectAsStateWithLifecycle()
    val channelPlayback by channelsViewModel.playbackState.collectAsStateWithLifecycle()

    val notifications by safetyNotificationsViewModel.notifications.collectAsStateWithLifecycle()
    val unreadNotifs by safetyNotificationsViewModel.unreadCount.collectAsStateWithLifecycle()
    val blockedUsers by safetyNotificationsViewModel.blockedUsers.collectAsStateWithLifecycle()
    val extendedPrivacy by safetyNotificationsViewModel.extendedPrivacy.collectAsStateWithLifecycle()
    val subscription by safetyNotificationsViewModel.subscription.collectAsStateWithLifecycle()
    val safetyUiState by safetyNotificationsViewModel.uiState.collectAsStateWithLifecycle()

    val generationsList = (generationsState as? UiState.Success)?.data.orEmpty()
    val customVoicesList = (customVoicesState as? UiState.Success)?.data.orEmpty()
    val libraryCount = generationsList.size
    val customVoicesCount = customVoicesList.size

    val currentSettings = (settingsState as? UiState.Success)?.data
    val isAdFreePlan = subscription.planId != SubscriptionPlan.FREE.id && subscription.status == "active"
    val personalizedAllowed = (currentSettings?.personalizedAdsEligible == true) && extendedPrivacy.ageConfirmed18Plus

    val navItems = listOf(
        NavDestinationItem(
            route = ChimexRoutes.HOME,
            label = stringResource(R.string.nav_home),
            selectedIcon = Icons.Rounded.Home,
            unselectedIcon = Icons.Outlined.Home,
            testTag = "nav_home"
        ),
        NavDestinationItem(
            route = ChimexRoutes.STUDIO,
            label = stringResource(R.string.nav_studio),
            selectedIcon = Icons.Rounded.GraphicEq,
            unselectedIcon = Icons.Outlined.GraphicEq,
            testTag = "nav_studio"
        ),
        NavDestinationItem(
            route = ChimexRoutes.VOICES,
            label = stringResource(R.string.nav_voices),
            selectedIcon = Icons.Rounded.RecordVoiceOver,
            unselectedIcon = Icons.Outlined.RecordVoiceOver,
            testTag = "nav_voices"
        ),
        NavDestinationItem(
            route = ChimexRoutes.MESSAGES,
            label = stringResource(R.string.connect_hub_title),
            selectedIcon = Icons.Rounded.ChatBubble,
            unselectedIcon = Icons.Outlined.ChatBubbleOutline,
            testTag = "nav_messages"
        ),
        NavDestinationItem(
            route = ChimexRoutes.PROFILE,
            label = stringResource(R.string.nav_profile),
            selectedIcon = Icons.Rounded.Person,
            unselectedIcon = Icons.Outlined.Person,
            testTag = "nav_profile"
        )
    )

    val topLevelRoutes = remember {
        setOf(
            ChimexRoutes.HOME,
            ChimexRoutes.STUDIO,
            ChimexRoutes.VOICES,
            ChimexRoutes.MESSAGES,
            ChimexRoutes.PROFILE
        )
    }
    val showPrimaryNav = currentRoute in topLevelRoutes && activeCall == null

    val onSelectTab: (NavDestinationItem) -> Unit = { item ->
        navController.navigate(item.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(isAdFreePlan, personalizedAllowed) {
        appContainer.monetizationManager.preloadInterstitialIfEligible(
            isAdFreePlan = isAdFreePlan,
            personalizedAllowed = personalizedAllowed
        )
    }

    ChimexAmbientBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail && showPrimaryNav) {
                    ChimexNavigationRail(
                        items = navItems,
                        currentRoute = currentRoute,
                        onSelect = onSelectTab
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    val contentBottomPadding = if (!useRail && showPrimaryNav) {
                        PaddingValues(bottom = 96.dp)
                    } else {
                        PaddingValues(bottom = 16.dp)
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ChimexRoutes.HOME
                    ) {
                        composable(ChimexRoutes.HOME) {
                            HomeScreen(
                                profile = profile,
                                libraryClipsCount = libraryCount,
                                customVoicesCount = customVoicesCount,
                                unreadNotificationsCount = unreadNotifs,
                                onOpenStudioTab = { onSelectTab(navItems[1]) },
                                onOpenVoiceCloning = { navController.navigate(ChimexRoutes.VOICE_CLONE) },
                                onOpenLibrary = { navController.navigate(ChimexRoutes.LIBRARY) },
                                onOpenNotifications = { navController.navigate(ChimexRoutes.NOTIFICATIONS) },
                                onOpenEditProfile = {
                                    onClearMutationMessages()
                                    navController.navigate(ChimexRoutes.EDIT_PROFILE)
                                },
                                onOpenPrivacy = {
                                    onClearMutationMessages()
                                    navController.navigate(ChimexRoutes.PRIVACY)
                                },
                                onOpenSettings = { navController.navigate(ChimexRoutes.SETTINGS) },
                                bottomPadding = contentBottomPadding,
                                socialFeedContent = {
                                    SocialFeedSection(
                                        profile = profile,
                                        uiState = socialUiState,
                                        posts = feedPosts,
                                        likedPostIds = likedPostIds,
                                        creators = creators,
                                        followingUids = followingUids,
                                        friendUids = friendUids,
                                        incomingFriendRequests = incomingRequests,
                                        outgoingRequestReceiverUids = outgoingReqUids,
                                        comments = postComments,
                                        playbackState = socialPlayback,
                                        generations = generationsList,
                                        customVoices = customVoicesList,
                                        allowVoiceSharing = extendedPrivacy.allowVoiceSharing,
                                        isAdFreePlan = isAdFreePlan,
                                        personalizedAdsAllowed = personalizedAllowed,
                                        monetizationManager = appContainer.monetizationManager,
                                        onSelectFilter = socialViewModel::selectFilter,
                                        onSearchChange = socialViewModel::updateSearchQuery,
                                        onOpenComments = socialViewModel::openComments,
                                        onOpenCreatorProfile = socialViewModel::openCreatorProfile,
                                        onPublishPost = { txt, vis, img, aud, gen, voice ->
                                            socialViewModel.publishPost(
                                                profile = profile,
                                                text = txt,
                                                visibility = vis,
                                                imageUri = img,
                                                audioUri = aud,
                                                attachedGeneration = gen,
                                                sharedVoice = voice,
                                                allowVoiceSharing = extendedPrivacy.allowVoiceSharing
                                            )
                                        },
                                        onToggleLike = { post -> socialViewModel.toggleLike(post, profile) },
                                        onSubmitComment = { post, txt, replyTo ->
                                            socialViewModel.submitComment(post, profile, txt, replyTo)
                                        },
                                        onRepost = { post -> socialViewModel.repostPost(post, profile) },
                                        onDeletePost = socialViewModel::deletePost,
                                        onPlayPostAudio = socialViewModel::playPostAudio,
                                        onTrySharedVoice = { _ -> onSelectTab(navItems[2]) },
                                        onToggleFollow = { targetUid -> socialViewModel.toggleFollow(targetUid, profile) },
                                        onSendFriendRequest = { creator -> socialViewModel.sendFriendRequest(profile, creator) },
                                        onRespondFriendRequest = { req, accept ->
                                            socialViewModel.respondToFriendRequest(req, accept, profile)
                                        },
                                        onRemoveFriend = socialViewModel::removeFriend,
                                        onStartChatWithCreator = { creator, isFriend ->
                                            messagingViewModel.startOrOpenDirectChat(
                                                targetUid = creator.userId,
                                                targetName = creator.fullName,
                                                areFriends = isFriend
                                            ) {
                                                navController.navigate(ChimexRoutes.CHAT_DETAIL)
                                            }
                                        },
                                        onStartCallWithCreator = { creator, isVideo, isFriend ->
                                            callsViewModel.startOutgoingCall(
                                                callerProfile = profile,
                                                calleeUid = creator.userId,
                                                calleeName = creator.fullName,
                                                isVideo = isVideo,
                                                areFriends = isFriend
                                            )
                                        },
                                        onBlockCreator = socialViewModel::blockCreator,
                                        onReportContent = socialViewModel::reportContent,
                                        onDismissMessages = socialViewModel::clearMessages
                                    )
                                }
                            )
                        }

                        composable(ChimexRoutes.STUDIO) {
                            VoiceStudioScreen(
                                editorState = studioEditorState,
                                playbackState = playbackState,
                                onSelectProvider = studioViewModel::selectProvider,
                                onScriptChange = studioViewModel::updateScriptText,
                                onAppendTag = studioViewModel::appendInlineTag,
                                onSelectVoice = studioViewModel::selectVoice,
                                onSelectLanguage = studioViewModel::selectLanguageCode,
                                onStyleChange = studioViewModel::updateStyleDirection,
                                onSpeedChange = studioViewModel::updateSpeed,
                                onPitchChange = studioViewModel::updatePitch,
                                onPreviewVoice = { studioViewModel.previewVoice(null) },
                                onGenerateSpeech = {
                                    studioViewModel.generateSpeech()
                                    appContainer.monetizationManager.maybeShowInterstitial(
                                        activity = context.findActivity(),
                                        isCallActive = activeCall != null,
                                        isRecordingMic = cloningMeter.isRecording || msgMeter.isRecording,
                                        isSynthesizing = true,
                                        isAdFreePlan = isAdFreePlan
                                    )
                                },
                                onCancelSynthesis = studioViewModel::cancelSynthesis,
                                onPlayPauseActive = studioViewModel::playOrToggleActiveClip,
                                onSeekAudio = studioViewModel::seekToFraction,
                                onToggleFavorite = studioViewModel::toggleFavorite,
                                onDownloadMp3 = studioViewModel::downloadClipToDevice,
                                onShareAudio = { fileName, title ->
                                    studioViewModel.buildShareIntent(fileName, title)?.let { intent ->
                                        context.startActivity(intent)
                                    }
                                },
                                onOpenVoicesTab = { onSelectTab(navItems[2]) },
                                onOpenVoiceCloning = { navController.navigate(ChimexRoutes.VOICE_CLONE) },
                                onOpenLibrary = { navController.navigate(ChimexRoutes.LIBRARY) },
                                onDismissMessages = studioViewModel::clearMessages,
                                bottomPadding = contentBottomPadding
                            )
                        }

                        composable(ChimexRoutes.VOICES) {
                            VoicesScreen(
                                editorState = studioEditorState,
                                savedVoicesState = savedVoicesState,
                                customVoicesState = customVoicesState,
                                playbackState = playbackState,
                                onPreviewVoice = { voice -> studioViewModel.previewVoice(voice) },
                                onPlayCustomSample = studioViewModel::playCustomVoiceRawSample,
                                onToggleSaveVoice = studioViewModel::toggleSavedVoice,
                                onRemoveSavedVoice = studioViewModel::removeSavedVoiceRecord,
                                onRenameCustomVoice = studioViewModel::renameCustomVoice,
                                onDeleteCustomVoice = studioViewModel::deleteCustomVoice,
                                onUseVoiceInStudio = { voice ->
                                    studioViewModel.selectVoice(voice)
                                    onSelectTab(navItems[1])
                                },
                                onRefreshDeviceVoices = studioViewModel::refreshDeviceVoices,
                                onOpenVoiceCloning = { navController.navigate(ChimexRoutes.VOICE_CLONE) },
                                onOpenMediaUpload = { navController.navigate(ChimexRoutes.MEDIA_UPLOAD) },
                                bottomPadding = contentBottomPadding
                            )
                        }

                        composable(ChimexRoutes.MESSAGES) {
                            ConnectHubScreen(
                                currentUserId = profile.userId,
                                chats = chats,
                                channels = channels,
                                channelSearch = channelsUiState.searchQuery,
                                callHistory = callHistory,
                                creators = creators,
                                friendUids = friendUids,
                                presenceMap = presenceMap,
                                isSending = messagingUiState.isSending || channelsUiState.isSubmitting,
                                errorMessage = messagingUiState.errorMessage ?: channelsUiState.errorMessage,
                                onStartDirectChat = { creator, isFriend ->
                                    messagingViewModel.startOrOpenDirectChat(creator.userId, creator.fullName, isFriend) {
                                        navController.navigate(ChimexRoutes.CHAT_DETAIL)
                                    }
                                },
                                onCreateGroup = { name, desc, members, uri, msgAdmins, addAdmins ->
                                    messagingViewModel.createGroupChat(name, desc, members, uri, msgAdmins, addAdmins) {
                                        navController.navigate(ChimexRoutes.CHAT_DETAIL)
                                    }
                                },
                                onOpenChat = { chat ->
                                    messagingViewModel.openChat(chat.docId)
                                    navController.navigate(ChimexRoutes.CHAT_DETAIL)
                                },
                                onChannelSearchChange = channelsViewModel::updateSearch,
                                onCreateChannel = { name, desc, priv, uri ->
                                    channelsViewModel.createChannel(profile, name, desc, priv, uri) {
                                        navController.navigate(ChimexRoutes.CHANNEL_DETAIL)
                                    }
                                },
                                onOpenChannel = { ch ->
                                    channelsViewModel.selectChannel(ch.docId)
                                    navController.navigate(ChimexRoutes.CHANNEL_DETAIL)
                                },
                                onRedialCall = { peerUid, peerName, isVideo ->
                                    callsViewModel.startOutgoingCall(
                                        callerProfile = profile,
                                        calleeUid = peerUid,
                                        calleeName = peerName,
                                        isVideo = isVideo,
                                        areFriends = peerUid in friendUids
                                    )
                                },
                                onDismissError = {
                                    messagingViewModel.clearMessages()
                                    channelsViewModel.clearMessages()
                                },
                                bottomPadding = contentBottomPadding
                            )
                        }

                        composable(ChimexRoutes.CHAT_DETAIL) {
                            val activeChat = chats.firstOrNull { it.docId == messagingUiState.activeChatId }
                            if (activeChat != null) {
                                ChatDetailScreen(
                                    chat = activeChat,
                                    profile = profile,
                                    messages = activeMessages,
                                    creators = creators,
                                    presenceMap = presenceMap,
                                    generations = generationsList,
                                    recorderMeter = msgMeter,
                                    playbackState = msgPlayback,
                                    uiState = messagingUiState,
                                    onTypingChanged = { typing -> messagingViewModel.notifyTyping(activeChat.docId, typing) },
                                    onSendText = { txt -> messagingViewModel.sendTextMessage(activeChat, profile, txt) },
                                    onSendImage = { uri, cap -> messagingViewModel.sendImageMessage(activeChat, profile, uri, cap) },
                                    onSendAudio = { uri, clip -> messagingViewModel.sendAudioAttachment(activeChat, profile, uri, clip) },
                                    onStartVoiceNote = { messagingViewModel.startVoiceNote(activeChat, profile) },
                                    onStopVoiceNote = { messagingViewModel.stopAndSendVoiceNote(activeChat, profile) },
                                    onMicPermissionDenied = messagingViewModel::onMicPermissionDenied,
                                    onPlayAudio = messagingViewModel::playAudioMessage,
                                    onToggleReaction = { msg, emoji -> messagingViewModel.toggleReaction(activeChat.docId, msg, emoji) },
                                    onDeleteMessage = { msgId -> messagingViewModel.deleteMessage(activeChat.docId, msgId) },
                                    onUpdateGroupSettings = { name, desc, mA, aA ->
                                        messagingViewModel.updateGroupSettings(activeChat.docId, name, desc, mA, aA)
                                    },
                                    onUpdateGroupMembersAdmins = { members, admins ->
                                        messagingViewModel.updateGroupMembersAndAdmins(activeChat.docId, members, admins)
                                    },
                                    onStartCall = { peerUid, peerName, isVideo ->
                                        callsViewModel.startOutgoingCall(
                                            callerProfile = profile,
                                            calleeUid = peerUid,
                                            calleeName = peerName,
                                            isVideo = isVideo,
                                            areFriends = peerUid in friendUids
                                        )
                                    },
                                    onBack = {
                                        messagingViewModel.openChat(null)
                                        navController.popBackStack()
                                    }
                                )
                            }
                        }

                        composable(ChimexRoutes.CHANNEL_DETAIL) {
                            val selectedChannel = channels.firstOrNull { it.docId == channelsUiState.selectedChannelId }
                            if (selectedChannel != null) {
                                ChannelDetailScreen(
                                    channel = selectedChannel,
                                    currentUserId = profile.userId,
                                    members = channelMembers,
                                    posts = channelPosts,
                                    creatorsDirectory = creators,
                                    generations = generationsList,
                                    playbackState = channelPlayback,
                                    isSubmitting = channelsUiState.isSubmitting,
                                    onToggleSubscribe = { sub ->
                                        channelsViewModel.toggleSubscription(selectedChannel, profile, sub)
                                    },
                                    onAddMember = { memberUid, username, makeAdmin ->
                                        channelsViewModel.addMemberOrAdmin(selectedChannel, memberUid, username, makeAdmin)
                                    },
                                    onPublishPost = { title, body, ann, uri, clip ->
                                        channelsViewModel.publishChannelPost(selectedChannel, profile, title, body, ann, uri, clip)
                                    },
                                    onPlayAudio = channelsViewModel::playChannelAudio,
                                    onBack = {
                                        channelsViewModel.selectChannel(null)
                                        navController.popBackStack()
                                    }
                                )
                            }
                        }

                        composable(ChimexRoutes.PROFILE) {
                            ProfileScreen(
                                privateProfile = profile,
                                publicProfile = publicProfile,
                                unreadNotificationsCount = unreadNotifs,
                                onEditProfile = {
                                    onClearMutationMessages()
                                    navController.navigate(ChimexRoutes.EDIT_PROFILE)
                                },
                                onOpenLibrary = { navController.navigate(ChimexRoutes.LIBRARY) },
                                onOpenNotifications = { navController.navigate(ChimexRoutes.NOTIFICATIONS) },
                                onOpenBlockedUsers = { navController.navigate(ChimexRoutes.BLOCKED_USERS) },
                                onOpenMonetization = { navController.navigate(ChimexRoutes.MONETIZATION) },
                                onOpenSettings = { navController.navigate(ChimexRoutes.SETTINGS) },
                                onOpenPrivacy = {
                                    onClearMutationMessages()
                                    navController.navigate(ChimexRoutes.PRIVACY)
                                },
                                onOpenAbout = { navController.navigate(ChimexRoutes.ABOUT) },
                                onSignOut = onSignOut,
                                bottomPadding = contentBottomPadding
                            )
                        }

                        composable(ChimexRoutes.NOTIFICATIONS) {
                            NotificationsCenterScreen(
                                notifications = notifications,
                                onMarkRead = safetyNotificationsViewModel::markNotificationRead,
                                onMarkAllRead = safetyNotificationsViewModel::markAllNotificationsRead,
                                onRegisterToken = safetyNotificationsViewModel::registerPushToken,
                                onNotificationTap = { notif ->
                                    when (notif.type) {
                                        "message" -> {
                                            messagingViewModel.openChat(notif.referenceId)
                                            navController.navigate(ChimexRoutes.CHAT_DETAIL)
                                        }
                                        "channel_post" -> {
                                            channelsViewModel.selectChannel(notif.referenceId)
                                            navController.navigate(ChimexRoutes.CHANNEL_DETAIL)
                                        }
                                        "voice_ready" -> navController.navigate(ChimexRoutes.LIBRARY)
                                        "clone_ready" -> onSelectTab(navItems[2])
                                        else -> onSelectTab(navItems[0])
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ChimexRoutes.BLOCKED_USERS) {
                            BlockedUsersScreen(
                                blockedUsers = blockedUsers,
                                onUnblock = safetyNotificationsViewModel::unblockUser,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ChimexRoutes.MONETIZATION) {
                            MonetizationAndSubscriptionsScreen(
                                subscription = subscription,
                                adStatus = safetyNotificationsViewModel.adStatus,
                                personalizedAdsAllowed = currentSettings?.personalizedAdsEligible ?: false,
                                ageConfirmed18Plus = extendedPrivacy.ageConfirmed18Plus,
                                uiState = safetyUiState,
                                monetizationManager = appContainer.monetizationManager,
                                onSelectPlan = safetyNotificationsViewModel::selectSubscriptionPlan,
                                onDismissMessages = safetyNotificationsViewModel::clearMessages,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ChimexRoutes.LIBRARY) {
                            PersonalLibraryScreen(
                                generationsState = generationsState,
                                savedVoicesState = savedVoicesState,
                                playbackState = playbackState,
                                searchQuery = librarySearch,
                                activeFilter = libraryFilter,
                                activeSort = librarySort,
                                statusMessage = studioEditorState.statusMessage,
                                errorMessage = studioEditorState.errorMessage,
                                onSearchChange = studioViewModel::updateLibrarySearch,
                                onFilterChange = studioViewModel::updateLibraryFilter,
                                onSortChange = studioViewModel::updateLibrarySort,
                                onPlayOrToggle = studioViewModel::playOrToggleGeneration,
                                onSeekAudio = studioViewModel::seekToFraction,
                                onToggleFavorite = { record ->
                                    studioViewModel.toggleFavorite(record.docId, record.favorite)
                                },
                                onDownloadMp3 = { record ->
                                    studioViewModel.downloadClipToDevice(
                                        record.docId,
                                        record.fileName,
                                        record.title
                                    )
                                },
                                onShareAudio = { record ->
                                    studioViewModel.buildShareIntent(record.fileName, record.title)?.let { intent ->
                                        context.startActivity(intent)
                                    }
                                },
                                onPublishToSocial = { record ->
                                    socialViewModel.publishPost(
                                        profile = profile,
                                        text = record.title,
                                        visibility = "public",
                                        attachedGeneration = record,
                                        onPublished = { onSelectTab(navItems[0]) }
                                    )
                                },
                                onRenameGeneration = studioViewModel::renameGeneration,
                                onDeleteGeneration = studioViewModel::deleteGeneration,
                                onRemoveSavedVoice = studioViewModel::removeSavedVoiceRecord,
                                onOpenStudio = { onSelectTab(navItems[1]) },
                                onDismissMessages = studioViewModel::clearMessages,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ChimexRoutes.VOICE_CLONE) {
                            VoiceCloningScreen(
                                uiState = cloningState,
                                meter = cloningMeter,
                                playbackState = cloningPlayback,
                                onVoiceNameChange = cloningViewModel::updateVoiceName,
                                onSelectLanguage = cloningViewModel::selectLanguageCode,
                                onOwnsVoiceChange = cloningViewModel::setOwnsVoiceOrAuthorized,
                                onNoImpersonationChange = cloningViewModel::setPledgesNoImpersonation,
                                onStartRecording = cloningViewModel::startMicrophoneCapture,
                                onStopRecording = cloningViewModel::stopMicrophoneCapture,
                                onMicPermissionDenied = cloningViewModel::onMicPermissionDenied,
                                onOpenMediaUpload = { navController.navigate(ChimexRoutes.MEDIA_UPLOAD) },
                                onToggleSamplePlayback = cloningViewModel::toggleSamplePlayback,
                                onSeekSample = cloningViewModel::seekSamplePlayback,
                                onDiscardSample = cloningViewModel::discardSample,
                                onAnalyzeAndCreate = cloningViewModel::analyzeAndCreateVoiceProfile,
                                onUseCreatedVoiceInStudio = { created ->
                                    studioViewModel.selectVoice(created.toVoiceCatalogItem())
                                    navController.popBackStack(ChimexRoutes.HOME, inclusive = false)
                                    onSelectTab(navItems[1])
                                },
                                onDismissMessages = cloningViewModel::clearMessages,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ChimexRoutes.MEDIA_UPLOAD) {
                            AudioVideoUploadScreen(
                                uiState = cloningState,
                                playbackState = cloningPlayback,
                                onMediaPicked = cloningViewModel::handleMediaPicked,
                                onToggleSamplePlayback = cloningViewModel::toggleSamplePlayback,
                                onSeekSample = cloningViewModel::seekSamplePlayback,
                                onDiscardSample = cloningViewModel::discardSample,
                                onDismissMessages = cloningViewModel::clearMessages,
                                onContinueToCloning = { navController.popBackStack() },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ChimexRoutes.EDIT_PROFILE) {
                            EditProfileScreen(
                                privateProfile = profile,
                                mutationState = mutationState,
                                onCheckUsername = onCheckUsername,
                                onSave = { oldU, name, newU, bio, avatar, lang ->
                                    onSaveProfile(oldU, name, newU, bio, avatar, lang) {
                                        navController.popBackStack()
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ChimexRoutes.SETTINGS) {
                            SettingsScreen(
                                themeMode = themeMode,
                                preferredLanguage = preferredLanguage,
                                adStatus = safetyNotificationsViewModel.adStatus,
                                onSelectThemeMode = onSelectThemeMode,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ChimexRoutes.PRIVACY) {
                            PrivacySecurityScreen(
                                settingsState = settingsState,
                                mutationState = mutationState,
                                extendedPrivacy = extendedPrivacy,
                                currentUsername = profile.username,
                                isDeletingAccount = safetyUiState.isBusy,
                                onUpdateSettings = onUpdatePrivacySettings,
                                onUpdateExtendedPrivacy = { updated: ExtendedCreatorPrivacy ->
                                    safetyNotificationsViewModel.updateExtendedPrivacy(
                                        profile = profile,
                                        privateAccount = currentSettings?.privateAccount ?: true,
                                        updated = updated
                                    )
                                },
                                onOpenBlockedUsers = { navController.navigate(ChimexRoutes.BLOCKED_USERS) },
                                onDeleteAccount = {
                                    safetyNotificationsViewModel.deleteAccount(profile.username) { }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ChimexRoutes.ABOUT) {
                            AboutScreen(onBack = { navController.popBackStack() })
                        }
                    }

                    // Global Incoming WebRTC Call Banner (any screen except active call)
                    val ringing = incomingCall
                    if (ringing != null && activeCall == null) {
                        IncomingCallOverlay(
                            call = ringing,
                            onAccept = { callsViewModel.acceptIncomingCall(ringing) },
                            onReject = { callsViewModel.rejectIncomingCall(ringing) },
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }

                    // Full-screen Active WebRTC Call UI
                    val currentCall = activeCall
                    if (currentCall != null) {
                        ActiveWebRtcCallScreen(
                            call = currentCall,
                            currentUserId = profile.userId,
                            rtcState = rtcState,
                            elapsedSeconds = callElapsed,
                            onAttachRenderers = callsViewModel::attachVideoRenderers,
                            onToggleMute = callsViewModel::toggleMute,
                            onToggleSpeaker = callsViewModel::toggleSpeaker,
                            onToggleCamera = callsViewModel::toggleCamera,
                            onSwitchCamera = callsViewModel::switchCamera,
                            onEndCall = callsViewModel::endActiveCall
                        )
                    }

                    if (!useRail && showPrimaryNav) {
                        ChimexFloatingNavBar(
                            items = navItems,
                            currentRoute = currentRoute,
                            onSelect = onSelectTab,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }
}

private fun deriveDefaultUsername(user: FirebaseUser): String {
    val base = (user.email?.substringBefore('@') ?: user.displayName ?: "chimex")
        .lowercase()
        .replace(Regex("[^a-z0-9_]"), "_")
        .trim('_')
        .take(22)
        .ifBlank { "chimex" }
    val suffix = user.uid.take(4).lowercase().filter { it.isLetterOrDigit() }.ifBlank { "user" }
    val candidate = "${base}_$suffix"
    return if (candidate.length < 3) "chimex_$suffix" else candidate.take(30)
}
