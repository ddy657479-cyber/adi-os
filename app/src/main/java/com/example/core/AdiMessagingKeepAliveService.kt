package com.example.core

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.CallStatus
import com.example.data.ConnectCall
import com.example.data.ConnectRoom
import com.example.data.ConnectRoomType
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration

/**
 * Lightweight foreground keep-alive service that keeps Firestore listeners alive
 * for incoming messages and calls while the user has background notifications enabled.
 *
 * Uses a silent low-importance notification channel (no sound, no vibration) and
 * deduplicates events through [ConnectNotificationHelper.claimNotificationEvent]
 * so it never duplicates OneSignal push notifications.
 */
class AdiMessagingKeepAliveService : Service() {

    private var roomsListener: ListenerRegistration? = null
    private var callsListener: ListenerRegistration? = null
    private var listeningUid: String? = null
    private var roomsBaselineLoaded = false
    private var callsBaselineLoaded = false
    private val lastSeenMessageAtByRoom = mutableMapOf<String, Long>()
    private val activeRingingCallIds = mutableSetOf<String>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        runCatching { ConnectNotificationHelper.ensureChannel(applicationContext) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            detachListeners()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val localStore = ConnectLocalStore(applicationContext)
        if (!localStore.getKeepAliveServiceEnabled()) {
            detachListeners()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()?.trim().orEmpty()
        if (uid.isBlank()) {
            detachListeners()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        if (!startForegroundCompat()) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (listeningUid != uid || roomsListener == null || callsListener == null) {
            attachListeners(uid, localStore)
        }

        return START_STICKY
    }

    override fun onDestroy() {
        detachListeners()
        super.onDestroy()
    }

    private fun startForegroundCompat(): Boolean {
        return runCatching {
            val notification = ConnectNotificationHelper.buildKeepAliveNotification(applicationContext)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    ConnectNotificationHelper.KEEP_ALIVE_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                )
            } else {
                startForeground(ConnectNotificationHelper.KEEP_ALIVE_NOTIFICATION_ID, notification)
            }
            true
        }.onFailure { err ->
            Log.w(TAG, "Unable to enter foreground: ${err.message}")
        }.getOrDefault(false)
    }

    private fun stopForegroundCompat() {
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private fun attachListeners(uid: String, localStore: ConnectLocalStore) {
        detachListeners()
        listeningUid = uid
        roomsBaselineLoaded = false
        callsBaselineLoaded = false
        lastSeenMessageAtByRoom.clear()
        activeRingingCallIds.clear()

        val db = runCatching {
            val databaseId = applicationContext.getString(R.string.firestore_database_id)
            AdiFirebaseProvider.getFirestore(databaseId)
        }.getOrElse { err ->
            Log.w(TAG, "Firestore init failed in keep-alive service: ${err.message}")
            return
        }

        roomsListener = db.collection("connect_rooms")
            .whereArrayContains("memberUids", uid)
            .limit(50)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Rooms listener error: ${error.message}")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (runCatching { Firebase.auth.currentUser?.uid }.getOrNull() != uid) {
                    stopSelf()
                    return@addSnapshotListener
                }

                val rooms = runCatching {
                    snap.toObjects(ConnectRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.getOrDefault(emptyList())

                if (!roomsBaselineLoaded) {
                    rooms.forEach { room ->
                        val msgMs = room.lastMessageAt?.toDate()?.time ?: 0L
                        if (room.id.isNotBlank()) lastSeenMessageAtByRoom[room.id] = msgMs
                    }
                    roomsBaselineLoaded = true
                    return@addSnapshotListener
                }

                if (!localStore.getNotifyMessages()) return@addSnapshotListener

                val isForegroundApp = ConnectNotificationHelper.isAppInForeground
                val activeRoom = ConnectNotificationHelper.activeOpenRoomId
                val aliases = localStore.getAllContactAliases()

                rooms.forEach { room ->
                    if (room.id.isBlank()) return@forEach
                    val msgMs = room.lastMessageAt?.toDate()?.time ?: 0L
                    val prevMs = lastSeenMessageAtByRoom[room.id] ?: 0L
                    lastSeenMessageAtByRoom[room.id] = maxOf(prevMs, msgMs)

                    if (msgMs <= prevMs) return@forEach
                    if (room.lastMessageSenderId.isBlank() || room.lastMessageSenderId == uid) return@forEach
                    if (room.lastMessageText.isBlank()) return@forEach
                    if (localStore.isRoomMuted(room.id)) return@forEach
                    if (isForegroundApp && activeRoom == room.id) return@forEach

                    val roomType = ConnectRoomType.fromRaw(room.roomType)
                    if (roomType != ConnectRoomType.DIRECT && !localStore.getNotifyGroups()) return@forEach

                    val dedupKey = "msg:${room.id}:$msgMs:${room.lastMessageSenderId}"
                    if (!ConnectNotificationHelper.claimNotificationEvent(dedupKey)) return@forEach

                    val aliasName = aliases[room.lastMessageSenderId].orEmpty().trim()
                    val senderLabel = aliasName.ifBlank { room.lastMessageSenderName.ifBlank { "مستخدم ADI" } }
                    val notifTitle = if (roomType == ConnectRoomType.DIRECT) {
                        senderLabel
                    } else {
                        "${room.title.ifBlank { "مجموعة" }} • $senderLabel"
                    }

                    ConnectNotificationHelper.showMessageNotification(
                        context = applicationContext,
                        roomId = room.id,
                        title = notifTitle,
                        body = room.lastMessageText
                    )
                }
            }

        callsListener = db.collection("connect_calls")
            .whereArrayContains("memberUids", uid)
            .limit(20)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w(TAG, "Calls listener error: ${error.message}")
                    return@addSnapshotListener
                }
                if (snap == null) return@addSnapshotListener
                if (runCatching { Firebase.auth.currentUser?.uid }.getOrNull() != uid) {
                    stopSelf()
                    return@addSnapshotListener
                }

                val nowMs = System.currentTimeMillis()
                val calls = runCatching {
                    snap.toObjects(ConnectCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.getOrDefault(emptyList())

                val currentlyRingingIds = mutableSetOf<String>()
                calls.forEach { call ->
                    if (call.id.isBlank()) return@forEach
                    val st = CallStatus.fromRaw(call.status)
                    val ageMs = nowMs - (call.updatedAt?.toDate()?.time ?: call.createdAt?.toDate()?.time ?: nowMs)

                    if (st == CallStatus.RINGING && call.callerUid != uid && ageMs < 90_000L) {
                        currentlyRingingIds += call.id
                        if (callsBaselineLoaded && ConnectNotificationHelper.claimNotificationEvent("call:${call.id}")) {
                            ConnectNotificationHelper.showIncomingCallNotification(
                                context = applicationContext,
                                callId = call.id,
                                roomId = call.roomId,
                                callerUid = call.callerUid,
                                callerName = call.callerName.ifBlank { "مستخدم ADI" },
                                callerPhotoUrl = call.callerPhotoUrl,
                                roomTitle = call.roomTitle,
                                isVideo = call.isVideoCall,
                                isGroup = call.isGroupCall,
                                launchFullScreenDirectly = false
                            )
                        }
                    }
                }

                // Cancel notification for any call that is no longer ringing
                val endedIds = activeRingingCallIds - currentlyRingingIds
                endedIds.forEach { callId ->
                    ConnectNotificationHelper.cancelCallNotification(applicationContext, callId)
                }
                activeRingingCallIds.clear()
                activeRingingCallIds.addAll(currentlyRingingIds)
                callsBaselineLoaded = true
            }
    }

    private fun detachListeners() {
        runCatching { roomsListener?.remove() }
        runCatching { callsListener?.remove() }
        roomsListener = null
        callsListener = null
        listeningUid = null
        roomsBaselineLoaded = false
        callsBaselineLoaded = false
        lastSeenMessageAtByRoom.clear()
        activeRingingCallIds.clear()
    }

    companion object {
        private const val TAG = "AdiKeepAliveService"
        private const val ACTION_STOP = "com.example.action.STOP_KEEP_ALIVE_SERVICE"

        fun start(context: Context) {
            val appCtx = context.applicationContext
            val localStore = ConnectLocalStore(appCtx)
            if (!localStore.getKeepAliveServiceEnabled()) return
            if (runCatching { Firebase.auth.currentUser?.uid }.getOrNull().isNullOrBlank()) return
            val intent = Intent(appCtx, AdiMessagingKeepAliveService::class.java)
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }.onFailure { err ->
                Log.w(TAG, "Failed to start keep-alive service: ${err.message}")
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, AdiMessagingKeepAliveService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                appCtx.stopService(intent)
            }.onFailure { err ->
                Log.w(TAG, "Failed to stop keep-alive service: ${err.message}")
            }
        }
    }
}
