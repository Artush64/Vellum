package com.designviewer.app

import com.designviewer.app.parser.Model3DParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class ColladaParserTest {

    private fun buildSimpleDae(
        rootTag: String = "COLLADA",
        xmlnsAttr: String = """xmlns="http://www.collada.org/2005/11/COLLADASchema"""",
        versionAttr: String? = """version="1.4.1"""",
        nsPrefix: String = "",
        primitiveTag: String = "triangles"
    ): ByteArray {
        val p = nsPrefix
        val ver = versionAttr?.let { " $it" }.orEmpty()
        val ns = if (xmlnsAttr.isNotBlank()) " $xmlnsAttr" else ""
        val primXml = if (primitiveTag == "lines") {
            """<${p}lines count="1"><${p}input semantic="VERTEX" source="#verts" offset="0"/><${p}p>0 1</${p}p></${p}lines>"""
        } else {
            """<${p}triangles count="1"><${p}input semantic="VERTEX" source="#verts" offset="0"/><${p}p>0 1 2</${p}p></${p}triangles>"""
        }
        return """
            <?xml version="1.0" encoding="utf-8"?>
            <$rootTag$ns$ver>
              <${p}asset><${p}unit meter="1.0"/><${p}up_axis>Z_UP</${p}up_axis></${p}asset>
              <${p}library_geometries>
                <${p}geometry id="g1" name="Slab_01">
                  <${p}mesh>
                    <${p}source id="pos">
                      <${p}float_array id="pos-arr" count="9">0 0 0 2 0 0 0 2 0</${p}float_array>
                      <${p}technique_common>
                        <${p}accessor source="#pos-arr" count="3" stride="3">
                          <${p}param name="X" type="float"/><${p}param name="Y" type="float"/><${p}param name="Z" type="float"/>
                        </${p}accessor>
                      </${p}technique_common>
                    </${p}source>
                    <${p}vertices id="verts"><${p}input semantic="POSITION" source="#pos"/></${p}vertices>
                    $primXml
                  </${p}mesh>
                </${p}geometry>
              </${p}library_geometries>
              <${p}library_visual_scenes>
                <${p}visual_scene id="Scene">
                  <${p}node id="n1" name="Slab_Node"><${p}instance_geometry url="#g1"/></${p}node>
                </${p}visual_scene>
              </${p}library_visual_scenes>
              <${p}scene><${p}instance_visual_scene url="#Scene"/></${p}scene>
            </$rootTag>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
    }

    @Test
    fun parsesCollada141SampleAndVersion150() {
        val sampleBytes = TestSampleLoader.loadSampleBytes("sample_archicad_pavilion.dae")
        val sampleDoc = Model3DParser.parse("sample_archicad_pavilion.dae", sampleBytes)
        assertEquals("Collada DAE", sampleDoc.sourceFormatLabel)
        assertTrue(sampleDoc.totalTriangles > 0)
        assertTrue(sampleDoc.metadataNotes.any { it.first == "COLLADA Version" && it.second == "1.4.1" })

        val v150Bytes = buildSimpleDae(
            xmlnsAttr = """xmlns="http://www.collada.org/2008/03/COLLADASchema"""",
            versionAttr = """version="1.5.0""""
        )
        val v150Doc = Model3DParser.parse("model150.dae", v150Bytes)
        assertEquals(1, v150Doc.totalTriangles)
        assertTrue(v150Doc.metadataNotes.any { it.first == "COLLADA Version" && it.second == "1.5.0" })
    }

    @Test
    fun handlesMissingAndUnexpectedVersionAttributes() {
        val noVersion = buildSimpleDae(versionAttr = null)
        val noVerDoc = Model3DParser.parse("no_version.dae", noVersion)
        assertEquals(1, noVerDoc.totalTriangles)
        assertTrue(noVerDoc.metadataNotes.any { it.first == "COLLADA Version" && it.second == "Unspecified" })

        val oddVersion = buildSimpleDae(versionAttr = """version="1.4.99"""")
        val oddVerDoc = Model3DParser.parse("odd_version.dae", oddVersion)
        assertEquals(1, oddVerDoc.totalTriangles)
        assertTrue(oddVerDoc.metadataNotes.any { it.first == "COLLADA Version" && it.second == "1.4.99" })
    }

    @Test
    fun handlesPrefixedAndNoNamespaceDeclarations() {
        val prefixed = buildSimpleDae(
            rootTag = "c:COLLADA",
            xmlnsAttr = """xmlns:c="http://www.collada.org/2005/11/COLLADASchema"""",
            nsPrefix = "c:"
        )
        val prefixedDoc = Model3DParser.parse("prefixed.dae", prefixed)
        assertEquals(1, prefixedDoc.totalTriangles)

        val noNs = buildSimpleDae(xmlnsAttr = "", versionAttr = """version="1.4.1"""")
        val noNsDoc = Model3DParser.parse("no_ns.dae", noNs)
        assertEquals(1, noNsDoc.totalTriangles)
    }

    @Test
    fun rejectsMalformedAndUnsupportedColladaWithClearErrors() {
        val truncated = "<COLLADA><library_geometries>".toByteArray(StandardCharsets.UTF_8)
        assertTrue(runCatching { Model3DParser.parse("broken.dae", truncated) }.isFailure)

        val wrongRoot = "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".toByteArray(StandardCharsets.UTF_8)
        val wrongRootErr = runCatching { Model3DParser.parse("wrong.dae", wrongRoot) }.exceptionOrNull()
        assertTrue(wrongRootErr?.message?.contains("COLLADA") == true)

        val linesOnly = buildSimpleDae(primitiveTag = "lines")
        val linesErr = runCatching { Model3DParser.parse("lines_only.dae", linesOnly) }.exceptionOrNull()
        assertTrue(linesErr?.message?.contains("No supported 3D triangle or polygon geometry") == true)
    }
}
