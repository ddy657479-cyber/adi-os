package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PersonalTask
import com.example.data.TaskPriority
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.components.AdiModuleTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.FocusTimerState

@Composable
fun PersonalSpaceScreen(
    tasks: List<PersonalTask>,
    timerState: FocusTimerState,
    onSelectDuration: (Int) -> Unit,
    onToggleTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onAddTask: (String, String, TaskPriority) -> Unit,
    onToggleTask: (PersonalTask) -> Unit,
    onDeleteTask: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var showAddDialog by remember { mutableStateOf(false) }
    var filterMode by remember { mutableStateOf("ALL") }

    val filteredTasks = remember(tasks, filterMode) {
        when (filterMode) {
            "ACTIVE" -> tasks.filter { !it.done }
            "DONE" -> tasks.filter { it.done }
            else -> tasks
        }
    }

    val mins = timerState.remainingSeconds / 60
    val secs = timerState.remainingSeconds % 60
    val formattedTime = "%02d:%02d".format(mins, secs)
    val sweep = if (timerState.totalSeconds > 0) {
        (timerState.remainingSeconds.toFloat() / timerState.totalSeconds.toFloat()) * 360f
    } else 0f

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = "المساحة الشخصية",
            codeEn = "PERSONAL SPACE",
            onBack = onBack,
            trailing = {
                IconButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("add_task_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "إضافة مهمة جديدة",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Focus Timer Card
            item {
                val primary = MaterialTheme.colorScheme.primary
                val track = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                AdiGlassCard(
                    accentBorder = primary.copy(alpha = 0.5f),
                    contentPadding = 18.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "جلسة التركيز العميق",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "مؤقت حقيقي مخصص للإنجاز الهادئ",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AdiBadgePill(
                            text = if (timerState.running) "نشط" else "جاهز",
                            color = if (timerState.running) primary else MaterialTheme.colorScheme.secondary
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(144.dp)) {
                            drawArc(
                                color = track,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 12f, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = primary,
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = Stroke(width = 12f, cap = StrokeCap.Round)
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = formattedTime,
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        listOf(15, 25, 45).forEach { minutes ->
                            FilterChip(
                                selected = timerState.totalSeconds == minutes * 60,
                                onClick = { onSelectDuration(minutes) },
                                label = { Text("$minutes د") },
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AdiGlowButton(
                            text = if (timerState.running) "إيقاف مؤقت" else "بدء الجلسة",
                            icon = if (timerState.running) Icons.Default.Pause else Icons.Default.PlayArrow,
                            onClick = onToggleTimer,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("focus_timer_toggle")
                        )
                        AdiGlowButton(
                            text = "إعادة",
                            icon = Icons.Default.Refresh,
                            secondaryStyle = true,
                            onClick = onResetTimer,
                            modifier = Modifier.testTag("focus_timer_reset")
                        )
                    }
                }
            }

            // Task filter bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "قائمة مهامك (${tasks.count { !it.done }} متبقية)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filterMode == "ALL",
                        onClick = { filterMode = "ALL" },
                        label = { Text("الكل") }
                    )
                    FilterChip(
                        selected = filterMode == "ACTIVE",
                        onClick = { filterMode = "ACTIVE" },
                        label = { Text("نشطة") }
                    )
                    FilterChip(
                        selected = filterMode == "DONE",
                        onClick = { filterMode = "DONE" },
                        label = { Text("منجزة") }
                    )
                }
            }

            if (filteredTasks.isEmpty()) {
                item {
                    AdiEmptyState(
                        icon = Icons.Default.TaskAlt,
                        title = "مساحتك جاهزة لإنجازاتك",
                        subtitle = "اضغط على زر + بالأعلى لإضافة مهمة محفوظة في حسابك السحابي."
                    )
                }
            } else {
                items(filteredTasks, key = { it.id }) { task ->
                    val priority = TaskPriority.fromRaw(task.priority)
                    val pColor = when (priority) {
                        TaskPriority.HIGH -> MaterialTheme.colorScheme.error
                        TaskPriority.MEDIUM -> MaterialTheme.colorScheme.secondary
                        TaskPriority.LOW -> MaterialTheme.colorScheme.primary
                    }
                    AdiGlassCard(
                        accentBorder = if (task.done) MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        else pColor.copy(alpha = 0.45f),
                        contentPadding = 12.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onToggleTask(task) },
                                modifier = Modifier.testTag("toggle_task_${task.id}")
                            ) {
                                Icon(
                                    imageVector = if (task.done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                    contentDescription = if (task.done) "إلغاء الإنجاز" else "تحديد كمنجزة",
                                    tint = if (task.done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                )
                                if (task.notes.isNotBlank()) {
                                    Text(
                                        text = task.notes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                AdiBadgePill(priority.labelAr, pColor)
                            }
                            IconButton(
                                onClick = { onDeleteTask(task.id) },
                                modifier = Modifier.testTag("delete_task_${task.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "حذف المهمة",
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("مهمة شخصية جديدة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(120) },
                        label = { Text("عنوان المهمة") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_title_input")
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it.take(400) },
                        label = { Text("تفاصيل اختيارية") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("الأولوية", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TaskPriority.entries.forEach { p ->
                            FilterChip(
                                selected = priority == p,
                                onClick = { priority = p },
                                label = { Text(p.labelAr) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (title.isNotBlank()) {
                            onAddTask(title, notes, priority)
                            showAddDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_task")
                ) {
                    Text("حفظ", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("إلغاء")
                }
            }
        )
    }
}
