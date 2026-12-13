package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.CallSession
import com.example.domain.model.IceCandidateRecord
import com.example.service.notifications.ChimexNotificationHelper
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

class CallsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val notificationHelper: ChimexNotificationHelper
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Sign in required.")

    fun observeIncomingRingingCall(): Flow<CallSession?> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantUids", uid)
                .whereEqualTo("status", "ringing")
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            CallSession::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.firstOrNull { it.calleeUid == uid }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "calls") }
                    throw error
                }
        )
    }

    fun observeCallSession(callId: String): Flow<CallSession?> = flow {
        requireUid()
        emitAll(
            db.collection("calls").document(callId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            CallSession::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.GET, "calls/$callId") }
                    throw error
                }
        )
    }

    fun observeCallHistory(): Flow<List<CallSession>> = flow {
        val uid = requireUid()
        emitAll(
            db.collection("calls")
                .whereArrayContains("participantUids", uid)
                .limit(50L)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            CallSession::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "calls") }
                    throw error
                }
        )
    }

    fun observeIceCandidates(callId: String, remotePeerUid: String): Flow<List<IceCandidateRecord>> = flow {
        requireUid()
        emitAll(
            db.collection("calls").document(callId)
                .collection("candidates")
                .whereEqualTo("senderUid", remotePeerUid)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(IceCandidateRecord::class.java)
                    }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, "calls/$callId/candidates") }
                    throw error
                }
        )
    }

    suspend fun createOutgoingCall(
        callerName: String,
        calleeUid: String,
        calleeName: String,
        callType: String,
        areFriends: Boolean
    ): Result<CallSession> {
        val uid = requireUid()
        if (uid == calleeUid) return Result.failure(IllegalArgumentException("Cannot call yourself."))
        return try {
            val blockA = db.collection("blocks").document("${uid}_${calleeUid}").get().await()
            if (blockA.exists()) {
                return Result.failure(IllegalStateException("Unblock this user before starting a call."))
            }
            val blockB = runCatching {
                db.collection("blocks").document("${calleeUid}_${uid}").get().await()
            }.getOrNull()
            if (blockB?.exists() == true) {
                return Result.failure(IllegalStateException("Unable to reach this user."))
            }
            if (!areFriends) {
                val dirSnap = db.collection("creator_directory").document(calleeUid).get().await()
                val privateAccount = dirSnap.getBoolean("privateAccount") ?: true
                if (privateAccount) {
                    return Result.failure(
                        IllegalStateException("Calls require accepted friendship unless the creator's profile is public.")
                    )
                }
            }

            val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(18)}"
            val payload = mapOf(
                "callerUid" to uid,
                "callerName" to callerName.take(80),
                "calleeUid" to calleeUid,
                "calleeName" to calleeName.take(80),
                "participantUids" to listOf(uid, calleeUid),
                "callType" to if (callType == "video") "video" else "audio",
                "status" to "ringing",
                "offerSdp" to "",
                "answerSdp" to "",
                "durationSec" to 0L,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("calls").document(callId).set(payload).await()

            notificationHelper.dispatchNotification(
                targetUid = calleeUid,
                actorName = callerName,
                type = "call",
                title = "Incoming ${if (callType == "video") "Video" else "Audio"} Call",
                body = "$callerName is calling you on Chimex Voice",
                referenceId = callId
            )

            Result.success(
                CallSession(
                    docId = callId,
                    callerUid = uid,
                    callerName = callerName,
                    calleeUid = calleeUid,
                    calleeName = calleeName,
                    participantUids = listOf(uid, calleeUid),
                    callType = if (callType == "video") "video" else "audio",
                    status = "ringing"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls")
            Result.failure(e)
        }
    }

    suspend fun publishOfferSdp(callId: String, sdp: String) {
        db.collection("calls").document(callId).update("offerSdp", sdp).await()
    }

    suspend fun publishAnswerSdp(callId: String, sdp: String) {
        db.collection("calls").document(callId).update(
            mapOf(
                "answerSdp" to sdp,
                "status" to "accepted"
            )
        ).await()
    }

    suspend fun sendIceCandidate(callId: String, sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        val uid = auth.currentUser?.uid ?: return
        val candId = "ice_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        runCatching {
            db.collection("calls").document(callId)
                .collection("candidates").document(candId)
                .set(
                    mapOf(
                        "senderUid" to uid,
                        "sdpMid" to sdpMid,
                        "sdpMLineIndex" to sdpMLineIndex,
                        "candidate" to candidate
                    )
                ).await()
        }
    }

    suspend fun updateCallStatus(callId: String, status: String, durationSec: Long = 0L) {
        runCatching {
            val payload = mutableMapOf<String, Any>("status" to status)
            if (status in listOf("ended", "rejected", "missed")) {
                payload["endedAt"] = FieldValue.serverTimestamp()
                payload["durationSec"] = durationSec
            }
            db.collection("calls").document(callId).update(payload).await()
        }
    }
}
