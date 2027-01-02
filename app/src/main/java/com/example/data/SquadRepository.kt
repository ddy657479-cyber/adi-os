package com.example.data

import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Manages the 4-slot Squad stored under `users/{uid}/squad/{slot_0..slot_3}`.
 * Strictly enforces per-owner writes and validates fields to match `firestore.rules`.
 */
class SquadRepository(
    private val db: FirebaseFirestore
) {
    private fun squadCollection(userId: String) =
        db.collection("users").document(userId).collection("squad")

    fun observeSquad(targetUserId: String): Flow<List<SquadMember>> = callbackFlow {
        val cleanUid = targetUserId.trim()
        if (cleanUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration: ListenerRegistration = squadCollection(cleanUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, "LIST", "users/$cleanUid/squad")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(SquadMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull()
                    }
                    ?.filter { it.slotIndex in 0 until SQUAD_MAX_SLOTS && it.name.isNotBlank() }
                    ?.sortedBy { it.slotIndex }
                    .orEmpty()
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    private fun sanitizePhotoUrl(raw: String): String {
        val trimmed = raw.trim().take(45_000)
        return when {
            trimmed.isBlank() -> ""
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("data:image/", ignoreCase = true) -> trimmed
            else -> ""
        }
    }

    suspend fun saveSlot(
        userId: String,
        slotIndex: Int,
        name: String,
        photoUrl: String,
        avatarEmoji: String,
        memberUid: String = ""
    ): Result<Unit> {
        val cleanUid = userId.trim()
        if (cleanUid.isBlank()) {
            return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        }
        if (slotIndex !in 0 until SQUAD_MAX_SLOTS) {
            return Result.failure(IllegalArgumentException("رقم الخانة غير صالح."))
        }
        val cleanName = name.trim().take(40)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("أدخل اسم اللاعب."))
        }
        val cleanPhoto = sanitizePhotoUrl(photoUrl)
        val cleanEmoji = avatarEmoji.trim().ifBlank { "🎮" }.take(16)
        val cleanMemberUid = memberUid.trim().take(128)
        val docId = squadSlotId(slotIndex)
        val path = "users/$cleanUid/squad/$docId"
        return try {
            val docRef = squadCollection(cleanUid).document(docId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "memberUid" to cleanMemberUid,
                        "name" to cleanName,
                        "photoUrl" to cleanPhoto,
                        "avatarEmoji" to cleanEmoji,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to cleanUid,
                        "slotIndex" to slotIndex,
                        "memberUid" to cleanMemberUid,
                        "name" to cleanName,
                        "photoUrl" to cleanPhoto,
                        "avatarEmoji" to cleanEmoji,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "WRITE", path)
            Result.failure(e)
        }
    }

    /**
     * Automatically syncs Squad group members into `users/{userId}/squad`
     * without overwriting unrelated manually added slots.
     */
    suspend fun syncSquadFromMembers(
        userId: String,
        groupMembers: List<SquadMember>
    ): Result<Unit> {
        val cleanUid = userId.trim()
        if (cleanUid.isBlank()) return Result.success(Unit)
        val candidates = groupMembers
            .filter { it.memberUid.isNotBlank() && it.memberUid != cleanUid && it.name.isNotBlank() }
            .distinctBy { it.memberUid }
            .take(SQUAD_MAX_SLOTS)
        if (candidates.isEmpty()) return Result.success(Unit)

        return try {
            val existingSnap = squadCollection(cleanUid).get().await()
            val existingBySlot = existingSnap.documents.mapNotNull { doc ->
                runCatching {
                    doc.toObject(SquadMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.getOrNull()
            }.associateBy { it.slotIndex }.toMutableMap()

            val existingByMemberUid = existingBySlot.values
                .filter { it.memberUid.isNotBlank() }
                .associateBy { it.memberUid }

            for (candidate in candidates) {
                val cleanName = candidate.name.trim().take(40)
                val cleanPhoto = sanitizePhotoUrl(candidate.photoUrl)
                val match = existingByMemberUid[candidate.memberUid]
                if (match != null) {
                    if (match.name != cleanName || match.photoUrl != cleanPhoto) {
                        saveSlot(
                            userId = cleanUid,
                            slotIndex = match.slotIndex,
                            name = cleanName,
                            photoUrl = cleanPhoto,
                            avatarEmoji = match.avatarEmoji.ifBlank { "🎮" },
                            memberUid = candidate.memberUid
                        )
                    }
                    continue
                }
                val freeSlot = (0 until SQUAD_MAX_SLOTS).firstOrNull { it !in existingBySlot }
                    ?: break
                val emoji = candidate.avatarEmoji.ifBlank { "🎮" }
                saveSlot(
                    userId = cleanUid,
                    slotIndex = freeSlot,
                    name = cleanName,
                    photoUrl = cleanPhoto,
                    avatarEmoji = emoji,
                    memberUid = candidate.memberUid
                )
                existingBySlot[freeSlot] = candidate.copy(slotIndex = freeSlot, userId = cleanUid)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "SYNC", "users/$cleanUid/squad")
            Result.failure(e)
        }
    }

    suspend fun deleteSlot(userId: String, slotIndex: Int): Result<Unit> {
        val cleanUid = userId.trim()
        if (cleanUid.isBlank()) {
            return Result.failure(IllegalStateException("يجب تسجيل الدخول أولاً."))
        }
        if (slotIndex !in 0 until SQUAD_MAX_SLOTS) {
            return Result.failure(IllegalArgumentException("رقم الخانة غير صالح."))
        }
        val docId = squadSlotId(slotIndex)
        val path = "users/$cleanUid/squad/$docId"
        return try {
            squadCollection(cleanUid).document(docId).delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "DELETE", path)
            Result.failure(e)
        }
    }

    private fun handleFirestoreError(error: Exception, op: String, path: String) {
        Log.e("SquadRepository", "{\"op\":\"$op\",\"path\":\"$path\",\"error\":\"${error.message}\"}")
    }
}
