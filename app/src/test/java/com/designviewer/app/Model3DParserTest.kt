package com.designviewer.app

import com.designviewer.app.model.DesignFormat
import com.designviewer.app.parser.Model3DParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class Model3DParserTest {

    @Test
    fun recognizesArchicadAnd3DFormats() {
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromExtension("villa.obj"))
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromExtension("terrain.STL"))
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromExtension("bim_model.glb"))
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromExtension("pavilion.dae"))
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromExtension("project.pln"))
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromExtension("archive.pla"))

        val glbHeader = byteArrayOf('g'.code.toByte(), 'l'.code.toByte(), 'T'.code.toByte(), 'F'.code.toByte())
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromFileNameOrBytes("unknown_bin", glbHeader))
    }

    @Test
    fun parsesMultiGroupArchicadObjSampleWithNormalsAndBounds() {
        val bytes = TestSampleLoader.loadSampleBytes("sample_archicad_house.obj")
        val doc = Model3DParser.parse("sample_archicad_house.obj", bytes)

        assertFalse(doc.isNativeProjectPreviewOnly)
        assertEquals("OBJ 3D", doc.sourceFormatLabel)
        assertEquals(3, doc.parts.size)
        assertEquals(listOf("Ground_Slab", "Walls", "Roof"), doc.parts.map { it.name })
        assertTrue(doc.totalTriangles >= 10)
        assertEquals(10.0f, doc.spanX, 1e-4f)
        assertEquals(5.5f, doc.spanY, 1e-4f)
        assertEquals(8.0f, doc.spanZ, 1e-4f)
        assertTrue(doc.radius > 1f)
        doc.parts.forEach { part ->
            assertEquals(part.positions.size, part.normals.size)
            assertEquals(part.triangleCount * 9, part.positions.size)
        }
    }

    @Test
    fun parsesBinaryAndAsciiStl() {
        val ascii = """
            solid archicad_cube
              facet normal 0 1 0
                outer loop
                  vertex 0 0 0
                  vertex 2 0 0
                  vertex 0 0 2
                endloop
              endfacet
            endsolid archicad_cube
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        val asciiDoc = Model3DParser.parse("mesh.stl", ascii)
        assertEquals(1, asciiDoc.parts.size)
        assertEquals(1, asciiDoc.totalTriangles)

        // Binary STL with 1 triangle (80 header + 4 count + 50 tri = 134 bytes)
        val bb = ByteBuffer.allocate(134).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("Archicad Export".toByteArray(StandardCharsets.US_ASCII))
        bb.position(80)
        bb.putInt(1)
        // Normal
        bb.putFloat(0f); bb.putFloat(0f); bb.putFloat(1f)
        // 3 vertices
        bb.putFloat(0f); bb.putFloat(0f); bb.putFloat(0f)
        bb.putFloat(3f); bb.putFloat(0f); bb.putFloat(0f)
        bb.putFloat(0f); bb.putFloat(4f); bb.putFloat(0f)
        bb.putShort(0)

        val binDoc = Model3DParser.parse("binary_model.stl", bb.array())
        assertEquals("STL 3D", binDoc.sourceFormatLabel)
        assertEquals(1, binDoc.totalTriangles)
        assertEquals(3f, binDoc.spanX, 1e-4f)
        assertEquals(4f, binDoc.spanY, 1e-4f)
    }

    @Test
    fun parsesBinaryGltfGlbMeshWithNamedPartAndMaterialColor() {
        // Binary buffer: 3 vec3 positions (36 bytes) + 3 unsigned short indices (6 bytes) -> padded to 44 bytes
        val bin = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        bin.putFloat(0f); bin.putFloat(0f); bin.putFloat(0f)
        bin.putFloat(5f); bin.putFloat(0f); bin.putFloat(0f)
        bin.putFloat(0f); bin.putFloat(6f); bin.putFloat(0f)
        bin.putShort(0); bin.putShort(1); bin.putShort(2)
        val binBytes = bin.array()

        val jsonStr = """
            {
              "asset":{"version":"2.0"},
              "meshes":[{"name":"Wall_North","primitives":[{"attributes":{"POSITION":0},"indices":1,"material":0}]}],
              "materials":[{"pbrMetallicRoughness":{"baseColorFactor":[0.2,0.6,0.9,1.0]}}],
              "accessors":[
                {"bufferView":0,"componentType":5126,"count":3,"type":"VEC3"},
                {"bufferView":1,"componentType":5123,"count":3,"type":"SCALAR"}
              ],
              "bufferViews":[
                {"buffer":0,"byteOffset":0,"byteLength":36},
                {"buffer":0,"byteOffset":36,"byteLength":6}
              ]
            }
        """.trimIndent()
        val jsonRaw = jsonStr.toByteArray(StandardCharsets.UTF_8)
        val jsonPad = (4 - (jsonRaw.size % 4)) % 4
        val jsonChunkLen = jsonRaw.size + jsonPad

        val totalLen = 12 + 8 + jsonChunkLen + 8 + binBytes.size
        val out = ByteArrayOutputStream(totalLen)
        fun putIntLE(v: Int) {
            val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
            out.write(b)
        }
        // Header
        putIntLE(0x46546C67) // glTF
        putIntLE(2)
        putIntLE(totalLen)
        // JSON chunk
        putIntLE(jsonChunkLen)
        putIntLE(0x4E4F534A)
        out.write(jsonRaw)
        repeat(jsonPad) { out.write(' '.code) }
        // BIN chunk
        putIntLE(binBytes.size)
        putIntLE(0x004E4942)
        out.write(binBytes)

        val doc = Model3DParser.parse("archicad_model.glb", out.toByteArray())
        assertEquals("GLB 3D", doc.sourceFormatLabel)
        assertEquals(1, doc.parts.size)
        assertEquals("Wall_North", doc.parts[0].name)
        assertEquals(1, doc.totalTriangles)
        assertEquals(0.2f, doc.parts[0].colorRgba[0], 1e-3f)
        assertEquals(5f, doc.spanX, 1e-4f)
        assertEquals(6f, doc.spanY, 1e-4f)
    }

    @Test
    fun extractsPreviewAndMetadataFromArchicadPlnProject() {
        val header = "GRAPHISOFT ARCHICAD 27 Project File\u0000".toByteArray(StandardCharsets.US_ASCII)
        val fakePng = ByteArray(2500).also { arr ->
            arr[0] = 0x89.toByte(); arr[1] = 0x50; arr[2] = 0x4E; arr[3] = 0x47
            val tail = arr.size - 8
            arr[tail] = 0x49; arr[tail + 1] = 0x45; arr[tail + 2] = 0x4E; arr[tail + 3] = 0x44
            arr[tail + 4] = 0xAE.toByte(); arr[tail + 5] = 0x42; arr[tail + 6] = 0x60; arr[tail + 7] = 0x82.toByte()
        }
        val doc = Model3DParser.parse("HouseProject.pln", header + fakePng)
        assertTrue(doc.isNativeProjectPreviewOnly)
        assertNotNull(doc.embeddedPreviewBytes)
        assertEquals(fakePng.size, doc.embeddedPreviewBytes!!.size)
        assertTrue(doc.metadataNotes.any { it.second.contains("ARCHICAD 27", ignoreCase = true) })
    }

    @Test
    fun parsesArchicadColladaDaeWithZUpPolylistAndDiffuseMaterials() {
        val bytes = TestSampleLoader.loadSampleBytes("sample_archicad_pavilion.dae")
        assertEquals(DesignFormat.ARCHICAD_3D, DesignFormat.fromFileNameOrBytes("unknown", bytes))

        val doc = Model3DParser.parse("sample_archicad_pavilion.dae", bytes)
        assertFalse(doc.isNativeProjectPreviewOnly)
        assertEquals("Collada DAE", doc.sourceFormatLabel)
        assertEquals(2, doc.parts.size)
        assertEquals(listOf("Concrete_Slab", "Roof_Structure"), doc.parts.map { it.name })
        // Quad polylist (2 tris) + roof triangles (2 tris) = 4 total triangles
        assertEquals(4, doc.totalTriangles)

        val slab = doc.parts[0]
        val roof = doc.parts[1]
        // Z_UP conversion maps Z height -> Y axis; translated roof sits cleanly above slab at Y=3.4..4.0
        assertEquals(0.26f, roof.colorRgba[0], 1e-2f)
        assertEquals(0.82f, slab.colorRgba[0], 1e-2f)
        val slabMaxY = (1 until slab.positions.size step 3).maxOf { slab.positions[it] }
        val roofMinY = (1 until roof.positions.size step 3).minOf { roof.positions[it] }
        assertTrue("Expected Z_UP conversion to lift roof above slab", roofMinY > slabMaxY)
    }
}
