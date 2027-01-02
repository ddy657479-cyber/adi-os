package com.example.data

import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Persists user-pinned Messaging entries (direct chats, normal groups, squad groups,
 * and saved messages) under `users/{uid}/pinned/{roomId}`.
 */
class PinnedRoomsRepository(
    private val db: FirebaseFirestore
) {
    private fun pinnedCollection(userId: String) =
        db.collection("users").document(userId).collection("pinned")

    fun observePinnedRoomIds(userId: String): Flow<Set<String>> = callbackFlow {
        val cleanUid = userId.trim()
        if (cleanUid.isBlank()) {
            trySend(emptySet())
            close()
            return@callbackFlow
        }
        val registration: ListenerRegistration = pinnedCollection(cleanUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e("PinnedRoomsRepo", "observe failed for $cleanUid: ${error.message}")
                    trySend(emptySet())
                    return@addSnapshotListener
                }
                val ids = snapshot?.documents
                    ?.mapNotNull { doc -> doc.getString("roomId")?.takeIf { it.isNotBlank() } ?: doc.id }
                    ?.toSet()
                    .orEmpty()
                trySend(ids)
            }
        awaitClose { registration.remove() }
    }

    suspend fun pinRoom(userId: String, roomId: String): Result<Unit> {
        val cleanUid = userId.trim()
        val cleanRoomId = roomId.trim()
        if (cleanUid.isBlank() || cleanRoomId.isBlank()) {
            return Result.failure(IllegalArgumentException("معرّف المحادثة غير صالح."))
        }
        return try {
            pinnedCollection(cleanUid).document(cleanRoomId).set(
                mapOf(
                    "userId" to cleanUid,
                    "roomId" to cleanRoomId,
                    "pinnedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e("PinnedRoomsRepo", "pinRoom failed ($cleanRoomId): ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun unpinRoom(userId: String, roomId: String): Result<Unit> {
        val cleanUid = userId.trim()
        val cleanRoomId = roomId.trim()
        if (cleanUid.isBlank() || cleanRoomId.isBlank()) {
            return Result.failure(IllegalArgumentException("معرّف المحادثة غير صالح."))
        }
        return try {
            pinnedCollection(cleanUid).document(cleanRoomId).delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e("PinnedRoomsRepo", "unpinRoom failed ($cleanRoomId): ${e.message}")
            Result.failure(e)
        }
    }
}
