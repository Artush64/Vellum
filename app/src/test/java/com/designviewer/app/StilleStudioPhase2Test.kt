package com.designviewer.app

import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.MeasureLine
import com.designviewer.app.model.MeasureUnit
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.model.ToolMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StilleStudioPhase2Test {

    @Test
    fun measureUnitParsesLabels() {
        assertEquals(MeasureUnit.M, MeasureUnit.fromLabel("m"))
        assertEquals(MeasureUnit.CM, MeasureUnit.fromLabel("CM"))
        assertEquals(MeasureUnit.MM, MeasureUnit.fromLabel(" mm "))
        assertNull(MeasureUnit.fromLabel("px"))
    }

    @Test
    fun formatDistanceConvertsBetweenMetersCentimetersAndMillimeters() {
        // Horizontal line of normalized length 0.50
        val line = MeasureLine(start = 0.1f to 0.5f, end = 0.6f to 0.5f)
        // Calibration: 0.04 norm per 1 meter => 0.50 / 0.04 = 12.5 meters
        val cal = ScaleCalibration(normDistancePerUnit = 0.04f, unitLabel = "m")

        val dutchMeters = ToolMath.formatDistance(line, cal, MeasureUnit.M, AppLanguage.NL)
        val dutchCm = ToolMath.formatDistance(line, cal, MeasureUnit.CM, AppLanguage.NL)
        val dutchMm = ToolMath.formatDistance(line, cal, MeasureUnit.MM, AppLanguage.NL)

        assertEquals("12,5 m", dutchMeters)
        assertEquals("1.250 cm", dutchCm)
        assertEquals("12.500 mm", dutchMm)

        val enMeters = ToolMath.formatDistance(line, cal, MeasureUnit.M, AppLanguage.EN)
        val enCm = ToolMath.formatDistance(line, cal, MeasureUnit.CM, AppLanguage.EN)
        assertEquals("12.5 m", enMeters)
        assertEquals("1,250 cm", enCm)
    }

    @Test
    fun formatDistanceHandlesNullAndUncalibratedLine() {
        assertEquals("—", ToolMath.formatDistance(null, null, MeasureUnit.M, AppLanguage.NL))

        val line = MeasureLine(start = 0.0f to 0.0f, end = 0.25f to 0.0f)
        val uncalNl = ToolMath.formatDistance(line, null, MeasureUnit.M, AppLanguage.NL)
        assertTrue(uncalNl.endsWith("%"))
        assertTrue(uncalNl.startsWith("25"))
    }
}
