package com.example.engine

import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Pure Kotlin LZ4 raw block codec used by UnityFS AssetBundles (compression modes 2 & 3).
 * No native .so dependencies required.
 */
object Lz4Codec {

    private const val MIN_MATCH = 4
    private const val HASH_LOG = 14
    private const val HASH_SIZE = 1 shl HASH_LOG
    private const val LAST_LITERALS = 5
    private const val MF_LIMIT = 12
    private const val MAX_DISTANCE = 65535

    fun decompress(src: ByteArray, uncompressedSize: Int): ByteArray {
        require(uncompressedSize >= 0) { "Kích thước giải nén không hợp lệ: $uncompressedSize" }
        if (uncompressedSize == 0) return ByteArray(0)

        val dst = ByteArray(uncompressedSize)
        var sIdx = 0
        var dIdx = 0

        while (sIdx < src.size) {
            val token = src[sIdx++].toInt() and 0xFF

            // 1. Copy literals
            var litLen = token ushr 4
            if (litLen == 15) {
                var extra: Int
                do {
                    if (sIdx >= src.size) error("LZ4 bị cắt cụt khi đọc độ dài literal")
                    extra = src[sIdx++].toInt() and 0xFF
                    litLen += extra
                } while (extra == 255)
            }

            if (litLen > 0) {
                if (sIdx + litLen > src.size || dIdx + litLen > dst.size) {
                    error("LZ4 vượt biên dữ liệu literal (src=$sIdx+$litLen/${src.size}, dst=$dIdx+$litLen/${dst.size})")
                }
                System.arraycopy(src, sIdx, dst, dIdx, litLen)
                sIdx += litLen
                dIdx += litLen
            }

            // End of block check
            if (sIdx >= src.size) break

            // 2. Read match offset (little-endian 16-bit)
            if (sIdx + 2 > src.size) error("LZ4 bị cắt cụt khi đọc offset")
            val offset = (src[sIdx].toInt() and 0xFF) or ((src[sIdx + 1].toInt() and 0xFF) shl 8)
            sIdx += 2
            if (offset == 0 || offset > dIdx) {
                error("LZ4 offset không hợp lệ: $offset (dIdx=$dIdx)")
            }

            // 3. Read match length
            var matchLen = (token and 0x0F) + MIN_MATCH
            if ((token and 0x0F) == 15) {
                var extra: Int
                do {
                    if (sIdx >= src.size) error("LZ4 bị cắt cụt khi đọc độ dài match")
                    extra = src[sIdx++].toInt() and 0xFF
                    matchLen += extra
                } while (extra == 255)
            }

            if (dIdx + matchLen > dst.size) {
                error("LZ4 vượt biên bộ đệm đích khi sao chép match")
            }

            // Copy byte-by-byte to correctly handle overlapping matches (offset < matchLen)
            var matchPos = dIdx - offset
            for (i in 0 until matchLen) {
                dst[dIdx++] = dst[matchPos++]
            }
        }

        if (dIdx != uncompressedSize) {
            // Some custom bundles slightly over-allocate; fail only if clearly truncated
            if (dIdx < uncompressedSize) {
                error("Dữ liệu LZ4 sau giải nén ngắn hơn dự kiến: $dIdx / $uncompressedSize bytes")
            }
        }
        return dst
    }

    fun compress(src: ByteArray): ByteArray {
        val len = src.size
        if (len == 0) return ByteArray(0)

        val out = ByteArrayOutputStream(len + (len / 255) + 16)

        if (len < MF_LIMIT + 1) {
            writeLiteralsOnly(out, src, 0, len)
            return out.toByteArray()
        }

        val hashTable = IntArray(HASH_SIZE) { -1 }
        val limit = len - MF_LIMIT
        var anchor = 0
        var pos = 0

        while (pos <= limit) {
            val seq = readIntLE(src, pos)
            val hash = hash4(seq)
            val ref = hashTable[hash]
            hashTable[hash] = pos

            if (ref >= 0 && (pos - ref) <= MAX_DISTANCE && (pos - ref) > 0 && readIntLE(src, ref) == seq) {
                var matchLen = MIN_MATCH
                val maxMatch = len - LAST_LITERALS - pos
                while (matchLen < maxMatch && src[ref + matchLen] == src[pos + matchLen]) {
                    matchLen++
                }

                val litLen = pos - anchor
                val tokenLit = min(litLen, 15)
                val tokenMatch = min(matchLen - MIN_MATCH, 15)
                out.write((tokenLit shl 4) or tokenMatch)

                if (litLen >= 15) writeLengthExtra(out, litLen - 15)
                if (litLen > 0) out.write(src, anchor, litLen)

                val offset = pos - ref
                out.write(offset and 0xFF)
                out.write((offset ushr 8) and 0xFF)

                if ((matchLen - MIN_MATCH) >= 15) {
                    writeLengthExtra(out, matchLen - MIN_MATCH - 15)
                }

                pos += matchLen
                anchor = pos
                if (pos <= limit) {
                    hashTable[hash4(readIntLE(src, pos - 2))] = pos - 2
                }
            } else {
                pos++
            }
        }

        writeLiteralsOnly(out, src, anchor, len - anchor)
        return out.toByteArray()
    }

    private fun writeLiteralsOnly(out: ByteArrayOutputStream, src: ByteArray, start: Int, litLen: Int) {
        val tokenLit = min(litLen, 15)
        out.write(tokenLit shl 4)
        if (litLen >= 15) writeLengthExtra(out, litLen - 15)
        if (litLen > 0) out.write(src, start, litLen)
    }

    private fun writeLengthExtra(out: ByteArrayOutputStream, remaining: Int) {
        var rem = remaining
        while (rem >= 255) {
            out.write(255)
            rem -= 255
        }
        out.write(rem)
    }

    private fun readIntLE(src: ByteArray, index: Int): Int {
        return (src[index].toInt() and 0xFF) or
            ((src[index + 1].toInt() and 0xFF) shl 8) or
            ((src[index + 2].toInt() and 0xFF) shl 16) or
            ((src[index + 3].toInt() and 0xFF) shl 24)
    }

    private fun hash4(value: Int): Int {
        return ((value * -0x61C8864F) ushr (32 - HASH_LOG)) and (HASH_SIZE - 1)
    }
}
