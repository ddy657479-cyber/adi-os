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
                .onFailure { AdiTopBanner.show(it.localizedMessage ?: "تعذر جلب المستخدمين", isError = true) }
            usersLoading = false
        }
    }

    val loadReports: () -> Unit = {
        scope.launch {
            reportsLoading = true
            moderationRepo.fetchReports()
                .onSuccess { reports = it }
                .onFailure { AdiTopBanner.show(it.localizedMessage ?: "تعذر جلب البلاغات", isError = true) }
            reportsLoading = false
        }
    }

    val loadChatsAndStatuses: () -> Unit = {
        scope.launch {
            chatsLoading = true
            moderationRepo.fetchAllRooms()
                .onSuccess { roomsWithCounts = it }
                .onFailure { AdiTopBanner.show(it.localizedMessage ?: "تعذر جلب المحادثات", isError = true) }
            moderationRepo.fetchRecentStatuses().onSuccess { statuses = it }
            chatsLoading = false
        }
    }

    val loadAudit: () -> Unit = {
        scope.launch {
            moderationRepo.fetchAuditLogs().onSuccess { auditLogs = it }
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
                    scope.launch {
                        moderationRepo.setUserFlag(u.uid, "isVerified", !u.isVerified, "toggle_verified")
                            .onSuccess { loadUsers(true) }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل التحديث", isError = true) }
                    }
                },
                onToggleVip = { u ->
                    scope.launch {
                        moderationRepo.setUserFlag(u.uid, "isVip", !u.isVip, "toggle_vip")
                            .onSuccess { loadUsers(true) }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل التحديث", isError = true) }
                    }
                },
                onToggleBan = { u ->
                    scope.launch {
                        moderationRepo.setUserFlag(u.uid, "isBanned", !u.isBanned, "toggle_ban")
                            .onSuccess { loadUsers(true) }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل التحديث", isError = true) }
                    }
                },
                onToggleMute = { u ->
                    scope.launch {
                        moderationRepo.setUserFlag(u.uid, "isMuted", !u.isMuted, "toggle_mute")
                            .onSuccess { loadUsers(true) }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل التحديث", isError = true) }
                    }
                },
                onSetRole = { u, nextRole ->
                    scope.launch {
                        moderationRepo.setUserRole(u.uid, nextRole)
                            .onSuccess { loadUsers(true) }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل تعيين الدور", isError = true) }
                    }
                },
                onLoadUserRestrictions = { targetUid, callback ->
                    scope.launch { callback(moderationRepo.fetchUserRestrictions(targetUid)) }
                },
                onSaveUserRestrictions = { targetUid, r ->
                    scope.launch {
                        moderationRepo.setUserRestrictions(targetUid, r)
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل حفظ التقييدات", isError = true) }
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
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "تعذر تصدير البيانات", isError = true) }
                    }
                },
                onDeleteUser = { u ->
                    scope.launch {
                        moderationRepo.deleteUserAccount(u.uid)
                            .onSuccess { loadUsers(true) }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "تعذر حذف المستخدم", isError = true) }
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
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل الحظر", isError = true) }
                    }
                },
                onUnbanReporter = { r ->
                    scope.launch {
                        moderationRepo.setUserFlag(r.from, "isBanned", false, "unban_from_report")
                            .onSuccess { loadReports() }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل فك الحظر", isError = true) }
                    }
                },
                onMuteTarget = { r ->
                    scope.launch {
                        moderationRepo.setUserFlag(r.against, "isMuted", true, "mute_from_report")
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل الكتم", isError = true) }
                    }
                },
                onDeleteTarget = { r ->
                    scope.launch {
                        moderationRepo.deleteUserAccount(r.against)
                            .onSuccess { loadReports() }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل الحذف", isError = true) }
                    }
                },
                onResolve = { r ->
                    scope.launch {
                        moderationRepo.resolveReport(r.id, "resolved")
                            .onSuccess { loadReports() }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل تحديث البلاغ", isError = true) }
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
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "تعذر قراءة الرسائل", isError = true) }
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
                            }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل حذف الرسالة", isError = true) }
                    }
                },
                onPinMessage = { roomId, msg ->
                    scope.launch {
                        moderationRepo.pinMessageAsAdmin(roomId, msg.id, msg.text)
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل تثبيت الرسالة", isError = true) }
                    }
                },
                onDeleteRoom = { roomId ->
                    scope.launch {
                        moderationRepo.deleteRoomAsAdmin(roomId)
                            .onSuccess {
                                selectedRoom = null
                                loadChatsAndStatuses()
                            }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل حذف المحادثة", isError = true) }
                    }
                },
                onDeleteStatus = { statusId ->
                    scope.launch {
                        moderationRepo.deleteStatusAsAdmin(statusId)
                            .onSuccess { statuses = statuses.filterNot { it.id == statusId } }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل حذف الحالة", isError = true) }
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
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "تعذر قراءة الخزنة", isError = true) }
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
                            .onSuccess { selectedVaultItems = selectedVaultItems.filterNot { it.id == itemId } }
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل حذف العنصر", isError = true) }
                    }
                }
            )

            AdminTab.FEATURES -> AdminFeatureLocksTab(
                config = featuresConfig,
                onToggleFeature = { feature: AppFeature, enabled: Boolean ->
                    scope.launch {
                        adminRepo.updateGlobalFeatures(featuresConfig.withFeature(feature, enabled))
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل تحديث الميزة", isError = true) }
                    }
                }
            )

            AdminTab.LIMITS -> AdminLimitsTab(
                stats = statsConfig,
                limits = limitsConfig,
                onSaveMaxUsers = { max ->
                    scope.launch {
                        adminRepo.updateMaxUsers(max)
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل حفظ الحد", isError = true) }
                    }
                },
                onSaveLimits = { updated ->
                    scope.launch {
                        adminRepo.updateLimitsConfig(updated)
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل حفظ الحدود", isError = true) }
                    }
                }
            )

            AdminTab.NOTIFICATIONS -> AdminBroadcastTab(
                onSendNotification = { target, title, body, link ->
                    scope.launch {
                        adminRepo.sendAdminNotification(target, title, body, link)
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل إرسال الإشعار", isError = true) }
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
                            .onFailure { AdiTopBanner.show(it.localizedMessage ?: "فشل تحديث الثيم", isError = true) }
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
