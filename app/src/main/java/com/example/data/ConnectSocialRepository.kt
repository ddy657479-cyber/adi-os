package com.example.data

import com.example.core.ConnectQrHelper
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ConnectSocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول عبر Google لاستخدام ADI CONNECT.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("تغيّرت الجلسة الحالية؛ أُوقفت العملية.")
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

    // --- Profile, Unique @Username, Privacy & Presence ---
    suspend fun updateProfileDetails(
        userId: String,
        currentProfile: ConnectProfile,
        displayName: String,
        rawUsername: String,
        bio: String,
        statusText: String,
        photoUrl: String,
        bannerUrl: String = currentProfile.bannerUrl,
        bannerOffsetY: Double = currentProfile.bannerOffsetY,
        bannerZoom: Double = currentProfile.bannerZoom
    ): Result<ConnectProfile> {
        val path = "connect_profiles/$userId"
        return try {
            val uid = requireUserId(userId)
            val safeName = displayName.trim().ifBlank { "مستكشف ADI" }.take(60)
            val safeBio = bio.trim().take(200)
            val safeStatus = statusText.trim().take(60)
            val safePhoto = photoUrl.trim().take(45_000)
            val safeBanner = bannerUrl.trim().take(65_000)
            val safeOffsetY = bannerOffsetY.coerceIn(-1.0, 1.0)
            val safeZoom = bannerZoom.coerceIn(1.0, 3.0)
            val newUsername = ConnectQrHelper.normalizeUsername(rawUsername)
            val oldUsername = ConnectQrHelper.normalizeUsername(currentProfile.username)

            if (rawUsername.trim().isNotEmpty() && !ConnectQrHelper.isValidUsername(rawUsername)) {
                return Result.failure(
                    IllegalArgumentException("اسم المستخدم يجب أن يكون 3–24 حرفاً إنجليزياً صغيراً أو أرقاماً أو (_).")
                )
            }

            // Atomically reserve new @username and release old one if changed
            if (newUsername.isNotEmpty() && newUsername != oldUsername) {
                val newRef = db.collection("connect_usernames").document(newUsername)
                val oldRef = if (oldUsername.isNotEmpty()) {
                    db.collection("connect_usernames").document(oldUsername)
                } else null

                db.runTransaction { tx ->
                    val existingNew = tx.get(newRef)
                    if (existingNew.exists() && existingNew.getString("userId") != uid) {
                        throw IllegalStateException("اسم المستخدم @$newUsername مستخدم بالفعل. اختر اسماً آخر.")
                    }
                    if (oldRef != null) {
                        val existingOld = tx.get(oldRef)
                        if (existingOld.exists() && existingOld.getString("userId") == uid) {
                            tx.delete(oldRef)
                        }
                    }
                    tx.set(
                        newRef,
                        mapOf(
                            "username" to newUsername,
                            "userId" to uid,
                            "displayName" to safeName,
                            "photoUrl" to safePhoto,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()
            } else if (newUsername.isNotEmpty()) {
                runCatching {
                    db.collection("connect_usernames").document(newUsername).update(
                        mapOf(
                            "displayName" to safeName,
                            "photoUrl" to safePhoto,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            db.collection("connect_profiles").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "username" to newUsername,
                    "bio" to safeBio,
                    "statusText" to safeStatus,
                    "photoUrl" to safePhoto,
                    "bannerUrl" to safeBanner,
                    "bannerOffsetY" to safeOffsetY,
                    "bannerZoom" to safeZoom,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (currentProfile.inviteCode.length >= 6) {
                runCatching {
                    db.collection("connect_invites").document(currentProfile.inviteCode).update(
                        mapOf(
                            "displayTitle" to safeName.take(80),
                            "photoUrl" to safePhoto,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(
                currentProfile.copy(
                    displayName = safeName,
                    username = newUsername,
                    bio = safeBio,
                    statusText = safeStatus,
                    photoUrl = safePhoto,
                    bannerUrl = safeBanner,
                    bannerOffsetY = safeOffsetY,
                    bannerZoom = safeZoom
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivacyAndNotifications(
        userId: String,
        showOnlineStatus: Boolean,
        showLastSeen: Boolean,
        messagePrivacy: PrivacyLevel,
        photoPrivacy: PrivacyLevel,
        bioPrivacy: PrivacyLevel,
        notifyMessages: Boolean,
        notifyFriendRequests: Boolean,
        notifyGroups: Boolean
    ): Result<Unit> {
        val path = "connect_profiles/$userId"
        return try {
            val uid = requireUserId(userId)
            db.collection("connect_profiles").document(uid).update(
                mapOf(
                    "showOnlineStatus" to showOnlineStatus,
                    "showLastSeen" to showLastSeen,
                    "messagePrivacy" to messagePrivacy.name,
                    "photoPrivacy" to photoPrivacy.name,
                    "bioPrivacy" to bioPrivacy.name,
                    "notifyMessages" to notifyMessages,
                    "notifyFriendRequests" to notifyFriendRequests,
                    "notifyGroups" to notifyGroups,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setPresence(userId: String, online: Boolean) {
        runCatching {
            val uid = requireUserId(userId)
            db.collection("connect_profiles").document(uid).update(
                mapOf(
                    "online" to online,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun fetchUserProfile(userId: String): ConnectProfile? = runCatching {
        val snap = db.collection("connect_profiles").document(userId).get().await()
        if (snap.exists()) {
            snap.toObject(ConnectProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else null
    }.getOrNull()

    // --- Exact @username Search ---
    suspend fun searchByUsername(rawUsername: String): Result<ConnectProfile> {
        val clean = ConnectQrHelper.normalizeUsername(rawUsername)
        val path = "connect_usernames/$clean"
        return try {
            requireUserId()
            if (clean.length < 3) {
                return Result.failure(IllegalArgumentException("أدخل اسم مستخدم لا يقل عن 3 أحرف (مثال: @ali_adi)."))
            }
            val uSnap = db.collection("connect_usernames").document(clean).get().await()
            if (!uSnap.exists()) {
                return Result.failure(IllegalArgumentException("لم يُعثر على حساب بالاسم @$clean."))
            }
            val targetUid = uSnap.getString("userId").orEmpty()
            val pSnap = db.collection("connect_profiles").document(targetUid).get().await()
            val profile = pSnap.toObject(ConnectProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("تعذر قراءة بيانات الحساب."))
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    // --- Friends & Friend Requests ---
    fun observeFriends(userId: String): Flow<List<ConnectFriend>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/friends"
        emitAll(
            db.collection("users").document(uid).collection("friends")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ConnectFriend::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .guardStream(OperationType.LIST, path, uid)
        )
    }

    fun observeFriendRequests(userId: String): Flow<List<ConnectFriendRequest>> = flow {
        val uid = requireUserId(userId)
        val incoming = db.collection("connect_friend_requests")
            .whereEqualTo("toUid", uid)
            .snapshots()
            .map { it.toObjects(ConnectFriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardStream(OperationType.LIST, "connect_friend_requests", uid)
        val outgoing = db.collection("connect_friend_requests")
            .whereEqualTo("fromUid", uid)
            .snapshots()
            .map { it.toObjects(ConnectFriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardStream(OperationType.LIST, "connect_friend_requests", uid)

        emitAll(
            combine(incoming, outgoing) { inc, out ->
                (inc + out)
                    .distinctBy { it.id }
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
        )
    }

    suspend fun sendFriendRequest(
        userId: String,
        myProfile: ConnectProfile,
        target: ConnectProfile
    ): Result<Unit> {
        val path = "connect_friend_requests/${userId}__${target.userId}"
        return try {
            val uid = requireUserId(userId)
            require(target.userId.isNotBlank() && target.userId != uid) { "لا يمكنك إضافة نفسك كصديق." }
            val reqId = "${uid}__${target.userId}"
            val reqRef = db.collection("connect_friend_requests").document(reqId)
            val existing = runCatching { reqRef.get().await() }.getOrNull()
            if (existing != null && existing.exists()) {
                val status = existing.getString("status")
                when (status) {
                    FriendRequestStatus.PENDING.name ->
                        return Result.failure(IllegalStateException("أرسلت طلب صداقة لهذا المستخدم مسبقاً."))
                    FriendRequestStatus.ACCEPTED.name ->
                        return Result.failure(IllegalStateException("هذا المستخدم صديقك بالفعل."))
                    FriendRequestStatus.DECLINED.name -> {
                        reqRef.update(
                            mapOf(
                                "status" to FriendRequestStatus.PENDING.name,
                                "fromName" to myProfile.displayName.take(60),
                                "fromUsername" to myProfile.username.take(24),
                                "fromPhotoUrl" to myProfile.photoUrl.take(45_000),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        return Result.success(Unit)
                    }
                }
            }

            reqRef.set(
                mapOf(
                    "fromUid" to uid,
                    "toUid" to target.userId,
                    "fromName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "fromUsername" to myProfile.username.take(24),
                    "fromPhotoUrl" to myProfile.photoUrl.take(45_000),
                    "toName" to target.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "toUsername" to target.username.take(24),
                    "toPhotoUrl" to target.photoUrl.take(45_000),
                    "status" to FriendRequestStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptFriendRequest(
        userId: String,
        req: ConnectFriendRequest,
        myProfile: ConnectProfile
    ): Result<Unit> {
        val path = "connect_friend_requests/${req.id}"
        return try {
            val uid = requireUserId(userId)
            require(req.toUid == uid) { "فقط مستلم الطلب يمكنه قبوله." }
            val batch = db.batch()
            batch.update(
                db.collection("connect_friend_requests").document(req.id),
                mapOf(
                    "status" to FriendRequestStatus.ACCEPTED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("users").document(uid).collection("friends").document(req.fromUid),
                mapOf(
                    "userId" to uid,
                    "friendUid" to req.fromUid,
                    "displayName" to req.fromName.take(60).ifBlank { "صديق ADI" },
                    "username" to req.fromUsername.take(24),
                    "photoUrl" to req.fromPhotoUrl.take(45_000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("users").document(req.fromUid).collection("friends").document(uid),
                mapOf(
                    "userId" to req.fromUid,
                    "friendUid" to uid,
                    "displayName" to myProfile.displayName.take(60).ifBlank { "صديق ADI" },
                    "username" to myProfile.username.take(24),
                    "photoUrl" to myProfile.photoUrl.take(45_000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun declineOrCancelFriendRequest(userId: String, req: ConnectFriendRequest): Result<Unit> {
        val path = "connect_friend_requests/${req.id}"
        return try {
            val uid = requireUserId(userId)
            val ref = db.collection("connect_friend_requests").document(req.id)
            if (req.toUid == uid && req.status == FriendRequestStatus.PENDING.name) {
                ref.update(
                    mapOf(
                        "status" to FriendRequestStatus.DECLINED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFriend(userId: String, friendUid: String): Result<Unit> = try {
        val uid = requireUserId(userId)
        db.collection("users").document(uid).collection("friends").document(friendUid).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/$userId/friends/$friendUid")
        Result.failure(e)
    }

    suspend fun openOrCreateDirectChatWithFriend(
        userId: String,
        myProfile: ConnectProfile,
        peerUid: String,
        peerName: String,
        peerPhotoUrl: String,
        peerCodename: String
    ): Result<String> {
        return try {
            val uid = requireUserId(userId)
            val sorted = listOf(uid, peerUid).sorted()
            val roomId = "${sorted[0]}__${sorted[1]}"
            val roomRef = db.collection("connect_rooms").document(roomId)
            val existing = runCatching { roomRef.get().await() }.getOrNull()
            if (existing == null || !existing.exists()) {
                val memberProfiles = mapOf(
                    uid to mapOf(
                        "displayName" to myProfile.displayName.take(60),
                        "photoUrl" to myProfile.photoUrl.take(45_000),
                        "codename" to myProfile.handleDisplay.take(30)
                    ),
                    peerUid to mapOf(
                        "displayName" to peerName.take(60),
                        "photoUrl" to peerPhotoUrl.take(45_000),
                        "codename" to peerCodename.take(30)
                    )
                )
                roomRef.set(
                    mapOf(
                        "roomType" to ConnectRoomType.DIRECT.name,
                        "title" to peerName.take(80).ifBlank { "محادثة خاصة" },
                        "photoUrl" to peerPhotoUrl.take(45_000),
                        "ownerId" to uid,
                        "memberUids" to sorted,
                        "adminUids" to sorted,
                        "memberProfiles" to memberProfiles,
                        "inviteCode" to "",
                        "directKey" to roomId,
                        "lastMessageText" to "",
                        "lastMessageSenderId" to "",
                        "lastMessageSenderName" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "connect_rooms")
            Result.failure(e)
        }
    }

    // --- Public Rooms & Group Extras ---
    fun observePublicRooms(userId: String): Flow<List<ConnectRoom>> = flow {
        val uid = requireUserId(userId)
        emitAll(
            db.collection("connect_rooms")
                .whereEqualTo("roomType", ConnectRoomType.PUBLIC.name)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ConnectRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.memberUids.size }
                }
                .guardStream(OperationType.LIST, "connect_rooms_public", uid)
        )
    }

    suspend fun createPublicRoom(
        userId: String,
        title: String,
        photoUrl: String,
        myProfile: ConnectProfile
    ): Result<String> {
        var path = "connect_rooms"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = title.trim().take(80)
            require(safeTitle.isNotEmpty()) { "أدخل اسم الغرفة العامة." }
            val ref = db.collection("connect_rooms").document()
            path = ref.path
            ref.set(
                mapOf(
                    "roomType" to ConnectRoomType.PUBLIC.name,
                    "title" to safeTitle,
                    "photoUrl" to photoUrl.take(45_000),
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "adminUids" to listOf(uid),
                    "memberProfiles" to mapOf(
                        uid to mapOf(
                            "displayName" to myProfile.displayName.take(60),
                            "photoUrl" to myProfile.photoUrl.take(45_000),
                            "codename" to myProfile.handleDisplay.take(30)
                        )
                    ),
                    "inviteCode" to "",
                    "directKey" to "",
                    "lastMessageText" to "تم افتتاح الغرفة العامة",
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60),
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            ref.collection("messages").document().set(
                mapOf(
                    "roomId" to ref.id,
                    "senderId" to uid,
                    "senderName" to myProfile.displayName.take(60),
                    "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                    "text" to "مرحباً بالجميع في الغرفة العامة «$safeTitle»!",
                    "messageType" to ConnectMessageType.SYSTEM.name,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinPublicRoom(userId: String, room: ConnectRoom, myProfile: ConnectProfile): Result<Unit> =
        try {
            val uid = requireUserId(userId)
            if (uid !in room.memberUids) {
                db.collection("connect_rooms").document(room.id).update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "memberProfiles.$uid" to mapOf(
                            "displayName" to myProfile.displayName.take(60),
                            "photoUrl" to myProfile.photoUrl.take(45_000),
                            "codename" to myProfile.handleDisplay.take(30)
                        ),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "connect_rooms/${room.id}")
            Result.failure(e)
        }

    suspend fun addFriendToGroup(userId: String, room: ConnectRoom, friend: ConnectFriend): Result<Unit> =
        try {
            val uid = requireUserId(userId)
            require(room.isAdmin(uid)) { "يتطلب صلاحية مشرف لإضافة الأصدقاء." }
            require(friend.friendUid !in room.memberUids) { "${friend.displayName} عضو بالفعل في المجموعة." }
            db.collection("connect_rooms").document(room.id).update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(friend.friendUid),
                    "memberProfiles.${friend.friendUid}" to mapOf(
                        "displayName" to friend.displayName.take(60),
                        "photoUrl" to friend.photoUrl.take(45_000),
                        "codename" to (if (friend.username.isNotBlank()) "@${friend.username}" else "ADI").take(30)
                    ),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "connect_rooms/${room.id}")
            Result.failure(e)
        }

    suspend fun updateGroupPhoto(userId: String, room: ConnectRoom, photoUrl: String): Result<Unit> =
        try {
            val uid = requireUserId(userId)
            require(room.isAdmin(uid)) { "يتطلب صلاحية مشرف لتغيير صورة المجموعة." }
            val safePhoto = photoUrl.take(45_000)
            db.collection("connect_rooms").document(room.id).update(
                mapOf("photoUrl" to safePhoto, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            if (room.inviteCode.length >= 6) {
                runCatching {
                    db.collection("connect_invites").document(room.inviteCode).update(
                        mapOf("photoUrl" to safePhoto, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "connect_rooms/${room.id}")
            Result.failure(e)
        }

    // ─── 24h User Statuses (Stories) ───────────────────────────────────────────

    fun observeActiveStatuses(userId: String): Flow<List<ConnectStatus>> = flow {
        val uid = requireUserId(userId)
        val col = db.collection("connect_statuses")
        val ownFlow = col.whereEqualTo("userId", uid).snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toConnectStatus() } }
            .guardStream(OperationType.LIST, "connect_statuses", uid)
        val publicFlow = col.whereEqualTo("visibility", "EVERYONE").snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toConnectStatus() } }
            .guardStream(OperationType.LIST, "connect_statuses", uid)
        val friendFlow = col.whereArrayContains("allowedUids", uid).snapshots()
            .map { snap -> snap.documents.mapNotNull { it.toConnectStatus() } }
            .guardStream(OperationType.LIST, "connect_statuses", uid)

        emitAll(
            combine(ownFlow, publicFlow, friendFlow) { own, pub, fr ->
                val nowMs = System.currentTimeMillis()
                (own + pub + fr)
                    .distinctBy { it.id }
                    .filter { !it.isExpired(nowMs) }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
        )
    }

    private fun DocumentSnapshot.toConnectStatus(): ConnectStatus? =
        runCatching { toObject(ConnectStatus::class.java)?.copy(id = id) }.getOrNull()

    suspend fun createStatus(
        userId: String,
        profile: ConnectProfile,
        text: String,
        imageBase64: String,
        bgColorHex: String,
        visibility: String,
        friendUids: List<String>
    ): Result<String> = try {
        val uid = requireUserId(userId)
        val cleanText = text.trim().take(400)
        val cleanImage = imageBase64.take(180_000)
        require(cleanText.isNotEmpty() || cleanImage.length >= 20) { "أضف نصاً أو صورة للحالة." }
        val safeVis = if (visibility == "FRIENDS") "FRIENDS" else "EVERYONE"
        val allowed = (friendUids + uid).distinct().take(200)
        val expiresAt = Timestamp(java.util.Date(System.currentTimeMillis() + 24L * 3600L * 1000L))
        val docRef = db.collection("connect_statuses").document()
        val payload = hashMapOf<String, Any>(
            "userId" to uid,
            "displayName" to profile.displayName.ifBlank { "مستكشف ADI" }.take(60),
            "username" to profile.username.take(24),
            "photoUrl" to profile.photoUrl.take(45_000),
            "text" to cleanText,
            "bgColorHex" to bgColorHex.take(12).ifBlank { "#0E2E26" },
            "imageBase64" to cleanImage,
            "visibility" to safeVis,
            "allowedUids" to allowed,
            "expiresAt" to expiresAt,
            "viewerUids" to emptyList<String>(),
            "viewers" to emptyMap<String, Any>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(payload).await()
        Result.success(docRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "connect_statuses")
        Result.failure(e)
    }

    suspend fun markStatusViewed(
        userId: String,
        status: ConnectStatus,
        viewerName: String,
        viewerPhotoUrl: String = ""
    ): Result<Unit> =
        try {
            val uid = requireUserId(userId)
            if (status.userId == uid || uid in status.viewerUids) return Result.success(Unit)
            db.collection("connect_statuses").document(status.id).update(
                mapOf(
                    "viewerUids" to FieldValue.arrayUnion(uid),
                    "viewers.$uid" to mapOf(
                        "displayName" to viewerName.ifBlank { "مستخدم ADI" }.take(60),
                        "photoUrl" to viewerPhotoUrl.take(45_000)
                    ),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "connect_statuses/${status.id}")
            Result.failure(e)
        }

    suspend fun deleteStatus(userId: String, statusId: String): Result<Unit> =
        try {
            val uid = requireUserId(userId)
            val snap = db.collection("connect_statuses").document(statusId).get().await()
            require(snap.getString("userId") == uid) { "لا يمكنك حذف حالة مستخدم آخر." }
            snap.reference.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "connect_statuses/$statusId")
            Result.failure(e)
        }
}

