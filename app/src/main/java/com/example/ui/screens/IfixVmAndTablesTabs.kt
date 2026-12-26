package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.IfixDocument
import com.example.engine.IfixExceptionHandlerDoc
import com.example.engine.IfixExternMethodDoc
import com.example.engine.IfixFieldDoc
import com.example.engine.IfixInstructionDoc
import com.example.engine.IfixVmMethodDoc
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalHyperLockColors

private enum class TableKind(val label: String) {
    TYPES("Types"),
    METHODS("Methods"),
    FIELDS("Fields")
}

@Composable
internal fun IfixTablesTab(
    doc: IfixDocument,
    onUpdateDoc: (IfixDocument) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    var kind by remember { mutableStateOf(TableKind.TYPES) }
    var query by remember { mutableStateOf("") }
    var editingIdx by remember { mutableStateOf<Int?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TableKind.entries.forEach { k ->
                    val count = when (k) {
                        TableKind.TYPES -> doc.externTypes.size
                        TableKind.METHODS -> doc.externMethods.size
                        TableKind.FIELDS -> doc.fields.size
                    }
                    FilterChip(
                        selected = kind == k,
                        onClick = {
                            kind = k
                            editingIdx = null
                            showAdd = false
                        },
                        label = { Text("${k.label} ($count)", maxLines = 1) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Lọc ${kind.label.lowercase()}…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Xóa")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { showAdd = true },
                    modifier = Modifier.height(48.dp).testTag("ifix_add_table_item_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (kind) {
                TableKind.TYPES -> {
                    val items = doc.externTypes.mapIndexedNotNull { idx, t ->
                        if (query.isBlank() || t.contains(query, true)) idx to t else null
                    }
                    itemsIndexed(items, key = { _, it -> "t_${it.first}" }) { _, (idx, t) ->
                        TableRowCard(
                            badge = "#$idx",
                            title = t.substringBefore(',').trim(),
                            subtitle = t,
                            onEdit = { editingIdx = idx },
                            onDelete = {
                                onUpdateDoc(doc.copy(externTypes = doc.externTypes.filterIndexed { i, _ -> i != idx }))
                            }
                        )
                    }
                }
                TableKind.METHODS -> {
                    val items = doc.externMethods.mapIndexedNotNull { idx, m ->
                        if (query.isBlank() || m.name.contains(query, true) || doc.typeNameAt(m.declaringTypeIndex).contains(query, true)) idx to m else null
                    }
                    itemsIndexed(items, key = { _, it -> "m_${it.first}" }) { _, (idx, m) ->
                        TableRowCard(
                            badge = "#$idx",
                            title = m.name,
                            subtitle = "${doc.typeNameAt(m.declaringTypeIndex)} • ${m.paramTypeIndices.size} tham số${if (m.isGeneric) " • generic" else ""}",
                            onEdit = { editingIdx = idx },
                            onDelete = {
                                onUpdateDoc(doc.copy(externMethods = doc.externMethods.filterIndexed { i, _ -> i != idx }))
                            }
                        )
                    }
                }
                TableKind.FIELDS -> {
                    val items = doc.fields.mapIndexedNotNull { idx, f ->
                        if (query.isBlank() || f.name.contains(query, true) || doc.typeNameAt(f.declaringTypeIndex).contains(query, true)) idx to f else null
                    }
                    itemsIndexed(items, key = { _, it -> "f_${it.first}" }) { _, (idx, f) ->
                        TableRowCard(
                            badge = if (f.isNew) "NEW" else "#$idx",
                            title = f.name,
                            subtitle = "${doc.typeNameAt(f.declaringTypeIndex)}${if (f.isNew) " • type=${f.fieldTypeIndex} • mid=${f.methodIndex}" else ""}",
                            badgeContainer = if (f.isNew) ext.verifiedContainer else null,
                            badgeContent = if (f.isNew) ext.verified else null,
                            onEdit = { editingIdx = idx },
                            onDelete = {
                                onUpdateDoc(doc.copy(fields = doc.fields.filterIndexed { i, _ -> i != idx }))
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAdd || editingIdx != null) {
        when (kind) {
            TableKind.TYPES -> {
                val initVal = editingIdx?.let { doc.externTypes.getOrNull(it) } ?: "Game.NewType, Assembly-CSharp, Version=1.0.0.0, Culture=neutral, PublicKeyToken=null"
                var value by remember(editingIdx, showAdd) { mutableStateOf(initVal) }
                AlertDialog(
                    onDismissRequest = { showAdd = false; editingIdx = null },
                    title = { Text(if (editingIdx == null) "Thêm Extern Type" else "Sửa Type #$editingIdx") },
                    text = {
                        OutlinedTextField(
                            value = value,
                            onValueChange = { value = it },
                            label = { Text("Assembly-qualified name") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        Button(onClick = {
                            val list = doc.externTypes.toMutableList()
                            val idx = editingIdx
                            if (idx != null && idx in list.indices) list[idx] = value.trim() else list.add(value.trim())
                            onUpdateDoc(doc.copy(externTypes = list))
                            showAdd = false; editingIdx = null
                        }, enabled = value.isNotBlank()) { Text("Lưu") }
                    },
                    dismissButton = { TextButton(onClick = { showAdd = false; editingIdx = null }) { Text("Hủy") } }
                )
            }
            TableKind.METHODS -> {
                val init = editingIdx?.let { doc.externMethods.getOrNull(it) }
                    ?: IfixExternMethodDoc(false, 0, "NewMethod")
                var name by remember(editingIdx, showAdd) { mutableStateOf(init.name) }
                var decl by remember(editingIdx, showAdd) { mutableStateOf(init.declaringTypeIndex.toString()) }
                var paramsCsv by remember(editingIdx, showAdd) { mutableStateOf(init.paramTypeIndices.joinToString(",")) }
                var isGen by remember(editingIdx, showAdd) { mutableStateOf(init.isGeneric) }
                var genCsv by remember(editingIdx, showAdd) { mutableStateOf(init.genericArgIndices.joinToString(",")) }
                AlertDialog(
                    onDismissRequest = { showAdd = false; editingIdx = null },
                    title = { Text(if (editingIdx == null) "Thêm Extern Method" else "Sửa Method #$editingIdx") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên method") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = decl, onValueChange = { decl = it.filter { c -> c.isDigit() } }, label = { Text("declaringTypeIndex") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = paramsCsv, onValueChange = { paramsCsv = it }, label = { Text("paramTypeIndices (VD: 1,4)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = isGen, onCheckedChange = { isGen = it })
                                Text("Generic")
                            }
                            if (isGen) {
                                OutlinedTextField(value = genCsv, onValueChange = { genCsv = it }, label = { Text("genericArgIndices") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            val updated = IfixExternMethodDoc(
                                isGeneric = isGen,
                                declaringTypeIndex = decl.toIntOrNull() ?: 0,
                                name = name.trim(),
                                paramTypeIndices = paramsCsv.split(',').mapNotNull { it.trim().toIntOrNull() },
                                genericArgIndices = if (isGen) genCsv.split(',').mapNotNull { it.trim().toIntOrNull() } else emptyList()
                            )
                            val list = doc.externMethods.toMutableList()
                            val idx = editingIdx
                            if (idx != null && idx in list.indices) list[idx] = updated else list.add(updated)
                            onUpdateDoc(doc.copy(externMethods = list))
                            showAdd = false; editingIdx = null
                        }, enabled = name.isNotBlank()) { Text("Lưu") }
                    },
                    dismissButton = { TextButton(onClick = { showAdd = false; editingIdx = null }) { Text("Hủy") } }
                )
            }
            TableKind.FIELDS -> {
                val init = editingIdx?.let { doc.fields.getOrNull(it) }
                    ?: IfixFieldDoc(true, 0, "m_NewField", 1, -1)
                var name by remember(editingIdx, showAdd) { mutableStateOf(init.name) }
                var decl by remember(editingIdx, showAdd) { mutableStateOf(init.declaringTypeIndex.toString()) }
                var isNewField by remember(editingIdx, showAdd) { mutableStateOf(init.isNew) }
                var fType by remember(editingIdx, showAdd) { mutableStateOf(init.fieldTypeIndex.toString()) }
                var mIdx by remember(editingIdx, showAdd) { mutableStateOf(init.methodIndex.toString()) }
                AlertDialog(
                    onDismissRequest = { showAdd = false; editingIdx = null },
                    title = { Text(if (editingIdx == null) "Thêm Field" else "Sửa Field #$editingIdx") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tên field") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = decl, onValueChange = { decl = it.filter { c -> c.isDigit() } }, label = { Text("declaringTypeIndex") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = isNewField, onCheckedChange = { isNewField = it })
                                Text("Field mới (isNew)")
                            }
                            if (isNewField) {
                                OutlinedTextField(value = fType, onValueChange = { fType = it.filter { c -> c.isDigit() || c == '-' } }, label = { Text("fieldTypeIndex") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = mIdx, onValueChange = { mIdx = it.filter { c -> c.isDigit() || c == '-' } }, label = { Text("methodIndex") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            val updated = IfixFieldDoc(
                                isNew = isNewField,
                                declaringTypeIndex = decl.toIntOrNull() ?: 0,
                                name = name.trim(),
                                fieldTypeIndex = fType.toIntOrNull() ?: -1,
                                methodIndex = mIdx.toIntOrNull() ?: -1
                            )
                            val list = doc.fields.toMutableList()
                            val idx = editingIdx
                            if (idx != null && idx in list.indices) list[idx] = updated else list.add(updated)
                            onUpdateDoc(doc.copy(fields = list))
                            showAdd = false; editingIdx = null
                        }, enabled = name.isNotBlank()) { Text("Lưu") }
                    },
                    dismissButton = { TextButton(onClick = { showAdd = false; editingIdx = null }) { Text("Hủy") } }
                )
            }
        }
    }
}

@Composable
private fun TableRowCard(
    badge: String,
    title: String,
    subtitle: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    badgeContainer: androidx.compose.ui.graphics.Color? = null,
    badgeContent: androidx.compose.ui.graphics.Color? = null
) {
    val ext = LocalHyperLockColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusPill(
                text = badge,
                containerColor = badgeContainer ?: MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = badgeContent ?: MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = "Sửa", tint = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa", tint = ext.textMuted)
            }
        }
    }
}

@Composable
internal fun IfixVmBytecodeTab(
    doc: IfixDocument,
    onUpdateDoc: (IfixDocument) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    var selectedVmIdx by remember { mutableStateOf<Int?>(null) }

    val hookedMap = remember(doc.fixMethods) {
        doc.fixMethods.groupBy { it.vmMethodId }.mapValues { (_, list) -> list.joinToString(", ") { it.name } }
    }

    val activeIdx = selectedVmIdx
    if (activeIdx != null && activeIdx in doc.vmMethods.indices) {
        IfixVmMethodDetailEditor(
            vmIndex = activeIdx,
            method = doc.vmMethods[activeIdx],
            hookLabel = hookedMap[activeIdx],
            onBack = { selectedVmIdx = null },
            onUpdateMethod = { updated ->
                val list = doc.vmMethods.toMutableList()
                list[activeIdx] = updated
                onUpdateDoc(doc.copy(vmMethods = list))
            },
            modifier = modifier
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "vm_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "VM Methods (${doc.vmMethods.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Button(
                    onClick = {
                        val added = IfixVmMethodDoc(
                            instructions = listOf(IfixInstructionDoc(code = 57, operand = 0x00010002))
                        )
                        onUpdateDoc(doc.copy(vmMethods = doc.vmMethods + added))
                    },
                    modifier = Modifier.height(48.dp).testTag("ifix_add_vm_method_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Thêm VM")
                }
            }
        }

        itemsIndexed(doc.vmMethods, key = { idx, _ -> "vm_$idx" }) { idx, m ->
            val hookName = hookedMap[idx]
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { selectedVmIdx = idx },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    1.dp,
                    if (hookName != null) ext.verified.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatusPill(
                        text = "#$idx",
                        containerColor = if (hookName != null) ext.verifiedContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = if (hookName != null) ext.verified else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = hookName?.let { "HOOK: $it" } ?: "VM Method #$idx",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${m.instructions.size} lệnh • ${m.exceptionHandlers.size} EH",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = ext.textMuted
                        )
                    }
                    IconButton(onClick = {
                        onUpdateDoc(doc.copy(vmMethods = doc.vmMethods + m))
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Nhân bản VM", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = {
                        onUpdateDoc(doc.copy(vmMethods = doc.vmMethods.filterIndexed { i, _ -> i != idx }))
                    }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa VM", tint = ext.textMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun IfixVmMethodDetailEditor(
    vmIndex: Int,
    method: IfixVmMethodDoc,
    hookLabel: String?,
    onBack: () -> Unit,
    onUpdateMethod: (IfixVmMethodDoc) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalHyperLockColors.current
    var editingInsIdx by remember { mutableStateOf<Int?>(null) }
    var showAddIns by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Quay lại danh sách VM")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "VM#$vmIndex (${method.instructions.size} lệnh)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                if (hookLabel != null) {
                    Text(
                        text = "Hook: $hookLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.verified,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Button(
                onClick = { showAddIns = true },
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Lệnh")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(method.instructions, key = { i, _ -> "ins_$i" }) { i, ins ->
                val hint = if (i == 0 && ins.operand >= 0) {
                    " (locals=${ins.stackSpaceLocals}, stack=${ins.stackSpaceMaxStack})"
                } else ""
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { editingInsIdx = i },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "%03d".format(i),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = ext.textMuted
                        )
                        Text(
                            text = "OP#${ins.code}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${ins.operand} (0x%X)%s".format(ins.operand, hint),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            val list = method.instructions.toMutableList()
                            list.removeAt(i)
                            onUpdateMethod(method.copy(instructions = list))
                        }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa lệnh", tint = ext.textMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (method.exceptionHandlers.isNotEmpty()) {
                item(key = "eh_hdr") {
                    Text(
                        text = "Exception Handlers (${method.exceptionHandlers.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
                itemsIndexed(method.exceptionHandlers, key = { i, _ -> "eh_$i" }) { i, eh ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "EH#$i type=${eh.handlerType} try=[${eh.tryStart}..${eh.tryEnd}] handler=[${eh.handlerStart}..${eh.handlerEnd}] catch=${eh.catchTypeId}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                        )
                    }
                }
            }
        }
    }

    val editTarget = editingInsIdx?.let { method.instructions.getOrNull(it) }
    if (showAddIns || editTarget != null) {
        val init = editTarget ?: IfixInstructionDoc(0, 0)
        var codeText by remember(editingInsIdx, showAddIns) { mutableStateOf(init.code.toString()) }
        var opText by remember(editingInsIdx, showAddIns) { mutableStateOf(init.operand.toString()) }
        AlertDialog(
            onDismissRequest = { showAddIns = false; editingInsIdx = null },
            title = { Text(if (editTarget == null) "Thêm lệnh VM" else "Sửa lệnh #$editingInsIdx") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = codeText,
                        onValueChange = { codeText = it.filter { ch -> ch.isDigit() || ch == '-' } },
                        label = { Text("Opcode (Int32)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = opText,
                        onValueChange = { opText = it.filter { ch -> ch.isDigit() || ch == '-' } },
                        label = { Text("Operand (Int32)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Lưu ý: Với lệnh đầu tiên (StackSpace), giá trị = (locals << 16) | maxStack.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val ins = IfixInstructionDoc(
                        code = codeText.toIntOrNull() ?: 0,
                        operand = opText.toIntOrNull() ?: 0
                    )
                    val list = method.instructions.toMutableList()
                    val idx = editingInsIdx
                    if (idx != null && idx in list.indices) list[idx] = ins else list.add(ins)
                    onUpdateMethod(method.copy(instructions = list))
                    showAddIns = false; editingInsIdx = null
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { showAddIns = false; editingInsIdx = null }) { Text("Hủy") } }
        )
    }
}
