package com.example.ui.auth

import android.content.Context
import android.net.Uri
import android.util.Patterns
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesDataStore
import com.example.data.repository.AuthRepository
import com.example.service.BackendNotConfiguredException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RecoveryStep {
    REQUEST_EMAIL,
    VERIFY_AND_RESET
}

data class AuthUiState(
    val isGoogleLoading: Boolean = false,
    val isEmailLoading: Boolean = false,
    val isOtpLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val isEmailBackendConfigured: Boolean = false,
    val pendingOtpEmail: String = "",
    val pendingFullName: String = "",
    val pendingUsername: String = "",
    val pendingAvatarUri: Uri? = null,
    val resendSecondsRemaining: Int = 0,
    val recoveryStep: RecoveryStep = RecoveryStep.REQUEST_EMAIL,
    val recoveryEmail: String = "",
    val recoveryComplete: Boolean = false
)

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val preferencesDataStore: PreferencesDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(isEmailBackendConfigured = authRepository.isEmailOtpBackendConfigured)
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun markOnboardingSeen() {
        viewModelScope.launch {
            preferencesDataStore.setOnboardingSeen(true)
        }
    }

    fun setPendingAvatar(uri: Uri?) {
        _uiState.update { it.copy(pendingAvatarUri = uri) }
    }

    fun signInWithGoogle(context: Context) {
        if (_uiState.value.isGoogleLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isGoogleLoading = true, errorMessage = null, infoMessage = null) }
            val result = authRepository.signInWithGoogleInteractive(context)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isGoogleLoading = false) }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    val message = if (error is GetCredentialCancellationException) {
                        "Google Sign-In was cancelled. Tap Continue with Google to try again."
                    } else {
                        error.localizedMessage ?: "Google Sign-In failed."
                    }
                    _uiState.update {
                        it.copy(
                            isGoogleLoading = false,
                            errorMessage = message
                        )
                    }
                }
            )
        }
    }

    fun signInWithEmail(email: String, password: String) {
        val cleanEmail = email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid email address.") }
            return
        }
        if (password.length < 8) {
            _uiState.update { it.copy(errorMessage = "Password must be at least 8 characters.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isEmailLoading = true, errorMessage = null, infoMessage = null) }
            val result = authRepository.signInWithEmailViaBackend(cleanEmail, password)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isEmailLoading = false) }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _uiState.update {
                        it.copy(
                            isEmailLoading = false,
                            errorMessage = formatAuthError(error)
                        )
                    }
                }
            )
        }
    }

    fun requestRegistrationOtp(
        fullName: String,
        username: String,
        email: String,
        password: String,
        confirmPassword: String,
        onOtpSent: () -> Unit
    ) {
        val cleanName = fullName.trim()
        val cleanUsername = username.trim().lowercase()
        val cleanEmail = email.trim().lowercase()

        when {
            cleanName.length < 2 -> {
                _uiState.update { it.copy(errorMessage = "Please enter your full name (at least 2 characters).") }
                return
            }
            !Regex("^[a-z0-9_]{3,30}$").matches(cleanUsername) -> {
                _uiState.update { it.copy(errorMessage = "Username must be 3-30 lowercase letters, numbers, or underscores.") }
                return
            }
            !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches() -> {
                _uiState.update { it.copy(errorMessage = "Please enter a valid email address.") }
                return
            }
            password.length < 8 -> {
                _uiState.update { it.copy(errorMessage = "Password must be at least 8 characters.") }
                return
            }
            password != confirmPassword -> {
                _uiState.update { it.copy(errorMessage = "Passwords do not match.") }
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isEmailLoading = true, errorMessage = null, infoMessage = null) }
            val result = authRepository.requestRegistrationOtp(cleanName, cleanUsername, cleanEmail, password)
            result.fold(
                onSuccess = { cooldown ->
                    _uiState.update {
                        it.copy(
                            isEmailLoading = false,
                            pendingOtpEmail = cleanEmail,
                            pendingFullName = cleanName,
                            pendingUsername = cleanUsername,
                            infoMessage = "A 6-digit verification code was sent to $cleanEmail."
                        )
                    }
                    startResendCountdown(cooldown)
                    onOtpSent()
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _uiState.update {
                        it.copy(
                            isEmailLoading = false,
                            errorMessage = formatAuthError(error)
                        )
                    }
                }
            )
        }
    }

    fun resendRegistrationOtp(passwordForResend: String) {
        val state = _uiState.value
        if (state.resendSecondsRemaining > 0 || state.pendingOtpEmail.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isOtpLoading = true, errorMessage = null, infoMessage = null) }
            val result = authRepository.requestRegistrationOtp(
                state.pendingFullName,
                state.pendingUsername,
                state.pendingOtpEmail,
                passwordForResend
            )
            result.fold(
                onSuccess = { cooldown ->
                    _uiState.update {
                        it.copy(
                            isOtpLoading = false,
                            infoMessage = "New 6-digit code sent to ${state.pendingOtpEmail}."
                        )
                    }
                    startResendCountdown(cooldown)
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _uiState.update {
                        it.copy(isOtpLoading = false, errorMessage = formatAuthError(error))
                    }
                }
            )
        }
    }

    fun verifyRegistrationOtp(code: String) {
        val cleanCode = code.trim()
        if (cleanCode.length != 6 || !cleanCode.all { it.isDigit() }) {
            _uiState.update { it.copy(errorMessage = "Enter the complete 6-digit numeric code.") }
            return
        }
        val email = _uiState.value.pendingOtpEmail
        if (email.isBlank()) {
            _uiState.update { it.copy(errorMessage = "No pending registration email found.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isOtpLoading = true, errorMessage = null, infoMessage = null) }
            val result = authRepository.verifyRegistrationOtpAndSignIn(email, cleanCode)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isOtpLoading = false) }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _uiState.update {
                        it.copy(isOtpLoading = false, errorMessage = formatAuthError(error))
                    }
                }
            )
        }
    }

    fun requestRecoveryOtp(email: String) {
        val cleanEmail = email.trim().lowercase()
        if (!Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid email address.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isEmailLoading = true, errorMessage = null, infoMessage = null) }
            val result = authRepository.requestPasswordRecoveryOtp(cleanEmail)
            result.fold(
                onSuccess = { cooldown ->
                    _uiState.update {
                        it.copy(
                            isEmailLoading = false,
                            recoveryEmail = cleanEmail,
                            recoveryStep = RecoveryStep.VERIFY_AND_RESET,
                            recoveryComplete = false,
                            infoMessage = "If an account exists for $cleanEmail, a 6-digit recovery code has been sent."
                        )
                    }
                    startResendCountdown(cooldown)
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _uiState.update {
                        it.copy(isEmailLoading = false, errorMessage = formatAuthError(error))
                    }
                }
            )
        }
    }

    fun confirmPasswordRecovery(code: String, newPassword: String, confirmPassword: String) {
        val cleanCode = code.trim()
        when {
            cleanCode.length != 6 || !cleanCode.all { it.isDigit() } -> {
                _uiState.update { it.copy(errorMessage = "Enter the 6-digit recovery code.") }
                return
            }
            newPassword.length < 8 -> {
                _uiState.update { it.copy(errorMessage = "New password must be at least 8 characters.") }
                return
            }
            newPassword != confirmPassword -> {
                _uiState.update { it.copy(errorMessage = "Passwords do not match.") }
                return
            }
        }
        val email = _uiState.value.recoveryEmail
        viewModelScope.launch {
            _uiState.update { it.copy(isEmailLoading = true, errorMessage = null, infoMessage = null) }
            val result = authRepository.confirmPasswordRecovery(email, cleanCode, newPassword)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isEmailLoading = false,
                            recoveryComplete = true,
                            infoMessage = "Password updated. You can now sign in with your new password."
                        )
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _uiState.update {
                        it.copy(isEmailLoading = false, errorMessage = formatAuthError(error))
                    }
                }
            )
        }
    }

    fun resetRecoveryFlow() {
        _uiState.update {
            it.copy(
                recoveryStep = RecoveryStep.REQUEST_EMAIL,
                recoveryComplete = false,
                errorMessage = null,
                infoMessage = null
            )
        }
    }

    private fun startResendCountdown(seconds: Int) {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            var remaining = seconds.coerceAtLeast(0)
            while (remaining > 0) {
                _uiState.update { it.copy(resendSecondsRemaining = remaining) }
                delay(1000L)
                remaining--
            }
            _uiState.update { it.copy(resendSecondsRemaining = 0) }
        }
    }

    private fun formatAuthError(error: Throwable): String = when (error) {
        is BackendNotConfiguredException -> error.message ?: "Email OTP backend not configured."
        else -> error.localizedMessage ?: "Authentication error occurred."
    }
}
