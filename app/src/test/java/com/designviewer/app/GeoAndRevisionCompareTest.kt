package com.designviewer.app

import com.designviewer.app.model.DocumentReviewBundle
import com.designviewer.app.model.GeoControlPoint
import com.designviewer.app.model.GeoReferenceMath
import com.designviewer.app.model.MeasureMode
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.model.RevisionDiffMath
import com.designviewer.app.model.SavedMeasurement
import com.designviewer.app.parser.GeoFeatureType
import com.designviewer.app.parser.GeoOverlayParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoAndRevisionCompareTest {

    @Test
    fun rdNewToWgs84RoundTripMatchesAmersfoortReferenceWithinOneMeter() {
        // Onze-Lieve-Vrouwetoren Amersfoort exact RDNAP reference: RD (155000, 463000) <-> (52.1551744, 5.3872062)
        val (lat, lon) = GeoReferenceMath.rdNewToWgs84(155000.0, 463000.0)
        assertEquals(52.1551744, lat, 0.0001)
        assertEquals(5.3872062, lon, 0.0001)

        // Utrecht Domtoren roundtrip check
        val uLat = 52.09068
        val uLon = 5.12131
        val (rx, ry) = GeoReferenceMath.wgs84ToRdNew(uLat, uLon)
        val (backLat, backLon) = GeoReferenceMath.rdNewToWgs84(rx, ry)
        val errorMeters = GeoReferenceMath.haversineMeters(uLat, uLon, backLat, backLon)
        assertTrue("Expected < 1.0 m error, got $errorMeters", errorMeters < 1.0)
    }

    @Test
    fun twoPointAffineGeoreferencingAndGeoJsonRoundTrip() {
        val tf = GeoReferenceMath.fitFromTwoControlPoints(
            GeoControlPoint(0.2f, 0.8f, 5.3820, 52.1520),
            GeoControlPoint(0.8f, 0.2f, 5.3920, 52.1580),
            aspectRatio = 1.5f
        )
        assertNotNull(tf)
        val (lon, lat) = tf!!.normToLonLat(0.2f, 0.8f)
        assertEquals(5.3820, lon, 0.0001)
        assertEquals(52.1520, lat, 0.0001)

        val bundle = DocumentReviewBundle(
            docId = "geo1",
            measurements = listOf(
                SavedMeasurement("m1", 0, "ParkEdge", "GIS", MeasureMode.LINE, listOf(0.2f to 0.8f, 0.8f to 0.2f), "120 m")
            ),
            issuePins = listOf(
                ReviewIssuePin("p1", 1, 0, 0.5f, 0.5f, "Tree pit")
            )
        )
        val geoJson = GeoReferenceMath.exportGeoJson(bundle, tf)
        val parsed = GeoOverlayParser.parseGeoJson("export.geojson", geoJson)
        assertEquals(2, parsed.features.size)
        assertEquals(GeoFeatureType.LINE, parsed.features[0].type)
        assertEquals(GeoFeatureType.POINT, parsed.features[1].type)
    }

    @Test
    fun revisionDiffHighlightsChangedPixelsCleanly() {
        val sameColor = (0xFF shl 24) or (200 shl 16) or (200 shl 8) or 200
        val changedColor = (0xFF shl 24) or (20 shl 16) or (20 shl 8) or 20
        val a = intArrayOf(sameColor, sameColor, sameColor)
        val b = intArrayOf(sameColor, changedColor, sameColor)
        val diff = RevisionDiffMath.computeDiffPixels(a, b)
        // Pixel 0 & 2 muted gray, Pixel 1 highlighted coral red (R=235, G=68, B=78)
        assertEquals(235, (diff[1] ushr 16) and 0xFF)
        assertTrue(((diff[0] ushr 16) and 0xFF) < 120)
    }
}
