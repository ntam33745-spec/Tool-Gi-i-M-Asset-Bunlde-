package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.produceState
import com.example.engine.BundleNode
import com.example.engine.ExtractedEntry
import com.example.engine.ExtractedSymbolKind
import com.example.engine.NodeContentType
import com.example.engine.UnityBundleParser
import com.example.ui.AddSymbolMode
import com.example.ui.EditorMode
import com.example.ui.components.AddFunctionOrWordDialog
import com.example.ui.components.EditExtractedEntryDialog
import com.example.ui.components.ExtractedEntryRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalHyperLockColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeEditorScreen(
    node: BundleNode,
    hexBytesPerRow: Int,
    onBack: () -> Unit,
    onCommitBytes: (ByteArray, String) -> Unit,
    onPatchString: (offset: Int, original: String, replacement: String, keepLengthFixed: Boolean, replaceAll: Boolean) -> Unit,
    onAddFunctionOrWord: (name: String, value: String, mode: AddSymbolMode, keepLengthFixed: Boolean) -> Unit,
    onReplaceWithFile: () -> Unit,
    onExportNode: () -> Unit,
    onRenameNode: (String) -> Unit,
    onDeleteNode: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val ext = LocalHyperLockColors.current
    val initialMode = remember(node.id) {
        when (node.contentType) {
            NodeContentType.JSON, NodeContentType.TEXT -> EditorMode.TEXT
            NodeContentType.SERIALIZED, NodeContentType.IFIX -> EditorMode.STRINGS
            else -> EditorMode.HEX
        }
    }

    var mode by remember(node.id) { mutableStateOf(initialMode) }
    val isBinaryNode = remember(node.id, node.data) { !UnityBundleParser.isMostlyPrintableUtf8(node.data) }
    var textDraft by remember(node.id, node.data) { mutableStateOf(node.data.decodeToString()) }
    var hexWorkingBytes by remember(node.id, node.data) { mutableStateOf(node.data.copyOf()) }
    var hexDirty by remember(node.id, node.data) { mutableStateOf(false) }

    var showOverflow by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var jsonValidationMsg by remember { mutableStateOf<String?>(null) }

    val textDirty by remember(textDraft, node.data) {
        derivedStateOf { !textDraft.toByteArray(Charsets.UTF_8).contentEquals(node.data) }
    }
    val hasChanges = when (mode) {
        EditorMode.TEXT -> textDirty
        EditorMode.HEX -> hexDirty
        EditorMode.STRINGS -> false
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = node.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${node.contentType.badge} • ${UnityBundleParser.formatBytes(node.size.toLong())}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (hasChanges || node.isModified) {
                                StatusPill(
                                    text = if (hasChanges) "ĐANG SỬA" else "ĐÃ SỬA",
                                    containerColor = ext.warningContainer,
                                    contentColor = ext.warning
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (mode != EditorMode.STRINGS) {
                        TextButton(
                            onClick = {
                                if (mode == EditorMode.TEXT) {
                                    onCommitBytes(textDraft.toByteArray(Charsets.UTF_8), "Đã lưu chỉnh sửa văn bản")
                                } else {
                                    onCommitBytes(hexWorkingBytes.copyOf(), "Đã lưu chỉnh sửa Hex")
                                    hexDirty = false
                                }
                            },
                            enabled = hasChanges,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("editor_apply_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_apply))
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflow = true },
                            modifier = Modifier.testTag("editor_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options)
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_replace_node)) },
                                leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                                onClick = {
                                    showOverflow = false
                                    onReplaceWithFile()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_export_node)) },
                                leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                onClick = {
                                    showOverflow = false
                                    onExportNode()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_rename)) },
                                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                                onClick = {
                                    showOverflow = false
                                    showRenameDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showOverflow = false
                                    showDeleteDialog = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Segmented Editor Mode Switcher
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                val options = listOf(
                    EditorMode.TEXT to "Văn bản",
                    EditorMode.STRINGS to "Hàm / Chuỗi",
                    EditorMode.HEX to "Hex"
                )
                options.forEachIndexed { index, (tabMode, label) ->
                    SegmentedButton(
                        selected = mode == tabMode,
                        onClick = { mode = tabMode },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("editor_tab_${tabMode.name.lowercase()}")
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }

            when (mode) {
                EditorMode.TEXT -> TextCodeEditorPane(
                    text = textDraft,
                    onTextChange = {
                        textDraft = it
                        jsonValidationMsg = null
                    },
                    isBinaryWarning = isBinaryNode,
                    isJsonLike = node.contentType == NodeContentType.JSON || textDraft.trimStart().startsWith("{"),
                    validationMsg = jsonValidationMsg,
                    onFormatJson = {
                        try {
                            val trimmed = textDraft.trim()
                            textDraft = if (trimmed.startsWith("[")) {
                                JSONArray(trimmed).toString(2)
                            } else {
                                JSONObject(trimmed).toString(2)
                            }
                            jsonValidationMsg = "JSON hợp lệ ✓"
                        } catch (e: Exception) {
                            jsonValidationMsg = "Lỗi JSON: ${e.message}"
                        }
                    },
                    modifier = Modifier.weight(1f)
                )

                EditorMode.STRINGS -> QuickStringPatcherPane(
                    node = node,
                    onPatch = onPatchString,
                    onAddFunctionOrWord = onAddFunctionOrWord,
                    modifier = Modifier.weight(1f)
                )

                EditorMode.HEX -> HexEditorPane(
                    bytes = hexWorkingBytes,
                    originalBytes = node.data,
                    bytesPerRow = hexBytesPerRow,
                    onUpdateByte = { index, newValue ->
                        val updated = hexWorkingBytes.copyOf()
                        updated[index] = newValue
                        hexWorkingBytes = updated
                        hexDirty = true
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showRenameDialog) {
        var newPath by remember { mutableStateOf(node.path) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Đổi tên đường dẫn node") },
            text = {
                OutlinedTextField(
                    value = newPath,
                    onValueChange = { newPath = it },
                    label = { Text("Đường dẫn mới") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameNode(newPath)
                    showRenameDialog = false
                }) { Text("Lưu tên") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Xóa node khỏi bundle?") },
            text = { Text("Node \"${node.displayName}\" sẽ bị loại bỏ khi đóng gói lại.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    onDeleteNode()
                }) { Text("Xóa", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun TextCodeEditorPane(
    text: String,
    onTextChange: (String) -> Unit,
    isBinaryWarning: Boolean,
    isJsonLike: Boolean,
    validationMsg: String?,
    onFormatJson: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    var showReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        if (isBinaryWarning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ext.warningContainer.copy(alpha = 0.7f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = ext.warning, modifier = Modifier.size(18.dp))
                Text(
                    text = "Node nhị phân: lưu ở chế độ Văn bản có thể làm hỏng byte UTF-8. Hãy dùng \"Hàm / Chuỗi\" hoặc \"Hex\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        // Mini Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val lineCount = remember(text) { text.count { it == '\n' } + 1 }
            val byteCount = remember(text) { text.toByteArray(Charsets.UTF_8).size }
            Text(
                text = "$lineCount dòng • $byteCount B",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )

            TextButton(
                onClick = { showReplace = !showReplace },
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.FindReplace, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Thay thế")
            }

            if (isJsonLike) {
                TextButton(
                    onClick = onFormatJson,
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Định dạng")
                }
            }
        }

        if (validationMsg != null) {
            Text(
                text = validationMsg,
                style = MaterialTheme.typography.labelSmall,
                color = if (validationMsg.contains("hợp lệ")) ext.verified else MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (showReplace) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = findQuery,
                    onValueChange = { findQuery = it },
                    placeholder = { Text("Tìm…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = replaceQuery,
                    onValueChange = { replaceQuery = it },
                    placeholder = { Text("Đổi thành…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (findQuery.isNotEmpty()) {
                            onTextChange(text.replace(findQuery, replaceQuery))
                        }
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Đổi")
                }
            }
        }

        // Monospace Editor Box
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ext.codeBackground)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            BasicTextField(
                value = text,
                onValueChange = onTextChange,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .defaultMinSize(minWidth = 320.dp, minHeight = 360.dp)
                    .fillMaxWidth()
                    .testTag("text_code_editor_input")
            )
        }
    }
}

@Composable
private fun QuickStringPatcherPane(
    node: BundleNode,
    onPatch: (offset: Int, original: String, replacement: String, keepLengthFixed: Boolean, replaceAll: Boolean) -> Unit,
    onAddFunctionOrWord: (name: String, value: String, mode: AddSymbolMode, keepLengthFixed: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var kindFilter by remember { mutableStateOf<ExtractedSymbolKind?>(null) }
    var strictFilter by remember { mutableStateOf(true) }
    var selectedEntry by remember { mutableStateOf<ExtractedEntry?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val allEntries by produceState<List<ExtractedEntry>?>(initialValue = null, node.data, strictFilter) {
        value = null
        value = withContext(Dispatchers.Default) {
            UnityBundleParser.extractEntries(
                node = node,
                minLen = 3,
                maxResults = 15_000,
                deduplicate = true,
                strictFilter = strictFilter
            )
        }
    }

    val filtered by remember(allEntries, query, kindFilter) {
        derivedStateOf {
            val source = allEntries ?: emptyList()
            source.filter { entry ->
                val matchesQuery = query.isBlank() || entry.value.contains(query, ignoreCase = true)
                val matchesKind = kindFilter == null || entry.kind == kindFilter
                matchesQuery && matchesKind
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Tìm từ, hàm, shader, chuỗi…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { showAddDialog = true },
                modifier = Modifier
                    .height(52.dp)
                    .testTag("editor_add_function_button"),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Rounded.Code, contentDescription = stringResource(R.string.action_add_function), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Thêm", maxLines = 1)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = kindFilter == null,
                onClick = { kindFilter = null },
                label = { Text("Tất cả", maxLines = 1) },
                modifier = Modifier.height(48.dp)
            )
            ExtractedSymbolKind.entries.forEach { k ->
                FilterChip(
                    selected = kindFilter == k,
                    onClick = { kindFilter = if (kindFilter == k) null else k },
                    label = { Text(k.label, maxLines = 1) },
                    modifier = Modifier.height(48.dp)
                )
            }
            FilterChip(
                selected = strictFilter,
                onClick = { strictFilter = !strictFilter },
                label = { Text("Lọc rác", maxLines = 1) },
                modifier = Modifier.height(48.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (allEntries == null) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Text(
                    text = "Đang trích xuất toàn bộ nội dung…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Tìm thấy ${filtered.size} mục — chạm để sửa hoặc thay thế hàng loạt",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { entry ->
                ExtractedEntryRow(
                    entry = entry,
                    showNodeName = false,
                    onClick = { selectedEntry = entry }
                )
            }
        }
    }

    selectedEntry?.let { target ->
        EditExtractedEntryDialog(
            entry = target,
            onDismiss = { selectedEntry = null },
            onOpenNode = { /* Already inside this node */ },
            onApply = { replacement, keepFixed, replaceAll ->
                onPatch(target.offset, target.value, replacement, keepFixed, replaceAll)
                selectedEntry = null
            }
        )
    }

    if (showAddDialog) {
        AddFunctionOrWordDialog(
            nodes = listOf(node),
            defaultNodeId = node.id,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, value, _, mode, keepFixed ->
                showAddDialog = false
                onAddFunctionOrWord(name, value, mode, keepFixed)
            }
        )
    }
}

@Composable
private fun HexEditorPane(
    bytes: ByteArray,
    originalBytes: ByteArray,
    bytesPerRow: Int,
    onUpdateByte: (index: Int, newValue: Byte) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    val rowCount = remember(bytes.size, bytesPerRow) {
        (bytes.size + bytesPerRow - 1) / bytesPerRow
    }
    var jumpOffsetText by remember { mutableStateOf("") }
    var editingIndex by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxSize()) {
        // Jump to Offset bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = jumpOffsetText,
                onValueChange = { jumpOffsetText = it },
                placeholder = { Text("Nhảy tới Offset Hex (VD: 100)") },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val cleaned = jumpOffsetText.trim().removePrefix("0x").removePrefix("0X")
                    val offset = cleaned.toIntOrNull(16) ?: return@Button
                    val row = (offset / bytesPerRow).coerceIn(0, (rowCount - 1).coerceAtLeast(0))
                    scope.launch { listState.animateScrollToItem(row) }
                },
                modifier = Modifier.height(48.dp)
            ) {
                Text("Tới")
            }
        }

        // Column header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "OFFSET",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(60.dp)
            )
            Text(
                text = "HEX (${bytes.size} B) — chạm byte để sửa",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "ASCII",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(ext.codeBackground),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(rowCount) { rowIndex ->
                val baseOffset = rowIndex * bytesPerRow
                val rowEnd = minOf(baseOffset + bytesPerRow, bytes.size)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "%06X".format(baseOffset),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(56.dp)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (i in baseOffset until rowEnd) {
                            val b = bytes[i].toInt() and 0xFF
                            val changed = i < originalBytes.size && bytes[i] != originalBytes[i]
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { editingIndex = i }
                                    .background(
                                        when {
                                            changed -> ext.warningContainer
                                            b == 0 -> MaterialTheme.colorScheme.surfaceContainerLowest
                                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                                        }
                                    )
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "%02X".format(b),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        fontWeight = if (changed) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = when {
                                        changed -> ext.warning
                                        b == 0 -> ext.textMuted
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }

                    val ascii = buildString {
                        for (i in baseOffset until rowEnd) {
                            val v = bytes[i].toInt() and 0xFF
                            append(if (v in 32..126) v.toChar() else '.')
                        }
                    }
                    Text(
                        text = ascii,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = ext.verified,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }

    if (editingIndex in bytes.indices) {
        val currentByte = bytes[editingIndex].toInt() and 0xFF
        var hexVal by remember(editingIndex) { mutableStateOf("%02X".format(currentByte)) }
        val parsedByte = hexVal.trim().toIntOrNull(16)
        val isValid = parsedByte != null && parsedByte in 0..255

        AlertDialog(
            onDismissRequest = { editingIndex = -1 },
            title = { Text("Sửa Byte tại 0x%06X".format(editingIndex)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = hexVal,
                        onValueChange = { if (it.length <= 2) hexVal = it.uppercase() },
                        label = { Text("Giá trị Hex (00 – FF)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        textStyle = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                        isError = !isValid,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val asciiPreview = if (isValid && parsedByte in 32..126) "'${parsedByte.toChar()}'" else "không in được"
                    Text(
                        text = "Dec: ${parsedByte ?: "—"}  •  ASCII: $asciiPreview",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isValid && parsedByte != null) {
                            onUpdateByte(editingIndex, parsedByte.toByte())
                            editingIndex = -1
                        }
                    },
                    enabled = isValid
                ) {
                    Text("Cập nhật")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingIndex = -1 }) { Text("Hủy") }
            }
        )
    }
}
