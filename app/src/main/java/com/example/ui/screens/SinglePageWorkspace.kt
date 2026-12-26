package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BundleHistoryEntity
import com.example.engine.BundleNode
import com.example.engine.ContainerKind
import com.example.engine.ExtractedEntry
import com.example.engine.ExtractedSymbolKind
import com.example.engine.ParsedBundle
import com.example.engine.SerializedFileInfo
import com.example.engine.StorageBlock
import com.example.engine.UnityBundleParser
import com.example.ui.AddSymbolMode
import com.example.ui.components.AddFunctionOrWordDialog
import com.example.ui.components.EditExtractedEntryDialog
import com.example.ui.components.ExtractedEntryRow
import com.example.ui.components.NodeTypeAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalHyperLockColors

private enum class SingleViewFilter(val label: String) {
    ALL("Tất cả"),
    FUNCTION("Hàm"),
    SHADER("Shader"),
    PATH("Đường dẫn"),
    STRING("Chuỗi"),
    NODES("Node"),
    BLOCKS("Khối")
}

@Composable
fun SinglePageWorkspace(
    bundle: ParsedBundle?,
    history: List<BundleHistoryEntity>,
    extractedEntries: List<ExtractedEntry>,
    serializedInfo: SerializedFileInfo?,
    isExtracting: Boolean,
    deduplicateExtracted: Boolean,
    strictFilterExtracted: Boolean,
    onPickFile: () -> Unit,
    onCreateSample: () -> Unit,
    onCreateLockedSample: () -> Unit,
    onCreateIfixTemplate: () -> Unit,
    onOpenIfixEditor: () -> Unit,
    onOpenHistory: (BundleHistoryEntity) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onOpenDecryptSheet: () -> Unit,
    onOpenExportSheet: () -> Unit,
    onRunAutoScan: () -> Unit,
    onOpenNode: (String) -> Unit,
    onAddNode: (path: String, content: String) -> Unit,
    onPatchEntry: (entry: ExtractedEntry, replacement: String, keepLengthFixed: Boolean, replaceAll: Boolean) -> Unit,
    onAddFunctionOrWord: (name: String, value: String, targetNodeId: String?, mode: AddSymbolMode, keepLengthFixed: Boolean) -> Unit,
    onToggleDeduplicate: () -> Unit,
    onToggleStrictFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (bundle == null) {
        CleanUploadHome(
            history = history,
            onPickFile = onPickFile,
            onCreateSample = onCreateSample,
            onCreateLockedSample = onCreateLockedSample,
            onCreateIfixTemplate = onCreateIfixTemplate,
            onOpenHistory = onOpenHistory,
            onDeleteHistory = onDeleteHistory,
            modifier = modifier
        )
    } else {
        CleanDecodedWorkspace(
            bundle = bundle,
            extractedEntries = extractedEntries,
            serializedInfo = serializedInfo,
            isExtracting = isExtracting,
            deduplicateExtracted = deduplicateExtracted,
            strictFilterExtracted = strictFilterExtracted,
            onOpenIfixEditor = onOpenIfixEditor,
            onOpenDecryptSheet = onOpenDecryptSheet,
            onOpenExportSheet = onOpenExportSheet,
            onRunAutoScan = onRunAutoScan,
            onOpenNode = onOpenNode,
            onAddNode = onAddNode,
            onPatchEntry = onPatchEntry,
            onAddFunctionOrWord = onAddFunctionOrWord,
            onToggleDeduplicate = onToggleDeduplicate,
            onToggleStrictFilter = onToggleStrictFilter,
            modifier = modifier
        )
    }
}

@Composable
private fun CleanUploadHome(
    history: List<BundleHistoryEntity>,
    onPickFile: () -> Unit,
    onCreateSample: () -> Unit,
    onCreateLockedSample: () -> Unit,
    onCreateIfixTemplate: () -> Unit,
    onOpenHistory: (BundleHistoryEntity) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Minimal, striking hero card
            item(key = "hero") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_vault),
                            contentDescription = stringResource(R.string.cd_hero_banner),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                                            0.62f to MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                                            1.0f to Color.Transparent
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(22.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatusPill(
                                text = "UNITYFS  •  ~3D  •  IFIX  •  ZIP",
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.displayLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Giải mã, sửa từ/hàm & đóng gói AssetBundle trong 1 trang.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.fillMaxWidth(0.84f)
                                )
                            }
                        }
                    }
                }
            }

            // Primary Upload CTA — clean, spacious, unmistakable
            item(key = "upload_cta") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = onPickFile)
                        .testTag("open_bundle_button"),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.75f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = stringResource(R.string.action_upload_subtitle),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_upload_file),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = stringResource(R.string.action_upload_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Text(
                            text = ".bundle  •  .unity3d  •  ~3D  •  .zip  •  .bytes (IFix)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Button(
                            onClick = onPickFile,
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .height(48.dp)
                                .testTag("upload_assetbundle_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text("Chọn tệp từ thiết bị", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Minimal quick-try row
            item(key = "quick_try") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onCreateSample,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("create_sample_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mẫu LZ4", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onCreateLockedSample,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("create_xor_sample_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.EnhancedEncryption,
                            contentDescription = null,
                            tint = ext.warning,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Thử XOR", color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onCreateIfixTemplate,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("create_ifix_template_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Code,
                            contentDescription = null,
                            tint = ext.verified,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Tạo IFix", color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                    }
                }
            }

            // Compact Recent Files (only shown when non-empty)
            if (history.isNotEmpty()) {
                item(key = "recent_header") {
                    Text(
                        text = "Gần đây",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                items(history.take(8), key = { it.id }) { item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenHistory(item) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (item.isValidUnityFs) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (item.isValidUnityFs) ext.verified else ext.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.fileName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${if (item.isValidUnityFs) "v${item.formatVersion} • ${item.compressionLabel}" else "Mã hóa"} • ${UnityBundleParser.formatBytes(item.fileSizeBytes)} • ${formatTimestamp(item.lastOpenedAt)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = ext.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteHistory(item.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = ext.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanDecodedWorkspace(
    bundle: ParsedBundle,
    extractedEntries: List<ExtractedEntry>,
    serializedInfo: SerializedFileInfo?,
    isExtracting: Boolean,
    deduplicateExtracted: Boolean,
    strictFilterExtracted: Boolean,
    onOpenIfixEditor: () -> Unit,
    onOpenDecryptSheet: () -> Unit,
    onOpenExportSheet: () -> Unit,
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
    var searchQuery by remember(bundle.sha256) { mutableStateOf("") }
    var activeFilter by remember(bundle.sha256) { mutableStateOf(SingleViewFilter.ALL) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showAddFunctionDialog by remember { mutableStateOf(false) }
    var showAddNodeDialog by remember { mutableStateOf(false) }
    var showBundleInfoDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<ExtractedEntry?>(null) }
    val context = LocalContext.current

    val counts by remember(extractedEntries) {
        derivedStateOf {
            val map = mutableMapOf<ExtractedSymbolKind, Int>()
            extractedEntries.forEach { map[it.kind] = (map[it.kind] ?: 0) + 1 }
            map
        }
    }

    val filteredEntries by remember(extractedEntries, searchQuery, activeFilter) {
        derivedStateOf {
            extractedEntries.filter { entry ->
                val matchesQuery = searchQuery.isBlank() ||
                    entry.value.contains(searchQuery, ignoreCase = true) ||
                    entry.nodeName.contains(searchQuery, ignoreCase = true)
                val matchesFilter = when (activeFilter) {
                    SingleViewFilter.ALL -> true
                    SingleViewFilter.FUNCTION -> entry.kind == ExtractedSymbolKind.FUNCTION
                    SingleViewFilter.SHADER -> entry.kind == ExtractedSymbolKind.SHADER
                    SingleViewFilter.PATH -> entry.kind == ExtractedSymbolKind.PATH
                    SingleViewFilter.STRING -> entry.kind == ExtractedSymbolKind.STRING
                    else -> false
                }
                matchesQuery && matchesFilter
            }
        }
    }

    val filteredNodes by remember(bundle.nodes, searchQuery) {
        derivedStateOf {
            if (searchQuery.isBlank()) bundle.nodes
            else bundle.nodes.filter { it.path.contains(searchQuery, ignoreCase = true) }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Bundle Info Bar
            item(key = "bundle_summary") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { showBundleInfoDialog = true }
                        .testTag("bundle_summary_card"),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (bundle.hasUnsavedChanges) ext.warning.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (bundle.isRecognizedFormat) ext.verifiedContainer else ext.warningContainer
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (bundle.isRecognizedFormat) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (bundle.isRecognizedFormat) ext.verified else ext.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bundle.fileName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val summaryParts = buildList {
                                    when (bundle.containerKind) {
                                        ContainerKind.UNITY_FS -> bundle.header?.let {
                                            add("v${it.formatVersion}")
                                            add(it.engineVersion)
                                            add(it.compressionType.label)
                                        }
                                        ContainerKind.IFIX -> {
                                            add("IFix")
                                            bundle.ifixInfo?.assemblyVersion?.let { add("v$it") }
                                            bundle.ifixInfo?.let { add("${it.vmMethodCount} method") }
                                        }
                                        ContainerKind.ZIP -> {
                                            add("ZIP")
                                            add("${bundle.nodes.size} tệp")
                                            if (bundle.ifixInfo != null) add("IFix")
                                        }
                                        ContainerKind.RAW -> add("RAW")
                                    }
                                    serializedInfo?.let { add(it.targetPlatformName) }
                                    add(UnityBundleParser.formatBytes(bundle.totalNodeBytes))
                                }
                                Text(
                                    text = summaryParts.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (bundle.hasUnsavedChanges) {
                                StatusPill(
                                    text = "ĐÃ SỬA",
                                    containerColor = ext.warningContainer,
                                    contentColor = ext.warning
                                )
                            }
                            FilledTonalButton(
                                onClick = onOpenExportSheet,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("export_decoded_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Xuất", maxLines = 1)
                            }
                        }

                        // Compact optional extra tags (only when relevant)
                        val hasExtras = bundle.tilde3dInfo != null ||
                            bundle.trailingBytes.isNotEmpty() ||
                            serializedInfo != null ||
                            bundle.ifixInfo != null
                        if (hasExtras) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                bundle.ifixInfo?.let { ifix ->
                                    StatusPill(
                                        text = "IFix: ${ifix.fixMethods.size} hook",
                                        containerColor = ext.verifiedContainer,
                                        contentColor = ext.verified
                                    )
                                    StatusPill(
                                        text = "${ifix.internStringCount} chuỗi",
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (ifix.embeddedBase64Count > 0) {
                                        StatusPill(
                                            text = "${ifix.embeddedBase64Count} Base64",
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                bundle.tilde3dInfo?.let {
                                    StatusPill(
                                        text = "~3D: ${it.logicalName}",
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.primary
                                    )
                                }
                                serializedInfo?.let {
                                    StatusPill(
                                        text = "SF v${it.version} • ${it.typeCount} type",
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (bundle.trailingBytes.isNotEmpty()) {
                                    StatusPill(
                                        text = "Đệm ${bundle.trailingBytes.size} B",
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (bundle.ifixInfo != null) {
                            Button(
                                onClick = onOpenIfixEditor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("open_full_ifix_editor_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Mở trình sửa IFix đầy đủ")
                            }
                        }
                    }
                }
            }

            // Inline warning ONLY if format is unrecognized (possible encryption)
            item(key = "encrypt_warning") {
                AnimatedVisibility(visible = !bundle.isRecognizedFormat) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = ext.warningContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = ext.warning)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Tệp có thể đang bị mã hóa",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = bundle.statusNote ?: "Quét XOR tự động hoặc nhập khóa.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = onRunAutoScan,
                                modifier = Modifier.height(48.dp).testTag("auto_scan_button"),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Quét")
                            }
                            IconButton(onClick = onOpenDecryptSheet) {
                                Icon(Icons.Rounded.Key, contentDescription = "Nhập khóa", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            // Clean unified Search + Add + Filter Menu bar
            item(key = "search_bar") {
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
                                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_clear_search))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("extracted_search_input")
                    )

                    Box {
                        IconButton(
                            onClick = { showFilterMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = "Tùy chọn lọc")
                        }
                        DropdownMenu(
                            expanded = showFilterMenu,
                            onDismissRequest = { showFilterMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Gộp mục trùng") },
                                trailingIcon = { if (deduplicateExtracted) Icon(Icons.Rounded.Check, contentDescription = null) },
                                onClick = {
                                    onToggleDeduplicate()
                                    showFilterMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Lọc ký tự rác") },
                                trailingIcon = { if (strictFilterExtracted) Icon(Icons.Rounded.Check, contentDescription = null) },
                                onClick = {
                                    onToggleStrictFilter()
                                    showFilterMenu = false
                                }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (activeFilter == SingleViewFilter.NODES) showAddNodeDialog = true
                            else showAddFunctionDialog = true
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_function_button"),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = if (activeFilter == SingleViewFilter.NODES) Icons.Rounded.Add else Icons.Rounded.Code,
                            contentDescription = stringResource(R.string.action_add_function),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Thêm", maxLines = 1)
                    }
                }
            }

            // Single clean pill filter bar
            item(key = "filter_strip") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleViewFilter.entries.forEach { filter ->
                        val count = when (filter) {
                            SingleViewFilter.ALL -> extractedEntries.size
                            SingleViewFilter.FUNCTION -> counts[ExtractedSymbolKind.FUNCTION] ?: 0
                            SingleViewFilter.SHADER -> counts[ExtractedSymbolKind.SHADER] ?: 0
                            SingleViewFilter.PATH -> counts[ExtractedSymbolKind.PATH] ?: 0
                            SingleViewFilter.STRING -> counts[ExtractedSymbolKind.STRING] ?: 0
                            SingleViewFilter.NODES -> bundle.nodes.size
                            SingleViewFilter.BLOCKS -> bundle.blocks.size
                        }
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text("${filter.label} ($count)", maxLines = 1) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                    if (isExtracting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
            }

            // Content body
            when (activeFilter) {
                SingleViewFilter.NODES -> {
                    items(filteredNodes, key = { it.id }) { node ->
                        CompactNodeCard(node = node, onClick = { onOpenNode(node.id) })
                    }
                }

                SingleViewFilter.BLOCKS -> {
                    if (bundle.blocks.isEmpty()) {
                        item(key = "empty_blocks") {
                            EmptyStateLine("Chế độ nhị phân thô — chưa có StorageBlock.")
                        }
                    } else {
                        itemsIndexed(bundle.blocks, key = { idx, _ -> "blk_$idx" }) { idx, block ->
                            CompactBlockCard(index = idx, block = block)
                        }
                    }
                }

                else -> {
                    if (filteredEntries.isEmpty()) {
                        item(key = "empty_entries") {
                            EmptyStateLine(
                                if (isExtracting) "Đang trích xuất nội dung…"
                                else "Không có mục phù hợp. Thử đổi từ khóa hoặc tắt \"Lọc ký tự rác\"."
                            )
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
            }
        }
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

    if (showAddNodeDialog) {
        var path by remember { mutableStateOf("config/custom_patch.json") }
        var content by remember { mutableStateOf("{\n  \"enabled\": true\n}") }
        AlertDialog(
            onDismissRequest = { showAddNodeDialog = false },
            title = { Text("Thêm Node mới") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = path,
                        onValueChange = { path = it },
                        label = { Text("Đường dẫn") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Nội dung (UTF-8)") },
                        minLines = 3,
                        maxLines = 6,
                        textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAddNodeDialog = false
                        onAddNode(path, content)
                    },
                    enabled = path.isNotBlank()
                ) { Text("Thêm") }
            },
            dismissButton = {
                TextButton(onClick = { showAddNodeDialog = false }) { Text("Hủy") }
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

    if (showBundleInfoDialog) {
        val copyText: (String, String) -> Unit = { label, value ->
            val cm = context.getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText(label, value))
            Toast.makeText(context, "Đã sao chép $label", Toast.LENGTH_SHORT).show()
        }
        AlertDialog(
            onDismissRequest = { showBundleInfoDialog = false },
            icon = { Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Thông tin kỹ thuật") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InfoLine("Tệp", bundle.fileName)
                    InfoLine("Định dạng", bundle.containerKind.label)
                    InfoLine("Kích thước gốc", UnityBundleParser.formatBytes(bundle.rawBytes.size.toLong()))
                    InfoLine("Dữ liệu đã giải nén", UnityBundleParser.formatBytes(bundle.totalNodeBytes))
                    InfoLine("Entropy", "%.4f bit/byte".format(bundle.entropy))
                    InfoLine("Mã hóa đã gỡ", bundle.cipherApplied.summary())
                    bundle.header?.let { h ->
                        InfoLine("UnityFS", "v${h.formatVersion} • ${h.unityVersion} • ${h.engineVersion}")
                        InfoLine("Nén / Cờ", "${h.compressionType.label} • flags=0x${h.flags.toString(16)} • ${bundle.blocks.size} khối")
                    }
                    bundle.ifixInfo?.let { ifix ->
                        InfoLine("IFix Magic", "${ifix.magicHex} (${if (ifix.isCompleteParse) "Đầy đủ 100%" else "${ifix.parsedByteCount}/${ifix.totalByteCount} B"})")
                        InfoLine("IFix Bridge", ifix.shortBridgeName)
                        InfoLine("VM / Extern", "${ifix.vmMethodCount} VM method (${ifix.totalInstructionCount} lệnh) • ${ifix.externMethods.size} extern method • ${ifix.externTypes.size} type")
                        InfoLine("Chuỗi / Trường", "${ifix.internStringCount} chuỗi (${ifix.embeddedBase64Count} Base64) • ${ifix.fieldCount} trường (${ifix.newFieldCount} mới)")
                        if (ifix.fixMethods.isNotEmpty()) {
                            InfoLine(
                                "Hàm vá (hook)",
                                ifix.fixMethods.joinToString("\n") { "${it.displaySignature} → VM#${it.vmMethodId}" }
                            )
                        }
                    }
                    serializedInfo?.let { sf ->
                        InfoLine("SerializedFile", "v${sf.version} • ${sf.targetPlatformName} • ${sf.typeCount} type • TypeTree=${if (sf.enableTypeTree) "Bật" else "Tắt"}")
                    }
                    bundle.tilde3dInfo?.let { t3d ->
                        InfoLine("Gói ~3D", "${t3d.logicalName} (${t3d.encodedHash})")
                        t3d.decodedHashHex?.let { hex ->
                            CopyableInfoLine("Hash ~3D", hex) { copyText("Hash ~3D", hex) }
                        }
                    }
                    CopyableInfoLine("SHA-256", bundle.sha256) { copyText("SHA-256", bundle.sha256) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBundleInfoDialog = false }) { Text("Đóng") }
            }
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun CopyableInfoLine(label: String, value: String, onCopy: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onCopy)
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onCopy) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Sao chép $label",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun EmptyStateLine(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(20.dp)
        )
    }
}

@Composable
private fun CompactNodeCard(node: BundleNode, onClick: () -> Unit) {
    val ext = LocalHyperLockColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("node_card_${node.displayName}"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (node.isModified) ext.warning.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NodeTypeAvatar(contentType = node.contentType)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = node.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (node.isModified) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(ext.warning))
                    }
                }
                Text(
                    text = "${node.contentType.badge} • ${UnityBundleParser.formatBytes(node.size.toLong())} • 0x%06X".format(node.originalOffset),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = ext.textMuted
                )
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
private fun CompactBlockCard(index: Int, block: StorageBlock) {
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
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusPill(
                text = "#$index",
                containerColor = ext.codeBackground,
                contentColor = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${UnityBundleParser.formatBytes(block.compressedSize.toLong())} → ${UnityBundleParser.formatBytes(block.uncompressedSize.toLong())}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily)
                )
                Text(
                    text = "flags=0x%02X • $ratio%%".format(block.flags),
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
