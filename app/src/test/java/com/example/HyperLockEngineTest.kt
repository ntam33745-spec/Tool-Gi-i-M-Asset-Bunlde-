package com.example

import com.example.engine.CipherConfig
import com.example.engine.CipherEngine
import com.example.engine.CipherMode
import com.example.engine.CompressionType
import com.example.engine.Lz4Codec
import com.example.engine.UnityBundleParser
import com.example.engine.UnityBundleWriter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperLockEngineTest {

    @Test
    fun lz4RoundTrip_repetitiveAndEdgeCases() {
        val empty = ByteArray(0)
        assertArrayEquals(empty, Lz4Codec.decompress(Lz4Codec.compress(empty), 0))

        val tiny = "Hi!".toByteArray()
        assertArrayEquals(tiny, Lz4Codec.decompress(Lz4Codec.compress(tiny), tiny.size))

        val jsonPayload = """{"player":"hyper","score":999,"items":["shield","shield","shield","blade","blade"]}"""
            .repeat(25)
            .toByteArray(Charsets.UTF_8)
        val compressed = Lz4Codec.compress(jsonPayload)
        assertTrue("LZ4 should shrink repetitive JSON", compressed.size < jsonPayload.size)
        val restored = Lz4Codec.decompress(compressed, jsonPayload.size)
        assertArrayEquals(jsonPayload, restored)
    }

    @Test
    fun unityFsSample_parseEditRepackRoundTrip() {
        val bytes = UnityBundleWriter.createSampleBundleBytes(xorEncrypted = false)
        val parsed = UnityBundleParser.parse("sample.bundle", null, bytes)

        assertTrue("Sample bundle must parse as valid UnityFS", parsed.isValidUnityFs)
        assertEquals(7, parsed.header?.formatVersion)
        assertEquals("2022.3.20f1", parsed.header?.engineVersion)
        assertEquals(4, parsed.nodes.size)

        // Modify the first JSON node
        val editedNodes = parsed.nodes.map { node ->
            if (node.path.endsWith("game_balance.json")) {
                node.copy(data = node.data.decodeToString().replace("2500", "99999").toByteArray(Charsets.UTF_8))
            } else node
        }

        val repacked = UnityBundleWriter.buildUnityFs(
            nodes = editedNodes,
            engineVersion = parsed.header?.engineVersion ?: "2022.3.20f1",
            compression = CompressionType.LZ4
        )
        val reparsed = UnityBundleParser.parse("sample_edited.bundle", null, repacked)

        assertTrue("Repacked bundle must remain valid UnityFS", reparsed.isValidUnityFs)
        assertEquals(4, reparsed.nodes.size)
        val updatedJson = reparsed.nodes.first { it.path.endsWith("game_balance.json") }.data.decodeToString()
        assertTrue("Updated value must survive repack", updatedJson.contains("99999"))
    }

    @Test
    fun xorAutoScanAndDecrypt_recoversUnityFs() {
        val locked = UnityBundleWriter.createSampleBundleBytes(xorEncrypted = true)
        val initial = UnityBundleParser.parse("locked.bundle", null, locked)
        assertFalse("Locked bundle should not parse before decrypt", initial.isValidUnityFs)

        val candidates = CipherEngine.autoScan(locked)
        val xor5a = candidates.find { it.mode == CipherMode.XOR_HEX && it.keyOrOffset.equals("5A", ignoreCase = true) }
        assertTrue("Auto-scan must discover XOR 0x5A key", xor5a != null)

        val decrypted = UnityBundleParser.parse(
            "locked.bundle",
            null,
            locked,
            CipherConfig(mode = CipherMode.XOR_HEX, key = "5A")
        )
        assertTrue("Decrypted bundle must be valid UnityFS", decrypted.isValidUnityFs)
        assertEquals(4, decrypted.nodes.size)
    }

    @Test
    fun headerOffsetScan_stripsFakePrefixAndParses() {
        val clean = UnityBundleWriter.createSampleBundleBytes(xorEncrypted = false)
        val fakeHeader = ByteArray(128) { 0x42 }
        val prefixed = fakeHeader + clean

        val candidates = CipherEngine.autoScan(prefixed)
        val offsetMatch = candidates.find { it.mode == CipherMode.HEADER_SKIP && it.headerSkipBytes == 128 }
        assertTrue("Auto-scan must find 128-byte fake header offset", offsetMatch != null)

        val parsed = UnityBundleParser.parse(
            "prefixed.bundle",
            null,
            prefixed,
            CipherConfig(mode = CipherMode.HEADER_SKIP, headerSkipBytes = 128)
        )
        assertTrue(parsed.isValidUnityFs)
    }

    @Test
    fun aesCbcEncryptDecrypt_roundTrip() {
        val clean = UnityBundleWriter.createSampleBundleBytes(xorEncrypted = false)
        val cfg = CipherConfig(
            mode = CipherMode.AES_CBC,
            key = "HyperLockKey1234",
            ivHex = "00112233445566778899AABBCCDDEEFF"
        )
        val encrypted = CipherEngine.encrypt(clean, cfg)
        val parsed = UnityBundleParser.parse("aes.bundle", null, encrypted, cfg)
        assertTrue(parsed.isValidUnityFs)
        assertEquals(4, parsed.nodes.size)
    }

    @Test
    fun extractStrings_findsEmbeddedAsciiWithOffsets() {
        val sample = byteArrayOf(0x00, 0x01, 0x02, 0x00) + "HYPER_SHADER_V2".toByteArray() + byteArrayOf(0x00, 0xFF.toByte())
        val strings = UnityBundleParser.extractStrings(sample, minLen = 4)
        assertEquals(1, strings.size)
        assertEquals(4, strings[0].offset)
        assertEquals("HYPER_SHADER_V2", strings[0].value)
    }

    @Test
    fun extractAllEntries_classifiesFunctionsShadersAndPaths() {
        val bytes = UnityBundleWriter.createSampleBundleBytes(xorEncrypted = false)
        val parsed = UnityBundleParser.parse("sample.bundle", null, bytes)
        val entries = UnityBundleParser.extractAllEntries(parsed, deduplicate = true, strictFilter = true)
        assertTrue("Should extract readable entries from sample bundle", entries.isNotEmpty())
        assertEquals(
            com.example.engine.ExtractedSymbolKind.SHADER,
            UnityBundleParser.classifyExtractedValue("BRMobile/Avatar/skin.shader")
        )
        assertEquals(
            com.example.engine.ExtractedSymbolKind.PATH,
            UnityBundleParser.classifyExtractedValue("Assets/Arts/AvatarAssets/BaseMale.asset")
        )
        assertEquals(
            com.example.engine.ExtractedSymbolKind.FUNCTION,
            UnityBundleParser.classifyExtractedValue("_dissolveamount")
        )
    }

    @Test
    fun patchAllOccurrences_fixedAndVariableLength() {
        val original = "fnA=1;fnA=2;other=3".toByteArray(Charsets.UTF_8)
        val (fixedBytes, fixedCount) = UnityBundleParser.patchAllOccurrences(original, "fnA", "X", keepLengthFixed = true)
        assertEquals(2, fixedCount)
        assertEquals(original.size, fixedBytes.size)
        assertEquals('X'.code.toByte(), fixedBytes[0])
        assertEquals(0.toByte(), fixedBytes[1])

        val (varBytes, varCount) = UnityBundleParser.patchAllOccurrences(original, "fnA", "hyperFunc", keepLengthFixed = false)
        assertEquals(2, varCount)
        assertEquals("hyperFunc=1;hyperFunc=2;other=3", varBytes.decodeToString())
    }

    @Test
    fun parseTilde3dFileInfo_handlesRawEncodedAndTxtNames() {
        val raw = UnityBundleParser.parseTilde3dFileInfo("assetindexer.dPZCmLmuumo4oaLW5H6oNbHz1EI~3D")
        assertTrue(raw != null)
        assertEquals("assetindexer", raw?.logicalName)
        assertEquals("dPZCmLmuumo4oaLW5H6oNbHz1EI~3D", raw?.encodedHash)
        assertTrue(raw?.decodedHashHex != null)

        val txt = UnityBundleParser.parseTilde3dFileInfo("shaders.aAAwqINVg4UjewnSTrS0QWMxEE8_3D_90922a41.txt")
        assertTrue(txt != null)
        assertEquals("shaders", txt?.logicalName)
        assertEquals("aAAwqINVg4UjewnSTrS0QWMxEE8~3D", txt?.encodedHash)

        val pct = UnityBundleParser.parseTilde3dFileInfo("shaders.aAAwqINVg4UjewnSTrS0QWMxEE8%7E3D")
        assertTrue(pct != null)
        assertEquals("shaders", pct?.logicalName)
    }

    @Test
    fun unityFsV8_preservesPaddingFlagAndTrailingBytes() {
        val sample = UnityBundleParser.parse("demo.dPZCmLmuumo4oaLW5H6oNbHz1EI~3D", null, UnityBundleWriter.createSampleBundleBytes())
        val pad = ByteArray(85) { 0x00 }
        val v8Bytes = UnityBundleWriter.buildUnityFs(
            nodes = sample.nodes,
            unityVersion = "5.x.x",
            engineVersion = "2018.4.12f1",
            compression = CompressionType.LZ4HC,
            formatVersion = 8,
            needsPaddingAtStart = true,
            trailingBytes = pad
        )
        val reparsed = UnityBundleParser.parse("demo.dPZCmLmuumo4oaLW5H6oNbHz1EI~3D", null, v8Bytes)
        assertTrue(reparsed.isValidUnityFs)
        assertEquals(8, reparsed.header?.formatVersion)
        assertTrue(reparsed.header?.needsPaddingAtStart == true)
        assertEquals(CompressionType.LZ4HC, reparsed.header?.compressionType)
        assertEquals(85, reparsed.trailingBytes.size)
        assertEquals(sample.nodes.size, reparsed.nodes.size)
        assertArrayEquals(sample.nodes.first().data, reparsed.nodes.first().data)
    }
}
