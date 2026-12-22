package com.example.engine

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Real UnityFS v7 AssetBundle repacker & sample generator.
 * Builds valid binary UnityFS archives with updated headers, 16-byte alignment,
 * optional LZ4 block compression, recalculated block tables, and optional wrapper encryption.
 */
object UnityBundleWriter {

    private const val CHUNK_SIZE = 128 * 1024 // 128 KB blocks (standard UnityFS chunk size)
    private const val FLAG_COMBINED_INFO = 0x40
    private const val FLAG_NEEDS_PADDING_AT_START = 0x200

    fun buildUnityFs(
        nodes: List<BundleNode>,
        unityVersion: String = "5.x.x",
        engineVersion: String = "2022.3.20f1",
        compression: CompressionType = CompressionType.LZ4,
        wrapCipher: CipherConfig = CipherConfig(),
        formatVersion: Int = 7,
        needsPaddingAtStart: Boolean = false,
        trailingBytes: ByteArray = ByteArray(0)
    ): ByteArray {
        val useLz4 = compression == CompressionType.LZ4 || compression == CompressionType.LZ4HC
        val lz4FlagId = if (compression == CompressionType.LZ4HC) CompressionType.LZ4HC.id else CompressionType.LZ4.id

        // 1. Concatenate all node payloads and calculate new offsets
        val unifiedStream = ByteArrayOutputStream()
        data class NodeMeta(val offset: Long, val size: Long, val flags: Int, val path: String)
        val nodeMetas = ArrayList<NodeMeta>(nodes.size)

        for (node in nodes) {
            val offset = unifiedStream.size().toLong()
            unifiedStream.write(node.data)
            nodeMetas.add(
                NodeMeta(
                    offset = offset,
                    size = node.data.size.toLong(),
                    flags = node.flags,
                    path = node.path
                )
            )
        }
        val unifiedData = unifiedStream.toByteArray()

        // 2. Partition into storage blocks and optionally LZ4 compress
        val blockMetas = mutableListOf<StorageBlock>()
        val compressedDataStream = ByteArrayOutputStream()

        var pos = 0
        while (pos < unifiedData.size) {
            val end = minOf(pos + CHUNK_SIZE, unifiedData.size)
            val chunk = unifiedData.copyOfRange(pos, end)
            if (useLz4) {
                val compressed = Lz4Codec.compress(chunk)
                if (compressed.size < chunk.size) {
                    blockMetas.add(StorageBlock(chunk.size, compressed.size, lz4FlagId))
                    compressedDataStream.write(compressed)
                } else {
                    blockMetas.add(StorageBlock(chunk.size, chunk.size, CompressionType.NONE.id))
                    compressedDataStream.write(chunk)
                }
            } else {
                blockMetas.add(StorageBlock(chunk.size, chunk.size, CompressionType.NONE.id))
                compressedDataStream.write(chunk)
            }
            pos = end
        }
        val compressedBlocksPayload = compressedDataStream.toByteArray()

        // 3. Serialize BlocksInfoAndDirectory table
        val infoOut = ByteArrayOutputStream()
        val md5 = MessageDigest.getInstance("MD5").digest(unifiedData)
        infoOut.write(md5)
        writeIntBE(infoOut, blockMetas.size)
        for (block in blockMetas) {
            writeIntBE(infoOut, block.uncompressedSize)
            writeIntBE(infoOut, block.compressedSize)
            writeShortBE(infoOut, block.flags)
        }
        writeIntBE(infoOut, nodeMetas.size)
        for (meta in nodeMetas) {
            writeLongBE(infoOut, meta.offset)
            writeLongBE(infoOut, meta.size)
            writeIntBE(infoOut, meta.flags)
            writeCString(infoOut, meta.path)
        }
        val uncompressedInfo = infoOut.toByteArray()

        val infoFlagType: Int
        val encodedInfo: ByteArray
        if (useLz4) {
            val compressedInfo = Lz4Codec.compress(uncompressedInfo)
            if (compressedInfo.size < uncompressedInfo.size) {
                infoFlagType = lz4FlagId
                encodedInfo = compressedInfo
            } else {
                infoFlagType = CompressionType.NONE.id
                encodedInfo = uncompressedInfo
            }
        } else {
            infoFlagType = CompressionType.NONE.id
            encodedInfo = uncompressedInfo
        }

        val archiveFlags = FLAG_COMBINED_INFO or infoFlagType or (if (needsPaddingAtStart) FLAG_NEEDS_PADDING_AT_START else 0)
        val targetVersion = formatVersion.coerceIn(6, 8)

        // 4. Write UnityFS header (v6/v7/v8)
        val out = ByteArrayOutputStream()
        writeCString(out, "UnityFS")
        writeIntBE(out, targetVersion)
        writeCString(out, unityVersion)
        writeCString(out, engineVersion)

        val sizePlaceholderPos = out.size()
        writeLongBE(out, 0L) // patched below
        writeIntBE(out, encodedInfo.size)
        writeIntBE(out, uncompressedInfo.size)
        writeIntBE(out, archiveFlags)

        // UnityFS v7/v8 requires 16-byte alignment before BlocksInfo
        if (targetVersion >= 7) {
            val rem = out.size() % 16
            if (rem != 0) {
                out.write(ByteArray(16 - rem))
            }
        }

        out.write(encodedInfo)

        // UnityFS flag 0x200 requires 16-byte alignment before data blocks
        if (needsPaddingAtStart) {
            val padRem = out.size() % 16
            if (padRem != 0) {
                out.write(ByteArray(16 - padRem))
            }
        }

        out.write(compressedBlocksPayload)
        val unityFsPayloadSize = out.size().toLong()

        if (trailingBytes.isNotEmpty()) {
            out.write(trailingBytes)
        }

        val finalBundle = out.toByteArray()
        // Patch Int64 totalFileSize big-endian (points to end of UnityFS data, matching spec)
        ByteBuffer.wrap(finalBundle, sizePlaceholderPos, 8)
            .order(ByteOrder.BIG_ENDIAN)
            .putLong(unityFsPayloadSize)

        return if (wrapCipher.mode != CipherMode.NONE) {
            CipherEngine.encrypt(finalBundle, wrapCipher)
        } else {
            finalBundle
        }
    }

    /**
     * Generates a genuine, spec-compliant UnityFS v7 LZ4 AssetBundle for immediate testing.
     * Optionally wraps it with a 1-byte XOR key (0x5A) to demonstrate HyperLock's auto-scan & decrypt flow.
     */
    fun createSampleBundleBytes(xorEncrypted: Boolean = false): ByteArray {
        val gameConfigJson = """
            {
              "bundle": "hyperlock_demo_pack",
              "version": "2.4.1",
              "player": {
                "maxSpeed": 8.5,
                "jumpForce": 12.2,
                "shieldEnabled": true,
                "starterCoins": 2500
              },
              "theme": {
                "primaryHex": "#00E5FF",
                "ambientLevel": 0.72
              }
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val localizationText = """
            UI_TITLE=Chiến Trường Cyber
            UI_START=Bắt đầu trận đấu
            UI_LOCKED=Tài nguyên đang bị khóa
            UI_UNLOCKED=Đã giải mã thành công
            TIP_01=Chỉnh sửa trực tiếp văn bản hoặc mã Hex trong HyperLock
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val manifestText = """
            ManifestFileVersion: 0
            CRC: 3829104471
            AssetBundleInfo:
              Name: hyperlock_demo_pack.bundle
              Engine: Unity 2022.3.20f1
              Compression: LZ4
        """.trimIndent().toByteArray(Charsets.UTF_8)

        // Binary node containing embedded readable ASCII strings for quick patcher demo
        val binaryHeader = byteArrayOf(
            0x00, 0x01, 0x48, 0x59, 0x50, 0x45, 0x52, 0x00,
            0x00, 0x00, 0x00, 0x16, 0x00, 0x00, 0x00, 0x04
        )
        val embeddedText = "CAB_HERO_TEXTURE_01\u0000DIFFUSE_MAP_HD\u0000SHADER_NEON_GLOW\u0000MAT_CYBER_STEEL\u0000".toByteArray(Charsets.UTF_8)
        val binaryTrailer = ByteArray(128) { idx -> ((idx * 37 + 13) and 0xFF).toByte() }
        val binaryNodeData = binaryHeader + embeddedText + binaryTrailer

        val sampleNodes = listOf(
            BundleNode(
                id = "sample_1",
                path = "config/game_balance.json",
                originalOffset = 0L,
                flags = 4,
                data = gameConfigJson,
                contentType = NodeContentType.JSON
            ),
            BundleNode(
                id = "sample_2",
                path = "localization/vi_strings.txt",
                originalOffset = 0L,
                flags = 4,
                data = localizationText,
                contentType = NodeContentType.TEXT
            ),
            BundleNode(
                id = "sample_3",
                path = "hyperlock_demo.manifest",
                originalOffset = 0L,
                flags = 0,
                data = manifestText,
                contentType = NodeContentType.TEXT
            ),
            BundleNode(
                id = "sample_4",
                path = "CAB-9f8a7c12d3e401.assets",
                originalOffset = 0L,
                flags = 4,
                data = binaryNodeData,
                contentType = NodeContentType.SERIALIZED
            )
        )

        val wrap = if (xorEncrypted) {
            CipherConfig(mode = CipherMode.XOR_HEX, key = "5A")
        } else {
            CipherConfig()
        }

        return buildUnityFs(
            nodes = sampleNodes,
            unityVersion = "5.x.x",
            engineVersion = "2022.3.20f1",
            compression = CompressionType.LZ4,
            wrapCipher = wrap
        )
    }

    private fun writeCString(out: ByteArrayOutputStream, text: String) {
        out.write(text.toByteArray(Charsets.UTF_8))
        out.write(0)
    }

    private fun writeIntBE(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 24) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeShortBE(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeLongBE(out: ByteArrayOutputStream, value: Long) {
        for (shift in 56 downTo 0 step 8) {
            out.write(((value ushr shift) and 0xFFL).toInt())
        }
    }
}
