package com.example.engine

enum class CompressionType(val id: Int, val label: String) {
    NONE(0, "Không nén"),
    LZMA(1, "LZMA"),
    LZ4(2, "LZ4"),
    LZ4HC(3, "LZ4HC"),
    UNKNOWN(-1, "Khác");

    companion object {
        fun fromFlags(flags: Int): CompressionType = when (flags and 0x3F) {
            0 -> NONE
            1 -> LZMA
            2 -> LZ4
            3 -> LZ4HC
            else -> UNKNOWN
        }
    }
}

enum class NodeContentType(val badge: String) {
    JSON("JSON"),
    TEXT("TEXT"),
    PNG("PNG"),
    JPEG("JPG"),
    WEBP("WEBP"),
    AUDIO("AUDIO"),
    SERIALIZED("UNITY"),
    IFIX("IFIX"),
    BINARY("BIN")
}

enum class ContainerKind(val label: String) {
    UNITY_FS("UnityFS"),
    ZIP("ZIP"),
    IFIX("IFix"),
    RAW("RAW")
}

data class UnityBundleHeader(
    val signature: String,
    val formatVersion: Int,
    val unityVersion: String,
    val engineVersion: String,
    val totalFileSize: Long,
    val compressedBlocksInfoSize: Int,
    val uncompressedBlocksInfoSize: Int,
    val flags: Int
) {
    val compressionType: CompressionType get() = CompressionType.fromFlags(flags)
    val blocksInfoAtEnd: Boolean get() = (flags and 0x80) != 0
    val combinedInfo: Boolean get() = (flags and 0x40) != 0
    val needsPaddingAtStart: Boolean get() = (flags and 0x200) != 0
}

data class StorageBlock(
    val uncompressedSize: Int,
    val compressedSize: Int,
    val flags: Int
) {
    val compressionType: CompressionType get() = CompressionType.fromFlags(flags)
}

data class BundleNode(
    val id: String,
    val path: String,
    val originalOffset: Long,
    val flags: Int,
    val data: ByteArray,
    val contentType: NodeContentType,
    val isModified: Boolean = false
) {
    val size: Int get() = data.size
    val displayName: String get() = path.substringAfterLast('/')

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BundleNode) return false
        return id == other.id &&
            path == other.path &&
            originalOffset == other.originalOffset &&
            flags == other.flags &&
            isModified == other.isModified &&
            data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + path.hashCode()
        result = 31 * result + data.contentHashCode()
        result = 31 * result + isModified.hashCode()
        return result
    }
}

enum class ExtractedSymbolKind(val label: String, val badge: String) {
    FUNCTION("Hàm / Biến", "FN"),
    SHADER("Shader", "SHD"),
    PATH("Đường dẫn", "PATH"),
    STRING("Chuỗi", "STR")
}

data class ExtractedString(
    val offset: Int,
    val value: String
)

data class ExtractedEntry(
    val id: String,
    val nodeId: String,
    val nodeName: String,
    val offset: Int,
    val value: String,
    val kind: ExtractedSymbolKind,
    val occurrences: Int = 1
)

data class SerializedFileInfo(
    val version: Int,
    val isBigEndian: Boolean,
    val metadataSize: Int,
    val fileSize: Long,
    val dataOffset: Long,
    val unityVersion: String,
    val targetPlatformId: Int,
    val targetPlatformName: String,
    val enableTypeTree: Boolean,
    val typeCount: Int
)

data class Tilde3dFileInfo(
    val logicalName: String,
    val encodedHash: String,
    val decodedHashHex: String?
)

data class ParsedBundle(
    val fileName: String,
    val sourceUri: String?,
    val header: UnityBundleHeader?,
    val blocks: List<StorageBlock>,
    val nodes: List<BundleNode>,
    val rawBytes: ByteArray,
    val cipherApplied: CipherConfig,
    val entropy: Double,
    val sha256: String,
    val isValidUnityFs: Boolean,
    val statusNote: String? = null,
    val hasUnsavedChanges: Boolean = false,
    val trailingBytes: ByteArray = ByteArray(0),
    val tilde3dInfo: Tilde3dFileInfo? = null,
    val containerKind: ContainerKind = if (isValidUnityFs) ContainerKind.UNITY_FS else ContainerKind.RAW,
    val ifixInfo: IfixPatchInfo? = null
) {
    val totalNodeBytes: Long get() = nodes.sumOf { it.size.toLong() }
    val isRecognizedFormat: Boolean
        get() = isValidUnityFs || containerKind == ContainerKind.IFIX || containerKind == ContainerKind.ZIP

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ParsedBundle) return false
        return fileName == other.fileName &&
            sourceUri == other.sourceUri &&
            header == other.header &&
            nodes == other.nodes &&
            cipherApplied == other.cipherApplied &&
            sha256 == other.sha256 &&
            isValidUnityFs == other.isValidUnityFs &&
            hasUnsavedChanges == other.hasUnsavedChanges &&
            trailingBytes.contentEquals(other.trailingBytes) &&
            tilde3dInfo == other.tilde3dInfo &&
            containerKind == other.containerKind &&
            ifixInfo == other.ifixInfo
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = 31 * result + (sourceUri?.hashCode() ?: 0)
        result = 31 * result + sha256.hashCode()
        result = 31 * result + nodes.hashCode()
        result = 31 * result + hasUnsavedChanges.hashCode()
        result = 31 * result + trailingBytes.contentHashCode()
        result = 31 * result + (tilde3dInfo?.hashCode() ?: 0)
        result = 31 * result + containerKind.hashCode()
        result = 31 * result + (ifixInfo?.hashCode() ?: 0)
        return result
    }
}
