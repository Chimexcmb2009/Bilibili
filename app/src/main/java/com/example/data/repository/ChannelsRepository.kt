package com.example.data.repository

import android.net.Uri
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.ChannelMember
import com.example.domain.model.ChannelPost
import com.example.domain.model.CommunityChannel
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

class ChannelsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val storageService: FirebaseMediaStorageService,
    private val notificationHelper: ChimexNotificationHelper
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Sign in required.")

    fun observeChannels(limit: Long = 100L): Flow<List<CommunityChannel>> = flow {
        requireUid()
        emitAll(
            db.collection("channels")
                .limit(limit)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            CommunityChannel::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.sortedByDescending { it.subscriberCount }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "channels") }
                    throw error
                }
        )
    }

    fun observeChannelMembers(channelId: String): Flow<List<ChannelMember>> = flow {
        requireUid()
        emitAll(
            db.collection("channels").document(channelId)
                .collection("members")
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            ChannelMember::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "channels/$channelId/members") }
                    throw error
                }
        )
    }

    fun observeChannelPosts(channelId: String): Flow<List<ChannelPost>> = flow {
        requireUid()
        emitAll(
            db.collection("channels").document(channelId)
                .collection("posts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100L)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            ChannelPost::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "channels/$channelId/posts") }
                    throw error
                }
        )
    }

    suspend fun createChannel(
        ownerName: String,
        ownerUsername: String,
        name: String,
        description: String,
        isPrivate: Boolean,
        avatarUri: Uri? = null
    ): Result<String> {
        val uid = requireUid()
        return try {
            val cleanName = name.trim()
            require(cleanName.length in 2..80) { "Channel name must be 2-80 characters." }
            val channelId = "chn_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val avatarUrl = if (avatarUri != null) {
                storageService.uploadChannelMedia(channelId, avatarUri, "image/jpeg").getOrElse { "" }
            } else ""

            val channelRef = db.collection("channels").document(channelId)
            val memberRef = channelRef.collection("members").document(uid)
            val batch = db.batch()
            batch.set(
                channelRef,
                mapOf(
                    "ownerUid" to uid,
                    "ownerName" to ownerName.take(80),
                    "name" to cleanName,
                    "description" to description.trim().take(300),
                    "avatarUrl" to avatarUrl,
                    "isPrivate" to isPrivate,
                    "adminUids" to listOf(uid),
                    "subscriberCount" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                memberRef,
                mapOf(
                    "userId" to uid,
                    "username" to ownerUsername.take(30),
                    "role" to "owner",
                    "joinedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(channelId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "channels")
            Result.failure(e)
        }
    }

    suspend fun toggleSubscription(
        channel: CommunityChannel,
        myUsername: String,
        currentlySubscribed: Boolean
    ): Result<Boolean> {
        val uid = requireUid()
        return try {
            val channelRef = db.collection("channels").document(channel.docId)
            val memberRef = channelRef.collection("members").document(uid)
            val subscribed = db.runTransaction { tx ->
                val chSnap = tx.get(channelRef)
                val count = chSnap.getLong("subscriberCount") ?: 1L
                val memSnap = tx.get(memberRef)
                if (memSnap.exists() || currentlySubscribed) {
                    if (memSnap.exists() && channel.ownerUid != uid) {
                        tx.delete(memberRef)
                        tx.update(
                            channelRef,
                            mapOf(
                                "subscriberCount" to (count - 1L).coerceAtLeast(1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    false
                } else {
                    tx.set(
                        memberRef,
                        mapOf(
                            "userId" to uid,
                            "username" to myUsername.take(30),
                            "role" to "subscriber",
                            "joinedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        channelRef,
                        mapOf(
                            "subscriberCount" to count + 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    true
                }
            }.await()
            Result.success(subscribed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "channels/${channel.docId}")
            Result.failure(e)
        }
    }

    suspend fun addChannelMember(
        channel: CommunityChannel,
        memberUid: String,
        memberUsername: String,
        makeAdmin: Boolean
    ): Result<Unit> {
        requireUid()
        return try {
            val channelRef = db.collection("channels").document(channel.docId)
            val memberRef = channelRef.collection("members").document(memberUid)
            val batch = db.batch()
            batch.set(
                memberRef,
                mapOf(
                    "userId" to memberUid,
                    "username" to memberUsername.take(30),
                    "role" to if (makeAdmin) "admin" else "subscriber",
                    "joinedAt" to FieldValue.serverTimestamp()
                )
            )
            val nextAdmins = if (makeAdmin) (channel.adminUids + memberUid).distinct() else channel.adminUids
            batch.update(
                channelRef,
                mapOf(
                    "adminUids" to nextAdmins,
                    "subscriberCount" to channel.subscriberCount + 1L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun publishChannelPost(
        channel: CommunityChannel,
        authorName: String,
        title: String,
        body: String,
        isAnnouncement: Boolean,
        audioUri: Uri? = null,
        localAudioFile: File? = null,
        audioDurationMs: Long = 0L,
        memberUidsToNotify: List<String> = emptyList()
    ): Result<Unit> {
        val uid = requireUid()
        return try {
            val postId = "cpost_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val audioUrl = when {
                localAudioFile != null && localAudioFile.exists() ->
                    storageService.uploadChannelAudioFile(channel.docId, localAudioFile).getOrThrow()
                audioUri != null ->
                    storageService.uploadChannelMedia(channel.docId, audioUri, "audio/mpeg").getOrThrow()
                else -> ""
            }
            val cleanBody = body.trim()
            require(cleanBody.isNotEmpty() || audioUrl.isNotEmpty()) {
                "Enter post content or attach audio."
            }
            db.collection("channels").document(channel.docId)
                .collection("posts").document(postId)
                .set(
                    mapOf(
                        "channelId" to channel.docId,
                        "authorUid" to uid,
                        "authorName" to authorName.take(80),
                        "title" to title.trim().take(120),
                        "body" to cleanBody.take(2000),
                        "isAnnouncement" to isAnnouncement,
                        "audioUrl" to audioUrl,
                        "audioDurationMs" to audioDurationMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            memberUidsToNotify.filter { it != uid }.take(20).forEach { targetUid ->
                notificationHelper.dispatchNotification(
                    targetUid = targetUid,
                    actorName = authorName,
                    type = "channel_post",
                    title = if (isAnnouncement) "Announcement in ${channel.name}" else "New post in ${channel.name}",
                    body = title.ifBlank { cleanBody }.take(150),
                    referenceId = channel.docId
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "channels/${channel.docId}/posts")
            Result.failure(e)
        }
    }
}
