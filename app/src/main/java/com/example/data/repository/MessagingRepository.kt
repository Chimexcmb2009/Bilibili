package com.example.data.repository

import android.net.Uri
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.ChatMessage
import com.example.domain.model.ChatThread
import com.example.domain.model.PresenceRecord
import com.example.service.notifications.ChimexNotificationHelper
import com.example.service.storage.FirebaseMediaStorageService
import com.google.firebase.auth.FirebaseAuth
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
import java.io.File
import java.util.UUID

class MessagingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val storageService: FirebaseMediaStorageService,
    private val notificationHelper: ChimexNotificationHelper
) {
    private var lastMessageMs = 0L

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Sign in required.")

    fun observeMyChats(): Flow<List<ChatThread>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("chats")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            ChatThread::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.sortedByDescending { it.lastMessageAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "chats") }
                    throw error
                }
        )
    }

    fun observePresenceMap(): Flow<Map<String, PresenceRecord>> = flow {
        requireUid()
        emitAll(
            db.collection("presence")
                .limit(200L)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            PresenceRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.associateBy { it.userId }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "presence") }
                    throw error
                }
        )
    }

    fun observeChatMessages(chatId: String): Flow<List<ChatMessage>> = flow {
        requireUid()
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(200L)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            ChatMessage::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, path) }
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectChat(
        targetUid: String,
        targetName: String,
        areFriends: Boolean
    ): Result<String> {
        val uid = requireUid()
        if (uid == targetUid) return Result.failure(IllegalArgumentException("Cannot message yourself."))
        return try {
            // Check recipient privacy and block state
            val blockA = db.collection("blocks").document("${uid}_${targetUid}").get().await()
            if (blockA.exists()) {
                return Result.failure(IllegalStateException("Unblock this user before sending messages."))
            }
            val blockB = runCatching {
                db.collection("blocks").document("${targetUid}_${uid}").get().await()
            }.getOrNull()
            if (blockB?.exists() == true) {
                return Result.failure(IllegalStateException("This user is not accepting messages from you."))
            }

            if (!areFriends) {
                val recipientDir = db.collection("creator_directory").document(targetUid).get().await()
                val isPrivate = recipientDir.getBoolean("privateAccount") ?: true
                if (isPrivate) {
                    return Result.failure(
                        IllegalStateException("This creator has a private account. Send a friend request first to chat.")
                    )
                }
            }

            val pair = listOf(uid, targetUid).sorted()
            val chatId = "dm_${pair[0].take(20)}_${pair[1].take(20)}"
            val ref = db.collection("chats").document(chatId)
            val existing = runCatching { ref.get().await() }.getOrNull()
            if (existing == null || !existing.exists()) {
                ref.set(
                    mapOf(
                        "isGroup" to false,
                        "name" to targetName.take(80),
                        "description" to "",
                        "avatarUrl" to "",
                        "memberUids" to pair,
                        "adminUids" to pair,
                        "onlyAdminsCanMessage" to false,
                        "onlyAdminsCanAddMembers" to true,
                        "typingUids" to emptyList<String>(),
                        "lastMessageText" to "",
                        "lastMessageType" to "text",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats")
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        name: String,
        description: String,
        memberUids: List<String>,
        avatarUri: Uri?,
        onlyAdminsCanMessage: Boolean,
        onlyAdminsCanAddMembers: Boolean
    ): Result<String> {
        val uid = requireUid()
        return try {
            val cleanName = name.trim()
            require(cleanName.length in 2..80) { "Group name must be 2-80 characters." }
            val distinctMembers = (memberUids + uid).distinct().take(100)
            val chatId = "grp_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val avatarUrl = if (avatarUri != null) {
                storageService.uploadChannelMedia(chatId, avatarUri, "image/jpeg").getOrElse { "" }
            } else {
                ""
            }
            db.collection("chats").document(chatId).set(
                mapOf(
                    "isGroup" to true,
                    "name" to cleanName,
                    "description" to description.trim().take(240),
                    "avatarUrl" to avatarUrl,
                    "memberUids" to distinctMembers,
                    "adminUids" to listOf(uid),
                    "onlyAdminsCanMessage" to onlyAdminsCanMessage,
                    "onlyAdminsCanAddMembers" to onlyAdminsCanAddMembers,
                    "typingUids" to emptyList<String>(),
                    "lastMessageText" to "Group created",
                    "lastMessageType" to "text",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats")
            Result.failure(e)
        }
    }

    suspend fun updateGroupDetails(
        chatId: String,
        name: String,
        description: String,
        onlyAdminsCanMessage: Boolean,
        onlyAdminsCanAddMembers: Boolean
    ): Result<Unit> {
        requireUid()
        return try {
            db.collection("chats").document(chatId).update(
                mapOf(
                    "name" to name.trim().take(80),
                    "description" to description.trim().take(240),
                    "onlyAdminsCanMessage" to onlyAdminsCanMessage,
                    "onlyAdminsCanAddMembers" to onlyAdminsCanAddMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateGroupMembersAndAdmins(
        chatId: String,
        memberUids: List<String>,
        adminUids: List<String>
    ): Result<Unit> {
        requireUid()
        return try {
            val cleanAdmins = adminUids.filter { it in memberUids }.ifEmpty { memberUids.take(1) }
            db.collection("chats").document(chatId).update(
                mapOf(
                    "memberUids" to memberUids.distinct().take(100),
                    "adminUids" to cleanAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chat: ChatThread,
        senderName: String,
        messageType: String,
        text: String,
        mediaUri: Uri? = null,
        localAudioFile: File? = null,
        audioDurationMs: Long = 0L
    ): Result<Unit> {
        val uid = requireUid()
        return try {
            val now = System.currentTimeMillis()
            if (now - lastMessageMs < 350L) {
                throw IllegalStateException("Slow down slightly between messages.")
            }
            lastMessageMs = now

            val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val mediaUrl = when {
                localAudioFile != null && localAudioFile.exists() ->
                    storageService.uploadChatAudioFile(chat.docId, localAudioFile).getOrThrow()
                mediaUri != null ->
                    storageService.uploadChatMedia(
                        chat.docId,
                        mediaUri,
                        if (messageType == "image") "image/jpeg" else "audio/mpeg"
                    ).getOrThrow()
                else -> ""
            }
            val cleanText = text.trim().take(2000)
            require(cleanText.isNotEmpty() || mediaUrl.isNotEmpty()) {
                "Enter a message or attach voice/image/audio."
            }

            val preview = when (messageType) {
                "voice" -> "Voice message (${(audioDurationMs / 1000L).coerceAtLeast(1L)}s)"
                "image" -> if (cleanText.isNotBlank()) "Photo: $cleanText" else "Shared an image"
                "audio" -> if (cleanText.isNotBlank()) cleanText else "Shared an audio clip"
                else -> cleanText
            }

            val chatRef = db.collection("chats").document(chat.docId)
            val msgRef = chatRef.collection("messages").document(msgId)
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "chatId" to chat.docId,
                    "senderUid" to uid,
                    "senderName" to senderName.take(80),
                    "messageType" to messageType,
                    "text" to cleanText,
                    "mediaUrl" to mediaUrl,
                    "audioDurationMs" to audioDurationMs,
                    "reactions" to emptyMap<String, String>(),
                    "readByUids" to listOf(uid),
                    "deleted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                chatRef,
                mapOf(
                    "lastMessageText" to preview.take(120),
                    "lastMessageType" to messageType,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            chat.memberUids.filter { it != uid }.take(12).forEach { peerUid ->
                notificationHelper.dispatchNotification(
                    targetUid = peerUid,
                    actorName = senderName,
                    type = "message",
                    title = if (chat.isGroup) "${chat.name}: $senderName" else senderName,
                    body = preview.take(160),
                    referenceId = chat.docId
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/${chat.docId}/messages")
            Result.failure(e)
        }
    }

    suspend fun setTyping(chatId: String, isTyping: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            db.collection("chats").document(chatId).update(
                mapOf(
                    "typingUids" to if (isTyping) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun markMessagesAsRead(chatId: String, messages: List<ChatMessage>) {
        val uid = auth.currentUser?.uid ?: return
        val unread = messages.filter { it.senderUid != uid && uid !in it.readByUids }
        if (unread.isEmpty()) return
        val batch = db.batch()
        unread.take(25).forEach { msg ->
            batch.update(
                db.collection("chats").document(chatId).collection("messages").document(msg.docId),
                mapOf(
                    "readByUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        runCatching { batch.commit().await() }
    }

    suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
        val uid = requireUid()
        return try {
            val next = message.reactions.toMutableMap()
            if (next[uid] == emoji) {
                next.remove(uid)
            } else {
                next[uid] = emoji
            }
            db.collection("chats").document(chatId)
                .collection("messages").document(message.docId)
                .update(
                    mapOf(
                        "reactions" to next,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
        requireUid()
        return try {
            db.collection("chats").document(chatId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "deleted" to true,
                        "text" to "This message was deleted",
                        "mediaUrl" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
