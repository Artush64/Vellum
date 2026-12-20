package com.designviewer.app.parser

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.designviewer.app.model.AffineGeoTransform
import com.designviewer.app.model.GeoCrs
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class GeoFeatureType {
    POINT,
    LINE,
    POLYGON
}

data class GeoOverlayFeature(
    val type: GeoFeatureType,
    val label: String,
    val lonLatPoints: List<Pair<Double, Double>>
)

data class GeoOverlayLayer(
    val name: String,
    val crs: GeoCrs,
    val features: List<GeoOverlayFeature>
) {
    fun projectToNormalized(transform: AffineGeoTransform?): List<Pair<GeoFeatureType, List<Pair<Float, Float>>>> {
        if (features.isEmpty()) return emptyList()
        if (transform != null) {
            return features.mapNotNull { feat ->
                val pts = feat.lonLatPoints.mapNotNull { (lon, lat) -> transform.lonLatToNorm(lon, lat) }
                if (pts.isEmpty()) null else feat.type to pts
            }
        }
        // Fallback auto-fit bounding box to 0.08..0.92 normalized sheet when unreferenced
        var minLon = Double.MAX_VALUE; var maxLon = -Double.MAX_VALUE
        var minLat = Double.MAX_VALUE; var maxLat = -Double.MAX_VALUE
        for (f in features) {
            for ((lon, lat) in f.lonLatPoints) {
                if (lon < minLon) minLon = lon; if (lon > maxLon) maxLon = lon
                if (lat < minLat) minLat = lat; if (lat > maxLat) maxLat = lat
            }
        }
        val spanLon = (maxLon - minLon).coerceAtLeast(1e-7)
        val spanLat = (maxLat - minLat).coerceAtLeast(1e-7)
        return features.map { feat ->
            val pts = feat.lonLatPoints.map { (lon, lat) ->
                val nx = (0.08 + 0.84 * (lon - minLon) / spanLon).toFloat().coerceIn(0f, 1f)
                val ny = (0.92 - 0.84 * (lat - minLat) / spanLat).toFloat().coerceIn(0f, 1f)
                nx to ny
            }
            feat.type to pts
        }
    }
}

/**
 * Pure-Kotlin GeoJSON parser + Android SQLite GeoPackage (.gpkg) vector feature extractor.
 */
object GeoOverlayParser {

    fun parseGeoJson(name: String, jsonText: String, crs: GeoCrs = GeoCrs.WGS84): GeoOverlayLayer {
        val features = mutableListOf<GeoOverlayFeature>()
        // Lightweight tokenizer scanning geometry objects in GeoJSON FeatureCollections cleanly
        val objRegex = Regex("\"geometry\"\\s*:\\s*\\{([^}]*(?:\\{[^}]*\\}[^}]*)*)\\}")
        for (match in objRegex.findAll(jsonText)) {
            val block = match.groupValues[1]
            val typeStr = Regex("\"type\"\\s*:\\s*\"([A-Za-z]+)\"").find(block)?.groupValues?.get(1) ?: continue
            val coordsBlock = Regex("\"coordinates\"\\s*:\\s*(\\[.+\\])", setOf(RegexOption.DOT_MATCHES_ALL))
                .find(block)?.groupValues?.get(1) ?: continue

            val pairs = extractCoordPairs(coordsBlock)
            if (pairs.isEmpty()) continue
            val featType = when (typeStr.lowercase()) {
                "point", "multipoint" -> GeoFeatureType.POINT
                "polygon", "multipolygon" -> GeoFeatureType.POLYGON
                else -> GeoFeatureType.LINE
            }
            features.add(GeoOverlayFeature(type = featType, label = typeStr, lonLatPoints = pairs))
        }
        return GeoOverlayLayer(name = name, crs = crs, features = features)
    }

    private fun extractCoordPairs(raw: String): List<Pair<Double, Double>> {
        val pairRegex = Regex("\\[\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?)")
        return pairRegex.findAll(raw).mapNotNull { m ->
            val x = m.groupValues[1].toDoubleOrNull()
            val y = m.groupValues[2].toDoubleOrNull()
            if (x != null && y != null && x.isFinite() && y.isFinite()) x to y else null
        }.toList()
    }

    /**
     * Reads GeoPackage (.gpkg) vector tables offline using SQLite + OGC GPKG binary geometry decoder.
     */
    fun parseGeoPackageFile(context: Context, gpkgFile: File): GeoOverlayLayer {
        val features = mutableListOf<GeoOverlayFeature>()
        var detectedCrs = GeoCrs.WGS84
        runCatching {
            SQLiteDatabase.openDatabase(gpkgFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val targets = mutableListOf<Triple<String, String, Int>>()
                db.rawQuery(
                    "SELECT table_name, column_name, srs_id FROM gpkg_geometry_columns LIMIT 8",
                    null
                ).use { c ->
                    while (c.moveToNext()) {
                        targets.add(Triple(c.getString(0), c.getString(1), c.getInt(2)))
                    }
                }
                for ((table, geomCol, srsId) in targets) {
                    if (srsId == 28992) detectedCrs = GeoCrs.RD_NEW
                    else if (srsId == 3857) detectedCrs = GeoCrs.WEB_MERCATOR
                    val safeTable = table.replace("\"", "\"\"")
                    val safeCol = geomCol.replace("\"", "\"\"")
                    db.rawQuery("SELECT \"$safeCol\" FROM \"$safeTable\" LIMIT 1500", null).use { cur ->
                        while (cur.moveToNext()) {
                            val blob = cur.getBlob(0) ?: continue
                            decodeGpkgBinary(blob)?.let { features.add(it) }
                        }
                    }
                }
            }
        }
        return GeoOverlayLayer(name = gpkgFile.name, crs = detectedCrs, features = features)
    }

    private fun decodeGpkgBinary(blob: ByteArray): GeoOverlayFeature? {
        if (blob.size < 13 || blob[0].toInt() != 0x47 || blob[1].toInt() != 0x50) return null
        val flags = blob[3].toInt() and 0xFF
        val envType = (flags ushr 1) and 0x07
        val envBytes = when (envType) {
            1 -> 32
            2, 3 -> 48
            4 -> 64
            else -> 0
        }
        val wkbOffset = 8 + envBytes
        if (wkbOffset + 5 >= blob.size) return null
        val order = if (blob[wkbOffset].toInt() == 1) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
        val buf = ByteBuffer.wrap(blob, wkbOffset + 1, blob.size - (wkbOffset + 1)).order(order)
        if (buf.remaining() < 4) return null
        val geomType = buf.int and 0xFF
        return when (geomType) {
            1 -> if (buf.remaining() >= 16) {
                GeoOverlayFeature(GeoFeatureType.POINT, "Point", listOf(buf.double to buf.double))
            } else null
            2 -> {
                if (buf.remaining() < 4) return null
                val n = buf.int.coerceIn(0, 2000)
                val pts = ArrayList<Pair<Double, Double>>(n)
                repeat(n) {
                    if (buf.remaining() >= 16) pts.add(buf.double to buf.double)
                }
                if (pts.isEmpty()) null else GeoOverlayFeature(GeoFeatureType.LINE, "Line", pts)
            }
            3 -> {
                if (buf.remaining() < 8) return null
                val rings = buf.int.coerceAtLeast(0)
                if (rings == 0) return null
                val n = buf.int.coerceIn(0, 2000)
                val pts = ArrayList<Pair<Double, Double>>(n)
                repeat(n) {
                    if (buf.remaining() >= 16) pts.add(buf.double to buf.double)
                }
                if (pts.isEmpty()) null else GeoOverlayFeature(GeoFeatureType.POLYGON, "Polygon", pts)
            }
            else -> null
        }
    }
}
