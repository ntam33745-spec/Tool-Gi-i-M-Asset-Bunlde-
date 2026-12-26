package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BundleHistoryEntity
import com.example.data.HyperLockDatabase
import com.example.data.HyperLockRepository
import com.example.data.HyperLockSettings
import com.example.data.KeyProfileEntity
import com.example.data.PreferencesManager
import com.example.engine.BundleNode
import com.example.engine.CipherConfig
import com.example.engine.CipherEngine
import com.example.engine.CipherMode
import com.example.engine.CompressionType
import com.example.engine.ContainerKind
import com.example.engine.ExtractedEntry
import com.example.engine.IfixCodec
import com.example.engine.IfixPatchParser
import com.example.engine.NodeContentType
import com.example.engine.ParsedBundle
import com.example.engine.ScanCandidate
import com.example.engine.SerializedFileInfo
import com.example.engine.UnityBundleParser
import com.example.engine.UnityBundleWriter
import org.json.JSONArray
import org.json.JSONObject
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AppTab {
    VAULT, INSPECTOR, KEYS, SETTINGS
}

enum class EditorMode {
    TEXT, STRINGS, HEX
}

enum class AddSymbolMode {
    PATCH_NODE,
    FIND_AND_REPLACE,
    APPEND_RAW
}

data class HyperLockUiState(
    val activeTab: AppTab = AppTab.VAULT,
    val currentBundle: ParsedBundle? = null,
    val originalFileBytes: ByteArray? = null,
    val currentSampleMode: Boolean = false,
    val currentSampleEncrypted: Boolean = false,
    val editingNodeId: String? = null,
    val ifixEditorNodeId: String? = null,
    val extractedEntries: List<ExtractedEntry> = emptyList(),
    val serializedInfo: SerializedFileInfo? = null,
    val isExtracting: Boolean = false,
    val deduplicateExtracted: Boolean = true,
    val strictFilterExtracted: Boolean = true,
    val scanCandidates: List<ScanCandidate> = emptyList(),
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val snackbarMessage: String? = null,
    val showDecryptSheet: Boolean = false,
    val showRepackSheet: Boolean = false
)

class HyperLockViewModel(application: Application) : AndroidViewModel(application) {

    private val db = HyperLockDatabase.getInstance(application)
    private val repository = HyperLockRepository(db.dao())
    private val prefs = PreferencesManager(application)

    private val _uiState = MutableStateFlow(HyperLockUiState())
    val uiState: StateFlow<HyperLockUiState> = _uiState.asStateFlow()

    val history: StateFlow<List<BundleHistoryEntity>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val keyProfiles: StateFlow<List<KeyProfileEntity>> = repository.keyProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<HyperLockSettings> = prefs.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HyperLockSettings())

    private var pendingExportBytes: ByteArray? = null
    private var pendingExportSuccessMsg: String? = null

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab, editingNodeId = null) }
    }

    fun openNodeEditor(nodeId: String) {
        _uiState.update { it.copy(editingNodeId = nodeId, ifixEditorNodeId = null) }
    }

    fun closeNodeEditor() {
        _uiState.update { it.copy(editingNodeId = null) }
    }

    fun openIfixEditor(nodeId: String? = null) {
        val bundle = _uiState.value.currentBundle ?: return
        val target = nodeId?.let { id -> bundle.nodes.find { it.id == id } }
            ?: bundle.nodes.firstOrNull { it.contentType == NodeContentType.IFIX }
            ?: return
        _uiState.update { it.copy(ifixEditorNodeId = target.id, editingNodeId = null) }
    }

    fun closeIfixEditor() {
        _uiState.update { it.copy(ifixEditorNodeId = null) }
    }

    fun createNewIfixTemplate() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Đang tạo tệp IFix mẫu...") }
            try {
                val bytes = withContext(Dispatchers.Default) {
                    IfixCodec.encode(IfixCodec.createTemplateDocument())
                }
                val parsed = withContext(Dispatchers.Default) {
                    UnityBundleParser.parse("Assembly-CSharp-patch.bytes", null, bytes)
                }
                val extracted = withContext(Dispatchers.Default) {
                    UnityBundleParser.extractAllEntries(
                        bundle = parsed,
                        deduplicate = _uiState.value.deduplicateExtracted,
                        strictFilter = _uiState.value.strictFilterExtracted
                    )
                }
                repository.recordBundle(parsed, isSample = false, sampleEncrypted = false)
                _uiState.update {
                    it.copy(
                        currentBundle = parsed,
                        originalFileBytes = bytes,
                        currentSampleMode = false,
                        currentSampleEncrypted = false,
                        extractedEntries = extracted,
                        serializedInfo = null,
                        isExtracting = false,
                        scanCandidates = emptyList(),
                        editingNodeId = null,
                        ifixEditorNodeId = parsed.nodes.firstOrNull()?.id,
                        isBusy = false,
                        busyMessage = null,
                        showDecryptSheet = false,
                        snackbarMessage = "Đã tạo tệp IFix mẫu — sẵn sàng chỉnh sửa đầy đủ"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "Lỗi tạo IFix: ${e.message}"
                    )
                }
            }
        }
    }

    fun closeCurrentBundle() {
        _uiState.update {
            it.copy(
                currentBundle = null,
                originalFileBytes = null,
                extractedEntries = emptyList(),
                serializedInfo = null,
                editingNodeId = null,
                ifixEditorNodeId = null,
                scanCandidates = emptyList(),
                showDecryptSheet = false,
                showRepackSheet = false
            )
        }
    }

    fun setDecryptSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showDecryptSheet = visible) }
        if (visible && _uiState.value.scanCandidates.isEmpty()) {
            runAutoScan()
        }
    }

    fun setRepackSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showRepackSheet = visible) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun openBundleFromUri(uri: Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Đang đọc tệp AssetBundle...") }
            try {
                try {
                    ctx.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // Some providers don't support persistable grants; transient read still succeeds.
                }

                val fileName = queryDisplayName(uri) ?: "assetbundle.bundle"
                val bytes = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Không thể mở luồng đọc tệp")
                }

                if (bytes.size > 80 * 1024 * 1024) {
                    error("Tệp vượt quá giới hạn 80 MB để chỉnh sửa an toàn trên RAM")
                }

                val autoScanEnabled = settings.value.autoScanOnOpen
                val parsed = withContext(Dispatchers.Default) {
                    UnityBundleParser.parse(fileName, uri.toString(), bytes)
                }
                val candidates = if (autoScanEnabled && !parsed.isRecognizedFormat) {
                    withContext(Dispatchers.Default) { CipherEngine.autoScan(bytes) }
                } else emptyList()

                val extracted = withContext(Dispatchers.Default) {
                    UnityBundleParser.extractAllEntries(
                        bundle = parsed,
                        deduplicate = _uiState.value.deduplicateExtracted,
                        strictFilter = _uiState.value.strictFilterExtracted
                    )
                }
                val sfInfo = withContext(Dispatchers.Default) {
                    parsed.nodes.firstOrNull { it.contentType == NodeContentType.SERIALIZED }
                        ?.let { UnityBundleParser.parseSerializedFileInfo(it.data) }
                }

                repository.recordBundle(parsed, isSample = false, sampleEncrypted = false)

                val openMsg = when {
                    parsed.isValidUnityFs -> "Giải mã xong ${parsed.fileName} — trích xuất ${extracted.size} mục"
                    parsed.containerKind == ContainerKind.IFIX -> {
                        val fixCount = parsed.ifixInfo?.fixMethods?.size ?: 0
                        val mCount = parsed.ifixInfo?.vmMethodCount ?: 0
                        "Đã đọc IFix ${parsed.fileName} — $fixCount hàm vá, $mCount VM method"
                    }
                    parsed.containerKind == ContainerKind.ZIP -> {
                        val ifixNote = parsed.ifixInfo?.let { " (IFix: ${it.fixMethods.size} hàm vá)" } ?: ""
                        "Đã mở gói ZIP (${parsed.nodes.size} tệp)$ifixNote"
                    }
                    candidates.isNotEmpty() -> "Phát hiện ${candidates.size} gợi ý giải mã tự động!"
                    else -> "Đã mở ở chế độ nhị phân / cần giải mã"
                }

                _uiState.update {
                    it.copy(
                        currentBundle = parsed,
                        originalFileBytes = bytes,
                        currentSampleMode = false,
                        currentSampleEncrypted = false,
                        extractedEntries = extracted,
                        serializedInfo = sfInfo,
                        isExtracting = false,
                        scanCandidates = candidates,
                        activeTab = AppTab.INSPECTOR,
                        editingNodeId = null,
                        isBusy = false,
                        busyMessage = null,
                        showDecryptSheet = !parsed.isRecognizedFormat && candidates.isNotEmpty(),
                        snackbarMessage = openMsg
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "Lỗi mở tệp: ${e.message ?: "không xác định"}"
                    )
                }
            }
        }
    }

    fun reopenHistoryItem(item: BundleHistoryEntity) {
        if (item.isSample) {
            loadSampleBundle(encryptedXor = item.sampleEncrypted)
            return
        }
        val uriStr = item.sourceUri
        if (uriStr.isNullOrBlank()) {
            _uiState.update { it.copy(snackbarMessage = "Đường dẫn tệp không khả dụng. Hãy mở lại tệp.") }
            return
        }
        openBundleFromUri(Uri.parse(uriStr))
    }

    fun loadSampleBundle(encryptedXor: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyMessage = if (encryptedXor) "Đang tạo tệp UnityFS mã hóa XOR..." else "Đang tạo tệp UnityFS mẫu..."
                )
            }
            try {
                val fileName = if (encryptedXor) "hyperlock_locked_xor5A.bundle" else "hyperlock_sample_v7.bundle"
                val bytes = withContext(Dispatchers.Default) {
                    UnityBundleWriter.createSampleBundleBytes(xorEncrypted = encryptedXor)
                }
                val parsed = withContext(Dispatchers.Default) {
                    UnityBundleParser.parse(fileName, null, bytes)
                }
                val candidates = if (encryptedXor) {
                    withContext(Dispatchers.Default) { CipherEngine.autoScan(bytes) }
                } else emptyList()

                val extracted = withContext(Dispatchers.Default) {
                    UnityBundleParser.extractAllEntries(
                        bundle = parsed,
                        deduplicate = _uiState.value.deduplicateExtracted,
                        strictFilter = _uiState.value.strictFilterExtracted
                    )
                }
                val sfInfo = withContext(Dispatchers.Default) {
                    parsed.nodes.firstOrNull { it.contentType == NodeContentType.SERIALIZED }
                        ?.let { UnityBundleParser.parseSerializedFileInfo(it.data) }
                }

                repository.recordBundle(parsed, isSample = true, sampleEncrypted = encryptedXor)

                _uiState.update {
                    it.copy(
                        currentBundle = parsed,
                        originalFileBytes = bytes,
                        currentSampleMode = true,
                        currentSampleEncrypted = encryptedXor,
                        extractedEntries = extracted,
                        serializedInfo = sfInfo,
                        isExtracting = false,
                        scanCandidates = candidates,
                        activeTab = AppTab.INSPECTOR,
                        editingNodeId = null,
                        isBusy = false,
                        busyMessage = null,
                        showDecryptSheet = encryptedXor,
                        snackbarMessage = if (encryptedXor) {
                            "Đã tạo bundle mẫu bị mã hóa XOR 0x5A — hãy bấm Giải mã!"
                        } else {
                            "Đã tạo UnityFS v7 mẫu (${extracted.size} mục trích xuất)"
                        }
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "Lỗi tạo tệp mẫu: ${e.message}"
                    )
                }
            }
        }
    }

    fun runAutoScan() {
        val raw = _uiState.value.originalFileBytes ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Đang quét chữ ký UnityFS & XOR...") }
            val found = withContext(Dispatchers.Default) { CipherEngine.autoScan(raw) }
            _uiState.update {
                it.copy(
                    scanCandidates = found,
                    isBusy = false,
                    busyMessage = null,
                    snackbarMessage = if (found.isEmpty()) {
                        "Không tìm thấy XOR 1-byte hoặc offset. Thử nhập khóa thủ công."
                    } else {
                        "Tìm thấy ${found.size} ứng viên giải mã!"
                    }
                )
            }
        }
    }

    fun applyCipher(config: CipherConfig, closeSheet: Boolean = true) {
        val state = _uiState.value
        val raw = state.originalFileBytes ?: run {
            _uiState.update { it.copy(snackbarMessage = "Hãy mở một tệp AssetBundle trước.") }
            return
        }
        val current = state.currentBundle ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Đang giải mã & phân tích UnityFS...") }
            try {
                val parsed = withContext(Dispatchers.Default) {
                    UnityBundleParser.parse(current.fileName, current.sourceUri, raw, config)
                }
                val extracted = withContext(Dispatchers.Default) {
                    UnityBundleParser.extractAllEntries(
                        bundle = parsed,
                        deduplicate = _uiState.value.deduplicateExtracted,
                        strictFilter = _uiState.value.strictFilterExtracted
                    )
                }
                val sfInfo = withContext(Dispatchers.Default) {
                    parsed.nodes.firstOrNull { it.contentType == NodeContentType.SERIALIZED }
                        ?.let { UnityBundleParser.parseSerializedFileInfo(it.data) }
                }

                repository.recordBundle(
                    parsed,
                    isSample = state.currentSampleMode,
                    sampleEncrypted = state.currentSampleEncrypted
                )
                _uiState.update {
                    it.copy(
                        currentBundle = parsed,
                        extractedEntries = extracted,
                        serializedInfo = sfInfo,
                        isExtracting = false,
                        isBusy = false,
                        busyMessage = null,
                        activeTab = AppTab.INSPECTOR,
                        showDecryptSheet = if (closeSheet && parsed.isRecognizedFormat) false else it.showDecryptSheet,
                        snackbarMessage = if (parsed.isRecognizedFormat) {
                            "Giải mã thành công (${parsed.containerKind.label})! Trích xuất ${extracted.size} mục từ ${parsed.nodes.size} node."
                        } else {
                            "Đã áp dụng ${config.summary()}, nhưng chưa thấy chữ ký UnityFS / IFix / ZIP."
                        }
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "Lỗi giải mã: ${e.message ?: "khóa không hợp lệ"}"
                    )
                }
            }
        }
    }

    fun toggleDeduplicateExtracted() {
        _uiState.update { it.copy(deduplicateExtracted = !it.deduplicateExtracted) }
        refreshExtractedEntries()
    }

    fun toggleStrictFilterExtracted() {
        _uiState.update { it.copy(strictFilterExtracted = !it.strictFilterExtracted) }
        refreshExtractedEntries()
    }

    private fun refreshExtractedEntries() {
        val bundle = _uiState.value.currentBundle ?: return
        val dedup = _uiState.value.deduplicateExtracted
        val strict = _uiState.value.strictFilterExtracted
        viewModelScope.launch {
            _uiState.update { it.copy(isExtracting = true) }
            val extracted = withContext(Dispatchers.Default) {
                UnityBundleParser.extractAllEntries(
                    bundle = bundle,
                    deduplicate = dedup,
                    strictFilter = strict
                )
            }
            val sfInfo = withContext(Dispatchers.Default) {
                bundle.nodes.firstOrNull { it.contentType == NodeContentType.SERIALIZED }
                    ?.let { UnityBundleParser.parseSerializedFileInfo(it.data) }
            }
            _uiState.update {
                it.copy(
                    extractedEntries = extracted,
                    serializedInfo = sfInfo,
                    isExtracting = false
                )
            }
        }
    }

    fun updateNodeData(nodeId: String, newBytes: ByteArray, message: String = "Đã cập nhật node") {
        _uiState.update { state ->
            val bundle = state.currentBundle ?: return@update state
            val updatedNodes = bundle.nodes.map { node ->
                if (node.id == nodeId) {
                    node.copy(
                        data = newBytes,
                        contentType = UnityBundleParser.detectContentType(node.path, newBytes),
                        isModified = true
                    )
                } else node
            }
            val updatedIfixInfo = updatedNodes.firstOrNull { it.contentType == NodeContentType.IFIX }
                ?.let { IfixPatchParser.parse(it.data) }
            state.copy(
                currentBundle = bundle.copy(
                    nodes = updatedNodes,
                    hasUnsavedChanges = true,
                    ifixInfo = updatedIfixInfo
                ),
                snackbarMessage = message
            )
        }
        refreshExtractedEntries()
    }

    fun patchStringInNode(
        nodeId: String,
        targetOffset: Int,
        originalText: String,
        replacementText: String,
        keepLengthFixed: Boolean,
        replaceAll: Boolean = false
    ) {
        val bundle = _uiState.value.currentBundle ?: return
        val node = bundle.nodes.find { it.id == nodeId } ?: return
        if (node.contentType == NodeContentType.IFIX) {
            val (updatedIfix, count) = IfixPatchParser.patchInternStrings(
                bytes = node.data,
                original = originalText,
                replacement = replacementText,
                targetContentOffset = targetOffset,
                replaceAll = replaceAll
            )
            if (count > 0) {
                updateNodeData(
                    nodeId = nodeId,
                    newBytes = updatedIfix,
                    message = "Đã sửa $count chuỗi IFix (đã cập nhật độ dài 7-bit)"
                )
                return
            }
            if (originalText.startsWith("FIX: ")) {
                _uiState.update { it.copy(snackbarMessage = "Mục FIX là metadata hook — chỉ sửa được chuỗi trong bảng internStrings.") }
                return
            }
        }
        if (replaceAll) {
            val (newData, count) = UnityBundleParser.patchAllOccurrences(
                data = node.data,
                original = originalText,
                replacement = replacementText,
                keepLengthFixed = keepLengthFixed
            )
            if (count == 0) {
                _uiState.update { it.copy(snackbarMessage = "Không tìm thấy \"$originalText\" trong node.") }
                return
            }
            updateNodeData(
                nodeId = nodeId,
                newBytes = newData,
                message = "Đã sửa $count vị trí \"$originalText\" → \"$replacementText\""
            )
            return
        }

        val oldBytes = originalText.toByteArray(Charsets.UTF_8)
        val rawNew = replacementText.toByteArray(Charsets.UTF_8)

        val newData = if (keepLengthFixed) {
            val copy = node.data.copyOf()
            val maxLen = oldBytes.size
            for (i in 0 until maxLen) {
                val idx = targetOffset + i
                if (idx >= copy.size) break
                copy[idx] = if (i < rawNew.size) rawNew[i] else 0x00
            }
            copy
        } else {
            val end = (targetOffset + oldBytes.size).coerceIn(targetOffset, node.data.size)
            val prefix = node.data.copyOfRange(0, targetOffset.coerceIn(0, node.data.size))
            val suffix = node.data.copyOfRange(end, node.data.size)
            prefix + rawNew + suffix
        }

        updateNodeData(
            nodeId = nodeId,
            newBytes = newData,
            message = if (keepLengthFixed) "Đã vá chuỗi (giữ nguyên offset)" else "Đã thay đổi chuỗi (${rawNew.size - oldBytes.size} byte)"
        )
    }

    fun addCustomFunctionOrWord(
        symbolName: String,
        symbolValue: String,
        targetNodeId: String?,
        mode: AddSymbolMode,
        keepLengthFixed: Boolean
    ) {
        val name = symbolName.trim()
        if (name.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Vui lòng nhập tên từ / hàm.") }
            return
        }
        val bundle = _uiState.value.currentBundle ?: return
        val targetNode = bundle.nodes.find { it.id == targetNodeId } ?: bundle.nodes.firstOrNull() ?: return

        when (mode) {
            AddSymbolMode.PATCH_NODE -> {
                val patchPath = "config/hyperlock_functions.json"
                val existing = bundle.nodes.find { it.path == patchPath }
                val jsonObj = try {
                    if (existing != null) JSONObject(existing.data.decodeToString()) else JSONObject()
                } catch (_: Exception) {
                    JSONObject()
                }
                jsonObj.put(name, symbolValue)
                val bytes = jsonObj.toString(2).toByteArray(Charsets.UTF_8)

                if (existing != null) {
                    updateNodeData(existing.id, bytes, "Đã cập nhật từ/hàm \"$name\" trong $patchPath")
                } else {
                    val newNode = BundleNode(
                        id = "patch_${UUID.randomUUID().toString().take(8)}",
                        path = patchPath,
                        originalOffset = 0L,
                        flags = 4,
                        data = bytes,
                        contentType = NodeContentType.JSON,
                        isModified = true
                    )
                    _uiState.update { state ->
                        val cur = state.currentBundle ?: return@update state
                        state.copy(
                            currentBundle = cur.copy(
                                nodes = cur.nodes + newNode,
                                hasUnsavedChanges = true
                            ),
                            snackbarMessage = "Đã thêm từ/hàm \"$name\" vào $patchPath"
                        )
                    }
                    refreshExtractedEntries()
                }
            }

            AddSymbolMode.FIND_AND_REPLACE -> {
                patchStringInNode(
                    nodeId = targetNode.id,
                    targetOffset = 0,
                    originalText = name,
                    replacementText = symbolValue,
                    keepLengthFixed = keepLengthFixed,
                    replaceAll = true
                )
            }

            AddSymbolMode.APPEND_RAW -> {
                val entryText = if (targetNode.contentType == NodeContentType.TEXT || targetNode.contentType == NodeContentType.JSON) {
                    "\n$name=$symbolValue"
                } else {
                    "$name=$symbolValue"
                }
                val suffix = if (targetNode.contentType == NodeContentType.TEXT || targetNode.contentType == NodeContentType.JSON) {
                    entryText.toByteArray(Charsets.UTF_8)
                } else {
                    byteArrayOf(0x00) + entryText.toByteArray(Charsets.UTF_8) + byteArrayOf(0x00)
                }
                updateNodeData(
                    nodeId = targetNode.id,
                    newBytes = targetNode.data + suffix,
                    message = "Đã chèn \"$name\" vào cuối ${targetNode.displayName}"
                )
            }
        }
    }

    fun renameNode(nodeId: String, newPath: String) {
        val trimmed = newPath.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { state ->
            val bundle = state.currentBundle ?: return@update state
            val updated = bundle.nodes.map { node ->
                if (node.id == nodeId) {
                    node.copy(
                        path = trimmed,
                        contentType = UnityBundleParser.detectContentType(trimmed, node.data),
                        isModified = true
                    )
                } else node
            }
            state.copy(
                currentBundle = bundle.copy(nodes = updated, hasUnsavedChanges = true),
                snackbarMessage = "Đã đổi tên thành $trimmed"
            )
        }
        refreshExtractedEntries()
    }

    fun addNewNode(path: String, initialText: String) {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return
        val bytes = initialText.toByteArray(Charsets.UTF_8)
        val newNode = BundleNode(
            id = "new_${UUID.randomUUID().toString().take(8)}",
            path = trimmed,
            originalOffset = 0L,
            flags = 4,
            data = bytes,
            contentType = UnityBundleParser.detectContentType(trimmed, bytes),
            isModified = true
        )
        _uiState.update { state ->
            val bundle = state.currentBundle ?: return@update state
            state.copy(
                currentBundle = bundle.copy(
                    nodes = bundle.nodes + newNode,
                    hasUnsavedChanges = true
                ),
                editingNodeId = newNode.id,
                snackbarMessage = "Đã thêm node $trimmed"
            )
        }
        refreshExtractedEntries()
    }

    fun deleteNode(nodeId: String) {
        var deleted = false
        _uiState.update { state ->
            val bundle = state.currentBundle ?: return@update state
            if (bundle.nodes.size <= 1) {
                return@update state.copy(snackbarMessage = "Bundle phải còn ít nhất 1 node.")
            }
            deleted = true
            state.copy(
                currentBundle = bundle.copy(
                    nodes = bundle.nodes.filterNot { it.id == nodeId },
                    hasUnsavedChanges = true
                ),
                editingNodeId = if (state.editingNodeId == nodeId) null else state.editingNodeId,
                snackbarMessage = "Đã xóa node khỏi bundle"
            )
        }
        if (deleted) refreshExtractedEntries()
    }

    fun replaceNodeFromUri(nodeId: String, uri: Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Không đọc được tệp thay thế")
                }
                val fileName = queryDisplayName(uri) ?: "data.bin"
                updateNodeData(nodeId, bytes, "Đã thay thế bằng $fileName (${UnityBundleParser.formatBytes(bytes.size.toLong())})")
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = "Lỗi thay thế: ${e.message}") }
            }
        }
    }

    fun prepareNodeExport(node: BundleNode) {
        pendingExportBytes = node.data
        pendingExportSuccessMsg = "Đã xuất ${node.displayName} (${UnityBundleParser.formatBytes(node.size.toLong())})"
    }

    fun prepareRawBytesExport(bytes: ByteArray, fileName: String) {
        pendingExportBytes = bytes
        pendingExportSuccessMsg = "Đã xuất $fileName (${UnityBundleParser.formatBytes(bytes.size.toLong())})"
    }

    fun prepareDecryptedUnityFsExport(onReady: (suggestedFileName: String, mimeType: String) -> Unit) {
        val bundle = _uiState.value.currentBundle ?: return
        val targetVersion = bundle.header?.formatVersion?.coerceIn(6, 8) ?: 7
        val needsPadding = bundle.header?.needsPaddingAtStart ?: false
        val trailing = bundle.trailingBytes
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyMessage = when (bundle.containerKind) {
                        ContainerKind.ZIP -> "Đang đóng gói lại tệp ZIP..."
                        ContainerKind.IFIX -> "Đang xuất bản vá IFix (.bytes)..."
                        else -> "Đang xuất tệp UnityFS đã giải mã..."
                    }
                )
            }
            try {
                val outBytes = withContext(Dispatchers.Default) {
                    when (bundle.containerKind) {
                        ContainerKind.ZIP -> IfixPatchParser.buildZipArchive(bundle.nodes, compress = true)
                        ContainerKind.IFIX -> bundle.nodes.firstOrNull()?.data ?: bundle.rawBytes
                        else -> {
                            if (bundle.isValidUnityFs || bundle.nodes.size > 1) {
                                UnityBundleWriter.buildUnityFs(
                                    nodes = bundle.nodes,
                                    unityVersion = bundle.header?.unityVersion ?: "5.x.x",
                                    engineVersion = bundle.header?.engineVersion ?: "2022.3.20f1",
                                    compression = CompressionType.NONE,
                                    wrapCipher = CipherConfig(),
                                    formatVersion = targetVersion,
                                    needsPaddingAtStart = needsPadding,
                                    trailingBytes = trailing
                                )
                            } else {
                                bundle.nodes.firstOrNull()?.data ?: bundle.rawBytes
                            }
                        }
                    }
                }
                pendingExportBytes = outBytes
                pendingExportSuccessMsg = "Đã xuất bản giải mã (${UnityBundleParser.formatBytes(outBytes.size.toLong())})"
                val baseName = bundle.tilde3dInfo?.logicalName
                    ?: bundle.fileName.substringBeforeLast('.').ifBlank { "assetbundle" }
                val suggested = when (bundle.containerKind) {
                    ContainerKind.ZIP -> "${baseName}_edited.zip"
                    ContainerKind.IFIX -> "${baseName}_edited.bytes"
                    else -> "${baseName}_decrypted.bundle"
                }
                _uiState.update { it.copy(isBusy = false, busyMessage = null) }
                onReady(suggested, "application/octet-stream")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "Lỗi xuất bản giải mã: ${e.message}"
                    )
                }
            }
        }
    }

    fun prepareExtractedTextExport(onReady: (suggestedFileName: String, mimeType: String) -> Unit) {
        val state = _uiState.value
        val bundle = state.currentBundle ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Đang tạo tệp báo cáo .txt...") }
            try {
                val entries = state.extractedEntries.ifEmpty {
                    withContext(Dispatchers.Default) {
                        UnityBundleParser.extractAllEntries(
                            bundle = bundle,
                            deduplicate = state.deduplicateExtracted,
                            strictFilter = state.strictFilterExtracted
                        )
                    }
                }
                val bytes = withContext(Dispatchers.Default) {
                    buildExtractedTextReport(bundle, state.serializedInfo, entries).toByteArray(Charsets.UTF_8)
                }
                pendingExportBytes = bytes
                pendingExportSuccessMsg = "Đã xuất ${entries.size} mục ra tệp .txt (${UnityBundleParser.formatBytes(bytes.size.toLong())})"
                val baseName = bundle.tilde3dInfo?.logicalName
                    ?: bundle.fileName.substringBeforeLast('.').ifBlank { "assetbundle" }
                _uiState.update { it.copy(isBusy = false, busyMessage = null) }
                onReady("${baseName}_extracted.txt", "text/plain")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "Lỗi xuất .txt: ${e.message}"
                    )
                }
            }
        }
    }

    fun prepareExtractedJsonExport(onReady: (suggestedFileName: String, mimeType: String) -> Unit) {
        val state = _uiState.value
        val bundle = state.currentBundle ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Đang tạo tệp trích xuất .json...") }
            try {
                val entries = state.extractedEntries.ifEmpty {
                    withContext(Dispatchers.Default) {
                        UnityBundleParser.extractAllEntries(
                            bundle = bundle,
                            deduplicate = state.deduplicateExtracted,
                            strictFilter = state.strictFilterExtracted
                        )
                    }
                }
                val bytes = withContext(Dispatchers.Default) {
                    buildExtractedJsonReport(bundle, state.serializedInfo, entries).toByteArray(Charsets.UTF_8)
                }
                pendingExportBytes = bytes
                pendingExportSuccessMsg = "Đã xuất ${entries.size} mục ra tệp .json (${UnityBundleParser.formatBytes(bytes.size.toLong())})"
                val baseName = bundle.tilde3dInfo?.logicalName
                    ?: bundle.fileName.substringBeforeLast('.').ifBlank { "assetbundle" }
                _uiState.update { it.copy(isBusy = false, busyMessage = null) }
                onReady("${baseName}_extracted.json", "application/json")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "Lỗi xuất .json: ${e.message}"
                    )
                }
            }
        }
    }

    private fun buildExtractedTextReport(
        bundle: ParsedBundle,
        sfInfo: SerializedFileInfo?,
        entries: List<ExtractedEntry>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("=== HYPERLOCK — BÁO CÁO GIẢI MÃ ASSETBUNDLE ===")
        sb.appendLine("Tệp: ${bundle.fileName}")
        bundle.tilde3dInfo?.let {
            sb.appendLine("Gói ~3D: ${it.logicalName} (${it.encodedHash})")
            it.decodedHashHex?.let { hex -> sb.appendLine("Hash giải mã: $hex") }
        }
        sb.appendLine("SHA-256: ${bundle.sha256}")
        sb.appendLine("Entropy: %.4f".format(bundle.entropy))
        sb.appendLine("Mã hóa đã gỡ: ${bundle.cipherApplied.summary()}")
        sb.appendLine()

        bundle.header?.let { h ->
            sb.appendLine("[HEADER UNITYFS]")
            sb.appendLine("  formatVersion: ${h.formatVersion}")
            sb.appendLine("  unityVersion: ${h.unityVersion}")
            sb.appendLine("  engineVersion: ${h.engineVersion}")
            sb.appendLine("  compression: ${h.compressionType.label} (flags=0x${h.flags.toString(16)})")
            sb.appendLine("  blocks: ${bundle.blocks.size}")
            sb.appendLine("  totalFileSize: ${h.totalFileSize} B")
            if (bundle.trailingBytes.isNotEmpty()) {
                sb.appendLine("  trailingPadding: ${bundle.trailingBytes.size} B")
            }
            sb.appendLine()
        }

        sfInfo?.let { sf ->
            sb.appendLine("[SERIALIZED FILE]")
            sb.appendLine("  version: ${sf.version}")
            sb.appendLine("  platform: ${sf.targetPlatformName} (${sf.targetPlatformId})")
            sb.appendLine("  unityVersion: ${sf.unityVersion}")
            sb.appendLine("  metadataSize: ${sf.metadataSize} B")
            sb.appendLine("  fileSize: ${sf.fileSize} B")
            sb.appendLine("  dataOffset: ${sf.dataOffset} B")
            sb.appendLine("  typeCount: ${sf.typeCount}")
            sb.appendLine("  enableTypeTree: ${sf.enableTypeTree}")
            sb.appendLine()
        }

        bundle.ifixInfo?.let { ifix ->
            sb.appendLine("[IFIX PATCH (INJECTFIX)]")
            sb.appendLine("  magic: ${ifix.magicHex}")
            sb.appendLine("  bridge: ${ifix.interfaceBridgeType}")
            sb.appendLine("  wrappers: ${ifix.wrappersManagerType}")
            sb.appendLine("  externTypes: ${ifix.externTypes.size}")
            sb.appendLine("  vmMethods: ${ifix.vmMethodCount} (${ifix.totalInstructionCount} instr)")
            sb.appendLine("  externMethods: ${ifix.externMethods.size}")
            sb.appendLine("  internStrings: ${ifix.internStringCount} (base64Blobs=${ifix.embeddedBase64Count})")
            sb.appendLine("  fields: ${ifix.fieldCount} (new=${ifix.newFieldCount})")
            sb.appendLine("  fixMethods (${ifix.fixMethods.size}):")
            ifix.fixMethods.forEach { fm ->
                sb.appendLine("    - ${fm.displaySignature} -> VM#${fm.vmMethodId}")
            }
            sb.appendLine()
        }

        sb.appendLine("[DANH SÁCH NODE (${bundle.nodes.size})]")
        for (node in bundle.nodes) {
            sb.appendLine("  - ${node.path} | ${node.contentType.badge} | ${node.size} B | offset=0x%06X".format(node.originalOffset))
        }
        sb.appendLine()

        sb.appendLine("[NỘI DUNG TRÍCH XUẤT (${entries.size})]")
        for (e in entries) {
            val occ = if (e.occurrences > 1) " (x${e.occurrences})" else ""
            sb.appendLine("  [${e.kind.badge}] 0x%05X | %s%s".format(e.offset, e.value, occ))
        }
        return sb.toString()
    }

    private fun buildExtractedJsonReport(
        bundle: ParsedBundle,
        sfInfo: SerializedFileInfo?,
        entries: List<ExtractedEntry>
    ): String {
        val root = JSONObject()
        root.put("fileName", bundle.fileName)
        root.put("sha256", bundle.sha256)
        root.put("entropy", bundle.entropy)
        root.put("isValidUnityFs", bundle.isValidUnityFs)
        root.put("cipherApplied", bundle.cipherApplied.summary())
        root.put("trailingBytes", bundle.trailingBytes.size)

        bundle.tilde3dInfo?.let {
            root.put(
                "tilde3d",
                JSONObject()
                    .put("logicalName", it.logicalName)
                    .put("encodedHash", it.encodedHash)
                    .put("decodedHashHex", it.decodedHashHex ?: JSONObject.NULL)
            )
        }

        bundle.header?.let { h ->
            root.put(
                "header",
                JSONObject()
                    .put("formatVersion", h.formatVersion)
                    .put("unityVersion", h.unityVersion)
                    .put("engineVersion", h.engineVersion)
                    .put("compression", h.compressionType.name)
                    .put("flagsHex", "0x${h.flags.toString(16)}")
                    .put("blockCount", bundle.blocks.size)
                    .put("totalFileSize", h.totalFileSize)
            )
        }

        sfInfo?.let { sf ->
            root.put(
                "serializedFile",
                JSONObject()
                    .put("version", sf.version)
                    .put("platform", sf.targetPlatformName)
                    .put("platformId", sf.targetPlatformId)
                    .put("unityVersion", sf.unityVersion)
                    .put("metadataSize", sf.metadataSize)
                    .put("fileSize", sf.fileSize)
                    .put("dataOffset", sf.dataOffset)
                    .put("typeCount", sf.typeCount)
                    .put("enableTypeTree", sf.enableTypeTree)
            )
        }

        root.put("containerKind", bundle.containerKind.name)
        bundle.ifixInfo?.let { ifix ->
            val fixArr = JSONArray()
            ifix.fixMethods.forEach { fm ->
                fixArr.put(
                    JSONObject()
                        .put("declaringType", fm.declaringType)
                        .put("methodName", fm.methodName)
                        .put("vmMethodId", fm.vmMethodId)
                        .put("isGeneric", fm.isGeneric)
                )
            }
            root.put(
                "ifix",
                JSONObject()
                    .put("magic", ifix.magicHex)
                    .put("bridgeType", ifix.interfaceBridgeType)
                    .put("wrappersManager", ifix.wrappersManagerType)
                    .put("externTypeCount", ifix.externTypes.size)
                    .put("vmMethodCount", ifix.vmMethodCount)
                    .put("instructionCount", ifix.totalInstructionCount)
                    .put("externMethodCount", ifix.externMethods.size)
                    .put("internStringCount", ifix.internStringCount)
                    .put("embeddedBase64Count", ifix.embeddedBase64Count)
                    .put("fieldCount", ifix.fieldCount)
                    .put("newFieldCount", ifix.newFieldCount)
                    .put("fixMethods", fixArr)
            )
        }

        val nodesArr = JSONArray()
        bundle.nodes.forEach { n ->
            nodesArr.put(
                JSONObject()
                    .put("path", n.path)
                    .put("type", n.contentType.badge)
                    .put("size", n.size)
                    .put("offset", n.originalOffset)
                    .put("isModified", n.isModified)
            )
        }
        root.put("nodes", nodesArr)

        val entriesArr = JSONArray()
        entries.forEach { e ->
            entriesArr.put(
                JSONObject()
                    .put("kind", e.kind.name)
                    .put("node", e.nodeName)
                    .put("offsetHex", "0x%05X".format(e.offset))
                    .put("occurrences", e.occurrences)
                    .put("value", e.value)
            )
        }
        root.put("extracted", entriesArr)
        return root.toString(2)
    }

    fun prepareRepackExport(
        compression: CompressionType,
        wrapCipher: CipherConfig,
        onReady: (suggestedFileName: String) -> Unit
    ) {
        val bundle = _uiState.value.currentBundle ?: return
        val targetVersion = bundle.header?.formatVersion?.coerceIn(6, 8) ?: 7
        val needsPadding = bundle.header?.needsPaddingAtStart ?: false
        val trailing = bundle.trailingBytes
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyMessage = when (bundle.containerKind) {
                        ContainerKind.ZIP -> "Đang đóng gói lại ZIP..."
                        ContainerKind.IFIX -> "Đang đóng gói lại IFix..."
                        else -> "Đang đóng gói UnityFS v$targetVersion..."
                    }
                )
            }
            try {
                val outBytes = withContext(Dispatchers.Default) {
                    val payload = when (bundle.containerKind) {
                        ContainerKind.ZIP -> IfixPatchParser.buildZipArchive(
                            bundle.nodes,
                            compress = compression != CompressionType.NONE
                        )
                        ContainerKind.IFIX -> bundle.nodes.firstOrNull()?.data ?: bundle.rawBytes
                        else -> {
                            if (bundle.isValidUnityFs || bundle.nodes.size > 1) {
                                return@withContext UnityBundleWriter.buildUnityFs(
                                    nodes = bundle.nodes,
                                    unityVersion = bundle.header?.unityVersion ?: "5.x.x",
                                    engineVersion = bundle.header?.engineVersion ?: "2022.3.20f1",
                                    compression = compression,
                                    wrapCipher = wrapCipher,
                                    formatVersion = targetVersion,
                                    needsPaddingAtStart = needsPadding,
                                    trailingBytes = trailing
                                )
                            }
                            bundle.nodes.firstOrNull()?.data ?: bundle.rawBytes
                        }
                    }
                    if (wrapCipher.mode != CipherMode.NONE) {
                        CipherEngine.encrypt(payload, wrapCipher)
                    } else payload
                }
                pendingExportBytes = outBytes
                val ratio = if (bundle.totalNodeBytes > 0) {
                    ((outBytes.size.toDouble() / bundle.totalNodeBytes) * 100).toInt()
                } else 100
                val lockLabel = if (wrapCipher.mode != CipherMode.NONE) " + ${wrapCipher.mode.shortLabel}" else ""
                val kindLabel = when (bundle.containerKind) {
                    ContainerKind.ZIP -> "ZIP"
                    ContainerKind.IFIX -> "IFix"
                    else -> "v$targetVersion"
                }
                pendingExportSuccessMsg = "Đã lưu $kindLabel (${UnityBundleParser.formatBytes(outBytes.size.toLong())}, $ratio%${lockLabel})"

                val t3d = bundle.tilde3dInfo
                val suggested = if (t3d != null && bundle.fileName.endsWith("~3D", ignoreCase = true)) {
                    "${t3d.logicalName}_edited.${t3d.encodedHash}"
                } else {
                    val baseName = bundle.fileName.substringBeforeLast('.')
                    val defaultExt = when (bundle.containerKind) {
                        ContainerKind.ZIP -> "zip"
                        ContainerKind.IFIX -> "bytes"
                        else -> "bundle"
                    }
                    val ext = if (bundle.fileName.contains('.')) bundle.fileName.substringAfterLast('.') else defaultExt
                    "${baseName}_edited.$ext"
                }

                _uiState.update { it.copy(isBusy = false, busyMessage = null, showRepackSheet = false) }
                onReady(suggested)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        snackbarMessage = "Lỗi đóng gói: ${e.message}"
                    )
                }
            }
        }
    }

    fun writePendingExportToUri(uri: Uri, markBundleSaved: Boolean) {
        val bytes = pendingExportBytes ?: return
        val msg = pendingExportSuccessMsg ?: "Đã lưu tệp thành công"
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(bytes)
                        stream.flush()
                    } ?: error("Không thể mở luồng ghi tệp")
                }
                pendingExportBytes = null
                _uiState.update { state ->
                    state.copy(
                        currentBundle = if (markBundleSaved) {
                            state.currentBundle?.copy(hasUnsavedChanges = false)
                        } else state.currentBundle,
                        snackbarMessage = msg
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(snackbarMessage = "Lỗi lưu tệp: ${e.message}") }
            }
        }
    }

    // --- Room History & Key Profile actions ---
    fun togglePinHistory(item: BundleHistoryEntity) {
        viewModelScope.launch { repository.togglePin(item.id, !item.isPinned) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteHistory(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _uiState.update { it.copy(snackbarMessage = "Đã xóa lịch sử tệp gần đây") }
        }
    }

    fun saveKeyProfile(name: String, config: CipherConfig, note: String = "") {
        if (name.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = "Vui lòng nhập tên hồ sơ khóa") }
            return
        }
        viewModelScope.launch {
            repository.saveKeyProfile(name, config, note)
            _uiState.update { it.copy(snackbarMessage = "Đã lưu hồ sơ khóa \"$name\"") }
        }
    }

    fun deleteKeyProfile(id: Long) {
        viewModelScope.launch { repository.deleteKeyProfile(id) }
    }

    fun applyKeyProfile(profile: KeyProfileEntity) {
        applyCipher(repository.toCipherConfig(profile), closeSheet = true)
    }

    fun profileToCipherConfig(profile: KeyProfileEntity): CipherConfig = repository.toCipherConfig(profile)

    // --- DataStore Preferences actions ---
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setDefaultCompression(type: CompressionType) {
        viewModelScope.launch { prefs.setDefaultCompression(type) }
    }

    fun setHexBytesPerRow(count: Int) {
        viewModelScope.launch { prefs.setHexBytesPerRow(count) }
    }

    fun setAutoScanOnOpen(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoScanOnOpen(enabled) }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            getApplication<Application>().contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.replace("%7E3D", "~3D", ignoreCase = true) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
