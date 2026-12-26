package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.BundleNode
import com.example.engine.IfixBase64Helper
import com.example.engine.IfixCodec
import com.example.engine.IfixDocument
import com.example.ui.theme.LocalHyperLockColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class IfixEditorTab(val label: String) {
    HEADER("Tổng quan"),
    HOOKS("Hook"),
    STRINGS("Chuỗi & Ảnh"),
    TABLES("Bảng"),
    VM("VM Bytecode")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IfixEditorScreen(
    node: BundleNode,
    onBack: () -> Unit,
    onCommitBytes: (ByteArray, String) -> Unit,
    onExportStandaloneBytes: (suggestedName: String, bytes: ByteArray) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalHyperLockColors.current

    var doc by remember(node.id, node.data) { mutableStateOf<IfixDocument?>(null) }
    var loadError by remember(node.id) { mutableStateOf(false) }
    var isDirty by remember(node.id) { mutableStateOf(false) }
    var encodedSize by remember(node.id, node.data) { mutableStateOf(node.data.size) }
    var activeTab by remember { mutableStateOf(IfixEditorTab.HEADER) }
    var replacingStringIdx by remember { mutableStateOf<Int?>(null) }
    var pendingDecodedExport by remember { mutableStateOf<ByteArray?>(null) }

    LaunchedEffect(node.id, node.data) {
        val decoded = withContext(Dispatchers.Default) { IfixCodec.decode(node.data) }
        if (decoded != null) {
            doc = decoded
            encodedSize = node.data.size
            loadError = false
            isDirty = false
        } else {
            loadError = true
        }
    }

    val replaceBase64Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetIdx = replacingStringIdx
        replacingStringIdx = null
        val curDoc = doc
        if (uri != null && targetIdx != null && curDoc != null && targetIdx in curDoc.internStrings.indices) {
            scope.launch {
                try {
                    val b64 = withContext(Dispatchers.IO) {
                        val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: error("Không đọc được tệp")
                        if (raw.size > 12 * 1024 * 1024) error("Tệp vượt quá 12 MB")
                        IfixBase64Helper.encodeBase64(raw)
                    }
                    val updated = curDoc.internStrings.toMutableList()
                    updated[targetIdx] = b64
                    val nextDoc = curDoc.copy(internStrings = updated)
                    doc = nextDoc
                    isDirty = true
                    encodedSize = withContext(Dispatchers.Default) { IfixCodec.encode(nextDoc).size }
                    Toast.makeText(context, "Đã thay chuỗi Base64 #$targetIdx", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "Lỗi thay tệp: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val exportDecodedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val bytes = pendingDecodedExport
        pendingDecodedExport = null
        if (uri != null && bytes != null) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                            ?: error("Không ghi được tệp")
                    }
                    Toast.makeText(context, "Đã xuất tệp giải mã thành công", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "Lỗi xuất: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val updateDoc: (IfixDocument) -> Unit = { next ->
        doc = next
        isDirty = true
        scope.launch {
            encodedSize = withContext(Dispatchers.Default) { IfixCodec.encode(next).size }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("ifix_editor_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Trình sửa IFix",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isDirty) {
                                Text(
                                    text = "• Chưa lưu",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.warning
                                )
                            }
                        }
                        Text(
                            text = node.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    val activeDoc = doc
                    if (activeDoc != null) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val encoded = withContext(Dispatchers.Default) { IfixCodec.encode(activeDoc) }
                                    onCommitBytes(encoded, "Đã lưu bản vá IFix (${activeDoc.fixMethods.size} hook, ${activeDoc.internStrings.size} chuỗi)")
                                    isDirty = false
                                }
                            },
                            modifier = Modifier.testTag("ifix_editor_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = "Áp dụng thay đổi IFix",
                                tint = if (isDirty) ext.warning else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val currentDoc = doc
        when {
            loadError -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Không thể giải mã tệp IFix này. Hãy kiểm tra ở trình sửa Hex.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            currentDoc == null -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    ScrollableTabRow(
                        selectedTabIndex = activeTab.ordinal,
                        edgePadding = 12.dp,
                        containerColor = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IfixEditorTab.entries.forEach { tab ->
                            Tab(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                text = {
                                    Text(
                                        text = when (tab) {
                                            IfixEditorTab.HOOKS -> "${tab.label} (${currentDoc.fixMethods.size})"
                                            IfixEditorTab.STRINGS -> "${tab.label} (${currentDoc.internStrings.size})"
                                            else -> tab.label
                                        },
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }

                    when (activeTab) {
                        IfixEditorTab.HEADER -> IfixHeaderTab(
                            doc = currentDoc,
                            encodedByteSize = encodedSize,
                            onUpdateDoc = updateDoc,
                            onExportStandaloneBytes = {
                                scope.launch {
                                    val encoded = withContext(Dispatchers.Default) { IfixCodec.encode(currentDoc) }
                                    onExportStandaloneBytes(node.displayName.ifBlank { "Assembly-CSharp-patch.bytes" }, encoded)
                                }
                            }
                        )
                        IfixEditorTab.HOOKS -> IfixHooksTab(
                            doc = currentDoc,
                            onUpdateDoc = updateDoc
                        )
                        IfixEditorTab.STRINGS -> IfixStringsTab(
                            doc = currentDoc,
                            onUpdateDoc = updateDoc,
                            onRequestReplaceBase64 = { idx ->
                                replacingStringIdx = idx
                                replaceBase64Launcher.launch(arrayOf("*/*"))
                            },
                            onExportDecodedPayload = { suggested, rawBytes ->
                                pendingDecodedExport = rawBytes
                                exportDecodedLauncher.launch(suggested)
                            }
                        )
                        IfixEditorTab.TABLES -> IfixTablesTab(
                            doc = currentDoc,
                            onUpdateDoc = updateDoc
                        )
                        IfixEditorTab.VM -> IfixVmBytecodeTab(
                            doc = currentDoc,
                            onUpdateDoc = updateDoc
                        )
                    }
                }
            }
        }
    }
}
