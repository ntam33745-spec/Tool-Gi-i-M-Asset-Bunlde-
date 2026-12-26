package com.example.engine

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.min

/**
 * Real binary UnityFS AssetBundle parser (format versions 6, 7, 8+).
 * Supports uncompressed, LZ4, and LZ4HC block streams, and gracefully falls back
 * to Raw Binary / Decrypt mode for encrypted or unknown formats.
 */
object UnityBundleParser {

    fun parse(
        fileName: String,
        sourceUri: String?,
        originalBytes: ByteArray,
        cipherConfig: CipherConfig = CipherConfig()
    ): ParsedBundle {
        val workingBytes = if (cipherConfig.mode != CipherMode.NONE) {
            CipherEngine.decrypt(originalBytes, cipherConfig)
        } else {
            originalBytes
        }

        val entropy = CipherEngine.computeEntropy(workingBytes)
        val sha256 = CipherEngine.sha256Hex(workingBytes)

        if (!CipherEngine.startsWithUnityFs(workingBytes, 0)) {
            if (IfixPatchParser.isIfixPatch(workingBytes)) {
                val ifix = IfixPatchParser.parse(workingBytes)
                if (ifix != null) {
                    val node = BundleNode(
                        id = "ifix_0",
                        path = fileName,
                        originalOffset = 0L,
                        flags = 0,
                        data = workingBytes,
                        contentType = NodeContentType.IFIX,
                        isModified = false
                    )
                    return ParsedBundle(
                        fileName = fileName,
                        sourceUri = sourceUri,
                        header = null,
                        blocks = emptyList(),
                        nodes = listOf(node),
                        rawBytes = workingBytes,
                        cipherApplied = cipherConfig,
                        entropy = entropy,
                        sha256 = sha256,
                        isValidUnityFs = false,
                        statusNote = null,
                        hasUnsavedChanges = false,
                        tilde3dInfo = parseTilde3dFileInfo(fileName),
                        containerKind = ContainerKind.IFIX,
                        ifixInfo = ifix
                    )
                }
            }

            if (IfixPatchParser.isZipArchive(workingBytes)) {
                val zipResult = try {
                    val zipNodes = IfixPatchParser.readZipNodes(workingBytes)
                    if (zipNodes.isNotEmpty()) {
                        val firstIfix = zipNodes.firstOrNull { it.contentType == NodeContentType.IFIX }
                            ?.let { IfixPatchParser.parse(it.data) }
                        ParsedBundle(
                            fileName = fileName,
                            sourceUri = sourceUri,
                            header = null,
                            blocks = emptyList(),
                            nodes = zipNodes,
                            rawBytes = workingBytes,
                            cipherApplied = cipherConfig,
                            entropy = entropy,
                            sha256 = sha256,
                            isValidUnityFs = false,
                            statusNote = null,
                            hasUnsavedChanges = false,
                            tilde3dInfo = parseTilde3dFileInfo(fileName),
                            containerKind = ContainerKind.ZIP,
                            ifixInfo = firstIfix
                        )
                    } else null
                } catch (_: Exception) {
                    null
                }
                if (zipResult != null) return zipResult
            }

            return createRawFallback(
                fileName = fileName,
                sourceUri = sourceUri,
                bytes = workingBytes,
                cipherConfig = cipherConfig,
                entropy = entropy,
                sha256 = sha256,
                note = "Không tìm thấy chữ ký UnityFS / IFix / ZIP. Tệp có thể bị mã hóa XOR/AES hoặc có header giả — hãy thử Quét XOR hoặc nhập khóa giải mã."
            )
        }

        return try {
            parseUnityFs(fileName, sourceUri, workingBytes, cipherConfig, entropy, sha256)
        } catch (e: Exception) {
            createRawFallback(
                fileName = fileName,
                sourceUri = sourceUri,
                bytes = workingBytes,
                cipherConfig = cipherConfig,
                entropy = entropy,
                sha256 = sha256,
                note = "Phát hiện header UnityFS nhưng lỗi giải nén khối: ${e.message ?: "không rõ"}"
            )
        }
    }

    private fun parseUnityFs(
        fileName: String,
        sourceUri: String?,
        bytes: ByteArray,
        cipherConfig: CipherConfig,
        entropy: Double,
        sha256: String
    ): ParsedBundle {
        val reader = BigEndianReader(bytes)

        val signature = reader.readCString()
        val formatVersion = reader.readInt()
        val unityVersion = reader.readCString()
        val engineVersion = reader.readCString()
        val totalFileSize = reader.readLong()
        val compressedBlocksInfoSize = reader.readInt()
        val uncompressedBlocksInfoSize = reader.readInt()
        val flags = reader.readInt()

        val header = UnityBundleHeader(
            signature = signature,
            formatVersion = formatVersion,
            unityVersion = unityVersion,
            engineVersion = engineVersion,
            totalFileSize = totalFileSize,
            compressedBlocksInfoSize = compressedBlocksInfoSize,
            uncompressedBlocksInfoSize = uncompressedBlocksInfoSize,
            flags = flags
        )

        if (formatVersion >= 7) {
            reader.align(16)
        }

        val effectiveSize = if (header.totalFileSize in 1L..bytes.size.toLong()) {
            header.totalFileSize.toInt()
        } else {
            bytes.size
        }

        val dataStartPos: Int
        val blocksInfoCompressed: ByteArray

        if (header.blocksInfoAtEnd) {
            dataStartPos = reader.position
            val infoStart = (effectiveSize - compressedBlocksInfoSize).coerceAtLeast(dataStartPos)
            blocksInfoCompressed = bytes.copyOfRange(infoStart, min(effectiveSize, infoStart + compressedBlocksInfoSize))
        } else {
            blocksInfoCompressed = reader.readBytes(compressedBlocksInfoSize)
            if (header.needsPaddingAtStart) {
                reader.align(16)
            }
            dataStartPos = reader.position
        }

        val blocksInfoBytes = decompressByType(
            data = blocksInfoCompressed,
            uncompressedSize = uncompressedBlocksInfoSize,
            type = header.compressionType
        )

        val infoReader = BigEndianReader(blocksInfoBytes)
        // 16-byte uncompressed data hash
        infoReader.skip(16)

        val blockCount = infoReader.readInt()
        require(blockCount in 0..100_000) { "Số lượng StorageBlock không hợp lệ: $blockCount" }
        val blocks = ArrayList<StorageBlock>(blockCount)
        for (i in 0 until blockCount) {
            val uncompressed = infoReader.readInt()
            val compressed = infoReader.readInt()
            val blockFlags = infoReader.readUnsignedShort()
            blocks.add(StorageBlock(uncompressed, compressed, blockFlags))
        }

        val nodeCount = infoReader.readInt()
        require(nodeCount in 0..100_000) { "Số lượng Node không hợp lệ: $nodeCount" }
        data class RawNodeEntry(val offset: Long, val size: Long, val flags: Int, val path: String)
        val rawNodes = ArrayList<RawNodeEntry>(nodeCount)
        for (i in 0 until nodeCount) {
            val nOffset = infoReader.readLong()
            val nSize = infoReader.readLong()
            val nFlags = infoReader.readInt()
            val nPath = infoReader.readCString()
            rawNodes.add(RawNodeEntry(nOffset, nSize, nFlags, nPath))
        }

        // Decompress all storage blocks into a unified byte stream
        val totalUncompressed = blocks.sumOf { it.uncompressedSize.toLong() }
        if (totalUncompressed > 64L * 1024L * 1024L) {
            error("Bundle vượt quá giới hạn bộ nhớ giải nén trực tiếp (64 MB)")
        }

        val dataStream = ByteArrayOutputStream(totalUncompressed.toInt().coerceAtLeast(0))
        reader.position = dataStartPos
        for (block in blocks) {
            val compressedSlice = reader.readBytes(block.compressedSize)
            val decompressed = decompressByType(
                data = compressedSlice,
                uncompressedSize = block.uncompressedSize,
                type = block.compressionType
            )
            dataStream.write(decompressed)
        }
        val unifiedData = dataStream.toByteArray()

        val nodes = rawNodes.mapIndexed { idx, entry ->
            val start = entry.offset.toInt().coerceIn(0, unifiedData.size)
            val end = (entry.offset + entry.size).toInt().coerceIn(start, unifiedData.size)
            val payload = unifiedData.copyOfRange(start, end)
            BundleNode(
                id = "${idx}_${UUID.randomUUID().toString().take(8)}",
                path = entry.path,
                originalOffset = entry.offset,
                flags = entry.flags,
                data = payload,
                contentType = detectContentType(entry.path, payload),
                isModified = false
            )
        }

        val trailingBytes = if (header.totalFileSize in 1L until bytes.size.toLong()) {
            val tailLen = (bytes.size.toLong() - header.totalFileSize).coerceAtMost(1024L * 1024L).toInt()
            bytes.copyOfRange(header.totalFileSize.toInt(), header.totalFileSize.toInt() + tailLen)
        } else {
            ByteArray(0)
        }

        return ParsedBundle(
            fileName = fileName,
            sourceUri = sourceUri,
            header = header,
            blocks = blocks,
            nodes = nodes,
            rawBytes = bytes,
            cipherApplied = cipherConfig,
            entropy = entropy,
            sha256 = sha256,
            isValidUnityFs = true,
            statusNote = null,
            hasUnsavedChanges = false,
            trailingBytes = trailingBytes,
            tilde3dInfo = parseTilde3dFileInfo(fileName)
        )
    }

    private fun decompressByType(
        data: ByteArray,
        uncompressedSize: Int,
        type: CompressionType
    ): ByteArray {
        return when (type) {
            CompressionType.NONE -> {
                if (data.size == uncompressedSize) data
                else data.copyOf(uncompressedSize.coerceAtMost(data.size))
            }
            CompressionType.LZ4, CompressionType.LZ4HC -> {
                Lz4Codec.decompress(data, uncompressedSize)
            }
            CompressionType.LZMA -> {
                error("Nén LZMA chưa được hỗ trợ trong trình giải nén trực tiếp — hãy kiểm tra ở chế độ Hex")
            }
            CompressionType.UNKNOWN -> {
                error("Kiểu nén không xác định (flags=${type.id})")
            }
        }
    }

    private fun createRawFallback(
        fileName: String,
        sourceUri: String?,
        bytes: ByteArray,
        cipherConfig: CipherConfig,
        entropy: Double,
        sha256: String,
        note: String
    ): ParsedBundle {
        val rawNode = BundleNode(
            id = "raw_0",
            path = fileName,
            originalOffset = 0L,
            flags = 0,
            data = bytes,
            contentType = detectContentType(fileName, bytes),
            isModified = false
        )
        return ParsedBundle(
            fileName = fileName,
            sourceUri = sourceUri,
            header = null,
            blocks = emptyList(),
            nodes = listOf(rawNode),
            rawBytes = bytes,
            cipherApplied = cipherConfig,
            entropy = entropy,
            sha256 = sha256,
            isValidUnityFs = false,
            statusNote = note,
            hasUnsavedChanges = false,
            tilde3dInfo = parseTilde3dFileInfo(fileName)
        )
    }

    fun detectContentType(path: String, bytes: ByteArray): NodeContentType {
        val lower = path.lowercase()
        if (IfixPatchParser.isIfixPatch(bytes)) return NodeContentType.IFIX
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) return NodeContentType.PNG

        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        ) return NodeContentType.JPEG

        if (bytes.size >= 12 &&
            bytes.copyOfRange(0, 4).contentEquals("RIFF".toByteArray()) &&
            bytes.copyOfRange(8, 12).contentEquals("WEBP".toByteArray())
        ) return NodeContentType.WEBP

        if (lower.endsWith(".ogg") || lower.endsWith(".wav") || lower.endsWith(".mp3") || lower.endsWith(".ress")) {
            if (bytes.size >= 4 && (bytes.copyOfRange(0, 4).contentEquals("OggS".toByteArray()) ||
                    bytes.copyOfRange(0, 4).contentEquals("RIFF".toByteArray()))
            ) return NodeContentType.AUDIO
        }

        if (lower.endsWith(".json") || lower.endsWith(".manifest")) {
            return NodeContentType.JSON
        }

        if (lower.endsWith(".txt") || lower.endsWith(".xml") || lower.endsWith(".yaml") ||
            lower.endsWith(".cfg") || lower.endsWith(".ini") || lower.endsWith(".csv") ||
            lower.endsWith(".shader") || lower.endsWith(".lua")
        ) {
            return NodeContentType.TEXT
        }

        if (isMostlyPrintableUtf8(bytes)) {
            val trimmed = bytes.decodeToString().trimStart()
            return if (trimmed.startsWith("{") || trimmed.startsWith("[")) NodeContentType.JSON else NodeContentType.TEXT
        }

        if (lower.startsWith("cab-") || lower.endsWith(".assets") || lower.endsWith(".sharedassets")) {
            return NodeContentType.SERIALIZED
        }

        return NodeContentType.BINARY
    }

    fun isMostlyPrintableUtf8(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val sample = min(bytes.size, 2048)
        var printable = 0
        var zeroCount = 0
        for (i in 0 until sample) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) zeroCount++
            if (b == 9 || b == 10 || b == 13 || b >= 32) printable++
        }
        if (zeroCount > sample / 20) return false
        return printable.toDouble() / sample >= 0.88
    }

    /**
     * Scans a node's binary bytes for readable ASCII/UTF-8 strings (>= minLen chars)
     * so users can easily find & patch text inside binary AssetBundle nodes.
     */
    fun extractStrings(bytes: ByteArray, minLen: Int = 4, maxResults: Int = 300): List<ExtractedString> {
        val result = mutableListOf<ExtractedString>()
        var start = -1
        val sb = StringBuilder()
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            if (v in 32..126) {
                if (start == -1) start = i
                sb.append(v.toChar())
            } else {
                if (start != -1 && sb.length >= minLen) {
                    result.add(ExtractedString(start, sb.toString()))
                    if (result.size >= maxResults) return result
                }
                start = -1
                sb.clear()
            }
        }
        if (start != -1 && sb.length >= minLen && result.size < maxResults) {
            result.add(ExtractedString(start, sb.toString()))
        }
        return result
    }

    /**
     * Parses Unity SerializedFile header (versions 17–22+) for CAB-* / .assets nodes.
     */
    fun parseSerializedFileInfo(bytes: ByteArray): SerializedFileInfo? {
        if (bytes.size < 48) return null
        return try {
            val be = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
            val version = be.getInt(8)
            if (version !in 14..30) return null

            val metadataSize: Int
            val fileSize: Long
            val dataOffset: Long
            val isBigEndian: Boolean
            val verOffset: Int

            if (version >= 22) {
                isBigEndian = (bytes[16].toInt() and 0xFF) != 0
                metadataSize = be.getInt(20)
                fileSize = be.getLong(24)
                dataOffset = be.getLong(32)
                verOffset = 48
            } else {
                metadataSize = be.getInt(0)
                fileSize = be.getInt(4).toLong() and 0xFFFFFFFFL
                dataOffset = be.getInt(12).toLong() and 0xFFFFFFFFL
                isBigEndian = (bytes[16].toInt() and 0xFF) != 0
                verOffset = 20
            }

            if (fileSize <= 0L || fileSize > bytes.size.toLong() * 2L || dataOffset < 0L || dataOffset > bytes.size.toLong()) {
                return null
            }
            if (verOffset >= bytes.size) return null

            var p = verOffset
            val endLimit = min(bytes.size, verOffset + 64)
            while (p < endLimit && bytes[p] != 0.toByte()) p++
            val unityVersion = String(bytes, verOffset, p - verOffset, Charsets.UTF_8)
                .takeIf { it.isNotEmpty() && it.all { ch -> ch.code in 32..126 } }
                ?: return null

            val payloadOrder = if (isBigEndian) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
            val platIdx = p + 1
            val targetPlatformId = if (platIdx + 4 <= bytes.size) {
                ByteBuffer.wrap(bytes, platIdx, 4).order(payloadOrder).int
            } else -1
            val enableTypeTree = if (platIdx + 4 < bytes.size) (bytes[platIdx + 4].toInt() and 0xFF) != 0 else false
            val typeCount = if (platIdx + 9 <= bytes.size) {
                ByteBuffer.wrap(bytes, platIdx + 5, 4).order(payloadOrder).int.coerceIn(0, 100_000)
            } else 0

            SerializedFileInfo(
                version = version,
                isBigEndian = isBigEndian,
                metadataSize = metadataSize,
                fileSize = fileSize,
                dataOffset = dataOffset,
                unityVersion = unityVersion,
                targetPlatformId = targetPlatformId,
                targetPlatformName = platformName(targetPlatformId),
                enableTypeTree = enableTypeTree,
                typeCount = typeCount
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun platformName(id: Int): String = when (id) {
        2 -> "macOS"
        4 -> "macOS x64"
        5 -> "Windows"
        9 -> "iOS"
        13 -> "Android"
        19 -> "Windows x64"
        20 -> "WebGL"
        24 -> "Linux x64"
        25 -> "Windows UWP"
        else -> if (id >= 0) "Platform #$id" else "Không rõ"
    }

    private val IDENTIFIER_REGEX = Regex("^[A-Za-z_][A-Za-z0-9_.\\[\\]]{2,80}$")
    private val SHADER_PREFIXES = listOf(
        "BRMobile/", "Mobile/", "Hidden/", "Custom/", "UI/", "Unlit/",
        "Legacy/", "Particles/", "Nature/", "Sprites/", "Standard",
        "Skybox/", "FX/", "GUI/"
    )
    private val PATH_EXTENSIONS = listOf(
        ".shader", ".asset", ".prefab", ".json", ".png", ".jpg", ".jpeg",
        ".webp", ".ogg", ".wav", ".mp3", ".xml", ".yaml", ".lua", ".txt",
        ".mat", ".fbx", ".anim", ".controller", ".bytes"
    )

    fun classifyExtractedValue(raw: String, strictFilter: Boolean = true): ExtractedSymbolKind? {
        val s = raw.trim()
        if (s.length < 3) return null

        val lower = s.lowercase()
        val hasPathChars = s.all { ch ->
            ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch in "/_-. ()"
        }

        if (hasPathChars && (lower.endsWith(".shader") || SHADER_PREFIXES.any { s.startsWith(it) })) {
            return ExtractedSymbolKind.SHADER
        }
        if (hasPathChars && (
                s.startsWith("Assets/") || s.startsWith("assets/") ||
                    s.startsWith("Resources/") || s.startsWith("resources/") ||
                    s.startsWith("avatar/") || s.startsWith("config/") ||
                    (s.contains('/') && PATH_EXTENSIONS.any { lower.endsWith(it) })
                )
        ) {
            return ExtractedSymbolKind.PATH
        }

        if (IDENTIFIER_REGEX.matches(s) && s.any { it.isLetter() }) {
            return ExtractedSymbolKind.FUNCTION
        }

        if (!strictFilter) return ExtractedSymbolKind.STRING

        // Filter out noisy binary sequences when showing the clean extracted overview
        val alphaNum = s.count { it.isLetterOrDigit() }
        val ratio = alphaNum.toDouble() / s.length.toDouble()
        val hasWordChars = s.count { it.isLetter() } >= 3
        val looksLikeGarbage = s.contains("`") || s.count { it in "^~|\\" } >= 1
        return if (hasWordChars && ratio >= 0.65 && !looksLikeGarbage && s.length <= 160) {
            ExtractedSymbolKind.STRING
        } else {
            null
        }
    }

    /**
     * Extracts categorized functions/identifiers, shaders, asset paths, and readable strings
     * from a single BundleNode. Set [deduplicate] = true to merge duplicate entries and show occurrence count.
     */
    fun extractEntries(
        node: BundleNode,
        minLen: Int = 3,
        maxResults: Int = 15_000,
        deduplicate: Boolean = true,
        strictFilter: Boolean = true
    ): List<ExtractedEntry> {
        val rawStrings = extractStrings(node.data, minLen = minLen, maxResults = maxResults * 2)
        if (rawStrings.isEmpty()) return emptyList()

        if (!deduplicate) {
            val out = ArrayList<ExtractedEntry>(min(rawStrings.size, maxResults))
            for ((idx, item) in rawStrings.withIndex()) {
                val leadingWs = item.value.indexOfFirst { !it.isWhitespace() }
                if (leadingWs < 0) continue
                val trimmed = item.value.trim()
                val kind = classifyExtractedValue(trimmed, strictFilter = strictFilter) ?: continue
                out.add(
                    ExtractedEntry(
                        id = "${node.id}_${item.offset + leadingWs}_$idx",
                        nodeId = node.id,
                        nodeName = node.displayName,
                        offset = item.offset + leadingWs,
                        value = trimmed,
                        kind = kind,
                        occurrences = 1
                    )
                )
                if (out.size >= maxResults) break
            }
            return out
        }

        data class Acc(val firstOffset: Int, val kind: ExtractedSymbolKind, var count: Int)
        val map = LinkedHashMap<String, Acc>()
        for (item in rawStrings) {
            val leadingWs = item.value.indexOfFirst { !it.isWhitespace() }
            if (leadingWs < 0) continue
            val trimmed = item.value.trim()
            val kind = classifyExtractedValue(trimmed, strictFilter = strictFilter) ?: continue
            val existing = map[trimmed]
            if (existing != null) {
                existing.count++
            } else if (map.size < maxResults) {
                map[trimmed] = Acc(item.offset + leadingWs, kind, 1)
            }
        }

        return map.entries.mapIndexed { idx, (value, acc) ->
            ExtractedEntry(
                id = "${node.id}_${acc.firstOffset}_$idx",
                nodeId = node.id,
                nodeName = node.displayName,
                offset = acc.firstOffset,
                value = value,
                kind = acc.kind,
                occurrences = acc.count
            )
        }
    }

    /**
     * Extracts ALL categorized entries across every node in a bundle.
     */
    fun extractAllEntries(
        bundle: ParsedBundle,
        minLen: Int = 3,
        maxPerNode: Int = 12_000,
        deduplicate: Boolean = true,
        strictFilter: Boolean = true
    ): List<ExtractedEntry> {
        val result = mutableListOf<ExtractedEntry>()
        for (node in bundle.nodes) {
            if (node.contentType == NodeContentType.PNG ||
                node.contentType == NodeContentType.JPEG ||
                node.contentType == NodeContentType.WEBP ||
                node.contentType == NodeContentType.AUDIO
            ) {
                continue
            }
            if (node.contentType == NodeContentType.IFIX) {
                val info = IfixPatchParser.parse(node.data)
                if (info != null) {
                    result.addAll(
                        IfixPatchParser.extractEntries(
                            node = node,
                            info = info,
                            strictFilter = strictFilter,
                            maxResults = maxPerNode
                        )
                    )
                    continue
                }
            }
            result.addAll(
                extractEntries(
                    node = node,
                    minLen = minLen,
                    maxResults = maxPerNode,
                    deduplicate = deduplicate,
                    strictFilter = strictFilter
                )
            )
        }
        return result.sortedWith(
            compareBy<ExtractedEntry> {
                when (it.kind) {
                    ExtractedSymbolKind.PATH -> 0
                    ExtractedSymbolKind.SHADER -> 1
                    ExtractedSymbolKind.FUNCTION -> 2
                    ExtractedSymbolKind.STRING -> 3
                }
            }.thenBy { it.offset }
        )
    }

    /**
     * Replaces all exact UTF-8 byte occurrences of [original] with [replacement] inside [data].
     * Returns pair of (updatedBytes, replacedCount).
     */
    fun patchAllOccurrences(
        data: ByteArray,
        original: String,
        replacement: String,
        keepLengthFixed: Boolean
    ): Pair<ByteArray, Int> {
        val oldBytes = original.toByteArray(Charsets.UTF_8)
        val newBytes = replacement.toByteArray(Charsets.UTF_8)
        if (oldBytes.isEmpty() || oldBytes.size > data.size) return data to 0

        var count = 0
        var i = 0

        if (keepLengthFixed) {
            val copy = data.copyOf()
            while (i <= copy.size - oldBytes.size) {
                var matched = true
                for (j in oldBytes.indices) {
                    if (copy[i + j] != oldBytes[j]) {
                        matched = false
                        break
                    }
                }
                if (matched) {
                    count++
                    for (j in oldBytes.indices) {
                        copy[i + j] = if (j < newBytes.size) newBytes[j] else 0x00
                    }
                    i += oldBytes.size
                } else {
                    i++
                }
            }
            return copy to count
        }

        val stream = ByteArrayOutputStream(data.size)
        while (i <= data.size - oldBytes.size) {
            var matched = true
            for (j in oldBytes.indices) {
                if (data[i + j] != oldBytes[j]) {
                    matched = false
                    break
                }
            }
            if (matched) {
                count++
                stream.write(newBytes)
                i += oldBytes.size
            } else {
                stream.write(data[i].toInt())
                i++
            }
        }
        if (i < data.size) {
            stream.write(data, i, data.size - i)
        }
        return stream.toByteArray() to count
    }

    private val TILDE_3D_REGEX = Regex("^(.+?)\\.([A-Za-z0-9+/\\-_]{12,64}(?:~3D|_3D|%7E3D|%7e3d))(?:_[0-9a-fA-F]{6,16})?(?:\\.[A-Za-z0-9]+)?$")

    /**
     * Parses CDN/cache AssetBundle filenames containing a URL-encoded Base64 suffix like `~3D` or `_3D`
     * (e.g. `assetindexer.dPZCmLmuumo4oaLW5H6oNbHz1EI~3D` or `shaders.aAAwqINVg4UjewnSTrS0QWMxEE8_3D_90922a41.txt`).
     */
    fun parseTilde3dFileInfo(fileName: String): Tilde3dFileInfo? {
        val cleanName = fileName.substringAfterLast('/')
        val match = TILDE_3D_REGEX.matchEntire(cleanName) ?: return null
        val logicalName = match.groupValues[1]
        val rawSuffix = match.groupValues[2]
        val normalizedSuffix = rawSuffix
            .replace("%7E3D", "~3D", ignoreCase = true)
            .replace("_3D", "~3D")
        val base64Str = normalizedSuffix.replace("~3D", "=")
        val decodedHex = decodeBase64Pure(base64Str)?.joinToString("") { "%02x".format(it) }
        return Tilde3dFileInfo(
            logicalName = logicalName,
            encodedHash = normalizedSuffix,
            decodedHashHex = decodedHex
        )
    }

    private fun decodeBase64Pure(input: String): ByteArray? {
        val clean = input.replace('-', '+').replace('_', '/').filterNot { it.isWhitespace() }
        if (clean.isEmpty() || clean.length % 4 != 0) return null
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val out = ByteArrayOutputStream((clean.length / 4) * 3)
        var i = 0
        while (i < clean.length) {
            val c0 = alphabet.indexOf(clean[i])
            val c1 = alphabet.indexOf(clean[i + 1])
            val c2 = if (clean[i + 2] == '=') -2 else alphabet.indexOf(clean[i + 2])
            val c3 = if (clean[i + 3] == '=') -2 else alphabet.indexOf(clean[i + 3])
            if (c0 < 0 || c1 < 0 || c2 == -1 || c3 == -1) return null
            val b0 = (c0 shl 2) or (c1 ushr 4)
            out.write(b0)
            if (c2 >= 0) {
                val b1 = ((c1 and 0x0F) shl 4) or (c2 ushr 2)
                out.write(b1)
                if (c3 >= 0) {
                    val b2 = ((c2 and 0x03) shl 6) or c3
                    out.write(b2)
                }
            }
            i += 4
        }
        return out.toByteArray()
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "%.2f MB".format(bytes / (1024.0 * 1024.0))
    }

    private class BigEndianReader(private val data: ByteArray) {
        var position: Int = 0

        fun readCString(): String {
            val start = position
            while (position < data.size && data[position] != 0.toByte()) {
                position++
            }
            val text = String(data, start, position - start, Charsets.UTF_8)
            if (position < data.size) position++ // skip null terminator
            return text
        }

        fun readInt(): Int {
            require(position + 4 <= data.size) { "EOF khi đọc Int32 tại $position" }
            val value = ByteBuffer.wrap(data, position, 4).order(ByteOrder.BIG_ENDIAN).int
            position += 4
            return value
        }

        fun readUnsignedShort(): Int {
            require(position + 2 <= data.size) { "EOF khi đọc UInt16 tại $position" }
            val hi = data[position].toInt() and 0xFF
            val lo = data[position + 1].toInt() and 0xFF
            position += 2
            return (hi shl 8) or lo
        }

        fun readLong(): Long {
            require(position + 8 <= data.size) { "EOF khi đọc Int64 tại $position" }
            val value = ByteBuffer.wrap(data, position, 8).order(ByteOrder.BIG_ENDIAN).long
            position += 8
            return value
        }

        fun readBytes(count: Int): ByteArray {
            require(count >= 0 && position + count <= data.size) {
                "EOF khi đọc $count byte tại $position/${data.size}"
            }
            val out = data.copyOfRange(position, position + count)
            position += count
            return out
        }

        fun skip(count: Int) {
            require(position + count <= data.size) { "EOF khi bỏ qua $count byte tại $position" }
            position += count
        }

        fun align(alignment: Int) {
            val rem = position % alignment
            if (rem != 0) {
                position = min(data.size, position + (alignment - rem))
            }
        }
    }
}
