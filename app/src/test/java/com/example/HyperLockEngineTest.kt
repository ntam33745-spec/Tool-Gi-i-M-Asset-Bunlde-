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

    @Test
    fun extractEntries_adjustsOffsetForLeadingWhitespace() {
        val raw = byteArrayOf(0x00, 0x01) + "   getDamageValue\u0000".toByteArray(Charsets.UTF_8)
        val node = com.example.engine.BundleNode(
            id = "n1",
            path = "test.bin",
            originalOffset = 0L,
            flags = 0,
            data = raw,
            contentType = com.example.engine.NodeContentType.BINARY
        )
        val dedup = UnityBundleParser.extractEntries(node, deduplicate = true, strictFilter = true)
        assertEquals(1, dedup.size)
        assertEquals("getDamageValue", dedup[0].value)
        assertEquals(5, dedup[0].offset)

        val nonDedup = UnityBundleParser.extractEntries(node, deduplicate = false, strictFilter = true)
        assertEquals(1, nonDedup.size)
        assertEquals("getDamageValue", nonDedup[0].value)
        assertEquals(5, nonDedup[0].offset)
    }

    @Test
    fun ifixPatch_parseAndLengthSafeStringPatch_roundTrip() {
        val ifixBytes = buildMinimalIfixPatch(
            bridge = "IFix.ILFixInterfaceBridge, Assembly-CSharp, Version=1.0.0.0",
            externType = "Game.Player, Assembly-CSharp, Version=1.0.0.0",
            internStr = "Hello",
            fixMethodName = "OnGUI"
        )
        val parsed = UnityBundleParser.parse("Assembly-CSharp-patch.bytes", null, ifixBytes)
        assertEquals(com.example.engine.ContainerKind.IFIX, parsed.containerKind)
        assertTrue(parsed.isRecognizedFormat)
        assertEquals(false, parsed.isValidUnityFs)
        val info = parsed.ifixInfo!!
        assertTrue(info.isCompleteParse)
        assertEquals(1, info.fixMethods.size)
        assertEquals("OnGUI", info.fixMethods[0].methodName)
        assertEquals("Hello", info.internStrings[0].value)

        // Patch with a LONGER UTF-8 string (different 7-bit length prefix)
        val (patched, count) = com.example.engine.IfixPatchParser.patchInternStrings(
            bytes = ifixBytes,
            original = "Hello",
            replacement = "Hello_Updated_Longer_String",
            targetContentOffset = info.internStrings[0].contentOffset,
            replaceAll = false
        )
        assertEquals(1, count)
        val reparsed = com.example.engine.IfixPatchParser.parse(patched)!!
        assertTrue(reparsed.isCompleteParse)
        assertEquals("Hello_Updated_Longer_String", reparsed.internStrings[0].value)
        assertEquals("OnGUI", reparsed.fixMethods[0].methodName)

        // Wrap in ZIP and verify ContainerKind.ZIP + repack round-trip
        val zipBytes = com.example.engine.IfixPatchParser.buildZipArchive(
            listOf(
                com.example.engine.BundleNode(
                    id = "n1",
                    path = "Assembly-CSharp-patch.bytes",
                    originalOffset = 0L,
                    flags = 0,
                    data = patched,
                    contentType = com.example.engine.NodeContentType.IFIX
                ),
                com.example.engine.BundleNode(
                    id = "n2",
                    path = "localConfig.json",
                    originalOffset = 0L,
                    flags = 0,
                    data = """{"testCodePatch":true}""".toByteArray(Charsets.UTF_8),
                    contentType = com.example.engine.NodeContentType.JSON
                )
            )
        )
        val parsedZip = UnityBundleParser.parse("patch.zip", null, zipBytes)
        assertEquals(com.example.engine.ContainerKind.ZIP, parsedZip.containerKind)
        assertTrue(parsedZip.isRecognizedFormat)
        assertEquals(2, parsedZip.nodes.size)
        assertEquals(com.example.engine.NodeContentType.IFIX, parsedZip.nodes[0].contentType)
        assertEquals("Hello_Updated_Longer_String", parsedZip.ifixInfo?.internStrings?.get(0)?.value)
    }

    @Test
    fun ifixZip_realUploadedSample_parsesByteExact() {
        val sampleFile = java.io.File("../public/assets/aistudio/File_M_u.zip_319fab24.txt")
            .takeIf { it.exists() }
            ?: java.io.File("public/assets/aistudio/File_M_u.zip_319fab24.txt")
        if (!sampleFile.exists()) return

        val parsed = UnityBundleParser.parse(sampleFile.name, null, sampleFile.readBytes())
        assertEquals(com.example.engine.ContainerKind.ZIP, parsed.containerKind)
        assertTrue(parsed.isRecognizedFormat)
        assertEquals(2, parsed.nodes.size)
        val info = parsed.ifixInfo!!
        assertEquals("0x66A319B20DB4A2CB", info.magicHex)
        assertEquals(123, info.externTypes.size)
        assertEquals(237, info.vmMethodCount)
        assertEquals(262, info.externMethods.size)
        assertEquals(618, info.internStringCount)
        assertEquals(401, info.fieldCount)
        assertEquals(375, info.newFieldCount)
        assertEquals(4, info.fixMethods.size)
        assertTrue(info.isCompleteParse)
        assertEquals(3_101_588, info.totalByteCount)
        assertEquals(info.totalByteCount, info.parsedByteCount)
    }

    @Test
    fun ifixCodec_realUploadedSample_losslessRoundTrip() {
        val sampleFile = java.io.File("../public/assets/aistudio/File_M_u.zip_319fab24.txt")
            .takeIf { it.exists() }
            ?: java.io.File("public/assets/aistudio/File_M_u.zip_319fab24.txt")
        if (!sampleFile.exists()) return

        val parsed = UnityBundleParser.parse(sampleFile.name, null, sampleFile.readBytes())
        val ifixNode = parsed.nodes.first { it.contentType == com.example.engine.NodeContentType.IFIX }
        val originalBytes = ifixNode.data

        val doc = com.example.engine.IfixCodec.decode(originalBytes)!!
        val reencoded = com.example.engine.IfixCodec.encode(doc)

        assertEquals(originalBytes.size, reencoded.size)
        assertArrayEquals(originalBytes, reencoded)
        assertEquals(com.example.engine.IfixStringKind.PNG, doc.internStrings.firstNotNullOfOrNull {
            com.example.engine.IfixBase64Helper.classify(it).takeIf { k -> k == com.example.engine.IfixStringKind.PNG }
        })
    }

    @Test
    fun ifixCodec_templateCreateAndEdit_roundTrip() {
        val template = com.example.engine.IfixCodec.createTemplateDocument(
            assemblyVersion = "2.1.0.0",
            targetType = "MyGame.Hud",
            hookMethodName = "Render"
        )
        val edited = template.copy(
            externTypes = template.externTypes + "UnityEngine.Color, UnityEngine.CoreModule, Version=0.0.0.0, Culture=neutral, PublicKeyToken=null",
            internStrings = template.internStrings + "updated_value_vi",
            fixMethods = template.fixMethods + com.example.engine.IfixFixMethodDoc(
                isGeneric = false,
                declaringTypeIndex = 1,
                name = "Update",
                paramTypeIndices = listOf(3),
                vmMethodId = 0
            ),
            vmMethods = template.vmMethods + com.example.engine.IfixVmMethodDoc(
                instructions = listOf(
                    com.example.engine.IfixInstructionDoc(57, 0x00020004),
                    com.example.engine.IfixInstructionDoc(10, 42)
                )
            )
        )
        val encoded = com.example.engine.IfixCodec.encode(edited)
        val decoded = com.example.engine.IfixCodec.decode(encoded)!!
        assertEquals(edited, decoded)
        assertEquals(2, decoded.fixMethods.size)
        assertEquals(2, decoded.vmMethods.size)
        assertEquals(3, decoded.internStrings.size)
    }

    private fun buildMinimalIfixPatch(
        bridge: String,
        externType: String,
        internStr: String,
        fixMethodName: String
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        fun writeLongLE(v: Long) {
            for (s in 0 until 64 step 8) out.write(((v ushr s) and 0xFFL).toInt())
        }
        fun writeIntLE(v: Int) {
            for (s in 0 until 32 step 8) out.write((v ushr s) and 0xFF)
        }
        fun writeStr(s: String) {
            val b = s.toByteArray(Charsets.UTF_8)
            var len = b.size
            while (len >= 0x80) {
                out.write((len or 0x80) and 0xFF)
                len = len ushr 7
            }
            out.write(len and 0xFF)
            out.write(b)
        }
        writeLongLE(com.example.engine.IfixPatchParser.IFIX_MAGIC)
        writeStr(bridge)
        writeIntLE(1) // externTypes
        writeStr(externType)
        writeIntLE(1) // vmMethodCount
        writeIntLE(1) // codeLen
        writeIntLE(0); writeIntLE(0) // 1 instruction
        writeIntLE(0) // ehCount
        writeIntLE(0) // externMethods
        writeIntLE(1) // internStrings
        writeStr(internStr)
        writeIntLE(0) // fields
        writeIntLE(0) // staticFieldTypes
        writeIntLE(0) // anonymousStoreyInfos
        writeStr("IFix.WrappersManagerImpl, Assembly-CSharp, Version=1.0.0.0")
        writeStr(", Assembly-CSharp, Version=1.0.0.0")
        out.write(1) // hasBridgeFlag
        writeIntLE(1) // fixCount
        out.write(0) // isGeneric=false
        writeIntLE(0) // declIdx=0
        writeStr(fixMethodName)
        writeIntLE(0) // paramCount=0
        writeIntLE(0) // vmMethodId=0
        writeIntLE(0) // newClassCount=0
        return out.toByteArray()
    }

    @Test
    fun assetindexer_aimneckAntiban_repacksAndGzipsSuccessfully() {
        val gzFile = java.io.File("../public/assets/aistudio/assetindexer.Vi_2FQetMzmQI5_2FXbDgrHyWRnC0tg_3D_7fb2d49a.txt")
            .takeIf { it.exists() }
            ?: java.io.File("public/assets/aistudio/assetindexer.Vi_2FQetMzmQI5_2FXbDgrHyWRnC0tg_3D_7fb2d49a.txt")
        if (!gzFile.exists()) return

        val gzBytes = gzFile.readBytes()
        val unityFsBytes = java.util.zip.GZIPInputStream(java.io.ByteArrayInputStream(gzBytes)).use { it.readBytes() }

        val parsed = UnityBundleParser.parse("assetindexer", null, unityFsBytes)
        assertTrue(parsed.isValidUnityFs)
        assertEquals(8, parsed.header?.formatVersion)

        // AimNeck mod: replace bone_Head with bone_Neck
        val modifiedNodes = parsed.nodes.map { node ->
            val newPayload = node.data.copyOf()
            // search and replace bone_Head with bone_Neck (both 9 bytes)
            var idx = 0
            val target = "bone_Head".toByteArray(Charsets.UTF_8)
            val replacement = "bone_Neck".toByteArray(Charsets.UTF_8)
            while (idx <= newPayload.size - target.size) {
                var match = true
                for (j in target.indices) {
                    if (newPayload[idx + j] != target[j]) {
                        match = false
                        break
                    }
                }
                if (match) {
                    for (j in replacement.indices) {
                        newPayload[idx + j] = replacement[j]
                    }
                    idx += target.size
                } else {
                    idx++
                }
            }
            node.copy(data = newPayload, isModified = true)
        }

        // Repack with correct structure and hash (UnityFS v8, LZ4HC, Antiban recalculated MD5 & sizes)
        val repackedUnityFs = UnityBundleWriter.buildUnityFs(
            nodes = modifiedNodes,
            unityVersion = parsed.header!!.unityVersion,
            engineVersion = parsed.header!!.engineVersion,
            compression = parsed.header!!.compressionType,
            formatVersion = parsed.header!!.formatVersion,
            needsPaddingAtStart = parsed.header!!.needsPaddingAtStart,
            trailingBytes = parsed.trailingBytes
        )

        // Compress back to Gzip format
        val outGzStream = java.io.ByteArrayOutputStream()
        java.util.zip.GZIPOutputStream(outGzStream).use { it.write(repackedUnityFs) }
        val finalGzBytes = outGzStream.toByteArray()

        // Save output to public/assets/aistudio/assetindexer_aimneck_antiban.gzip
        val outFile = java.io.File("public/assets/aistudio/assetindexer_aimneck_antiban.gzip")
            .takeIf { it.parentFile?.exists() == true }
            ?: java.io.File("../public/assets/aistudio/assetindexer_aimneck_antiban.gzip")
        outFile.writeBytes(finalGzBytes)

        assertTrue(outFile.exists())
        assertTrue(outFile.length() > 0)

        // Verify re-parsing the repacked bundle
        val reparsed = UnityBundleParser.parse("assetindexer", null, repackedUnityFs)
        assertTrue(reparsed.isValidUnityFs)
        assertEquals(modifiedNodes.size, reparsed.nodes.size)
        assertTrue(reparsed.nodes.first().data.containsAllBytes( "bone_Neck".toByteArray(Charsets.UTF_8) ))
    }

    private fun ByteArray.containsAllBytes(sub: ByteArray): Boolean {
        if (sub.size > this.size) return false
        for (i in 0..this.size - sub.size) {
            var match = true
            for (j in sub.indices) {
                if (this[i + j] != sub[j]) {
                    match = false
                    break
                }
            }
            if (match) return true
        }
        return false
    }
}
