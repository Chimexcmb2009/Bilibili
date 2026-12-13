package com.example.core

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseException
import com.google.firebase.ai.type.FirebaseAIException
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ServiceDisabledException

object AppCheckDiagnostics {
    @Volatile
    var launchTokenInjected: Boolean = false

    @Volatile
    var activeDebugTokenUuid: String? = null

    @Volatile
    var initError: String? = null
}

object FirebaseAiDiagnostics {
    private const val TAG = "FirebaseAiDiagnostics"

    fun formatAiError(error: Throwable, featureLabel: String): IllegalStateException {
        val rawMessage = buildString {
            var cur: Throwable? = error
            var depth = 0
            while (cur != null && depth < 4) {
                val msg = cur.localizedMessage ?: cur.message
                if (!msg.isNullOrBlank() && msg !in this) {
                    if (isNotEmpty()) append(" | ")
                    append(msg)
                }
                cur = cur.cause
                depth++
            }
        }
        val lower = rawMessage.lowercase()
        runCatching { Log.e(TAG, "$featureLabel failure: $rawMessage", error) }

        val formatted = when {
            "app check" in lower ||
                "appcheck" in lower ||
                "attestation" in lower ||
                ("403" in lower && ("firebase" in lower || "forbidden" in lower || "token" in lower)) -> {
                if (BuildConfig.DEBUG && !AppCheckDiagnostics.launchTokenInjected) {
                    val tokenHint = AppCheckDiagnostics.activeDebugTokenUuid?.let {
                        " Register this device's App Check debug token ($it) in Firebase Console -> App Check, or launch via AI Studio."
                    } ?: " Check Logcat for 'DebugAppCheckProvider' and register the device debug token in Firebase Console -> App Check."
                    "$featureLabel was rejected by Firebase App Check because this sideloaded debug APK has an unregistered debug token.$tokenHint"
                } else {
                    "$featureLabel was rejected by Firebase App Check (403). Verify App Check registration in Firebase Console for this app package."
                }
            }

            error is ServiceDisabledException ||
                "is disabled" in lower ||
                "has not been used in project" in lower ||
                "firebase ai" in lower && "enable" in lower -> {
                "$featureLabel failed because the Firebase AI Logic / Gemini Developer API is not enabled on the Firebase project. Enable Firebase AI Logic in Firebase Console and retry."
            }

            error is InvalidAPIKeyException ||
                "api key not valid" in lower ||
                "invalid api key" in lower -> {
                "$featureLabel failed due to an invalid or restricted Google API key in Firebase configuration (google-services.json)."
            }

            error is QuotaExceededException ||
                "quota" in lower ||
                "resource_exhausted" in lower ||
                "429" in lower -> {
                "$featureLabel hit Gemini API rate or quota limits. Wait a moment and try again."
            }

            error is RequestTimeoutException -> {
                "$featureLabel timed out waiting for Gemini servers. Check your internet connection and retry."
            }

            error is ServerException || error is FirebaseAIException || error is FirebaseException -> {
                val clean = rawMessage.take(260).ifBlank { "Firebase backend returned an unexpected error." }
                "$featureLabel failed: $clean"
            }

            rawMessage.isNotBlank() -> rawMessage.take(260)
            else -> "$featureLabel failed due to an unexpected error."
        }

        return IllegalStateException(formatted, error)
    }
}
