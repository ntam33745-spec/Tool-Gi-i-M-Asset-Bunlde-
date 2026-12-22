package com.example.engine

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.ln
import kotlin.math.min

enum class CipherMode(val displayName: String, val shortLabel: String) {
    NONE("Không mã hóa", "Gốc"),
    XOR_HEX("XOR (Khóa Hex)", "XOR-H"),
    XOR_TEXT("XOR (Khóa Văn bản)", "XOR-T"),
    HEADER_SKIP("Bỏ qua Header / Offset", "Offset"),
    AES_CBC("AES-128/256 CBC", "AES-CBC"),
    AES_ECB("AES-128/256 ECB", "AES-ECB")
}

data class CipherConfig(
    val mode: CipherMode = CipherMode.NONE,
    val key: String = "",
    val ivHex: String = "",
    val headerSkipBytes: Int = 0
) {
    fun summary(): String = when (mode) {
        CipherMode.NONE -> "Không mã hóa"
        CipherMode.XOR_HEX -> "XOR 0x${key.trim().take(12)}"
        CipherMode.XOR_TEXT -> "XOR \"${key.take(10)}\""
        CipherMode.HEADER_SKIP -> "Cắt ${headerSkipBytes} byte đầu"
        CipherMode.AES_CBC -> "AES-CBC (${key.length} ký tự)"
        CipherMode.AES_ECB -> "AES-ECB (${key.length} ký tự)"
    }
}

data class ScanCandidate(
    val mode: CipherMode,
    val label: String,
    val keyOrOffset: String,
    val headerSkipBytes: Int = 0,
    val confidence: String,
    val magicPreview: String
)

object CipherEngine {

    private val UNITY_FS_MAGIC = byteArrayOf(
        'U'.code.toByte(), 'n'.code.toByte(), 'i'.code.toByte(), 't'.code.toByte(),
        'y'.code.toByte(), 'F'.code.toByte(), 'S'.code.toByte(), 0x00
    )

    fun decrypt(data: ByteArray, config: CipherConfig): ByteArray {
        return when (config.mode) {
            CipherMode.NONE -> data
            CipherMode.HEADER_SKIP -> {
                val skip = config.headerSkipBytes.coerceIn(0, data.size)
                data.copyOfRange(skip, data.size)
            }
            CipherMode.XOR_HEX -> {
                val keyBytes = parseHexBytes(config.key)
                require(keyBytes.isNotEmpty()) { "Khóa XOR Hex không được để trống" }
                val base = if (config.headerSkipBytes > 0) {
                    data.copyOfRange(config.headerSkipBytes.coerceAtMost(data.size), data.size)
                } else data
                applyXor(base, keyBytes)
            }
            CipherMode.XOR_TEXT -> {
                val keyBytes = config.key.toByteArray(Charsets.UTF_8)
                require(keyBytes.isNotEmpty()) { "Khóa XOR văn bản không được để trống" }
                val base = if (config.headerSkipBytes > 0) {
                    data.copyOfRange(config.headerSkipBytes.coerceAtMost(data.size), data.size)
                } else data
                applyXor(base, keyBytes)
            }
            CipherMode.AES_CBC -> applyAes(data, config.key, config.ivHex, "AES/CBC/PKCS5Padding", Cipher.DECRYPT_MODE)
            CipherMode.AES_ECB -> applyAes(data, config.key, "", "AES/ECB/PKCS5Padding", Cipher.DECRYPT_MODE)
        }
    }

    fun encrypt(data: ByteArray, config: CipherConfig): ByteArray {
        return when (config.mode) {
            CipherMode.NONE -> data
            CipherMode.HEADER_SKIP -> {
                val pad = ByteArray(config.headerSkipBytes.coerceIn(0, 65536))
                pad + data
            }
            CipherMode.XOR_HEX -> {
                val keyBytes = parseHexBytes(config.key)
                require(keyBytes.isNotEmpty()) { "Khóa XOR Hex không được để trống" }
                applyXor(data, keyBytes)
            }
            CipherMode.XOR_TEXT -> {
                val keyBytes = config.key.toByteArray(Charsets.UTF_8)
                require(keyBytes.isNotEmpty()) { "Khóa XOR văn bản không được để trống" }
                applyXor(data, keyBytes)
            }
            CipherMode.AES_CBC -> applyAes(data, config.key, config.ivHex, "AES/CBC/PKCS5Padding", Cipher.ENCRYPT_MODE)
            CipherMode.AES_ECB -> applyAes(data, config.key, "", "AES/ECB/PKCS5Padding", Cipher.ENCRYPT_MODE)
        }
    }

    fun applyXor(data: ByteArray, key: ByteArray): ByteArray {
        val out = ByteArray(data.size)
        val kLen = key.size
        for (i in data.indices) {
            out[i] = (data[i].toInt() xor key[i % kLen].toInt()).toByte()
        }
        return out
    }

    private fun applyAes(
        data: ByteArray,
        rawKey: String,
        ivHex: String,
        transformation: String,
        opMode: Int
    ): ByteArray {
        val keyBytes = resolveAesKeyBytes(rawKey)
        val secretKey = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance(transformation)
        if (transformation.contains("/CBC/")) {
            val ivBytes = if (ivHex.isBlank()) ByteArray(16) else parseHexBytes(ivHex).copyOf(16)
            cipher.init(opMode, secretKey, IvParameterSpec(ivBytes))
        } else {
            cipher.init(opMode, secretKey)
        }
        return cipher.doFinal(data)
    }

    private fun resolveAesKeyBytes(rawKey: String): ByteArray {
        val trimmed = rawKey.trim()
        require(trimmed.isNotEmpty()) { "Khóa AES không được để trống" }
        val asHex = tryParseStrictHex(trimmed)
        if (asHex != null && (asHex.size == 16 || asHex.size == 24 || asHex.size == 32)) {
            return asHex
        }
        val utf8 = trimmed.toByteArray(Charsets.UTF_8)
        return when {
            utf8.size == 16 || utf8.size == 24 || utf8.size == 32 -> utf8
            utf8.size < 16 -> utf8.copyOf(16)
            utf8.size < 24 -> utf8.copyOf(24)
            else -> utf8.copyOf(32)
        }
    }

    /**
     * Scans a file for unencrypted UnityFS magic at offsets 0..4096 and single-byte XOR keys (0x01..0xFF).
     */
    fun autoScan(data: ByteArray): List<ScanCandidate> {
        val results = mutableListOf<ScanCandidate>()
        if (data.size < 8) return results

        // 1. Check direct UnityFS at offset 0
        if (startsWithUnityFs(data, 0)) {
            results.add(
                ScanCandidate(
                    mode = CipherMode.NONE,
                    label = "UnityFS chuẩn (Không mã hóa)",
                    keyOrOffset = "0",
                    headerSkipBytes = 0,
                    confidence = "100%",
                    magicPreview = toAsciiPreview(data, 0, 12)
                )
            )
        }

        // 2. Scan for UnityFS shifted by fake header bytes
        val scanLimit = min(data.size - 8, 4096)
        for (offset in 1..scanLimit) {
            if (startsWithUnityFs(data, offset)) {
                results.add(
                    ScanCandidate(
                        mode = CipherMode.HEADER_SKIP,
                        label = "Tìm thấy header giả ($offset byte)",
                        keyOrOffset = offset.toString(),
                        headerSkipBytes = offset,
                        confidence = "98%",
                        magicPreview = toAsciiPreview(data, offset, 12)
                    )
                )
                break
            }
        }

        // 3. Single-byte XOR brute-force at offset 0
        for (k in 1..255) {
            var matched = true
            for (i in UNITY_FS_MAGIC.indices) {
                val decoded = (data[i].toInt() xor k).toByte()
                if (decoded != UNITY_FS_MAGIC[i]) {
                    matched = false
                    break
                }
            }
            if (matched) {
                val hexKey = "%02X".format(k)
                val previewBytes = ByteArray(min(12, data.size)) { idx ->
                    (data[idx].toInt() xor k).toByte()
                }
                results.add(
                    ScanCandidate(
                        mode = CipherMode.XOR_HEX,
                        label = "Phát hiện mã hóa XOR 1-byte (0x$hexKey)",
                        keyOrOffset = hexKey,
                        headerSkipBytes = 0,
                        confidence = "99%",
                        magicPreview = toAsciiPreview(previewBytes, 0, previewBytes.size)
                    )
                )
            }
        }

        return results
    }

    fun startsWithUnityFs(data: ByteArray, offset: Int = 0): Boolean {
        if (offset < 0 || offset + UNITY_FS_MAGIC.size > data.size) return false
        for (i in UNITY_FS_MAGIC.indices) {
            if (data[offset + i] != UNITY_FS_MAGIC[i]) return false
        }
        return true
    }

    fun computeEntropy(data: ByteArray): Double {
        if (data.isEmpty()) return 0.0
        val sampleSize = min(data.size, 65536)
        val counts = IntArray(256)
        for (i in 0 until sampleSize) {
            counts[data[i].toInt() and 0xFF]++
        }
        var entropy = 0.0
        for (c in counts) {
            if (c > 0) {
                val p = c.toDouble() / sampleSize
                entropy -= p * (ln(p) / ln(2.0))
            }
        }
        return entropy
    }

    fun sha256Hex(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(data)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun parseHexBytes(hex: String): ByteArray {
        val cleaned = hex
            .replace("0x", "", ignoreCase = true)
            .replace("[^0-9A-Fa-f]".toRegex(), "")
        require(cleaned.isNotEmpty() && cleaned.length % 2 == 0) {
            "Chuỗi Hex phải có số ký tự chẵn (VD: A5 hoặc 4B 1F 9C)"
        }
        return ByteArray(cleaned.length / 2) { i ->
            cleaned.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun tryParseStrictHex(input: String): ByteArray? {
        val cleaned = input.replace(" ", "").replace("0x", "", ignoreCase = true)
        if (cleaned.isEmpty() || cleaned.length % 2 != 0) return null
        if (!cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return ByteArray(cleaned.length / 2) { i ->
            cleaned.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun bytesToHex(bytes: ByteArray, limit: Int = bytes.size): String {
        val count = min(bytes.size, limit)
        val sb = StringBuilder(count * 3)
        for (i in 0 until count) {
            if (i > 0) sb.append(' ')
            sb.append("%02X".format(bytes[i].toInt() and 0xFF))
        }
        return sb.toString()
    }

    fun toAsciiPreview(bytes: ByteArray, offset: Int = 0, length: Int = 16): String {
        val end = min(bytes.size, offset + length)
        val sb = StringBuilder()
        for (i in offset until end) {
            val v = bytes[i].toInt() and 0xFF
            sb.append(if (v in 32..126) v.toChar() else '.')
        }
        return sb.toString()
    }
}
