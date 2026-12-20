package com.designviewer.app.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

enum class GeoCrs(val epsg: String, val label: String) {
    WGS84("EPSG:4326", "WGS84 (Lat/Lon)"),
    RD_NEW("EPSG:28992", "RD New (Amersfoort)"),
    WEB_MERCATOR("EPSG:3857", "Web Mercator (m)")
}

data class AffineGeoTransform(
    val a: Double,
    val b: Double,
    val tx: Double,
    val c: Double,
    val d: Double,
    val ty: Double
) {
    fun normToLonLat(nx: Float, ny: Float): Pair<Double, Double> {
        val x = nx.toDouble()
        val y = ny.toDouble()
        val lon = a * x + b * y + tx
        val lat = c * x + d * y + ty
        return lon to lat
    }

    fun lonLatToNorm(lon: Double, lat: Double): Pair<Float, Float>? {
        val det = a * d - b * c
        if (abs(det) < 1e-18) return null
        val dx = lon - tx
        val dy = lat - ty
        val nx = (d * dx - b * dy) / det
        val ny = (-c * dx + a * dy) / det
        return nx.toFloat() to ny.toFloat()
    }
}

/**
 * Pure-Kotlin coordinate math:
 * - Dutch RD New (EPSG:28992) <-> WGS84 (EPSG:4326) RDNAP Schreutelkamp polynomial (< 0.1 m accurate across NL)
 * - Web Mercator (EPSG:3857) <-> WGS84
 * - 2-point similarity/affine solver from drawing control points
 * - GeoJSON export for measurements and review pins.
 */
object GeoReferenceMath {

    private const val EARTH_RADIUS_M = 6378137.0

    fun wgs84ToRdNew(latDeg: Double, lonDeg: Double): Pair<Double, Double> {
        val x0 = 155000.0
        val y0 = 463000.0
        val phi0 = 52.15517440
        val lam0 = 5.38720621

        val dPhi = 0.36 * (latDeg - phi0)
        val dLam = 0.36 * (lonDeg - lam0)

        val x = x0 +
            190094.945 * dLam -
            11832.228 * dPhi * dLam -
            114.221 * dPhi * dPhi * dLam -
            32.391 * dLam.pow(3.0) -
            0.705 * dPhi -
            2.340 * dPhi.pow(3.0) * dLam -
            0.608 * dPhi * dLam.pow(3.0) -
            0.008 * dLam.pow(2.0) +
            0.148 * dPhi * dPhi * dLam.pow(3.0)

        val y = y0 +
            309056.544 * dPhi +
            3638.893 * dLam * dLam +
            73.077 * dPhi * dPhi -
            157.984 * dPhi * dLam * dLam +
            59.788 * dPhi.pow(3.0) +
            0.433 * dLam -
            6.439 * dPhi * dPhi * dLam * dLam -
            0.032 * dPhi * dLam +
            0.092 * dLam.pow(4.0) -
            0.054 * dPhi * dLam.pow(4.0)

        return x to y
    }

    fun rdNewToWgs84(rdX: Double, rdY: Double): Pair<Double, Double> {
        val x0 = 155000.0
        val y0 = 463000.0
        val phi0 = 52.15517440
        val lam0 = 5.38720621

        val dX = (rdX - x0) * 1e-5
        val dY = (rdY - y0) * 1e-5

        val sumPhi = 3235.65389 * dY -
            32.58297 * dX * dX -
            0.24750 * dY * dY -
            0.84978 * dX * dX * dY -
            0.06550 * dY.pow(3.0) -
            0.01709 * dX * dX * dY * dY -
            0.00738 * dX +
            0.00530 * dX.pow(4.0) -
            0.00039 * dX * dX * dY.pow(3.0) +
            0.00033 * dX.pow(4.0) * dY -
            0.00012 * dX * dY

        val sumLam = 5260.52916 * dX +
            105.94684 * dX * dY +
            2.45656 * dX * dY * dY -
            0.81885 * dX.pow(3.0) +
            0.05594 * dX * dY.pow(3.0) -
            0.05607 * dX.pow(3.0) * dY +
            0.01199 * dY -
            0.00256 * dX.pow(3.0) * dY * dY +
            0.00128 * dX * dY.pow(4.0) +
            0.00022 * dY * dY -
            0.00022 * dX * dX +
            0.00026 * dX.pow(5.0)

        val lat = phi0 + sumPhi / 3600.0
        val lon = lam0 + sumLam / 3600.0
        return lat to lon
    }

    fun wgs84ToWebMercator(latDeg: Double, lonDeg: Double): Pair<Double, Double> {
        val x = Math.toRadians(lonDeg) * EARTH_RADIUS_M
        val clampedLat = latDeg.coerceIn(-85.05112878, 85.05112878)
        val y = ln(tan(PI / 4.0 + Math.toRadians(clampedLat) / 2.0)) * EARTH_RADIUS_M
        return x to y
    }

    fun webMercatorToWgs84(mx: Double, my: Double): Pair<Double, Double> {
        val lon = Math.toDegrees(mx / EARTH_RADIUS_M)
        val lat = Math.toDegrees(2.0 * atan(exp(my / EARTH_RADIUS_M)) - PI / 2.0)
        return lat to lon
    }

    /**
     * Computes conformal similarity transform mapping normalized sheet coords `(0..1, 0..1)`
     * to `(lon, lat)` from 2 control points (preserving drawing aspect via [aspectRatio]).
     */
    fun fitFromTwoControlPoints(
        p1: GeoControlPoint,
        p2: GeoControlPoint,
        aspectRatio: Float = 1f
    ): AffineGeoTransform? {
        val ar = aspectRatio.coerceAtLeast(0.05f).toDouble()
        val dxSheet = (p2.normX - p1.normX).toDouble()
        val dySheet = ((p2.normY - p1.normY) / ar)
        val sheetLenSq = dxSheet * dxSheet + dySheet * dySheet
        if (sheetLenSq < 1e-9) return null

        val cosLat = cos(Math.toRadians((p1.lat + p2.lat) * 0.5)).coerceAtLeast(0.1)
        val dLonScaled = (p2.lon - p1.lon) * cosLat
        val dLat = p2.lat - p1.lat

        val rotScale = hypot(dLonScaled, dLat) / hypot(dxSheet, dySheet)
        val angWorld = atan2(dLat, dLonScaled)
        val angSheet = atan2(dySheet, dxSheet)
        val theta = angWorld - angSheet

        val cosT = cos(theta)
        val sinT = sin(theta)

        val a = (rotScale * cosT) / cosLat
        val b = (-rotScale * sinT) / (cosLat * ar)
        val c = rotScale * sinT
        val d = (rotScale * cosT) / ar
        val tx = p1.lon - a * p1.normX - b * p1.normY
        val ty = p1.lat - c * p1.normX - d * p1.normY
        return AffineGeoTransform(a, b, tx, c, d, ty)
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat * 0.5).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon * 0.5).pow(2.0)
        val c = 2.0 * atan2(kotlin.math.sqrt(a), kotlin.math.sqrt((1.0 - a).coerceAtLeast(0.0)))
        return 6371000.0 * c
    }

    fun exportGeoJson(
        bundle: DocumentReviewBundle,
        transform: AffineGeoTransform?
    ): String {
        val sb = StringBuilder()
        sb.append("{\n  \"type\": \"FeatureCollection\",\n  \"features\": [\n")
        val features = mutableListOf<String>()

        fun ptJson(nx: Float, ny: Float): String {
            val (lon, lat) = transform?.normToLonLat(nx, ny) ?: (nx.toDouble() to (1.0 - ny.toDouble()))
            return "[%.6f, %.6f]".format(java.util.Locale.US, lon, lat)
        }

        for (m in bundle.measurements) {
            if (m.points.size < 2) continue
            val isArea = m.mode == MeasureMode.AREA && m.points.size >= 3
            val geom = if (isArea) {
                val closedPts = (m.points + m.points.first()).joinToString(", ") { ptJson(it.first, it.second) }
                "{\"type\": \"Polygon\", \"coordinates\": [[$closedPts]]}"
            } else {
                val linePts = m.points.joinToString(", ") { ptJson(it.first, it.second) }
                "{\"type\": \"LineString\", \"coordinates\": [$linePts]}"
            }
            features.add(
                "    {\"type\": \"Feature\", \"properties\": {\"kind\": \"measurement\", \"name\": \"${jsonEsc(m.name)}\", \"value\": \"${jsonEsc(m.valueText)}\"}, \"geometry\": $geom}"
            )
        }

        for (pin in bundle.issuePins) {
            val coords = if (pin.lon != null && pin.lat != null) {
                "[%.6f, %.6f]".format(java.util.Locale.US, pin.lon, pin.lat)
            } else {
                ptJson(pin.xNorm, pin.yNorm)
            }
            features.add(
                "    {\"type\": \"Feature\", \"properties\": {\"kind\": \"issue_pin\", \"number\": ${pin.number}, \"title\": \"${jsonEsc(pin.title)}\", \"status\": \"${pin.status.name}\"}, \"geometry\": {\"type\": \"Point\", \"coordinates\": $coords}}"
            )
        }

        sb.append(features.joinToString(",\n"))
        sb.append("\n  ]\n}\n")
        return sb.toString()
    }

    private fun jsonEsc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
}
