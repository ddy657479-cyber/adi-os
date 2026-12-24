package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.VaultCategory
import com.example.data.VaultItem
import com.example.ui.components.AdiBadgePill
import com.example.ui.components.AdiEmptyState
import com.example.ui.components.AdiGlassCard
import com.example.ui.components.AdiModuleTopBar

@Composable
fun DigitalVaultScreen(
    items: List<VaultItem>,
    onSaveItem: (String?, String, VaultCategory, String, String, Boolean) -> Unit,
    onTogglePin: (VaultItem) -> Unit,
    onDeleteItem: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<VaultCategory?>(null) }
    var editingItem by remember { mutableStateOf<VaultItem?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var prefillUri by remember { mutableStateOf("") }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            prefillUri = uri.toString()
            editingItem = null
            showEditor = true
        }
    }

    val filtered = remember(items, query, selectedCategory) {
        items.filter { item ->
            val catMatch = selectedCategory == null || item.category == selectedCategory?.name
            val q = query.trim().lowercase()
            val textMatch = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.content.lowercase().contains(q) ||
                item.tag.lowercase().contains(q)
            catMatch && textMatch
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AdiModuleTopBar(
            titleAr = "الخزنة الرقمية",
            codeEn = "DIGITAL VAULT",
            onBack = onBack,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { docPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("vault_attach_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AttachFile,
                            contentDescription = "إرفاق مرجع ملف",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(
                        onClick = {
                            editingItem = null
                            prefillUri = ""
                            showEditor = true
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("vault_add_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "إضافة عنصر إلى الخزنة",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("ابحث في الملاحظات، الروابط، المقتطفات...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_search_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("الكل (${items.size})") }
                    )
                    VaultCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat.labelAr) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    AdiEmptyState(
                        icon = Icons.Default.FolderSpecial,
                        title = "خزنتك الرقمية فارغة",
                        subtitle = "احفظ ملاحظاتك الخاصة وروابطك ومراجع الملفات في مساحة معزولة تماماً لحسابك."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { item ->
                    val cat = VaultCategory.fromRaw(item.category)
                    val accent = when (cat) {
                        VaultCategory.NOTE -> MaterialTheme.colorScheme.primary
                        VaultCategory.LINK -> MaterialTheme.colorScheme.secondary
                        VaultCategory.FILE_REF -> MaterialTheme.colorScheme.tertiary
                        VaultCategory.SNIPPET -> MaterialTheme.colorScheme.primary
                    }
                    val icon = when (cat) {
                        VaultCategory.NOTE -> Icons.Default.Description
                        VaultCategory.LINK -> Icons.Default.Link
                        VaultCategory.FILE_REF -> Icons.Default.AttachFile
                        VaultCategory.SNIPPET -> Icons.Default.Code
                    }

                    AdiGlassCard(
                        accentBorder = if (item.pinned) MaterialTheme.colorScheme.primary else accent.copy(alpha = 0.4f),
                        contentPadding = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            AdiBadgePill(cat.labelAr, accent)
                        }

                        if (item.content.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = item.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (item.tag.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            AdiBadgePill("#${item.tag}", MaterialTheme.colorScheme.secondary)
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            if (cat == VaultCategory.LINK && item.content.startsWith("http")) {
                                IconButton(
                                    onClick = {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.content.trim())))
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "تعذر فتح الرابط.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = "فتح الرابط", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(item.content.ifBlank { item.title }))
                                    Toast.makeText(context, "تم النسخ إلى الحافظة", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "نسخ المحتوى", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onTogglePin(item) }) {
                                Icon(
                                    imageVector = if (item.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = if (item.pinned) "إلغاء التثبيت" else "تثبيت العنصر",
                                    tint = if (item.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingItem = item
                                    prefillUri = ""
                                    showEditor = true
                                }
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "تعديل", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDeleteItem(item.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        val current = editingItem
        var title by remember(current, prefillUri) {
            mutableStateOf(current?.title ?: if (prefillUri.isNotBlank()) "مرجع ملف" else "")
        }
        var content by remember(current, prefillUri) {
            mutableStateOf(current?.content ?: prefillUri)
        }
        var tag by remember(current) { mutableStateOf(current?.tag ?: "") }
        var category by remember(current, prefillUri) {
            mutableStateOf(
                when {
                    current != null -> VaultCategory.fromRaw(current.category)
                    prefillUri.isNotBlank() -> VaultCategory.FILE_REF
                    else -> VaultCategory.NOTE
                }
            )
        }

        AlertDialog(
            onDismissRequest = { showEditor = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(if (current == null) "إضافة إلى الخزنة" else "تعديل العنصر") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(120) },
                        label = { Text("العنوان") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VaultCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.labelAr) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it.take(4000) },
                        label = { Text("المحتوى أو الرابط") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = tag,
                        onValueChange = { tag = it.take(40) },
                        label = { Text("وسم اختياري") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (current == null) {
                        OutlinedButton(
                            onClick = { docPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("اختيار ملف من الجهاز")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (title.isNotBlank()) {
                            onSaveItem(current?.id, title, category, content, tag, current?.pinned ?: false)
                            showEditor = false
                        }
                    }
                ) {
                    Text("حفظ", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("إلغاء") }
            }
        )
    }
}
