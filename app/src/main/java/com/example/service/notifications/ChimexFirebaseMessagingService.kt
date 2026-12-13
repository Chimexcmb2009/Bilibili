package com.example.service.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.InAppNotification
import com.example.service.ChimexBackendClient
import com.example.service.PushNotificationPayload
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

object ChimexNotificationChannels {
    const val CALLS = "chimex_calls"
    const val MESSAGES = "chimex_messages"
    const val SOCIAL = "chimex_social"
    const val STUDIO = "chimex_studio"
}

class ChimexFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val uid = Firebase.auth.currentUser?.uid ?: return
        val dbId = applicationContext.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(dbId)
        val tokenId = "android_${uid.take(8)}_${token.hashCode().toUInt()}"
        serviceScope.launch {
            runCatching {
                db.collection("users").document(uid)
                    .collection("fcm_tokens").document(tokenId)
                    .set(
                        mapOf(
                            "userId" to uid,
                            "token" to token,
                            "platform" to "android",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }.onFailure { err ->
                Log.w("ChimexFCM", "Failed to save refreshed FCM token: ${err.message}")
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        ChimexNotificationHelper.ensureChannels(applicationContext)
        val type = message.data["type"] ?: "social"
        val title = message.notification?.title ?: message.data["title"] ?: "Chimex Voice"
        val body = message.notification?.body ?: message.data["body"] ?: "New activity in Chimex Voice"
        val channelId = when (type) {
            "call" -> ChimexNotificationChannels.CALLS
            "message" -> ChimexNotificationChannels.MESSAGES
            "voice_ready", "clone_ready" -> ChimexNotificationChannels.STUDIO
            else -> ChimexNotificationChannels.SOCIAL
        }
        ChimexNotificationHelper.postLocalNotification(
            context = applicationContext,
            channelId = channelId,
            title = title,
            body = body,
            notificationId = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
        )
    }
}

class ChimexNotificationHelper(
    private val appContext: Context,
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    init {
        ensureChannels(appContext)
    }

    suspend fun registerCurrentFcmToken() {
        val uid = auth.currentUser?.uid ?: return
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            if (token.length < 10) return
            val tokenId = "android_${uid.take(8)}_${token.hashCode().toUInt()}"
            db.collection("users").document(uid)
                .collection("fcm_tokens").document(tokenId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "token" to token,
                        "platform" to "android",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ChimexNotify", "FCM token registration skipped/failed: ${e.message}")
        }
    }

    fun observeMyNotifications(limit: Long = 80L): Flow<List<InAppNotification>> = flow {
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Sign in required.")
        val path = "users/$uid/notifications"
        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull {
                        it.toObject(
                            InAppNotification::class.java,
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

    suspend fun markAsRead(notificationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sign in required."))
        return try {
            db.collection("users").document(uid)
                .collection("notifications").document(notificationId)
                .update("read", true)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllRead(notifications: List<InAppNotification>) {
        val uid = auth.currentUser?.uid ?: return
        val unread = notifications.filter { !it.read }
        if (unread.isEmpty()) return
        val batch = db.batch()
        unread.take(40).forEach { notif ->
            batch.update(
                db.collection("users").document(uid).collection("notifications").document(notif.docId),
                "read",
                true
            )
        }
        runCatching { batch.commit().await() }
    }

    suspend fun dispatchNotification(
        targetUid: String,
        actorName: String,
        type: String,
        title: String,
        body: String,
        referenceId: String = "",
        alsoPostLocalIfSelf: Boolean = false
    ) {
        val actorUid = auth.currentUser?.uid ?: return
        val notifId = "notif_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val payload = mapOf(
            "actorUid" to actorUid,
            "actorName" to actorName.take(80),
            "targetUid" to targetUid,
            "type" to type,
            "title" to title.take(120),
            "body" to body.take(300),
            "referenceId" to referenceId.take(128),
            "read" to false,
            "createdAt" to FieldValue.serverTimestamp()
        )
        runCatching {
            db.collection("users").document(targetUid)
                .collection("notifications").document(notifId)
                .set(payload)
                .await()
        }.onFailure { err ->
            Log.w("ChimexNotify", "Failed to write notification doc: ${err.message}")
        }

        if (targetUid == actorUid && alsoPostLocalIfSelf) {
            val channel = if (type == "voice_ready" || type == "clone_ready") {
                ChimexNotificationChannels.STUDIO
            } else {
                ChimexNotificationChannels.SOCIAL
            }
            postLocalNotification(
                context = appContext,
                channelId = channel,
                title = title,
                body = body,
                notificationId = notifId.hashCode()
            )
        } else if (targetUid != actorUid) {
            runCatching {
                val idToken = auth.currentUser?.getIdToken(false)?.await()?.token
                val api = ChimexBackendClient.createAuthApiOrNull()
                if (api != null && !idToken.isNullOrBlank()) {
                    api.sendPushNotification(
                        bearerAuth = "Bearer $idToken",
                        payload = PushNotificationPayload(
                            targetUid = targetUid,
                            title = title.take(120),
                            body = body.take(300),
                            type = type,
                            referenceId = referenceId
                        )
                    )
                }
            }
        }
    }

    companion object {
        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channels = listOf(
                NotificationChannel(
                    ChimexNotificationChannels.CALLS,
                    "Audio & Video Calls",
                    NotificationManager.IMPORTANCE_HIGH
                ),
                NotificationChannel(
                    ChimexNotificationChannels.MESSAGES,
                    "Direct & Group Messages",
                    NotificationManager.IMPORTANCE_HIGH
                ),
                NotificationChannel(
                    ChimexNotificationChannels.SOCIAL,
                    "Social & Channel Activity",
                    NotificationManager.IMPORTANCE_DEFAULT
                ),
                NotificationChannel(
                    ChimexNotificationChannels.STUDIO,
                    "Voice Studio & Cloning",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
            mgr.createNotificationChannels(channels)
        }

        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun postLocalNotification(
            context: Context,
            channelId: String,
            title: String,
            body: String,
            notificationId: Int
        ) {
            if (!hasNotificationPermission(context)) return
            ensureChannels(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_chimex_emblem_1797084397777)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(
                    if (channelId == ChimexNotificationChannels.CALLS || channelId == ChimexNotificationChannels.MESSAGES) {
                        NotificationCompat.PRIORITY_HIGH
                    } else {
                        NotificationCompat.PRIORITY_DEFAULT
                    }
                )
                .build()
            runCatching {
                NotificationManagerCompat.from(context).notify(notificationId, notification)
            }
        }
    }
}
