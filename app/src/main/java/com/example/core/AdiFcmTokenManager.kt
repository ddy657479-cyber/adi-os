package com.example.core

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

/**
 * Manages per-device FCM registration tokens in Firestore under
 * `users/{userId}/fcm_tokens/{tokenId}` (strictly owner-only rules).
 */
object AdiFcmTokenManager {
    private const val TAG = "AdiFcmTokenManager"
    private const val PREFS_NAME = "adi_fcm_prefs"
    private const val KEY_LAST_USER_ID = "last_user_id"
    private const val KEY_LAST_DB_ID = "last_db_id"
    private const val KEY_LAST_TOKEN_ID = "last_token_id"

    fun tokenIdFor(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(40)
    }

    private fun deviceModelLabel(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val combined = listOf(manufacturer, model).filter { it.isNotBlank() }.joinToString(" ")
        return combined.ifBlank { "Android" }.take(80)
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

    fun clearSessionContext(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LAST_USER_ID)
            .remove(KEY_LAST_DB_ID)
            .remove(KEY_LAST_TOKEN_ID)
            .apply()
    }

    suspend fun syncCurrentToken(context: Context, userId: String, databaseId: String) {
        if (userId.isBlank() || databaseId.isBlank()) return
        rememberSessionContext(context, userId, databaseId)
        val token = runCatching { FirebaseMessaging.getInstance().token.await() }
            .onFailure { Log.w(TAG, "Failed to fetch FCM token: ${it.message}") }
            .getOrNull()
            ?.trim()
            .orEmpty()
        if (token.length < 20) return
        saveToken(context, userId, databaseId, token)
    }

    suspend fun saveTokenIfSignedIn(context: Context, token: String) {
        val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedUid = prefs.getString(KEY_LAST_USER_ID, null).orEmpty()
        val databaseId = prefs.getString(KEY_LAST_DB_ID, null).orEmpty()
        if (currentUid.isBlank() || currentUid != storedUid || databaseId.isBlank()) return
        saveToken(context, currentUid, databaseId, token)
    }

    suspend fun saveToken(
        context: Context,
        userId: String,
        databaseId: String,
        rawToken: String
    ) {
        val token = rawToken.trim()
        if (userId.isBlank() || databaseId.isBlank() || token.length < 20 || token.length > 4096) return

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val newTokenId = tokenIdFor(token)
        val previousTokenId = prefs.getString(KEY_LAST_TOKEN_ID, null).orEmpty()
        val db = AdiFirebaseProvider.getFirestore(databaseId)
        val tokensCol = db.collection("users").document(userId).collection("fcm_tokens")
        val docRef = tokensCol.document(newTokenId)
        val deviceModel = deviceModelLabel()

        runCatching {
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "token" to token,
                        "platform" to "ANDROID",
                        "deviceModel" to deviceModel,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to userId,
                        "token" to token,
                        "platform" to "ANDROID",
                        "deviceModel" to deviceModel,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (previousTokenId.isNotBlank() && previousTokenId != newTokenId) {
                runCatching { tokensCol.document(previousTokenId).delete().await() }
            }

            prefs.edit()
                .putString(KEY_LAST_USER_ID, userId)
                .putString(KEY_LAST_DB_ID, databaseId)
                .putString(KEY_LAST_TOKEN_ID, newTokenId)
                .apply()
        }.onFailure { err ->
            Log.w(TAG, "Failed to persist FCM token: ${err.message}")
        }
    }

    suspend fun removeCurrentToken(context: Context, userId: String, databaseId: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedTokenId = prefs.getString(KEY_LAST_TOKEN_ID, null).orEmpty()
        clearSessionContext(context)
        if (userId.isBlank() || databaseId.isBlank()) return

        val db = AdiFirebaseProvider.getFirestore(databaseId)
        val tokensCol = db.collection("users").document(userId).collection("fcm_tokens")
        val idsToDelete = buildSet {
            if (storedTokenId.isNotBlank()) add(storedTokenId)
            val fetchedToken = runCatching { FirebaseMessaging.getInstance().token.await() }
                .getOrNull()
                ?.trim()
                .orEmpty()
            if (fetchedToken.length >= 20) add(tokenIdFor(fetchedToken))
        }
        idsToDelete.forEach { tokenId ->
            runCatching { tokensCol.document(tokenId).delete().await() }
                .onFailure { Log.w(TAG, "Failed to delete FCM token doc: ${it.message}") }
        }
    }
}
