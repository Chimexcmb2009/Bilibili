package com.example.data.repository

import android.net.Uri
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.CreatorDirectoryEntry
import com.example.domain.model.FollowRelation
import com.example.domain.model.FriendPair
import com.example.domain.model.FriendRequestRecord
import com.example.domain.model.PostComment
import com.example.domain.model.SocialPost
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

class SocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val storageService: FirebaseMediaStorageService,
    private val notificationHelper: ChimexNotificationHelper
) {
    private var lastWriteMs = 0L

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Sign in required.")

    private fun checkRateLimit() {
        val now = System.currentTimeMillis()
        if (now - lastWriteMs < 1_500L) {
            throw IllegalStateException("Please wait a moment before posting again.")
        }
        lastWriteMs = now
    }

    fun observeCreatorDirectory(limit: Long = 100L): Flow<List<CreatorDirectoryEntry>> = flow {
        requireUid()
        emitAll(
            db.collection("creator_directory")
                .limit(limit)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            CreatorDirectoryEntry::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "creator_directory") }
                    throw error
                }
        )
    }

    fun observeFeedPosts(limit: Long = 80L): Flow<List<SocialPost>> = flow {
        requireUid()
        emitAll(
            db.collection("posts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            SocialPost::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "posts") }
                    throw error
                }
        )
    }

    fun observeMyLikedPostIds(): Flow<Set<String>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("follows") // fallback listener tick only replaced below
                .limit(1)
                .snapshots()
                .map { emptySet<String>() }
        )
    }

    suspend fun getLikedPostIds(postIds: List<String>): Set<String> {
        val uid = auth.currentUser?.uid ?: return emptySet()
        val liked = mutableSetOf<String>()
        postIds.take(40).forEach { postId ->
            runCatching {
                val doc = db.collection("posts").document(postId)
                    .collection("likes").document(uid)
                    .get().await()
                if (doc.exists()) liked.add(postId)
            }
        }
        return liked
    }

    fun observeComments(postId: String): Flow<List<PostComment>> = flow {
        requireUid()
        val path = "posts/$postId/comments"
        emitAll(
            db.collection("posts").document(postId)
                .collection("comments")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(150L)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            PostComment::class.java,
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

    fun observeMyFollowing(): Flow<List<FollowRelation>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("follows")
                .whereEqualTo("followerUid", uid)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            FollowRelation::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "follows") }
                    throw error
                }
        )
    }

    fun observeMyFollowers(): Flow<List<FollowRelation>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("follows")
                .whereEqualTo("targetUid", uid)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            FollowRelation::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "follows") }
                    throw error
                }
        )
    }

    fun observeIncomingFriendRequests(): Flow<List<FriendRequestRecord>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("friend_requests")
                .whereEqualTo("receiverUid", uid)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            FriendRequestRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.filter { it.status == "pending" }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "friend_requests") }
                    throw error
                }
        )
    }

    fun observeOutgoingFriendRequests(): Flow<List<FriendRequestRecord>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("friend_requests")
                .whereEqualTo("senderUid", uid)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            FriendRequestRecord::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.filter { it.status == "pending" }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "friend_requests") }
                    throw error
                }
        )
    }

    fun observeFriends(): Flow<List<FriendPair>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("friends")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            FriendPair::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "friends") }
                    throw error
                }
        )
    }

    suspend fun createPost(
        authorName: String,
        authorUsername: String,
        authorAvatarUrl: String,
        postType: String,
        visibility: String,
        text: String,
        imageUri: Uri? = null,
        audioUri: Uri? = null,
        localAudioFile: File? = null,
        audioTitle: String = "",
        audioDurationMs: Long = 0L,
        sharedVoiceId: String = "",
        sharedVoiceName: String = "",
        sharedVoiceLanguage: String = ""
    ): Result<String> {
        val uid = requireUid()
        return try {
            checkRateLimit()
            val trimmed = text.trim()
            require(trimmed.length <= 2000) { "Post text cannot exceed 2000 characters." }
            require(
                trimmed.isNotEmpty() || imageUri != null || audioUri != null ||
                    localAudioFile != null || sharedVoiceId.isNotBlank()
            ) { "Write a message or attach media/audio to publish." }

            val postId = "post_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val uploadedImageUrl = if (imageUri != null) {
                storageService.uploadPostImage(postId, imageUri).getOrThrow()
            } else {
                ""
            }
            val uploadedAudioUrl = when {
                localAudioFile != null && localAudioFile.exists() ->
                    storageService.uploadPostAudioFile(postId, localAudioFile).getOrThrow()
                audioUri != null ->
                    storageService.uploadPostAudioUri(postId, audioUri).getOrThrow()
                else -> ""
            }

            val payload = mapOf(
                "authorUid" to uid,
                "authorName" to authorName.take(80),
                "authorUsername" to authorUsername.take(30),
                "authorAvatarUrl" to authorAvatarUrl.take(500),
                "postType" to postType,
                "visibility" to visibility,
                "text" to trimmed,
                "imageUrl" to uploadedImageUrl,
                "audioUrl" to uploadedAudioUrl,
                "audioTitle" to audioTitle.take(120),
                "audioDurationMs" to audioDurationMs,
                "sharedVoiceId" to sharedVoiceId.take(128),
                "sharedVoiceName" to sharedVoiceName.take(80),
                "sharedVoiceLanguage" to sharedVoiceLanguage.take(16),
                "repostOfPostId" to "",
                "repostOfAuthorName" to "",
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "repostsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("posts").document(postId).set(payload).await()
            Result.success(postId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posts")
            Result.failure(e)
        }
    }

    suspend fun toggleLike(
        post: SocialPost,
        actorName: String,
        currentlyLiked: Boolean
    ): Result<Boolean> {
        val uid = requireUid()
        return try {
            val postRef = db.collection("posts").document(post.docId)
            val likeRef = postRef.collection("likes").document(uid)
            val newLiked = db.runTransaction { tx ->
                val snap = tx.get(postRef)
                val currentLikes = snap.getLong("likesCount") ?: 0L
                val existingLike = tx.get(likeRef)
                if (existingLike.exists() || currentlyLiked) {
                    if (existingLike.exists()) {
                        tx.delete(likeRef)
                        tx.update(
                            postRef,
                            mapOf(
                                "likesCount" to (currentLikes - 1L).coerceAtLeast(0L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    false
                } else {
                    tx.set(
                        likeRef,
                        mapOf(
                            "userId" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        postRef,
                        mapOf(
                            "likesCount" to currentLikes + 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    true
                }
            }.await()

            if (newLiked && post.authorUid != uid) {
                notificationHelper.dispatchNotification(
                    targetUid = post.authorUid,
                    actorName = actorName,
                    type = "like",
                    title = "$actorName liked your post",
                    body = post.text.take(90).ifBlank { post.audioTitle.ifBlank { "Liked your audio post" } },
                    referenceId = post.docId
                )
            }
            Result.success(newLiked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "posts/${post.docId}/likes")
            Result.failure(e)
        }
    }

    suspend fun addComment(
        post: SocialPost,
        authorName: String,
        authorUsername: String,
        text: String,
        parentCommentId: String = "",
        replyTargetUid: String = ""
    ): Result<Unit> {
        val uid = requireUid()
        return try {
            checkRateLimit()
            val clean = text.trim()
            require(clean.length in 1..800) { "Comment must be 1-800 characters." }
            val commentId = "cmt_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val postRef = db.collection("posts").document(post.docId)
            val commentRef = postRef.collection("comments").document(commentId)

            db.runTransaction { tx ->
                val postSnap = tx.get(postRef)
                val currentCount = postSnap.getLong("commentsCount") ?: 0L
                tx.set(
                    commentRef,
                    mapOf(
                        "postId" to post.docId,
                        "authorUid" to uid,
                        "authorName" to authorName.take(80),
                        "authorUsername" to authorUsername.take(30),
                        "text" to clean,
                        "parentCommentId" to parentCommentId.take(128),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    postRef,
                    mapOf(
                        "commentsCount" to currentCount + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            if (parentCommentId.isNotBlank() && replyTargetUid.isNotBlank() && replyTargetUid != uid) {
                notificationHelper.dispatchNotification(
                    targetUid = replyTargetUid,
                    actorName = authorName,
                    type = "reply",
                    title = "$authorName replied to your comment",
                    body = clean.take(140),
                    referenceId = post.docId
                )
            } else if (post.authorUid != uid) {
                notificationHelper.dispatchNotification(
                    targetUid = post.authorUid,
                    actorName = authorName,
                    type = "comment",
                    title = "$authorName commented on your post",
                    body = clean.take(140),
                    referenceId = post.docId
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posts/${post.docId}/comments")
            Result.failure(e)
        }
    }

    suspend fun repost(
        original: SocialPost,
        actorName: String,
        actorUsername: String,
        actorAvatarUrl: String,
        note: String = ""
    ): Result<String> {
        val uid = requireUid()
        return try {
            checkRateLimit()
            val newId = "post_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val origRef = db.collection("posts").document(original.docId)
            val newRef = db.collection("posts").document(newId)
            val bodyText = if (note.isNotBlank()) note.trim() else original.text

            db.runTransaction { tx ->
                val origSnap = tx.get(origRef)
                val count = origSnap.getLong("repostsCount") ?: 0L
                tx.set(
                    newRef,
                    mapOf(
                        "authorUid" to uid,
                        "authorName" to actorName.take(80),
                        "authorUsername" to actorUsername.take(30),
                        "authorAvatarUrl" to actorAvatarUrl.take(500),
                        "postType" to "repost",
                        "visibility" to "public",
                        "text" to bodyText.take(2000),
                        "imageUrl" to original.imageUrl,
                        "audioUrl" to original.audioUrl,
                        "audioTitle" to original.audioTitle,
                        "audioDurationMs" to original.audioDurationMs,
                        "sharedVoiceId" to original.sharedVoiceId,
                        "sharedVoiceName" to original.sharedVoiceName,
                        "sharedVoiceLanguage" to original.sharedVoiceLanguage,
                        "repostOfPostId" to original.docId,
                        "repostOfAuthorName" to original.authorName,
                        "likesCount" to 0L,
                        "commentsCount" to 0L,
                        "repostsCount" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    origRef,
                    mapOf(
                        "repostsCount" to count + 1L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            if (original.authorUid != uid) {
                notificationHelper.dispatchNotification(
                    targetUid = original.authorUid,
                    actorName = actorName,
                    type = "repost",
                    title = "$actorName reposted your voice post",
                    body = original.text.take(100).ifBlank { original.audioTitle },
                    referenceId = newId
                )
            }
            Result.success(newId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posts")
            Result.failure(e)
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        requireUid()
        return try {
            db.collection("posts").document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun followUser(targetUid: String, actorName: String): Result<Unit> {
        val uid = requireUid()
        if (uid == targetUid) return Result.failure(IllegalArgumentException("Cannot follow yourself."))
        val docId = "${uid}_${targetUid}"
        return try {
            db.collection("follows").document(docId)
                .set(
                    mapOf(
                        "followerUid" to uid,
                        "targetUid" to targetUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            notificationHelper.dispatchNotification(
                targetUid = targetUid,
                actorName = actorName,
                type = "follow",
                title = "$actorName started following you",
                body = "Tap to view their creator profile and shared voices.",
                referenceId = uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "follows/$docId")
            Result.failure(e)
        }
    }

    suspend fun unfollowUser(targetUid: String): Result<Unit> {
        val uid = requireUid()
        val docId = "${uid}_${targetUid}"
        return try {
            db.collection("follows").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendFriendRequest(
        senderName: String,
        senderUsername: String,
        target: CreatorDirectoryEntry
    ): Result<Unit> {
        val uid = requireUid()
        if (uid == target.userId) return Result.failure(IllegalArgumentException("Cannot add yourself."))
        val reqId = "freq_${uid}_${target.userId}"
        return try {
            db.collection("friend_requests").document(reqId)
                .set(
                    mapOf(
                        "senderUid" to uid,
                        "senderName" to senderName.take(80),
                        "senderUsername" to senderUsername.take(30),
                        "receiverUid" to target.userId,
                        "receiverName" to target.fullName.take(80),
                        "receiverUsername" to target.username.take(30),
                        "status" to "pending",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            notificationHelper.dispatchNotification(
                targetUid = target.userId,
                actorName = senderName,
                type = "friend_request",
                title = "Friend request from $senderName",
                body = "@$senderUsername wants to connect on Chimex Voice.",
                referenceId = reqId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "friend_requests/$reqId")
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(
        request: FriendRequestRecord,
        accept: Boolean,
        responderName: String
    ): Result<Unit> {
        val uid = requireUid()
        return try {
            val reqRef = db.collection("friend_requests").document(request.docId)
            val sorted = listOf(request.senderUid, request.receiverUid).sorted()
            val pairId = "pair_${sorted[0]}_${sorted[1]}"
            val batch = db.batch()
            batch.update(reqRef, "status", if (accept) "accepted" else "declined")
            if (accept) {
                batch.set(
                    db.collection("friends").document(pairId),
                    mapOf(
                        "memberUids" to sorted,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            if (accept && request.senderUid != uid) {
                notificationHelper.dispatchNotification(
                    targetUid = request.senderUid,
                    actorName = responderName,
                    type = "friend_accept",
                    title = "$responderName accepted your friend request",
                    body = "You can now start direct chats and WebRTC voice/video calls.",
                    referenceId = uid
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "friend_requests/${request.docId}")
            Result.failure(e)
        }
    }

    suspend fun removeFriend(friendUid: String): Result<Unit> {
        val uid = requireUid()
        val sorted = listOf(uid, friendUid).sorted()
        val pairId = "pair_${sorted[0]}_${sorted[1]}"
        return try {
            db.collection("friends").document(pairId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
