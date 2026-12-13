package com.example.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ModerationAndSafetyRepository
import com.example.data.repository.UserProfileRepository
import com.example.domain.model.ExtendedCreatorPrivacy
import com.example.domain.model.InAppNotification
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionRecord
import com.example.domain.model.UserBlockRecord
import com.example.domain.model.UserPrivateProfile
import com.example.service.monetization.AdConfigurationStatus
import com.example.service.monetization.MonetizationManager
import com.example.service.notifications.ChimexNotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SafetyMonetizationUiState(
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class NotificationsAndSafetyViewModel(
    private val notificationHelper: ChimexNotificationHelper,
    private val safetyRepository: ModerationAndSafetyRepository,
    private val userProfileRepository: UserProfileRepository,
    private val monetizationManager: MonetizationManager,
    val currentUserId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(SafetyMonetizationUiState())
    val uiState: StateFlow<SafetyMonetizationUiState> = _uiState.asStateFlow()

    val notifications: StateFlow<List<InAppNotification>> =
        notificationHelper.observeMyNotifications()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val unreadCount: StateFlow<Int> = notifications
        .map { list -> list.count { !it.read } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val blockedUsers: StateFlow<List<UserBlockRecord>> =
        safetyRepository.observeBlockedUsers()
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val extendedPrivacy: StateFlow<ExtendedCreatorPrivacy> =
        userProfileRepository.observeExtendedPrivacy(currentUserId)
            .catch { emit(ExtendedCreatorPrivacy()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExtendedCreatorPrivacy())

    val subscription: StateFlow<SubscriptionRecord> =
        monetizationManager.observeSubscription()
            .catch { emit(SubscriptionRecord(userId = currentUserId, planId = SubscriptionPlan.FREE.id)) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                SubscriptionRecord(userId = currentUserId, planId = SubscriptionPlan.FREE.id)
            )

    val adStatus: AdConfigurationStatus = monetizationManager.getAdStatus()

    init {
        viewModelScope.launch {
            notificationHelper.registerCurrentFcmToken()
            monetizationManager.initializeAdsIfConfigured()
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun registerPushToken() {
        viewModelScope.launch {
            notificationHelper.registerCurrentFcmToken()
            _uiState.update { it.copy(statusMessage = "Push notifications synchronized.") }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            notificationHelper.markAsRead(notificationId)
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            notificationHelper.markAllRead(notifications.value)
        }
    }

    fun emitStudioGenerationNotification(clipTitle: String, generationId: String) {
        viewModelScope.launch {
            notificationHelper.dispatchNotification(
                targetUid = currentUserId,
                actorName = "Chimex Studio",
                type = "voice_ready",
                title = "Voice Audio Ready",
                body = "'$clipTitle' has been exported to your Personal Library.",
                referenceId = generationId,
                alsoPostLocalIfSelf = true
            )
        }
    }

    fun emitVoiceCloneReadyNotification(voiceName: String, voiceId: String) {
        viewModelScope.launch {
            notificationHelper.dispatchNotification(
                targetUid = currentUserId,
                actorName = "Voice Cloning Studio",
                type = "clone_ready",
                title = "Custom Voice Created",
                body = "'$voiceName' is ready to synthesize in AI Voice Studio.",
                referenceId = voiceId,
                alsoPostLocalIfSelf = true
            )
        }
    }

    fun updateExtendedPrivacy(
        profile: UserPrivateProfile,
        privateAccount: Boolean,
        updated: ExtendedCreatorPrivacy
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            userProfileRepository.updateExtendedPrivacy(profile, privateAccount, updated)
                .onSuccess {
                    _uiState.update {
                        it.copy(isBusy = false, statusMessage = "Creator privacy & age settings saved.")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage) }
                }
        }
    }

    fun syncCreatorDirectoryAndPresence(profile: UserPrivateProfile, privateAccount: Boolean) {
        viewModelScope.launch {
            userProfileRepository.ensureCreatorDirectorySynced(profile, privateAccount)
            userProfileRepository.updatePresence(online = true, showOnlineStatus = extendedPrivacy.value.showOnlineStatus)
        }
    }

    fun unblockUser(blockedUid: String) {
        viewModelScope.launch {
            safetyRepository.unblockUser(blockedUid)
                .onSuccess { _uiState.update { it.copy(statusMessage = "User unblocked.") } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.localizedMessage) } }
        }
    }

    fun selectSubscriptionPlan(plan: SubscriptionPlan) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            monetizationManager.selectSubscriptionPlan(plan)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = if (plan == SubscriptionPlan.FREE) {
                                "Active plan: Chimex Free."
                            } else {
                                "Plan preference '${plan.title}' saved (Google Play Billing integration required for live charge)."
                            }
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage) }
                }
        }
    }

    fun deleteAccount(username: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            safetyRepository.deleteAccountCompletely(username)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false) }
                    onDeleted()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = err.localizedMessage
                                ?: "Account deletion failed. You may need to sign out and sign in again to re-authenticate."
                        )
                    }
                }
        }
    }
}
