package com.example.engine

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.min

/**
 * Metadata summary extracted from a Tencent InjectFix (IFix) binary patch
 * such as `Assembly-CSharp-patch.bytes`.
 */
data class IfixFixMethod(
    val declaringType: String,
    val methodName: String,
    val paramTypes: List<String>,
    val vmMethodId: Int,
    val isGeneric: Boolean
) {
    val shortDeclaringType: String get() = declaringType.substringBefore(',').trim()
    val displaySignature: String get() = "$shortDeclaringType::$methodName"
}

data class IfixExternMethod(
    val declaringType: String,
    val methodName: String,
    val paramCount: Int,
    val isGeneric: Boolean
) {
    val shortDeclaringType: String get() = declaringType.substringBefore(',').trim()
    val displaySignature: String get() = "$shortDeclaringType::$methodName"
}

data class IfixFieldInfo(
    val declaringType: String,
    val fieldName: String,
    val isNew: Boolean
) {
    val shortDeclaringType: String get() = declaringType.substringBefore(',').trim()
}

data class IfixInternString(
    val index: Int,
    val lengthPrefixOffset: Int,
    val contentOffset: Int,
    val byteLength: Int,
    val value: String
)

data class IfixPatchInfo(
    val magicHex: String,
    val interfaceBridgeType: String,
    val wrappersManagerType: String,
    val assemblyTag: String,
    val hasBridgeFlag: Boolean,
    val externTypes: List<String>,
    val vmMethodCount: Int,
    val totalInstructionCount: Int,
    val externMethods: List<IfixExternMethod>,
    val internStringCount: Int,
    val embeddedBase64Count: Int,
    val internStrings: List<IfixInternString>,
    val fieldCount: Int,
    val newFieldCount: Int,
    val fields: List<IfixFieldInfo>,
    val staticFieldCount: Int,
    val anonymousStoreyCount: Int,
    val fixMethods: List<IfixFixMethod>,
    val newClassCount: Int,
    val parsedByteCount: Int,
    val totalByteCount: Int
) {
    val shortBridgeName: String get() = interfaceBridgeType.substringBefore(',').trim()
    val assemblyVersion: String?
        get() = Regex("Version=([0-9.]+)").find(interfaceBridgeType)?.groupValues?.getOrNull(1)
    val isCompleteParse: Boolean get() = parsedByteCount == totalByteCount
}

/**
 * Pure-Kotlin parser & length-safe string patcher for Tencent InjectFix (IFix)
 * binary patch files (`0x66A319B20DB4A2CB`) and standard ZIP containers.
 */
object IfixPatchParser {

    /** Little-endian UInt64 magic header (`CB A2 B4 0D B2 19 A3 66`). */
    const val IFIX_MAGIC: Long = 0x66A319B20DB4A2CBL
    private const val MAX_INTERN_STRING_PREVIEW_BYTES = 16 * 1024
    private const val MAX_ZIP_ENTRIES = 200
    private const val MAX_ZIP_UNCOMPRESSED_BYTES = 64L * 1024L * 1024L

    fun isZipArchive(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        return bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (
                (bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()) ||
                    (bytes[2] == 0x05.toByte() && bytes[3] == 0x06.toByte()) ||
                    (bytes[2] == 0x07.toByte() && bytes[3] == 0x08.toByte())
                )
    }

    fun isIfixPatch(bytes: ByteArray): Boolean {
        if (bytes.size < 16) return false
        val magic = ByteBuffer.wrap(bytes, 0, 8).order(ByteOrder.LITTLE_ENDIAN).long
        return magic == IFIX_MAGIC
    }

    /**
     * Safely extracts files from a ZIP archive in memory into [BundleNode]s,
     * rejecting Zip Slip paths and enforcing memory limits.
     */
    fun readZipNodes(bytes: ByteArray): List<BundleNode> {
        val nodes = mutableListOf<BundleNode>()
        var totalBytes = 0L
        var index = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                if (nodes.size >= MAX_ZIP_ENTRIES) {
                    error("Gói ZIP vượt quá giới hạn $MAX_ZIP_ENTRIES tệp")
                }
                val safePath = sanitizeZipPath(entry.name)
                if (safePath.isEmpty()) {
                    zis.closeEntry()
                    continue
                }
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val read = zis.read(buf)
                    if (read <= 0) break
                    totalBytes += read
                    if (totalBytes > MAX_ZIP_UNCOMPRESSED_BYTES) {
                        error("Gói ZIP vượt quá giới hạn giải nén 64 MB")
                    }
                    out.write(buf, 0, read)
                }
                zis.closeEntry()
                val payload = out.toByteArray()
                nodes.add(
                    BundleNode(
                        id = "zip_${index}_${UUID.randomUUID().toString().take(8)}",
                        path = safePath,
                        originalOffset = 0L,
                        flags = entry.method.coerceAtLeast(0),
                        data = payload,
                        contentType = UnityBundleParser.detectContentType(safePath, payload),
                        isModified = false
                    )
                )
                index++
            }
        }
        return nodes
    }

    /**
     * Rebuilds a valid ZIP archive from the given [nodes].
     */
    fun buildZipArchive(nodes: List<BundleNode>, compress: Boolean = true): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            zos.setLevel(if (compress) Deflater.DEFAULT_COMPRESSION else Deflater.NO_COMPRESSION)
            val seenPaths = HashSet<String>()
            for (node in nodes) {
                val clean = sanitizeZipPath(node.path).ifEmpty { "entry_${seenPaths.size}.bin" }
                var finalPath = clean
                var suffix = 1
                while (!seenPaths.add(finalPath)) {
                    val dot = clean.lastIndexOf('.')
                    finalPath = if (dot > 0) {
                        "${clean.substring(0, dot)}_$suffix${clean.substring(dot)}"
                    } else {
                        "${clean}_$suffix"
                    }
                    suffix++
                }
                val entry = ZipEntry(finalPath)
                zos.putNextEntry(entry)
                zos.write(node.data)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun sanitizeZipPath(raw: String): String {
        val normalized = raw.replace('\\', '/').trimStart('/')
        val parts = normalized.split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
        return parts.joinToString("/")
    }

    /**
     * Parses a Tencent InjectFix (IFix) binary patch. Returns null if magic does not match
     * or the binary is truncated/corrupted.
     */
    fun parse(bytes: ByteArray): IfixPatchInfo? {
        if (!isIfixPatch(bytes)) return null
        return try {
            val r = LittleEndianReader(bytes)
            val magic = r.readLong()
            val magicHex = "0x%016X".format(magic)
            val bridgeType = r.readDotNetString()

            val externTypeCount = r.readInt()
            require(externTypeCount in 0..100_000) { "externTypeCount không hợp lệ: $externTypeCount" }
            val externTypes = ArrayList<String>(externTypeCount)
            for (i in 0 until externTypeCount) {
                externTypes.add(r.readDotNetString())
            }
            fun typeAt(idx: Int): String = externTypes.getOrNull(idx) ?: "Type#$idx"

            val vmMethodCount = r.readInt()
            require(vmMethodCount in 0..200_000) { "vmMethodCount không hợp lệ: $vmMethodCount" }
            var totalInstructions = 0
            for (i in 0 until vmMethodCount) {
                val codeLen = r.readInt()
                require(codeLen in 0..2_000_000) { "codeLen không hợp lệ: $codeLen" }
                totalInstructions += codeLen
                r.skip(codeLen.toLong() * 8L)
                val ehCount = r.readInt()
                require(ehCount in 0..100_000) { "ehCount không hợp lệ: $ehCount" }
                r.skip(ehCount.toLong() * 24L)
            }

            val externMethodCount = r.readInt()
            require(externMethodCount in 0..200_000) { "externMethodCount không hợp lệ: $externMethodCount" }
            val externMethods = ArrayList<IfixExternMethod>(externMethodCount)
            for (i in 0 until externMethodCount) {
                val isGeneric = r.readBool()
                val declIdx = r.readInt()
                val name = r.readDotNetString()
                val paramCount = r.readInt()
                require(paramCount in 0..256) { "paramCount không hợp lệ: $paramCount" }
                r.skip(paramCount.toLong() * 4L)
                if (isGeneric) {
                    val genCount = r.readInt()
                    require(genCount in 0..64) { "genCount không hợp lệ: $genCount" }
                    r.skip(genCount.toLong() * 4L)
                }
                externMethods.add(
                    IfixExternMethod(
                        declaringType = typeAt(declIdx),
                        methodName = name,
                        paramCount = paramCount,
                        isGeneric = isGeneric
                    )
                )
            }

            val internStringCount = r.readInt()
            require(internStringCount in 0..500_000) { "internStringCount không hợp lệ: $internStringCount" }
            val internStrings = ArrayList<IfixInternString>(min(internStringCount, 5000))
            var base64BlobCount = 0
            for (i in 0 until internStringCount) {
                val prefixOffset = r.position
                val byteLen = r.read7BitEncodedInt()
                require(byteLen in 0..(bytes.size - r.position)) { "Độ dài chuỗi IFix không hợp lệ: $byteLen" }
                val contentOffset = r.position
                if (byteLen <= MAX_INTERN_STRING_PREVIEW_BYTES) {
                    val value = String(bytes, contentOffset, byteLen, Charsets.UTF_8)
                    if (isLikelyBase64Blob(value)) base64BlobCount++
                    internStrings.add(
                        IfixInternString(
                            index = i,
                            lengthPrefixOffset = prefixOffset,
                            contentOffset = contentOffset,
                            byteLength = byteLen,
                            value = value
                        )
                    )
                } else {
                    val sampleLen = min(byteLen, 64)
                    val sample = String(bytes, contentOffset, sampleLen, Charsets.UTF_8)
                    if (isLikelyBase64Blob(sample, minLength = 40)) {
                        base64BlobCount++
                    }
                }
                r.skip(byteLen.toLong())
            }

            val fieldCount = r.readInt()
            require(fieldCount in 0..200_000) { "fieldCount không hợp lệ: $fieldCount" }
            var newFieldCount = 0
            val fields = ArrayList<IfixFieldInfo>(fieldCount)
            for (i in 0 until fieldCount) {
                val isNew = r.readBool()
                val declIdx = r.readInt()
                val fName = r.readDotNetString()
                if (isNew) {
                    newFieldCount++
                    r.skip(8L) // fieldTypeIndex + methodIndex
                }
                fields.add(
                    IfixFieldInfo(
                        declaringType = typeAt(declIdx),
                        fieldName = fName,
                        isNew = isNew
                    )
                )
            }

            val staticFieldCount = r.readInt()
            require(staticFieldCount in 0..100_000) { "staticFieldCount không hợp lệ: $staticFieldCount" }
            r.skip(staticFieldCount.toLong() * 8L)

            val anonymousStoreyCount = r.readInt()
            require(anonymousStoreyCount in 0..100_000) { "anonymousStoreyCount không hợp lệ: $anonymousStoreyCount" }
            for (i in 0 until anonymousStoreyCount) {
                val fc = r.readInt()
                require(fc in 0..10_000) { "anonymousStorey fieldCount không hợp lệ" }
                r.skip(fc.toLong() * 4L + 8L) // fieldTypes + ctorId + ctorParamCount
                val slotCount = r.readInt()
                require(slotCount in 0..10_000) { "slotCount không hợp lệ" }
                r.skip(slotCount.toLong() * 4L)
                val vtableCount = r.readInt()
                require(vtableCount in 0..10_000) { "vtableCount không hợp lệ" }
                r.skip(vtableCount.toLong() * 4L)
            }

            val wrappersManagerType = if (r.hasRemaining()) r.readDotNetString() else ""
            val assemblyTag = if (r.hasRemaining()) r.readDotNetString() else ""
            val hasBridgeFlag = if (r.hasRemaining()) r.readBool() else false

            val fixMethods = mutableListOf<IfixFixMethod>()
            if (r.remaining() >= 4) {
                val fixCount = r.readInt()
                if (fixCount in 0..50_000) {
                    for (i in 0 until fixCount) {
                        val isGeneric = r.readBool()
                        val declIdx = r.readInt()
                        val name = r.readDotNetString()
                        val paramCount = r.readInt()
                        val paramTypes = ArrayList<String>(paramCount.coerceAtLeast(0))
                        for (p in 0 until paramCount) {
                            paramTypes.add(typeAt(r.readInt()))
                        }
                        if (isGeneric) {
                            val genCount = r.readInt()
                            r.skip(genCount.toLong() * 4L)
                        }
                        val vmMethodId = r.readInt()
                        fixMethods.add(
                            IfixFixMethod(
                                declaringType = typeAt(declIdx),
                                methodName = name,
                                paramTypes = paramTypes,
                                vmMethodId = vmMethodId,
                                isGeneric = isGeneric
                            )
                        )
                    }
                }
            }

            val newClassCount = if (r.remaining() >= 4) r.readInt().coerceAtLeast(0) else 0

            IfixPatchInfo(
                magicHex = magicHex,
                interfaceBridgeType = bridgeType,
                wrappersManagerType = wrappersManagerType,
                assemblyTag = assemblyTag,
                hasBridgeFlag = hasBridgeFlag,
                externTypes = externTypes,
                vmMethodCount = vmMethodCount,
                totalInstructionCount = totalInstructions,
                externMethods = externMethods,
                internStringCount = internStringCount,
                embeddedBase64Count = base64BlobCount,
                internStrings = internStrings,
                fieldCount = fieldCount,
                newFieldCount = newFieldCount,
                fields = fields,
                staticFieldCount = staticFieldCount,
                anonymousStoreyCount = anonymousStoreyCount,
                fixMethods = fixMethods,
                newClassCount = newClassCount,
                parsedByteCount = r.position,
                totalByteCount = bytes.size
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Converts structured IFix metadata (fix hooks, extern methods, fields, readable internStrings)
     * into [ExtractedEntry] items for HyperLock's unified inspector list.
     */
    fun extractEntries(
        node: BundleNode,
        info: IfixPatchInfo,
        strictFilter: Boolean = true,
        maxResults: Int = 8_000
    ): List<ExtractedEntry> {
        val out = ArrayList<ExtractedEntry>()
        var idx = 0

        for (fix in info.fixMethods) {
            out.add(
                ExtractedEntry(
                    id = "${node.id}_fix_${idx++}",
                    nodeId = node.id,
                    nodeName = node.displayName,
                    offset = fix.vmMethodId,
                    value = "FIX: ${fix.displaySignature} (VM#${fix.vmMethodId})",
                    kind = ExtractedSymbolKind.FUNCTION,
                    occurrences = 1
                )
            )
        }

        for (str in info.internStrings) {
            if (out.size >= maxResults) break
            val v = str.value.trim()
            if (v.isEmpty()) continue
            // Skip large Base64 payloads so the UI list remains snappy
            if (v.length > 240 && isLikelyBase64Blob(v, minLength = 120)) continue
            val kind = if (v.startsWith("http://") || v.startsWith("https://") || v.contains('/')) {
                ExtractedSymbolKind.PATH
            } else {
                ExtractedSymbolKind.STRING
            }
            if (strictFilter && v.length < 2) continue
            out.add(
                ExtractedEntry(
                    id = "${node.id}_str_${str.index}_${idx++}",
                    nodeId = node.id,
                    nodeName = node.displayName,
                    offset = str.contentOffset,
                    value = v,
                    kind = kind,
                    occurrences = 1
                )
            )
        }

        for (em in info.externMethods) {
            if (out.size >= maxResults) break
            out.add(
                ExtractedEntry(
                    id = "${node.id}_em_${idx++}",
                    nodeId = node.id,
                    nodeName = node.displayName,
                    offset = 0,
                    value = em.displaySignature,
                    kind = ExtractedSymbolKind.FUNCTION,
                    occurrences = 1
                )
            )
        }

        for (field in info.fields.take(500)) {
            if (out.size >= maxResults) break
            val prefix = if (field.isNew) "NEW " else ""
            out.add(
                ExtractedEntry(
                    id = "${node.id}_fld_${idx++}",
                    nodeId = node.id,
                    nodeName = node.displayName,
                    offset = 0,
                    value = "$prefix${field.shortDeclaringType}.${field.fieldName}",
                    kind = ExtractedSymbolKind.FUNCTION,
                    occurrences = 1
                )
            )
        }

        for (type in info.externTypes) {
            if (out.size >= maxResults) break
            out.add(
                ExtractedEntry(
                    id = "${node.id}_type_${idx++}",
                    nodeId = node.id,
                    nodeName = node.displayName,
                    offset = 0,
                    value = type.substringBefore(',').trim(),
                    kind = ExtractedSymbolKind.PATH,
                    occurrences = 1
                )
            )
        }

        return out
    }

    /**
     * Patches exact occurrences inside IFix's `internStrings` table while updating each string's
     * .NET 7-bit LEB128 byte-length prefix so the binary remains valid.
     * Returns pair of (updatedBytes, replacedCount).
     */
    fun patchInternStrings(
        bytes: ByteArray,
        original: String,
        replacement: String,
        targetContentOffset: Int = -1,
        replaceAll: Boolean = false
    ): Pair<ByteArray, Int> {
        val info = parse(bytes) ?: return bytes to 0
        val targets = info.internStrings.filter { entry ->
            if (replaceAll) {
                entry.value == original || entry.value.trim() == original.trim()
            } else {
                entry.contentOffset == targetContentOffset &&
                    (entry.value == original || entry.value.trim() == original.trim())
            }
        }
        if (targets.isEmpty()) return bytes to 0

        val out = ByteArrayOutputStream(bytes.size + 64)
        var cursor = 0
        var replaced = 0
        for (entry in targets.sortedBy { it.lengthPrefixOffset }) {
            if (entry.lengthPrefixOffset < cursor) continue
            out.write(bytes, cursor, entry.lengthPrefixOffset - cursor)
            val updatedValue = if (entry.value == original) {
                replacement
            } else {
                entry.value.replace(original, replacement)
            }
            val encoded = updatedValue.toByteArray(Charsets.UTF_8)
            write7BitEncodedInt(out, encoded.size)
            out.write(encoded)
            cursor = entry.contentOffset + entry.byteLength
            replaced++
        }
        if (cursor < bytes.size) {
            out.write(bytes, cursor, bytes.size - cursor)
        }
        return out.toByteArray() to replaced
    }

    private fun isLikelyBase64Blob(s: String, minLength: Int = 180): Boolean {
        if (s.length < minLength) return false
        if (s.startsWith("iVBORw0KGgo") || s.startsWith("/9j/4AAQ")) return true
        val sample = min(s.length, 256)
        var b64Chars = 0
        for (i in 0 until sample) {
            val ch = s[i]
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '+' || ch == '/' || ch == '=') {
                b64Chars++
            }
        }
        return b64Chars.toDouble() / sample >= 0.96
    }

    private fun write7BitEncodedInt(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while (v >= 0x80) {
            out.write((v or 0x80) and 0xFF)
            v = v ushr 7
        }
        out.write(v and 0xFF)
    }

    private class LittleEndianReader(private val data: ByteArray) {
        var position: Int = 0

        fun remaining(): Int = data.size - position
        fun hasRemaining(): Boolean = position < data.size

        fun readBool(): Boolean {
            require(position < data.size) { "EOF khi đọc Boolean tại $position" }
            return data[position++] != 0.toByte()
        }

        fun readInt(): Int {
            require(position + 4 <= data.size) { "EOF khi đọc Int32 LE tại $position" }
            val value = ByteBuffer.wrap(data, position, 4).order(ByteOrder.LITTLE_ENDIAN).int
            position += 4
            return value
        }

        fun readLong(): Long {
            require(position + 8 <= data.size) { "EOF khi đọc Int64 LE tại $position" }
            val value = ByteBuffer.wrap(data, position, 8).order(ByteOrder.LITTLE_ENDIAN).long
            position += 8
            return value
        }

        fun read7BitEncodedInt(): Int {
            var count = 0
            var shift = 0
            while (true) {
                require(shift < 35 && position < data.size) { "7-bit int không hợp lệ tại $position" }
                val b = data[position++].toInt() and 0xFF
                count = count or ((b and 0x7F) shl shift)
                shift += 7
                if ((b and 0x80) == 0) return count
            }
        }

        fun readDotNetString(): String {
            val len = read7BitEncodedInt()
            require(len in 0..(data.size - position)) { "EOF khi đọc chuỗi độ dài $len tại $position" }
            val text = String(data, position, len, Charsets.UTF_8)
            position += len
            return text
        }

        fun skip(count: Long) {
            require(count >= 0 && position.toLong() + count <= data.size.toLong()) {
                "EOF khi bỏ qua $count byte tại $position/${data.size}"
            }
            position += count.toInt()
        }
    }
}
