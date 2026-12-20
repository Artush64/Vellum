package com.designviewer.app

import com.designviewer.app.android.VersionHistoryStore
import com.designviewer.app.model.MeshPart
import com.designviewer.app.model.Model3DDocument
import com.designviewer.app.model.Model3DRaycast
import com.designviewer.app.model.Ray3D
import com.designviewer.app.model.Vec3
import com.designviewer.app.parser.ColladaParser
import com.designviewer.app.parser.Model3DParser
import com.designviewer.app.parser.PsdParser
import com.designviewer.app.parser.SafeXml
import com.designviewer.app.parser.TiffParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class Wave2PerformanceBenchmarkTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun currentThreadAllocatedBytes(): Long {
        return try {
            val mf = Class.forName("java.lang.management.ManagementFactory")
            val bean = mf.getMethod("getThreadMXBean").invoke(null)
            val m = bean.javaClass.getMethod("getCurrentThreadAllocatedBytes")
            (m.invoke(bean) as? Long) ?: -1L
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun measureMedian(
        name: String,
        warmupIterations: Int = 5,
        timedIterations: Int = 15,
        extraTag: String = "",
        block: () -> Unit
    ) {
        repeat(warmupIterations) { block() }
        val timesMs = DoubleArray(timedIterations)
        val allocBytes = LongArray(timedIterations)
        for (i in 0 until timedIterations) {
            val allocBefore = currentThreadAllocatedBytes()
            val t0 = System.nanoTime()
            block()
            val dtMs = (System.nanoTime() - t0) / 1_000_000.0
            val allocAfter = currentThreadAllocatedBytes()
            timesMs[i] = dtMs
            allocBytes[i] = if (allocBefore >= 0L && allocAfter >= allocBefore) allocAfter - allocBefore else -1L
        }
        val sortedTimes = timesMs.sorted()
        val medianMs = sortedTimes[sortedTimes.size / 2]
        val minMs = sortedTimes.first()
        val p90Ms = sortedTimes[((sortedTimes.size - 1) * 0.9).toInt()]
        val sortedAlloc = allocBytes.filter { it >= 0L }.sorted()
        val medianAllocKb = if (sortedAlloc.isNotEmpty()) sortedAlloc[sortedAlloc.size / 2] / 1024L else -1L
        val suffix = if (extraTag.isNotEmpty()) "|$extraTag" else ""
        println(
            "BENCH_RESULT|$name|median_ms=${"%.2f".format(medianMs)}|min_ms=${"%.2f".format(minMs)}|p90_ms=${"%.2f".format(p90Ms)}|alloc_kb=$medianAllocKb$suffix"
        )
    }

    @Test
    fun benchmarkSafeXmlLargePayload() {
        val sb = StringBuilder(2_100_000)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><root>")
        for (i in 0 until 25_000) {
            sb.append("<item id=\"").append(i).append("\">Vellum architectural layer ").append(i).append("</item>")
        }
        sb.append("</root>")
        val bytes = sb.toString().toByteArray(StandardCharsets.UTF_8)

        measureMedian("SafeXml_2MB_x5", extraTag = "bytes=${bytes.size}") {
            repeat(5) {
                val doc = SafeXml.parse(bytes, namespaceAware = false)
                assertNotNull(doc.documentElement)
            }
        }
    }

    @Test
    fun benchmarkCollada10kTriangles() {
        val triCount = 10_000
        val vertCount = triCount * 3
        val posSb = StringBuilder(vertCount * 18)
        val idxSb = StringBuilder(vertCount * 7)
        for (i in 0 until triCount) {
            val x = (i % 100).toFloat()
            val y = (i / 100).toFloat()
            posSb.append(x).append(' ').append(y).append(" 0 ")
            posSb.append(x + 0.8f).append(' ').append(y).append(" 0 ")
            posSb.append(x).append(' ').append(y + 0.8f).append(" 0 ")
            val b = i * 3
            idxSb.append(b).append(' ').append(b + 1).append(' ').append(b + 2).append(' ')
        }
        val dae = """
            <?xml version="1.0" encoding="utf-8"?>
            <COLLADA xmlns="http://www.collada.org/2005/11/COLLADASchema" version="1.4.1">
              <asset><unit meter="1.0"/><up_axis>Z_UP</up_axis></asset>
              <library_geometries>
                <geometry id="Walls" name="Wall_01">
                  <mesh>
                    <source id="pos"><float_array id="pos-arr" count="${vertCount * 3}">$posSb</float_array>
                      <technique_common><accessor source="#pos-arr" count="$vertCount" stride="3">
                        <param name="X" type="float"/><param name="Y" type="float"/><param name="Z" type="float"/>
                      </accessor></technique_common>
                    </source>
                    <vertices id="verts"><input semantic="POSITION" source="#pos"/></vertices>
                    <triangles count="$triCount">
                      <input semantic="VERTEX" source="#verts" offset="0"/>
                      <p>$idxSb</p>
                    </triangles>
                  </mesh>
                </geometry>
              </library_geometries>
              <library_visual_scenes>
                <visual_scene id="Scene">
                  <node id="n1" name="Wall_Node"><instance_geometry url="#Walls"/></node>
                </visual_scene>
              </library_visual_scenes>
              <scene><instance_visual_scene url="#Scene"/></scene>
            </COLLADA>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        measureMedian("Collada_10kTris", extraTag = "tris=$triCount") {
            val doc = parseDae(dae)
            assertEquals(triCount, doc.totalTriangles)
        }
    }

    @Test
    fun benchmarkModel3DRaycast50Hits() {
        val triCount = 10_000
        val positions = FloatArray(triCount * 9)
        val normals = FloatArray(triCount * 9)
        for (i in 0 until triCount) {
            val base = i * 9
            val z = (i % 10).toFloat() * 0.1f
            positions[base] = -1f; positions[base + 1] = -1f; positions[base + 2] = z
            positions[base + 3] = 1f; positions[base + 4] = -1f; positions[base + 5] = z
            positions[base + 6] = 0f; positions[base + 7] = 1f; positions[base + 8] = z
            normals[base + 2] = 1f; normals[base + 5] = 1f; normals[base + 8] = 1f
        }
        val part = MeshPart(
            id = 1,
            name = "Wall",
            positions = positions,
            normals = normals,
            colorRgba = floatArrayOf(0.8f, 0.8f, 0.8f, 1f),
            triangleCount = triCount
        )
        val doc = Model3DDocument(
            title = "Bench",
            sourceFormatLabel = "OBJ",
            parts = listOf(part),
            totalVertices = triCount * 3,
            totalTriangles = triCount,
            boundsMin = floatArrayOf(-1f, -1f, 0f),
            boundsMax = floatArrayOf(1f, 1f, 1f),
            center = floatArrayOf(0f, 0f, 0.5f),
            radius = 1.5f,
            fileSizeBytes = 1024L
        )
        val ray = Ray3D(origin = Vec3(0f, 0f, 5f), dir = Vec3(0f, 0f, -1f))

        measureMedian("Raycast_10kTris_x50", extraTag = "hits=50") {
            var hits = 0
            repeat(50) {
                val hit = Model3DRaycast.pickMeshPart(
                    ray = ray,
                    document = doc,
                    visiblePartIds = setOf(1)
                )
                if (hit != null) hits++
            }
            assertEquals(50, hits)
        }
    }

    @Test
    fun benchmarkPsdParseAndComposite() {
        val psdBytes = TestSampleLoader.loadSampleBytes("sample.psd")
        val parsed = PsdParser.parse(psdBytes)
        val visible = parsed.layers.map { it.id }.toSet()

        measureMedian("Psd_Composite_x5", extraTag = "layers=${parsed.layers.size}") {
            repeat(5) {
                val img = parsed.renderComposite(visible)
                assertTrue(img.width > 0 && img.height > 0)
            }
        }
    }

    @Test
    fun benchmarkTiffRetainedBytes() {
        val tiffBytes = buildMinimalRgbTiff(128, 128)
        val doc = TiffParser.parse(tiffBytes)
        assertNotNull(doc.image)
        assertEquals(128, doc.width)
        assertEquals(128, doc.height)
        assertEquals(0, doc.rawBytes.size)
        println("BENCH_RESULT|Tiff_RetainedRawBytes=${doc.rawBytes.size}|inputBytes=${tiffBytes.size}")
    }

    @Test
    fun rejectsOversizedPsdAndMalformedStlWithoutOom() {
        val psdHeader = ByteBuffer.allocate(26).order(ByteOrder.BIG_ENDIAN)
        psdHeader.put("8BPS".toByteArray(StandardCharsets.US_ASCII))
        psdHeader.putShort(1)
        psdHeader.put(ByteArray(6))
        psdHeader.putShort(4)
        psdHeader.putInt(10_000)
        psdHeader.putInt(10_000)
        psdHeader.putShort(8)
        psdHeader.putShort(3)
        assertTrue(runCatching { PsdParser.parse(psdHeader.array()) }.isFailure)

        val stlHeader = ByteBuffer.allocate(84).order(ByteOrder.LITTLE_ENDIAN)
        stlHeader.put(ByteArray(80))
        stlHeader.putInt(0x7FFFFFFF)
        assertTrue(runCatching { Model3DParser.parse("malformed.stl", stlHeader.array()) }.isFailure)
    }

    @Test
    fun safeXmlZeroCopyScannerRejectsDoctypeAndVersionHistoryIsAtomic() {
        val mixedCaseXxe = "<?xml version=\"1.0\"?><!DoCtYpE foo><root/>".toByteArray(StandardCharsets.UTF_8)
        assertTrue(runCatching { SafeXml.parse(mixedCaseXxe) }.isFailure)

        val dir = tempFolder.newFolder("vh_atomic")
        val store = VersionHistoryStore(dir)
        val saved = store.saveSnapshot(
            docKey = "plan.pdf",
            label = "v1",
            isAutoSave = false,
            pageIndex = 0,
            annotations = emptyList(),
            visibleLayerIds = setOf(1, 2),
            layerOrder = listOf(1, 2)
        )
        assertEquals(1, saved.size)
        val reloaded = store.listSnapshots("plan.pdf")
        assertEquals(1, reloaded.size)
        val leftoverTmps = dir.listFiles()?.filter { it.name.endsWith(".tmp") }.orEmpty()
        assertTrue(leftoverTmps.isEmpty())
    }

    private fun parseDae(bytes: ByteArray): Model3DDocument {
        return ColladaParser.parse(
            fileName = "bench.dae",
            bytes = bytes,
            defaultColorFor = { _, _ -> floatArrayOf(0.8f, 0.8f, 0.8f, 1f) },
            buildDoc = { title, fmt, parts, sz, notes ->
                Model3DDocument(
                    title = title,
                    sourceFormatLabel = fmt,
                    parts = parts,
                    totalVertices = parts.sumOf { it.positions.size / 3 },
                    totalTriangles = parts.sumOf { it.triangleCount },
                    boundsMin = floatArrayOf(0f, 0f, 0f),
                    boundsMax = floatArrayOf(100f, 100f, 1f),
                    center = floatArrayOf(50f, 50f, 0.5f),
                    radius = 70f,
                    fileSizeBytes = sz,
                    metadataNotes = notes
                )
            }
        )
    }

    private fun buildMinimalRgbTiff(w: Int, h: Int): ByteArray {
        val pixelBytes = ByteArray(w * h * 3) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        val header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
        header.put('I'.code.toByte()).put('I'.code.toByte())
        header.putShort(42)
        header.putInt(8)
        out.write(header.array())

        val numEntries = 7
        val ifdSize = 2 + numEntries * 12 + 4
        val dataOffset = 8 + ifdSize
        val ifd = ByteBuffer.allocate(ifdSize).order(ByteOrder.LITTLE_ENDIAN)
        ifd.putShort(numEntries.toShort())
        fun putEntry(tag: Int, type: Int, count: Int, valueOrOffset: Int) {
            ifd.putShort(tag.toShort())
            ifd.putShort(type.toShort())
            ifd.putInt(count)
            ifd.putInt(valueOrOffset)
        }
        putEntry(256, 4, 1, w)
        putEntry(257, 4, 1, h)
        putEntry(258, 3, 3, dataOffset)
        putEntry(259, 3, 1, 1)
        putEntry(262, 3, 1, 2)
        putEntry(273, 4, 1, dataOffset + 6)
        putEntry(277, 3, 1, 3)
        ifd.putInt(0)
        out.write(ifd.array())

        val bps = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
        bps.putShort(8).putShort(8).putShort(8)
        out.write(bps.array())
        out.write(pixelBytes)
        return out.toByteArray()
    }
}
