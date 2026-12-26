package com.example.engine

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import kotlin.math.min

/**
 * Full lossless AST for Tencent InjectFix (IFix) binary patch files
 * (`Assembly-CSharp-patch.bytes`, magic `0x66A319B20DB4A2CB`).
 * Supports decode -> full in-memory editing -> byte-exact re-encode.
 */
data class IfixInstructionDoc(
    val code: Int,
    val operand: Int
) {
    val stackSpaceLocals: Int get() = (operand ushr 16) and 0xFFFF
    val stackSpaceMaxStack: Int get() = operand and 0xFFFF
}

data class IfixExceptionHandlerDoc(
    val handlerType: Int,
    val tryStart: Int,
    val tryEnd: Int,
    val handlerStart: Int,
    val handlerEnd: Int,
    val catchTypeId: Int
)

data class IfixVmMethodDoc(
    val instructions: List<IfixInstructionDoc>,
    val exceptionHandlers: List<IfixExceptionHandlerDoc> = emptyList()
)

data class IfixExternMethodDoc(
    val isGeneric: Boolean,
    val declaringTypeIndex: Int,
    val name: String,
    val paramTypeIndices: List<Int> = emptyList(),
    val genericArgIndices: List<Int> = emptyList()
)

data class IfixFieldDoc(
    val isNew: Boolean,
    val declaringTypeIndex: Int,
    val name: String,
    val fieldTypeIndex: Int = -1,
    val methodIndex: Int = -1
)

data class IfixStaticFieldDoc(
    val typeIndex: Int,
    val cctorMethodId: Int
)

data class IfixAnonymousStoreyDoc(
    val fieldTypes: List<Int>,
    val ctorId: Int,
    val ctorParamCount: Int,
    val slots: List<Int>,
    val vtable: List<Int>
)

data class IfixFixMethodDoc(
    val isGeneric: Boolean,
    val declaringTypeIndex: Int,
    val name: String,
    val paramTypeIndices: List<Int> = emptyList(),
    val genericArgIndices: List<Int> = emptyList(),
    val vmMethodId: Int
)

data class IfixDocument(
    val magic: Long = IfixPatchParser.IFIX_MAGIC,
    val interfaceBridgeType: String,
    val externTypes: List<String>,
    val vmMethods: List<IfixVmMethodDoc>,
    val externMethods: List<IfixExternMethodDoc>,
    val internStrings: List<String>,
    val fields: List<IfixFieldDoc>,
    val staticFields: List<IfixStaticFieldDoc>,
    val anonymousStoreys: List<IfixAnonymousStoreyDoc>,
    val wrappersManagerType: String,
    val assemblyTag: String,
    val hasBridgeFlag: Boolean,
    val fixMethods: List<IfixFixMethodDoc>,
    val newClassCount: Int,
    val trailingBytes: ByteArray = ByteArray(0)
) {
    val magicHex: String get() = "0x%016X".format(magic)

    fun typeNameAt(index: Int): String =
        externTypes.getOrNull(index)?.substringBefore(',')?.trim() ?: "Type#$index"

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IfixDocument) return false
        return magic == other.magic &&
            interfaceBridgeType == other.interfaceBridgeType &&
            externTypes == other.externTypes &&
            vmMethods == other.vmMethods &&
            externMethods == other.externMethods &&
            internStrings == other.internStrings &&
            fields == other.fields &&
            staticFields == other.staticFields &&
            anonymousStoreys == other.anonymousStoreys &&
            wrappersManagerType == other.wrappersManagerType &&
            assemblyTag == other.assemblyTag &&
            hasBridgeFlag == other.hasBridgeFlag &&
            fixMethods == other.fixMethods &&
            newClassCount == other.newClassCount &&
            trailingBytes.contentEquals(other.trailingBytes)
    }

    override fun hashCode(): Int {
        var result = magic.hashCode()
        result = 31 * result + interfaceBridgeType.hashCode()
        result = 31 * result + externTypes.hashCode()
        result = 31 * result + vmMethods.hashCode()
        result = 31 * result + externMethods.hashCode()
        result = 31 * result + internStrings.hashCode()
        result = 31 * result + fields.hashCode()
        result = 31 * result + staticFields.hashCode()
        result = 31 * result + anonymousStoreys.hashCode()
        result = 31 * result + wrappersManagerType.hashCode()
        result = 31 * result + assemblyTag.hashCode()
        result = 31 * result + hasBridgeFlag.hashCode()
        result = 31 * result + fixMethods.hashCode()
        result = 31 * result + newClassCount
        result = 31 * result + trailingBytes.contentHashCode()
        return result
    }
}

enum class IfixStringKind(val badge: String) {
    PNG("PNG"),
    JPEG("JPG"),
    WEBP("WEBP"),
    BASE64_BIN("B64"),
    URL("URL"),
    TEXT("TXT")
}

object IfixBase64Helper {
    fun classify(value: String): IfixStringKind {
        if (value.startsWith("iVBORw0KGgo")) return IfixStringKind.PNG
        if (value.startsWith("/9j/4AAQ")) return IfixStringKind.JPEG
        if (value.startsWith("UklGR") && value.length > 32) return IfixStringKind.WEBP
        if (value.startsWith("http://") || value.startsWith("https://")) return IfixStringKind.URL
        if (looksLikeBase64(value)) return IfixStringKind.BASE64_BIN
        return IfixStringKind.TEXT
    }

    fun looksLikeBase64(value: String): Boolean {
        if (value.length < 24 || value.length % 4 != 0) return false
        val sample = min(value.length, 256)
        var valid = 0
        for (i in 0 until sample) {
            val ch = value[i]
            if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '+' || ch == '/' || ch == '=') {
                valid++
            }
        }
        return valid == sample
    }

    fun decodeBase64(value: String): ByteArray? = try {
        val cleaned = value.trim().filterNot { it.isWhitespace() }
        Base64.getDecoder().decode(cleaned)
    } catch (_: Exception) {
        null
    }

    fun encodeBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    fun extensionForKind(kind: IfixStringKind): String = when (kind) {
        IfixStringKind.PNG -> "png"
        IfixStringKind.JPEG -> "jpg"
        IfixStringKind.WEBP -> "webp"
        else -> "bin"
    }
}

/**
 * Lossless binary reader & writer for Tencent InjectFix `.bytes` patches.
 */
object IfixCodec {

    fun decode(bytes: ByteArray): IfixDocument? {
        if (!IfixPatchParser.isIfixPatch(bytes)) return null
        return try {
            val r = LittleEndianReader(bytes)
            val magic = r.readLong()
            val bridge = r.readDotNetString()

            val externTypeCount = r.readInt()
            require(externTypeCount in 0..100_000)
            val externTypes = List(externTypeCount) { r.readDotNetString() }

            val vmMethodCount = r.readInt()
            require(vmMethodCount in 0..200_000)
            val vmMethods = List(vmMethodCount) {
                val codeLen = r.readInt()
                require(codeLen in 0..2_000_000)
                val instructions = List(codeLen) {
                    IfixInstructionDoc(code = r.readInt(), operand = r.readInt())
                }
                val ehCount = r.readInt()
                require(ehCount in 0..100_000)
                val ehs = List(ehCount) {
                    IfixExceptionHandlerDoc(
                        handlerType = r.readInt(),
                        tryStart = r.readInt(),
                        tryEnd = r.readInt(),
                        handlerStart = r.readInt(),
                        handlerEnd = r.readInt(),
                        catchTypeId = r.readInt()
                    )
                }
                IfixVmMethodDoc(instructions = instructions, exceptionHandlers = ehs)
            }

            val externMethodCount = r.readInt()
            require(externMethodCount in 0..200_000)
            val externMethods = List(externMethodCount) {
                val isGen = r.readBool()
                val declIdx = r.readInt()
                val name = r.readDotNetString()
                val paramCount = r.readInt()
                require(paramCount in 0..256)
                val params = List(paramCount) { r.readInt() }
                val genArgs = if (isGen) {
                    val gc = r.readInt()
                    require(gc in 0..64)
                    List(gc) { r.readInt() }
                } else emptyList()
                IfixExternMethodDoc(isGen, declIdx, name, params, genArgs)
            }

            val internStringCount = r.readInt()
            require(internStringCount in 0..500_000)
            val internStrings = List(internStringCount) { r.readDotNetString() }

            val fieldCount = r.readInt()
            require(fieldCount in 0..200_000)
            val fields = List(fieldCount) {
                val isNew = r.readBool()
                val declIdx = r.readInt()
                val name = r.readDotNetString()
                val ft = if (isNew) r.readInt() else -1
                val mid = if (isNew) r.readInt() else -1
                IfixFieldDoc(isNew, declIdx, name, ft, mid)
            }

            val staticCount = r.readInt()
            require(staticCount in 0..100_000)
            val staticFields = List(staticCount) {
                IfixStaticFieldDoc(typeIndex = r.readInt(), cctorMethodId = r.readInt())
            }

            val storeyCount = r.readInt()
            require(storeyCount in 0..100_000)
            val storeys = List(storeyCount) {
                val fc = r.readInt()
                val fts = List(fc) { r.readInt() }
                val ctorId = r.readInt()
                val ctorParamCount = r.readInt()
                val slotCount = r.readInt()
                val slots = List(slotCount) { r.readInt() }
                val vtCount = r.readInt()
                val vt = List(vtCount) { r.readInt() }
                IfixAnonymousStoreyDoc(fts, ctorId, ctorParamCount, slots, vt)
            }

            val wrappers = if (r.hasRemaining()) r.readDotNetString() else ""
            val tag = if (r.hasRemaining()) r.readDotNetString() else ""
            val hasBridge = if (r.hasRemaining()) r.readBool() else false

            val fixMethods = if (r.remaining() >= 4) {
                val fixCount = r.readInt()
                require(fixCount in 0..50_000)
                List(fixCount) {
                    val isGen = r.readBool()
                    val declIdx = r.readInt()
                    val name = r.readDotNetString()
                    val paramCount = r.readInt()
                    require(paramCount in 0..256)
                    val params = List(paramCount) { r.readInt() }
                    val genArgs = if (isGen) {
                        val gc = r.readInt()
                        require(gc in 0..64)
                        List(gc) { r.readInt() }
                    } else emptyList()
                    val vmMethodId = r.readInt()
                    IfixFixMethodDoc(isGen, declIdx, name, params, genArgs, vmMethodId)
                }
            } else emptyList()

            val newClassCount = if (r.remaining() >= 4) r.readInt() else 0
            val trailing = if (r.hasRemaining()) bytes.copyOfRange(r.position, bytes.size) else ByteArray(0)

            IfixDocument(
                magic = magic,
                interfaceBridgeType = bridge,
                externTypes = externTypes,
                vmMethods = vmMethods,
                externMethods = externMethods,
                internStrings = internStrings,
                fields = fields,
                staticFields = staticFields,
                anonymousStoreys = storeys,
                wrappersManagerType = wrappers,
                assemblyTag = tag,
                hasBridgeFlag = hasBridge,
                fixMethods = fixMethods,
                newClassCount = newClassCount,
                trailingBytes = trailing
            )
        } catch (_: Exception) {
            null
        }
    }

    fun encode(doc: IfixDocument): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeBool(v: Boolean) = out.write(if (v) 1 else 0)
        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 24) and 0xFF)
        }
        fun writeLongLE(v: Long) {
            for (s in 0 until 64 step 8) {
                out.write(((v ushr s) and 0xFFL).toInt())
            }
        }
        fun write7BitInt(value: Int) {
            var v = value
            while (v >= 0x80) {
                out.write((v or 0x80) and 0xFF)
                v = v ushr 7
            }
            out.write(v and 0xFF)
        }
        fun writeStr(s: String) {
            val b = s.toByteArray(Charsets.UTF_8)
            write7BitInt(b.size)
            out.write(b)
        }

        writeLongLE(doc.magic)
        writeStr(doc.interfaceBridgeType)

        writeIntLE(doc.externTypes.size)
        for (t in doc.externTypes) writeStr(t)

        writeIntLE(doc.vmMethods.size)
        for (m in doc.vmMethods) {
            writeIntLE(m.instructions.size)
            for (ins in m.instructions) {
                writeIntLE(ins.code)
                writeIntLE(ins.operand)
            }
            writeIntLE(m.exceptionHandlers.size)
            for (eh in m.exceptionHandlers) {
                writeIntLE(eh.handlerType)
                writeIntLE(eh.tryStart)
                writeIntLE(eh.tryEnd)
                writeIntLE(eh.handlerStart)
                writeIntLE(eh.handlerEnd)
                writeIntLE(eh.catchTypeId)
            }
        }

        writeIntLE(doc.externMethods.size)
        for (em in doc.externMethods) {
            writeBool(em.isGeneric)
            writeIntLE(em.declaringTypeIndex)
            writeStr(em.name)
            writeIntLE(em.paramTypeIndices.size)
            for (p in em.paramTypeIndices) writeIntLE(p)
            if (em.isGeneric) {
                writeIntLE(em.genericArgIndices.size)
                for (g in em.genericArgIndices) writeIntLE(g)
            }
        }

        writeIntLE(doc.internStrings.size)
        for (s in doc.internStrings) writeStr(s)

        writeIntLE(doc.fields.size)
        for (f in doc.fields) {
            writeBool(f.isNew)
            writeIntLE(f.declaringTypeIndex)
            writeStr(f.name)
            if (f.isNew) {
                writeIntLE(f.fieldTypeIndex)
                writeIntLE(f.methodIndex)
            }
        }

        writeIntLE(doc.staticFields.size)
        for (sf in doc.staticFields) {
            writeIntLE(sf.typeIndex)
            writeIntLE(sf.cctorMethodId)
        }

        writeIntLE(doc.anonymousStoreys.size)
        for (st in doc.anonymousStoreys) {
            writeIntLE(st.fieldTypes.size)
            for (ft in st.fieldTypes) writeIntLE(ft)
            writeIntLE(st.ctorId)
            writeIntLE(st.ctorParamCount)
            writeIntLE(st.slots.size)
            for (sl in st.slots) writeIntLE(sl)
            writeIntLE(st.vtable.size)
            for (vt in st.vtable) writeIntLE(vt)
        }

        writeStr(doc.wrappersManagerType)
        writeStr(doc.assemblyTag)
        writeBool(doc.hasBridgeFlag)

        writeIntLE(doc.fixMethods.size)
        for (fm in doc.fixMethods) {
            writeBool(fm.isGeneric)
            writeIntLE(fm.declaringTypeIndex)
            writeStr(fm.name)
            writeIntLE(fm.paramTypeIndices.size)
            for (p in fm.paramTypeIndices) writeIntLE(p)
            if (fm.isGeneric) {
                writeIntLE(fm.genericArgIndices.size)
                for (g in fm.genericArgIndices) writeIntLE(g)
            }
            writeIntLE(fm.vmMethodId)
        }

        writeIntLE(doc.newClassCount)
        if (doc.trailingBytes.isNotEmpty()) {
            out.write(doc.trailingBytes)
        }
        return out.toByteArray()
    }

    /**
     * Generates a clean, spec-compliant IFix template document ready to be edited and exported.
     */
    fun createTemplateDocument(
        assemblyVersion: String = "1.0.0.0",
        targetType: String = "Game.SampleController",
        hookMethodName: String = "OnGUI"
    ): IfixDocument {
        val asmSuffix = "Assembly-CSharp, Version=$assemblyVersion, Culture=neutral, PublicKeyToken=null"
        return IfixDocument(
            magic = IfixPatchParser.IFIX_MAGIC,
            interfaceBridgeType = "IFix.ILFixInterfaceBridge, $asmSuffix",
            externTypes = listOf(
                "IFix.ILFixInterfaceBridge, $asmSuffix",
                "$targetType, $asmSuffix",
                "System.String, mscorlib, Version=4.0.0.0, Culture=neutral, PublicKeyToken=b77a5c561934e089",
                "System.Int32, mscorlib, Version=4.0.0.0, Culture=neutral, PublicKeyToken=b77a5c561934e089"
            ),
            vmMethods = listOf(
                IfixVmMethodDoc(
                    instructions = listOf(
                        IfixInstructionDoc(code = 57, operand = 0x00010002), // StackSpace placeholder (locals=1, stack=2)
                        IfixInstructionDoc(code = 0, operand = 0)
                    )
                )
            ),
            externMethods = listOf(
                IfixExternMethodDoc(isGeneric = false, declaringTypeIndex = 3, name = "ToString", paramTypeIndices = emptyList())
            ),
            internStrings = listOf(
                "HyperLock IFix Template",
                "sample_key=1"
            ),
            fields = listOf(
                IfixFieldDoc(isNew = true, declaringTypeIndex = 1, name = "m_CustomFlag", fieldTypeIndex = 3, methodIndex = -1)
            ),
            staticFields = emptyList(),
            anonymousStoreys = emptyList(),
            wrappersManagerType = "IFix.WrappersManagerImpl, $asmSuffix",
            assemblyTag = ", $asmSuffix",
            hasBridgeFlag = true,
            fixMethods = listOf(
                IfixFixMethodDoc(
                    isGeneric = false,
                    declaringTypeIndex = 1,
                    name = hookMethodName,
                    paramTypeIndices = emptyList(),
                    vmMethodId = 0
                )
            ),
            newClassCount = 0
        )
    }

    private class LittleEndianReader(private val data: ByteArray) {
        var position: Int = 0
        fun remaining(): Int = data.size - position
        fun hasRemaining(): Boolean = position < data.size

        fun readBool(): Boolean {
            require(position < data.size)
            return data[position++] != 0.toByte()
        }

        fun readInt(): Int {
            require(position + 4 <= data.size)
            val v = ByteBuffer.wrap(data, position, 4).order(ByteOrder.LITTLE_ENDIAN).int
            position += 4
            return v
        }

        fun readLong(): Long {
            require(position + 8 <= data.size)
            val v = ByteBuffer.wrap(data, position, 8).order(ByteOrder.LITTLE_ENDIAN).long
            position += 8
            return v
        }

        fun read7BitEncodedInt(): Int {
            var count = 0
            var shift = 0
            while (true) {
                require(shift < 35 && position < data.size)
                val b = data[position++].toInt() and 0xFF
                count = count or ((b and 0x7F) shl shift)
                shift += 7
                if ((b and 0x80) == 0) return count
            }
        }

        fun readDotNetString(): String {
            val len = read7BitEncodedInt()
            require(len in 0..(data.size - position))
            val text = String(data, position, len, Charsets.UTF_8)
            position += len
            return text
        }
    }
}
