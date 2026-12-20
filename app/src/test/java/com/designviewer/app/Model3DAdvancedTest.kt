package com.designviewer.app

import com.designviewer.app.model.Camera3DPreset
import com.designviewer.app.model.MeshPart
import com.designviewer.app.model.Model3DDocument
import com.designviewer.app.model.Model3DRaycast
import com.designviewer.app.model.Ray3D
import com.designviewer.app.model.Vec3
import com.designviewer.app.ui.viewers.Model3DCameraState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Model3DAdvancedTest {

    @Test
    fun splitTriangleVertexRangesRespectsGles2ShortLimits() {
        val single = Model3DRaycast.splitTriangleVertexRanges(30_000)
        assertEquals(1, single.size)
        assertEquals(0, single[0].vertexOffset)
        assertEquals(30_000, single[0].vertexCount)

        val large = Model3DRaycast.splitTriangleVertexRanges(150_000)
        assertTrue(large.size >= 3)
        assertEquals(150_000, large.sumOf { it.vertexCount })
        large.forEach { range ->
            assertTrue(range.vertexCount <= 65_535)
            assertEquals(0, range.vertexCount % 3)
        }
    }

    @Test
    fun raycastPicksVisibleMeshPartRespectsSectionClipAndMeasuresDeltaZ() {
        // Two walls: Part 1 centered at (0,0,0), Part 2 hidden or clipped
        val wallPos = floatArrayOf(
            -1f, 0f, 0f,
            1f, 0f, 0f,
            0f, 2f, 0f
        )
        val wallNorm = floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f)
        val part1 = MeshPart(1, "Wall_North", wallPos, wallNorm, floatArrayOf(0.8f, 0.8f, 0.8f, 1f), 1)
        val part2 = MeshPart(2, "Roof_Hidden", wallPos, wallNorm, floatArrayOf(0.8f, 0.4f, 0.4f, 1f), 1)

        val doc = Model3DDocument(
            title = "TestArchicad",
            sourceFormatLabel = "GLB",
            parts = listOf(part1, part2),
            totalVertices = 6,
            totalTriangles = 2,
            boundsMin = floatArrayOf(-1f, 0f, 0f),
            boundsMax = floatArrayOf(1f, 2f, 0f),
            center = floatArrayOf(0f, 0f, 0f),
            radius = 2f,
            fileSizeBytes = 1024L
        )

        val ray = Ray3D(Vec3(0f, 0.2f, 5f), Vec3(0f, 0f, -1f))
        val hit = Model3DRaycast.pickMeshPart(ray, doc, setOf(1))
        assertNotNull(hit)
        assertEquals(1, hit!!.partId)
        assertEquals("Wall_North", hit.partName)

        // Section plane above y=1.5 discarding fragments with y < 1.5 -> hit at y=0.2 must be culled
        val clipped = Model3DRaycast.pickMeshPart(
            ray = ray,
            document = doc,
            visiblePartIds = setOf(1),
            clipEnabled = true,
            clipNormal = Vec3(0f, 1f, 0f),
            clipOffset = -1.5f
        )
        assertNull(clipped)

        // 3D Distance & Delta-Z
        val d = Model3DRaycast.measureBetween(Vec3(0f, 0f, 0f), Vec3(3f, 2.8f, 4f))
        assertEquals(2.8f, d.deltaZ, 0.001f)
        assertEquals(5.0f, d.horizontalDistance, 0.001f)
        assertTrue(d.totalDistance > 5.7f)
    }

    @Test
    fun cameraPresetsProduceValidTargetsWithinOrbitClamp() {
        val cam = Model3DCameraState()
        val iso = cam.targetForPreset(Camera3DPreset.ISO, 1)
        assertEquals(38f, iso.yawDeg, 0.001f)
        assertEquals(26f, iso.pitchDeg, 0.001f)

        val top = cam.targetForPreset(Camera3DPreset.TOP, 2)
        assertTrue(top.pitchDeg <= 86f)
        assertEquals(0f, top.yawDeg, 0.001f)

        val side = cam.targetForPreset(Camera3DPreset.SIDE, 3)
        assertEquals(90f, side.yawDeg, 0.001f)
        assertEquals(3, side.revision)
    }
}
