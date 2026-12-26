package com.example.ui.sheets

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.BundleNode
import com.example.engine.ContainerKind
import com.example.engine.ParsedBundle
import com.example.engine.UnityBundleParser
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalHyperLockColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportDecodedBottomSheet(
    bundle: ParsedBundle,
    extractedCount: Int,
    onDismiss: () -> Unit,
    onExportDecryptedUnityFs: () -> Unit,
    onExportRawNode: (BundleNode) -> Unit,
    onExportTextReport: () -> Unit,
    onExportJsonReport: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = LocalHyperLockColors.current
    var selectedNodeId by remember(bundle.nodes) { mutableStateOf(bundle.nodes.firstOrNull()?.id) }
    val selectedNode = bundle.nodes.find { it.id == selectedNodeId } ?: bundle.nodes.firstOrNull()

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Xuất file đã giải mã",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "${bundle.fileName} • ${UnityBundleParser.formatBytes(bundle.totalNodeBytes)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // 1. Clean decrypted/repacked primary container export
            val primaryTitle = when (bundle.containerKind) {
                ContainerKind.ZIP -> "Đóng gói lại thành ZIP (.zip)"
                ContainerKind.IFIX -> "Xuất bản vá IFix (.bytes)"
                else -> "UnityFS đã giải mã (.bundle)"
            }
            val primarySubtitle = when (bundle.containerKind) {
                ContainerKind.ZIP -> "Gồm ${bundle.nodes.size} tệp bên trong gói (bao gồm thay đổi đã sửa)."
                ContainerKind.IFIX -> "Giữ nguyên cấu trúc nhị phân InjectFix & bảng độ dài chuỗi 7-bit."
                else -> "Gỡ mã hóa & giải nén toàn bộ khối — mở dễ dàng trên UABEA / AssetStudio."
            }
            ExportOptionRow(
                icon = Icons.Rounded.LockOpen,
                iconBg = ext.verifiedContainer,
                iconTint = ext.verified,
                title = primaryTitle,
                subtitle = primarySubtitle,
                onClick = onExportDecryptedUnityFs,
                testTag = "export_decrypted_unityfs_button"
            )

            // 2. Raw decompressed CAB / Node payload
            if (selectedNode != null) {
                if (bundle.nodes.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Chọn node xuất thô:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            bundle.nodes.forEach { n ->
                                FilterChip(
                                    selected = n.id == selectedNode.id,
                                    onClick = { selectedNodeId = n.id },
                                    label = { Text(n.displayName, maxLines = 1) },
                                    modifier = Modifier.height(48.dp)
                                )
                            }
                        }
                    }
                }

                ExportOptionRow(
                    icon = Icons.Rounded.Code,
                    iconBg = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Dữ liệu thô đã giải nén (${selectedNode.displayName})",
                    subtitle = "${selectedNode.contentType.badge} • ${UnityBundleParser.formatBytes(selectedNode.size.toLong())}",
                    onClick = { onExportRawNode(selectedNode) },
                    testTag = "export_raw_node_button"
                )
            }

            // 3. Human-readable extracted TXT report
            ExportOptionRow(
                icon = Icons.Rounded.Description,
                iconBg = ext.warningContainer,
                iconTint = ext.warning,
                title = "Báo cáo trích xuất (.txt)",
                subtitle = "Header, SerializedFile và toàn bộ $extractedCount hàm, shader, đường dẫn, chuỗi.",
                onClick = onExportTextReport,
                testTag = "export_txt_report_button"
            )

            // 4. Structured JSON export
            ExportOptionRow(
                icon = Icons.Rounded.DataObject,
                iconBg = MaterialTheme.colorScheme.surfaceContainerHighest,
                iconTint = MaterialTheme.colorScheme.onSurface,
                title = "Dữ liệu có cấu trúc (.json)",
                subtitle = "Xuất JSON đầy đủ để tra cứu hoặc chỉnh sửa bằng công cụ khác.",
                onClick = onExportJsonReport,
                testTag = "export_json_report_button"
            )

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ExportOptionRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = "Xuất",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
