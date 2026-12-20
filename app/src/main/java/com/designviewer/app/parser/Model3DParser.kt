package com.designviewer.app.parser

import com.designviewer.app.model.MeshPart
import com.designviewer.app.model.Model3DDocument
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure-Kotlin offline 3D parser supporting Archicad exports (.obj, .stl, .glb)
 * and native Archicad project preview/metadata extraction (.pln, .pla).
 */
object Model3DParser {

    private val ARCHITECTURAL_PALETTE = listOf(
        floatArrayOf(0.84f, 0.85f, 0.87f, 1f), // Concrete light
        floatArrayOf(0.55f, 0.72f, 0.86f, 1f), // Architectural glazing/accent
        floatArrayOf(0.79f, 0.64f, 0.49f, 1f), // Warm timber
        floatArrayOf(0.76f, 0.47f, 0.39f, 1f), // Terracotta / roof
        floatArrayOf(0.58f, 0.70f, 0.56f, 1f), // Landscape / terrain
        floatArrayOf(0.64f, 0.67f, 0.72f, 1f)  // Steel / slate
    )

    fun parse(fileName: String, bytes: ByteArray): Model3DDocument {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val isGlbMagic = bytes.size >= 4 &&
            bytes[0] == 'g'.code.toByte() &&
            bytes[1] == 'l'.code.toByte() &&
            bytes[2] == 'T'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

        return when {
            ext == "glb" || isGlbMagic -> parseGlb(fileName, bytes)
            ext == "dae" || isColladaHeader(bytes) -> ColladaParser.parse(fileName, bytes, ::colorForPart, ::buildDocument)
            ext == "stl" -> parseStl(fileName, bytes)
            ext == "pln" || ext == "pla" -> parseArchicadProject(fileName, bytes, ext.uppercase())
            else -> parseObj(fileName, bytes)
        }
    }

    private fun isColladaHeader(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        val head = String(bytes.copyOfRange(0, min(bytes.size, 512)), StandardCharsets.UTF_8)
        return head.contains("<COLLADA", ignoreCase = true)
    }

    private fun colorForPart(name: String, index: Int): FloatArray {
        val lower = name.lowercase()
        return when {
            "roof" in lower || "dak" in lower || "tile" in lower -> floatArrayOf(0.78f, 0.44f, 0.36f, 1f)
            "glass" in lower || "window" in lower || "glas" in lower || "raam" in lower -> floatArrayOf(0.49f, 0.73f, 0.90f, 1f)
            "ground" in lower || "terrain" in lower || "site" in lower || "maaiveld" in lower || "slab" in lower || "vloer" in lower -> floatArrayOf(0.56f, 0.65f, 0.54f, 1f)
            "wood" in lower || "timber" in lower || "hout" in lower || "door" in lower || "deur" in lower -> floatArrayOf(0.77f, 0.61f, 0.44f, 1f)
            "wall" in lower || "wand" in lower || "muur" in lower -> floatArrayOf(0.88f, 0.87f, 0.84f, 1f)
            else -> ARCHITECTURAL_PALETTE[index % ARCHITECTURAL_PALETTE.size].copyOf()
        }
    }

    // ---- Wavefront OBJ (multi-group/object support for Archicad exports) ----

    private class MutableMeshBuilder(val name: String, val index: Int) {
        val pos = FloatArrayList(256)
        val norm = FloatArrayList(256)
        var triangles = 0
    }

    private class FloatArrayList(initialCapacity: Int = 64) {
        private var data = FloatArray(initialCapacity.coerceAtLeast(16))
        var size = 0
            private set

        fun add(v: Float) {
            if (size == data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[size++] = v
        }

        fun addTriple(a: Float, b: Float, c: Float) {
            if (size + 3 > data.size) {
                var newCap = data.size * 2
                while (newCap < size + 3) newCap *= 2
                data = data.copyOf(newCap)
            }
            data[size++] = a
            data[size++] = b
            data[size++] = c
        }

        operator fun get(index: Int): Float = data[index]

        fun toFloatArray(): FloatArray = data.copyOf(size)
    }

    private val WHITESPACE_REGEX = Regex("\\s+")
    private const val MAX_STL_TRIANGLES = 2_000_000L

    private fun parseObj(fileName: String, bytes: ByteArray): Model3DDocument {
        val text = String(bytes, StandardCharsets.UTF_8)
        val vertices = FloatArrayList(1024)
        val normals = FloatArrayList(1024)

        val builders = ArrayList<MutableMeshBuilder>()
        val buildersByName = LinkedHashMap<String, MutableMeshBuilder>()
        fun getOrCreateBuilder(groupName: String): MutableMeshBuilder {
            val clean = groupName.trim().ifBlank { "Model" }
            return buildersByName.getOrPut(clean) {
                MutableMeshBuilder(clean, builders.size).also { builders.add(it) }
            }
        }

        var current = getOrCreateBuilder(fileName.substringBeforeLast('.').ifBlank { "Model" })

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith('#')) return@forEach
            val tokens = line.split(WHITESPACE_REGEX)
            when (tokens[0]) {
                "v" -> if (tokens.size >= 4) {
                    val x = tokens[1].toFloatOrNull() ?: return@forEach
                    val y = tokens[2].toFloatOrNull() ?: return@forEach
                    val z = tokens[3].toFloatOrNull() ?: return@forEach
                    vertices.addTriple(x, y, z)
                }
                "vn" -> if (tokens.size >= 4) {
                    val nx = tokens[1].toFloatOrNull() ?: return@forEach
                    val ny = tokens[2].toFloatOrNull() ?: return@forEach
                    val nz = tokens[3].toFloatOrNull() ?: return@forEach
                    normals.addTriple(nx, ny, nz)
                }
                "o", "g" -> if (tokens.size >= 2) {
                    val groupLabel = tokens.drop(1).joinToString(" ").trim()
                    if (groupLabel.isNotEmpty()) {
                        current = getOrCreateBuilder(groupLabel)
                    }
                }
                "f" -> if (tokens.size >= 4) {
                    val vertexCount = vertices.size / 3
                    val normalCount = normals.size / 3
                    if (vertexCount == 0) return@forEach

                    val vIdx = IntArray(tokens.size - 1)
                    val nIdx = IntArray(tokens.size - 1)
                    var valid = 0
                    for (i in 1 until tokens.size) {
                        val segs = tokens[i].split('/')
                        val rawV = segs[0].toIntOrNull() ?: continue
                        val resolvedV = if (rawV > 0) rawV - 1 else vertexCount + rawV
                        if (resolvedV !in 0 until vertexCount) continue
                        val rawN = segs.getOrNull(2)?.toIntOrNull()
                        val resolvedN = if (rawN != null) {
                            val r = if (rawN > 0) rawN - 1 else normalCount + rawN
                            if (r in 0 until normalCount) r else -1
                        } else {
                            -1
                        }
                        vIdx[valid] = resolvedV
                        nIdx[valid] = resolvedN
                        valid++
                    }
                    if (valid < 3) return@forEach

                    for (tri in 1 until valid - 1) {
                        val i0 = vIdx[0] * 3
                        val i1 = vIdx[tri] * 3
                        val i2 = vIdx[tri + 1] * 3

                        val ax = vertices[i0]; val ay = vertices[i0 + 1]; val az = vertices[i0 + 2]
                        val bx = vertices[i1]; val by = vertices[i1 + 1]; val bz = vertices[i1 + 2]
                        val cx = vertices[i2]; val cy = vertices[i2 + 1]; val cz = vertices[i2 + 2]

                        current.pos.addTriple(ax, ay, az)
                        current.pos.addTriple(bx, by, bz)
                        current.pos.addTriple(cx, cy, cz)

                        val fn = computeFaceNormal(ax, ay, az, bx, by, bz, cx, cy, cz)
                        val ni0 = nIdx[0]; val ni1 = nIdx[tri]; val ni2 = nIdx[tri + 1]
                        if (ni0 >= 0 && ni1 >= 0 && ni2 >= 0) {
                            current.norm.addTriple(normals[ni0 * 3], normals[ni0 * 3 + 1], normals[ni0 * 3 + 2])
                            current.norm.addTriple(normals[ni1 * 3], normals[ni1 * 3 + 1], normals[ni1 * 3 + 2])
                            current.norm.addTriple(normals[ni2 * 3], normals[ni2 * 3 + 1], normals[ni2 * 3 + 2])
                        } else {
                            current.norm.addTriple(fn[0], fn[1], fn[2])
                            current.norm.addTriple(fn[0], fn[1], fn[2])
                            current.norm.addTriple(fn[0], fn[1], fn[2])
                        }
                        current.triangles++
                    }
                }
            }
        }

        val parts = builders.filter { it.triangles > 0 }.mapIndexed { idx, b ->
            MeshPart(
                id = idx,
                name = b.name,
                positions = b.pos.toFloatArray(),
                normals = b.norm.toFloatArray(),
                colorRgba = colorForPart(b.name, idx),
                triangleCount = b.triangles
            )
        }
        require(parts.isNotEmpty()) { "No 3D geometry found inside OBJ file '$fileName'." }
        return buildDocument(
            title = fileName.substringBeforeLast('.'),
            sourceFormatLabel = "OBJ 3D",
            parts = parts,
            fileSizeBytes = bytes.size.toLong()
        )
    }

    // ---- STL (Binary + ASCII) ----

    private fun parseStl(fileName: String, bytes: ByteArray): Model3DDocument {
        val isBinary = if (bytes.size >= 84) {
            val bb = ByteBuffer.wrap(bytes, 80, 4).order(ByteOrder.LITTLE_ENDIAN)
            val triCount = bb.int.toLong() and 0xFFFFFFFFL
            val expectedSize = 84L + triCount * 50L
            expectedSize == bytes.size.toLong() && triCount > 0L
        } else {
            false
        }

        return if (isBinary) parseBinaryStl(fileName, bytes) else parseAsciiStl(fileName, bytes)
    }

    private fun parseBinaryStl(fileName: String, bytes: ByteArray): Model3DDocument {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val headerBytes = ByteArray(80)
        bb.get(headerBytes)
        val headerHint = String(headerBytes, StandardCharsets.US_ASCII)
            .replace(Regex("[^\\x20-\\x7E]"), "")
            .trim()
        val triCountLong = bb.int.toLong() and 0xFFFFFFFFL
        require(triCountLong in 1L..MAX_STL_TRIANGLES) {
            "STL file '$fileName' has invalid or oversized triangle count ($triCountLong)."
        }
        val triCount = triCountLong.toInt()

        val pos = FloatArray(triCount * 9)
        val norm = FloatArray(triCount * 9)
        var pOff = 0
        for (t in 0 until triCount) {
            var nx = bb.float
            var ny = bb.float
            var nz = bb.float
            val ax = bb.float; val ay = bb.float; val az = bb.float
            val bx = bb.float; val by = bb.float; val bz = bb.float
            val cx = bb.float; val cy = bb.float; val cz = bb.float
            bb.short // attribute byte count

            if (nx == 0f && ny == 0f && nz == 0f) {
                val fn = computeFaceNormal(ax, ay, az, bx, by, bz, cx, cy, cz)
                nx = fn[0]; ny = fn[1]; nz = fn[2]
            }
            pos[pOff] = ax; pos[pOff + 1] = ay; pos[pOff + 2] = az
            pos[pOff + 3] = bx; pos[pOff + 4] = by; pos[pOff + 5] = bz
            pos[pOff + 6] = cx; pos[pOff + 7] = cy; pos[pOff + 8] = cz

            norm[pOff] = nx; norm[pOff + 1] = ny; norm[pOff + 2] = nz
            norm[pOff + 3] = nx; norm[pOff + 4] = ny; norm[pOff + 5] = nz
            norm[pOff + 6] = nx; norm[pOff + 7] = ny; norm[pOff + 8] = nz
            pOff += 9
        }

        val partName = fileName.substringBeforeLast('.').ifBlank { "STL Mesh" }
        val part = MeshPart(
            id = 0,
            name = partName,
            positions = pos,
            normals = norm,
            colorRgba = floatArrayOf(0.84f, 0.86f, 0.89f, 1f),
            triangleCount = triCount
        )
        val notes = if (headerHint.isNotBlank()) listOf("Header" to headerHint.take(48)) else emptyList()
        return buildDocument(
            title = partName,
            sourceFormatLabel = "STL 3D",
            parts = listOf(part),
            fileSizeBytes = bytes.size.toLong(),
            metadataNotes = notes
        )
    }

    private fun parseAsciiStl(fileName: String, bytes: ByteArray): Model3DDocument {
        val text = String(bytes, StandardCharsets.UTF_8)
        val pos = FloatArrayList(256)
        val norm = FloatArrayList(256)
        var triVerts = 0
        val tempVerts = FloatArray(9)
        var curN = floatArrayOf(0f, 1f, 0f)

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.startsWith("facet normal", ignoreCase = true)) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 5) {
                    curN = floatArrayOf(
                        parts[2].toFloatOrNull() ?: 0f,
                        parts[3].toFloatOrNull() ?: 1f,
                        parts[4].toFloatOrNull() ?: 0f
                    )
                }
                triVerts = 0
            } else if (line.startsWith("vertex", ignoreCase = true)) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 4 && triVerts < 3) {
                    val base = triVerts * 3
                    tempVerts[base] = parts[1].toFloatOrNull() ?: 0f
                    tempVerts[base + 1] = parts[2].toFloatOrNull() ?: 0f
                    tempVerts[base + 2] = parts[3].toFloatOrNull() ?: 0f
                    triVerts++
                    if (triVerts == 3) {
                        for (k in 0 until 9) pos.add(tempVerts[k])
                        val fn = if (curN[0] == 0f && curN[1] == 0f && curN[2] == 0f) {
                            computeFaceNormal(
                                tempVerts[0], tempVerts[1], tempVerts[2],
                                tempVerts[3], tempVerts[4], tempVerts[5],
                                tempVerts[6], tempVerts[7], tempVerts[8]
                            )
                        } else curN
                        repeat(3) { norm.addTriple(fn[0], fn[1], fn[2]) }
                        triVerts = 0
                    }
                }
            }
        }
        val finalPos = pos.toFloatArray()
        val finalNorm = norm.toFloatArray()
        val triCount = finalPos.size / 9
        require(triCount > 0) { "No triangles found inside STL file '$fileName'." }
        val partName = fileName.substringBeforeLast('.').ifBlank { "STL Mesh" }
        return buildDocument(
            title = partName,
            sourceFormatLabel = "STL 3D",
            parts = listOf(
                MeshPart(
                    id = 0,
                    name = partName,
                    positions = finalPos,
                    normals = finalNorm,
                    colorRgba = floatArrayOf(0.84f, 0.86f, 0.89f, 1f),
                    triangleCount = triCount
                )
            ),
            fileSizeBytes = bytes.size.toLong()
        )
    }

    // ---- Binary glTF 2.0 (.glb) with Pure-Kotlin JSON parser ----

    @Suppress("UNCHECKED_CAST")
    private fun parseGlb(fileName: String, bytes: ByteArray): Model3DDocument {
        require(bytes.size >= 20) { "GLB file '$fileName' is too short." }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = bb.int
        require(magic == 0x46546C67) { "Invalid GLB magic header." }
        val version = bb.int
        require(version == 2) { "Unsupported glTF version $version (expected 2)." }
        bb.int // total length

        var jsonText: String? = null
        var binChunk: ByteArray? = null
        while (bb.remaining() >= 8) {
            val chunkLen = bb.int
            val chunkType = bb.int
            if (chunkLen < 0 || chunkLen > bb.remaining()) break
            val chunkBytes = ByteArray(chunkLen)
            bb.get(chunkBytes)
            when (chunkType) {
                0x4E4F534A -> jsonText = String(chunkBytes, StandardCharsets.UTF_8) // JSON
                0x004E4942 -> binChunk = chunkBytes // BIN
            }
        }
        require(!jsonText.isNullOrBlank()) { "GLB file '$fileName' has no JSON chunk." }
        require(binChunk != null) { "GLB file '$fileName' has no binary buffer chunk." }

        val root = MiniJson.parseObject(jsonText)
        val meshes = (root["meshes"] as? List<Any?>).orEmpty().mapNotNull { it as? Map<String, Any?> }
        val nodes = (root["nodes"] as? List<Any?>).orEmpty().mapNotNull { it as? Map<String, Any?> }
        val accessors = (root["accessors"] as? List<Any?>).orEmpty().mapNotNull { it as? Map<String, Any?> }
        val bufferViews = (root["bufferViews"] as? List<Any?>).orEmpty().mapNotNull { it as? Map<String, Any?> }
        val materials = (root["materials"] as? List<Any?>).orEmpty().mapNotNull { it as? Map<String, Any?> }

        val meshIndexToNodeName = HashMap<Int, String>()
        for (node in nodes) {
            val meshIdx = (node["mesh"] as? Number)?.toInt() ?: continue
            val nodeName = node["name"] as? String
            if (!nodeName.isNullOrBlank()) meshIndexToNodeName[meshIdx] = nodeName
        }

        val binBuf = ByteBuffer.wrap(binChunk).order(ByteOrder.LITTLE_ENDIAN)

        fun readVec3Accessor(accessorIdx: Int): FloatArray? {
            val acc = accessors.getOrNull(accessorIdx) ?: return null
            val bvIdx = (acc["bufferView"] as? Number)?.toInt() ?: return null
            val bv = bufferViews.getOrNull(bvIdx) ?: return null
            val count = (acc["count"] as? Number)?.toInt() ?: return null
            val bvOffset = (bv["byteOffset"] as? Number)?.toInt() ?: 0
            val accOffset = (acc["byteOffset"] as? Number)?.toInt() ?: 0
            val stride = (bv["byteStride"] as? Number)?.toInt() ?: 12
            val start = bvOffset + accOffset
            if (start < 0 || start + (count - 1) * stride + 12 > binChunk.size) return null
            val out = FloatArray(count * 3)
            for (i in 0 until count) {
                val base = start + i * stride
                out[i * 3] = binBuf.getFloat(base)
                out[i * 3 + 1] = binBuf.getFloat(base + 4)
                out[i * 3 + 2] = binBuf.getFloat(base + 8)
            }
            return out
        }

        fun readIndicesAccessor(accessorIdx: Int): IntArray? {
            val acc = accessors.getOrNull(accessorIdx) ?: return null
            val bvIdx = (acc["bufferView"] as? Number)?.toInt() ?: return null
            val bv = bufferViews.getOrNull(bvIdx) ?: return null
            val count = (acc["count"] as? Number)?.toInt() ?: return null
            val compType = (acc["componentType"] as? Number)?.toInt() ?: return null
            val bvOffset = (bv["byteOffset"] as? Number)?.toInt() ?: 0
            val accOffset = (acc["byteOffset"] as? Number)?.toInt() ?: 0
            val start = bvOffset + accOffset
            val out = IntArray(count)
            when (compType) {
                5121 -> { // UNSIGNED_BYTE
                    if (start + count > binChunk.size) return null
                    for (i in 0 until count) out[i] = binChunk[start + i].toInt() and 0xFF
                }
                5123 -> { // UNSIGNED_SHORT
                    if (start + count * 2 > binChunk.size) return null
                    for (i in 0 until count) out[i] = binBuf.getShort(start + i * 2).toInt() and 0xFFFF
                }
                5125 -> { // UNSIGNED_INT
                    if (start + count * 4 > binChunk.size) return null
                    for (i in 0 until count) out[i] = binBuf.getInt(start + i * 4)
                }
                else -> return null
            }
            return out
        }

        val parts = ArrayList<MeshPart>()
        meshes.forEachIndexed { meshIdx, mesh ->
            val baseName = (mesh["name"] as? String)?.takeIf { it.isNotBlank() }
                ?: meshIndexToNodeName[meshIdx]
                ?: "Mesh ${meshIdx + 1}"
            val primitives = (mesh["primitives"] as? List<Any?>).orEmpty().mapNotNull { it as? Map<String, Any?> }

            primitives.forEachIndexed { primIdx, prim ->
                val mode = (prim["mode"] as? Number)?.toInt() ?: 4 // 4 = TRIANGLES
                if (mode != 4) return@forEachIndexed
                val attrs = prim["attributes"] as? Map<String, Any?> ?: return@forEachIndexed
                val posIdx = (attrs["POSITION"] as? Number)?.toInt() ?: return@forEachIndexed
                val rawPos = readVec3Accessor(posIdx) ?: return@forEachIndexed
                val normIdx = (attrs["NORMAL"] as? Number)?.toInt()
                val rawNorm = normIdx?.let(::readVec3Accessor)
                val idxAcc = (prim["indices"] as? Number)?.toInt()
                val indices = idxAcc?.let(::readIndicesAccessor) ?: IntArray(rawPos.size / 3) { it }

                val triCount = indices.size / 3
                if (triCount <= 0) return@forEachIndexed

                val expandedPos = FloatArray(triCount * 9)
                val expandedNorm = FloatArray(triCount * 9)
                for (t in 0 until triCount) {
                    val v0 = indices[t * 3]
                    val v1 = indices[t * 3 + 1]
                    val v2 = indices[t * 3 + 2]
                    if (v0 * 3 + 2 >= rawPos.size || v1 * 3 + 2 >= rawPos.size || v2 * 3 + 2 >= rawPos.size) {
                        continue
                    }
                    val ax = rawPos[v0 * 3]; val ay = rawPos[v0 * 3 + 1]; val az = rawPos[v0 * 3 + 2]
                    val bx = rawPos[v1 * 3]; val by = rawPos[v1 * 3 + 1]; val bz = rawPos[v1 * 3 + 2]
                    val cx = rawPos[v2 * 3]; val cy = rawPos[v2 * 3 + 1]; val cz = rawPos[v2 * 3 + 2]

                    val dst = t * 9
                    expandedPos[dst] = ax; expandedPos[dst + 1] = ay; expandedPos[dst + 2] = az
                    expandedPos[dst + 3] = bx; expandedPos[dst + 4] = by; expandedPos[dst + 5] = bz
                    expandedPos[dst + 6] = cx; expandedPos[dst + 7] = cy; expandedPos[dst + 8] = cz

                    if (rawNorm != null && v0 * 3 + 2 < rawNorm.size && v1 * 3 + 2 < rawNorm.size && v2 * 3 + 2 < rawNorm.size) {
                        expandedNorm[dst] = rawNorm[v0 * 3]; expandedNorm[dst + 1] = rawNorm[v0 * 3 + 1]; expandedNorm[dst + 2] = rawNorm[v0 * 3 + 2]
                        expandedNorm[dst + 3] = rawNorm[v1 * 3]; expandedNorm[dst + 4] = rawNorm[v1 * 3 + 1]; expandedNorm[dst + 5] = rawNorm[v1 * 3 + 2]
                        expandedNorm[dst + 6] = rawNorm[v2 * 3]; expandedNorm[dst + 7] = rawNorm[v2 * 3 + 1]; expandedNorm[dst + 8] = rawNorm[v2 * 3 + 2]
                    } else {
                        val fn = computeFaceNormal(ax, ay, az, bx, by, bz, cx, cy, cz)
                        expandedNorm[dst] = fn[0]; expandedNorm[dst + 1] = fn[1]; expandedNorm[dst + 2] = fn[2]
                        expandedNorm[dst + 3] = fn[0]; expandedNorm[dst + 4] = fn[1]; expandedNorm[dst + 5] = fn[2]
                        expandedNorm[dst + 6] = fn[0]; expandedNorm[dst + 7] = fn[1]; expandedNorm[dst + 8] = fn[2]
                    }
                }

                val matIdx = (prim["material"] as? Number)?.toInt()
                val matColor = matIdx?.let { materials.getOrNull(it) }
                    ?.let { it["pbrMetallicRoughness"] as? Map<String, Any?> }
                    ?.let { it["baseColorFactor"] as? List<Any?> }
                    ?.takeIf { it.size >= 3 }
                    ?.let { list ->
                        floatArrayOf(
                            (list[0] as? Number)?.toFloat() ?: 0.82f,
                            (list[1] as? Number)?.toFloat() ?: 0.84f,
                            (list[2] as? Number)?.toFloat() ?: 0.87f,
                            (list.getOrNull(3) as? Number)?.toFloat() ?: 1f
                        )
                    }

                val partName = if (primitives.size > 1) "$baseName (${primIdx + 1})" else baseName
                parts.add(
                    MeshPart(
                        id = parts.size,
                        name = partName,
                        positions = expandedPos,
                        normals = expandedNorm,
                        colorRgba = matColor ?: colorForPart(partName, parts.size),
                        triangleCount = triCount
                    )
                )
            }
        }

        require(parts.isNotEmpty()) { "No triangle meshes found in GLB file '$fileName'." }
        return buildDocument(
            title = fileName.substringBeforeLast('.'),
            sourceFormatLabel = "GLB 3D",
            parts = parts,
            fileSizeBytes = bytes.size.toLong()
        )
    }

    // ---- Native Archicad .pln / .pla preview & metadata extractor ----

    private fun parseArchicadProject(fileName: String, bytes: ByteArray, extLabel: String): Model3DDocument {
        val preview = findLargestEmbeddedImage(bytes)
        val notes = ArrayList<Pair<String, String>>()
        val asciiSample = String(bytes.copyOfRange(0, min(bytes.size, 65_536)), StandardCharsets.US_ASCII)
        val archicadMatch = Regex("Archicad\\s*[0-9]{1,2}(\\.[0-9]+)?", RegexOption.IGNORE_CASE).find(asciiSample)
            ?: Regex("ARCHICAD\\s*[A-Z0-9.-]{1,12}").find(asciiSample)
        if (archicadMatch != null) {
            notes.add("Program" to archicadMatch.value.trim())
        }
        notes.add("Format" to "Archicad .$extLabel")

        return Model3DDocument(
            title = fileName.substringBeforeLast('.'),
            sourceFormatLabel = "Archicad $extLabel",
            parts = emptyList(),
            totalVertices = 0,
            totalTriangles = 0,
            boundsMin = floatArrayOf(0f, 0f, 0f),
            boundsMax = floatArrayOf(1f, 1f, 1f),
            center = floatArrayOf(0f, 0f, 0f),
            radius = 1f,
            fileSizeBytes = bytes.size.toLong(),
            embeddedPreviewBytes = preview,
            isNativeProjectPreviewOnly = true,
            metadataNotes = notes
        )
    }

    private fun findLargestEmbeddedImage(bytes: ByteArray): ByteArray? {
        var best: ByteArray? = null
        // Scan JPEG blocks (FF D8 ... FF D9)
        var i = 0
        while (i < bytes.size - 4) {
            if (bytes[i] == 0xFF.toByte() && bytes[i + 1] == 0xD8.toByte() && bytes[i + 2] == 0xFF.toByte()) {
                var end = i + 4
                while (end <= bytes.size - 2) {
                    if (bytes[end] == 0xFF.toByte() && bytes[end + 1] == 0xD9.toByte()) {
                        val len = end + 2 - i
                        if (len in 2048..8_000_000 && (best == null || len > best.size)) {
                            best = bytes.copyOfRange(i, end + 2)
                        }
                        break
                    }
                    end++
                }
                i = end + 2
            } else {
                i++
            }
        }
        // Scan PNG blocks (89 50 4E 47 ... 49 45 4E 44 AE 42 60 82)
        var p = 0
        while (p < bytes.size - 16) {
            if (bytes[p] == 0x89.toByte() && bytes[p + 1] == 0x50.toByte() &&
                bytes[p + 2] == 0x4E.toByte() && bytes[p + 3] == 0x47.toByte()
            ) {
                var end = p + 8
                while (end <= bytes.size - 8) {
                    if (bytes[end] == 0x49.toByte() && bytes[end + 1] == 0x45.toByte() &&
                        bytes[end + 2] == 0x4E.toByte() && bytes[end + 3] == 0x44.toByte() &&
                        bytes[end + 4] == 0xAE.toByte() && bytes[end + 5] == 0x42.toByte()
                    ) {
                        val len = end + 8 - p
                        if (len in 2048..8_000_000 && (best == null || len > best.size)) {
                            best = bytes.copyOfRange(p, end + 8)
                        }
                        break
                    }
                    end++
                }
                p = end + 8
            } else {
                p++
            }
        }
        return best
    }

    // ---- Shared Geometry Bounds & Normal Helpers ----

    private fun computeFaceNormal(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float,
        cx: Float, cy: Float, cz: Float
    ): FloatArray {
        val ux = bx - ax; val uy = by - ay; val uz = bz - az
        val vx = cx - ax; val vy = cy - ay; val vz = cz - az
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        val len = sqrt((nx * nx + ny * ny + nz * nz).toDouble()).toFloat()
        return if (len > 1e-6f) floatArrayOf(nx / len, ny / len, nz / len) else floatArrayOf(0f, 1f, 0f)
    }

    private fun buildDocument(
        title: String?,
        sourceFormatLabel: String,
        parts: List<MeshPart>,
        fileSizeBytes: Long,
        metadataNotes: List<Pair<String, String>> = emptyList()
    ): Model3DDocument {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        var totalTris = 0
        var totalVerts = 0
        var anyValidVertex = false
        for (part in parts) {
            totalTris += part.triangleCount
            totalVerts += part.positions.size / 3
            val p = part.positions
            var i = 0
            while (i + 2 < p.size) {
                val x = p[i]; val y = p[i + 1]; val z = p[i + 2]
                if (x.isFinite() && y.isFinite() && z.isFinite()) {
                    anyValidVertex = true
                    if (x < minX) minX = x; if (x > maxX) maxX = x
                    if (y < minY) minY = y; if (y > maxY) maxY = y
                    if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
                }
                i += 3
            }
        }
        if (!anyValidVertex) {
            minX = -1f; minY = -1f; minZ = -1f
            maxX = 1f; maxY = 1f; maxZ = 1f
        }
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val cz = (minZ + maxZ) * 0.5f
        val dx = maxX - minX
        val dy = maxY - minY
        val dz = maxZ - minZ
        val radius = (sqrt((dx * dx + dy * dy + dz * dz).toDouble()).toFloat() * 0.5f).coerceAtLeast(0.001f)

        return Model3DDocument(
            title = title,
            sourceFormatLabel = sourceFormatLabel,
            parts = parts,
            totalVertices = totalVerts,
            totalTriangles = totalTris,
            boundsMin = floatArrayOf(minX, minY, minZ),
            boundsMax = floatArrayOf(maxX, maxY, maxZ),
            center = floatArrayOf(cx, cy, cz),
            radius = max(radius, 0.001f),
            fileSizeBytes = fileSizeBytes,
            isNativeProjectPreviewOnly = false,
            metadataNotes = metadataNotes
        )
    }

    /** Tiny pure-Kotlin RFC-8259 JSON parser (safe in JVM unit tests where org.json is stubbed). */
    private class MiniJson private constructor(private val src: String) {
        private var pos = 0

        companion object {
            @Suppress("UNCHECKED_CAST")
            fun parseObject(json: String): Map<String, Any?> {
                val p = MiniJson(json)
                return (p.readValue() as? Map<String, Any?>) ?: emptyMap()
            }
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun readValue(): Any? {
            skipWs()
            if (pos >= src.length) return null
            return when (val ch = src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> { pos += 4; true }
                'f' -> { pos += 5; false }
                'n' -> { pos += 4; null }
                else -> if (ch == '-' || ch.isDigit()) readNumber() else null
            }
        }

        private fun readObject(): Map<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // skip '{'
            skipWs()
            if (pos < src.length && src[pos] == '}') { pos++; return map }
            while (pos < src.length) {
                skipWs()
                val key = readString()
                skipWs()
                if (pos < src.length && src[pos] == ':') pos++
                map[key] = readValue()
                skipWs()
                if (pos < src.length && src[pos] == ',') { pos++; continue }
                if (pos < src.length && src[pos] == '}') { pos++; break }
                break
            }
            return map
        }

        private fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++ // skip '['
            skipWs()
            if (pos < src.length && src[pos] == ']') { pos++; return list }
            while (pos < src.length) {
                list.add(readValue())
                skipWs()
                if (pos < src.length && src[pos] == ',') { pos++; continue }
                if (pos < src.length && src[pos] == ']') { pos++; break }
                break
            }
            return list
        }

        private fun readString(): String {
            pos++ // skip '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                if (ch == '"') break
                if (ch == '\\' && pos < src.length) {
                    val esc = src[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> if (pos + 4 <= src.length) {
                            sb.append(src.substring(pos, pos + 4).toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun readNumber(): Number {
            val start = pos
            while (pos < src.length) {
                val ch = src[pos]
                if (ch.isDigit() || ch == '-' || ch == '+' || ch == '.' || ch == 'e' || ch == 'E') pos++ else break
            }
            val token = src.substring(start, pos)
            return if ('.' in token || 'e' in token || 'E' in token) {
                token.toDoubleOrNull() ?: 0.0
            } else {
                token.toLongOrNull() ?: 0L
            }
        }
    }
}
