package com.example.data

import com.example.core.ConnectNotificationHelper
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

class ConnectRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول عبر Google لاستخدام ADI CONNECT.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("تغيّرت الجلسة الحالية؛ أُوقفت العملية لحماية المحادثات.")
        }
        return uid
    }

    private fun <T> Flow<T>.guardStream(op: OperationType, path: String, uid: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val ex = firestoreError ?: (error as? Exception)
            if (ex != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(ex, op, path)
            }
            throw error
        }

    // --- Public Chat Profile & Personal Invite Code ---
    fun observeConnectProfile(userId: String): Flow<ConnectProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "connect_profiles/$uid"
        emitAll(
            db.collection("connect_profiles").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        runCatching {
                            snap.toObject(ConnectProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                ?.copy(
                                    isVerified = snap.getBoolean("isVerified") == true,
                                    isVip = snap.getBoolean("isVip") == true,
                                    isBanned = snap.getBoolean("isBanned") == true,
                                    isMuted = snap.getBoolean("isMuted") == true
                                )
                        }.getOrNull()
                    } else null
                }
                .guardStream(OperationType.GET, path, uid)
        )
    }

    /**
     * Observes another user's non-PII public profile (`connect_profiles/{targetUserId}`) in real time.
     * Enforces that the caller is signed in without asserting targetUserId == callerUid.
     */
    fun observePublicConnectProfile(targetUserId: String): Flow<ConnectProfile?> = flow {
        val callerUid = requireUserId()
        val safeTarget = targetUserId.trim()
        if (safeTarget.isEmpty()) {
            emit(null)
            return@flow
        }
        val path = "connect_profiles/$safeTarget"
        emitAll(
            db.collection("connect_profiles").document(safeTarget)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        runCatching {
                            snap.toObject(ConnectProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                ?.copy(
                                    isVerified = snap.getBoolean("isVerified") == true,
                                    isVip = snap.getBoolean("isVip") == true,
                                    isBanned = snap.getBoolean("isBanned") == true,
                                    isMuted = snap.getBoolean("isMuted") == true
                                )
                        }.getOrNull()
                    } else null
                }
                .guardStream(OperationType.GET, path, callerUid)
        )
    }

    suspend fun ensureConnectProfile(
        userId: String,
        displayName: String,
        codename: String,
        photoUrl: String
    ): Result<ConnectProfile> {
        val path = "connect_profiles/$userId"
        return try {
            val uid = requireUserId(userId)
            val safeName = displayName.trim().ifBlank { "مستكشف ADI" }.take(60)
            val safeCode = codename.trim().ifBlank { "ADI-${uid.take(5).uppercase()}" }.take(30)
            val safePhoto = photoUrl.trim().take(1000)

            val docRef = db.collection("connect_profiles").document(uid)
            val snap = docRef.get().await()
            val inviteCode: String
            if (!snap.exists()) {
                inviteCode = ConnectNotificationHelper.generateInviteCode("ADI")
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "codename" to safeCode,
                    "photoUrl" to safePhoto,
                    "inviteCode" to inviteCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val existing = snap.toObject(ConnectProfile::class.java)
                val existingPhoto = existing?.photoUrl.orEmpty()
                val keepExistingPhoto = existingPhoto.startsWith("data:image/") ||
                    existingPhoto.contains("res.cloudinary.com/", ignoreCase = true)
                val finalPhoto = if (keepExistingPhoto) existingPhoto else safePhoto
                inviteCode = existing?.inviteCode?.takeIf { it.length >= 6 }
                    ?: ConnectNotificationHelper.generateInviteCode("ADI")
                val safeFinalPhoto = finalPhoto.take(45_000)
                if (existing?.displayName != safeName ||
                    existing.codename != safeCode ||
                    existing.photoUrl != safeFinalPhoto ||
                    existing.inviteCode != inviteCode
                ) {
                    docRef.update(
                        mapOf(
                            "displayName" to safeName,
                            "codename" to safeCode,
                            "photoUrl" to safeFinalPhoto,
                            "inviteCode" to inviteCode,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                val existingUsername = com.example.core.ConnectQrHelper.normalizeUsername(existing?.username)
                if (existingUsername.isNotEmpty()) {
                    runCatching {
                        val uRef = db.collection("connect_usernames").document(existingUsername)
                        val uSnap = uRef.get().await()
                        if (!uSnap.exists()) {
                            uRef.set(
                                mapOf(
                                    "username" to existingUsername,
                                    "userId" to uid,
                                    "displayName" to safeName,
                                    "photoUrl" to safeFinalPhoto,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        } else if (uSnap.getString("userId") == uid) {
                            val uName = uSnap.getString("displayName").orEmpty()
                            val uPhoto = uSnap.getString("photoUrl").orEmpty()
                            if (uName != safeName || uPhoto != safeFinalPhoto) {
                                uRef.update(
                                    mapOf(
                                        "displayName" to safeName,
                                        "photoUrl" to safeFinalPhoto,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            }
                        }
                    }
                }
            }

            // Ensure personal invite lookup doc exists & stays synced
            val invitePhoto = (snap.toObject(ConnectProfile::class.java)?.photoUrl
                ?.takeIf {
                    it.startsWith("data:image/") ||
                        it.contains("res.cloudinary.com/", ignoreCase = true)
                } ?: safePhoto).take(45_000)
            val inviteRef = db.collection("connect_invites").document(inviteCode)
            val inviteSnap = inviteRef.get().await()
            if (!inviteSnap.exists()) {
                inviteRef.set(
                    mapOf(
                        "inviteCode" to inviteCode,
                        "targetType" to ConnectInviteType.USER.name,
                        "targetId" to uid,
                        "creatorId" to uid,
                        "displayTitle" to safeName.take(80),
                        "photoUrl" to invitePhoto,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                inviteRef.update(
                    mapOf(
                        "displayTitle" to safeName.take(80),
                        "photoUrl" to invitePhoto,
                        "active" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val finalSnap = runCatching { docRef.get().await() }.getOrNull()
            val finalProfile = finalSnap?.toObject(ConnectProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(
                finalProfile ?: ConnectProfile(
                    id = uid,
                    userId = uid,
                    displayName = safeName,
                    codename = safeCode,
                    photoUrl = safePhoto,
                    inviteCode = inviteCode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Rooms & Real-Time Messages ---
    fun observeRooms(userId: String): Flow<List<ConnectRoom>> = flow {
        val uid = requireUserId(userId)
        val path = "connect_rooms"
        emitAll(
            db.collection("connect_rooms")
                .whereArrayContains("memberUids", uid)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(ConnectRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull()
                    }.sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(OperationType.LIST, path, uid)
        )
    }

    fun observeMessages(userId: String, roomId: String): Flow<List<ConnectMessage>> = flow {
        val uid = requireUserId(userId)
        val path = "connect_rooms/$roomId/messages"
        emitAll(
            db.collection("connect_rooms").document(roomId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .limit(500)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(ConnectMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull()
                    }.sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(OperationType.LIST, path, uid)
        )
    }

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/blocked_users"
        emitAll(
            db.collection("users").document(uid).collection("blocked_users")
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(OperationType.LIST, path, uid)
        )
    }

    fun observeReports(userId: String): Flow<List<ConnectReport>> = flow {
        val uid = requireUserId(userId)
        val path = "connect_reports"
        emitAll(
            db.collection("connect_reports")
                .whereEqualTo("reporterId", uid)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ConnectReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .guardStream(OperationType.LIST, path, uid)
        )
    }

    // --- Join by Invite Code / Link (Direct Friend OR Private Group) ---
    suspend fun redeemInviteCode(
        userId: String,
        rawCodeOrLink: String,
        myProfile: ConnectProfile
    ): Result<Pair<String, String>> {
        val cleanCode = ConnectNotificationHelper.extractInviteCode(rawCodeOrLink)
        val path = "connect_invites/$cleanCode"
        return try {
            val uid = requireUserId(userId)
            require(cleanCode.length in 6..24) { "رمز الدعوة غير صالح. مثال: ADI-9K4M2P" }
            val inviteSnap = db.collection("connect_invites").document(cleanCode).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("لم يُعثر على رمز الدعوة هذا. تحقق من الرمز وحاول مجدداً."))
            }
            val invite = inviteSnap.toObject(ConnectInvite::class.java)
                ?: return Result.failure(IllegalStateException("تعذر قراءة بيانات الدعوة."))
            if (!invite.active) {
                return Result.failure(IllegalStateException("انتهت صلاحية رمز الدعوة هذا."))
            }

            when (ConnectInviteType.fromRaw(invite.targetType)) {
                ConnectInviteType.USER -> {
                    val peerUid = invite.targetId
                    if (peerUid == uid) {
                        return Result.failure(IllegalArgumentException("هذا رمز الدعوة الخاص بك! شاركه مع صديقك ليضيفك."))
                    }
                    // Check blocks in both directions
                    val peerSnap = db.collection("connect_profiles").document(peerUid).get().await()
                    val peerProfile = peerSnap.toObject(ConnectProfile::class.java)
                    val peerName = peerProfile?.displayName?.ifBlank { invite.displayTitle } ?: invite.displayTitle
                    val peerPhoto = peerProfile?.photoUrl ?: invite.photoUrl
                    val peerCode = peerProfile?.codename.orEmpty()

                    val sorted = listOf(uid, peerUid).sorted()
                    val roomId = "${sorted[0]}__${sorted[1]}"
                    val roomRef = db.collection("connect_rooms").document(roomId)

                    val existingRoom = try {
                        roomRef.get().await()
                    } catch (_: FirebaseFirestoreException) {
                        null
                    }
                    if (existingRoom == null || !existingRoom.exists()) {
                        val memberProfiles = mapOf(
                            uid to mapOf(
                                "displayName" to myProfile.displayName.take(60),
                                "photoUrl" to myProfile.photoUrl.take(1000),
                                "codename" to myProfile.codename.take(30)
                            ),
                            peerUid to mapOf(
                                "displayName" to peerName.take(60),
                                "photoUrl" to peerPhoto.take(1000),
                                "codename" to peerCode.take(30)
                            )
                        )
                        roomRef.set(
                            mapOf(
                                "roomType" to ConnectRoomType.DIRECT.name,
                                "title" to peerName.take(80).ifBlank { "محادثة خاصة" },
                                "photoUrl" to peerPhoto.take(1000),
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
                    Result.success(roomId to "تم فتح المحادثة الخاصة مع $peerName.")
                }

                ConnectInviteType.GROUP -> {
                    val groupId = invite.targetId
                    val roomRef = db.collection("connect_rooms").document(groupId)
                    val myInfo = mapOf(
                        "displayName" to myProfile.displayName.take(60),
                        "photoUrl" to myProfile.photoUrl.take(45_000),
                        "codename" to myProfile.handleDisplay.take(30)
                    )
                    // Check if user is already a member (if so, get succeeds and we can verify squad cap)
                    val existingCheck = runCatching { roomRef.get().await() }.getOrNull()
                    if (existingCheck != null && existingCheck.exists()) {
                        val existingMembers = (existingCheck.get("memberUids") as? List<*>)
                            ?.filterIsInstance<String>().orEmpty()
                        val isSquad = existingCheck.getBoolean("squad") == true
                        if (uid in existingMembers) {
                            return Result.success(groupId to "أنت عضو بالفعل في المجموعة «${invite.displayTitle}».")
                        }
                        if (isSquad && existingMembers.size >= SQUAD_GROUP_MAX_MEMBERS) {
                            return Result.failure(IllegalStateException("المجموعة ممتلئة (4/4)"))
                        }
                    }
                    try {
                        roomRef.update(
                            mapOf(
                                "memberUids" to FieldValue.arrayUnion(uid),
                                "memberProfiles.$uid" to myInfo,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } catch (e: FirebaseFirestoreException) {
                        val check = runCatching { roomRef.get().await() }.getOrNull()
                        if (check != null && check.exists()) {
                            val members = (check.get("memberUids") as? List<*>)
                                ?.filterIsInstance<String>().orEmpty()
                            if (uid in members) {
                                return Result.success(groupId to "انضممت إلى المجموعة «${invite.displayTitle}» بنجاح.")
                            }
                            if (check.getBoolean("squad") == true && members.size >= SQUAD_GROUP_MAX_MEMBERS) {
                                return Result.failure(IllegalStateException("المجموعة ممتلئة (4/4)"))
                            }
                        }
                        if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            return Result.failure(IllegalStateException("المجموعة ممتلئة (4/4) أو تعذر الانضمام برمز الدعوة."))
                        }
                        throw e
                    }
                    Result.success(groupId to "انضممت إلى المجموعة «${invite.displayTitle}» بنجاح.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Create Private Group ---
    suspend fun createGroup(
        userId: String,
        title: String,
        photoUrl: String,
        myProfile: ConnectProfile
    ): Result<String> {
        var path = "connect_rooms"
        return try {
            val uid = requireUserId(userId)
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty()) { "يرجى إدخال اسم المجموعة." }
            val safeTitle = cleanTitle.take(80)
            val safePhoto = photoUrl.trim().take(45_000)
            val inviteCode = ConnectNotificationHelper.generateInviteCode("GRP")

            val roomRef = db.collection("connect_rooms").document()
            path = roomRef.path
            val roomId = roomRef.id

            val memberProfiles = mapOf(
                uid to mapOf(
                    "displayName" to myProfile.displayName.take(60),
                    "photoUrl" to myProfile.photoUrl.take(45_000),
                    "codename" to myProfile.handleDisplay.take(30)
                )
            )

            roomRef.set(
                mapOf(
                    "roomType" to ConnectRoomType.GROUP.name,
                    "title" to safeTitle,
                    "photoUrl" to safePhoto,
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "adminUids" to listOf(uid),
                    "memberProfiles" to memberProfiles,
                    "inviteCode" to inviteCode,
                    "directKey" to "",
                    "lastMessageText" to "تم إنشاء المجموعة الخاصة",
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60),
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Create invite lookup doc after room exists (rules verify admin membership via get())
            db.collection("connect_invites").document(inviteCode).set(
                mapOf(
                    "inviteCode" to inviteCode,
                    "targetType" to ConnectInviteType.GROUP.name,
                    "targetId" to roomId,
                    "creatorId" to uid,
                    "displayTitle" to safeTitle,
                    "photoUrl" to safePhoto,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Record initial system message
            roomRef.collection("messages").document().set(
                mapOf(
                    "roomId" to roomId,
                    "senderId" to uid,
                    "senderName" to myProfile.displayName.take(60),
                    "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                    "text" to "تم إنشاء المجموعة الخاصة «$safeTitle». شارك رمز الدعوة لإضافة الأعضاء.",
                    "messageType" to ConnectMessageType.SYSTEM.name,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Create or Open Squad Group (max 4 members, marked squad=true) ---
    suspend fun createOrOpenSquadGroup(
        userId: String,
        myProfile: ConnectProfile,
        squadMembers: List<SquadMember>
    ): Result<ConnectRoom> {
        var path = "connect_rooms"
        return try {
            val uid = requireUserId(userId)
            val existingSnap = db.collection("connect_rooms")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val existingSquadRoom = existingSnap.documents
                .firstOrNull { it.getBoolean("squad") == true && it.getString("roomType") == ConnectRoomType.GROUP.name }
                ?.toObject(ConnectRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (existingSquadRoom != null) {
                return Result.success(existingSquadRoom)
            }

            val ownerDisplayName = myProfile.displayName.trim().ifBlank { "ADI" }
            val safeTitle = "سكواد $ownerDisplayName".take(80)
            val inviteCode = ConnectNotificationHelper.generateInviteCode("GRP")

            val memberProfiles = linkedMapOf<String, Map<String, String>>(
                uid to mapOf(
                    "displayName" to ownerDisplayName.take(60),
                    "photoUrl" to myProfile.photoUrl.take(45_000),
                    "codename" to myProfile.handleDisplay.take(30)
                )
            )
            val uniqueMemberUids = mutableListOf(uid)
            for (member in squadMembers) {
                val mUid = member.memberUid.trim()
                if (mUid.isNotBlank() && mUid !in uniqueMemberUids && uniqueMemberUids.size < SQUAD_GROUP_MAX_MEMBERS) {
                    uniqueMemberUids.add(mUid)
                    memberProfiles[mUid] = mapOf(
                        "displayName" to member.name.trim().ifBlank { "لاعب" }.take(60),
                        "photoUrl" to member.photoUrl.take(45_000),
                        "codename" to "SQUAD"
                    )
                }
            }

            val roomRef = db.collection("connect_rooms").document()
            path = roomRef.path
            val roomId = roomRef.id

            roomRef.set(
                mapOf(
                    "roomType" to ConnectRoomType.GROUP.name,
                    "title" to safeTitle,
                    "photoUrl" to myProfile.photoUrl.take(45_000),
                    "ownerId" to uid,
                    "memberUids" to uniqueMemberUids,
                    "adminUids" to listOf(uid),
                    "memberProfiles" to memberProfiles,
                    "inviteCode" to inviteCode,
                    "directKey" to "",
                    "squad" to true,
                    "lastMessageText" to "تم إنشاء مجموعة السكواد (${uniqueMemberUids.size}/$SQUAD_GROUP_MAX_MEMBERS)",
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to ownerDisplayName.take(60),
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            runCatching {
                db.collection("connect_invites").document(inviteCode).set(
                    mapOf(
                        "inviteCode" to inviteCode,
                        "targetType" to ConnectInviteType.GROUP.name,
                        "targetId" to roomId,
                        "creatorId" to uid,
                        "displayTitle" to safeTitle,
                        "photoUrl" to myProfile.photoUrl.take(45_000),
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            runCatching {
                roomRef.collection("messages").document().set(
                    mapOf(
                        "roomId" to roomId,
                        "senderId" to uid,
                        "senderName" to ownerDisplayName.take(60),
                        "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                        "text" to "تم إنشاء مجموعة السكواد «$safeTitle» (الحد الأقصى 4 أعضاء).",
                        "messageType" to ConnectMessageType.SYSTEM.name,
                        "memberUids" to uniqueMemberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val created = ConnectRoom(
                id = roomId,
                roomType = ConnectRoomType.GROUP.name,
                title = safeTitle,
                photoUrl = myProfile.photoUrl.take(45_000),
                ownerId = uid,
                memberUids = uniqueMemberUids,
                adminUids = listOf(uid),
                memberProfiles = memberProfiles,
                inviteCode = inviteCode,
                directKey = "",
                squad = true,
                lastMessageText = "تم إنشاء مجموعة السكواد (${uniqueMemberUids.size}/$SQUAD_GROUP_MAX_MEMBERS)",
                lastMessageSenderId = uid,
                lastMessageSenderName = ownerDisplayName.take(60)
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Send Message (TEXT / STICKER / with Reply) ---
    suspend fun sendMessage(
        userId: String,
        room: ConnectRoom,
        myProfile: ConnectProfile,
        text: String,
        messageType: ConnectMessageType = ConnectMessageType.TEXT,
        stickerId: String = "",
        replyTo: ConnectMessage? = null
    ): Result<Unit> {
        val path = "connect_rooms/${room.id}/messages"
        return try {
            val uid = requireUserId(userId)
            val cleanText = text.trim()
            require(cleanText.isNotEmpty()) { "الرسالة فارغة." }
            require(room.id.isNotBlank() && uid in room.memberUids) { "ليست لديك صلاحية الإرسال في هذه المحادثة." }

            val safeText = cleanText.take(2000)
            val roomRef = db.collection("connect_rooms").document(room.id)
            val msgRef = roomRef.collection("messages").document()
            val payload = mutableMapOf<String, Any>(
                "roomId" to room.id,
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                "text" to safeText,
                "messageType" to messageType.name,
                "memberUids" to room.memberUids,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (stickerId.isNotBlank()) payload["stickerId"] = stickerId.take(64)
            if (replyTo != null && replyTo.id.isNotBlank()) {
                payload["replyToId"] = replyTo.id.take(128)
                payload["replyToText"] = replyTo.text.take(200)
                payload["replyToSenderName"] = replyTo.senderName.take(60)
            }

            val summary = if (messageType == ConnectMessageType.STICKER) "ملصق: $safeText" else safeText
            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(
                roomRef,
                mapOf(
                    "lastMessageText" to summary.take(200),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Send Real Voice Message (atomic message + protected voice_notes payload) ---
    suspend fun sendVoiceMessage(
        userId: String,
        room: ConnectRoom,
        myProfile: ConnectProfile,
        audioBase64: String,
        durationSec: Int,
        replyTo: ConnectMessage? = null
    ): Result<Unit> {
        val path = "connect_rooms/${room.id}/voice_notes"
        return try {
            val uid = requireUserId(userId)
            require(room.id.isNotBlank() && uid in room.memberUids) { "ليست لديك صلاحية الإرسال." }
            val safeDur = durationSec.coerceIn(1, 600)
            val roomRef = db.collection("connect_rooms").document(room.id)
            val msgRef = roomRef.collection("messages").document()
            val voiceRef = roomRef.collection("voice_notes").document(msgRef.id)

            val msgPayload = mutableMapOf<String, Any>(
                "roomId" to room.id,
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                "text" to "رسالة صوتية (${com.example.core.ConnectVoiceRecorder.formatDuration(safeDur)})",
                "messageType" to ConnectMessageType.VOICE.name,
                "memberUids" to room.memberUids,
                "audioDurationSec" to safeDur,
                "hasVoiceData" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (replyTo != null && replyTo.id.isNotBlank()) {
                msgPayload["replyToId"] = replyTo.id.take(128)
                msgPayload["replyToText"] = replyTo.text.take(200)
                msgPayload["replyToSenderName"] = replyTo.senderName.take(60)
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.set(
                voiceRef,
                mapOf(
                    "roomId" to room.id,
                    "messageId" to msgRef.id,
                    "senderId" to uid,
                    "mimeType" to "audio/mp4",
                    "audioBase64" to audioBase64,
                    "durationSec" to safeDur,
                    "memberUids" to room.memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                roomRef,
                mapOf(
                    "lastMessageText" to "رسالة صوتية (${com.example.core.ConnectVoiceRecorder.formatDuration(safeDur)})",
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchVoiceNoteBase64(roomId: String, messageId: String): Result<String> = try {
        requireUserId()
        val snap = db.collection("connect_rooms").document(roomId)
            .collection("voice_notes").document(messageId).get().await()
        val b64 = snap.getString("audioBase64").orEmpty()
        require(b64.isNotBlank()) { "المقطع الصوتي غير متاح." }
        Result.success(b64)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, "connect_rooms/$roomId/voice_notes/$messageId")
        Result.failure(e)
    }

    // --- Send Long Voice Message backed by Firebase Storage URL ---
    suspend fun sendStorageVoiceMessage(
        userId: String,
        room: ConnectRoom,
        myProfile: ConnectProfile,
        messageId: String,
        downloadUrl: String,
        storagePath: String,
        mimeType: String,
        sizeBytes: Long,
        durationSec: Int,
        replyTo: ConnectMessage? = null
    ): Result<Unit> {
        val path = "connect_rooms/${room.id}/messages/$messageId"
        return try {
            val uid = requireUserId(userId)
            require(room.id.isNotBlank() && uid in room.memberUids) { "ليست لديك صلاحية الإرسال." }
            require(downloadUrl.startsWith("https://", ignoreCase = true) && storagePath.isNotBlank()) {
                "فشل رفع الرسالة الصوتية — أعد المحاولة"
            }
            val safeDur = durationSec.coerceIn(1, 600)
            val label = "رسالة صوتية (${com.example.core.ConnectVoiceRecorder.formatDuration(safeDur)})"
            val roomRef = db.collection("connect_rooms").document(room.id)
            val msgRef = roomRef.collection("messages").document(messageId)

            val msgPayload = mutableMapOf<String, Any>(
                "roomId" to room.id,
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                "text" to label,
                "messageType" to ConnectMessageType.VOICE.name,
                "memberUids" to room.memberUids,
                "audioDurationSec" to safeDur,
                "hasVoiceData" to true,
                "mediaUrl" to downloadUrl.take(2048),
                "storagePath" to storagePath.take(512),
                "mediaMimeType" to mimeType.take(64),
                "mediaSizeBytes" to sizeBytes.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (replyTo != null && replyTo.id.isNotBlank()) {
                msgPayload["replyToId"] = replyTo.id.take(128)
                msgPayload["replyToText"] = replyTo.text.take(200)
                msgPayload["replyToSenderName"] = replyTo.senderName.take(60)
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(
                roomRef,
                mapOf(
                    "lastMessageText" to label,
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Send Image / Video / Small File Message (atomic message + protected media_notes payload) ---
    suspend fun sendMediaMessage(
        userId: String,
        room: ConnectRoom,
        myProfile: ConnectProfile,
        messageType: ConnectMessageType,
        mimeType: String,
        mediaBase64: String,
        thumbDataUri: String,
        durationSec: Int = 0,
        fileName: String = "",
        sizeBytes: Long = 0L,
        replyTo: ConnectMessage? = null
    ): Result<Unit> {
        val path = "connect_rooms/${room.id}/media_notes"
        return try {
            val uid = requireUserId(userId)
            require(room.id.isNotBlank() && uid in room.memberUids) { "ليست لديك صلاحية الإرسال." }
            require(
                messageType == ConnectMessageType.IMAGE ||
                    messageType == ConnectMessageType.VIDEO ||
                    messageType == ConnectMessageType.FILE
            )
            val safeDur = durationSec.coerceIn(0, 600)
            val label = when (messageType) {
                ConnectMessageType.IMAGE -> "صورة"
                ConnectMessageType.VIDEO -> if (safeDur > 0) "فيديو (${com.example.core.ConnectVoiceRecorder.formatDuration(safeDur)})" else "فيديو"
                ConnectMessageType.FILE -> fileName.trim().take(180).ifBlank { "ملف مرفق" }
                else -> "مرفق"
            }
            val safeLastText = if (messageType == ConnectMessageType.FILE) "ملف: $label".take(200) else label
            val roomRef = db.collection("connect_rooms").document(room.id)
            val msgRef = roomRef.collection("messages").document()
            val mediaRef = roomRef.collection("media_notes").document(msgRef.id)

            val msgPayload = mutableMapOf<String, Any>(
                "roomId" to room.id,
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                "text" to label,
                "messageType" to messageType.name,
                "memberUids" to room.memberUids,
                "mediaThumbUrl" to thumbDataUri.take(35_000),
                "mediaMimeType" to mimeType.take(128),
                "mediaSizeBytes" to sizeBytes.coerceAtLeast(0L),
                "mediaDurationSec" to safeDur,
                "hasMediaData" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (replyTo != null && replyTo.id.isNotBlank()) {
                msgPayload["replyToId"] = replyTo.id.take(128)
                msgPayload["replyToText"] = replyTo.text.take(200)
                msgPayload["replyToSenderName"] = replyTo.senderName.take(60)
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.set(
                mediaRef,
                mapOf(
                    "roomId" to room.id,
                    "messageId" to msgRef.id,
                    "senderId" to uid,
                    "mimeType" to mimeType.take(128),
                    "mediaBase64" to mediaBase64,
                    "durationSec" to safeDur,
                    "memberUids" to room.memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                roomRef,
                mapOf(
                    "lastMessageText" to safeLastText,
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Send Direct Download Link Card (for large videos & files without Firebase Storage) ---
    suspend fun sendDirectLinkCardMessage(
        userId: String,
        room: ConnectRoom,
        myProfile: ConnectProfile,
        messageType: ConnectMessageType,
        fileName: String,
        downloadUrl: String,
        mimeType: String,
        sizeBytes: Long,
        thumbDataUri: String = "",
        durationSec: Int = 0,
        replyTo: ConnectMessage? = null
    ): Result<Unit> {
        val path = "connect_rooms/${room.id}/messages"
        return try {
            val uid = requireUserId(userId)
            require(room.id.isNotBlank() && uid in room.memberUids) { "ليست لديك صلاحية الإرسال." }
            require(messageType == ConnectMessageType.VIDEO || messageType == ConnectMessageType.FILE)
            val safeUrl = downloadUrl.trim()
            require(safeUrl.startsWith("https://", ignoreCase = true) && safeUrl.length <= 2048) {
                "أدخل رابط تحميل يبدأ بـ https://"
            }
            val safeName = fileName.trim().take(180).ifBlank {
                if (messageType == ConnectMessageType.VIDEO) "فيديو" else "ملف للتحميل"
            }
            val safeLastText = if (messageType == ConnectMessageType.VIDEO) "فيديو: $safeName".take(200) else "ملف: $safeName".take(200)
            val roomRef = db.collection("connect_rooms").document(room.id)
            val msgRef = roomRef.collection("messages").document()

            val msgPayload = mutableMapOf<String, Any>(
                "roomId" to room.id,
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                "text" to safeName,
                "messageType" to messageType.name,
                "memberUids" to room.memberUids,
                "mediaUrl" to safeUrl,
                "mediaMimeType" to mimeType.take(128),
                "mediaSizeBytes" to sizeBytes.coerceIn(0L, 2_000_000_000L),
                "mediaThumbUrl" to thumbDataUri.take(35_000),
                "mediaDurationSec" to durationSec.coerceIn(0, 600),
                "hasMediaData" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (replyTo != null && replyTo.id.isNotBlank()) {
                msgPayload["replyToId"] = replyTo.id.take(128)
                msgPayload["replyToText"] = replyTo.text.take(200)
                msgPayload["replyToSenderName"] = replyTo.senderName.take(60)
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(
                roomRef,
                mapOf(
                    "lastMessageText" to safeLastText,
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Send Image / Video / File / Voice Message backed by Cloudinary HTTPS URL (zero media bytes in Firestore) ---
    suspend fun sendCloudMediaMessage(
        userId: String,
        room: ConnectRoom,
        myProfile: ConnectProfile,
        messageType: ConnectMessageType,
        secureUrl: String,
        publicId: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        thumbDataUri: String = "",
        durationSec: Int = 0,
        replyTo: ConnectMessage? = null,
        mediaUrls: List<String> = emptyList()
    ): Result<Unit> {
        val path = "connect_rooms/${room.id}/messages"
        return try {
            val uid = requireUserId(userId)
            require(room.id.isNotBlank() && uid in room.memberUids) { "ليست لديك صلاحية الإرسال." }
            val cleanAlbumUrls = mediaUrls
                .map { it.trim().take(2048) }
                .filter { it.startsWith("https://", ignoreCase = true) }
                .take(10)
            val primaryUrl = cleanAlbumUrls.firstOrNull() ?: secureUrl
            require(primaryUrl.startsWith("https://", ignoreCase = true) && primaryUrl.length <= 2048) {
                "تعذر حفظ رابط الوسائط."
            }
            val safeDur = durationSec.coerceIn(0, 600)
            val albumCount = if (messageType == ConnectMessageType.IMAGE) cleanAlbumUrls.size else 0
            val label = when (messageType) {
                ConnectMessageType.IMAGE -> when {
                    albumCount == 2 -> "صورتان"
                    albumCount in 3..10 -> "$albumCount صور"
                    albumCount > 10 -> "$albumCount صورة"
                    else -> "صورة"
                }
                ConnectMessageType.VIDEO -> if (safeDur > 0) "فيديو (${com.example.core.ConnectVoiceRecorder.formatDuration(safeDur)})" else "فيديو"
                ConnectMessageType.VOICE -> "رسالة صوتية (${com.example.core.ConnectVoiceRecorder.formatDuration(safeDur.coerceAtLeast(1))})"
                ConnectMessageType.FILE -> fileName.trim().take(180).ifBlank { "ملف مرفق" }
                else -> fileName.trim().take(180).ifBlank { "مرفق" }
            }
            val safeLastText = when (messageType) {
                ConnectMessageType.FILE -> "ملف: $label".take(200)
                ConnectMessageType.IMAGE -> if (albumCount > 1) "📷 $label".take(200) else label.take(200)
                else -> label.take(200)
            }
            val roomRef = db.collection("connect_rooms").document(room.id)
            val msgRef = roomRef.collection("messages").document()

            val msgPayload = mutableMapOf<String, Any>(
                "roomId" to room.id,
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                "text" to label,
                "messageType" to messageType.name,
                "memberUids" to room.memberUids,
                "mediaUrl" to primaryUrl.take(2048),
                "storagePath" to if (publicId.isNotBlank()) "cloudinary:${publicId.take(490)}" else "",
                "mediaMimeType" to mimeType.take(128),
                "mediaSizeBytes" to sizeBytes.coerceIn(0L, 2_000_000_000L),
                "mediaThumbUrl" to thumbDataUri.take(35_000),
                "mediaDurationSec" to safeDur,
                "hasMediaData" to false,
                "hasVoiceData" to (messageType == ConnectMessageType.VOICE),
                "audioDurationSec" to if (messageType == ConnectMessageType.VOICE) safeDur else 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanAlbumUrls.isNotEmpty()) {
                msgPayload["mediaUrls"] = cleanAlbumUrls
            }
            if (replyTo != null && replyTo.id.isNotBlank()) {
                msgPayload["replyToId"] = replyTo.id.take(128)
                msgPayload["replyToText"] = replyTo.text.take(200)
                msgPayload["replyToSenderName"] = replyTo.senderName.take(60)
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(
                roomRef,
                mapOf(
                    "lastMessageText" to safeLastText,
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchMediaNote(roomId: String, messageId: String): Result<Pair<String, String>> = try {
        requireUserId()
        val snap = db.collection("connect_rooms").document(roomId)
            .collection("media_notes").document(messageId).get().await()
        val b64 = snap.getString("mediaBase64").orEmpty()
        val mime = snap.getString("mimeType").orEmpty().ifBlank { "image/jpeg" }
        require(b64.isNotBlank()) { "الوسائط غير متاحة." }
        Result.success(mime to b64)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, "connect_rooms/$roomId/media_notes/$messageId")
        Result.failure(e)
    }

    fun newMessageId(roomId: String): String =
        db.collection("connect_rooms").document(roomId).collection("messages").document().id

    // --- Send Image / Video Message backed by Firebase Storage URL (no Base64 payload) ---
    suspend fun sendStorageMediaMessage(
        userId: String,
        room: ConnectRoom,
        myProfile: ConnectProfile,
        messageId: String,
        messageType: ConnectMessageType,
        downloadUrl: String,
        storagePath: String,
        mimeType: String,
        sizeBytes: Long,
        thumbDataUri: String,
        durationSec: Int = 0,
        replyTo: ConnectMessage? = null
    ): Result<Unit> {
        val path = "connect_rooms/${room.id}/messages/$messageId"
        return try {
            val uid = requireUserId(userId)
            require(room.id.isNotBlank() && uid in room.memberUids) { "ليست لديك صلاحية الإرسال." }
            require(messageType == ConnectMessageType.IMAGE || messageType == ConnectMessageType.VIDEO)
            require(downloadUrl.startsWith("https://", ignoreCase = true) && storagePath.isNotBlank()) {
                "فشل رفع الوسائط — أعد المحاولة"
            }
            val safeDur = durationSec.coerceIn(0, 600)
            val label = if (messageType == ConnectMessageType.IMAGE) "صورة" else {
                if (safeDur > 0) "فيديو (${com.example.core.ConnectVoiceRecorder.formatDuration(safeDur)})" else "فيديو"
            }
            val roomRef = db.collection("connect_rooms").document(room.id)
            val msgRef = roomRef.collection("messages").document(messageId)

            val msgPayload = mutableMapOf<String, Any>(
                "roomId" to room.id,
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                "text" to label,
                "messageType" to messageType.name,
                "memberUids" to room.memberUids,
                "mediaUrl" to downloadUrl.take(2048),
                "storagePath" to storagePath.take(512),
                "mediaMimeType" to mimeType.take(64),
                "mediaSizeBytes" to sizeBytes.coerceAtLeast(0L),
                "mediaThumbUrl" to thumbDataUri.take(35_000),
                "mediaDurationSec" to safeDur,
                "hasMediaData" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (replyTo != null && replyTo.id.isNotBlank()) {
                msgPayload["replyToId"] = replyTo.id.take(128)
                msgPayload["replyToText"] = replyTo.text.take(200)
                msgPayload["replyToSenderName"] = replyTo.senderName.take(60)
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(
                roomRef,
                mapOf(
                    "lastMessageText" to label,
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun editMessage(userId: String, roomId: String, messageId: String, newText: String): Result<Unit> =
        try {
            requireUserId(userId)
            val safeText = newText.trim().take(2000)
            require(safeText.isNotEmpty()) { "النص فارغ." }
            db.collection("connect_rooms").document(roomId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to safeText,
                        "edited" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "connect_rooms/$roomId/messages/$messageId")
            Result.failure(e)
        }

    suspend fun pinMessage(
        userId: String,
        room: ConnectRoom,
        messageId: String,
        messageText: String,
        senderName: String,
        pinnedByName: String
    ): Result<Unit> = try {
        requireUserId(userId)
        val safeId = messageId.take(128)
        val safeText = messageText.trim().take(200)
        val safeSender = senderName.trim().take(60)
        val safePinner = pinnedByName.trim().take(60)
        val existing = room.pinnedItems().filter { it.id != safeId }.toMutableList()
        existing.add(0, PinnedMessageItem(safeId, safeText, safeSender, safePinner))
        val trimmed = existing.take(20).map {
            mapOf(
                "id" to it.id,
                "text" to it.text,
                "senderName" to it.senderName,
                "pinnedByName" to it.pinnedByName
            )
        }
        db.collection("connect_rooms").document(room.id).update(
            mapOf(
                "pinnedMessageId" to safeId,
                "pinnedMessageText" to safeText,
                "pinnedByName" to safePinner,
                "pinnedMessages" to trimmed,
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

    suspend fun unpinMessage(userId: String, room: ConnectRoom, messageId: String? = null): Result<Unit> = try {
        requireUserId(userId)
        val remaining = if (messageId.isNullOrBlank()) {
            emptyList()
        } else {
            room.pinnedItems().filter { it.id != messageId }
        }
        val latest = remaining.firstOrNull()
        val mapped = remaining.map {
            mapOf(
                "id" to it.id,
                "text" to it.text,
                "senderName" to it.senderName,
                "pinnedByName" to it.pinnedByName
            )
        }
        db.collection("connect_rooms").document(room.id).update(
            mapOf(
                "pinnedMessageId" to (latest?.id.orEmpty()),
                "pinnedMessageText" to (latest?.text.orEmpty()),
                "pinnedByName" to (latest?.pinnedByName.orEmpty()),
                "pinnedMessages" to mapped,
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

    suspend fun toggleReaction(
        userId: String,
        roomId: String,
        message: ConnectMessage,
        emoji: String
    ): Result<Unit> = try {
        val uid = requireUserId(userId)
        val msgRef = db.collection("connect_rooms").document(roomId)
            .collection("messages").document(message.id)
        db.runTransaction { tx ->
            val snap = tx.get(msgRef)
            @Suppress("UNCHECKED_CAST")
            val rawMap = (snap.get("reactions") as? Map<String, List<String>>)?.toMutableMap() ?: mutableMapOf()
            val list = rawMap[emoji]?.toMutableList() ?: mutableListOf()
            if (uid in list) list.remove(uid) else list.add(uid)
            if (list.isEmpty()) rawMap.remove(emoji) else rawMap[emoji] = list.distinct()
            tx.update(
                msgRef,
                mapOf(
                    "reactions" to rawMap,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "connect_rooms/$roomId/messages/${message.id}")
        Result.failure(e)
    }

    suspend fun deleteMessageForMe(userId: String, roomId: String, messageId: String): Result<Unit> = try {
        val uid = requireUserId(userId)
        db.collection("connect_rooms").document(roomId)
            .collection("messages").document(messageId)
            .update(
                mapOf(
                    "deletedForUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "connect_rooms/$roomId/messages/$messageId")
        Result.failure(e)
    }

    suspend fun deleteMessageForEveryone(userId: String, roomId: String, messageId: String): Result<Unit> = try {
        requireUserId(userId)
        db.collection("connect_rooms").document(roomId)
            .collection("messages").document(messageId)
            .update(
                mapOf(
                    "deletedForEveryone" to true,
                    "text" to "تم حذف هذه الرسالة",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        runCatching {
            db.collection("connect_rooms").document(roomId)
                .collection("voice_notes").document(messageId)
                .delete()
                .await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "connect_rooms/$roomId/messages/$messageId")
        Result.failure(e)
    }

    // --- Remote Per-Room Wallpaper Backup Sync ---
    suspend fun saveRoomThemeRemote(userId: String, roomId: String, wallpaperDataUri: String, dimAlpha: Float) {
        runCatching {
            val uid = requireUserId(userId)
            val safeUri = wallpaperDataUri.take(180_000)
            val ref = db.collection("users").document(uid).collection("room_themes").document(roomId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "roomId" to roomId,
                        "wallpaperDataUri" to safeUri,
                        "dimAlpha" to dimAlpha.toDouble().coerceIn(0.1, 0.9),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "wallpaperDataUri" to safeUri,
                        "dimAlpha" to dimAlpha.toDouble().coerceIn(0.1, 0.9),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun fetchRoomThemeRemote(userId: String, roomId: String): RoomThemeBackup? = runCatching {
        val uid = requireUserId(userId)
        val snap = db.collection("users").document(uid).collection("room_themes").document(roomId).get().await()
        if (snap.exists()) snap.toObject(RoomThemeBackup::class.java) else null
    }.getOrNull()

    suspend fun clearRoomThemeRemote(userId: String, roomId: String) {
        runCatching {
            val uid = requireUserId(userId)
            db.collection("users").document(uid).collection("room_themes").document(roomId).delete().await()
        }
    }

    suspend fun markRoomRead(userId: String, roomId: String) {
        runCatching {
            val uid = requireUserId(userId)
            db.collection("connect_rooms").document(roomId).update(
                mapOf(
                    "lastReadAt.$uid" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observeTyping(userId: String, roomId: String): Flow<List<TypingStatus>> = flow {
        val uid = requireUserId(userId)
        emitAll(
            db.collection("connect_rooms").document(roomId).collection("typing")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    val nowMs = System.currentTimeMillis()
                    snap.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(TypingStatus::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull()
                    }.filter { status ->
                        status.userId != uid &&
                            status.typing &&
                            (nowMs - (status.updatedAt?.toDate()?.time ?: 0L)) < 8_000L
                    }
                }
                .guardStream(OperationType.LIST, "connect_rooms/$roomId/typing", uid)
        )
    }

    suspend fun setTyping(userId: String, room: ConnectRoom, displayName: String, typing: Boolean) {
        runCatching {
            val uid = requireUserId(userId)
            if (uid !in room.memberUids) return@runCatching
            db.collection("connect_rooms").document(room.id)
                .collection("typing").document(uid)
                .set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName.take(60).ifBlank { "مستخدم ADI" },
                        "typing" to typing,
                        "memberUids" to room.memberUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    suspend fun deleteMessage(userId: String, roomId: String, messageId: String): Result<Unit> {
        val path = "connect_rooms/$roomId/messages/$messageId"
        return try {
            requireUserId(userId)
            db.collection("connect_rooms").document(roomId).collection("messages").document(messageId)
                .delete()
                .await()
            runCatching {
                db.collection("connect_rooms").document(roomId).collection("voice_notes").document(messageId)
                    .delete()
                    .await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Group Management (Admins & Owner) ---
    suspend fun updateGroupTitle(userId: String, room: ConnectRoom, newTitle: String): Result<Unit> {
        val path = "connect_rooms/${room.id}"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = newTitle.trim().take(80)
            require(safeTitle.isNotEmpty() && room.isAdmin(uid)) { "يتطلب صلاحية مشرف لتعديل اسم المجموعة." }
            db.collection("connect_rooms").document(room.id)
                .update(mapOf("title" to safeTitle, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            if (room.inviteCode.length >= 6) {
                runCatching {
                    db.collection("connect_invites").document(room.inviteCode)
                        .update(mapOf("displayTitle" to safeTitle, "updatedAt" to FieldValue.serverTimestamp()))
                        .await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun regenerateGroupInvite(userId: String, room: ConnectRoom): Result<String> {
        val path = "connect_rooms/${room.id}"
        return try {
            val uid = requireUserId(userId)
            require(room.isAdmin(uid)) { "يتطلب صلاحية مشرف لتجديد رمز الدعوة." }
            val newCode = ConnectNotificationHelper.generateInviteCode("GRP")
            // Deactivate old code if owned by current admin
            if (room.inviteCode.length >= 6) {
                runCatching {
                    db.collection("connect_invites").document(room.inviteCode)
                        .update(mapOf("active" to false, "updatedAt" to FieldValue.serverTimestamp()))
                        .await()
                }
            }
            db.collection("connect_invites").document(newCode).set(
                mapOf(
                    "inviteCode" to newCode,
                    "targetType" to ConnectInviteType.GROUP.name,
                    "targetId" to room.id,
                    "creatorId" to uid,
                    "displayTitle" to room.title.take(80).ifBlank { "مجموعة خاصة" },
                    "photoUrl" to room.photoUrl.take(45_000),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("connect_rooms").document(room.id)
                .update(mapOf("inviteCode" to newCode, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(newCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMemberAdmin(
        userId: String,
        room: ConnectRoom,
        targetUid: String,
        makeAdmin: Boolean
    ): Result<Unit> {
        val path = "connect_rooms/${room.id}"
        return try {
            val uid = requireUserId(userId)
            require(room.isAdmin(uid)) { "يتطلب صلاحية مشرف لإدارة الصلاحيات." }
            require(targetUid != room.ownerId) { "لا يمكن تغيير صلاحيات مؤسس المجموعة." }
            val updatedAdmins = if (makeAdmin) {
                (room.adminUids + targetUid).distinct()
            } else {
                room.adminUids.filter { it != targetUid || it == room.ownerId }
            }
            db.collection("connect_rooms").document(room.id)
                .update(mapOf("adminUids" to updatedAdmins, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeMember(userId: String, room: ConnectRoom, targetUid: String): Result<Unit> {
        val path = "connect_rooms/${room.id}"
        return try {
            val uid = requireUserId(userId)
            require(room.isAdmin(uid)) { "يتطلب صلاحية مشرف لإزالة عضو." }
            require(targetUid != room.ownerId) { "لا يمكن إزالة مؤسس المجموعة." }
            val updatedMembers = room.memberUids.filter { it != targetUid }
            val updatedAdmins = room.adminUids.filter { it != targetUid || it == room.ownerId }
            val updatedProfiles = room.memberProfiles.filterKeys { it != targetUid }
            db.collection("connect_rooms").document(room.id)
                .update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "adminUids" to updatedAdmins,
                        "memberProfiles" to updatedProfiles,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(userId: String, room: ConnectRoom): Result<Unit> {
        val path = "connect_rooms/${room.id}"
        return try {
            val uid = requireUserId(userId)
            require(!room.isOwner(uid)) { "بصفتك مؤسس المجموعة، يمكنك حذف المجموعة بدلاً من المغادرة." }
            val updatedMembers = room.memberUids.filter { it != uid }
            val updatedAdmins = room.adminUids.filter { it != uid }
            val updatedProfiles = room.memberProfiles.filterKeys { it != uid }
            db.collection("connect_rooms").document(room.id)
                .update(
                    mapOf(
                        "memberUids" to updatedMembers,
                        "adminUids" to updatedAdmins,
                        "memberProfiles" to updatedProfiles,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun openOrCreateSavedMessagesRoom(
        userId: String,
        myProfile: ConnectProfile
    ): Result<ConnectRoom> {
        val roomId = "saved__$userId"
        return try {
            val uid = requireUserId(userId)
            val safeRoomId = "saved__$uid"
            val roomRef = db.collection("connect_rooms").document(safeRoomId)
            val existing = runCatching { roomRef.get().await() }.getOrNull()
            if (existing != null && existing.exists()) {
                val room = existing.toObject(ConnectRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (room != null) return Result.success(room)
            }
            val memberProfiles = mapOf(
                uid to mapOf(
                    "displayName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "photoUrl" to myProfile.photoUrl.take(45_000),
                    "codename" to myProfile.handleDisplay.take(30)
                )
            )
            roomRef.set(
                mapOf(
                    "roomType" to ConnectRoomType.DIRECT.name,
                    "title" to "ملاحظاتي",
                    "photoUrl" to "",
                    "ownerId" to uid,
                    "memberUids" to listOf(uid),
                    "adminUids" to listOf(uid),
                    "memberProfiles" to memberProfiles,
                    "inviteCode" to "",
                    "directKey" to safeRoomId,
                    "lastMessageText" to "مساحتك الشخصية لحفظ الرسائل والوسائط",
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val created = ConnectRoom(
                id = safeRoomId,
                roomType = ConnectRoomType.DIRECT.name,
                title = "ملاحظاتي",
                ownerId = uid,
                memberUids = listOf(uid),
                adminUids = listOf(uid),
                memberProfiles = memberProfiles,
                directKey = safeRoomId,
                lastMessageText = "مساحتك الشخصية لحفظ الرسائل والوسائط",
                lastMessageSenderId = uid,
                lastMessageSenderName = myProfile.displayName.take(60)
            )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "connect_rooms/$roomId")
            Result.failure(e)
        }
    }

    suspend fun forwardMessage(
        userId: String,
        myProfile: ConnectProfile,
        sourceMsg: ConnectMessage,
        targetRoom: ConnectRoom
    ): Result<Unit> {
        val path = "connect_rooms/${targetRoom.id}/messages"
        return try {
            val uid = requireUserId(userId)
            require(targetRoom.id.isNotBlank() && uid in targetRoom.memberUids) {
                "ليست لديك صلاحية الإرسال في هذه المحادثة."
            }
            val msgType = ConnectMessageType.fromRaw(sourceMsg.messageType)
            val safeText = sourceMsg.text.trim().ifBlank { "رسالة معاد توجيهها" }.take(2000)
            val roomRef = db.collection("connect_rooms").document(targetRoom.id)
            val msgRef = roomRef.collection("messages").document()

            val payload = mutableMapOf<String, Any>(
                "roomId" to targetRoom.id,
                "senderId" to uid,
                "senderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                "senderPhotoUrl" to myProfile.photoUrl.take(45_000),
                "text" to safeText,
                "messageType" to msgType.name,
                "memberUids" to targetRoom.memberUids,
                "forwarded" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sourceMsg.stickerId.isNotBlank()) payload["stickerId"] = sourceMsg.stickerId.take(64)
            if (sourceMsg.audioDurationSec > 0) payload["audioDurationSec"] = sourceMsg.audioDurationSec.coerceIn(0, 600)
            if (sourceMsg.hasVoiceData && sourceMsg.mediaUrl.isNotBlank()) payload["hasVoiceData"] = true
            if (sourceMsg.mediaThumbUrl.isNotBlank()) payload["mediaThumbUrl"] = sourceMsg.mediaThumbUrl.take(35_000)
            if (sourceMsg.mediaUrl.isNotBlank()) payload["mediaUrl"] = sourceMsg.mediaUrl.take(2048)
            val forwardAlbumUrls = sourceMsg.mediaUrls
                .map { it.trim().take(2048) }
                .filter { it.startsWith("https://", ignoreCase = true) }
                .take(10)
            if (forwardAlbumUrls.isNotEmpty()) payload["mediaUrls"] = forwardAlbumUrls
            if (sourceMsg.storagePath.isNotBlank()) payload["storagePath"] = sourceMsg.storagePath.take(512)
            if (sourceMsg.mediaMimeType.isNotBlank()) payload["mediaMimeType"] = sourceMsg.mediaMimeType.take(128)
            if (sourceMsg.mediaSizeBytes > 0L) payload["mediaSizeBytes"] = sourceMsg.mediaSizeBytes.coerceIn(0L, 2_000_000_000L)
            if (sourceMsg.mediaDurationSec > 0) payload["mediaDurationSec"] = sourceMsg.mediaDurationSec.coerceIn(0, 600)
            if (sourceMsg.hasMediaData && sourceMsg.mediaUrl.isBlank()) {
                // Legacy inline media note cannot cross room boundary without re-copying payload; downgrade safely to text notice
                payload["messageType"] = ConnectMessageType.TEXT.name
                payload["hasMediaData"] = false
                payload["text"] = "تمت إعادة التوجيه: $safeText".take(2000)
            } else {
                payload["hasMediaData"] = false
            }

            val batch = db.batch()
            batch.set(msgRef, payload)
            batch.update(
                roomRef,
                mapOf(
                    "lastMessageText" to safeText.take(200),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRoom(userId: String, room: ConnectRoom): Result<Unit> {
        val path = "connect_rooms/${room.id}"
        return try {
            val uid = requireUserId(userId)
            val isDirect = ConnectRoomType.fromRaw(room.roomType) == ConnectRoomType.DIRECT
            require(isDirect && uid in room.memberUids || room.isOwner(uid) || (!isDirect && room.isAdmin(uid))) {
                "فقط مؤسس أو مشرف المجموعة يمكنه حذف المجموعة بالكامل."
            }
            val roomRef = db.collection("connect_rooms").document(room.id)
            // Best-effort cleanup of own/admin-deletable messages
            runCatching {
                val msgs = roomRef.collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .limit(100)
                    .get()
                    .await()
                val batch = db.batch()
                msgs.documents.forEach { batch.delete(it.reference) }
                if (!msgs.isEmpty) batch.commit().await()
            }
            if (!isDirect && room.inviteCode.length >= 6) {
                runCatching {
                    db.collection("connect_invites").document(room.inviteCode)
                        .delete()
                        .await()
                }
            }
            roomRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Blocking & Reporting ---
    suspend fun blockUser(
        userId: String,
        targetUid: String,
        displayName: String,
        photoUrl: String,
        reason: String
    ): Result<Unit> {
        val path = "users/$userId/blocked_users/$targetUid"
        return try {
            val uid = requireUserId(userId)
            require(targetUid.isNotBlank() && targetUid != uid) { "لا يمكنك حظر نفسك." }
            val safeName = displayName.trim().ifBlank { "مستخدم ADI" }.take(60)
            val batch = db.batch()
            batch.set(
                db.collection("users").document(uid).collection("blocked_users").document(targetUid),
                mapOf(
                    "userId" to uid,
                    "blockedUid" to targetUid,
                    "displayName" to safeName,
                    "photoUrl" to photoUrl.trim().take(1000),
                    "reason" to reason.trim().take(200),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("connect_blocks").document("${uid}__${targetUid}"),
                mapOf(
                    "blockerId" to uid,
                    "blockedId" to targetUid,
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

    suspend fun unblockUser(userId: String, targetUid: String): Result<Unit> {
        val path = "users/$userId/blocked_users/$targetUid"
        return try {
            val uid = requireUserId(userId)
            val batch = db.batch()
            batch.delete(db.collection("users").document(uid).collection("blocked_users").document(targetUid))
            batch.delete(db.collection("connect_blocks").document("${uid}__${targetUid}"))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun reportMessage(
        userId: String,
        roomId: String,
        reportedUserId: String,
        messageId: String,
        messagePreview: String,
        reason: ReportReason,
        details: String
    ): Result<Unit> {
        var path = "connect_reports"
        return try {
            val uid = requireUserId(userId)
            val ref = db.collection("connect_reports").document()
            path = ref.path
            ref.set(
                mapOf(
                    "reporterId" to uid,
                    "reportedUserId" to reportedUserId.take(128),
                    "roomId" to roomId.take(260),
                    "messageId" to messageId.take(128),
                    "messagePreview" to messagePreview.trim().take(500),
                    "reason" to reason.name,
                    "details" to details.trim().take(500),
                    "status" to "OPEN",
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
}
