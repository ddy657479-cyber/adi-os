package com.example.core

import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.storage.FirebaseStorage

/**
 * Centralized, lightweight Firebase Firestore & Storage provider configured from
 * google-services.json with zero hardcoded keys.
 *
 * - Firestore: bounded offline disk persistence (40 MB LRU cache)
 * - Storage: explicit bucket resolved from FirebaseOptions.storageBucket
 */
object AdiFirebaseProvider {
    private const val TAG = "AdiFirebaseProvider"
    private const val OFFLINE_CACHE_BYTES = 40L * 1024L * 1024L // 40 MB bounded LRU cache

    @Volatile
    private var cachedInstance: FirebaseFirestore? = null
    @Volatile
    private var cachedDatabaseId: String? = null
    @Volatile
    private var cachedStorage: FirebaseStorage? = null
    @Volatile
    private var cachedBucketUrl: String? = null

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
                Log.d(TAG, "Firestore settings already configured: ${err.message}")
            }
            cachedInstance = db
            cachedDatabaseId = databaseId
            db
        }
    }

    /**
     * Resolves the explicit Storage bucket name from the project's Firebase configuration
     * (`google-services.json` -> `project_info.storage_bucket`).
     */
    fun getConfiguredBucketName(): String {
        val raw = runCatching { FirebaseApp.getInstance().options.storageBucket.orEmpty() }
            .getOrDefault("")
            .trim()
        return raw.removePrefix("gs://").trimEnd('/')
    }

    /**
     * Returns a [FirebaseStorage] instance explicitly bound to `gs://<configured-bucket>`.
     * Fails loudly if `storage_bucket` is missing from project configuration.
     */
    fun getStorage(): FirebaseStorage {
        val bucketName = getConfiguredBucketName()
        require(bucketName.isNotBlank()) {
            "Firebase storage_bucket غير مضبوط في تهيئة المشروع (google-services.json)."
        }
        val bucketUrl = "gs://$bucketName"
        val current = cachedStorage
        if (current != null && cachedBucketUrl == bucketUrl) return current
        return synchronized(this) {
            val again = cachedStorage
            if (again != null && cachedBucketUrl == bucketUrl) return@synchronized again
            val instance = FirebaseStorage.getInstance(bucketUrl)
            cachedStorage = instance
            cachedBucketUrl = bucketUrl
            instance
        }
    }
}

/**
 * Canonical Firebase Storage path builders for ADI OS media.
 *
 * Uses `chat_media/{chatId}/{userId}/{fileName}` so Storage Rules can enforce
 * strict owner-write isolation directly from the path segment (`request.auth.uid == userId`).
 */
object AdiStoragePaths {
    private val safeCharsRegex = Regex("[^a-zA-Z0-9._\\-]")

    private fun sanitizeSegment(raw: String): String =
        raw.trim().replace(safeCharsRegex, "_").take(128).ifBlank { "unknown" }

    private fun sanitizeFileName(raw: String): String =
        raw.trim().replace(safeCharsRegex, "_").take(160).ifBlank { "media.bin" }

    fun chatMediaPath(chatId: String, userId: String, fileName: String): String =
        "chat_media/${sanitizeSegment(chatId)}/${sanitizeSegment(userId)}/${sanitizeFileName(fileName)}"

    fun chatImagePath(chatId: String, userId: String, messageId: String, ext: String = "jpg"): String =
        chatMediaPath(chatId, userId, "${sanitizeSegment(messageId)}.${ext.trimStart('.')}")

    fun chatVideoPath(chatId: String, userId: String, messageId: String, ext: String = "mp4"): String =
        chatMediaPath(chatId, userId, "${sanitizeSegment(messageId)}.${ext.trimStart('.')}")

    fun chatVoicePath(chatId: String, userId: String, messageId: String, ext: String = "m4a"): String =
        chatMediaPath(chatId, userId, "${sanitizeSegment(messageId)}.${ext.trimStart('.')}")

    fun userAvatarPath(uid: String): String = "users/${sanitizeSegment(uid)}/profile/avatar.jpg"
    fun userBannerPath(uid: String): String = "users/${sanitizeSegment(uid)}/profile/banner.jpg"
}
