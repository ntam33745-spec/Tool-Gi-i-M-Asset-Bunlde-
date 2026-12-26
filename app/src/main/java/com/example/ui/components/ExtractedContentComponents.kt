package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.IconButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.BundleNode
import com.example.engine.ExtractedEntry
import com.example.engine.ExtractedSymbolKind
import com.example.ui.AddSymbolMode
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalHyperLockColors

@Composable
fun symbolKindColors(kind: ExtractedSymbolKind): Pair<Color, Color> {
    val ext = LocalHyperLockColors.current
    return when (kind) {
        ExtractedSymbolKind.FUNCTION -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
        ExtractedSymbolKind.SHADER -> ext.warningContainer to ext.warning
        ExtractedSymbolKind.PATH -> ext.verifiedContainer to ext.verified
        ExtractedSymbolKind.STRING -> MaterialTheme.colorScheme.surfaceContainerHighest to MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
fun ExtractedEntryRow(
    entry: ExtractedEntry,
    showNodeName: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    val (bg, fg) = symbolKindColors(entry.kind)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("extracted_item_${entry.kind.badge.lowercase()}_${entry.offset}"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = entry.kind.badge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = fg,
                    maxLines = 1
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = entry.value,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "0x%05X".format(entry.offset),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (entry.occurrences > 1) {
                        Text(
                            text = "×${entry.occurrences}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ext.warning
                        )
                    }
                    if (showNodeName) {
                        Text(
                            text = entry.nodeName,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = ext.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Chỉnh sửa mục này",
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun EditExtractedEntryDialog(
    entry: ExtractedEntry,
    onDismiss: () -> Unit,
    onOpenNode: () -> Unit,
    onApply: (replacement: String, keepLengthFixed: Boolean, replaceAll: Boolean) -> Unit
) {
    val ext = LocalHyperLockColors.current
    val (bg, fg) = symbolKindColors(entry.kind)
    var replacement by remember(entry) { mutableStateOf(entry.value) }
    var keepFixed by remember(entry) { mutableStateOf(true) }
    var replaceAll by remember(entry) { mutableStateOf(entry.occurrences > 1) }

    val origLen = entry.value.toByteArray(Charsets.UTF_8).size
    val newLen = replacement.toByteArray(Charsets.UTF_8).size
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    text = entry.kind.label,
                    containerColor = bg,
                    contentColor = fg
                )
                Text(
                    text = "0x%05X".format(entry.offset),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("HyperLock", entry.value))
                        Toast.makeText(context, "Đã sao chép giá trị", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("copy_symbol_value_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Sao chép giá trị",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Node: ${entry.nodeName} • Gốc: $origLen byte • Xuất hiện: ${entry.occurrences} lần",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = replacement,
                    onValueChange = { replacement = it },
                    label = { Text("Giá trị mới") },
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    minLines = 1,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_symbol_value_input")
                )

                Text(
                    text = if (keepFixed && newLen > origLen) {
                        "Lưu ý: chuỗi mới dài hơn gốc ($newLen > $origLen B) sẽ bị cắt nếu bật giữ nguyên độ dài."
                    } else if (keepFixed) {
                        "Độ dài mới: $newLen / $origLen byte (phần dư đệm 0x00 an toàn)"
                    } else {
                        "Chênh lệch kích thước: ${if (newLen >= origLen) "+" else ""}${newLen - origLen} byte"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (keepFixed && newLen > origLen) ext.warning else MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Giữ nguyên độ dài (đệm 0x00)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Khuyên dùng cho tệp nhị phân Unity (.assets / CAB)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = keepFixed, onCheckedChange = { keepFixed = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Thay thế tất cả (${entry.occurrences} vị trí)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Áp dụng cho mọi bản sao trùng khớp trong node",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = replaceAll, onCheckedChange = { replaceAll = it })
                }

                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenNode()
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Mở trình sửa Text / Hex của node")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(replacement, keepFixed, replaceAll) },
                modifier = Modifier.testTag("apply_symbol_edit_button")
            ) {
                Text("Áp dụng")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
fun AddFunctionOrWordDialog(
    nodes: List<BundleNode>,
    defaultNodeId: String?,
    onDismiss: () -> Unit,
    onConfirm: (symbolName: String, symbolValue: String, targetNodeId: String?, mode: AddSymbolMode, keepLengthFixed: Boolean) -> Unit
) {
    var mode by remember { mutableStateOf(AddSymbolMode.PATCH_NODE) }
    var symbolName by remember { mutableStateOf("") }
    var symbolValue by remember { mutableStateOf("") }
    var keepFixed by remember { mutableStateOf(true) }
    var selectedNodeId by remember(nodes, defaultNodeId) {
        mutableStateOf(defaultNodeId ?: nodes.firstOrNull()?.id)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("Thêm từ / hàm để sửa")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == AddSymbolMode.PATCH_NODE,
                        onClick = { mode = AddSymbolMode.PATCH_NODE },
                        label = { Text("Thêm mới (An toàn)", maxLines = 1) },
                        modifier = Modifier.height(48.dp)
                    )
                    FilterChip(
                        selected = mode == AddSymbolMode.FIND_AND_REPLACE,
                        onClick = { mode = AddSymbolMode.FIND_AND_REPLACE },
                        label = { Text("Tìm & Sửa hàm", maxLines = 1) },
                        modifier = Modifier.height(48.dp)
                    )
                    FilterChip(
                        selected = mode == AddSymbolMode.APPEND_RAW,
                        onClick = { mode = AddSymbolMode.APPEND_RAW },
                        label = { Text("Chèn cuối Node", maxLines = 1) },
                        modifier = Modifier.height(48.dp)
                    )
                }

                Text(
                    text = when (mode) {
                        AddSymbolMode.PATCH_NODE -> "Thêm từ/hàm vào node config/hyperlock_functions.json bên trong bundle để không làm lệch offset tệp nhị phân."
                        AddSymbolMode.FIND_AND_REPLACE -> "Tìm đúng tên hàm/chuỗi có sẵn trong node và thay thế hàng loạt."
                        AddSymbolMode.APPEND_RAW -> "Ghi trực tiếp cặp tên=giá trị xuống cuối node đã chọn."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = symbolName,
                    onValueChange = { symbolName = it },
                    label = {
                        Text(
                            if (mode == AddSymbolMode.FIND_AND_REPLACE) "Từ / hàm cần tìm"
                            else "Tên từ / hàm"
                        )
                    },
                    placeholder = { Text("VD: _dissolveamount, getDamage, speed") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_function_name_input")
                )

                OutlinedTextField(
                    value = symbolValue,
                    onValueChange = { symbolValue = it },
                    label = {
                        Text(
                            if (mode == AddSymbolMode.FIND_AND_REPLACE) "Thay thế bằng"
                            else "Giá trị / nội dung"
                        )
                    },
                    placeholder = { Text("VD: 1.0, custom_name, true") },
                    textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                    minLines = 1,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_function_value_input")
                )

                if (mode != AddSymbolMode.PATCH_NODE && nodes.size > 1) {
                    Text(
                        text = "Chọn node áp dụng:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        nodes.forEach { n ->
                            FilterChip(
                                selected = selectedNodeId == n.id,
                                onClick = { selectedNodeId = n.id },
                                label = { Text(n.displayName, maxLines = 1) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }

                if (mode == AddSymbolMode.FIND_AND_REPLACE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Giữ nguyên độ dài (đệm 0x00)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Giữ an toàn offset trong CAB / .assets",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = keepFixed, onCheckedChange = { keepFixed = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(symbolName, symbolValue, selectedNodeId, mode, keepFixed) },
                enabled = symbolName.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_function_button")
            ) {
                Text(if (mode == AddSymbolMode.FIND_AND_REPLACE) "Sửa ngay" else "Thêm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
