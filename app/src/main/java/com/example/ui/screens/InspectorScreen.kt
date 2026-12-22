package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.BundleNode
import com.example.engine.CipherEngine
import com.example.engine.ExtractedEntry
import com.example.engine.ExtractedSymbolKind
import com.example.engine.NodeContentType
import com.example.engine.ParsedBundle
import com.example.engine.SerializedFileInfo
import com.example.engine.StorageBlock
import com.example.engine.UnityBundleParser
import com.example.ui.AddSymbolMode
import com.example.ui.components.AddFunctionOrWordDialog
import com.example.ui.components.CodeBadge
import com.example.ui.components.EditExtractedEntryDialog
import com.example.ui.components.ExtractedEntryRow
import com.example.ui.components.NodeTypeAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.TelemetryChip
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalHyperLockColors

private enum class InspectorSection(val label: String) {
    EXTRACTED("Trích xuất"),
    NODES("Node"),
    BLOCKS("Khối")
}

private enum class NodeFilter(val label: String) {
    ALL("Tất cả"),
    TEXT_JSON("Text / JSON"),
    UNITY("Unity"),
    MEDIA("Ảnh / Audio"),
    BINARY("Nhị phân")
}

private enum class SymbolFilter(val label: String) {
    ALL("Tất cả"),
    FUNCTION("Hàm / Biến"),
    SHADER("Shader"),
    PATH("Đường dẫn"),
    STRING("Chuỗi")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspectorScreen(
    bundle: ParsedBundle?,
    extractedEntries: List<ExtractedEntry>,
    serializedInfo: SerializedFileInfo?,
    isExtracting: Boolean,
    deduplicateExtracted: Boolean,
    strictFilterExtracted: Boolean,
    onPickFile: () -> Unit,
    onCreateSample: () -> Unit,
    onOpenDecryptSheet: () -> Unit,
    onRunAutoScan: () -> Unit,
    onOpenNode: (String) -> Unit,
    onAddNode: (path: String, content: String) -> Unit,
    onPatchEntry: (entry: ExtractedEntry, replacement: String, keepLengthFixed: Boolean, replaceAll: Boolean) -> Unit,
    onAddFunctionOrWord: (name: String, value: String, targetNodeId: String?, mode: AddSymbolMode, keepLengthFixed: Boolean) -> Unit,
    onToggleDeduplicate: () -> Unit,
    onToggleStrictFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current

    if (bundle == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.empty_inspector_title),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = stringResource(R.string.empty_inspector_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPickFile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("inspector_empty_upload_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("${stringResource(R.string.action_upload_file)} — ${stringResource(R.string.action_upload_subtitle)}")
                    }
                    OutlinedButton(
                        onClick = onCreateSample,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(stringResource(R.string.action_create_sample))
                    }
                }
            }
        }
        return
    }

    var activeSection by remember(bundle.sha256) { mutableStateOf(InspectorSection.EXTRACTED) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedNodeFilter by remember { mutableStateOf(NodeFilter.ALL) }
    var selectedSymbolFilter by remember { mutableStateOf(SymbolFilter.ALL) }
    var showAddNodeDialog by remember { mutableStateOf(false) }
    var showAddFunctionDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ExtractedEntry?>(null) }

    val filteredNodes by remember(bundle.nodes, searchQuery, selectedNodeFilter) {
        derivedStateOf {
            bundle.nodes.filter { node ->
                val matchesQuery = searchQuery.isBlank() ||
                    node.path.contains(searchQuery, ignoreCase = true)
                val matchesFilter = when (selectedNodeFilter) {
                    NodeFilter.ALL -> true
                    NodeFilter.TEXT_JSON -> node.contentType == NodeContentType.JSON || node.contentType == NodeContentType.TEXT
                    NodeFilter.UNITY -> node.contentType == NodeContentType.SERIALIZED
                    NodeFilter.MEDIA -> node.contentType == NodeContentType.PNG ||
                        node.contentType == NodeContentType.JPEG ||
                        node.contentType == NodeContentType.WEBP ||
                        node.contentType == NodeContentType.AUDIO
                    NodeFilter.BINARY -> node.contentType == NodeContentType.BINARY
                }
                matchesQuery && matchesFilter
            }
        }
    }

    val filteredEntries by remember(extractedEntries, searchQuery, selectedSymbolFilter) {
        derivedStateOf {
            extractedEntries.filter { entry ->
                val matchesQuery = searchQuery.isBlank() ||
                    entry.value.contains(searchQuery, ignoreCase = true) ||
                    entry.nodeName.contains(searchQuery, ignoreCase = true)
                val matchesKind = when (selectedSymbolFilter) {
                    SymbolFilter.ALL -> true
                    SymbolFilter.FUNCTION -> entry.kind == ExtractedSymbolKind.FUNCTION
                    SymbolFilter.SHADER -> entry.kind == ExtractedSymbolKind.SHADER
                    SymbolFilter.PATH -> entry.kind == ExtractedSymbolKind.PATH
                    SymbolFilter.STRING -> entry.kind == ExtractedSymbolKind.STRING
                }
                matchesQuery && matchesKind
            }
        }
    }

    val symbolCounts by remember(extractedEntries) {
        derivedStateOf {
            val map = mutableMapOf<ExtractedSymbolKind, Int>()
            extractedEntries.forEach { map[it.kind] = (map[it.kind] ?: 0) + 1 }
            map
        }
    }

    val modifiedCount = remember(bundle.nodes) { bundle.nodes.count { it.isModified } }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Telemetry Card
            item(key = "telemetry_card") {
                BundleTelemetryCard(
                    bundle = bundle,
                    serializedInfo = serializedInfo,
                    modifiedCount = modifiedCount,
                    onOpenDecryptSheet = onOpenDecryptSheet
                )
            }

            // Locked / Non-UnityFS warning callout
            item(key = "warning_card") {
                AnimatedVisibility(visible = !bundle.isValidUnityFs) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = ext.warningContainer.copy(alpha = 0.65f)),
                        border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = ext.warning
                                )
                                Text(
                                    text = "Tệp có thể đang bị mã hóa hoặc nén đặc biệt",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            bundle.statusNote?.let { note ->
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onRunAutoScan,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("auto_scan_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoFixHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Quét XOR")
                                }
                                OutlinedButton(
                                    onClick = onOpenDecryptSheet,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Nhập khóa")
                                }
                            }
                        }
                    }
                }
            }

            // Segmented section switcher: Extracted Content | Nodes | Blocks
            item(key = "section_switcher") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val tabs = listOf(
                        InspectorSection.EXTRACTED to "Trích xuất (${extractedEntries.size})",
                        InspectorSection.NODES to "Node (${bundle.nodes.size})",
                        InspectorSection.BLOCKS to "Khối (${bundle.blocks.size})"
                    )
                    tabs.forEachIndexed { index, (section, label) ->
                        SegmentedButton(
                            selected = activeSection == section,
                            onClick = { activeSection = section },
                            shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("inspector_tab_${section.name.lowercase()}")
                        ) {
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            when (activeSection) {
                InspectorSection.EXTRACTED -> {
                    item(key = "extracted_toolbar") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Tìm từ, hàm, shader, đường dẫn…") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = stringResource(R.string.cd_clear_search)
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("extracted_search_input")
                                )

                                Button(
                                    onClick = { showAddFunctionDialog = true },
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("add_function_button"),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Code,
                                        contentDescription = stringResource(R.string.action_add_function),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Thêm", maxLines = 1)
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SymbolFilter.entries.forEach { filter ->
                                    val count = when (filter) {
                                        SymbolFilter.ALL -> extractedEntries.size
                                        SymbolFilter.FUNCTION -> symbolCounts[ExtractedSymbolKind.FUNCTION] ?: 0
                                        SymbolFilter.SHADER -> symbolCounts[ExtractedSymbolKind.SHADER] ?: 0
                                        SymbolFilter.PATH -> symbolCounts[ExtractedSymbolKind.PATH] ?: 0
                                        SymbolFilter.STRING -> symbolCounts[ExtractedSymbolKind.STRING] ?: 0
                                    }
                                    FilterChip(
                                        selected = selectedSymbolFilter == filter,
                                        onClick = { selectedSymbolFilter = filter },
                                        label = { Text("${filter.label} ($count)", maxLines = 1) },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = deduplicateExtracted,
                                    onClick = onToggleDeduplicate,
                                    label = { Text("Gộp trùng", maxLines = 1) },
                                    modifier = Modifier.height(48.dp)
                                )
                                FilterChip(
                                    selected = strictFilterExtracted,
                                    onClick = onToggleStrictFilter,
                                    label = { Text("Lọc ký tự rác", maxLines = 1) },
                                    modifier = Modifier.height(48.dp)
                                )
                                if (isExtracting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }

                            Text(
                                text = "Hiển thị ${filteredEntries.size} / ${extractedEntries.size} mục — chạm bất kỳ từ / hàm / đường dẫn nào để chỉnh sửa ngay",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (filteredEntries.isEmpty()) {
                        item(key = "extracted_empty") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Text(
                                    text = if (isExtracting) "Đang trích xuất toàn bộ nội dung…"
                                    else "Không có mục nào khớp bộ lọc. Thử tắt \"Lọc ký tự rác\" hoặc xóa từ khóa tìm kiếm.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        items(filteredEntries, key = { it.id }) { entry ->
                            ExtractedEntryRow(
                                entry = entry,
                                showNodeName = bundle.nodes.size > 1,
                                onClick = { editingEntry = entry }
                            )
                        }
                    }
                }

                InspectorSection.NODES -> {
                    item(key = "node_toolbar") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Tìm node bên trong bundle…") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = stringResource(R.string.cd_clear_search)
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("node_search_input")
                                )

                                IconButton(
                                    onClick = { showAddNodeDialog = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .testTag("add_node_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = stringResource(R.string.action_add_node),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                NodeFilter.entries.forEach { filter ->
                                    FilterChip(
                                        selected = selectedNodeFilter == filter,
                                        onClick = { selectedNodeFilter = filter },
                                        label = { Text(filter.label, maxLines = 1) },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "nodes_count_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Danh sách Node (${filteredNodes.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Tổng: ${UnityBundleParser.formatBytes(bundle.totalNodeBytes)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    items(filteredNodes, key = { it.id }) { node ->
                        NodeRowCard(
                            node = node,
                            onClick = { onOpenNode(node.id) }
                        )
                    }
                }

                InspectorSection.BLOCKS -> {
                    item(key = "blocks_summary") {
                        val totalComp = bundle.blocks.sumOf { it.compressedSize.toLong() }
                        val totalUncomp = bundle.blocks.sumOf { it.uncompressedSize.toLong() }
                        Text(
                            text = "${bundle.blocks.size} khối • Nén: ${UnityBundleParser.formatBytes(totalComp)} → Giải nén: ${UnityBundleParser.formatBytes(totalUncomp)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (bundle.blocks.isEmpty()) {
                        item(key = "blocks_empty") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Text(
                                    text = "Chế độ nhị phân thô — chưa có bảng StorageBlock UnityFS.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        itemsIndexed(bundle.blocks, key = { idx, _ -> "blk_$idx" }) { idx, block ->
                            BlockRowCard(index = idx, block = block)
                        }
                    }
                }
            }
        }
    }

    if (showAddNodeDialog) {
        AddNodeDialog(
            onDismiss = { showAddNodeDialog = false },
            onConfirm = { path, text ->
                showAddNodeDialog = false
                onAddNode(path, text)
            }
        )
    }

    if (showAddFunctionDialog) {
        AddFunctionOrWordDialog(
            nodes = bundle.nodes,
            defaultNodeId = bundle.nodes.firstOrNull()?.id,
            onDismiss = { showAddFunctionDialog = false },
            onConfirm = { name, value, targetNodeId, mode, keepFixed ->
                showAddFunctionDialog = false
                onAddFunctionOrWord(name, value, targetNodeId, mode, keepFixed)
            }
        )
    }

    editingEntry?.let { target ->
        EditExtractedEntryDialog(
            entry = target,
            onDismiss = { editingEntry = null },
            onOpenNode = { onOpenNode(target.nodeId) },
            onApply = { replacement, keepFixed, replaceAll ->
                onPatchEntry(target, replacement, keepFixed, replaceAll)
                editingEntry = null
            }
        )
    }
}

@Composable
private fun BundleTelemetryCard(
    bundle: ParsedBundle,
    serializedInfo: SerializedFileInfo?,
    modifiedCount: Int,
    onOpenDecryptSheet: () -> Unit
) {
    val ext = LocalHyperLockColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (bundle.isValidUnityFs) ext.verifiedContainer
                                else ext.warningContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (bundle.isValidUnityFs) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (bundle.isValidUnityFs) ext.verified else ext.warning,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = bundle.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (bundle.isValidUnityFs) "UnityFS hợp lệ • ${bundle.cipherApplied.summary()}"
                            else "Chế độ nhị phân thô • Chưa giải mã UnityFS",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (bundle.isValidUnityFs) ext.verified else ext.warning
                        )
                    }
                }

                IconButton(
                    onClick = onOpenDecryptSheet,
                    modifier = Modifier.testTag("inspector_decrypt_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = stringResource(R.string.action_decrypt),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Telemetry Grid
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryChip(
                    label = "Format",
                    value = bundle.header?.let { "v${it.formatVersion}" } ?: "RAW"
                )
                TelemetryChip(
                    label = "Engine",
                    value = bundle.header?.engineVersion ?: serializedInfo?.unityVersion ?: "N/A"
                )
                TelemetryChip(
                    label = "Nén",
                    value = bundle.header?.compressionType?.label ?: "—"
                )
                TelemetryChip(
                    label = "Khối",
                    value = "${bundle.blocks.size}"
                )
                TelemetryChip(
                    label = "Giải nén",
                    value = UnityBundleParser.formatBytes(bundle.totalNodeBytes)
                )
                if (serializedInfo != null) {
                    TelemetryChip(
                        label = "Nền tảng",
                        value = serializedInfo.targetPlatformName
                    )
                    TelemetryChip(
                        label = "SF",
                        value = "v${serializedInfo.version} • ${serializedInfo.typeCount} type"
                    )
                }
                bundle.tilde3dInfo?.let { info ->
                    TelemetryChip(
                        label = "Gói ~3D",
                        value = info.logicalName
                    )
                }
                if (bundle.trailingBytes.isNotEmpty()) {
                    TelemetryChip(
                        label = "Đệm cuối",
                        value = "${bundle.trailingBytes.size} B"
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CodeBadge(
                    text = "MAGIC: ${CipherEngine.toAsciiPreview(bundle.rawBytes, 0, 8)}"
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Entropy %.2f/8".format(bundle.entropy),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = if (bundle.entropy > 7.6) ext.warning else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LinearProgressIndicator(
                progress = { (bundle.entropy / 8.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (bundle.entropy > 7.6) ext.warning else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "SHA-256: ${bundle.sha256.take(16)}…",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = ext.textMuted
                )
                if (modifiedCount > 0) {
                    StatusPill(
                        text = "$modifiedCount đã sửa",
                        containerColor = ext.warningContainer,
                        contentColor = ext.warning
                    )
                }
            }
        }
    }
}

@Composable
private fun BlockRowCard(index: Int, block: StorageBlock) {
    val ext = LocalHyperLockColors.current
    val ratio = if (block.uncompressedSize > 0) {
        ((block.compressedSize.toDouble() / block.uncompressedSize.toDouble()) * 100).toInt()
    } else 100

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusPill(
                text = "#$index",
                containerColor = ext.codeBackground,
                contentColor = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${UnityBundleParser.formatBytes(block.compressedSize.toLong())} → ${UnityBundleParser.formatBytes(block.uncompressedSize.toLong())}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily)
                )
                Text(
                    text = "flags=0x%02X • Tỉ lệ $ratio%%".format(block.flags),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = ext.textMuted
                )
            }
            StatusPill(
                text = block.compressionType.label,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NodeRowCard(
    node: BundleNode,
    onClick: () -> Unit
) {
    val ext = LocalHyperLockColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("node_card_${node.displayName}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(
            1.dp,
            if (node.isModified) ext.warning.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NodeTypeAvatar(contentType = node.contentType)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = node.displayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (node.isModified) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(ext.warning)
                        )
                    }
                }

                if (node.path.contains('/')) {
                    Text(
                        text = node.path,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = ext.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        text = node.contentType.badge,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = UnityBundleParser.formatBytes(node.size.toLong()),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "0x%06X".format(node.originalOffset),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = ext.textMuted
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Chỉnh sửa node",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AddNodeDialog(
    onDismiss: () -> Unit,
    onConfirm: (path: String, initialText: String) -> Unit
) {
    var path by remember { mutableStateOf("config/custom_patch.json") }
    var content by remember { mutableStateOf("{\n  \"patchedBy\": \"HyperLock\",\n  \"enabled\": true\n}") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm Node mới vào Bundle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text("Đường dẫn node") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Nội dung khởi tạo (UTF-8)") },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(path, content) },
                enabled = path.isNotBlank()
            ) {
                Text("Thêm & Mở sửa")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
