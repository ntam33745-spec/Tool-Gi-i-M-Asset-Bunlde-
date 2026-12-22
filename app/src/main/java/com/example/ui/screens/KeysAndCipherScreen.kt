package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.KeyProfileEntity
import com.example.engine.CipherConfig
import com.example.engine.CipherMode
import com.example.engine.ParsedBundle
import com.example.engine.ScanCandidate
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalHyperLockColors

@Composable
fun KeysAndCipherScreen(
    currentBundle: ParsedBundle?,
    scanCandidates: List<ScanCandidate>,
    profiles: List<KeyProfileEntity>,
    onApplyCipher: (CipherConfig) -> Unit,
    onRunAutoScan: () -> Unit,
    onSaveProfile: (name: String, config: CipherConfig, note: String) -> Unit,
    onApplyProfile: (KeyProfileEntity) -> Unit,
    onDeleteProfile: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    var selectedMode by remember { mutableStateOf(CipherMode.XOR_HEX) }
    var keyInput by remember { mutableStateOf("") }
    var ivInput by remember { mutableStateOf("") }
    var skipInput by remember { mutableStateOf("0") }
    var showSaveDialog by remember { mutableStateOf(false) }

    val buildConfig = {
        CipherConfig(
            mode = selectedMode,
            key = keyInput,
            ivHex = ivInput,
            headerSkipBytes = skipInput.toIntOrNull()?.coerceAtLeast(0) ?: 0
        )
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Cipher Lab Card
            item(key = "cipher_lab") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Phòng thử khóa & Giải mã",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Text(
                            text = if (currentBundle != null) "Áp dụng trực tiếp lên: ${currentBundle.fileName}"
                            else "Tạo hồ sơ khóa XOR/AES/Offset để dùng lại nhanh khi mở AssetBundle.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CipherMode.entries.filter { it != CipherMode.NONE }.forEach { mode ->
                                FilterChip(
                                    selected = selectedMode == mode,
                                    onClick = { selectedMode = mode },
                                    label = { Text(mode.shortLabel) },
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }

                        if (selectedMode == CipherMode.HEADER_SKIP ||
                            selectedMode == CipherMode.XOR_HEX ||
                            selectedMode == CipherMode.XOR_TEXT
                        ) {
                            OutlinedTextField(
                                value = skipInput,
                                onValueChange = { if (it.all(Char::isDigit)) skipInput = it },
                                label = { Text("Bỏ qua byte đầu (Header offset)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (selectedMode != CipherMode.HEADER_SKIP) {
                            OutlinedTextField(
                                value = keyInput,
                                onValueChange = { keyInput = it },
                                label = {
                                    Text(
                                        when (selectedMode) {
                                            CipherMode.XOR_HEX -> "Khóa XOR Hex (VD: 5A hoặc 4B 1F)"
                                            CipherMode.XOR_TEXT -> "Khóa XOR văn bản (UTF-8)"
                                            else -> "Khóa AES (16/24/32 byte hoặc Hex)"
                                        }
                                    )
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cipher_key_input")
                            )
                        }

                        if (selectedMode == CipherMode.AES_CBC) {
                            OutlinedTextField(
                                value = ivInput,
                                onValueChange = { ivInput = it },
                                label = { Text("IV Hex 16-byte (để trống = 0x00)") },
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
                                enabled = currentBundle != null && (selectedMode == CipherMode.HEADER_SKIP || keyInput.isNotBlank()),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("apply_cipher_button")
                            ) {
                                Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Áp dụng")
                            }

                            OutlinedButton(
                                onClick = { showSaveDialog = true },
                                enabled = selectedMode == CipherMode.HEADER_SKIP || keyInput.isNotBlank(),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("save_key_profile_button")
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Lưu")
                            }
                        }
                    }
                }
            }

            // Quick Auto-Scan Section
            if (currentBundle != null) {
                item(key = "auto_scan_section") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Quét chữ ký tự động",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                TextButton(onClick = onRunAutoScan) {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Quét ngay")
                                }
                            }
                            if (scanCandidates.isEmpty()) {
                                Text(
                                    text = "Bấm Quét ngay để tự động dò header UnityFS dịch chuyển (0–4096 byte) và khóa XOR 1-byte (0x01–0xFF).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                scanCandidates.forEach { cand ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ext.verifiedContainer.copy(alpha = 0.4f))
                                            .border(1.dp, ext.verified.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = cand.label,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "Magic: ${cand.magicPreview} • Tin cậy ${cand.confidence}",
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
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("Dùng")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Saved Key Profiles Header
            item(key = "profiles_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Hồ sơ khóa đã lưu",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${profiles.size} hồ sơ",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (profiles.isEmpty()) {
                item(key = "empty_profiles") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Chưa có hồ sơ khóa nào. Nhập khóa ở trên rồi bấm Lưu để dùng lại sau.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(profiles, key = { it.id }) { profile ->
                    val mode = CipherMode.entries.find { it.name == profile.cipherModeName } ?: CipherMode.NONE
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = profile.profileName,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    StatusPill(
                                        text = mode.shortLabel,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = buildString {
                                        if (profile.headerSkipBytes > 0) append("Skip ${profile.headerSkipBytes}B • ")
                                        if (profile.keyValue.isNotBlank()) append("Key: ${profile.keyValue}")
                                        if (profile.note.isNotBlank()) append(" • ${profile.note}")
                                    }.ifBlank { "Không có tham số" },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = { onApplyProfile(profile) },
                                enabled = currentBundle != null
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Áp dụng hồ sơ",
                                    tint = if (currentBundle != null) MaterialTheme.colorScheme.primary else ext.textMuted
                                )
                            }
                            IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = ext.textMuted
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Lưu hồ sơ khóa") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Tên hồ sơ (VD: Game XOR 0x5A)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Ghi chú (tùy chọn)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveProfile(name, buildConfig(), note)
                        showSaveDialog = false
                    },
                    enabled = name.isNotBlank()
                ) {
                    Text("Lưu hồ sơ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Hủy") }
            }
        )
    }
}
