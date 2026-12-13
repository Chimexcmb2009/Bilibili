package com.example.data.repository

import android.content.Context
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.core.unwrapFirestoreError
import com.example.domain.model.AudioGenerationRecord
import com.example.domain.model.CustomVoiceRecord
import com.example.domain.model.SavedVoiceRecord
import com.example.domain.model.VoiceCatalogItem
import com.example.domain.model.VoiceSampleSourceType
import com.example.service.voice.Mp3AudioExporter
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VoiceLibraryRepository(
    private val context: Context,
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in to access library data.")

    fun observeGenerations(userId: String): Flow<List<AudioGenerationRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user generations observation." }
        val path = "users/$uid/generations"
        emitAll(
            db.collection("users").document(uid)
                .collection("generations")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            AudioGenerationRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSavedVoices(userId: String): Flow<List<SavedVoiceRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user saved voices observation." }
        val path = "users/$uid/saved_voices"
        emitAll(
            db.collection("users").document(uid)
                .collection("saved_voices")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            SavedVoiceRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveGeneration(
        generationId: String,
        record: AudioGenerationRecord
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before saving audio."))
        val safeDocId = sanitizeDocId(generationId)
        val path = "users/$uid/generations/$safeDocId"
        return try {
            val cleanTitle = record.title.trim().take(120).ifBlank { "Chimex Voice Clip" }
            val cleanText = record.text.trim().take(10_000)
            val cleanStyle = record.styleDirection.trim().take(160)
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "title" to cleanTitle,
                "text" to cleanText,
                "providerId" to record.providerId,
                "voiceId" to record.voiceId.take(128),
                "voiceName" to record.voiceName.take(80).ifBlank { "Voice" },
                "languageCode" to record.languageCode.take(16).ifBlank { "en-US" },
                "speed" to record.speed.coerceIn(0.5, 2.0),
                "pitch" to record.pitch.coerceIn(0.5, 2.0),
                "durationMs" to record.durationMs.coerceIn(0L, 3_600_000L),
                "format" to record.format.takeIf { it == "mp3" || it == "wav" }.orEmpty().ifBlank { "mp3" },
                "fileName" to record.fileName.take(128),
                "fileSizeBytes" to record.fileSizeBytes.coerceAtLeast(0L),
                "favorite" to record.favorite,
                "downloaded" to record.downloaded,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanStyle.isNotEmpty()) {
                payload["styleDirection"] = cleanStyle
            }
            db.collection("users").document(uid)
                .collection("generations").document(safeDocId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun setFavorite(generationId: String, favorite: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val safeDocId = sanitizeDocId(generationId)
        val path = "users/$uid/generations/$safeDocId"
        return try {
            db.collection("users").document(uid)
                .collection("generations").document(safeDocId)
                .update(
                    mapOf(
                        "favorite" to favorite,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markDownloaded(generationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val safeDocId = sanitizeDocId(generationId)
        val path = "users/$uid/generations/$safeDocId"
        return try {
            db.collection("users").document(uid)
                .collection("generations").document(safeDocId)
                .update(
                    mapOf(
                        "downloaded" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameGeneration(generationId: String, newTitle: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val cleanTitle = newTitle.trim().take(120)
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Title cannot be empty."))
        }
        val safeDocId = sanitizeDocId(generationId)
        val path = "users/$uid/generations/$safeDocId"
        return try {
            db.collection("users").document(uid)
                .collection("generations").document(safeDocId)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGeneration(record: AudioGenerationRecord): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val safeDocId = sanitizeDocId(record.docId)
        val path = "users/$uid/generations/$safeDocId"
        return try {
            db.collection("users").document(uid)
                .collection("generations").document(safeDocId)
                .delete()
                .await()
            if (record.fileName.isNotBlank()) {
                val localFile = Mp3AudioExporter.resolveAudioFile(context, record.fileName)
                if (localFile.exists()) {
                    localFile.delete()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveVoice(voice: VoiceCatalogItem): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val safeDocId = sanitizeDocId(voice.id)
        val path = "users/$uid/saved_voices/$safeDocId"
        return try {
            db.collection("users").document(uid)
                .collection("saved_voices").document(safeDocId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "voiceId" to voice.voiceId.take(128),
                        "providerId" to voice.providerId.id,
                        "name" to voice.name.take(80),
                        "languageCode" to voice.defaultLanguageCode.take(16).ifBlank { "en-US" },
                        "accent" to voice.accentLabel.take(64).ifBlank { "Standard" },
                        "toneLabel" to voice.toneLabel.take(80).ifBlank { "Neural Voice" },
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeSavedVoice(docIdOrVoiceId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val safeDocId = sanitizeDocId(docIdOrVoiceId)
        val path = "users/$uid/saved_voices/$safeDocId"
        return try {
            db.collection("users").document(uid)
                .collection("saved_voices").document(safeDocId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeCustomVoices(userId: String): Flow<List<CustomVoiceRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user custom voices observation." }
        val path = "users/$uid/custom_voices"
        emitAll(
            db.collection("users").document(uid)
                .collection("custom_voices")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        doc.toObject(
                            CustomVoiceRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveCustomVoice(voiceId: String, record: CustomVoiceRecord): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in before saving a custom voice."))
        if (!record.consentAttested) {
            return Result.failure(IllegalArgumentException("Voice consent verification must be confirmed."))
        }
        val safeDocId = sanitizeDocId(voiceId)
        val path = "users/$uid/custom_voices/$safeDocId"
        return try {
            val cleanName = record.name.trim().take(80).ifBlank { "My Custom Voice" }
            val cleanSource = VoiceSampleSourceType.fromId(record.sourceType).id
            val cleanGender = record.gender.takeIf { it in listOf("Female", "Male", "Neutral") } ?: "Neutral"
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "sourceType" to cleanSource,
                "baseVoiceId" to record.baseVoiceId.trim().take(80).ifBlank { "Kore" },
                "languageCode" to record.languageCode.trim().take(16).ifBlank { "en-US" },
                "accent" to record.accent.trim().take(64).ifBlank { "Neutral" },
                "gender" to cleanGender,
                "vocalTimbre" to record.vocalTimbre.trim().take(120).ifBlank { "Studio Custom Timbre" },
                "stylePrompt" to record.stylePrompt.trim().take(160).ifBlank { "natural expressive studio narration" },
                "sampleFileName" to record.sampleFileName.trim().take(128).ifBlank { "sample.mp3" },
                "sampleDurationMs" to record.sampleDurationMs.coerceIn(1_000L, 300_000L),
                "qualityScore" to record.qualityScore.coerceIn(0, 100),
                "qualityLabel" to record.qualityLabel.trim().take(40).ifBlank { "Good" },
                "snrDb" to record.snrDb.coerceIn(0.0, 120.0),
                "consentAttested" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .collection("custom_voices").document(safeDocId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameCustomVoice(voiceId: String, newName: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val cleanName = newName.trim().take(80)
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Voice name cannot be empty."))
        }
        val safeDocId = sanitizeDocId(voiceId)
        val path = "users/$uid/custom_voices/$safeDocId"
        return try {
            db.collection("users").document(uid)
                .collection("custom_voices").document(safeDocId)
                .update(
                    mapOf(
                        "name" to cleanName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomVoice(record: CustomVoiceRecord): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User must be signed in."))
        val safeDocId = sanitizeDocId(record.docId)
        val path = "users/$uid/custom_voices/$safeDocId"
        return try {
            db.collection("users").document(uid)
                .collection("custom_voices").document(safeDocId)
                .delete()
                .await()
            if (record.sampleFileName.isNotBlank()) {
                val localFile = Mp3AudioExporter.resolveAudioFile(context, record.sampleFileName)
                if (localFile.exists()) {
                    localFile.delete()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        fun sanitizeDocId(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(128)
                .ifBlank { "item_${System.currentTimeMillis()}" }
    }
}
