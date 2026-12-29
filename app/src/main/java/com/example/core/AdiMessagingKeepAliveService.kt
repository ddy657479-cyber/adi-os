package com.example.core

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CallStatus
import com.example.data.ConnectCall
import com.example.data.ConnectFriendRequest
import com.example.data.ConnectRoom
import com.example.data.ConnectRoomType
import com.example.data.FriendRequestStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Play-policy-compliant dataSync foreground service keeping ADI OS notification channels
 * ready and maintaining live Firestore listeners for incoming messages, groups, and
 * friend requests while the app is in the background or screen-locked.
 */
class AdiMessagingKeepAliveService : Service() {

    private var roomsListener: ListenerRegistration? = null
    private var requestsListener: ListenerRegistration? = null
    private var callsListener: ListenerRegistration? = null
    private var listeningUid: String = ""
    private var listeningDbId: String = ""

    private val lastSeenRoomTimestamps = mutableMapOf<String, Long>()
    private val knownRoomIds = mutableSetOf<String>()
    private var roomsBaselineLoaded = false
    private val knownRequestIds = mutableSetOf<String>()
    private var requestsBaselineLoaded = false
    private val activeRingingCalls = mutableMapOf<String, ConnectCall>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureServiceChannel()
        ConnectNotificationHelper.ensureChannel(this)
        AdiOneSignalManager.init(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildForegroundNotification()
        runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, SERVICE_NOTIFICATION_ID, notification, fgsType)
            _isRunning.value = true
        }.onFailure { err ->
            Log.w(TAG, "Unable to start foreground service: ${err.message}")
        }

        val explicitDbId = intent?.getStringExtra(EXTRA_DATABASE_ID).orEmpty().trim()
        val resolvedDbId = explicitDbId.ifBlank { AdiOneSignalManager.getLastDatabaseId(this) }
        val resolvedUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
            .ifBlank { AdiOneSignalManager.getLastUserId(this) }

        if (resolvedUid.isNotBlank() && resolvedDbId.isNotBlank()) {
            attachBackgroundListeners(resolvedUid, resolvedDbId)
        } else {
            detachBackgroundListeners()
        }

        return START_STICKY
    }

    private fun attachBackgroundListeners(uid: String, databaseId: String) {
        if (roomsListener != null && requestsListener != null && callsListener != null &&
            listeningUid == uid && listeningDbId == databaseId
        ) {
            return
        }
        detachBackgroundListeners()
        listeningUid = uid
        listeningDbId = databaseId
        roomsBaselineLoaded = false
        requestsBaselineLoaded = false
        lastSeenRoomTimestamps.clear()
        knownRoomIds.clear()
        knownRequestIds.clear()
        activeRingingCalls.clear()

        val localStore = ConnectLocalStore(applicationContext)
        val db = runCatching { AdiFirebaseProvider.getFirestore(databaseId) }
            .onFailure { Log.w(TAG, "Firestore init failed in keep-alive service: ${it.message}") }
            .getOrNull() ?: return

        runCatching {
            roomsListener = db.collection("connect_rooms")
                .whereArrayContains("memberUids", uid)
                .limit(100)
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null) {
                        if (error != null) Log.w(TAG, "Rooms background listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    val rooms = runCatching {
                        snap.toObjects(ConnectRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrDefault(emptyList())

                    if (!roomsBaselineLoaded) {
                        rooms.forEach { room ->
                            lastSeenRoomTimestamps[room.id] = room.lastMessageAt?.toDate()?.time ?: 0L
                            knownRoomIds.add(room.id)
                        }
                        roomsBaselineLoaded = true
                        return@addSnapshotListener
                    }

                    rooms.forEach { room ->
                        val isNewRoom = room.id !in knownRoomIds
                        if (isNewRoom) {
                            knownRoomIds.add(room.id)
                            val rType = ConnectRoomType.fromRaw(room.roomType)
                            if ((rType == ConnectRoomType.GROUP || rType == ConnectRoomType.PUBLIC) &&
                                room.ownerId != uid &&
                                localStore.getNotifyGroups() &&
                                !localStore.isRoomMuted(room.id) &&
                                !ConnectNotificationHelper.isAppInForeground
                            ) {
                                val eventKey = "group_add:${room.id}"
                                if (ConnectNotificationHelper.claimNotificationEvent(eventKey)) {
                                    ConnectNotificationHelper.showMessageNotification(
                                        context = applicationContext,
                                        roomId = room.id,
                                        title = "تمت إضافتك لمجموعة جديدة",
                                        body = room.displayTitleFor(uid)
                                    )
                                }
                            }
                        }

                        val msgTime = room.lastMessageAt?.toDate()?.time ?: 0L
                        val prevTime = lastSeenRoomTimestamps[room.id] ?: 0L
                        if (msgTime > prevTime) {
                            lastSeenRoomTimestamps[room.id] = msgTime
                            val fromOther = room.lastMessageSenderId.isNotBlank() &&
                                room.lastMessageSenderId != uid
                            if (fromOther && !localStore.isRoomMuted(room.id)) {
                                val isGroupRoom = ConnectRoomType.fromRaw(room.roomType) != ConnectRoomType.DIRECT
                                val allowed = if (isGroupRoom) {
                                    localStore.getNotifyGroups()
                                } else {
                                    localStore.getNotifyMessages()
                                }
                                if (allowed && !ConnectNotificationHelper.isAppInForeground) {
                                    val eventKey = "msg:${room.id}:$msgTime:${room.lastMessageSenderId}"
                                    if (ConnectNotificationHelper.claimNotificationEvent(eventKey)) {
                                        val title = room.displayTitleFor(uid)
                                        val senderPrefix = if (isGroupRoom && room.lastMessageSenderName.isNotBlank()) {
                                            "${room.lastMessageSenderName}: "
                                        } else ""
                                        val body = "$senderPrefix${room.lastMessageText.ifBlank { "رسالة جديدة" }}"
                                        ConnectNotificationHelper.showMessageNotification(
                                            context = applicationContext,
                                            roomId = room.id,
                                            title = title,
                                            body = body
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
        }.onFailure { err ->
            Log.w(TAG, "Failed to attach rooms listener: ${err.message}")
        }

        runCatching {
            requestsListener = db.collection("connect_friend_requests")
                .whereEqualTo("toUid", uid)
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null) {
                        if (error != null) Log.w(TAG, "Requests background listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    val reqs = runCatching {
                        snap.toObjects(ConnectFriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrDefault(emptyList())

                    if (!requestsBaselineLoaded) {
                        reqs.forEach { knownRequestIds.add(it.id) }
                        requestsBaselineLoaded = true
                        return@addSnapshotListener
                    }

                    reqs.forEach { req ->
                        if (req.id !in knownRequestIds) {
                            knownRequestIds.add(req.id)
                            if (req.toUid == uid &&
                                FriendRequestStatus.fromRaw(req.status) == FriendRequestStatus.PENDING &&
                                localStore.getNotifyFriendRequests() &&
                                !ConnectNotificationHelper.isAppInForeground
                            ) {
                                val eventKey = "req:${req.id}"
                                if (ConnectNotificationHelper.claimNotificationEvent(eventKey)) {
                                    ConnectNotificationHelper.showMessageNotification(
                                        context = applicationContext,
                                        roomId = "",
                                        title = "طلب صداقة جديد",
                                        body = "أرسل لك ${req.fromName} طلب صداقة داخل ADI CONNECT"
                                    )
                                }
                            }
                        }
                    }
                }
        }.onFailure { err ->
            Log.w(TAG, "Failed to attach friend requests listener: ${err.message}")
        }

        // Live incoming voice/video call listener (works while app is backgrounded or screen locked)
        runCatching {
            callsListener = db.collection("connect_calls")
                .whereArrayContains("memberUids", uid)
                .limit(20)
                .addSnapshotListener { snap, error ->
                    if (error != null || snap == null) {
                        if (error != null) Log.w(TAG, "Calls background listener error: ${error.message}")
                        return@addSnapshotListener
                    }
                    val nowMs = System.currentTimeMillis()
                    val calls = runCatching {
                        snap.toObjects(ConnectCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }.getOrDefault(emptyList())

                    val currentlyRingingIds = mutableSetOf<String>()
                    calls.forEach { call ->
                        val status = CallStatus.fromRaw(call.status)
                        val ageMs = nowMs - (call.updatedAt?.toDate()?.time ?: call.createdAt?.toDate()?.time ?: nowMs)
                        if (status == CallStatus.RINGING && call.callerUid != uid && ageMs < 90_000L) {
                            currentlyRingingIds.add(call.id)
                            if (call.id !in activeRingingCalls) {
                                activeRingingCalls[call.id] = call
                                if (ConnectNotificationHelper.claimNotificationEvent("call:${call.id}")) {
                                    wakeScreenBriefly()
                                    Log.d(TAG, "Background incoming call received: callId=${call.id}, isVideo=${call.isVideoCall}")
                                    ConnectNotificationHelper.showIncomingCallNotification(
                                        context = applicationContext,
                                        callId = call.id,
                                        roomId = call.roomId,
                                        callerUid = call.callerUid,
                                        callerName = call.callerName.ifBlank { call.roomTitle },
                                        callerPhotoUrl = call.callerPhotoUrl,
                                        roomTitle = call.roomTitle,
                                        isVideo = call.isVideoCall,
                                        isGroup = call.isGroupCall,
                                        launchFullScreenDirectly = true
                                    )
                                }
                            }
                        } else if (call.id in activeRingingCalls && status != CallStatus.RINGING) {
                            val prev = activeRingingCalls.remove(call.id)
                            ConnectNotificationHelper.cancelCallNotification(applicationContext, call.id)
                            if (prev != null && status == CallStatus.ENDED && uid !in call.participantUids) {
                                if (ConnectNotificationHelper.claimNotificationEvent("missed:${call.id}")) {
                                    ConnectNotificationHelper.showMissedCallNotification(
                                        context = applicationContext,
                                        roomId = prev.roomId,
                                        callerName = prev.callerName.ifBlank { prev.roomTitle },
                                        isVideo = prev.isVideoCall
                                    )
                                }
                            }
                        }
                    }

                    // Clean up removed docs
                    val removedIds = activeRingingCalls.keys.filter { it !in currentlyRingingIds }
                    removedIds.forEach { oldId ->
                        activeRingingCalls.remove(oldId)
                        ConnectNotificationHelper.cancelCallNotification(applicationContext, oldId)
                    }
                }
        }.onFailure { err ->
            Log.w(TAG, "Failed to attach calls listener: ${err.message}")
        }
    }

    private fun detachBackgroundListeners() {
        runCatching { roomsListener?.remove() }
        runCatching { requestsListener?.remove() }
        runCatching { callsListener?.remove() }
        roomsListener = null
        requestsListener = null
        callsListener = null
        activeRingingCalls.clear()
        listeningUid = ""
        listeningDbId = ""
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val localStore = ConnectLocalStore(applicationContext)
        val savedUid = AdiOneSignalManager.getLastUserId(applicationContext)
        val savedDb = listeningDbId.ifBlank { AdiOneSignalManager.getLastDatabaseId(applicationContext) }
        if (localStore.getKeepAliveServiceEnabled() && savedUid.isNotBlank() && savedDb.isNotBlank()) {
            runCatching {
                val restartIntent = Intent(applicationContext, AdiMessagingKeepAliveService::class.java).apply {
                    putExtra(EXTRA_DATABASE_ID, savedDb)
                }
                val pi = PendingIntent.getForegroundService(
                    applicationContext,
                    SERVICE_NOTIFICATION_ID + 1,
                    restartIntent,
                    PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                )
                val am = getSystemService(AlarmManager::class.java)
                am?.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + 1_500L,
                    pi
                )
            }.onFailure { err ->
                Log.w(TAG, "Failed to schedule keep-alive restart: ${err.message}")
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    @Suppress("DEPRECATION")
    private fun wakeScreenBriefly() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            if (!pm.isInteractive) {
                val wl = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                    "AdiOs:IncomingCallWake"
                )
                wl.acquire(5_000L)
            }
        }.onFailure { err ->
            Log.w(TAG, "WakeLock skipped: ${err.message}")
        }
    }

    override fun onDestroy() {
        detachBackgroundListeners()
        _isRunning.value = false
        super.onDestroy()
    }

    private fun ensureServiceChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                "خدمة استقبال الرسائل والمكالمات",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "تحافظ على جاهزية إشعارات الرسائل والمكالمات في الخلفية"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            SERVICE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("ADI OS")
            .setContentText("متصل في الخلفية لاستقبال الرسائل والمكالمات")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pi)
            .build()
    }

    companion object {
        private const val TAG = "AdiKeepAliveService"
        const val SERVICE_CHANNEL_ID = "adi_keep_alive_service"
        private const val SERVICE_NOTIFICATION_ID = 9001
        private const val EXTRA_DATABASE_ID = "extra_database_id"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context, databaseId: String = "") {
            val intent = Intent(context.applicationContext, AdiMessagingKeepAliveService::class.java).apply {
                if (databaseId.isNotBlank()) putExtra(EXTRA_DATABASE_ID, databaseId)
            }
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, AdiMessagingKeepAliveService::class.java)
            runCatching { context.applicationContext.stopService(intent) }
        }
    }
}

class AdiBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            ConnectNotificationHelper.ensureChannel(context)
            AdiOneSignalManager.init(context)
            val savedUid = AdiOneSignalManager.getLastUserId(context)
            val savedDb = AdiOneSignalManager.getLastDatabaseId(context)
            if (savedUid.isNotBlank() && savedDb.isNotBlank() &&
                ConnectLocalStore(context).getKeepAliveServiceEnabled()
            ) {
                AdiMessagingKeepAliveService.start(context, savedDb)
            }
        }
    }
}
