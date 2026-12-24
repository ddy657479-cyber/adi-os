package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.AdiCipherEngine
import com.example.core.CipherAlgorithm
import com.example.data.ExperimentType
import com.example.data.SecretLog
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiGlowButton
import com.example.ui.components.AdiModuleTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.AiPanelState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SecretLabScreen(
    oracleState: AiPanelState,
    logs: List<SecretLog>,
    motionReduced: Boolean,
    onAskOracle: (String) -> Unit,
    onRecordExperiment: (String, String, ExperimentType) -> Unit,
    onDeleteLog: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var activeTab by remember { mutableStateOf(ExperimentType.CIPHER) }

    // Cipher state
    var cipherInput by remember { mutableStateOf("") }
    var selectedAlgo by remember { mutableStateOf(CipherAlgorithm.SHA256) }
    var caesarShift by remember { mutableFloatStateOf(3f) }
    var cipherOutput by remember { mutableStateOf("") }

    // Oracle state
    var oraclePrompt by remember { mutableStateOf("") }

    // Radar state
    var lastPulseLabel by remember { mutableStateOf("المس الرادار لإرسال نبضة إحداثيات") }
    var pulsePoint by remember { mutableStateOf<Offset?>(null) }
    var pulseCount by remember { mutableStateOf(0) }
    var lastFrequencyHz by remember { mutableStateOf(0) }

    // Log filter state
    var logFilter by remember { mutableStateOf<ExperimentType?>(null) }
    val filteredLogs = remember(logs, logFilter) {
        if (logFilter == null) logs
        else logs.filter { ExperimentType.fromRaw(it.experimentType) == logFilter }
    }

    val previewArt = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_adi_secret)
    } else null

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = "المختبر السري",
            codeEn = "SECRET LAB",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
                ) {
                    AsyncImage(
                        model = R.drawable.img_adi_secret,
                        contentDescription = "صورة المختبر السري",
                        placeholder = previewArt,
                        error = previewArt,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.88f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                    ) {
                        AdiBadgePill("وحدة تجارب تفاعلية", MaterialTheme.colorScheme.secondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "تشفير · تحليل الأوراكل · نبضات الرادار",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            // Tab selector
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeTab == ExperimentType.CIPHER,
                        onClick = { activeTab = ExperimentType.CIPHER },
                        leadingIcon = { Icon(Icons.Default.EnhancedEncryption, null, Modifier.size(16.dp)) },
                        label = { Text("التشفير") },
                        modifier = Modifier.testTag("secret_tab_cipher")
                    )
                    FilterChip(
                        selected = activeTab == ExperimentType.ORACLE,
                        onClick = { activeTab = ExperimentType.ORACLE },
                        leadingIcon = { Icon(Icons.Default.Psychology, null, Modifier.size(16.dp)) },
                        label = { Text("الأوراكل") },
                        modifier = Modifier.testTag("secret_tab_oracle")
                    )
                    FilterChip(
                        selected = activeTab == ExperimentType.SIGNAL,
                        onClick = { activeTab = ExperimentType.SIGNAL },
                        leadingIcon = { Icon(Icons.Default.Radar, null, Modifier.size(16.dp)) },
                        label = { Text("الرادار") },
                        modifier = Modifier.testTag("secret_tab_signal")
                    )
                }
            }

            when (activeTab) {
                ExperimentType.CIPHER -> {
                    item {
                        AdiGlassCard(
                            accentBorder = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            contentPadding = 16.dp
                        ) {
                            Text("أداة التشفير والبصمة الرقمية", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CipherAlgorithm.entries.forEach { algo ->
                                    FilterChip(
                                        selected = selectedAlgo == algo,
                                        onClick = { selectedAlgo = algo },
                                        label = { Text(algo.labelAr) }
                                    )
                                }
                            }
                            if (selectedAlgo == CipherAlgorithm.CAESAR) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "مقدار الإزاحة: ${caesarShift.toInt()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Slider(
                                    value = caesarShift,
                                    onValueChange = { caesarShift = it },
                                    valueRange = 1f..25f
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = cipherInput,
                                onValueChange = { cipherInput = it.take(500) },
                                label = { Text("أدخل النص للمعالجة") },
                                minLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cipher_input")
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            AdiGlowButton(
                                text = "تنفيذ العملية",
                                icon = Icons.Default.EnhancedEncryption,
                                onClick = {
                                    cipherOutput = AdiCipherEngine.transform(cipherInput, selectedAlgo, caesarShift.toInt())
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cipher_run_button")
                            )
                            if (cipherOutput.isNotBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                        .padding(12.dp)
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = cipherOutput,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AdiGlowButton(
                                        text = "نسخ",
                                        icon = Icons.Default.ContentCopy,
                                        secondaryStyle = true,
                                        onClick = {
                                            clipboard.setText(AnnotatedString(cipherOutput))
                                            Toast.makeText(context, "تم نسخ النتيجة", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdiGlowButton(
                                        text = "حفظ بالسجل",
                                        icon = Icons.Default.Save,
                                        secondaryStyle = true,
                                        onClick = {
                                            onRecordExperiment(
                                                "${selectedAlgo.labelAr}: ${cipherInput.take(60)}",
                                                cipherOutput,
                                                ExperimentType.CIPHER
                                            )
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                ExperimentType.ORACLE -> {
                    item {
                        AdiGlassCard(
                            accentBorder = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
                            contentPadding = 16.dp
                        ) {
                            Text("أوراكل المختبر السري (Gemini)", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "اطرح لغزاً أو فرضية أو سؤالاً استراتيجياً لتتلقى تحليلاً عميقاً يُحفظ تلقائياً في السجل.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            val quickOraclePrompts = remember {
                                listOf(
                                    "حلّل مفارقة الذكاء والإبداع البشري",
                                    "اقترح 3 فرضيات لتطوير ADI OS",
                                    "استراتيجية تركيز عميق في 15 دقيقة"
                                )
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                quickOraclePrompts.forEach { preset ->
                                    FilterChip(
                                        selected = oraclePrompt == preset,
                                        onClick = { oraclePrompt = preset },
                                        label = { Text(preset) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = oraclePrompt,
                                onValueChange = { oraclePrompt = it.take(200) },
                                label = { Text("سؤال أو أمر تحليلي...") },
                                minLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("oracle_input")
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            AdiGlowButton(
                                text = "استشارة الأوراكل",
                                icon = Icons.Default.Psychology,
                                loading = oracleState is AiPanelState.Loading,
                                onClick = { onAskOracle(oraclePrompt) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("oracle_ask_button")
                            )
                            if (oracleState !is AiPanelState.Idle) {
                                Spacer(modifier = Modifier.height(12.dp))
                                when (oracleState) {
                                    AiPanelState.Loading -> {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                            Text("جاري فك الشيفرة الفكرية...", style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                    is AiPanelState.Streaming -> Text(oracleState.text, style = MaterialTheme.typography.bodyLarge)
                                    is AiPanelState.Success -> Text(oracleState.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.tertiary)
                                    is AiPanelState.Error -> Text(oracleState.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                                    AiPanelState.Idle -> Unit
                                }
                            }
                        }
                    }
                }

                ExperimentType.SIGNAL -> {
                    item {
                        val primary = MaterialTheme.colorScheme.primary
                        val secondary = MaterialTheme.colorScheme.secondary
                        val sweepAngle = if (motionReduced) {
                            45f
                        } else {
                            val infinite = rememberInfiniteTransition(label = "radar")
                            val anim by infinite.animateFloat(
                                initialValue = 0f,
                                targetValue = 360f,
                                animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
                                label = "radar_sweep"
                            )
                            anim
                        }

                        AdiGlassCard(
                            accentBorder = primary.copy(alpha = 0.5f),
                            contentPadding = 16.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("رادار الإشارات التفاعلي", style = MaterialTheme.typography.titleMedium)
                                AdiBadgePill("نبضات: $pulseCount", secondary)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(lastPulseLabel, style = MaterialTheme.typography.bodyMedium, color = primary)
                            if (lastFrequencyHz > 0) {
                                Spacer(modifier = Modifier.height(2.dp))
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = "RESONANCE: ${lastFrequencyHz} Hz · ACTIVE ECHO",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = secondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            val echoPhase = if (motionReduced) {
                                0.5f
                            } else {
                                val echoInf = rememberInfiniteTransition(label = "echo")
                                val anim by echoInf.animateFloat(
                                    initialValue = 0f,
                                    targetValue = 1f,
                                    animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
                                    label = "echo_phase"
                                )
                                anim
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                    .pointerInput(Unit) {
                                        detectTapGestures { offset ->
                                            pulsePoint = offset
                                            pulseCount += 1
                                            val nx = ((offset.x / size.width) * 100).toInt()
                                            val ny = ((offset.y / size.height) * 100).toInt()
                                            val freq = 140 + nx * 3 + ny * 2
                                            lastFrequencyHz = freq
                                            val msg = "نبضة عند الإحداثيات ($nx, $ny) · تردد ${freq}Hz"
                                            lastPulseLabel = msg
                                            onRecordExperiment(
                                                "SIGNAL ($nx,$ny)",
                                                "تم رصد تفاعل رادار عند X=$nx% Y=$ny% بتردد رنين ${freq}Hz",
                                                ExperimentType.SIGNAL
                                            )
                                        }
                                    }
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val c = Offset(size.width / 2f, size.height / 2f)
                                    val maxR = size.minDimension * 0.44f
                                    listOf(0.33f, 0.66f, 1.0f).forEach { factor ->
                                        drawCircle(
                                            color = primary.copy(alpha = 0.25f),
                                            radius = maxR * factor,
                                            center = c,
                                            style = Stroke(width = 1.5f)
                                        )
                                    }
                                    drawLine(primary.copy(alpha = 0.16f), Offset(c.x - maxR, c.y), Offset(c.x + maxR, c.y), 1f)
                                    drawLine(primary.copy(alpha = 0.16f), Offset(c.x, c.y - maxR), Offset(c.x, c.y + maxR), 1f)

                                    val rad = sweepAngle * (PI / 180.0)
                                    val end = Offset(
                                        c.x + maxR * cos(rad).toFloat(),
                                        c.y + maxR * sin(rad).toFloat()
                                    )
                                    drawLine(
                                        brush = Brush.linearGradient(listOf(primary.copy(alpha = 0.1f), primary), c, end),
                                        start = c,
                                        end = end,
                                        strokeWidth = 3f
                                    )

                                    pulsePoint?.let { pt ->
                                        drawCircle(
                                            color = secondary.copy(alpha = (1f - echoPhase) * 0.65f),
                                            radius = 12f + echoPhase * 52f,
                                            center = pt,
                                            style = Stroke(width = 2.5f)
                                        )
                                        drawCircle(secondary.copy(alpha = 0.35f), radius = 24f, center = pt)
                                        drawCircle(primary, radius = 8f, center = pt)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Immutable Experiment Log + Filters
            item {
                Text(
                    text = "سجل التجارب المحفوظ (${filteredLogs.size}/${logs.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (logs.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = logFilter == null,
                            onClick = { logFilter = null },
                            label = { Text("الكل (${logs.size})") }
                        )
                        ExperimentType.entries.forEach { type ->
                            val count = logs.count { ExperimentType.fromRaw(it.experimentType) == type }
                            FilterChip(
                                selected = logFilter == type,
                                onClick = { logFilter = if (logFilter == type) null else type },
                                label = { Text("${type.labelAr} ($count)") }
                            )
                        }
                    }
                }
            }

            if (filteredLogs.isEmpty()) {
                item {
                    AdiEmptyState(
                        icon = Icons.Default.Science,
                        title = if (logs.isEmpty()) "لا توجد تجارب مسجلة" else "لا توجد سجلات مطابقة",
                        subtitle = if (logs.isEmpty()) {
                            "احفظ عمليات التشفير أو أسئلة الأوراكل أو نبضات الرادار لتظهر هنا."
                        } else {
                            "اختر نوعاً آخر لعرض السجلات المحفوظة."
                        }
                    )
                }
            } else {
                items(filteredLogs, key = { it.id }) { log ->
                    val type = ExperimentType.fromRaw(log.experimentType)
                    AdiGlassCard(contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AdiBadgePill(
                                text = type.labelAr,
                                color = if (type == ExperimentType.ORACLE) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            )
                            IconButton(onClick = { onDeleteLog(log.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف السجل", tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                            }
                        }
                        Text(log.command, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(log.response, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
