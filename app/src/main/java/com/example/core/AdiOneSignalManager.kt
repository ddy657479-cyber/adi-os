package com.example.core

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.onesignal.OneSignal
import com.onesignal.notifications.INotificationClickEvent
import com.onesignal.notifications.INotificationClickListener
import com.onesignal.notifications.INotificationLifecycleListener
import com.onesignal.notifications.INotificationWillDisplayEvent
import com.onesignal.user.subscriptions.IPushSubscriptionObserver
import com.onesignal.user.subscriptions.PushSubscriptionChangedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Manages OneSignal push notifications (free, no Cloud Functions required):
 * - Initializes OneSignal with `BuildConfig.ONESIGNAL_APP_ID`.
 * - Maps signed-in user UID via `OneSignal.login(userId)` so devices can be targeted safely
 *   by `external_id` without exposing other users' subscription IDs.
 * - Persists the current device's OneSignal Push Subscription (Player) ID under
 *   `users/{userId}/onesignal_id/{subId}` (strictly owner-only Firestore rules).
 * - Sends message push notifications via the OneSignal REST API when
 *   `BuildConfig.ONESIGNAL_REST_API_KEY` is configured in the AI Studio Secrets panel.
 */
object AdiOneSignalManager {
    private const val TAG = "AdiOneSignalManager"
    const val DEFAULT_ONESIGNAL_APP_ID = "ef120a60-070c-40ed-9af1-82abd2622979"
    private const val PREFS_NAME = "adi_onesignal_prefs"
    private const val KEY_LAST_USER_ID = "last_user_id"
    private const val KEY_LAST_DB_ID = "last_db_id"
    private const val KEY_LAST_SUB_DOC_ID = "last_sub_doc_id"
    private const val NOTIFICATIONS_API_URL = "https://api.onesignal.com/notifications"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var initialized = false

    private val _pendingOpenRoomId = MutableStateFlow<String?>(null)
    val pendingOpenRoomId: StateFlow<String?> = _pendingOpenRoomId.asStateFlow()

    private val _pushDiagnostics = MutableStateFlow("جارٍ التحقق...")
    val pushDiagnostics: StateFlow<String> = _pushDiagnostics.asStateFlow()

    private val appId: String
        get() = BuildConfig.ONESIGNAL_APP_ID.trim().ifBlank { DEFAULT_ONESIGNAL_APP_ID }

    private val restApiKey: String
        get() = BuildConfig.ONESIGNAL_REST_API_KEY.trim()

    fun isConfigured(): Boolean = appId.length >= 8 && !appId.contains("YOUR_", ignoreCase = true)

    fun isRestApiConfigured(): Boolean =
        isConfigured() && restApiKey.length >= 8 && !restApiKey.contains("YOUR_", ignoreCase = true)

    fun refreshDiagnostics() {
        _pushDiagnostics.value = when {
            !isConfigured() -> "ONESIGNAL_APP_ID غير مضبوط"
            !isRestApiConfigured() -> "يحتاج ONESIGNAL_REST_API_KEY في Secrets للإشعارات عند إغلاق التطبيق تماماً"
            else -> "جاهز لإرسال إشعارات الخلفية عبر OneSignal"
        }
    }

    fun consumePendingOpenRoom() {
        _pendingOpenRoomId.value = null
    }

    private fun docIdFor(playerId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(playerId.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(40)
    }

    private fun deviceModelLabel(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        return listOf(manufacturer, model).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { "Android" }
            .take(80)
    }

    fun init(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        if (!isConfigured()) {
            Log.w(TAG, "ONESIGNAL_APP_ID is not set in AI Studio Secrets; skipping OneSignal init.")
            return
        }

        runCatching {
            ConnectNotificationHelper.ensureChannel(appContext)
            OneSignal.initWithContext(appContext, appId)

            OneSignal.Notifications.addClickListener(object : INotificationClickListener {
                override fun onClick(event: INotificationClickEvent) {
                    val data = event.notification.additionalData
                    val roomId = data?.optString("roomId").orEmpty().trim()
                        .ifBlank { data?.optString(ConnectNotificationHelper.EXTRA_OPEN_CONNECT_ROOM_ID).orEmpty().trim() }
                    if (roomId.isNotBlank()) {
                        _pendingOpenRoomId.value = roomId
                    }
                }
            })

            // OneSignal v5 equivalent of deprecated setNotificationWillShowInForegroundHandler
            OneSignal.Notifications.addForegroundLifecycleListener(object : INotificationLifecycleListener {
                override fun onWillDisplay(event: INotificationWillDisplayEvent) {
                    val data = event.notification.additionalData
                    val type = data?.optString("type").orEmpty().trim().uppercase()
                    // Call lifecycle pushes are rendered by AdiOneSignalCallExtension / IncomingCallActivity
                    if (type == "CALL" || type == "CALL_CANCEL" || type == "MISSED_CALL") {
                        event.preventDefault()
                        return
                    }
                    val roomId = data?.optString("roomId").orEmpty().trim()
                        .ifBlank { data?.optString(ConnectNotificationHelper.EXTRA_OPEN_CONNECT_ROOM_ID).orEmpty().trim() }
                    val inAppEnabled = ConnectLocalStore(appContext).getInAppNotificationsEnabled()
                    val suppressForActiveChat = ConnectNotificationHelper.isAppInForeground &&
                        roomId.isNotBlank() &&
                        ConnectNotificationHelper.activeOpenRoomId == roomId
                    event.preventDefault()
                    if (inAppEnabled && !suppressForActiveChat) {
                        event.notification.display()
                    }
                }
            })

            refreshDiagnostics()

            OneSignal.User.pushSubscription.addObserver(object : IPushSubscriptionObserver {
                override fun onPushSubscriptionChange(state: PushSubscriptionChangedState) {
                    val playerId = state.current.id.trim()
                    if (playerId.length >= 6) {
                        scope.launch { savePlayerIdIfSignedIn(appContext, playerId) }
                    }
                }
            })

            initialized = true
        }.onFailure { err ->
            Log.w(TAG, "OneSignal init failed: ${err.message}")
        }
    }

    fun rememberSessionContext(context: Context, userId: String, databaseId: String) {
        if (userId.isBlank() || databaseId.isBlank()) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_USER_ID, userId)
            .putString(KEY_LAST_DB_ID, databaseId)
            .apply()
    }

    fun getLastUserId(context: Context): String =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_USER_ID, null).orEmpty()

    fun getLastDatabaseId(context: Context): String =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LAST_DB_ID, null).orEmpty()

    fun clearSessionContext(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LAST_USER_ID)
            .remove(KEY_LAST_DB_ID)
            .remove(KEY_LAST_SUB_DOC_ID)
            .apply()
    }

    suspend fun loginAndSync(context: Context, userId: String, databaseId: String) {
        if (userId.isBlank() || databaseId.isBlank()) return
        rememberSessionContext(context, userId, databaseId)
        if (!initialized) init(context)
        if (!initialized) return

        runCatching { OneSignal.login(userId) }
            .onFailure { Log.w(TAG, "OneSignal.login failed: ${it.message}") }

        if (ConnectNotificationHelper.hasNotificationPermission(context)) {
            runCatching { OneSignal.User.pushSubscription.optIn() }
                .onFailure { Log.w(TAG, "OneSignal optIn failed: ${it.message}") }
        }

        val playerId = runCatching { OneSignal.User.pushSubscription.id }.getOrNull().orEmpty().trim()
        if (playerId.length >= 6) {
            savePlayerId(context, userId, databaseId, playerId)
        }
    }

    private suspend fun savePlayerIdIfSignedIn(context: Context, playerId: String) {
        val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedUid = prefs.getString(KEY_LAST_USER_ID, null).orEmpty()
        val databaseId = prefs.getString(KEY_LAST_DB_ID, null).orEmpty()
        if (currentUid.isBlank() || currentUid != storedUid || databaseId.isBlank()) return
        savePlayerId(context, currentUid, databaseId, playerId)
    }

    private suspend fun savePlayerId(
        context: Context,
        userId: String,
        databaseId: String,
        rawPlayerId: String
    ) {
        val playerId = rawPlayerId.trim()
        if (userId.isBlank() || databaseId.isBlank() || playerId.length < 6 || playerId.length > 256) return

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val newDocId = docIdFor(playerId)
        val previousDocId = prefs.getString(KEY_LAST_SUB_DOC_ID, null).orEmpty()
        val db = AdiFirebaseProvider.getFirestore(databaseId)
        val col = db.collection("users").document(userId).collection("onesignal_id")
        val docRef = col.document(newDocId)
        val deviceModel = deviceModelLabel()

        runCatching {
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "playerId" to playerId,
                        "platform" to "ANDROID",
                        "deviceModel" to deviceModel,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to userId,
                        "playerId" to playerId,
                        "platform" to "ANDROID",
                        "deviceModel" to deviceModel,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (previousDocId.isNotBlank() && previousDocId != newDocId) {
                runCatching { col.document(previousDocId).delete().await() }
            }

            prefs.edit()
                .putString(KEY_LAST_USER_ID, userId)
                .putString(KEY_LAST_DB_ID, databaseId)
                .putString(KEY_LAST_SUB_DOC_ID, newDocId)
                .apply()
        }.onFailure { err ->
            Log.w(TAG, "Failed to persist OneSignal Player ID: ${err.message}")
        }
    }

    suspend fun logoutAndRemove(context: Context, userId: String, databaseId: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedDocId = prefs.getString(KEY_LAST_SUB_DOC_ID, null).orEmpty()
        val currentPlayerId = if (initialized) {
            runCatching { OneSignal.User.pushSubscription.id }.getOrNull().orEmpty().trim()
        } else ""
        clearSessionContext(context)

        if (initialized) {
            runCatching { OneSignal.logout() }
                .onFailure { Log.w(TAG, "OneSignal.logout failed: ${it.message}") }
        }

        if (userId.isBlank() || databaseId.isBlank()) return
        val db = AdiFirebaseProvider.getFirestore(databaseId)
        val col = db.collection("users").document(userId).collection("onesignal_id")
        val idsToDelete = buildSet {
            if (storedDocId.isNotBlank()) add(storedDocId)
            if (currentPlayerId.length >= 6) add(docIdFor(currentPlayerId))
        }
        idsToDelete.forEach { docId ->
            runCatching { col.document(docId).delete().await() }
                .onFailure { Log.w(TAG, "Failed to delete OneSignal ID doc: ${it.message}") }
        }
    }

    suspend fun sendMessagePush(
        recipientUids: List<String>,
        roomId: String,
        title: String,
        body: String
    ): Boolean = sendDirectPush(
        recipientUids = recipientUids,
        roomId = roomId,
        type = "MESSAGE",
        title = title,
        body = body
    )

    suspend fun sendCallPush(
        recipientUids: List<String>,
        callId: String,
        roomId: String,
        callerUid: String,
        callerName: String,
        roomTitle: String,
        isVideo: Boolean,
        isGroup: Boolean
    ): Boolean {
        val label = when {
            isGroup && isVideo -> "مكالمة فيديو جماعية واردة"
            isGroup -> "مكالمة صوتية جماعية واردة"
            isVideo -> "مكالمة فيديو واردة"
            else -> "مكالمة صوتية واردة"
        }
        return sendDirectPush(
            recipientUids = recipientUids,
            roomId = roomId,
            type = "CALL",
            title = if (isGroup && roomTitle.isNotBlank()) roomTitle else callerName.ifBlank { "مكالمة واردة" },
            body = label,
            channelId = ConnectNotificationHelper.CALL_CHANNEL_ID,
            ttlSeconds = 45,
            extraData = mapOf(
                "callId" to callId,
                "callerUid" to callerUid,
                "callerName" to callerName.take(60),
                "roomTitle" to roomTitle.take(80),
                "isVideo" to isVideo,
                "isGroup" to isGroup
            )
        )
    }

    suspend fun sendCallCancelPush(
        recipientUids: List<String>,
        callId: String,
        roomId: String,
        callerName: String,
        isVideo: Boolean,
        missed: Boolean
    ): Boolean = sendDirectPush(
        recipientUids = recipientUids,
        roomId = roomId,
        type = "CALL_CANCEL",
        title = if (missed) "مكالمة فائتة" else "انتهت المكالمة",
        body = if (missed) "لم ترد على مكالمة من ${callerName.ifBlank { "مستخدم ADI" }}" else "انتهت المكالمة",
        channelId = ConnectNotificationHelper.CALL_CHANNEL_ID,
        ttlSeconds = 120,
        extraData = mapOf(
            "callId" to callId,
            "callerName" to callerName.take(60),
            "isVideo" to isVideo,
            "missed" to missed
        )
    )

    suspend fun sendMissedCallPush(
        recipientUids: List<String>,
        callId: String,
        roomId: String,
        callerName: String,
        isVideo: Boolean
    ): Boolean {
        val typeLabel = if (isVideo) "مكالمة فيديو فائتة" else "مكالمة صوتية فائتة"
        return sendDirectPush(
            recipientUids = recipientUids,
            roomId = roomId,
            type = "MISSED_CALL",
            title = "مكالمة فائتة",
            body = "$typeLabel من ${callerName.ifBlank { "مستخدم ADI" }}",
            channelId = ConnectNotificationHelper.CALL_CHANNEL_ID,
            ttlSeconds = 86400,
            extraData = mapOf(
                "callId" to callId,
                "callerName" to callerName.take(60),
                "isVideo" to isVideo
            )
        )
    }

    suspend fun sendDirectPush(
        recipientUids: List<String>,
        roomId: String,
        type: String,
        title: String,
        body: String,
        channelId: String = ConnectNotificationHelper.CHANNEL_ID,
        ttlSeconds: Int = 86400,
        extraData: Map<String, Any> = emptyMap()
    ): Boolean = withContext(Dispatchers.IO) {
        val targets = recipientUids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (targets.isEmpty()) return@withContext false
        if (!isRestApiConfigured()) {
            _pushDiagnostics.value = "يحتاج ONESIGNAL_REST_API_KEY في Secrets للإشعارات عند إغلاق التطبيق تماماً"
            Log.w(TAG, "ONESIGNAL_REST_API_KEY not configured; skipping OneSignal REST push.")
            return@withContext false
        }

        val safeTitle = title.ifBlank { "رسالة جديدة" }.take(60)
        val safeBody = body.ifBlank { "لديك إشعار جديد" }.take(160)

        val payload = JSONObject().apply {
            put("app_id", appId)
            put("target_channel", "push")
            put("include_aliases", JSONObject().apply {
                put("external_id", JSONArray(targets))
            })
            put("headings", JSONObject().apply {
                put("en", safeTitle)
                put("ar", safeTitle)
            })
            put("contents", JSONObject().apply {
                put("en", safeBody)
                put("ar", safeBody)
            })
            put("data", JSONObject().apply {
                put("type", type)
                if (roomId.isNotBlank()) {
                    put("roomId", roomId)
                    put(ConnectNotificationHelper.EXTRA_OPEN_CONNECT_ROOM_ID, roomId)
                }
                extraData.forEach { (k, v) -> put(k, v) }
            })
            put("existing_android_channel_id", channelId)
            put("android_visibility", 1)
            put("priority", 10)
            put("ttl", ttlSeconds)
        }

        val request = Request.Builder()
            .url(NOTIFICATIONS_API_URL)
            .addHeader("Authorization", "Key $restApiKey")
            .addHeader("Accept", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    _pushDiagnostics.value = "فشل إرسال OneSignal: HTTP ${response.code}"
                    Log.w(TAG, "OneSignal push failed: HTTP ${response.code} ${rawBody.take(300)}")
                    false
                } else {
                    val json = runCatching { JSONObject(rawBody) }.getOrNull()
                    val errors = json?.optJSONArray("errors")
                    val notifId = json?.optString("id").orEmpty()
                    if (errors != null && errors.length() > 0 && notifId.isBlank()) {
                        val firstErr = errors.optString(0).take(120)
                        _pushDiagnostics.value = "OneSignal: $firstErr"
                        Log.w(TAG, "OneSignal accepted HTTP 200 with error: $firstErr")
                        false
                    } else {
                        _pushDiagnostics.value = "جاهز لإرسال إشعارات الخلفية عبر OneSignal"
                        true
                    }
                }
            }
        }.onFailure { err ->
            _pushDiagnostics.value = "خطأ اتصال بـ OneSignal: ${err.localizedMessage ?: "غير معروف"}"
            Log.w(TAG, "OneSignal push error: ${err.message}")
        }.getOrDefault(false)
    }
}
