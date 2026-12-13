package com.example.service.storage

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class FirebaseMediaStorageService(
    private val appContext: Context,
    private val storage: FirebaseStorage = Firebase.storage,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Sign in required before uploading media.")

    suspend fun uploadAvatar(uri: Uri): Result<String> = uploadUriToPath(
        uri = uri,
        storagePath = "avatars/${requireUid()}/avatar_${UUID.randomUUID().toString().take(8)}.jpg",
        defaultContentType = "image/jpeg"
    )

    suspend fun uploadPostImage(postId: String, uri: Uri): Result<String> = uploadUriToPath(
        uri = uri,
        storagePath = "posts/${requireUid()}/$postId/img_${UUID.randomUUID().toString().take(8)}.jpg",
        defaultContentType = "image/jpeg"
    )

    suspend fun uploadPostAudioFile(postId: String, file: File): Result<String> = uploadFileToPath(
        file = file,
        storagePath = "posts/${requireUid()}/$postId/${file.name}",
        contentType = if (file.name.endsWith(".wav", true)) "audio/wav" else "audio/mpeg"
    )

    suspend fun uploadPostAudioUri(postId: String, uri: Uri): Result<String> = uploadUriToPath(
        uri = uri,
        storagePath = "posts/${requireUid()}/$postId/audio_${UUID.randomUUID().toString().take(8)}.mp3",
        defaultContentType = "audio/mpeg"
    )

    suspend fun uploadChatMedia(chatId: String, uri: Uri, defaultMime: String): Result<String> {
        val ext = if (defaultMime.startsWith("image")) "jpg" else "mp3"
        return uploadUriToPath(
            uri = uri,
            storagePath = "chats/$chatId/${requireUid()}/media_${UUID.randomUUID().toString().take(8)}.$ext",
            defaultContentType = defaultMime
        )
    }

    suspend fun uploadChatAudioFile(chatId: String, file: File): Result<String> = uploadFileToPath(
        file = file,
        storagePath = "chats/$chatId/${requireUid()}/${file.name}",
        contentType = if (file.name.endsWith(".wav", true)) "audio/wav" else "audio/mpeg"
    )

    suspend fun uploadChannelMedia(channelId: String, uri: Uri, defaultMime: String): Result<String> {
        val ext = if (defaultMime.startsWith("image")) "jpg" else "mp3"
        return uploadUriToPath(
            uri = uri,
            storagePath = "channels/$channelId/${requireUid()}/media_${UUID.randomUUID().toString().take(8)}.$ext",
            defaultContentType = defaultMime
        )
    }

    suspend fun uploadChannelAudioFile(channelId: String, file: File): Result<String> = uploadFileToPath(
        file = file,
        storagePath = "channels/$channelId/${requireUid()}/${file.name}",
        contentType = if (file.name.endsWith(".wav", true)) "audio/wav" else "audio/mpeg"
    )

    suspend fun uploadPrivateVoiceSample(file: File): Result<String> = uploadFileToPath(
        file = file,
        storagePath = "voice_samples/${requireUid()}/${file.name}",
        contentType = if (file.name.endsWith(".wav", true)) "audio/wav" else "audio/mpeg"
    )

    private suspend fun uploadUriToPath(
        uri: Uri,
        storagePath: String,
        defaultContentType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val mime = appContext.contentResolver.getType(uri)
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                    MimeTypeMap.getFileExtensionFromUrl(uri.toString()).lowercase()
                )
                ?: defaultContentType

            val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file."))

            require(bytes.isNotEmpty()) { "Selected media file is empty." }
            val ref = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder().setContentType(mime).build()
            ref.putBytes(bytes, metadata).await()
            val downloadUrl = ref.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun uploadFileToPath(
        file: File,
        storagePath: String,
        contentType: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            require(file.exists() && file.length() > 0L) { "Audio file is missing or empty." }
            val ref = storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder().setContentType(contentType).build()
            ref.putFile(Uri.fromFile(file), metadata).await()
            val downloadUrl = ref.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
