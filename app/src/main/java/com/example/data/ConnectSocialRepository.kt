package com.example.data

import com.example.core.ConnectNotificationHelper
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
import java.util.Locale

sealed interface UsernameAvailability {
    data object Idle : UsernameAvailability
    data object Checking : UsernameAvailability
    data class Current(val username: String) : UsernameAvailability
    data class Available(val username: String) : UsernameAvailability
    data class Taken(val username: String) : UsernameAvailability
    data class Invalid(val message: String) : UsernameAvailability
    data class Error(val message: String) : UsernameAvailability
}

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

    private fun friendlyFirestoreError(e: Exception, fallback: String): Exception {
        val fs = generateSequence(e as Throwable) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        val message = when (fs?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "لا تملك صلاحية تنفيذ هذه العملية الآن. تأكد من تسجيل الدخول وحاول مجدداً."
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                "تعذر الاتصال بالخادم. تحقق من الإنترنت وأعد المحاولة."
            FirebaseFirestoreException.Code.ALREADY_EXISTS ->
                "اسم المستخدم مستخدم بالفعل. اختر اسماً آخر."
            FirebaseFirestoreException.Code.NOT_FOUND ->
                "لم يُعثر على البيانات المطلوبة."
            else -> e.localizedMessage?.takeIf { it.isNotBlank() && it.any { ch -> ch in '\u0600'..'\u06FF' } }
                ?: fallback
        }
        return IllegalStateException(message, e)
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
    suspend fun checkUsernameAvailability(rawUsername: String, myUid: String): UsernameAvailability {
        val candidate = ConnectQrHelper.canonicalizeUsername(rawUsername)
        if (candidate.isEmpty()) return UsernameAvailability.Idle
        val validationError = ConnectQrHelper.validateUsernameError(candidate, allowEmpty = false)
        if (validationError != null) return UsernameAvailability.Invalid(validationError)
        return try {
            val uid = requireUserId(myUid)
            val snap = db.collection("connect_usernames").document(candidate).get().await()
            when {
                !snap.exists() -> UsernameAvailability.Available(candidate)
                snap.getString("userId") == uid -> UsernameAvailability.Current(candidate)
                else -> UsernameAvailability.Taken(candidate)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "connect_usernames/$candidate")
            UsernameAvailability.Error(
                friendlyFirestoreError(e, "تعذر التحقق من توفر اسم المستخدم.").localizedMessage
                    ?: "تعذر التحقق من توفر اسم المستخدم."
            )
        }
    }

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
            val safeCodename = currentProfile.codename.trim()
                .ifBlank { "ADI-${uid.take(5).uppercase(Locale.ROOT)}" }
                .take(30)

            val usernameError = ConnectQrHelper.validateUsernameError(rawUsername, allowEmpty = true)
            if (usernameError != null) {
                return Result.failure(IllegalArgumentException(usernameError))
            }
            val newUsername = ConnectQrHelper.canonicalizeUsername(rawUsername)
            val fallbackOldUsername = ConnectQrHelper.normalizeUsername(currentProfile.username)
            val profileRef = db.collection("connect_profiles").document(uid)
            val newUsernameRef = if (newUsername.isNotEmpty()) {
                db.collection("connect_usernames").document(newUsername)
            } else null

            val effectiveInviteCode = currentProfile.inviteCode.takeIf { it.length >= 6 }
                ?: ConnectNotificationHelper.generateInviteCode("ADI")

            // Single atomic transaction for BOTH connect_usernames and connect_profiles
            // (all reads first, then all writes — prevents stuck/orphaned usernames).
            val savedInviteCode = db.runTransaction { tx ->
                val profileSnap = tx.get(profileRef)
                val serverOldUsername = ConnectQrHelper.normalizeUsername(profileSnap.getString("username"))
                val serverInviteCode = profileSnap.getString("inviteCode")?.takeIf { it.length >= 6 }
                    ?: effectiveInviteCode

                val oldNamesToRelease = setOf(serverOldUsername, fallbackOldUsername)
                    .filter { it.isNotEmpty() && it != newUsername }
                val oldUsernameSnaps = oldNamesToRelease.map { oldName ->
                    val oldRef = db.collection("connect_usernames").document(oldName)
                    tx.get(oldRef)
                }
                val existingNewSnap = newUsernameRef?.let { tx.get(it) }

                if (newUsername.isNotEmpty() && existingNewSnap != null && existingNewSnap.exists()) {
                    val ownerUid = existingNewSnap.getString("userId").orEmpty()
                    if (ownerUid != uid) {
                        throw IllegalStateException("اسم المستخدم ${ConnectQrHelper.formatUsernameLtrInRtl(newUsername)} مستخدم بالفعل. اختر اسماً آخر.")
                    }
                }

                // Release old username(s) when changed OR cleared
                for (oldSnap in oldUsernameSnaps) {
                    if (oldSnap.exists() && oldSnap.getString("userId") == uid) {
                        tx.delete(oldSnap.reference)
                    }
                }

                // Reserve or sync new username without touching immutable createdAt
                if (newUsernameRef != null && existingNewSnap != null) {
                    if (!existingNewSnap.exists()) {
                        tx.set(
                            newUsernameRef,
                            mapOf(
                                "username" to newUsername,
                                "userId" to uid,
                                "displayName" to safeName,
                                "photoUrl" to safePhoto,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tx.update(
                            newUsernameRef,
                            mapOf(
                                "displayName" to safeName,
                                "photoUrl" to safePhoto,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (profileSnap.exists()) {
                    tx.update(
                        profileRef,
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
                    )
                } else {
                    tx.set(
                        profileRef,
                        mapOf(
                            "userId" to uid,
                            "displayName" to safeName,
                            "codename" to safeCodename,
                            "photoUrl" to safePhoto,
                            "inviteCode" to serverInviteCode,
                            "username" to newUsername,
                            "bio" to safeBio,
                            "statusText" to safeStatus,
                            "bannerUrl" to safeBanner,
                            "bannerOffsetY" to safeOffsetY,
                            "bannerZoom" to safeZoom,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                serverInviteCode
            }.await()

            if (savedInviteCode.length >= 6) {
                runCatching {
                    val inviteRef = db.collection("connect_invites").document(savedInviteCode)
                    val inviteSnap = inviteRef.get().await()
                    if (inviteSnap.exists()) {
                        inviteRef.update(
                            mapOf(
                                "displayTitle" to safeName.take(80),
                                "photoUrl" to safePhoto,
                                "active" to true,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        inviteRef.set(
                            mapOf(
                                "inviteCode" to savedInviteCode,
                                "targetType" to ConnectInviteType.USER.name,
                                "targetId" to uid,
                                "creatorId" to uid,
                                "displayTitle" to safeName.take(80),
                                "photoUrl" to safePhoto,
                                "active" to true,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            Result.success(
                currentProfile.copy(
                    id = uid,
                    userId = uid,
                    codename = safeCodename,
                    inviteCode = savedInviteCode,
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
            Result.failure(friendlyFirestoreError(e, "تعذر حفظ اسم المستخدم والملف الشخصي."))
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
            Result.failure(friendlyFirestoreError(e, "تعذر حفظ الإعدادات."))
        }
    }

    suspend fun updateHideFriends(userId: String, hidden: Boolean): Result<Unit> {
        val path = "connect_profiles/$userId"
        return try {
            val uid = requireUserId(userId)
            db.collection("connect_profiles").document(uid).update(
                mapOf(
                    "hideFriends" to hidden,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(friendlyFirestoreError(e, "تعذر حفظ خصوصية قائمة الأصدقاء."))
        }
    }

    suspend fun updateBadges(userId: String, badges: ProfileBadgesConfig): Result<Unit> {
        val path = "connect_profiles/$userId"
        return try {
            val uid = requireUserId(userId)
            db.collection("connect_profiles").document(uid).update(
                mapOf(
                    "badges" to badges.toFirestoreMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(friendlyFirestoreError(e, "تعذر حفظ الشارات."))
        }
    }

    suspend fun syncFriendsCount(userId: String, count: Int) {
        runCatching {
            val uid = requireUserId(userId)
            db.collection("connect_profiles").document(uid).update(
                mapOf(
                    "friendsCount" to count.coerceIn(0, 10000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun syncProfileStats(
        userId: String,
        friendsCount: Int? = null,
        messagesCount: Int? = null,
        groupsCount: Int? = null
    ) {
        runCatching {
            val uid = requireUserId(userId)
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            friendsCount?.let { updates["friendsCount"] = it.coerceIn(0, 10_000) }
            messagesCount?.let { updates["messagesCount"] = it.coerceIn(0, 1_000_000) }
            groupsCount?.let { updates["groupsCount"] = it.coerceIn(0, 10_000) }
            if (updates.size > 1) {
                db.collection("connect_profiles").document(uid).update(updates).await()
            }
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
        if (userId.isBlank()) return@runCatching null
        val snap = db.collection("connect_profiles").document(userId).get().await()
        if (snap.exists()) {
            snap.toObject(ConnectProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(
                    isVerified = snap.getBoolean("isVerified") == true,
                    isVip = snap.getBoolean("isVip") == true,
                    isBanned = snap.getBoolean("isBanned") == true,
                    isMuted = snap.getBoolean("isMuted") == true
                )
        } else null
    }.getOrNull()

    // --- Exact @username Search ---
    suspend fun searchByUsername(rawUsername: String): Result<ConnectProfile> {
        val clean = ConnectQrHelper.cleanUsernameForDisplay(rawUsername)
        val path = "connect_usernames/$clean"
        return try {
            requireUserId()
            val validationError = ConnectQrHelper.validateUsernameError(clean, allowEmpty = false)
            if (validationError != null) {
                return Result.failure(IllegalArgumentException(validationError))
            }
            val uSnap = db.collection("connect_usernames").document(clean).get().await()
            if (!uSnap.exists()) {
                return Result.failure(IllegalArgumentException("لم يُعثر على حساب بالاسم ${ConnectQrHelper.formatUsernameLtrInRtl(clean)}."))
            }
            val targetUid = uSnap.getString("userId").orEmpty().trim()
            if (targetUid.isEmpty()) {
                return Result.failure(IllegalStateException("بيانات اسم المستخدم ${ConnectQrHelper.formatUsernameLtrInRtl(clean)} غير مكتملة."))
            }
            val pSnap = db.collection("connect_profiles").document(targetUid).get().await()
            if (!pSnap.exists()) {
                return Result.failure(IllegalArgumentException("لم يُعثر على حساب نشط بالاسم ${ConnectQrHelper.formatUsernameLtrInRtl(clean)}."))
            }
            val profile = pSnap.toObject(ConnectProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(
                    isVerified = pSnap.getBoolean("isVerified") == true,
                    isVip = pSnap.getBoolean("isVip") == true,
                    isBanned = pSnap.getBoolean("isBanned") == true,
                    isMuted = pSnap.getBoolean("isMuted") == true
                )
                ?: return Result.failure(IllegalStateException("تعذر قراءة بيانات الحساب."))
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(friendlyFirestoreError(e, "تعذر البحث عن اسم المستخدم الآن."))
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

    fun observePublicFriends(targetUserId: String): Flow<List<ConnectFriend>> = flow {
        val uid = requireUserId()
        val cleanTarget = targetUserId.trim()
        if (cleanTarget.isEmpty()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$cleanTarget/friends"
        emitAll(
            db.collection("users").document(cleanTarget).collection("friends")
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(ConnectFriend::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull()
                    }.sortedBy { it.displayName.lowercase() }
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

    data class VerifiedFriendshipState(
        val userId: String = "",
        val isFriend: Boolean = false,
        val outgoingRequest: ConnectFriendRequest? = null,
        val incomingRequest: ConnectFriendRequest? = null
    )

    suspend fun fetchFriendshipState(userId: String, targetUid: String): VerifiedFriendshipState {
        return try {
            val uid = requireUserId(userId)
            if (targetUid.isBlank() || targetUid == uid) {
                return VerifiedFriendshipState(userId = targetUid)
            }
            val friendSnap = runCatching {
                db.collection("users").document(uid).collection("friends").document(targetUid).get().await()
            }.getOrNull()
            val isFriend = friendSnap?.exists() == true

            val outRef = db.collection("connect_friend_requests").document("${uid}__${targetUid}")
            val inRef = db.collection("connect_friend_requests").document("${targetUid}__${uid}")
            val outSnap = runCatching { outRef.get().await() }.getOrNull()
            val inSnap = runCatching { inRef.get().await() }.getOrNull()

            val outgoing = outSnap?.takeIf { it.exists() }
                ?.toObject(ConnectFriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.takeIf { FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING }

            val incoming = inSnap?.takeIf { it.exists() }
                ?.toObject(ConnectFriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.takeIf { FriendRequestStatus.fromRaw(it.status) == FriendRequestStatus.PENDING }

            // Clean up any stale ACCEPTED request records if no longer friends
            if (!isFriend) {
                if (outSnap?.exists() == true && outSnap.getString("status") == FriendRequestStatus.ACCEPTED.name) {
                    runCatching { outRef.delete().await() }
                }
                if (inSnap?.exists() == true && inSnap.getString("status") == FriendRequestStatus.ACCEPTED.name) {
                    runCatching { inRef.delete().await() }
                }
            }

            VerifiedFriendshipState(
                userId = targetUid,
                isFriend = isFriend,
                outgoingRequest = if (isFriend) null else outgoing,
                incomingRequest = if (isFriend) null else incoming
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("ConnectSocialRepo", "fetchFriendshipState failed: ${e.message}")
            VerifiedFriendshipState(userId = targetUid)
        }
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

            // Check actual friendship list first (source of truth)
            val myFriendSnap = runCatching {
                db.collection("users").document(uid).collection("friends").document(target.userId).get().await()
            }.getOrNull()
            if (myFriendSnap?.exists() == true) {
                return Result.failure(IllegalStateException("هذا المستخدم صديقك بالفعل."))
            }

            val reqId = "${uid}__${target.userId}"
            val reverseReqId = "${target.userId}__${uid}"
            val reqRef = db.collection("connect_friend_requests").document(reqId)
            val reverseRef = db.collection("connect_friend_requests").document(reverseReqId)

            val reverseSnap = runCatching { reverseRef.get().await() }.getOrNull()
            if (reverseSnap != null && reverseSnap.exists()) {
                when (reverseSnap.getString("status")) {
                    FriendRequestStatus.PENDING.name ->
                        return Result.failure(IllegalStateException("لديك طلب صداقة وارد من هذا المستخدم بالفعل."))
                    else -> {
                        // Stale ACCEPTED or DECLINED reverse request — delete cleanly
                        runCatching { reverseRef.delete().await() }
                    }
                }
            }

            val existing = runCatching { reqRef.get().await() }.getOrNull()
            if (existing != null && existing.exists()) {
                when (existing.getString("status")) {
                    FriendRequestStatus.PENDING.name ->
                        return Result.failure(IllegalStateException("أرسلت طلب صداقة لهذا المستخدم مسبقاً."))
                    FriendRequestStatus.ACCEPTED.name -> {
                        // Stale ACCEPTED doc (since user is NOT in users/{uid}/friends) — clean it up and recreate fresh request
                        runCatching { reqRef.delete().await() }
                    }
                    FriendRequestStatus.DECLINED.name -> {
                        reqRef.update(
                            mapOf(
                                "status" to FriendRequestStatus.PENDING.name,
                                "fromName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                                "fromUsername" to ConnectQrHelper.cleanUsernameForDisplay(myProfile.username).take(24),
                                "fromPhotoUrl" to myProfile.photoUrl.take(45_000),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        android.util.Log.d("ConnectSocialRepo", "Friend request re-sent successfully: $reqId")
                        return Result.success(Unit)
                    }
                }
            }

            reqRef.set(
                mapOf(
                    "fromUid" to uid,
                    "toUid" to target.userId,
                    "fromName" to myProfile.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "fromUsername" to ConnectQrHelper.cleanUsernameForDisplay(myProfile.username).take(24),
                    "fromPhotoUrl" to myProfile.photoUrl.take(45_000),
                    "toName" to target.displayName.take(60).ifBlank { "مستخدم ADI" },
                    "toUsername" to ConnectQrHelper.cleanUsernameForDisplay(target.username).take(24),
                    "toPhotoUrl" to target.photoUrl.take(45_000),
                    "status" to FriendRequestStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            android.util.Log.d("ConnectSocialRepo", "Friend request created successfully: $reqId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("ConnectSocialRepo", "sendFriendRequest failed ($path): ${e.message}", e)
            handleFirestoreError(e, OperationType.CREATE, path)
            val msg = if (e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true) {
                "تم رفض إرسال طلب الصداقة بسبب صلاحيات Firestore."
            } else {
                e.localizedMessage ?: "تعذر إرسال طلب الصداقة."
            }
            Result.failure(IllegalStateException(msg, e))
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
            val peerUid = if (req.fromUid == uid) req.toUid else req.fromUid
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
            // Opportunistically clear any stale reverse doc if not friends
            if (peerUid.isNotBlank() && peerUid != uid) {
                val myFriendSnap = runCatching {
                    db.collection("users").document(uid).collection("friends").document(peerUid).get().await()
                }.getOrNull()
                if (myFriendSnap?.exists() != true) {
                    val revRef = db.collection("connect_friend_requests").document("${peerUid}__${uid}")
                    val revSnap = runCatching { revRef.get().await() }.getOrNull()
                    if (revSnap?.exists() == true && revSnap.getString("status") != FriendRequestStatus.PENDING.name) {
                        runCatching { revRef.delete().await() }
                    }
                }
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
        require(friendUid.isNotBlank() && friendUid != uid) { "معرّف الصديق غير صالح." }

        val myFriendRef = db.collection("users").document(uid).collection("friends").document(friendUid)
        val theirFriendRef = db.collection("users").document(friendUid).collection("friends").document(uid)
        val outReqRef = db.collection("connect_friend_requests").document("${uid}__${friendUid}")
        val inReqRef = db.collection("connect_friend_requests").document("${friendUid}__${uid}")

        // Read existing request docs before deleting (Firestore delete rules check existing().fromUid/toUid)
        val outReqSnap = runCatching { outReqRef.get().await() }.getOrNull()
        val inReqSnap = runCatching { inReqRef.get().await() }.getOrNull()

        // 1. Delete my own friend entry (guaranteed owner write)
        myFriendRef.delete().await()

        // 2. Delete reciprocal friend entry (allowed by reciprocal delete rule)
        runCatching { theirFriendRef.delete().await() }
            .onFailure { err ->
                android.util.Log.w("ConnectSocialRepo", "Reciprocal friend delete warning: ${err.message}")
            }

        // 3. Delete any friend requests (PENDING / ACCEPTED / DECLINED) between both users
        if (outReqSnap?.exists() == true) {
            runCatching { outReqRef.delete().await() }
                .onFailure { err ->
                    android.util.Log.w("ConnectSocialRepo", "Outgoing req cleanup warning: ${err.message}")
                }
        }
        if (inReqSnap?.exists() == true) {
            runCatching { inReqRef.delete().await() }
                .onFailure { err ->
                    android.util.Log.w("ConnectSocialRepo", "Incoming req cleanup warning: ${err.message}")
                }
        }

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
                if (room.squad && room.memberUids.size >= SQUAD_GROUP_MAX_MEMBERS) {
                    return Result.failure(IllegalStateException("المجموعة ممتلئة (4/4)"))
                }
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
            if (room.squad && room.memberUids.size >= SQUAD_GROUP_MAX_MEMBERS) {
                return Result.failure(IllegalStateException("المجموعة ممتلئة (4/4)"))
            }
            db.collection("connect_rooms").document(room.id).update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(friend.friendUid),
                    "memberProfiles.${friend.friendUid}" to mapOf(
                        "displayName" to friend.displayName.take(60),
                        "photoUrl" to friend.photoUrl.take(45_000),
                        "codename" to ConnectQrHelper.formatUsername(friend.username).ifBlank { "ADI" }.take(30)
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
        friendUids: List<String>,
        mediaUrl: String = "",
        mediaType: String = "TEXT",
        durationSec: Int = 0
    ): Result<String> = try {
        val uid = requireUserId(userId)
        val cleanText = text.trim().take(400)
        val cleanImage = imageBase64.take(180_000)
        val cleanMediaUrl = mediaUrl.trim().take(2048)
        val safeMediaType = when {
            mediaType.uppercase() == "VIDEO" && cleanMediaUrl.startsWith("https://", ignoreCase = true) -> "VIDEO"
            mediaType.uppercase() == "IMAGE" && (cleanMediaUrl.startsWith("https://", ignoreCase = true) || cleanImage.length >= 20) -> "IMAGE"
            cleanImage.length >= 20 -> "IMAGE"
            else -> "TEXT"
        }
        require(cleanText.isNotEmpty() || cleanImage.length >= 20 || cleanMediaUrl.length >= 10) {
            "أضف نصاً أو صورة أو فيديو للحالة."
        }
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
            "mediaUrl" to cleanMediaUrl,
            "mediaType" to safeMediaType,
            "durationSec" to durationSec.coerceIn(0, 120),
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

