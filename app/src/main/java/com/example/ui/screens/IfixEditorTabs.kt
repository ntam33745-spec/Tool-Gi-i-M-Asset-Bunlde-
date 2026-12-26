package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.IfixBase64Helper
import com.example.engine.IfixDocument
import com.example.engine.IfixFixMethodDoc
import com.example.engine.IfixStringKind
import com.example.engine.UnityBundleParser
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalHyperLockColors

@Composable
internal fun IfixHeaderTab(
    doc: IfixDocument,
    encodedByteSize: Int,
    onUpdateDoc: (IfixDocument) -> Unit,
    onExportStandaloneBytes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    var bridge by remember(doc.interfaceBridgeType) { mutableStateOf(doc.interfaceBridgeType) }
    var wrappers by remember(doc.wrappersManagerType) { mutableStateOf(doc.wrappersManagerType) }
    var tag by remember(doc.assemblyTag) { mutableStateOf(doc.assemblyTag) }
    var newClassText by remember(doc.newClassCount) { mutableStateOf(doc.newClassCount.toString()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "stats") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = "MAGIC ${doc.magicHex}",
                            containerColor = ext.verifiedContainer,
                            contentColor = ext.verified
                        )
                        Text(
                            text = UnityBundleParser.formatBytes(encodedByteSize.toLong()),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMiniCard("Hook", "${doc.fixMethods.size}", Modifier.weight(1f))
                        StatMiniCard("VM Method", "${doc.vmMethods.size}", Modifier.weight(1f))
                        StatMiniCard("Chuỗi", "${doc.internStrings.size}", Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatMiniCard("Types", "${doc.externTypes.size}", Modifier.weight(1f))
                        StatMiniCard("Methods", "${doc.externMethods.size}", Modifier.weight(1f))
                        StatMiniCard("Fields", "${doc.fields.size}", Modifier.weight(1f))
                    }

                    FilledTonalButton(
                        onClick = onExportStandaloneBytes,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ifix_export_bytes_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Xuất tệp IFix (.bytes)")
                    }
                }
            }
        }

        item(key = "metadata_form") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Header & Cầu nối (Bridge)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    OutlinedTextField(
                        value = bridge,
                        onValueChange = {
                            bridge = it
                            onUpdateDoc(doc.copy(interfaceBridgeType = it))
                        },
                        label = { Text("interfaceBridgeType") },
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = wrappers,
                        onValueChange = {
                            wrappers = it
                            onUpdateDoc(doc.copy(wrappersManagerType = it))
                        },
                        label = { Text("wrappersManagerType") },
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = tag,
                        onValueChange = {
                            tag = it
                            onUpdateDoc(doc.copy(assemblyTag = it))
                        },
                        label = { Text("assemblyTag") },
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newClassText,
                            onValueChange = { value ->
                                newClassText = value.filter { it.isDigit() }
                                val parsed = newClassText.toIntOrNull() ?: 0
                                onUpdateDoc(doc.copy(newClassCount = parsed))
                            },
                            label = { Text("newClassCount") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Bridge Flag", style = MaterialTheme.typography.labelMedium)
                            Switch(
                                checked = doc.hasBridgeFlag,
                                onCheckedChange = { onUpdateDoc(doc.copy(hasBridgeFlag = it)) }
                            )
                        }
                    }
                    if (doc.trailingBytes.isNotEmpty()) {
                        Text(
                            text = "Lưu ý: Giữ nguyên ${doc.trailingBytes.size} byte dư ở cuối tệp.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.warning
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
internal fun IfixHooksTab(
    doc: IfixDocument,
    onUpdateDoc: (IfixDocument) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "hooks_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Danh sách Hook (${doc.fixMethods.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.height(48.dp).testTag("ifix_add_hook_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm hook")
                }
            }
        }

        if (doc.fixMethods.isEmpty()) {
            item(key = "empty_hooks") {
                IfixEmptyNotice("Chưa có hàm hook nào. Nhấn \"Thêm hook\" để tạo.")
            }
        } else {
            itemsIndexed(doc.fixMethods, key = { idx, _ -> "hook_$idx" }) { idx, fm ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { editingIndex = idx },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatusPill(
                            text = "VM#${fm.vmMethodId}",
                            containerColor = ext.verifiedContainer,
                            contentColor = ext.verified
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = fm.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${doc.typeNameAt(fm.declaringTypeIndex)} • ${fm.paramTypeIndices.size} tham số${if (fm.isGeneric) " • generic" else ""}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = ext.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { editingIndex = idx }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Sửa hook", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = {
                            onUpdateDoc(doc.copy(fixMethods = doc.fixMethods.filterIndexed { i, _ -> i != idx }))
                        }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa hook", tint = ext.textMuted)
                        }
                    }
                }
            }
        }
    }

    val editTarget = editingIndex?.let { doc.fixMethods.getOrNull(it) }
    if (showAddDialog || editTarget != null) {
        IfixHookEditDialog(
            doc = doc,
            initial = editTarget ?: IfixFixMethodDoc(
                isGeneric = false,
                declaringTypeIndex = 0.coerceAtMost((doc.externTypes.size - 1).coerceAtLeast(0)),
                name = "NewMethod",
                paramTypeIndices = emptyList(),
                vmMethodId = 0.coerceAtMost((doc.vmMethods.size - 1).coerceAtLeast(0))
            ),
            isNew = editTarget == null,
            onDismiss = {
                showAddDialog = false
                editingIndex = null
            },
            onSave = { updated ->
                val list = doc.fixMethods.toMutableList()
                val idx = editingIndex
                if (idx != null && idx in list.indices) {
                    list[idx] = updated
                } else {
                    list.add(updated)
                }
                onUpdateDoc(doc.copy(fixMethods = list))
                showAddDialog = false
                editingIndex = null
            }
        )
    }
}

@Composable
private fun IfixHookEditDialog(
    doc: IfixDocument,
    initial: IfixFixMethodDoc,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (IfixFixMethodDoc) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var declIdx by remember { mutableStateOf(initial.declaringTypeIndex.toString()) }
    var vmId by remember { mutableStateOf(initial.vmMethodId.toString()) }
    var paramsCsv by remember { mutableStateOf(initial.paramTypeIndices.joinToString(",")) }
    var isGen by remember { mutableStateOf(initial.isGeneric) }
    var genCsv by remember { mutableStateOf(initial.genericArgIndices.joinToString(",")) }

    val parsedDecl = declIdx.toIntOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Thêm Hook mới" else "Sửa Hook") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tên phương thức") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = declIdx,
                    onValueChange = { declIdx = it.filter { ch -> ch.isDigit() } },
                    label = { Text("declaringTypeIndex (0..${(doc.externTypes.size - 1).coerceAtLeast(0)})") },
                    supportingText = { Text(doc.typeNameAt(parsedDecl), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = vmId,
                    onValueChange = { vmId = it.filter { ch -> ch.isDigit() || ch == '-' } },
                    label = { Text("vmMethodId (0..${(doc.vmMethods.size - 1).coerceAtLeast(0)})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = paramsCsv,
                    onValueChange = { paramsCsv = it },
                    label = { Text("paramTypeIndices (VD: 1,4)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isGen, onCheckedChange = { isGen = it })
                    Text("Generic method", style = MaterialTheme.typography.bodyMedium)
                }
                if (isGen) {
                    OutlinedTextField(
                        value = genCsv,
                        onValueChange = { genCsv = it },
                        label = { Text("genericArgIndices (VD: 2)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val params = paramsCsv.split(',').mapNotNull { it.trim().toIntOrNull() }
                    val gens = if (isGen) genCsv.split(',').mapNotNull { it.trim().toIntOrNull() } else emptyList()
                    onSave(
                        IfixFixMethodDoc(
                            isGeneric = isGen,
                            declaringTypeIndex = parsedDecl,
                            name = name.trim(),
                            paramTypeIndices = params,
                            genericArgIndices = gens,
                            vmMethodId = vmId.toIntOrNull() ?: 0
                        )
                    )
                },
                enabled = name.isNotBlank()
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } }
    )
}

private enum class StringFilter(val label: String) {
    ALL("Tất cả"),
    MEDIA("Ảnh"),
    BASE64("Base64"),
    TEXT("Văn bản")
}

@Composable
internal fun IfixStringsTab(
    doc: IfixDocument,
    onUpdateDoc: (IfixDocument) -> Unit,
    onRequestReplaceBase64: (index: Int) -> Unit,
    onExportDecodedPayload: (suggestedName: String, bytes: ByteArray) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(StringFilter.ALL) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val classified by remember(doc.internStrings) {
        derivedStateOf {
            doc.internStrings.mapIndexed { idx, value ->
                Triple(idx, value, IfixBase64Helper.classify(value))
            }
        }
    }

    val filtered by remember(classified, query, filter) {
        derivedStateOf {
            classified.filter { (_, value, kind) ->
                val matchFilter = when (filter) {
                    StringFilter.ALL -> true
                    StringFilter.MEDIA -> kind == IfixStringKind.PNG || kind == IfixStringKind.JPEG || kind == IfixStringKind.WEBP
                    StringFilter.BASE64 -> kind == IfixStringKind.BASE64_BIN || kind == IfixStringKind.PNG || kind == IfixStringKind.JPEG || kind == IfixStringKind.WEBP
                    StringFilter.TEXT -> kind == IfixStringKind.TEXT || kind == IfixStringKind.URL
                }
                val matchQuery = query.isBlank() || value.contains(query, ignoreCase = true)
                matchFilter && matchQuery
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Tìm chuỗi…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Xóa tìm kiếm")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.height(48.dp).testTag("ifix_add_string_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm")
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StringFilter.entries.forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label, maxLines = 1) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (filtered.isEmpty()) {
                item(key = "empty_strs") { IfixEmptyNotice("Không có chuỗi phù hợp.") }
            } else {
                itemsIndexed(filtered, key = { _, item -> "str_${item.first}" }) { _, (idx, value, kind) ->
                    val badgeBg = when (kind) {
                        IfixStringKind.PNG, IfixStringKind.JPEG, IfixStringKind.WEBP -> ext.warningContainer
                        IfixStringKind.BASE64_BIN -> MaterialTheme.colorScheme.secondaryContainer
                        IfixStringKind.URL -> MaterialTheme.colorScheme.primaryContainer
                        IfixStringKind.TEXT -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                    val badgeFg = when (kind) {
                        IfixStringKind.PNG, IfixStringKind.JPEG, IfixStringKind.WEBP -> ext.warning
                        IfixStringKind.BASE64_BIN -> MaterialTheme.colorScheme.secondary
                        IfixStringKind.URL -> MaterialTheme.colorScheme.primary
                        IfixStringKind.TEXT -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { editingIndex = idx },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StatusPill(text = kind.badge, containerColor = badgeBg, contentColor = badgeFg)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = value.take(120),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "#$idx • ${UnityBundleParser.formatBytes(value.toByteArray(Charsets.UTF_8).size.toLong())}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = ext.textMuted
                                )
                            }
                            if (kind == IfixStringKind.PNG || kind == IfixStringKind.JPEG || kind == IfixStringKind.WEBP) {
                                Icon(Icons.Rounded.Image, contentDescription = "Ảnh Base64", tint = ext.warning, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var newStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Thêm chuỗi mới") },
            text = {
                OutlinedTextField(
                    value = newStr,
                    onValueChange = { newStr = it },
                    label = { Text("Nội dung chuỗi (#${doc.internStrings.size})") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateDoc(doc.copy(internStrings = doc.internStrings + newStr))
                    showAddDialog = false
                }) { Text("Thêm") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Hủy") } }
        )
    }

    val editIdx = editingIndex
    if (editIdx != null && editIdx in doc.internStrings.indices) {
        val currentValue = doc.internStrings[editIdx]
        val kind = remember(currentValue) { IfixBase64Helper.classify(currentValue) }
        val isMedia = kind == IfixStringKind.PNG || kind == IfixStringKind.JPEG || kind == IfixStringKind.WEBP
        val isBase64 = isMedia || kind == IfixStringKind.BASE64_BIN
        var showRawBase64 by remember(editIdx) { mutableStateOf(!isMedia && currentValue.length <= 8192) }
        var draft by remember(editIdx, currentValue) { mutableStateOf(if (currentValue.length <= 32768) currentValue else "") }

        val previewBitmap: Bitmap? = remember(currentValue, isMedia) {
            if (!isMedia) null
            else IfixBase64Helper.decodeBase64(currentValue)?.let { decodeSampledBitmap(it, 512) }
        }

        AlertDialog(
            onDismissRequest = { editingIndex = null },
            title = { Text("Chuỗi #$editIdx (${kind.badge})") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (previewBitmap != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = "Xem trước ảnh nhúng",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(8.dp)
                            )
                        }
                    }

                    if (isBase64) {
                        val decodedBytes = remember(currentValue) { IfixBase64Helper.decodeBase64(currentValue) }
                        Text(
                            text = "Base64: ${UnityBundleParser.formatBytes(currentValue.length.toLong())} → Giải mã: ${UnityBundleParser.formatBytes((decodedBytes?.size ?: 0).toLong())}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    editingIndex = null
                                    onRequestReplaceBase64(editIdx)
                                },
                                modifier = Modifier.weight(1f).height(48.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Thay tệp", maxLines = 1)
                            }
                            if (decodedBytes != null) {
                                OutlinedButton(
                                    onClick = {
                                        val extName = IfixBase64Helper.extensionForKind(kind)
                                        onExportDecodedPayload("ifix_str_${editIdx}.$extName", decodedBytes)
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Xuất tệp", maxLines = 1)
                                }
                            }
                        }
                        TextButton(onClick = { showRawBase64 = !showRawBase64 }) {
                            Text(if (showRawBase64) "Ẩn chuỗi Base64 thô" else "Sửa chuỗi thô (nếu <= 32 KB)")
                        }
                    }

                    if (showRawBase64 && currentValue.length <= 32768) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            label = { Text("Giá trị UTF-8 (${draft.toByteArray(Charsets.UTF_8).size} B)") },
                            minLines = 3,
                            maxLines = 8,
                            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (currentValue.length > 32768) {
                        Text(
                            text = "Chuỗi quá lớn (${UnityBundleParser.formatBytes(currentValue.length.toLong())}) để sửa văn bản trực tiếp — hãy dùng nút \"Thay tệp\" hoặc \"Xuất tệp\" ở trên.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                if (showRawBase64 && currentValue.length <= 32768) {
                    Button(onClick = {
                        val updated = doc.internStrings.toMutableList()
                        updated[editIdx] = draft
                        onUpdateDoc(doc.copy(internStrings = updated))
                        editingIndex = null
                    }) { Text("Lưu") }
                } else {
                    TextButton(onClick = { editingIndex = null }) { Text("Đóng") }
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        val updated = doc.internStrings.toMutableList()
                        updated.removeAt(editIdx)
                        onUpdateDoc(doc.copy(internStrings = updated))
                        editingIndex = null
                    }) { Text("Xóa", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { editingIndex = null }) { Text("Hủy") }
                }
            }
        )
    }
}

internal fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    } catch (_: Exception) {
        null
    }
}

@Composable
internal fun IfixEmptyNotice(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }
}
