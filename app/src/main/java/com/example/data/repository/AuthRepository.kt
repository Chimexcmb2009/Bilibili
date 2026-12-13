package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.service.AuthTokenResponse
import com.example.service.BackendNotConfiguredException
import com.example.service.ChimexBackendClient
import com.example.service.ConfirmRecoveryPayload
import com.example.service.EmailLoginPayload
import com.example.service.RequestRecoveryOtpPayload
import com.example.service.RequestRegisterOtpPayload
import com.example.service.VerifyRegisterOtpPayload
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val TAG = "AuthRepository"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class AuthRepository(
    private val auth: FirebaseAuth = Firebase.auth
) {
    val currentUser: FirebaseUser?
        get() = auth.currentUser

    val isEmailOtpBackendConfigured: Boolean
        get() = ChimexBackendClient.isEmailOtpBackendConfigured

    fun observeAuthState(): Flow<FirebaseUser?> = auth.authStateFlow()

    suspend fun attemptAutoSignIn(context: Context): Boolean {
        if (auth.currentUser != null) return true
        val activity = context.findActivity() ?: return false
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return false
        }
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Silent auto sign-in unavailable: ${e.message}")
            false
        }
    }

    suspend fun signInWithGoogleInteractive(context: Context): Result<FirebaseUser> {
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Unable to launch Google Sign-In without an Activity context."))
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return Result.failure(IllegalStateException("Google Sign-In configuration missing: default_web_client_id not found."))
        }

        val credentialManager = CredentialManager.create(context)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authResult = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                val user = authResult.user
                    ?: return Result.failure(IllegalStateException("Authentication succeeded but user record was null."))
                Result.success(user)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type received."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    suspend fun requestRegistrationOtp(
        fullName: String,
        username: String,
        email: String,
        password: String
    ): Result<Int> {
        val api = ChimexBackendClient.createAuthApiOrNull()
            ?: return Result.failure(BackendNotConfiguredException())
        return try {
            val response = api.requestRegistrationOtp(
                RequestRegisterOtpPayload(fullName.trim(), username.trim().lowercase(), email.trim().lowercase(), password)
            )
            if (response.isSuccessful && response.body()?.ok == true) {
                Result.success(response.body()?.resendCooldownSeconds ?: 60)
            } else {
                Result.failure(IllegalStateException(extractError(response.errorBody()?.string(), response.body()?.error)))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun verifyRegistrationOtpAndSignIn(email: String, code: String): Result<AuthTokenResponse> {
        val api = ChimexBackendClient.createAuthApiOrNull()
            ?: return Result.failure(BackendNotConfiguredException())
        return try {
            val response = api.verifyRegistrationOtp(VerifyRegisterOtpPayload(email.trim().lowercase(), code.trim()))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true && !body.customToken.isNullOrBlank()) {
                auth.signInWithCustomToken(body.customToken).await()
                Result.success(body)
            } else {
                Result.failure(IllegalStateException(extractError(response.errorBody()?.string(), body?.error)))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signInWithEmailViaBackend(email: String, password: String): Result<FirebaseUser> {
        val api = ChimexBackendClient.createAuthApiOrNull()
            ?: return Result.failure(BackendNotConfiguredException())
        return try {
            val response = api.loginWithEmail(EmailLoginPayload(email.trim().lowercase(), password))
            val body = response.body()
            if (response.isSuccessful && body?.ok == true && !body.customToken.isNullOrBlank()) {
                val result = auth.signInWithCustomToken(body.customToken).await()
                val user = result.user ?: return Result.failure(IllegalStateException("Signed-in user was null."))
                Result.success(user)
            } else {
                Result.failure(IllegalStateException(extractError(response.errorBody()?.string(), body?.error)))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun requestPasswordRecoveryOtp(email: String): Result<Int> {
        val api = ChimexBackendClient.createAuthApiOrNull()
            ?: return Result.failure(BackendNotConfiguredException())
        return try {
            val response = api.requestRecoveryOtp(RequestRecoveryOtpPayload(email.trim().lowercase()))
            if (response.isSuccessful && response.body()?.ok == true) {
                Result.success(response.body()?.resendCooldownSeconds ?: 60)
            } else {
                Result.failure(IllegalStateException(extractError(response.errorBody()?.string(), response.body()?.error)))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun confirmPasswordRecovery(email: String, code: String, newPassword: String): Result<Unit> {
        val api = ChimexBackendClient.createAuthApiOrNull()
            ?: return Result.failure(BackendNotConfiguredException())
        return try {
            val response = api.confirmPasswordRecovery(
                ConfirmRecoveryPayload(email.trim().lowercase(), code.trim(), newPassword)
            )
            if (response.isSuccessful && response.body()?.ok == true) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException(extractError(response.errorBody()?.string(), response.body()?.error)))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context.applicationContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                auth.signOut()
            }
        }
    }

    private fun extractError(rawErrorBody: String?, bodyError: String?): String {
        if (!bodyError.isNullOrBlank()) return bodyError
        if (!rawErrorBody.isNullOrBlank()) {
            return try {
                JSONObject(rawErrorBody).optString("error").ifBlank { "Authentication request failed." }
            } catch (_: Exception) {
                "Authentication request failed."
            }
        }
        return "Authentication request failed."
    }
}
