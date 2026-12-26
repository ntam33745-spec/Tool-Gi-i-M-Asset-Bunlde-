package com.example.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.KeyProfileEntity
import com.example.engine.CipherConfig
import com.example.engine.CipherMode
import com.example.engine.CompressionType
import com.example.engine.ParsedBundle
import com.example.engine.ScanCandidate
import com.example.engine.UnityBundleParser
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalHyperLockColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecryptBottomSheet(
    candidates: List<ScanCandidate>,
    savedProfiles: List<KeyProfileEntity>,
    onDismiss: () -> Unit,
    onRunAutoScan: () -> Unit,
    onApplyCipher: (CipherConfig) -> Unit,
    onApplyProfile: (KeyProfileEntity) -> Unit,
    onSaveProfile: (name: String, config: CipherConfig, note: String) -> Unit,
    onDeleteProfile: (Long) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = LocalHyperLockColors.current

    var mode by remember { mutableStateOf(CipherMode.XOR_HEX) }
    var key by remember { mutableStateOf("") }
    var ivHex by remember { mutableStateOf("") }
    var skipStr by remember { mutableStateOf("0") }
    var showSaveProfileDialog by remember { mutableStateOf(false) }

    val buildConfig = {
        CipherConfig(
            mode = mode,
            key = key,
            ivHex = ivHex,
            headerSkipBytes = skipStr.toIntOrNull()?.coerceAtLeast(0) ?: 0
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Giải mã AssetBundle",
                    style = MaterialTheme.typography.headlineSmall
                )
                TextButton(onClick = onRunAutoScan, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Quét lại")
                }
            }

            if (candidates.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Gợi ý tự động phát hiện:",
                        style = MaterialTheme.typography.labelLarge,
                        color = ext.verified
                    )
                    candidates.forEach { cand ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ext.verifiedContainer.copy(alpha = 0.45f))
                                .border(1.dp, ext.verified.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cand.label, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Magic: ${cand.magicPreview} • ${cand.confidence}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = ext.verified
                                )
                            }
                            Button(
                                onClick = {
                                    onApplyCipher(
                                        CipherConfig(
                                            mode = cand.mode,
                                            key = if (cand.mode == CipherMode.XOR_HEX) cand.keyOrOffset else "",
                                            headerSkipBytes = cand.headerSkipBytes
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("apply_scan_candidate_button")
                            ) {
                                Text("Giải mã")
                            }
                        }
                    }
                }
            }

            if (savedProfiles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Hồ sơ khóa đã lưu:", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        savedProfiles.forEach { profile ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { onApplyProfile(profile) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(profile.profileName, maxLines = 1)
                                }
                                IconButton(
                                    onClick = { onDeleteProfile(profile.id) },
                                    modifier = Modifier.testTag("delete_saved_profile_${profile.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Xóa hồ sơ khóa",
                                        tint = ext.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text("Giải mã thủ công:", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CipherMode.entries.filter { it != CipherMode.NONE }.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = { Text(m.shortLabel) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            if (mode == CipherMode.HEADER_SKIP || mode == CipherMode.XOR_HEX || mode == CipherMode.XOR_TEXT) {
                OutlinedTextField(
                    value = skipStr,
                    onValueChange = { if (it.all(Char::isDigit)) skipStr = it },
                    label = { Text("Bỏ qua byte đầu (Header offset)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (mode != CipherMode.HEADER_SKIP) {
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = {
                        Text(
                            when (mode) {
                                CipherMode.XOR_HEX -> "Khóa XOR Hex (VD: 5A)"
                                CipherMode.XOR_TEXT -> "Khóa XOR văn bản"
                                else -> "Khóa AES (16/24/32 byte hoặc Hex)"
                            }
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (mode == CipherMode.AES_CBC) {
                OutlinedTextField(
                    value = ivHex,
                    onValueChange = { ivHex = it },
                    label = { Text("IV Hex 16-byte (tùy chọn)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onApplyCipher(buildConfig()) },
                    enabled = mode == CipherMode.HEADER_SKIP || key.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("apply_manual_cipher_button")
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Áp dụng & Mở UnityFS", maxLines = 1)
                }

                OutlinedButton(
                    onClick = { showSaveProfileDialog = true },
                    enabled = mode == CipherMode.HEADER_SKIP || key.isNotBlank(),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("sheet_save_key_profile_button")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Lưu hồ sơ khóa", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Lưu", maxLines = 1)
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showSaveProfileDialog) {
        var profileName by remember { mutableStateOf("") }
        var profileNote by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveProfileDialog = false },
            title = { Text("Lưu hồ sơ khóa") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = profileName,
                        onValueChange = { profileName = it },
                        label = { Text("Tên hồ sơ (VD: XOR 0x5A)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_profile_name_input")
                    )
                    OutlinedTextField(
                        value = profileNote,
                        onValueChange = { profileNote = it },
                        label = { Text("Ghi chú (tùy chọn)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveProfile(profileName, buildConfig(), profileNote)
                        showSaveProfileDialog = false
                    },
                    enabled = profileName.isNotBlank(),
                    modifier = Modifier.testTag("confirm_save_profile_button")
                ) {
                    Text("Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveProfileDialog = false }) { Text("Hủy") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepackBottomSheet(
    bundle: ParsedBundle,
    defaultCompression: CompressionType,
    onDismiss: () -> Unit,
    onConfirmRepack: (compression: CompressionType, wrapCipher: CipherConfig) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = LocalHyperLockColors.current

    val initialCompression = when (val c = bundle.header?.compressionType) {
        CompressionType.NONE, CompressionType.LZ4, CompressionType.LZ4HC -> c
        else -> defaultCompression
    }
    var compression by remember(bundle.sha256) { mutableStateOf(initialCompression) }
    var wrapMode by remember { mutableStateOf(bundle.cipherApplied.mode) }
    var wrapKey by remember { mutableStateOf(bundle.cipherApplied.key) }
    var wrapIv by remember { mutableStateOf(bundle.cipherApplied.ivHex) }

    val modifiedCount = remember(bundle.nodes) { bundle.nodes.count { it.isModified } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Đóng gói & Xuất AssetBundle",
                style = MaterialTheme.typography.headlineSmall
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(bundle.fileName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${bundle.nodes.size} node ($modifiedCount đã sửa) • Tổng dữ liệu thô: ${UnityBundleParser.formatBytes(bundle.totalNodeBytes)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = if (modifiedCount > 0) ext.warning else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val targetVer = bundle.header?.formatVersion?.coerceIn(6, 8) ?: 7
            Text("Kiểu nén khối (UnityFS v$targetVer):", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = compression == CompressionType.LZ4,
                    onClick = { compression = CompressionType.LZ4 },
                    label = { Text("LZ4 (Nhanh)") },
                    modifier = Modifier.height(48.dp)
                )
                FilterChip(
                    selected = compression == CompressionType.LZ4HC,
                    onClick = { compression = CompressionType.LZ4HC },
                    label = { Text("LZ4HC (~3D/v8)") },
                    modifier = Modifier.height(48.dp)
                )
                FilterChip(
                    selected = compression == CompressionType.NONE,
                    onClick = { compression = CompressionType.NONE },
                    label = { Text("Không nén") },
                    modifier = Modifier.height(48.dp)
                )
            }

            Text("Mã hóa lại khi xuất (tùy chọn):", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    CipherMode.NONE,
                    CipherMode.XOR_HEX,
                    CipherMode.XOR_TEXT,
                    CipherMode.AES_CBC,
                    CipherMode.AES_ECB
                ).forEach { m ->
                    FilterChip(
                        selected = wrapMode == m,
                        onClick = { wrapMode = m },
                        label = { Text(m.shortLabel) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            if (wrapMode != CipherMode.NONE) {
                OutlinedTextField(
                    value = wrapKey,
                    onValueChange = { wrapKey = it },
                    label = { Text("Khóa mã hóa xuất ra") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.fillMaxWidth()
                )
                if (wrapMode == CipherMode.AES_CBC) {
                    OutlinedTextField(
                        value = wrapIv,
                        onValueChange = { wrapIv = it },
                        label = { Text("IV Hex 16-byte (tùy chọn)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Button(
                onClick = {
                    onConfirmRepack(
                        compression,
                        CipherConfig(
                            mode = wrapMode,
                            key = wrapKey,
                            ivHex = wrapIv
                        )
                    )
                },
                enabled = wrapMode == CipherMode.NONE || wrapKey.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_repack_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Đóng gói & Chọn nơi lưu")
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
