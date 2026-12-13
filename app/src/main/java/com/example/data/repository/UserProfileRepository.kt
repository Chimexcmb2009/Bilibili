package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.unwrapFirestoreError
import com.example.domain.model.CreatorDirectoryEntry
import com.example.domain.model.ExtendedCreatorPrivacy
import com.example.domain.model.PresenceRecord
import com.example.domain.model.PublicCreatorProfile
import com.example.domain.model.UserPrivacySettings
import com.example.domain.model.UserPrivateProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserProfileRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    fun observePrivateProfile(userId: String): Flow<UserPrivateProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile observation." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserPrivateProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observePublicProfile(userId: String): Flow<PublicCreatorProfile?> = flow {
        requireUserId()
        val path = "public_profiles/$userId"
        emitAll(
            db.collection("public_profiles").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            PublicCreatorProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observePrivacySettings(userId: String): Flow<UserPrivacySettings> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user settings observation." }
        val path = "users/$uid/preferences/settings"
        emitAll(
            db.collection("users").document(uid)
                .collection("preferences").document("settings")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserPrivacySettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: UserPrivacySettings(userId = uid)
                    } else {
                        UserPrivacySettings(userId = uid)
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun isUsernameAvailable(username: String, currentUid: String): Result<Boolean> {
        val normalized = username.trim().lowercase()
        val path = "usernames/$normalized"
        return try {
            requireUserId()
            require(USERNAME_REGEX.matches(normalized)) {
                "Username must be 3-30 lowercase letters, numbers, or underscores."
            }
            val snap = db.collection("usernames").document(normalized).get().await()
            val available = !snap.exists() || snap.getString("userId") == currentUid
            Result.success(available)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createInitialProfile(
        fullName: String,
        username: String,
        bio: String,
        avatarUrl: String?,
        preferredLanguage: String
    ): Result<Unit> {
        val currentUser = auth.currentUser
        val uid = currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before creating a profile."))
        val normalizedName = fullName.trim()
        val normalizedUsername = username.trim().lowercase()
        val normalizedBio = bio.trim()
        val email = currentUser.email?.trim().orEmpty().ifBlank { "$uid@users.chimexvoice.app" }

        return try {
            require(normalizedName.length in 1..80) { "Full name must be 1-80 characters." }
            require(USERNAME_REGEX.matches(normalizedUsername)) {
                "Username must be 3-30 lowercase letters, numbers, or underscores."
            }
            require(normalizedBio.length <= 240) { "Bio must be 240 characters or less." }

            val usernameDoc = db.collection("usernames").document(normalizedUsername).get().await()
            if (usernameDoc.exists() && usernameDoc.getString("userId") != uid) {
                return Result.failure(IllegalStateException("Username @$normalizedUsername is already taken."))
            }

            val batch = db.batch()
            if (!usernameDoc.exists()) {
                batch.set(
                    db.collection("usernames").document(normalizedUsername),
                    mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val sanitizedAvatar = avatarUrl?.trim()?.takeIf { it.isNotEmpty() && it.length <= 500 }

            val privatePayload = mapOf(
                "userId" to uid,
                "fullName" to normalizedName,
                "username" to normalizedUsername,
                "email" to email,
                "bio" to normalizedBio.ifEmpty { null },
                "avatarUrl" to sanitizedAvatar,
                "preferredLanguage" to preferredLanguage.ifBlank { "en-US" },
                "emailVerified" to currentUser.isEmailVerified,
                "onboardingCompleted" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val publicPayload = mapOf(
                "userId" to uid,
                "fullName" to normalizedName,
                "username" to normalizedUsername,
                "bio" to normalizedBio.ifEmpty { null },
                "avatarUrl" to sanitizedAvatar,
                "verified" to false,
                "followersCount" to 0L,
                "followingCount" to 0L,
                "voicesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val settingsPayload = mapOf(
                "userId" to uid,
                "privateAccount" to true,
                "allowStrangerMessages" to false,
                "friendsOnlyCalls" to true,
                "personalizedAdsEligible" to false,
                "themeMode" to "system",
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val directoryPayload = mapOf(
                "userId" to uid,
                "fullName" to normalizedName,
                "username" to normalizedUsername,
                "bio" to normalizedBio.ifEmpty { null },
                "avatarUrl" to sanitizedAvatar,
                "verified" to false,
                "privateAccount" to true,
                "allowVoiceSharing" to true,
                "ageConfirmed" to false,
                "ageConfirmed18Plus" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            batch.set(db.collection("users").document(uid), privatePayload)
            batch.set(db.collection("public_profiles").document(uid), publicPayload)
            batch.set(db.collection("creator_directory").document(uid), directoryPayload)
            batch.set(
                db.collection("users").document(uid).collection("preferences").document("settings"),
                settingsPayload
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        oldUsername: String,
        fullName: String,
        newUsername: String,
        bio: String,
        avatarUrl: String?,
        preferredLanguage: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before updating profile."))
        val normalizedName = fullName.trim()
        val normalizedNewUsername = newUsername.trim().lowercase()
        val normalizedOldUsername = oldUsername.trim().lowercase()
        val normalizedBio = bio.trim()

        return try {
            require(normalizedName.length in 1..80) { "Full name must be 1-80 characters." }
            require(USERNAME_REGEX.matches(normalizedNewUsername)) {
                "Username must be 3-30 lowercase letters, numbers, or underscores."
            }
            require(normalizedBio.length <= 240) { "Bio must be 240 characters or less." }

            val usernameChanged = normalizedNewUsername != normalizedOldUsername
            if (usernameChanged) {
                val claimSnap = db.collection("usernames").document(normalizedNewUsername).get().await()
                if (claimSnap.exists() && claimSnap.getString("userId") != uid) {
                    return Result.failure(IllegalStateException("Username @$normalizedNewUsername is already taken."))
                }
            }

            val batch = db.batch()
            if (usernameChanged) {
                batch.set(
                    db.collection("usernames").document(normalizedNewUsername),
                    mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                if (normalizedOldUsername.isNotBlank()) {
                    batch.delete(db.collection("usernames").document(normalizedOldUsername))
                }
            }

            val sanitizedAvatar = avatarUrl?.trim()?.takeIf { it.isNotEmpty() && it.length <= 500 }

            val privateUpdate = mutableMapOf<String, Any>(
                "fullName" to normalizedName,
                "username" to normalizedNewUsername,
                "bio" to normalizedBio,
                "preferredLanguage" to preferredLanguage.ifBlank { "en-US" },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sanitizedAvatar != null) {
                privateUpdate["avatarUrl"] = sanitizedAvatar
            }

            val publicUpdate = mutableMapOf<String, Any>(
                "fullName" to normalizedName,
                "username" to normalizedNewUsername,
                "bio" to normalizedBio,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sanitizedAvatar != null) {
                publicUpdate["avatarUrl"] = sanitizedAvatar
            }

            batch.update(db.collection("users").document(uid), privateUpdate)
            batch.update(db.collection("public_profiles").document(uid), publicUpdate)
            batch.set(
                db.collection("creator_directory").document(uid),
                publicUpdate + mapOf(
                    "userId" to uid,
                    "verified" to false
                ),
                com.google.firebase.firestore.SetOptions.merge()
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updatePrivacySettings(settings: UserPrivacySettings): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before updating settings."))
        val path = "users/$uid/preferences/settings"
        return try {
            val docRef = db.collection("users").document(uid)
                .collection("preferences").document("settings")
            val snap = docRef.get().await()
            val payload = mapOf(
                "userId" to uid,
                "privateAccount" to settings.privateAccount,
                "allowStrangerMessages" to settings.allowStrangerMessages,
                "friendsOnlyCalls" to settings.friendsOnlyCalls,
                "personalizedAdsEligible" to settings.personalizedAdsEligible,
                "themeMode" to settings.themeMode,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "privateAccount" to settings.privateAccount,
                        "allowStrangerMessages" to settings.allowStrangerMessages,
                        "friendsOnlyCalls" to settings.friendsOnlyCalls,
                        "personalizedAdsEligible" to settings.personalizedAdsEligible,
                        "themeMode" to settings.themeMode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(payload).await()
            }
            runCatching {
                db.collection("creator_directory").document(uid).update(
                    mapOf(
                        "privateAccount" to settings.privateAccount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeExtendedPrivacy(userId: String): Flow<ExtendedCreatorPrivacy> {
        val dirFlow = db.collection("creator_directory").document(userId).snapshots()
            .map { snap ->
                snap.toObject(
                    CreatorDirectoryEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) to (snap.getBoolean("ageConfirmed18Plus") ?: false)
            }
            .catch { emit(null to false) }

        val presenceFlow = db.collection("presence").document(userId).snapshots()
            .map { snap -> snap.toObject(PresenceRecord::class.java) }
            .catch { emit(null) }

        return combine(dirFlow, presenceFlow) { (dir, age18), presence ->
            ExtendedCreatorPrivacy(
                allowVoiceSharing = dir?.allowVoiceSharing ?: true,
                showOnlineStatus = presence?.showOnlineStatus ?: true,
                ageConfirmed13Plus = dir?.ageConfirmed ?: false,
                ageConfirmed18Plus = age18
            )
        }
    }

    suspend fun ensureCreatorDirectorySynced(
        profile: UserPrivateProfile,
        privateAccount: Boolean
    ) {
        val uid = auth.currentUser?.uid ?: return
        if (uid != profile.userId) return
        runCatching {
            val ref = db.collection("creator_directory").document(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "fullName" to profile.fullName.take(80),
                        "username" to profile.username.take(30),
                        "bio" to profile.bio.take(240),
                        "avatarUrl" to profile.avatarUrl.take(500),
                        "verified" to false,
                        "privateAccount" to privateAccount,
                        "allowVoiceSharing" to true,
                        "ageConfirmed" to false,
                        "ageConfirmed18Plus" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun updateExtendedPrivacy(
        profile: UserPrivateProfile,
        privateAccount: Boolean,
        extended: ExtendedCreatorPrivacy
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in required."))
        return try {
            db.collection("creator_directory").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "fullName" to profile.fullName.take(80),
                    "username" to profile.username.take(30),
                    "bio" to profile.bio.take(240),
                    "avatarUrl" to profile.avatarUrl.take(500),
                    "verified" to false,
                    "privateAccount" to privateAccount,
                    "allowVoiceSharing" to extended.allowVoiceSharing,
                    "ageConfirmed" to extended.ageConfirmed13Plus,
                    "ageConfirmed18Plus" to extended.ageConfirmed18Plus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            updatePresence(online = true, showOnlineStatus = extended.showOnlineStatus)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updatePresence(online: Boolean, showOnlineStatus: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            db.collection("presence").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "online" to (online && showOnlineStatus),
                    "showOnlineStatus" to showOnlineStatus,
                    "lastSeenAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    companion object {
        val USERNAME_REGEX = Regex("^[a-z0-9_]{3,30}$")
    }
}
