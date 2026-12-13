package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.UserBlockRecord
import com.example.service.ChimexBackendClient
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ModerationAndSafetyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Sign in required.")

    fun observeBlockedUsers(): Flow<List<UserBlockRecord>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("blocks")
                .whereEqualTo("blockerUid", uid)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            UserBlockRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "blocks") }
                    throw error
                }
        )
    }

    suspend fun blockUser(
        blockedUid: String,
        blockedName: String,
        blockedUsername: String
    ): Result<Unit> {
        val uid = requireUid()
        if (uid == blockedUid) return Result.failure(IllegalArgumentException("Cannot block yourself."))
        val blockId = "${uid}_${blockedUid}"
        return try {
            db.collection("blocks").document(blockId)
                .set(
                    mapOf(
                        "blockerUid" to uid,
                        "blockedUid" to blockedUid,
                        "blockedName" to blockedName.take(80),
                        "blockedUsername" to blockedUsername.take(30),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "blocks/$blockId")
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        val uid = requireUid()
        val blockId = "${uid}_${blockedUid}"
        return try {
            db.collection("blocks").document(blockId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitReport(
        targetType: String,
        targetId: String,
        reason: String,
        details: String = ""
    ): Result<Unit> {
        val uid = requireUid()
        return try {
            val cleanReason = reason.trim()
            require(cleanReason.length in 3..120) { "Report reason must be 3-120 characters." }
            val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            db.collection("reports").document(reportId)
                .set(
                    mapOf(
                        "reporterUid" to uid,
                        "targetType" to targetType,
                        "targetId" to targetId.take(128),
                        "reason" to cleanReason,
                        "details" to details.trim().take(500),
                        "status" to "submitted",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports")
            Result.failure(e)
        }
    }

    suspend fun deleteAccountCompletely(currentUsername: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in."))
        val uid = user.uid
        return try {
            // Try backend recursive deletion endpoint first if configured
            val api = ChimexBackendClient.createAuthApiOrNull()
            val idToken = runCatching { user.getIdToken(false).await().token }.getOrNull()
            var backendDeletedAuth = false
            if (api != null && !idToken.isNullOrBlank()) {
                val res = runCatching { api.deleteAccountOnBackend("Bearer $idToken") }.getOrNull()
                if (res != null && res.isSuccessful && res.body()?.ok == true) {
                    backendDeletedAuth = true
                }
            }

            if (!backendDeletedAuth) {
                // Client-side cleanup within owner Firestore rules before removing Auth user
                val subcollections = listOf(
                    "generations", "saved_voices", "custom_voices",
                    "notifications", "fcm_tokens", "subscriptions", "preferences"
                )
                subcollections.forEach { sub ->
                    val docs = runCatching {
                        db.collection("users").document(uid).collection(sub).limit(100).get().await()
                    }.getOrNull()
                    docs?.documents?.forEach { doc ->
                        runCatching { doc.reference.delete().await() }
                    }
                }
                if (currentUsername.isNotBlank()) {
                    runCatching { db.collection("usernames").document(currentUsername).delete().await() }
                }
                runCatching { db.collection("presence").document(uid).delete().await() }
                runCatching { db.collection("creator_directory").document(uid).delete().await() }
                runCatching { db.collection("public_profiles").document(uid).delete().await() }
                runCatching { db.collection("users").document(uid).delete().await() }
                user.delete().await()
            } else {
                auth.signOut()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
