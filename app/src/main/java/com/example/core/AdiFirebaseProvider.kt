package com.example.core

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

/**
 * Centralized, lightweight Firebase Firestore provider configured once with bounded
 * offline disk persistence (40 MB) to reduce read costs, support offline mode,
 * and protect battery and mobile data across all ADI OS modules.
 *
 * Uses google-services.json / R.string.firestore_database_id with zero hardcoded keys.
 */
object AdiFirebaseProvider {
    private const val TAG = "AdiFirebaseProvider"
    private const val OFFLINE_CACHE_BYTES = 40L * 1024L * 1024L // 40 MB bounded LRU cache

    @Volatile
    private var cachedInstance: FirebaseFirestore? = null
    @Volatile
    private var cachedDatabaseId: String? = null

    fun getFirestore(databaseId: String): FirebaseFirestore {
        val current = cachedInstance
        if (current != null && cachedDatabaseId == databaseId) return current
        return synchronized(this) {
            val again = cachedInstance
            if (again != null && cachedDatabaseId == databaseId) return@synchronized again
            val db = FirebaseFirestore.getInstance(databaseId)
            runCatching {
                val cacheSettings = PersistentCacheSettings.newBuilder()
                    .setSizeBytes(OFFLINE_CACHE_BYTES)
                    .build()
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(cacheSettings)
                    .build()
                db.firestoreSettings = settings
            }.onFailure { err ->
                // Safe if Firestore was already initialized earlier in process lifecycle
                Log.d(TAG, "Firestore settings already configured: ${err.message}")
            }
            cachedInstance = db
            cachedDatabaseId = databaseId
            db
        }
    }
}

/**
 * Canonical storage & subcollection path definitions for ADI OS media.
 * Note: Media payloads currently persist inside strictly member-gated Firestore
 * subcollections (voice_notes / media_notes) to avoid adding an unprovisioned Storage SDK.
 * These constants keep future Firebase Storage migration consistent and predictable.
 */
object AdiStoragePaths {
    fun userAvatarPath(uid: String): String = "users/$uid/profile/avatar.jpg"
    fun userBannerPath(uid: String): String = "users/$uid/profile/banner.jpg"
    fun roomImagePath(roomId: String, messageId: String): String = "connect_rooms/$roomId/images/$messageId.jpg"
    fun roomVideoPath(roomId: String, messageId: String): String = "connect_rooms/$roomId/videos/$messageId.mp4"
    fun roomVoicePath(roomId: String, messageId: String): String = "connect_rooms/$roomId/voice/$messageId.m4a"
}
