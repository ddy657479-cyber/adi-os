package com.example.ui.screens.admin

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AdminModerationRepository
import com.example.data.AdminReport
import com.example.data.AdminRepository
import com.example.data.AdminUserSummary
import com.example.data.AppFeature
import com.example.data.AppFeaturesConfig
import com.example.data.AppLimitsConfig
import com.example.data.AuditLogEntry
import com.example.data.ConnectMessage
import com.example.data.ConnectRoom
import com.example.data.ConnectStatus
import com.example.data.RemoteThemeConfig
import com.example.data.SystemStatsConfig
import com.example.data.UserRole
import com.example.data.VaultItem
import com.example.ui.components.AdiModuleTopBar
import com.example.ui.components.AdiTopBanner
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.launch

private enum class AdminTab(val labelAr: String) {
    STATS("الإحصائيات"),
    USERS("المستخدمون"),
    REPORTS("البلاغات"),
    CHATS("المحادثات"),
    VAULT("الخزنة الرقمية"),
    FEATURES("تقييد الميزات"),
    LIMITS("الحدود"),
    NOTIFICATIONS("الإشعارات"),
    SYSTEM("الصيانة والثيمات"),
    AUDIT("سجل النشاطات")
}

@Composable
fun AdminPanelScreen(
    role: UserRole,
    adminRepo: AdminRepository,
    moderationRepo: AdminModerationRepository,
    featuresConfig: AppFeaturesConfig,
    limitsConfig: AppLimitsConfig,
    statsConfig: SystemStatsConfig,
    remoteThemeConfig: RemoteThemeConfig,
    maintenanceEnabled: Boolean,
    onToggleMaintenance: (Boolean) -> Unit,
    onOpenUpdatesPanel: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val availableTabs = remember(role) {
        if (role == UserRole.ADMIN) AdminTab.entries
        else listOf(AdminTab.FEATURES)
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val activeTab = availableTabs.getOrElse(selectedTabIndex) { availableTabs.first() }

    var users by remember { mutableStateOf<List<AdminUserSummary>>(emptyList()) }
    var lastUserCursor by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var hasMoreUsers by remember { mutableStateOf(false) }
    var usersLoading by remember { mutableStateOf(false) }

    var reports by remember { mutableStateOf<List<AdminReport>>(emptyList()) }
    var reportsLoading by remember { mutableStateOf(false) }

    var roomsWithCounts by remember { mutableStateOf<List<Pair<ConnectRoom, Int>>>(emptyList()) }
    var statuses by remember { mutableStateOf<List<ConnectStatus>>(emptyList()) }
    var selectedRoom by remember { mutableStateOf<ConnectRoom?>(null) }
    var selectedRoomMessages by remember { mutableStateOf<List<ConnectMessage>>(emptyList()) }
    var chatsLoading by remember { mutableStateOf(false) }

    var selectedVaultUser by remember { mutableStateOf<AdminUserSummary?>(null) }
    var selectedVaultItems by remember { mutableStateOf<List<VaultItem>>(emptyList()) }
    var vaultLoading by remember { mutableStateOf(false) }

    var auditLogs by remember { mutableStateOf<List<AuditLogEntry>>(emptyList()) }

    val formatAdminError: (Throwable, String) -> String = { err, fallback ->
        val raw = err.localizedMessage.orEmpty()
        if (raw.contains("PERMISSION_DENIED", ignoreCase = true)) {
            "تم رفض الصلاحية في Firestore. تأكد من نشر firestore.rules وصلاحية حساب الأدمن."
        } else {
            raw.ifBlank { fallback }
        }
    }

    val loadUsers: (Boolean) -> Unit = { reset ->
        scope.launch {
            usersLoading = true
            val cursor = if (reset) null else lastUserCursor
            moderationRepo.fetchUsersPage(pageSize = 25L, afterDoc = cursor)
                .onSuccess { page ->
                    users = if (reset) page.users else (users + page.users).distinctBy { it.uid }
                    lastUserCursor = page.lastCursor
                    hasMoreUsers = page.hasMore
                }
                .onFailure {
                    android.util.Log.e("AdminPanel", "loadUsers failed: ${it.message}", it)
                    AdiTopBanner.show(formatAdminError(it, "تعذر جلب المستخدمين"), isError = true, force = true)
                }
            usersLoading = false
        }
    }

    val loadReports: () -> Unit = {
        scope.launch {
            reportsLoading = true
            moderationRepo.fetchReports()
                .onSuccess { reports = it }
                .onFailure {
                    android.util.Log.e("AdminPanel", "loadReports failed: ${it.message}", it)
                    AdiTopBanner.show(formatAdminError(it, "تعذر جلب البلاغات"), isError = true, force = true)
                }
            reportsLoading = false
        }
    }

    val loadChatsAndStatuses: () -> Unit = {
        scope.launch {
            chatsLoading = true
            moderationRepo.fetchAllRooms()
                .onSuccess { roomsWithCounts = it }
                .onFailure {
                    android.util.Log.e("AdminPanel", "loadChats failed: ${it.message}", it)
                    AdiTopBanner.show(formatAdminError(it, "تعذر جلب المحادثات"), isError = true, force = true)
                }
            moderationRepo.fetchRecentStatuses()
                .onSuccess { statuses = it }
                .onFailure {
                    android.util.Log.e("AdminPanel", "loadStatuses failed: ${it.message}", it)
                    AdiTopBanner.show(formatAdminError(it, "تعذر جلب الحالات"), isError = true, force = true)
                }
            chatsLoading = false
        }
    }

    val loadAudit: () -> Unit = {
        scope.launch {
            moderationRepo.fetchAuditLogs()
                .onSuccess { auditLogs = it }
                .onFailure {
                    android.util.Log.e("AdminPanel", "loadAudit failed: ${it.message}", it)
                    AdiTopBanner.show(formatAdminError(it, "تعذر جلب سجل النشاطات"), isError = true, force = true)
                }
        }
    }

    LaunchedEffect(activeTab, role) {
        if (role != UserRole.ADMIN) return@LaunchedEffect
        when (activeTab) {
            AdminTab.STATS -> {
                if (users.isEmpty()) loadUsers(true)
                if (reports.isEmpty()) loadReports()
                if (roomsWithCounts.isEmpty()) loadChatsAndStatuses()
            }
            AdminTab.USERS, AdminTab.VAULT -> if (users.isEmpty()) loadUsers(true)
            AdminTab.REPORTS -> loadReports()
            AdminTab.CHATS -> loadChatsAndStatuses()
            AdminTab.AUDIT -> loadAudit()
            else -> Unit
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = if (role == UserRole.ADMIN) "لوحة تحكم الأدمن" else "تقييد الميزات (مشرف)",
            codeEn = if (role == UserRole.ADMIN) "ADMIN CONTROL DECK" else "MODERATOR PANEL",
            onBack = onBack
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            availableTabs.forEachIndexed { idx, tab ->
                Tab(
                    selected = selectedTabIndex == idx,
                    onClick = { selectedTabIndex = idx },
                    text = { Text(tab.labelAr) },
                    modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                )
            }
        }

        when (activeTab) {
            AdminTab.STATS -> AdminStatsTab(
                stats = statsConfig,
                loadedUsersCount = users.size,
                pendingReportsCount = reports.count { it.isPending },
                roomsCount = roomsWithCounts.size,
                featuresConfig = featuresConfig
            )

            AdminTab.USERS -> AdminUsersTab(
                users = users,
                loading = usersLoading,
                hasMore = hasMoreUsers,
                onRefresh = { loadUsers(true) },
                onLoadMore = { loadUsers(false) },
                onToggleVerify = { u ->
                    val next = !u.isVerified
                    scope.launch {
                        moderationRepo.setUserFlag(u.uid, "isVerified", next, "toggle_verified")
                            .onSuccess {
                                users = users.map { if (it.uid == u.uid) it.copy(isVerified = next) else it }
                                val msg = if (next) "تم توثيق الحساب بنجاح" else "تم إلغاء التوثيق"
                                android.util.Log.d("AdminPanel", "$msg: ${u.uid}")
                                AdiTopBanner.show(msg, isError = false, force = true)
                            }
                            .onFailure {
                                android.util.Log.e("AdminPanel", "toggleVerify failed: ${it.message}", it)
                                AdiTopBanner.show(formatAdminError(it, "فشل تحديث التوثيق"), isError = true, force = true)
                            }
                    }
                },
                onToggleVip = { u ->
                    val next = !u.isVip
                    scope.launch {
                        moderationRepo.setUserFlag(u.uid, "isVip", next, "toggle_vip")
                            .onSuccess {
                                users = users.map { if (it.uid == u.uid) it.copy(isVip = next) else it }
                                val msg = if (next) "تم تفعيل VIP بنجاح" else "تم إلغاء VIP"
                                android.util.Log.d("AdminPanel", "$msg: ${u.uid}")
                                AdiTopBanner.show(msg, isError = false, force = true)
                            }
                            .onFailure {
                                android.util.Log.e("AdminPanel", "toggleVip failed: ${it.message}", it)
                                AdiTopBanner.show(formatAdminError(it, "فشل تحديث VIP"), isError = true, force = true)
                            }
                    }
                },
                onToggleBan = { u ->
                    val next = !u.isBanned
                    scope.launch {
                        moderationRepo.setUserFlag(u.uid, "isBanned", next, "toggle_ban")
                            .onSuccess {
                                users = users.map { if (it.uid == u.uid) it.copy(isBanned = next) else it }
                                val msg = if (next) "تم حظر المستخدم" else "تم فك الحظر عن المستخدم"
                                android.util.Log.d("AdminPanel", "$msg: ${u.uid}")
                                AdiTopBanner.show(msg, isError = false, force = true)
                            }
                            .onFailure {
                                android.util.Log.e("AdminPanel", "toggleBan failed: ${it.message}", it)
                                AdiTopBanner.show(formatAdminError(it, "فشل تحديث الحظر"), isError = true, force = true)
                            }
                    }
                },
                onToggleMute = { u ->
                    val next = !u.isMuted
                    scope.launch {
                        moderationRepo.setUserFlag(u.uid, "isMuted", next, "toggle_mute")
                            .onSuccess {
                                users = users.map { if (it.uid == u.uid) it.copy(isMuted = next) else it }
                                val msg = if (next) "تم كتم المستخدم" else "تم فك كتم المستخدم"
                                android.util.Log.d("AdminPanel", "$msg: ${u.uid}")
                                AdiTopBanner.show(msg, isError = false, force = true)
                            }
                            .onFailure {
                                android.util.Log.e("AdminPanel", "toggleMute failed: ${it.message}", it)
                                AdiTopBanner.show(formatAdminError(it, "فشل تحديث الكتم"), isError = true, force = true)
                            }
                    }
                },
                onSetRole = { u, nextRole ->
                    scope.launch {
                        moderationRepo.setUserRole(u.uid, nextRole)
                            .onSuccess {
                                users = users.map { if (it.uid == u.uid) it.copy(role = nextRole) else it }
                                android.util.Log.d("AdminPanel", "setRole ${u.uid} -> ${nextRole.rawValue}")
                                AdiTopBanner.show("تم تعيين الدور إلى ${nextRole.labelAr}", isError = false, force = true)
                            }
                            .onFailure {
                                android.util.Log.e("AdminPanel", "setRole failed: ${it.message}", it)
                                AdiTopBanner.show(formatAdminError(it, "فشل تعيين الدور"), isError = true, force = true)
                            }
                    }
                },
                onLoadUserRestrictions = { targetUid, callback ->
                    scope.launch { callback(moderationRepo.fetchUserRestrictions(targetUid)) }
                },
                onSaveUserRestrictions = { targetUid, r ->
                    scope.launch {
                        moderationRepo.setUserRestrictions(targetUid, r)
                            .onSuccess {
                                android.util.Log.d("AdminPanel", "saveUserRestrictions SUCCESS: $targetUid")
                                AdiTopBanner.show("تم حفظ تقييدات المستخدم", isError = false, force = true)
                            }
                            .onFailure {
                                android.util.Log.e("AdminPanel", "saveUserRestrictions failed: ${it.message}", it)
                                AdiTopBanner.show(formatAdminError(it, "فشل حفظ التقييدات"), isError = true, force = true)
                            }
                    }
                },
                onExportJson = { u ->
                    scope.launch {
                        moderationRepo.exportUserJson(u.uid)
                            .onSuccess { json ->
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "ADI_OS_user_${u.uid}.json")
                                    putExtra(Intent.EXTRA_TEXT, json)
                                }
                                context.startActivity(Intent.createChooser(share, "تصدير بيانات المستخدم JSON"))
                            }
                            .onFailure {
                                android.util.Log.e("AdminPanel", "exportJson failed: ${it.message}", it)
                                AdiTopBanner.show(formatAdminError(it, "تعذر تصدير البيانات"), isError = true, force = true)
                            }
                    }
                },
                onDeleteUser = { u ->
                    scope.launch {
                        moderationRepo.deleteUserAccount(u.uid)
                            .onSuccess {
                                users = users.filterNot { it.uid == u.uid }
                                android.util.Log.d("AdminPanel", "deleteUser SUCCESS: ${u.uid}")
                                AdiTopBanner.show("تم حذف بيانات المستخدم", isError = false, force = true)
                            }
                            .onFailure {
                                android.util.Log.e("AdminPanel", "deleteUser failed: ${it.message}", it)
                                AdiTopBanner.show(formatAdminError(it, "تعذر حذف المستخدم"), isError = true, force = true)
                            }
                    }
                }
            )

            AdminTab.REPORTS -> AdminReportsTab(
                reports = reports,
                loading = reportsLoading,
                onRefresh = loadReports,
                onBanTarget = { r ->
                    scope.launch {
                        moderationRepo.setUserFlag(r.against, "isBanned", true, "ban_from_report")
                            .onSuccess {
                                users = users.map { if (it.uid == r.against) it.copy(isBanned = true) else it }
                                AdiTopBanner.show("تم حظر المُبلّغ ضده", isError = false, force = true)
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل الحظر"), isError = true, force = true) }
                    }
                },
                onUnbanReporter = { r ->
                    scope.launch {
                        moderationRepo.setUserFlag(r.from, "isBanned", false, "unban_from_report")
                            .onSuccess {
                                users = users.map { if (it.uid == r.from) it.copy(isBanned = false) else it }
                                AdiTopBanner.show("تم فك الحظر عن المُبلّغ", isError = false, force = true)
                                loadReports()
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل فك الحظر"), isError = true, force = true) }
                    }
                },
                onMuteTarget = { r ->
                    scope.launch {
                        moderationRepo.setUserFlag(r.against, "isMuted", true, "mute_from_report")
                            .onSuccess {
                                users = users.map { if (it.uid == r.against) it.copy(isMuted = true) else it }
                                AdiTopBanner.show("تم كتم المُبلّغ ضده", isError = false, force = true)
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل الكتم"), isError = true, force = true) }
                    }
                },
                onDeleteTarget = { r ->
                    scope.launch {
                        moderationRepo.deleteUserAccount(r.against)
                            .onSuccess {
                                users = users.filterNot { it.uid == r.against }
                                AdiTopBanner.show("تم حذف الحساب", isError = false, force = true)
                                loadReports()
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل الحذف"), isError = true, force = true) }
                    }
                },
                onResolve = { r ->
                    scope.launch {
                        moderationRepo.resolveReport(r.id, "resolved")
                            .onSuccess {
                                reports = reports.map { if (it.id == r.id) it.copy(status = "resolved") else it }
                                AdiTopBanner.show("تم إغلاق البلاغ", isError = false, force = true)
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل تحديث البلاغ"), isError = true, force = true) }
                    }
                }
            )

            AdminTab.CHATS -> AdminChatsViewerTab(
                roomsWithCounts = roomsWithCounts,
                statuses = statuses,
                selectedRoom = selectedRoom,
                roomMessages = selectedRoomMessages,
                loading = chatsLoading,
                onRefresh = loadChatsAndStatuses,
                onOpenRoom = { room ->
                    selectedRoom = room
                    scope.launch {
                        chatsLoading = true
                        moderationRepo.fetchRoomMessagesReadOnly(room.id)
                            .onSuccess { selectedRoomMessages = it }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "تعذر قراءة الرسائل"), isError = true, force = true) }
                        chatsLoading = false
                    }
                },
                onCloseRoom = {
                    selectedRoom = null
                    selectedRoomMessages = emptyList()
                },
                onDeleteMessage = { roomId, msgId ->
                    scope.launch {
                        moderationRepo.deleteMessageAsAdmin(roomId, msgId)
                            .onSuccess {
                                selectedRoomMessages = selectedRoomMessages.filterNot { it.id == msgId }
                                AdiTopBanner.show("تم حذف الرسالة", isError = false, force = true)
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل حذف الرسالة"), isError = true, force = true) }
                    }
                },
                onPinMessage = { roomId, msg ->
                    scope.launch {
                        moderationRepo.pinMessageAsAdmin(roomId, msg.id, msg.text)
                            .onSuccess { AdiTopBanner.show("تم تثبيت الرسالة", isError = false, force = true) }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل تثبيت الرسالة"), isError = true, force = true) }
                    }
                },
                onDeleteRoom = { roomId ->
                    scope.launch {
                        moderationRepo.deleteRoomAsAdmin(roomId)
                            .onSuccess {
                                selectedRoom = null
                                roomsWithCounts = roomsWithCounts.filterNot { it.first.id == roomId }
                                AdiTopBanner.show("تم حذف المحادثة", isError = false, force = true)
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل حذف المحادثة"), isError = true, force = true) }
                    }
                },
                onDeleteStatus = { statusId ->
                    scope.launch {
                        moderationRepo.deleteStatusAsAdmin(statusId)
                            .onSuccess {
                                statuses = statuses.filterNot { it.id == statusId }
                                AdiTopBanner.show("تم حذف الحالة", isError = false, force = true)
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل حذف الحالة"), isError = true, force = true) }
                    }
                }
            )

            AdminTab.VAULT -> AdminVaultViewerTab(
                users = users,
                selectedUser = selectedVaultUser,
                vaultItems = selectedVaultItems,
                loading = vaultLoading,
                onSelectUser = { user ->
                    selectedVaultUser = user
                    scope.launch {
                        vaultLoading = true
                        moderationRepo.fetchUserVaultItemsAsAdmin(user.uid)
                            .onSuccess { selectedVaultItems = it }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "تعذر قراءة الخزنة"), isError = true, force = true) }
                        vaultLoading = false
                    }
                },
                onClearUser = {
                    selectedVaultUser = null
                    selectedVaultItems = emptyList()
                },
                onDeleteItem = { targetUid, itemId ->
                    scope.launch {
                        moderationRepo.deleteVaultItemAsAdmin(targetUid, itemId)
                            .onSuccess {
                                selectedVaultItems = selectedVaultItems.filterNot { it.id == itemId }
                                AdiTopBanner.show("تم حذف العنصر", isError = false, force = true)
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل حذف العنصر"), isError = true, force = true) }
                    }
                }
            )

            AdminTab.FEATURES -> AdminFeatureLocksTab(
                config = featuresConfig,
                onToggleFeature = { feature: AppFeature, enabled: Boolean ->
                    scope.launch {
                        adminRepo.updateGlobalFeatures(featuresConfig.withFeature(feature, enabled))
                            .onSuccess {
                                val msg = if (enabled) "تم تفعيل ${feature.labelAr}" else "تم إيقاف ${feature.labelAr} مؤقتاً"
                                AdiTopBanner.show(msg, isError = false, force = true)
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل تحديث الميزة"), isError = true, force = true) }
                    }
                }
            )

            AdminTab.LIMITS -> AdminLimitsTab(
                stats = statsConfig,
                limits = limitsConfig,
                onSaveMaxUsers = { max ->
                    scope.launch {
                        adminRepo.updateMaxUsers(max)
                            .onSuccess { AdiTopBanner.show("تم حفظ الحد الأقصى ($max)", isError = false, force = true) }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل حفظ الحد"), isError = true, force = true) }
                    }
                },
                onSaveLimits = { updated ->
                    scope.launch {
                        adminRepo.updateLimitsConfig(updated)
                            .onSuccess { AdiTopBanner.show("تم حفظ الحدود اليومية بنجاح", isError = false, force = true) }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل حفظ الحدود"), isError = true, force = true) }
                    }
                }
            )

            AdminTab.NOTIFICATIONS -> AdminBroadcastTab(
                onSendNotification = { target, title, body, link, onSent ->
                    scope.launch {
                        adminRepo.sendAdminNotification(target, title, body, link)
                            .onSuccess { count ->
                                AdiTopBanner.show("تم إرسال الإشعار إلى $count مستخدم", isError = false, force = true)
                                onSent()
                            }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل إرسال الإشعار"), isError = true, force = true) }
                    }
                }
            )

            AdminTab.SYSTEM -> AdminSystemThemesTab(
                maintenanceEnabled = maintenanceEnabled,
                remoteTheme = remoteThemeConfig,
                onToggleMaintenance = onToggleMaintenance,
                onSaveRemoteTheme = { nextTheme ->
                    scope.launch {
                        adminRepo.updateRemoteTheme(nextTheme)
                            .onSuccess { AdiTopBanner.show("تم تطبيق الثيم الافتراضي عن بُعد", isError = false, force = true) }
                            .onFailure { AdiTopBanner.show(formatAdminError(it, "فشل تحديث الثيم"), isError = true, force = true) }
                    }
                },
                onOpenUpdatesPanel = onOpenUpdatesPanel
            )

            AdminTab.AUDIT -> AdminAuditLogTab(
                logs = auditLogs,
                onRefresh = loadAudit
            )
        }
    }
}
