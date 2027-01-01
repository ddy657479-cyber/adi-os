package com.example.ui.screens.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.AdiTimeFormatter
import com.example.data.AdminReport
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiGlassCard
import java.util.Date

@Composable
fun AdminReportsTab(
    reports: List<AdminReport>,
    loading: Boolean,
    onRefresh: () -> Unit,
    onBanTarget: (AdminReport) -> Unit,
    onUnbanReporter: (AdminReport) -> Unit,
    onMuteTarget: (AdminReport) -> Unit,
    onDeleteTarget: (AdminReport) -> Unit,
    onResolve: (AdminReport) -> Unit
) {
    var showResolved by remember { mutableStateOf(false) }
    val filtered = remember(reports, showResolved) {
        reports.filter { if (showResolved) !it.isPending else it.isPending }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !showResolved,
                onClick = { showResolved = false },
                label = { Text("معلقة (${reports.count { it.isPending }})") }
            )
            FilterChip(
                selected = showResolved,
                onClick = { showResolved = true },
                label = { Text("محلولة (${reports.count { !it.isPending }})") }
            )
            Box(modifier = Modifier.weight(1f))
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, contentDescription = "تحديث البلاغات")
            }
        }

        if (loading && reports.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (showResolved) "لا توجد بلاغات محلولة." else "لا توجد بلاغات معلقة حالياً.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { report ->
                    AdiGlassCard(
                        accentBorder = if (report.fromBanned) MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                        contentPadding = 12.dp
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AdiBadgePill(report.reason, MaterialTheme.colorScheme.error)
                                    if (report.fromBanned) {
                                        AdiBadgePill("محظور", MaterialTheme.colorScheme.error)
                                    }
                                    AdiBadgePill(
                                        if (report.isPending) "معلق" else "محلول",
                                        if (report.isPending) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (report.timestamp > 0L) {
                                    Text(
                                        text = AdiTimeFormatter.formatDateTime12h(Date(report.timestamp)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Text(
                                text = "المُبلِّغ: ${report.fromName.ifBlank { report.from }}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "المُبلَّغ ضده: ${report.againstName.ifBlank { report.against }}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.error
                            )
                            if (report.details.isNotBlank()) {
                                Text(
                                    text = report.details,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            if (report.messagePreview.isNotBlank()) {
                                Text(
                                    text = "الرسالة: \"${report.messagePreview}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (report.imageUrl.isNotBlank()) {
                                AsyncImage(
                                    model = report.imageUrl,
                                    contentDescription = "لقطة شاشة البلاغ",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (report.fromBanned) {
                                    CompactAdminChip(
                                        label = "فك الحظر",
                                        icon = Icons.Rounded.LockOpen,
                                        tint = MaterialTheme.colorScheme.primary,
                                        onClick = { onUnbanReporter(report) }
                                    )
                                }
                                if (report.against.isNotBlank()) {
                                    CompactAdminChip(
                                        label = "حظر",
                                        icon = Icons.Rounded.Block,
                                        tint = MaterialTheme.colorScheme.error,
                                        onClick = { onBanTarget(report) }
                                    )
                                    CompactAdminChip(
                                        label = "كتم",
                                        icon = Icons.Rounded.VolumeOff,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        onClick = { onMuteTarget(report) }
                                    )
                                    CompactAdminChip(
                                        label = "حذف",
                                        icon = Icons.Rounded.Delete,
                                        tint = MaterialTheme.colorScheme.error,
                                        onClick = { onDeleteTarget(report) }
                                    )
                                }
                                if (report.isPending) {
                                    CompactAdminChip(
                                        label = "تجاهل/حل",
                                        icon = Icons.Rounded.CheckCircle,
                                        tint = MaterialTheme.colorScheme.primary,
                                        onClick = { onResolve(report) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
