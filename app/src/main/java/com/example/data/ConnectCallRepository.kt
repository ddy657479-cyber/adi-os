package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ConnectCallRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول عبر Google لإجراء المكالمات.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("تغيّرت الجلسة الحالية؛ تم إيقاف المكالمة.")
        }
        return uid
    }

    private fun <T> Flow<T>.guardStream(op: OperationType, path: String, uid: String): Flow<T> =
        this.catch { error ->
            val fs = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fs == null && error is CancellationException) throw error
            val ex = fs ?: (error as? Exception)
            if (ex != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(ex, op, path)
            }
            throw error
        }

    fun observeActiveCallsForUser(userId: String): Flow<List<ConnectCall>> = flow {
        val uid = requireUserId(userId)
        emitAll(
            db.collection("connect_calls")
                .whereArrayContains("memberUids", uid)
                .limit(20)
                .snapshots()
                .map { snap ->
                    val nowMs = System.currentTimeMillis()
                    snap.toObjects(ConnectCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { call ->
                            val st = CallStatus.fromRaw(call.status)
                            val ageMs = nowMs - (call.updatedAt?.toDate()?.time ?: call.createdAt?.toDate()?.time ?: nowMs)
                            (st == CallStatus.RINGING || st == CallStatus.ACTIVE) && ageMs < 6 * 60 * 60 * 1000L
                        }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(OperationType.LIST, "connect_calls", uid)
        )
    }

    fun observeCall(userId: String, callId: String): Flow<ConnectCall?> = flow {
        val uid = requireUserId(userId)
        emitAll(
            db.collection("connect_calls").document(callId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(ConnectCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .guardStream(OperationType.GET, "connect_calls/$callId", uid)
        )
    }

    fun observeSignals(userId: String, callId: String): Flow<List<CallSignal>> = flow {
        val uid = requireUserId(userId)
        emitAll(
            db.collection("connect_calls").document(callId)
                .collection("signals")
                .whereArrayContains("memberUids", uid)
                .limit(40)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSignal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.toUid == uid }
                }
                .guardStream(OperationType.LIST, "connect_calls/$callId/signals", uid)
        )
    }

    fun observeCandidates(userId: String, callId: String): Flow<List<CallCandidate>> = flow {
        val uid = requireUserId(userId)
        emitAll(
            db.collection("connect_calls").document(callId)
                .collection("candidates")
                .whereArrayContains("memberUids", uid)
                .limit(80)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallCandidate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.toUid == uid }
                }
                .guardStream(OperationType.LIST, "connect_calls/$callId/candidates", uid)
        )
    }

    suspend fun createCall(
        userId: String,
        room: ConnectRoom,
        myProfile: ConnectProfile,
        isVideo: Boolean = false
    ): Result<ConnectCall> {
        var path = "connect_calls"
        return try {
            val uid = requireUserId(userId)
            require(uid in room.memberUids) { "ليست لديك صلاحية بدء مكالمة في هذه المحادثة." }
            val callRef = db.collection("connect_calls").document()
            path = callRef.path
            val isGroup = ConnectRoomType.fromRaw(room.roomType) != ConnectRoomType.DIRECT
            val callScope = if (isGroup) "GROUP" else "DIRECT"
            val callType = if (isVideo) "video" else "audio"
            val safeTitle = room.displayTitleFor(uid).take(80).ifBlank { "مكالمة ADI CONNECT" }
            val payload = mapOf(
                "roomId" to room.id,
                "roomType" to room.roomType,
                "callType" to callType,
                "callScope" to callScope,
                "roomTitle" to safeTitle,
                "callerUid" to uid,
                "callerName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                "callerPhotoUrl" to myProfile.photoUrl.take(45_000),
                "memberUids" to room.memberUids,
                "participantUids" to listOf(uid),
                "status" to CallStatus.RINGING.name,
                "isVideo" to isVideo,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            callRef.set(payload).await()
            Result.success(
                ConnectCall(
                    id = callRef.id,
                    roomId = room.id,
                    roomType = room.roomType,
                    callType = callType,
                    callScope = callScope,
                    roomTitle = safeTitle,
                    callerUid = uid,
                    callerName = myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    callerPhotoUrl = myProfile.photoUrl.take(45_000),
                    memberUids = room.memberUids,
                    participantUids = listOf(uid),
                    status = CallStatus.RINGING.name,
                    isVideo = isVideo
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchCall(userId: String, callId: String): ConnectCall? = runCatching {
        requireUserId(userId)
        if (callId.isBlank()) return@runCatching null
        val snap = db.collection("connect_calls").document(callId).get().await()
        if (snap.exists()) {
            snap.toObject(ConnectCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else null
    }.getOrNull()

    suspend fun joinOrAnswerCall(userId: String, call: ConnectCall): Result<Unit> = try {
        val uid = requireUserId(userId)
        val updates = mutableMapOf<String, Any>(
            "status" to CallStatus.ACTIVE.name,
            "participantUids" to FieldValue.arrayUnion(uid),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (call.startedAt == null) {
            updates["startedAt"] = FieldValue.serverTimestamp()
        }
        db.collection("connect_calls").document(call.id).update(updates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "connect_calls/${call.id}")
        Result.failure(e)
    }

    suspend fun declineCall(userId: String, call: ConnectCall): Result<Unit> = try {
        requireUserId(userId)
        db.collection("connect_calls").document(call.id).update(
            mapOf(
                "status" to CallStatus.DECLINED.name,
                "endedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "connect_calls/${call.id}")
        Result.failure(e)
    }

    suspend fun leaveOrEndCall(userId: String, call: ConnectCall): Result<Unit> = try {
        val uid = requireUserId(userId)
        val remaining = call.participantUids.filter { it != uid }
        val shouldEnd = !call.isGroupCall || remaining.isEmpty()
        val updates = if (shouldEnd) {
            mapOf(
                "status" to CallStatus.ENDED.name,
                "participantUids" to remaining,
                "endedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        } else {
            mapOf(
                "participantUids" to remaining,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
        db.collection("connect_calls").document(call.id).update(updates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "connect_calls/${call.id}")
        Result.failure(e)
    }

    suspend fun sendSignal(
        userId: String,
        call: ConnectCall,
        toUid: String,
        signalType: String,
        sdp: String
    ) {
        runCatching {
            val uid = requireUserId(userId)
            val safeId = "${signalType.lowercase()}_${uid.take(8)}_${toUid.take(8)}_${System.currentTimeMillis()}"
            db.collection("connect_calls").document(call.id)
                .collection("signals").document(safeId)
                .set(
                    mapOf(
                        "callId" to call.id,
                        "roomId" to call.roomId,
                        "fromUid" to uid,
                        "toUid" to toUid,
                        "signalType" to signalType,
                        "sdp" to sdp.take(40_000),
                        "memberUids" to call.memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    suspend fun sendCandidate(
        userId: String,
        call: ConnectCall,
        toUid: String,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ) {
        runCatching {
            val uid = requireUserId(userId)
            val safeId = "ice_${uid.take(6)}_${System.currentTimeMillis()}_${(0..999).random()}"
            db.collection("connect_calls").document(call.id)
                .collection("candidates").document(safeId)
                .set(
                    mapOf(
                        "callId" to call.id,
                        "roomId" to call.roomId,
                        "fromUid" to uid,
                        "toUid" to toUid,
                        "sdpMid" to sdpMid.take(64),
                        "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                        "candidate" to candidate.take(4000),
                        "memberUids" to call.memberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }
}
