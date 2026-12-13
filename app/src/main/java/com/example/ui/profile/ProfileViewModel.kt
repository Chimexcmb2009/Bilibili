package com.example.ui.profile

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.UiState
import com.example.core.unwrapFirestoreError
import com.example.data.local.PreferencesDataStore
import com.example.data.repository.AuthRepository
import com.example.data.repository.UserProfileRepository
import com.example.domain.model.PublicCreatorProfile
import com.example.domain.model.UserPrivacySettings
import com.example.domain.model.UserPrivateProfile
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileMutationState(
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val usernameAvailable: Boolean? = null,
    val checkingUsername: Boolean = false
)

class ProfileViewModel(
    private val userProfileRepository: UserProfileRepository,
    private val authRepository: AuthRepository,
    private val preferencesDataStore: PreferencesDataStore,
    val currentUserId: String
) : ViewModel() {

    val privateProfileState: StateFlow<UiState<UserPrivateProfile?>> =
        userProfileRepository.observePrivateProfile(currentUserId)
            .map<UserPrivateProfile?, UiState<UserPrivateProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Failed to observe private profile", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val publicProfileState: StateFlow<UiState<PublicCreatorProfile?>> =
        userProfileRepository.observePublicProfile(currentUserId)
            .map<PublicCreatorProfile?, UiState<PublicCreatorProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Failed to observe public profile", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load creator profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val settingsState: StateFlow<UiState<UserPrivacySettings>> =
        userProfileRepository.observePrivacySettings(currentUserId)
            .map<UserPrivacySettings, UiState<UserPrivacySettings>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Failed to observe privacy settings", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load settings"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    private val _mutationState = MutableStateFlow(ProfileMutationState())
    val mutationState: StateFlow<ProfileMutationState> = _mutationState.asStateFlow()

    fun clearMutationMessages() {
        _mutationState.update { it.copy(errorMessage = null, successMessage = null) }
    }

    fun checkUsernameAvailability(username: String) {
        val normalized = username.trim().lowercase()
        if (!UserProfileRepository.USERNAME_REGEX.matches(normalized)) {
            _mutationState.update { it.copy(usernameAvailable = null, checkingUsername = false) }
            return
        }
        viewModelScope.launch {
            _mutationState.update { it.copy(checkingUsername = true) }
            val result = userProfileRepository.isUsernameAvailable(normalized, currentUserId)
            result.fold(
                onSuccess = { available ->
                    _mutationState.update {
                        it.copy(checkingUsername = false, usernameAvailable = available)
                    }
                },
                onFailure = {
                    _mutationState.update { it.copy(checkingUsername = false, usernameAvailable = null) }
                }
            )
        }
    }

    fun createInitialProfile(
        fullName: String,
        username: String,
        bio: String,
        avatarUrl: String?,
        preferredLanguage: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _mutationState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            val result = userProfileRepository.createInitialProfile(
                fullName = fullName,
                username = username,
                bio = bio,
                avatarUrl = avatarUrl,
                preferredLanguage = preferredLanguage
            )
            result.fold(
                onSuccess = {
                    preferencesDataStore.setPreferredLanguage(preferredLanguage)
                    _mutationState.update {
                        it.copy(isSaving = false, successMessage = "Creator profile created.")
                    }
                    onComplete()
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _mutationState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.localizedMessage ?: "Unable to create profile."
                        )
                    }
                }
            )
        }
    }

    fun updateProfile(
        oldUsername: String,
        fullName: String,
        newUsername: String,
        bio: String,
        avatarUrl: String?,
        preferredLanguage: String,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _mutationState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            val result = userProfileRepository.updateProfile(
                oldUsername = oldUsername,
                fullName = fullName,
                newUsername = newUsername,
                bio = bio,
                avatarUrl = avatarUrl,
                preferredLanguage = preferredLanguage
            )
            result.fold(
                onSuccess = {
                    preferencesDataStore.setPreferredLanguage(preferredLanguage)
                    _mutationState.update {
                        it.copy(isSaving = false, successMessage = "Profile updated.")
                    }
                    onComplete()
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _mutationState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.localizedMessage ?: "Failed to update profile."
                        )
                    }
                }
            )
        }
    }

    fun updatePrivacySettings(settings: UserPrivacySettings) {
        viewModelScope.launch {
            _mutationState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            val result = userProfileRepository.updatePrivacySettings(settings)
            result.fold(
                onSuccess = {
                    _mutationState.update {
                        it.copy(isSaving = false, successMessage = "Privacy & security preferences saved.")
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _mutationState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = error.localizedMessage ?: "Failed to save privacy settings."
                        )
                    }
                }
            )
        }
    }

    fun updateThemeMode(mode: ThemeMode, currentSettings: UserPrivacySettings?) {
        viewModelScope.launch {
            preferencesDataStore.setThemeMode(mode)
            if (currentSettings != null) {
                userProfileRepository.updatePrivacySettings(
                    currentSettings.copy(themeMode = mode.key)
                )
            }
        }
    }

    fun signOut(context: Context) {
        viewModelScope.launch {
            authRepository.signOut(context)
        }
    }

    private companion object {
        const val TAG = "ProfileVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
