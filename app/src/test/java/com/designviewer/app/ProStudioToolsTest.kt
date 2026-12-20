package com.designviewer.app

import com.designviewer.app.android.AnnotationStore
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.MeasureMode
import com.designviewer.app.model.MeasureShape
import com.designviewer.app.model.MeasureUnit
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.model.ToolMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProStudioToolsTest {

    @Test
    fun annotationStoreSerializesAndDeserializesAllToolTypes() {
        val strokes = listOf(
            AnnotationStroke(
                points = listOf(0.10f to 0.20f, 0.25f to 0.35f, 0.40f to 0.45f),
                colorArgb = 0xFFE5484D.toInt(),
                strokeWidthNorm = 0.0045f,
                isEraser = false,
                toolType = AnnotationToolType.PEN
            ),
            AnnotationStroke(
                points = listOf(0.15f to 0.50f, 0.65f to 0.50f),
                colorArgb = 0xFFF5A524.toInt(),
                strokeWidthNorm = 0.0080f,
                isEraser = false,
                toolType = AnnotationToolType.HIGHLIGHTER
            ),
            AnnotationStroke(
                points = listOf(0.10f to 0.80f, 0.90f to 0.80f),
                colorArgb = 0xFF3E7BFA.toInt(),
                strokeWidthNorm = 0.0025f,
                isEraser = false,
                toolType = AnnotationToolType.LINE
            ),
            AnnotationStroke(
                points = listOf(0.20f to 0.10f, 0.55f to 0.30f),
                colorArgb = 0xFF2FB67C.toInt(),
                strokeWidthNorm = 0.0045f,
                isEraser = false,
                toolType = AnnotationToolType.ARROW
            ),
            AnnotationStroke(
                points = listOf(0.30f to 0.30f),
                colorArgb = 0xFFFFFFFF.toInt(),
                strokeWidthNorm = 0.0045f,
                isEraser = true,
                toolType = AnnotationToolType.PEN
            )
        )

        val encoded = AnnotationStore.serialize(strokes)
        val decoded = AnnotationStore.deserialize(encoded)

        assertEquals(4, decoded.size)
        assertEquals(AnnotationToolType.PEN, decoded[0].toolType)
        assertEquals(3, decoded[0].points.size)
        assertEquals(AnnotationToolType.HIGHLIGHTER, decoded[1].toolType)
        assertEquals(0xFFF5A524.toInt(), decoded[1].colorArgb)
        assertEquals(AnnotationToolType.LINE, decoded[2].toolType)
        assertEquals(AnnotationToolType.ARROW, decoded[3].toolType)
        assertEquals(0.55f, decoded[3].points[1].first, 1e-4f)
        assertEquals(0.30f, decoded[3].points[1].second, 1e-4f)

        // Malformed inputs return empty safely without throwing
        assertTrue(AnnotationStore.deserialize("INVALID\nPEN|1|2|3").isEmpty())
        assertTrue(AnnotationStore.deserialize("DVANN1\nbad|line\nARROW|notanint|0.01|0.1,0.2").isEmpty())
    }

    @Test
    fun snapLineEndpointSnapsNearCardinalAndDiagonalOnNonSquareCanvas() {
        val aspectRatio = 1.5f
        val start = 0.2f to 0.2f

        // 2 degrees off horizontal -> snaps cleanly to exact horizontal y == 0.2f
        val slightlyOffHoriz = 0.7f to (0.2f + 0.017f)
        val snappedH = ToolMath.snapLineEndpoint(start, slightlyOffHoriz, aspectRatio = aspectRatio)
        assertEquals(0.2f, snappedH.second, 1e-4f)
        assertTrue(snappedH.first > 0.65f)

        // 2 degrees off vertical -> snaps cleanly to exact vertical x == 0.2f
        val slightlyOffVert = (0.2f + 0.01f) to 0.8f
        val snappedV = ToolMath.snapLineEndpoint(start, slightlyOffVert, aspectRatio = aspectRatio)
        assertEquals(0.2f, snappedV.first, 1e-4f)
        assertTrue(snappedV.second > 0.75f)

        // 20 degrees off horizontal -> NOT snapped
        val diagonal20 = 0.5f to 0.36f
        val notSnapped = ToolMath.snapLineEndpoint(start, diagonal20, aspectRatio = aspectRatio)
        assertEquals(diagonal20.first, notSnapped.first, 1e-5f)
        assertEquals(diagonal20.second, notSnapped.second, 1e-5f)
    }

    @Test
    fun measureShapeComputesIsotropicPathLengthAreaAndAngles() {
        val aspectRatio = 2.0f // width is 2x height (so normX = 0.1 == normY = 0.2 physically)

        // L-shaped path: horizontal 0.2 + vertical 0.4 in Y (= 0.2 in width units) -> total 0.4
        val path = MeasureShape(
            mode = MeasureMode.PATH,
            points = listOf(0.1f to 0.2f, 0.3f to 0.2f, 0.3f to 0.6f)
        )
        assertEquals(0.4f, path.totalIsotropicLength(aspectRatio, closed = false), 1e-4f)

        // Rectangle on 2:1 canvas: width = 0.2, height = 0.4 (isotropic height = 0.4 / 2 = 0.2) -> area = 0.04
        val rect = MeasureShape(
            mode = MeasureMode.AREA,
            points = listOf(0.1f to 0.1f, 0.3f to 0.1f, 0.3f to 0.5f, 0.1f to 0.5f)
        )
        assertEquals(0.04f, rect.isotropicArea(aspectRatio), 1e-4f)
        assertEquals(0.8f, rect.totalIsotropicLength(aspectRatio, closed = true), 1e-4f)

        // Calibration: image width = 100 meters -> normDistancePerUnit = 0.01f
        // Rectangle is 20m x 20m = 400 m²
        val cal100m = ScaleCalibration(normDistancePerUnit = 0.01f, unitLabel = "m")
        assertEquals("400 m²", ToolMath.formatArea(rect.isotropicArea(aspectRatio), cal100m, MeasureUnit.M, AppLanguage.EN, aspectRatio))
        assertEquals("400 m²", ToolMath.formatShapePrimary(rect, cal100m, MeasureUnit.M, AppLanguage.NL, aspectRatio))

        // Large polygon >= 10,000 m² converts cleanly to hectares ("ha")
        // Image width = 1000 meters -> rect (200m x 200m) = 40,000 m² = 4.00 ha
        val cal1000m = ScaleCalibration(normDistancePerUnit = 0.001f, unitLabel = "m")
        assertEquals("4,00 ha", ToolMath.formatArea(rect.isotropicArea(aspectRatio), cal1000m, MeasureUnit.M, AppLanguage.NL, aspectRatio))
        assertEquals("4.00 ha", ToolMath.formatArea(rect.isotropicArea(aspectRatio), cal1000m, MeasureUnit.M, AppLanguage.EN, aspectRatio))

        // Acute angles on 2:1 canvas
        val horizAngle = MeasureShape(MeasureMode.LINE, listOf(0.1f to 0.5f, 0.5f to 0.5f)).angleDegrees(aspectRatio)
        val vertAngle = MeasureShape(MeasureMode.LINE, listOf(0.3f to 0.1f, 0.3f to 0.7f)).angleDegrees(aspectRatio)
        val diag45 = MeasureShape(MeasureMode.LINE, listOf(0.1f to 0.1f, 0.2f to 0.3f)).angleDegrees(aspectRatio)
        assertNotNull(horizAngle)
        assertNotNull(vertAngle)
        assertNotNull(diag45)
        assertEquals(0f, horizAngle!!, 0.05f)
        assertEquals(90f, vertAngle!!, 0.05f)
        assertEquals(45f, diag45!!, 0.1f)
        assertNull(MeasureShape(MeasureMode.LINE, listOf(0.1f to 0.1f)).angleDegrees(aspectRatio))
    }
}
