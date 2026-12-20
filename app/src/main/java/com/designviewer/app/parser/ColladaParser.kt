package com.designviewer.app.parser

import com.designviewer.app.model.MeshPart
import com.designviewer.app.model.Model3DGrouping
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin Collada (.dae) 1.4/1.5 XML parser tailored for Archicad 3D exports.
 * Supports <asset> up_axis (Z_UP / Y_UP) & unit meter scaling, <library_effects>,
 * <library_materials>, <library_geometries> (<triangles>, <polylist>, <polygons>),
 * and nested <library_visual_scenes> node transform matrices.
 */
internal object ColladaParser {

    private data class PrimData(
        val materialSymbol: String?,
        val positions: FloatArray,
        val normals: FloatArray
    )

    private class FloatBuf(initialCap: Int = 256) {
        var data = FloatArray(initialCap)
            private set
        var size = 0
            private set

        fun add(v: Float) {
            if (size == data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[size++] = v
        }

        fun clear() {
            size = 0
        }

        fun toFloatArray(): FloatArray = data.copyOf(size)
    }

    private data class GeometryData(
        val name: String,
        val primitives: List<PrimData>
    )

    fun parse(
        fileName: String,
        bytes: ByteArray,
        defaultColorFor: (String, Int) -> FloatArray,
        buildDoc: (title: String?, formatLabel: String, parts: List<MeshPart>, sizeBytes: Long, notes: List<Pair<String, String>>) -> com.designviewer.app.model.Model3DDocument
    ): com.designviewer.app.model.Model3DDocument {
        val doc = SafeXml.parse(bytes, namespaceAware = true)
        val root = doc.documentElement
            ?: throw IllegalArgumentException("Not a valid COLLADA (.dae) file: missing XML root element.")
        require(root.localTag().equals("COLLADA", ignoreCase = true)) {
            "Not a valid COLLADA (.dae) file: expected <COLLADA> root element, found <${root.tagName}>."
        }
        val colladaVersion = root.getAttribute("version").trim()

        var upAxis = "Y_UP"
        var unitMeter = 1f
        val assetNodes = root.elementsByLocalName("asset")
        if (assetNodes.isNotEmpty()) {
            val asset = assetNodes[0]
            asset.firstChildElement("up_axis")?.textContent?.trim()?.let { if (it.isNotEmpty()) upAxis = it.uppercase() }
            asset.firstChildElement("unit")?.getAttribute("meter")?.toFloatOrNull()?.let { if (it > 0f) unitMeter = it }
        }

        // 0. Parse <library_images> -> cleaned image filename labels (e.g. Oak_Plank.jpg -> Oak Plank)
        val imageNames = HashMap<String, String>()
        for (img in root.elementsByLocalName("image")) {
            val iid = img.getAttribute("id").trim()
            val iName = img.getAttribute("name").trim()
            val initFrom = img.firstChildElement("init_from")?.textContent?.trim().orEmpty()
            val cleaned = Model3DGrouping.cleanTextureOrMaterialName(initFrom)
                .ifBlank { Model3DGrouping.cleanTextureOrMaterialName(iName) }
            if (iid.isNotEmpty() && cleaned.isNotEmpty()) {
                imageNames[iid] = cleaned
            }
        }

        // 1. Parse effects -> diffuse RGBA, transparency & texture/effect human names
        val effectColors = HashMap<String, FloatArray>()
        val effectNames = HashMap<String, String>()
        for ((effIdx, eff) in root.elementsByLocalName("effect").withIndex()) {
            val id = eff.getAttribute("id").trim()
            if (id.isEmpty()) continue
            val effNameAttr = Model3DGrouping.cleanTextureOrMaterialName(eff.getAttribute("name"))
            if (effNameAttr.isNotEmpty() && !Model3DGrouping.isGenericPartName(effNameAttr)) {
                effectNames[id] = effNameAttr
            }

            // Follow newparam surface/sampler indirection to find diffuse texture name
            val paramValues = HashMap<String, String>()
            for (npEl in eff.elementsByLocalName("newparam")) {
                val sid = npEl.getAttribute("sid").trim()
                if (sid.isEmpty()) continue
                val surfInit = npEl.firstChildElement("surface")?.firstChildElement("init_from")?.textContent?.trim()
                val sampSrc = npEl.firstChildElement("sampler2D")?.firstChildElement("source")?.textContent?.trim()
                if (!surfInit.isNullOrEmpty()) paramValues[sid] = surfInit
                else if (!sampSrc.isNullOrEmpty()) paramValues[sid] = sampSrc
            }

            // Resolve transparency (alpha)
            var resolvedAlpha = 1f
            val transNodes = eff.elementsByLocalName("transparency")
            if (transNodes.isNotEmpty()) {
                val trEl = transNodes[0]
                val floatEl = trEl.firstChildElement("float")
                val v = floatEl?.textContent?.trim()?.toFloatOrNull()
                if (v != null) {
                    val transparentEl = eff.elementsByLocalName("transparent").firstOrNull()
                    val opaqueMode = transparentEl?.getAttribute("opaque")?.uppercase().orEmpty()
                    val a = if ("RGB_ZERO" in opaqueMode) (1f - v) else v
                    if (a in 0.02f..0.95f) resolvedAlpha = a
                }
            }

            var foundColor: FloatArray? = null
            for (diffEl in eff.elementsByLocalName("diffuse")) {
                val texEl = diffEl.firstChildElement("texture")
                if (texEl != null) {
                    val texRef = texEl.getAttribute("texture").trim()
                    val step1 = paramValues[texRef] ?: texRef
                    val imgId = paramValues[step1] ?: step1
                    val texLabel = imageNames[imgId] ?: Model3DGrouping.cleanTextureOrMaterialName(imgId)
                    if (texLabel.isNotEmpty() && !Model3DGrouping.isGenericPartName(texLabel)) {
                        effectNames[id] = texLabel
                    }
                }
                val colEl = diffEl.firstChildElement("color") ?: continue
                val nums = parseFloatTokens(colEl.textContent)
                if (nums.size >= 3) {
                    val cAlpha = (nums.getOrNull(3) ?: 1f).coerceIn(0f, 1f)
                    foundColor = floatArrayOf(
                        nums[0].coerceIn(0f, 1f),
                        nums[1].coerceIn(0f, 1f),
                        nums[2].coerceIn(0f, 1f),
                        minOf(cAlpha, resolvedAlpha).coerceIn(0.15f, 1f)
                    )
                    break
                }
            }
            if (foundColor == null) {
                // Direct <init_from> image inside <effect> as last resort
                if (effectNames[id] == null) {
                    val directInit = eff.elementsByLocalName("init_from")
                    if (directInit.isNotEmpty()) {
                        val raw = directInit[0].textContent?.trim().orEmpty()
                        val texLabel = imageNames[raw] ?: Model3DGrouping.cleanTextureOrMaterialName(raw)
                        if (texLabel.isNotEmpty() && !Model3DGrouping.isGenericPartName(texLabel)) {
                            effectNames[id] = texLabel
                        }
                    }
                }
                val texHint = effectNames[id]
                if (texHint != null) {
                    val base = defaultColorFor(texHint, effIdx).copyOf()
                    base[3] = minOf(base.getOrElse(3) { 1f }, resolvedAlpha).coerceIn(0.15f, 1f)
                    foundColor = base
                } else if (resolvedAlpha < 0.95f) {
                    foundColor = floatArrayOf(0.55f, 0.75f, 0.92f, resolvedAlpha)
                }
            }
            if (foundColor != null) {
                effectColors[id] = foundColor
            }
        }

        // 2. Parse materials -> effect color + best human-readable names (preferring texture/effect over generic id)
        val materialColors = HashMap<String, FloatArray>()
        val materialNames = HashMap<String, String>()
        for (mat in root.elementsByLocalName("material")) {
            val id = mat.getAttribute("id").trim()
            val name = mat.getAttribute("name").trim()
            val instEff = mat.firstChildElement("instance_effect")
                ?: mat.elementsByLocalName("instance_effect").firstOrNull()
            val effUrl = instEff?.getAttribute("url")?.removePrefix("#")?.trim().orEmpty()

            val bestName = Model3DGrouping.cleanTextureOrMaterialName(name)
                .takeUnless(Model3DGrouping::isGenericPartName)
                ?: effectNames[effUrl]?.takeUnless(Model3DGrouping::isGenericPartName)
                ?: Model3DGrouping.cleanTextureOrMaterialName(id)
            if (id.isNotEmpty() && bestName.isNotEmpty()) materialNames[id] = bestName
            if (name.isNotEmpty() && bestName.isNotEmpty()) materialNames[name] = bestName

            val rgba = effectColors[effUrl]
            if (rgba != null) {
                if (id.isNotEmpty()) materialColors[id] = rgba
                if (name.isNotEmpty()) materialColors[name] = rgba
            }
        }

        // 3. Parse geometries
        val geometries = LinkedHashMap<String, GeometryData>()
        for (geom in root.elementsByLocalName("geometry")) {
            val gid = geom.getAttribute("id").trim()
            val gName = geom.getAttribute("name").trim()
            val mesh = geom.firstChildElement("mesh") ?: continue

            val floatSources = HashMap<String, Pair<FloatArray, Int>>() // sourceId -> (array, stride)
            val sourceNodes = mesh.childElements("source")
            for (srcEl in sourceNodes) {
                val sid = srcEl.getAttribute("id").trim()
                val arrEl = srcEl.firstChildElement("float_array") ?: continue
                val floats = parseFloatTokens(arrEl.textContent)
                val accessor = srcEl.firstChildElement("technique_common")?.firstChildElement("accessor")
                val stride = accessor?.getAttribute("stride")?.toIntOrNull()?.coerceAtLeast(1) ?: 3
                if (sid.isNotEmpty() && floats.isNotEmpty()) {
                    floatSources[sid] = floats to stride
                }
            }

            // Map <vertices id="..."> POSITION input -> sourceId
            val verticesPosSource = HashMap<String, String>()
            for (vEl in mesh.childElements("vertices")) {
                val vid = vEl.getAttribute("id").trim()
                for (inp in vEl.childElements("input")) {
                    if (inp.getAttribute("semantic").equals("POSITION", ignoreCase = true)) {
                        val srcId = inp.getAttribute("source").removePrefix("#").trim()
                        if (vid.isNotEmpty() && srcId.isNotEmpty()) {
                            verticesPosSource[vid] = srcId
                        }
                    }
                }
            }

            val prims = ArrayList<PrimData>()
            val childList = mesh.childNodes
            for (c in 0 until childList.length) {
                val primEl = childList.item(c) as? Element ?: continue
                val tag = primEl.localTag()
                if (tag != "triangles" && tag != "polylist" && tag != "polygons") continue

                val inputs = primEl.childElements("input")
                if (inputs.isEmpty()) continue
                var maxOffset = 0
                var vertexOffset = -1
                var vertexSrcId: String? = null
                var normalOffset = -1
                var normalSrcId: String? = null

                for (inp in inputs) {
                    val semantic = inp.getAttribute("semantic").uppercase()
                    val off = inp.getAttribute("offset").toIntOrNull() ?: 0
                    if (off > maxOffset) maxOffset = off
                    val rawSrc = inp.getAttribute("source").removePrefix("#").trim()
                    when (semantic) {
                        "VERTEX" -> {
                            vertexOffset = off
                            vertexSrcId = verticesPosSource[rawSrc] ?: rawSrc
                        }
                        "POSITION" -> {
                            if (vertexOffset < 0) {
                                vertexOffset = off
                                vertexSrcId = rawSrc
                            }
                        }
                        "NORMAL" -> {
                            normalOffset = off
                            normalSrcId = rawSrc
                        }
                    }
                }
                if (vertexOffset < 0 || vertexSrcId == null) continue
                val posSource = floatSources[vertexSrcId] ?: continue
                val normSource = normalSrcId?.let { floatSources[it] }
                val stride = (maxOffset + 1).coerceAtLeast(1)

                val outPos = FloatBuf(256)
                val outNorm = FloatBuf(256)

                when (tag) {
                    "triangles" -> {
                        val pText = primEl.firstChildElement("p")?.textContent ?: continue
                        val idx = parseIntTokens(pText)
                        var t = 0
                        while (t + 3 * stride - 1 < idx.size) {
                            emitTriangle(
                                idx, t, stride,
                                vertexOffset, posSource,
                                normalOffset, normSource,
                                outPos, outNorm
                            )
                            t += 3 * stride
                        }
                    }
                    "polylist" -> {
                        val vcounts = parseIntTokens(primEl.firstChildElement("vcount")?.textContent.orEmpty())
                        val pIdx = parseIntTokens(primEl.firstChildElement("p")?.textContent.orEmpty())
                        var cursor = 0
                        for (vc in vcounts) {
                            if (vc >= 3 && cursor + vc * stride <= pIdx.size) {
                                for (k in 1 until vc - 1) {
                                    emitIndexedVertex(pIdx, cursor, vertexOffset, posSource, normalOffset, normSource, outPos, outNorm)
                                    emitIndexedVertex(pIdx, cursor + k * stride, vertexOffset, posSource, normalOffset, normSource, outPos, outNorm)
                                    emitIndexedVertex(pIdx, cursor + (k + 1) * stride, vertexOffset, posSource, normalOffset, normSource, outPos, outNorm)
                                }
                            }
                            cursor += vc * stride
                        }
                    }
                    "polygons" -> {
                        for (pEl in primEl.childElements("p")) {
                            val polyIdx = parseIntTokens(pEl.textContent)
                            val vc = polyIdx.size / stride
                            if (vc >= 3) {
                                for (k in 1 until vc - 1) {
                                    emitIndexedVertex(polyIdx, 0, vertexOffset, posSource, normalOffset, normSource, outPos, outNorm)
                                    emitIndexedVertex(polyIdx, k * stride, vertexOffset, posSource, normalOffset, normSource, outPos, outNorm)
                                    emitIndexedVertex(polyIdx, (k + 1) * stride, vertexOffset, posSource, normalOffset, normSource, outPos, outNorm)
                                }
                            }
                        }
                    }
                }

                if (outPos.size >= 9) {
                    if (outNorm.size != outPos.size) {
                        outNorm.clear()
                        fillFlatNormals(outPos, outNorm)
                    }
                    prims.add(
                        PrimData(
                            materialSymbol = primEl.getAttribute("material").trim().ifBlank { null },
                            positions = outPos.toFloatArray(),
                            normals = outNorm.toFloatArray()
                        )
                    )
                }
            }

            if (prims.isNotEmpty() && gid.isNotEmpty()) {
                geometries[gid] = GeometryData(gName, prims)
            }
        }

        // 3b. Index reusable <library_nodes> blocks for <instance_node url="#..."/>
        val libraryNodes = HashMap<String, Element>()
        for (container in root.elementsByLocalName("library_nodes")) {
            for (n in container.childElements("node")) {
                val nid = n.getAttribute("id").trim()
                if (nid.isNotEmpty()) libraryNodes[nid] = n
            }
        }

        // 4. Traverse <visual_scene> hierarchy
        val parts = ArrayList<MeshPart>()
        val axisMatrix = upAxisTransform(upAxis, unitMeter)

        val sceneNodes = root.elementsByLocalName("visual_scene")
        if (sceneNodes.isNotEmpty() && geometries.isNotEmpty()) {
            val scene = sceneNodes[0]
            for (childNode in scene.childElements("node")) {
                collectSceneNodeParts(
                    node = childNode,
                    parentMatrix = axisMatrix,
                    inheritedName = null,
                    geometries = geometries,
                    libraryNodes = libraryNodes,
                    materialColors = materialColors,
                    materialNames = materialNames,
                    defaultColorFor = defaultColorFor,
                    outParts = parts,
                    visitedInstanceIds = HashSet()
                )
            }
        }

        // Fallback if file omitted <visual_scene> or had unreferenced geometries
        if (parts.isEmpty() && geometries.isNotEmpty()) {
            for ((_, geom) in geometries) {
                geom.primitives.forEachIndexed { idx, prim ->
                    val matLabel = prim.materialSymbol?.let { materialNames[it] ?: it }
                    val name = resolvePartName(
                        nodeName = "",
                        geomName = geom.name,
                        matLabel = matLabel,
                        primIndex = idx,
                        primCount = geom.primitives.size,
                        fallbackIndex = parts.size + 1
                    )
                    val tPos = transformPositions(prim.positions, axisMatrix)
                    val tNorm = transformNormals(prim.normals, axisMatrix)
                    val matColor = prim.materialSymbol?.let { materialColors[it] } ?: defaultColorFor(name, parts.size)
                    parts.add(
                        MeshPart(
                            id = parts.size,
                            name = name,
                            positions = tPos,
                            normals = tNorm,
                            colorRgba = matColor,
                            triangleCount = tPos.size / 9
                        )
                    )
                }
            }
        }

        require(parts.isNotEmpty()) {
            "No supported 3D triangle or polygon geometry found in '$fileName' (only triangles, polylist, and polygons are supported)."
        }
        val rawCount = parts.size
        val consolidated = Model3DGrouping.consolidatePartsIfFragmented(parts, threshold = 48)
        val notes = buildList {
            add("COLLADA Version" to colladaVersion.ifBlank { "Unspecified" })
            add("Up Axis" to upAxis)
            add("Unit" to "${unitMeter} m")
            if (consolidated.size < rawCount) {
                add("Layers" to "$rawCount → ${consolidated.size}")
            }
        }
        return buildDoc(fileName.substringBeforeLast('.'), "Collada DAE", consolidated, bytes.size.toLong(), notes)
    }

    private fun collectSceneNodeParts(
        node: Element,
        parentMatrix: FloatArray,
        inheritedName: String?,
        geometries: Map<String, GeometryData>,
        libraryNodes: Map<String, Element>,
        materialColors: Map<String, FloatArray>,
        materialNames: Map<String, String>,
        defaultColorFor: (String, Int) -> FloatArray,
        outParts: MutableList<MeshPart>,
        visitedInstanceIds: MutableSet<String>
    ) {
        val local = readNodeMatrix(node)
        val world = mul4x4(parentMatrix, local)
        val rawNodeName = node.getAttribute("name").trim()
            .ifBlank { node.getAttribute("id").trim() }
        val effectiveNodeName = rawNodeName.takeUnless(::isGenericColladaName)
            ?: inheritedName?.takeUnless(::isGenericColladaName)
            ?: ""

        for (instGeom in node.childElements("instance_geometry")) {
            val geomUrl = instGeom.getAttribute("url").removePrefix("#").trim()
            val geom = geometries[geomUrl] ?: continue

            // Resolve symbol -> target material id
            val symbolToTarget = HashMap<String, String>()
            for (im in instGeom.elementsByLocalName("instance_material")) {
                val sym = im.getAttribute("symbol").trim()
                val tgt = im.getAttribute("target").removePrefix("#").trim()
                if (sym.isNotEmpty() && tgt.isNotEmpty()) symbolToTarget[sym] = tgt
            }

            geom.primitives.forEachIndexed { pIdx, prim ->
                val targetMatId = prim.materialSymbol?.let { symbolToTarget[it] ?: it }
                val matLabel = targetMatId?.let { materialNames[it] ?: it } ?: prim.materialSymbol
                val partName = resolvePartName(
                    nodeName = effectiveNodeName,
                    geomName = geom.name,
                    matLabel = matLabel,
                    primIndex = pIdx,
                    primCount = geom.primitives.size,
                    fallbackIndex = outParts.size + 1
                )
                val tPos = transformPositions(prim.positions, world)
                val tNorm = transformNormals(prim.normals, world)
                val rgba = targetMatId?.let { materialColors[it] } ?: defaultColorFor(partName, outParts.size)
                outParts.add(
                    MeshPart(
                        id = outParts.size,
                        name = partName,
                        positions = tPos,
                        normals = tNorm,
                        colorRgba = rgba,
                        triangleCount = tPos.size / 9
                    )
                )
            }
        }

        for (instNode in node.childElements("instance_node")) {
            val targetId = instNode.getAttribute("url").removePrefix("#").trim()
            val libTarget = libraryNodes[targetId] ?: continue
            if (!visitedInstanceIds.add(targetId)) continue
            try {
                collectSceneNodeParts(
                    node = libTarget,
                    parentMatrix = world,
                    inheritedName = effectiveNodeName.ifBlank { null },
                    geometries = geometries,
                    libraryNodes = libraryNodes,
                    materialColors = materialColors,
                    materialNames = materialNames,
                    defaultColorFor = defaultColorFor,
                    outParts = outParts,
                    visitedInstanceIds = visitedInstanceIds
                )
            } finally {
                visitedInstanceIds.remove(targetId)
            }
        }

        for (child in node.childElements("node")) {
            collectSceneNodeParts(
                node = child,
                parentMatrix = world,
                inheritedName = effectiveNodeName.ifBlank { null },
                geometries = geometries,
                libraryNodes = libraryNodes,
                materialColors = materialColors,
                materialNames = materialNames,
                defaultColorFor = defaultColorFor,
                outParts = outParts,
                visitedInstanceIds = visitedInstanceIds
            )
        }
    }

    private fun isGenericColladaName(raw: String): Boolean = Model3DGrouping.isGenericPartName(raw)

    private fun cleanMaterialLabel(raw: String): String = Model3DGrouping.cleanTextureOrMaterialName(raw)

    internal fun resolvePartName(
        nodeName: String,
        geomName: String,
        matLabel: String?,
        primIndex: Int,
        primCount: Int,
        fallbackIndex: Int
    ): String {
        val goodNode = nodeName.trim().takeUnless(::isGenericColladaName)
        val goodGeom = geomName.trim().takeUnless(::isGenericColladaName)
        val goodMat = matLabel?.let(::cleanMaterialLabel)?.takeUnless(::isGenericColladaName)

        val primary = goodNode ?: goodGeom
        if (primary != null) {
            return if (primCount <= 1) {
                primary
            } else if (goodMat != null && !primary.contains(goodMat, ignoreCase = true)) {
                "$primary · $goodMat"
            } else {
                "$primary (${primIndex + 1})"
            }
        }
        if (goodMat != null) {
            return goodMat
        }
        return "Element $fallbackIndex"
    }

    private fun emitTriangle(
        idx: IntArray,
        base: Int,
        stride: Int,
        vOff: Int,
        posSource: Pair<FloatArray, Int>,
        nOff: Int,
        normSource: Pair<FloatArray, Int>?,
        outPos: FloatBuf,
        outNorm: FloatBuf
    ) {
        emitIndexedVertex(idx, base, vOff, posSource, nOff, normSource, outPos, outNorm)
        emitIndexedVertex(idx, base + stride, vOff, posSource, nOff, normSource, outPos, outNorm)
        emitIndexedVertex(idx, base + 2 * stride, vOff, posSource, nOff, normSource, outPos, outNorm)
    }

    private fun emitIndexedVertex(
        idx: IntArray,
        offsetBase: Int,
        vOff: Int,
        posSource: Pair<FloatArray, Int>,
        nOff: Int,
        normSource: Pair<FloatArray, Int>?,
        outPos: FloatBuf,
        outNorm: FloatBuf
    ) {
        val vIdx = idx.getOrNull(offsetBase + vOff) ?: 0
        val pArr = posSource.first
        val pStride = posSource.second
        val pBase = (vIdx * pStride).coerceIn(0, (pArr.size - 3).coerceAtLeast(0))
        if (pArr.size >= 3) {
            outPos.add(pArr[pBase])
            outPos.add(pArr[pBase + 1])
            outPos.add(pArr[pBase + 2])
        }
        if (nOff >= 0 && normSource != null && normSource.first.size >= 3) {
            val nIdx = idx.getOrNull(offsetBase + nOff) ?: 0
            val nArr = normSource.first
            val nStride = normSource.second
            val nBase = (nIdx * nStride).coerceIn(0, (nArr.size - 3).coerceAtLeast(0))
            outNorm.add(nArr[nBase])
            outNorm.add(nArr[nBase + 1])
            outNorm.add(nArr[nBase + 2])
        }
    }

    private fun fillFlatNormals(pos: FloatBuf, norm: FloatBuf) {
        val p = pos.data
        val nSize = pos.size
        var i = 0
        while (i + 8 < nSize) {
            val ux = p[i + 3] - p[i]; val uy = p[i + 4] - p[i + 1]; val uz = p[i + 5] - p[i + 2]
            val vx = p[i + 6] - p[i]; val vy = p[i + 7] - p[i + 1]; val vz = p[i + 8] - p[i + 2]
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            val len = sqrt((nx * nx + ny * ny + nz * nz).toDouble()).toFloat()
            val rx = if (len > 1e-6f) nx / len else 0f
            val ry = if (len > 1e-6f) ny / len else 1f
            val rz = if (len > 1e-6f) nz / len else 0f
            repeat(3) { norm.add(rx); norm.add(ry); norm.add(rz) }
            i += 9
        }
    }

    private fun upAxisTransform(upAxis: String, s: Float): FloatArray = when (upAxis) {
        // Collada Z_UP -> Y_UP: (x, y, z) -> (x, z, -y)
        "Z_UP" -> floatArrayOf(
            s, 0f, 0f, 0f,
            0f, 0f, -s, 0f,
            0f, s, 0f, 0f,
            0f, 0f, 0f, 1f
        )
        "X_UP" -> floatArrayOf(
            0f, s, 0f, 0f,
            -s, 0f, 0f, 0f,
            0f, 0f, s, 0f,
            0f, 0f, 0f, 1f
        )
        else -> floatArrayOf(
            s, 0f, 0f, 0f,
            0f, s, 0f, 0f,
            0f, 0f, s, 0f,
            0f, 0f, 0f, 1f
        )
    }

    private fun readNodeMatrix(node: Element): FloatArray {
        var mat = identity4x4()
        val children = node.childNodes
        for (i in 0 until children.length) {
            val el = children.item(i) as? Element ?: continue
            when (el.localTag()) {
                "matrix" -> {
                    val m = parseFloatTokens(el.textContent)
                    if (m.size >= 16) {
                        // Collada XML matrix is row-major; convert to column-major FloatArray
                        val cm = floatArrayOf(
                            m[0], m[4], m[8], m[12],
                            m[1], m[5], m[9], m[13],
                            m[2], m[6], m[10], m[14],
                            m[3], m[7], m[11], m[15]
                        )
                        mat = mul4x4(mat, cm)
                    }
                }
                "translate" -> {
                    val v = parseFloatTokens(el.textContent)
                    if (v.size >= 3) {
                        mat = mul4x4(
                            mat,
                            floatArrayOf(
                                1f, 0f, 0f, 0f,
                                0f, 1f, 0f, 0f,
                                0f, 0f, 1f, 0f,
                                v[0], v[1], v[2], 1f
                            )
                        )
                    }
                }
                "rotate" -> {
                    val r = parseFloatTokens(el.textContent)
                    if (r.size >= 4) {
                        mat = mul4x4(mat, axisAngle4x4(r[0], r[1], r[2], r[3]))
                    }
                }
                "scale" -> {
                    val sc = parseFloatTokens(el.textContent)
                    if (sc.size >= 3) {
                        mat = mul4x4(
                            mat,
                            floatArrayOf(
                                sc[0], 0f, 0f, 0f,
                                0f, sc[1], 0f, 0f,
                                0f, 0f, sc[2], 0f,
                                0f, 0f, 0f, 1f
                            )
                        )
                    }
                }
            }
        }
        return mat
    }

    private fun identity4x4(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )

    private fun axisAngle4x4(ax: Float, ay: Float, az: Float, deg: Float): FloatArray {
        val len = sqrt((ax * ax + ay * ay + az * az).toDouble()).toFloat()
        if (len < 1e-6f) return identity4x4()
        val x = ax / len; val y = ay / len; val z = az / len
        val rad = Math.toRadians(deg.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val ic = 1f - c
        return floatArrayOf(
            x * x * ic + c, y * x * ic + z * s, z * x * ic - y * s, 0f,
            x * y * ic - z * s, y * y * ic + c, z * y * ic + x * s, 0f,
            x * z * ic + y * s, y * z * ic - x * s, z * z * ic + c, 0f,
            0f, 0f, 0f, 1f
        )
    }

    private fun mul4x4(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(16)
        for (col in 0 until 4) {
            for (row in 0 until 4) {
                r[col * 4 + row] =
                    a[0 * 4 + row] * b[col * 4 + 0] +
                    a[1 * 4 + row] * b[col * 4 + 1] +
                    a[2 * 4 + row] * b[col * 4 + 2] +
                    a[3 * 4 + row] * b[col * 4 + 3]
            }
        }
        return r
    }

    private fun transformPositions(pos: FloatArray, m: FloatArray): FloatArray {
        val out = FloatArray(pos.size)
        var i = 0
        while (i + 2 < pos.size) {
            val x = pos[i]; val y = pos[i + 1]; val z = pos[i + 2]
            out[i] = m[0] * x + m[4] * y + m[8] * z + m[12]
            out[i + 1] = m[1] * x + m[5] * y + m[9] * z + m[13]
            out[i + 2] = m[2] * x + m[6] * y + m[10] * z + m[14]
            i += 3
        }
        return out
    }

    private fun transformNormals(norm: FloatArray, m: FloatArray): FloatArray {
        val out = FloatArray(norm.size)
        var i = 0
        while (i + 2 < norm.size) {
            val nx = norm[i]; val ny = norm[i + 1]; val nz = norm[i + 2]
            val rx = m[0] * nx + m[4] * ny + m[8] * nz
            val ry = m[1] * nx + m[5] * ny + m[9] * nz
            val rz = m[2] * nx + m[6] * ny + m[10] * nz
            val len = sqrt((rx * rx + ry * ry + rz * rz).toDouble()).toFloat()
            if (len > 1e-6f) {
                out[i] = rx / len; out[i + 1] = ry / len; out[i + 2] = rz / len
            } else {
                out[i] = 0f; out[i + 1] = 1f; out[i + 2] = 0f
            }
            i += 3
        }
        return out
    }

    private fun parseFloatTokens(text: String?): FloatArray {
        if (text.isNullOrBlank()) return FloatArray(0)
        val n = text.length
        var out = FloatArray((n / 6).coerceAtLeast(16))
        var count = 0
        var i = 0
        while (i < n) {
            while (i < n && text[i] <= ' ') i++
            if (i >= n) break
            val start = i
            while (i < n && text[i] > ' ') i++
            val v = text.substring(start, i).toFloatOrNull()
            if (v != null) {
                if (count == out.size) out = out.copyOf(out.size * 2)
                out[count++] = v
            }
        }
        return if (count == out.size) out else out.copyOf(count)
    }

    private fun parseIntTokens(text: String?): IntArray {
        if (text.isNullOrBlank()) return IntArray(0)
        val n = text.length
        var out = IntArray((n / 4).coerceAtLeast(16))
        var count = 0
        var i = 0
        while (i < n) {
            while (i < n && text[i] <= ' ') i++
            if (i >= n) break
            val start = i
            while (i < n && text[i] > ' ') i++
            val v = text.substring(start, i).toIntOrNull()
            if (v != null) {
                if (count == out.size) out = out.copyOf(out.size * 2)
                out[count++] = v
            }
        }
        return if (count == out.size) out else out.copyOf(count)
    }

    private fun Element.localTag(): String = (localName ?: tagName).substringAfter(':')

    private fun Element.elementsByLocalName(name: String): List<Element> {
        val list = getElementsByTagNameNS("*", name)
        val res = ArrayList<Element>(list.length)
        for (i in 0 until list.length) {
            val el = list.item(i) as? Element ?: continue
            res.add(el)
        }
        return res
    }

    private fun Element.firstChildElement(tagName: String): Element? {
        val list = childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.localTag() == tagName) return el
            }
        }
        return null
    }

    private fun Element.childElements(tagName: String): List<Element> {
        val res = ArrayList<Element>()
        val list = childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.localTag() == tagName) res.add(el)
            }
        }
        return res
    }
}
