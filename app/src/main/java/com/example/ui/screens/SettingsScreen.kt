package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.data.HyperLockSettings
import com.example.engine.CompressionType
import com.example.ui.theme.LocalHyperLockColors
import com.example.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    settings: HyperLockSettings,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDefaultCompression: (CompressionType) -> Unit,
    onSetHexWidth: (Int) -> Unit,
    onSetAutoScan: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    var showClearConfirm by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "theme_card") {
                SettingsGroupCard(icon = Icons.Rounded.Palette, title = "Giao diện") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemeMode.DARK to "Tối Obsidian",
                            ThemeMode.LIGHT to "Sáng",
                            ThemeMode.SYSTEM to "Hệ thống"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }
            }

            item(key = "compression_card") {
                SettingsGroupCard(icon = Icons.Rounded.Compress, title = "Nén mặc định khi đóng gói lại") {
                    Text(
                        text = "LZ4 giúp giảm dung lượng tệp AssetBundle tối ưu và giữ tương thích cao với UnityFS v7.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.defaultCompression == CompressionType.LZ4,
                            onClick = { onSetDefaultCompression(CompressionType.LZ4) },
                            label = { Text("LZ4 (Khuyên dùng)") },
                            modifier = Modifier.height(48.dp)
                        )
                        FilterChip(
                            selected = settings.defaultCompression == CompressionType.NONE,
                            onClick = { onSetDefaultCompression(CompressionType.NONE) },
                            label = { Text("Không nén") },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }

            item(key = "hex_card") {
                SettingsGroupCard(icon = Icons.Rounded.GridOn, title = "Độ rộng hàng trình sửa Hex") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.hexBytesPerRow == 8,
                            onClick = { onSetHexWidth(8) },
                            label = { Text("8 byte / hàng (Gọn)") },
                            modifier = Modifier.height(48.dp)
                        )
                        FilterChip(
                            selected = settings.hexBytesPerRow == 16,
                            onClick = { onSetHexWidth(16) },
                            label = { Text("16 byte / hàng") },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }

            item(key = "scan_card") {
                SettingsGroupCard(icon = Icons.Rounded.AutoFixHigh, title = "Tự động phân tích") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Tự động quét XOR & Header giả",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Khi mở tệp không thấy chữ ký UnityFS, tự quét offset 0–4096 và khóa XOR 1-byte.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.autoScanOnOpen,
                            onCheckedChange = onSetAutoScan
                        )
                    }
                }
            }

            item(key = "data_card") {
                SettingsGroupCard(icon = Icons.Rounded.DeleteSweep, title = "Dữ liệu cục bộ") {
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier.height(48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Xóa toàn bộ lịch sử tệp gần đây")
                    }
                }
            }

            item(key = "privacy_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = ext.verifiedContainer.copy(alpha = 0.35f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ext.verified.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ext.verifiedContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = ext.verified,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Riêng tư & An toàn 100% Offline",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "HyperLock xử lý toàn bộ quá trình giải mã, chỉnh sửa và đóng gói AssetBundle trực tiếp trên thiết bị qua Android Storage Access Framework. Không yêu cầu quyền đọc toàn bộ bộ nhớ và không gửi tệp lên máy chủ.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Xóa lịch sử?") },
            text = { Text("Chỉ xóa danh sách lịch sử trong ứng dụng. Các tệp gốc trên thiết bị của bạn vẫn giữ nguyên.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearHistory()
                    }
                ) {
                    Text("Xóa", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            content()
        }
    }
}
