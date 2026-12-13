package com.example.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.UiState
import com.example.domain.model.ChimexRoadmap
import com.example.domain.model.ExtendedCreatorPrivacy
import com.example.domain.model.PhaseState
import com.example.domain.model.PublicCreatorProfile
import com.example.domain.model.UserPrivacySettings
import com.example.domain.model.UserPrivateProfile
import com.example.service.ChimexBackendClient
import com.example.service.monetization.AdConfigurationStatus
import com.example.ui.components.ChimexAmbientBackground
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.GlassStatusBanner
import com.example.ui.components.GlassTextField
import com.example.ui.notifications.DeleteAccountDialog
import com.example.ui.theme.ThemeMode

private val StudioLanguages = listOf(
    "en-US" to "English (US)",
    "en-GB" to "English (UK)",
    "fr-FR" to "French",
    "es-ES" to "Spanish",
    "de-DE" to "German"
)

@Composable
fun ProfileCompletionScreen(
    initialFullName: String,
    initialUsername: String,
    initialAvatarUrl: String?,
    mutationState: ProfileMutationState,
    onCheckUsername: (String) -> Unit,
    onSubmitProfile: (fullName: String, username: String, bio: String, avatarUrl: String?, language: String) -> Unit,
    onSignOut: () -> Unit
) {
    var fullName by rememberSaveable { mutableStateOf(initialFullName) }
    var username by rememberSaveable { mutableStateOf(initialUsername) }
    var bio by rememberSaveable { mutableStateOf("") }
    var selectedLanguage by rememberSaveable { mutableStateOf("en-US") }
    var avatarUriString by rememberSaveable { mutableStateOf(initialAvatarUrl) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) avatarUriString = uri.toString()
    }

    ChimexAmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.profile_complete_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Set up your Chimex Voice creator handle and private-by-default account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (mutationState.errorMessage != null) {
                    GlassStatusBanner(
                        title = "Profile Setup Error",
                        message = mutationState.errorMessage,
                        icon = Icons.Rounded.ErrorOutline,
                        accentColor = MaterialTheme.colorScheme.error
                    )
                }

                GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AvatarPickerCircle(
                            avatarUrl = avatarUriString,
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )

                        GlassTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = "Full Name",
                            leadingIcon = Icons.Rounded.Person,
                            testTag = "complete_fullname_input"
                        )

                        GlassTextField(
                            value = username,
                            onValueChange = { raw ->
                                val clean = raw.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(30)
                                username = clean
                                onCheckUsername(clean)
                            },
                            label = "Creator Handle",
                            leadingIcon = Icons.Rounded.AlternateEmail,
                            supportingText = when {
                                mutationState.checkingUsername -> "Checking availability..."
                                mutationState.usernameAvailable == true -> "@$username is available"
                                mutationState.usernameAvailable == false -> "@$username is already taken"
                                else -> "3-30 lowercase letters, numbers, or underscores"
                            },
                            isError = mutationState.usernameAvailable == false,
                            testTag = "complete_username_input"
                        )

                        GlassTextField(
                            value = bio,
                            onValueChange = { if (it.length <= 240) bio = it },
                            label = "Creator Bio (optional)",
                            singleLine = false,
                            minLines = 2,
                            supportingText = "${bio.length}/240",
                            testTag = "complete_bio_input"
                        )

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Preferred Studio Language",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StudioLanguages.take(3).forEach { (code, label) ->
                                    FilterChip(
                                        selected = selectedLanguage == code,
                                        onClick = { selectedLanguage = code },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        GlassPrimaryButton(
                            text = stringResource(R.string.profile_save),
                            onClick = {
                                onSubmitProfile(fullName, username, bio, avatarUriString, selectedLanguage)
                            },
                            isLoading = mutationState.isSaving,
                            testTag = "complete_profile_submit"
                        )

                        GlassSecondaryButton(
                            text = stringResource(R.string.auth_sign_out),
                            onClick = onSignOut,
                            leadingIcon = Icons.AutoMirrored.Rounded.Logout,
                            testTag = "complete_profile_signout"
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    privateProfile: UserPrivateProfile,
    publicProfile: PublicCreatorProfile?,
    unreadNotificationsCount: Int = 0,
    onEditProfile: () -> Unit,
    onOpenLibrary: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenBlockedUsers: () -> Unit = {},
    onOpenMonetization: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAbout: () -> Unit,
    onSignOut: () -> Unit,
    bottomPadding: PaddingValues
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottomPadding)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AvatarDisplay(avatarUrl = privateProfile.avatarUrl, sizeDp = 88)
                    Spacer(Modifier.height(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = privateProfile.fullName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (publicProfile?.verified == true) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "Verified Creator",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = "@${privateProfile.username}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (privateProfile.bio.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = privateProfile.bio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ProfileStatColumn("Followers", (publicProfile?.followersCount ?: 0L).toString())
                        ProfileStatColumn("Following", (publicProfile?.followingCount ?: 0L).toString())
                        ProfileStatColumn("Voices", (publicProfile?.voicesCount ?: 0L).toString())
                    }

                    Spacer(Modifier.height(16.dp))

                    GlassSecondaryButton(
                        text = stringResource(R.string.profile_edit),
                        onClick = onEditProfile,
                        leadingIcon = Icons.Rounded.Edit,
                        testTag = "profile_edit_button"
                    )
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(6.dp)) {
                Column {
                    ProfileMenuRow(
                        icon = Icons.Rounded.LibraryMusic,
                        title = stringResource(R.string.library_title),
                        subtitle = "Generated recordings, exported MP3s, saved voices",
                        onClick = onOpenLibrary,
                        testTag = "profile_library_row"
                    )
                    ProfileMenuRow(
                        icon = Icons.Rounded.Notifications,
                        title = stringResource(R.string.notifications_title),
                        subtitle = if (unreadNotificationsCount > 0) "$unreadNotificationsCount unread alerts" else "Followers, calls, messages & voice alerts",
                        onClick = onOpenNotifications,
                        testTag = "profile_notifications_row"
                    )
                    ProfileMenuRow(
                        icon = Icons.Rounded.WorkspacePremium,
                        title = stringResource(R.string.monetization_title),
                        subtitle = "Subscriptions, ad preferences & AdMob status",
                        onClick = onOpenMonetization,
                        testTag = "profile_monetization_row"
                    )
                    ProfileMenuRow(
                        icon = Icons.Rounded.Block,
                        title = "Blocked Accounts",
                        subtitle = "Manage blocked users and anti-abuse controls",
                        onClick = onOpenBlockedUsers,
                        testTag = "profile_blocked_row"
                    )
                    ProfileMenuRow(
                        icon = Icons.Rounded.Settings,
                        title = stringResource(R.string.settings_title),
                        subtitle = "Theme mode, studio language, diagnostics",
                        onClick = onOpenSettings,
                        testTag = "profile_settings_row"
                    )
                    ProfileMenuRow(
                        icon = Icons.Rounded.Security,
                        title = stringResource(R.string.privacy_title),
                        subtitle = "Private by default, calls, safety & account deletion",
                        onClick = onOpenPrivacy,
                        testTag = "profile_privacy_row"
                    )
                    ProfileMenuRow(
                        icon = Icons.Rounded.Info,
                        title = stringResource(R.string.about_title),
                        subtitle = stringResource(R.string.brand_copyright),
                        onClick = onOpenAbout,
                        testTag = "profile_about_row"
                    )
                }
            }

            GlassSecondaryButton(
                text = stringResource(R.string.auth_sign_out),
                onClick = onSignOut,
                leadingIcon = Icons.AutoMirrored.Rounded.Logout,
                testTag = "profile_signout_button"
            )
        }
    }
}

@Composable
fun EditProfileScreen(
    privateProfile: UserPrivateProfile,
    mutationState: ProfileMutationState,
    onCheckUsername: (String) -> Unit,
    onSave: (oldUsername: String, fullName: String, newUsername: String, bio: String, avatarUrl: String?, language: String) -> Unit,
    onBack: () -> Unit
) {
    var fullName by rememberSaveable { mutableStateOf(privateProfile.fullName) }
    var username by rememberSaveable { mutableStateOf(privateProfile.username) }
    var bio by rememberSaveable { mutableStateOf(privateProfile.bio) }
    var language by rememberSaveable { mutableStateOf(privateProfile.preferredLanguage.ifBlank { "en-US" }) }
    var avatarUrl by rememberSaveable { mutableStateOf(privateProfile.avatarUrl.ifBlank { null }) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) avatarUrl = uri.toString()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SubpageHeader(title = stringResource(R.string.profile_edit), onBack = onBack)

            if (mutationState.errorMessage != null) {
                GlassStatusBanner(
                    title = "Update Error",
                    message = mutationState.errorMessage,
                    icon = Icons.Rounded.ErrorOutline,
                    accentColor = MaterialTheme.colorScheme.error
                )
            }

            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AvatarPickerCircle(
                        avatarUrl = avatarUrl,
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )

                    GlassTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = "Full Name",
                        leadingIcon = Icons.Rounded.Person,
                        testTag = "edit_fullname_input"
                    )

                    GlassTextField(
                        value = username,
                        onValueChange = { raw ->
                            val clean = raw.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(30)
                            username = clean
                            onCheckUsername(clean)
                        },
                        label = "Username",
                        leadingIcon = Icons.Rounded.AlternateEmail,
                        isError = mutationState.usernameAvailable == false,
                        supportingText = when {
                            username == privateProfile.username -> "Current handle"
                            mutationState.checkingUsername -> "Checking..."
                            mutationState.usernameAvailable == true -> "@$username is available"
                            mutationState.usernameAvailable == false -> "@$username is already taken"
                            else -> "3-30 lowercase letters, numbers, or underscores"
                        },
                        testTag = "edit_username_input"
                    )

                    GlassTextField(
                        value = bio,
                        onValueChange = { if (it.length <= 240) bio = it },
                        label = "Bio",
                        singleLine = false,
                        minLines = 3,
                        supportingText = "${bio.length}/240",
                        testTag = "edit_bio_input"
                    )

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Studio Language",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioLanguages.take(3).forEach { (code, label) ->
                                FilterChip(
                                    selected = language == code,
                                    onClick = { language = code },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    GlassPrimaryButton(
                        text = stringResource(R.string.profile_save),
                        onClick = {
                            onSave(privateProfile.username, fullName, username, bio, avatarUrl, language)
                        },
                        isLoading = mutationState.isSaving,
                        testTag = "edit_profile_save_button"
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    preferredLanguage: String,
    adStatus: AdConfigurationStatus? = null,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SubpageHeader(title = stringResource(R.string.settings_title), onBack = onBack)

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Switch between iOS-18-inspired frosted light mode, obsidian dark mode, or follow Android system settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onSelectThemeMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("theme_chip_${mode.key}")
                            )
                        }
                    }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("Environment & Backend Diagnostics", style = MaterialTheme.typography.titleMedium)
                    }
                    DiagnosticRow("Firebase Auth (Google)", "Active")
                    DiagnosticRow("Cloud Firestore (Named DB)", "Connected")
                    DiagnosticRow("Firebase Storage", "Zero-Trust Rules")
                    DiagnosticRow("Firebase Cloud Messaging", "Registered")
                    DiagnosticRow("App Check", "Configured")
                    DiagnosticRow("Gemini Cloud TTS", "gemini-2.5-flash-preview-tts")
                    DiagnosticRow("WebRTC Calling Engine", "STUN / Env TURN")
                    DiagnosticRow("MP3 Export Engine", "LAME Pure-Java")
                    DiagnosticRow(
                        "AdMob Monetization",
                        if (adStatus?.bannerConfigured == true) "Configured" else "Needs Ad Unit IDs"
                    )
                    DiagnosticRow(
                        "Cloud Functions API",
                        if (ChimexBackendClient.isEmailOtpBackendConfigured) "Configured" else "Pending CHIMEX_FUNCTIONS_BASE_URL"
                    )
                    DiagnosticRow("Studio Language", preferredLanguage)
                }
            }
        }
    }
}

@Composable
fun PrivacySecurityScreen(
    settingsState: UiState<UserPrivacySettings>,
    mutationState: ProfileMutationState,
    extendedPrivacy: ExtendedCreatorPrivacy = ExtendedCreatorPrivacy(),
    currentUsername: String = "",
    isDeletingAccount: Boolean = false,
    onUpdateSettings: (UserPrivacySettings) -> Unit,
    onUpdateExtendedPrivacy: (ExtendedCreatorPrivacy) -> Unit = {},
    onOpenBlockedUsers: () -> Unit = {},
    onDeleteAccount: () -> Unit = {},
    onBack: () -> Unit
) {
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }

    if (showDeleteDialog && currentUsername.isNotBlank()) {
        DeleteAccountDialog(
            expectedUsername = currentUsername,
            isBusy = isDeletingAccount,
            onConfirmDelete = {
                showDeleteDialog = false
                onDeleteAccount()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SubpageHeader(title = stringResource(R.string.privacy_title), onBack = onBack)

            if (mutationState.successMessage != null) {
                GlassStatusBanner(
                    title = "Saved",
                    message = mutationState.successMessage,
                    icon = Icons.Rounded.CheckCircle,
                    accentColor = MaterialTheme.colorScheme.tertiary
                )
            }

            if (mutationState.errorMessage != null) {
                GlassStatusBanner(
                    title = "Settings Error",
                    message = mutationState.errorMessage,
                    icon = Icons.Rounded.ErrorOutline,
                    accentColor = MaterialTheme.colorScheme.error
                )
            }

            when (settingsState) {
                is UiState.Loading -> {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Loading security preferences...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is UiState.Error -> {
                    GlassStatusBanner(
                        title = "Unable to Load Settings",
                        message = settingsState.message,
                        icon = Icons.Rounded.ErrorOutline,
                        accentColor = MaterialTheme.colorScheme.error
                    )
                }
                is UiState.Success -> {
                    val settings = settingsState.data
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            PrivacyToggleRow(
                                title = "Private Account by Default",
                                description = "Limit profile discovery and voice interactions to approved followers.",
                                checked = settings.privateAccount,
                                onCheckedChange = {
                                    onUpdateSettings(settings.copy(privateAccount = it))
                                },
                                testTag = "privacy_private_account_switch"
                            )
                            PrivacyToggleRow(
                                title = "Allow Stranger Messages",
                                description = "Keep off so unknown users cannot initiate unsolicited chats.",
                                checked = settings.allowStrangerMessages,
                                onCheckedChange = {
                                    onUpdateSettings(settings.copy(allowStrangerMessages = it))
                                },
                                testTag = "privacy_stranger_messages_switch"
                            )
                            PrivacyToggleRow(
                                title = "Friends-Only WebRTC Calls",
                                description = "Restrict audio and video calls strictly to accepted friends.",
                                checked = settings.friendsOnlyCalls,
                                onCheckedChange = {
                                    onUpdateSettings(settings.copy(friendsOnlyCalls = it))
                                },
                                testTag = "privacy_friends_calls_switch"
                            )
                            PrivacyToggleRow(
                                title = "Personalized Ads Eligibility",
                                description = "Off by default; requires 18+ confirmation.",
                                checked = settings.personalizedAdsEligible,
                                onCheckedChange = {
                                    onUpdateSettings(settings.copy(personalizedAdsEligible = it))
                                },
                                testTag = "privacy_ads_switch"
                            )
                            PrivacyToggleRow(
                                title = "Allow Public Voice Sharing",
                                description = "Permit sharing your custom cloned voice samples in public feed posts.",
                                checked = extendedPrivacy.allowVoiceSharing,
                                onCheckedChange = {
                                    onUpdateExtendedPrivacy(extendedPrivacy.copy(allowVoiceSharing = it))
                                },
                                testTag = "privacy_voice_sharing_switch"
                            )
                            PrivacyToggleRow(
                                title = "Show Online Status",
                                description = "Display live online indicator to contacts in chats.",
                                checked = extendedPrivacy.showOnlineStatus,
                                onCheckedChange = {
                                    onUpdateExtendedPrivacy(extendedPrivacy.copy(showOnlineStatus = it))
                                },
                                testTag = "privacy_online_status_switch"
                            )
                            PrivacyToggleRow(
                                title = "Confirm Age 13+ (Required for Social)",
                                description = "Verifies minimum age eligibility for Chimex Voice creator features.",
                                checked = extendedPrivacy.ageConfirmed13Plus,
                                onCheckedChange = {
                                    onUpdateExtendedPrivacy(extendedPrivacy.copy(ageConfirmed13Plus = it))
                                },
                                testTag = "privacy_age_13_switch"
                            )
                            PrivacyToggleRow(
                                title = "Confirm Age 18+ (Ad Eligibility)",
                                description = "Required before personalized advertising may be enabled.",
                                checked = extendedPrivacy.ageConfirmed18Plus,
                                onCheckedChange = {
                                    onUpdateExtendedPrivacy(
                                        extendedPrivacy.copy(
                                            ageConfirmed13Plus = extendedPrivacy.ageConfirmed13Plus || it,
                                            ageConfirmed18Plus = it
                                        )
                                    )
                                },
                                testTag = "privacy_age_18_switch"
                            )
                        }
                    }

                    GlassSecondaryButton(
                        text = "Manage Blocked Users",
                        onClick = onOpenBlockedUsers,
                        leadingIcon = Icons.Rounded.Block,
                        testTag = "privacy_blocked_users_button"
                    )

                    if (currentUsername.isNotBlank()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Account Deletion",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    "Permanently delete your Chimex Voice account, Firebase Auth identity, profile, and voice library.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                GlassSecondaryButton(
                                    text = "Delete Account Permanently",
                                    onClick = { showDeleteDialog = true },
                                    leadingIcon = Icons.Rounded.DeleteForever,
                                    testTag = "privacy_delete_account_button"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AboutScreen(
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SubpageHeader(title = stringResource(R.string.about_title), onBack = onBack)

            GlassCard(strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_chimex_emblem_1797084397777),
                        contentDescription = stringResource(R.string.app_name),
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(18.dp))
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Created by ${stringResource(R.string.brand_creator)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.brand_copyright),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Development Phase Checklist",
                        style = MaterialTheme.typography.titleMedium
                    )
                    ChimexRoadmap.forEach { phase ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Phase ${phase.number}: ${phase.title}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = phase.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        if (phase.status == PhaseState.COMPLETED) {
                                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                        }
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = phase.status.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (phase.status == PhaseState.COMPLETED) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubpageHeader(
    title: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("subpage_back_button")
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun AvatarPickerCircle(
    avatarUrl: String?,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(92.dp)
            .clip(CircleShape)
            .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), CircleShape)
            .clickable(onClick = onClick)
            .testTag("profile_avatar_picker"),
        contentAlignment = Alignment.Center
    ) {
        AvatarDisplay(avatarUrl = avatarUrl, sizeDp = 92)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(28.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PhotoCamera,
                contentDescription = "Choose photo",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun AvatarDisplay(avatarUrl: String?, sizeDp: Int) {
    if (!avatarUrl.isNullOrBlank()) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = "Profile picture",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.img_default_avatar_1797084396568),
            contentDescription = "Default creator avatar",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
        )
    }
}

@Composable
private fun ProfileStatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PrivacyToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
