package com.designviewer.app.model

enum class ReviewIssueCategory {
    QUESTION,
    CHANGE,
    SITE_VERIFY,
    CONFLICT;

    companion object {
        fun fromName(raw: String?): ReviewIssueCategory =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: QUESTION
    }
}

enum class ReviewIssueStatus {
    OPEN,
    IN_PROGRESS,
    RESOLVED;

    companion object {
        fun fromName(raw: String?): ReviewIssueStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: OPEN
    }
}

enum class ReviewIssuePriority {
    LOW,
    MEDIUM,
    HIGH;

    companion object {
        fun fromName(raw: String?): ReviewIssuePriority =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: MEDIUM
    }
}

enum class CompareMode {
    SPLIT,
    OVERLAY,
    BLINK,
    DIFF
}

data class SavedMeasurement(
    val id: String,
    val pageIndex: Int,
    val name: String,
    val category: String,
    val mode: MeasureMode,
    val points: List<Pair<Float, Float>>,
    val valueText: String,
    val perimeterText: String? = null,
    val calibrationRatio: Int? = null,
    val calibrationUnit: String = "m",
    val normDistancePerUnit: Float = 0f,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class TakeoffCategory(
    val id: String,
    val label: String,
    val colorArgb: Int
)

data class TakeoffMarker(
    val id: String,
    val pageIndex: Int,
    val xNorm: Float,
    val yNorm: Float,
    val categoryId: String,
    val label: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class ReviewIssuePin(
    val id: String,
    val number: Int,
    val pageIndex: Int,
    val xNorm: Float,
    val yNorm: Float,
    val title: String,
    val description: String = "",
    val category: ReviewIssueCategory = ReviewIssueCategory.QUESTION,
    val priority: ReviewIssuePriority = ReviewIssuePriority.MEDIUM,
    val status: ReviewIssueStatus = ReviewIssueStatus.OPEN,
    val photoUris: List<String> = emptyList(),
    val lat: Double? = null,
    val lon: Double? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class Model3DViewpoint(
    val id: String,
    val name: String,
    val yawDeg: Float,
    val pitchDeg: Float,
    val distanceFactor: Float,
    val panX: Float,
    val panY: Float,
    val visiblePartIds: Set<Int> = emptySet()
)

data class PageBookmark(
    val pageIndex: Int,
    val label: String = ""
)

data class GeoControlPoint(
    val normX: Float,
    val normY: Float,
    val lon: Double,
    val lat: Double
)

data class DocumentReviewBundle(
    val docId: String,
    val displayName: String = "",
    val measurements: List<SavedMeasurement> = emptyList(),
    val takeoffCategories: List<TakeoffCategory> = defaultTakeoffCategories(),
    val takeoffMarkers: List<TakeoffMarker> = emptyList(),
    val issuePins: List<ReviewIssuePin> = emptyList(),
    val viewpoints: List<Model3DViewpoint> = emptyList(),
    val bookmarks: List<PageBookmark> = emptyList()
) {
    companion object {
        fun defaultTakeoffCategories(): List<TakeoffCategory> = listOf(
            TakeoffCategory("trees", "Trees", 0xFF2FB67C.toInt()),
            TakeoffCategory("benches", "Benches", 0xFFF5A524.toInt()),
            TakeoffCategory("parking", "Parking", 0xFF3E7BFA.toInt()),
            TakeoffCategory("lights", "Lights", 0xFF9C7AFF.toInt())
        )
    }
}

/**
 * Pure-Kotlin pixel-difference engine for 2-file Revision Comparison (DV-07).
 */
object RevisionDiffMath {
    fun computeDiffPixels(
        pixelsA: IntArray,
        pixelsB: IntArray,
        thresholdPerChannelSum: Int = 42
    ): IntArray {
        val len = minOf(pixelsA.size, pixelsB.size)
        val out = IntArray(len)
        for (i in 0 until len) {
            val pa = pixelsA[i]
            val pb = pixelsB[i]
            val dr = kotlin.math.abs(((pa ushr 16) and 0xFF) - ((pb ushr 16) and 0xFF))
            val dg = kotlin.math.abs(((pa ushr 8) and 0xFF) - ((pb ushr 8) and 0xFF))
            val db = kotlin.math.abs((pa and 0xFF) - (pb and 0xFF))
            val diffSum = dr + dg + db
            out[i] = if (diffSum >= thresholdPerChannelSum) {
                // High-visibility coral/red revision change highlight
                (0xFF shl 24) or (235 shl 16) or (68 shl 8) or 78
            } else {
                // Muted grayscale ghost context so diffs stand out cleanly
                val lum = (((pa ushr 16) and 0xFF) + ((pa ushr 8) and 0xFF) + (pa and 0xFF)) / 3
                val dim = (lum * 0.42f).toInt().coerceIn(16, 180)
                (0xEB shl 24) or (dim shl 16) or (dim shl 8) or dim
            }
        }
        return out
    }
}
