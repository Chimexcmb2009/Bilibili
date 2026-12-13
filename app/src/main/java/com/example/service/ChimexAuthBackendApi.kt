package com.example.service

import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class RequestRegisterOtpPayload(
    val fullName: String,
    val username: String,
    val email: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class VerifyRegisterOtpPayload(
    val email: String,
    val code: String
)

@JsonClass(generateAdapter = true)
data class EmailLoginPayload(
    val email: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class RequestRecoveryOtpPayload(
    val email: String
)

@JsonClass(generateAdapter = true)
data class ConfirmRecoveryPayload(
    val email: String,
    val code: String,
    val newPassword: String
)

@JsonClass(generateAdapter = true)
data class OtpDispatchResponse(
    val ok: Boolean = false,
    val resendCooldownSeconds: Int = 60,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class AuthTokenResponse(
    val ok: Boolean = false,
    val customToken: String? = null,
    val uid: String? = null,
    val fullName: String? = null,
    val username: String? = null,
    val email: String? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class ExtractAudioPayload(
    val fileName: String,
    val mimeType: String,
    val mediaBase64: String
)

@JsonClass(generateAdapter = true)
data class ExtractAudioResponse(
    val ok: Boolean = false,
    val extractedVia: String? = null,
    val audioBase64: String? = null,
    val audioMimeType: String? = null,
    val durationMs: Long = 0L,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class PushNotificationPayload(
    val targetUid: String,
    val title: String,
    val body: String,
    val type: String,
    val referenceId: String = ""
)

@JsonClass(generateAdapter = true)
data class PushNotificationResponse(
    val ok: Boolean = false,
    val sentCount: Int = 0,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class IceServerConfigDto(
    val urls: List<String> = emptyList(),
    val username: String? = null,
    val credential: String? = null
)

@JsonClass(generateAdapter = true)
data class IceConfigResponse(
    val ok: Boolean = false,
    val iceServers: List<IceServerConfigDto> = emptyList()
)

interface ChimexAuthBackendApi {
    @POST("auth/register/request-otp")
    suspend fun requestRegistrationOtp(@Body payload: RequestRegisterOtpPayload): Response<OtpDispatchResponse>

    @POST("auth/register/verify-otp")
    suspend fun verifyRegistrationOtp(@Body payload: VerifyRegisterOtpPayload): Response<AuthTokenResponse>

    @POST("auth/login")
    suspend fun loginWithEmail(@Body payload: EmailLoginPayload): Response<AuthTokenResponse>

    @POST("auth/recover/request-otp")
    suspend fun requestRecoveryOtp(@Body payload: RequestRecoveryOtpPayload): Response<OtpDispatchResponse>

    @POST("auth/recover/confirm")
    suspend fun confirmPasswordRecovery(@Body payload: ConfirmRecoveryPayload): Response<OtpDispatchResponse>

    @POST("voices/extract-audio")
    suspend fun extractAudioFromMedia(
        @retrofit2.http.Header("Authorization") bearerAuth: String,
        @Body payload: ExtractAudioPayload
    ): Response<ExtractAudioResponse>

    @POST("notifications/send")
    suspend fun sendPushNotification(
        @retrofit2.http.Header("Authorization") bearerAuth: String,
        @Body payload: PushNotificationPayload
    ): Response<PushNotificationResponse>

    @POST("rtc/ice-config")
    suspend fun fetchIceConfig(
        @retrofit2.http.Header("Authorization") bearerAuth: String
    ): Response<IceConfigResponse>

    @POST("account/delete")
    suspend fun deleteAccountOnBackend(
        @retrofit2.http.Header("Authorization") bearerAuth: String
    ): Response<OtpDispatchResponse>
}

class BackendNotConfiguredException(
    message: String = "Email OTP Cloud Function URL is not configured yet. Deploy backend/functions and set CHIMEX_FUNCTIONS_BASE_URL in AI Studio Secrets, or sign in with Google."
) : IllegalStateException(message)

object ChimexBackendClient {
    val isEmailOtpBackendConfigured: Boolean
        get() = BuildConfig.CHIMEX_FUNCTIONS_BASE_URL.trim().startsWith("https://")

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    fun createAuthApiOrNull(): ChimexAuthBackendApi? {
        val rawUrl = BuildConfig.CHIMEX_FUNCTIONS_BASE_URL.trim()
        if (!rawUrl.startsWith("https://")) return null
        val normalized = if (rawUrl.endsWith("/")) rawUrl else "$rawUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ChimexAuthBackendApi::class.java)
    }
}
