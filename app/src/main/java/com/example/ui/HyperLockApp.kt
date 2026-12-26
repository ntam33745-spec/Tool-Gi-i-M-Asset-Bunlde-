package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.screens.IfixEditorScreen
import com.example.ui.screens.NodeEditorScreen
import com.example.ui.screens.SinglePageWorkspace
import com.example.ui.sheets.DecryptBottomSheet
import com.example.ui.sheets.ExportDecodedBottomSheet
import com.example.ui.sheets.RepackBottomSheet
import com.example.ui.sheets.SettingsBottomSheet
import com.example.ui.theme.HyperLockTheme
import com.example.ui.theme.LocalHyperLockColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HyperLockApp(
    viewModel: HyperLockViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val keyProfiles by viewModel.keyProfiles.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var exportingIsBundle by remember { mutableStateOf(true) }
    var replacingNodeId by remember { mutableStateOf<String?>(null) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    // Android Storage Access Framework launchers (Zero broad storage permissions)
    val openBundleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.openBundleFromUri(uri)
    }

    val replaceNodeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val nodeId = replacingNodeId
        if (uri != null && nodeId != null) {
            viewModel.replaceNodeFromUri(nodeId, uri)
        }
        replacingNodeId = null
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            viewModel.writePendingExportToUri(uri, markBundleSaved = exportingIsBundle)
        }
    }

    val saveTextLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            viewModel.writePendingExportToUri(uri, markBundleSaved = false)
        }
    }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.writePendingExportToUri(uri, markBundleSaved = false)
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    HyperLockTheme(themeMode = settings.themeMode) {
        val ext = LocalHyperLockColors.current
        val currentBundle = uiState.currentBundle
        val activeNode = currentBundle?.nodes?.find { it.id == uiState.editingNodeId }
        val activeIfixNode = currentBundle?.nodes?.find { it.id == uiState.ifixEditorNodeId }

        Box(modifier = Modifier.fillMaxSize()) {
            if (activeIfixNode != null) {
                IfixEditorScreen(
                    node = activeIfixNode,
                    onBack = viewModel::closeIfixEditor,
                    onCommitBytes = { bytes, msg ->
                        viewModel.updateNodeData(activeIfixNode.id, bytes, msg)
                    },
                    onExportStandaloneBytes = { suggestedName, bytes ->
                        exportingIsBundle = false
                        viewModel.prepareRawBytesExport(bytes, suggestedName)
                        saveDocumentLauncher.launch(suggestedName)
                    }
                )
            } else if (activeNode != null) {
                NodeEditorScreen(
                    node = activeNode,
                    hexBytesPerRow = settings.hexBytesPerRow,
                    onBack = viewModel::closeNodeEditor,
                    onCommitBytes = { bytes, msg -> viewModel.updateNodeData(activeNode.id, bytes, msg) },
                    onPatchString = { offset, orig, repl, fixed, replaceAll ->
                        viewModel.patchStringInNode(activeNode.id, offset, orig, repl, fixed, replaceAll)
                    },
                    onAddFunctionOrWord = { name, value, mode, fixed ->
                        viewModel.addCustomFunctionOrWord(name, value, activeNode.id, mode, fixed)
                    },
                    onReplaceWithFile = {
                        replacingNodeId = activeNode.id
                        replaceNodeLauncher.launch(arrayOf("*/*"))
                    },
                    onExportNode = {
                        exportingIsBundle = false
                        viewModel.prepareNodeExport(activeNode)
                        saveDocumentLauncher.launch(activeNode.displayName)
                    },
                    onRenameNode = { viewModel.renameNode(activeNode.id, it) },
                    onDeleteNode = { viewModel.deleteNode(activeNode.id) }
                )
            } else {
                // Allow hardware/gesture back from an opened bundle back to the clean upload view
                BackHandler(enabled = currentBundle != null) {
                    viewModel.closeCurrentBundle()
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            ),
                            navigationIcon = {
                                if (currentBundle != null) {
                                    IconButton(
                                        onClick = { viewModel.closeCurrentBundle() },
                                        modifier = Modifier.testTag("close_bundle_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = stringResource(R.string.cd_back)
                                        )
                                    }
                                }
                            },
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (currentBundle == null) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shield,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            },
                            actions = {
                                if (currentBundle != null) {
                                    IconButton(
                                        onClick = { showExportSheet = true },
                                        modifier = Modifier.testTag("topbar_export_decoded_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = "Xuất file đã giải mã",
                                            tint = ext.verified
                                        )
                                    }
                                    IconButton(
                                        onClick = { openBundleLauncher.launch(arrayOf("*/*")) },
                                        modifier = Modifier.testTag("topbar_open_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOpen,
                                            contentDescription = stringResource(R.string.action_upload_subtitle),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.setDecryptSheetVisible(true) },
                                        modifier = Modifier.testTag("topbar_decrypt_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Key,
                                            contentDescription = stringResource(R.string.action_decrypt)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showSettingsSheet = true },
                                    modifier = Modifier.testTag("topbar_settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = stringResource(R.string.nav_settings)
                                    )
                                }
                            }
                        )
                    },
                    floatingActionButton = {
                        if (currentBundle != null) {
                            val dirty = currentBundle.hasUnsavedChanges
                            ExtendedFloatingActionButton(
                                onClick = { viewModel.setRepackSheetVisible(true) },
                                containerColor = if (dirty) ext.warning else MaterialTheme.colorScheme.primary,
                                contentColor = if (dirty) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary,
                                icon = { Icon(Icons.Rounded.Save, contentDescription = null) },
                                text = {
                                    Text(
                                        text = if (dirty) "Lưu thay đổi" else "Đóng gói & Lưu",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                modifier = Modifier.testTag("repack_save_fab")
                            )
                        }
                    }
                ) { innerPadding ->
                    Crossfade(
                        targetState = currentBundle,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        label = "single_page_crossfade"
                    ) { targetBundle ->
                        SinglePageWorkspace(
                            bundle = targetBundle,
                            history = history,
                            extractedEntries = uiState.extractedEntries,
                            serializedInfo = uiState.serializedInfo,
                            isExtracting = uiState.isExtracting,
                            deduplicateExtracted = uiState.deduplicateExtracted,
                            strictFilterExtracted = uiState.strictFilterExtracted,
                            onPickFile = { openBundleLauncher.launch(arrayOf("*/*")) },
                            onCreateSample = { viewModel.loadSampleBundle(encryptedXor = false) },
                            onCreateLockedSample = { viewModel.loadSampleBundle(encryptedXor = true) },
                            onCreateIfixTemplate = { viewModel.createNewIfixTemplate() },
                            onOpenIfixEditor = { viewModel.openIfixEditor() },
                            onOpenHistory = { viewModel.reopenHistoryItem(it) },
                            onDeleteHistory = { viewModel.deleteHistoryItem(it) },
                            onOpenDecryptSheet = { viewModel.setDecryptSheetVisible(true) },
                            onOpenExportSheet = { showExportSheet = true },
                            onRunAutoScan = {
                                viewModel.runAutoScan()
                                viewModel.setDecryptSheetVisible(true)
                            },
                            onOpenNode = { viewModel.openNodeEditor(it) },
                            onAddNode = { path, text -> viewModel.addNewNode(path, text) },
                            onPatchEntry = { entry, replacement, keepFixed, replaceAll ->
                                viewModel.patchStringInNode(
                                    nodeId = entry.nodeId,
                                    targetOffset = entry.offset,
                                    originalText = entry.value,
                                    replacementText = replacement,
                                    keepLengthFixed = keepFixed,
                                    replaceAll = replaceAll
                                )
                            },
                            onAddFunctionOrWord = { name, value, targetNodeId, mode, keepFixed ->
                                viewModel.addCustomFunctionOrWord(name, value, targetNodeId, mode, keepFixed)
                            },
                            onToggleDeduplicate = { viewModel.toggleDeduplicateExtracted() },
                            onToggleStrictFilter = { viewModel.toggleStrictFilterExtracted() }
                        )
                    }
                }
            }

            // Decrypt Bottom Sheet
            if (uiState.showDecryptSheet && currentBundle != null) {
                DecryptBottomSheet(
                    candidates = uiState.scanCandidates,
                    savedProfiles = keyProfiles,
                    onDismiss = { viewModel.setDecryptSheetVisible(false) },
                    onRunAutoScan = { viewModel.runAutoScan() },
                    onApplyCipher = { viewModel.applyCipher(it, closeSheet = true) },
                    onApplyProfile = { viewModel.applyKeyProfile(it) },
                    onSaveProfile = { name, config, note -> viewModel.saveKeyProfile(name, config, note) },
                    onDeleteProfile = { viewModel.deleteKeyProfile(it) }
                )
            }

            // Repack Bottom Sheet
            if (uiState.showRepackSheet && currentBundle != null) {
                RepackBottomSheet(
                    bundle = currentBundle,
                    defaultCompression = settings.defaultCompression,
                    onDismiss = { viewModel.setRepackSheetVisible(false) },
                    onConfirmRepack = { compression, wrapCipher ->
                        exportingIsBundle = true
                        viewModel.prepareRepackExport(compression, wrapCipher) { suggestedName ->
                            saveDocumentLauncher.launch(suggestedName)
                        }
                    }
                )
            }

            // Export Decoded File Bottom Sheet
            if (showExportSheet && currentBundle != null) {
                ExportDecodedBottomSheet(
                    bundle = currentBundle,
                    extractedCount = uiState.extractedEntries.size,
                    onDismiss = { showExportSheet = false },
                    onExportDecryptedUnityFs = {
                        showExportSheet = false
                        exportingIsBundle = false
                        viewModel.prepareDecryptedUnityFsExport { suggestedName, _ ->
                            saveDocumentLauncher.launch(suggestedName)
                        }
                    },
                    onExportRawNode = { node ->
                        showExportSheet = false
                        exportingIsBundle = false
                        viewModel.prepareNodeExport(node)
                        saveDocumentLauncher.launch(node.displayName)
                    },
                    onExportTextReport = {
                        showExportSheet = false
                        viewModel.prepareExtractedTextExport { suggestedName, _ ->
                            saveTextLauncher.launch(suggestedName)
                        }
                    },
                    onExportJsonReport = {
                        showExportSheet = false
                        viewModel.prepareExtractedJsonExport { suggestedName, _ ->
                            saveJsonLauncher.launch(suggestedName)
                        }
                    }
                )
            }

            // Compact Settings Bottom Sheet
            if (showSettingsSheet) {
                SettingsBottomSheet(
                    settings = settings,
                    hasHistory = history.isNotEmpty(),
                    onDismiss = { showSettingsSheet = false },
                    onSetThemeMode = { viewModel.setThemeMode(it) },
                    onSetDefaultCompression = { viewModel.setDefaultCompression(it) },
                    onSetHexWidth = { viewModel.setHexBytesPerRow(it) },
                    onSetAutoScan = { viewModel.setAutoScanOnOpen(it) },
                    onClearHistory = { viewModel.clearAllHistory() }
                )
            }

            // Blocking Busy Overlay
            if (uiState.isBusy) {
                val blockerSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f))
                        .clickable(
                            interactionSource = blockerSource,
                            indication = null,
                            onClick = {}
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 8.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = uiState.busyMessage ?: "Đang xử lý...",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }
        }
    }
}
