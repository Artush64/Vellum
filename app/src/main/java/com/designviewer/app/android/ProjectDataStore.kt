package com.designviewer.app.android

import android.content.Context
import com.designviewer.app.model.DocumentReviewBundle
import com.designviewer.app.model.MeasureMode
import com.designviewer.app.model.Model3DViewpoint
import com.designviewer.app.model.PageBookmark
import com.designviewer.app.model.ReviewIssueCategory
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.model.ReviewIssuePriority
import com.designviewer.app.model.ReviewIssueStatus
import com.designviewer.app.model.SavedMeasurement
import com.designviewer.app.model.TakeoffCategory
import com.designviewer.app.model.TakeoffMarker
import java.io.File
import java.io.FileOutputStream
import java.nio.channels.FileChannel
import java.util.Locale

/**
 * Pure-Kotlin line-based persistence for structured document review data (DVPROJ1).
 * Keyed strictly by SHA-256 content fingerprint ([docId]) inside `filesDir/project_data/`
 * so clearing Render Cache never touches measurements, issue pins, takeoffs, or bookmarks.
 */
class ProjectDataStore private constructor(
    private val dir: File
) {
    constructor(context: Context) : this(File(context.filesDir, "project_data").apply { mkdirs() })

    companion object {
        fun forDirectory(rootDir: File): ProjectDataStore =
            ProjectDataStore(rootDir.apply { mkdirs() })

        private const val HEADER = "DVPROJ1"

        fun serialize(bundle: DocumentReviewBundle): String {
            val sb = StringBuilder()
            sb.append(HEADER).append('\n')
            sb.append("DOC|").append(esc(bundle.docId)).append('|').append(esc(bundle.displayName)).append('\n')

            for (m in bundle.measurements) {
                val pts = m.points.joinToString(";") { (x, y) ->
                    String.format(Locale.US, "%.5f,%.5f", x, y)
                }
                sb.append("MEAS|")
                    .append(esc(m.id)).append('|')
                    .append(m.pageIndex).append('|')
                    .append(esc(m.name)).append('|')
                    .append(esc(m.category)).append('|')
                    .append(m.mode.name).append('|')
                    .append(pts).append('|')
                    .append(esc(m.valueText)).append('|')
                    .append(esc(m.perimeterText ?: "")).append('|')
                    .append(m.calibrationRatio?.toString() ?: "").append('|')
                    .append(esc(m.calibrationUnit)).append('|')
                    .append(String.format(Locale.US, "%.6f", m.normDistancePerUnit)).append('|')
                    .append(m.createdAtMs)
                    .append('\n')
            }

            for (c in bundle.takeoffCategories) {
                sb.append("TCAT|")
                    .append(esc(c.id)).append('|')
                    .append(esc(c.label)).append('|')
                    .append(c.colorArgb)
                    .append('\n')
            }

            for (t in bundle.takeoffMarkers) {
                sb.append("TMK|")
                    .append(esc(t.id)).append('|')
                    .append(t.pageIndex).append('|')
                    .append(String.format(Locale.US, "%.5f", t.xNorm)).append('|')
                    .append(String.format(Locale.US, "%.5f", t.yNorm)).append('|')
                    .append(esc(t.categoryId)).append('|')
                    .append(esc(t.label)).append('|')
                    .append(t.createdAtMs)
                    .append('\n')
            }

            for (p in bundle.issuePins) {
                val photos = p.photoUris.joinToString(";") { esc(it) }
                sb.append("PIN|")
                    .append(esc(p.id)).append('|')
                    .append(p.number).append('|')
                    .append(p.pageIndex).append('|')
                    .append(String.format(Locale.US, "%.5f", p.xNorm)).append('|')
                    .append(String.format(Locale.US, "%.5f", p.yNorm)).append('|')
                    .append(esc(p.title)).append('|')
                    .append(esc(p.description)).append('|')
                    .append(p.category.name).append('|')
                    .append(p.priority.name).append('|')
                    .append(p.status.name).append('|')
                    .append(photos).append('|')
                    .append(p.lat?.toString() ?: "").append('|')
                    .append(p.lon?.toString() ?: "").append('|')
                    .append(p.createdAtMs)
                    .append('\n')
            }

            for (v in bundle.viewpoints) {
                val vis = v.visiblePartIds.joinToString(",")
                sb.append("VIEW|")
                    .append(esc(v.id)).append('|')
                    .append(esc(v.name)).append('|')
                    .append(String.format(Locale.US, "%.3f", v.yawDeg)).append('|')
                    .append(String.format(Locale.US, "%.3f", v.pitchDeg)).append('|')
                    .append(String.format(Locale.US, "%.3f", v.distanceFactor)).append('|')
                    .append(String.format(Locale.US, "%.4f", v.panX)).append('|')
                    .append(String.format(Locale.US, "%.4f", v.panY)).append('|')
                    .append(vis)
                    .append('\n')
            }

            for (b in bundle.bookmarks) {
                sb.append("BMK|")
                    .append(b.pageIndex).append('|')
                    .append(esc(b.label))
                    .append('\n')
            }

            return sb.toString()
        }

        fun deserialize(docId: String, raw: String): DocumentReviewBundle {
            val lines = raw.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
            if (lines.isEmpty() || lines.first() != HEADER) {
                return DocumentReviewBundle(docId = docId)
            }

            var resolvedDocId = docId
            var displayName = ""
            val measurements = mutableListOf<SavedMeasurement>()
            val cats = mutableListOf<TakeoffCategory>()
            val markers = mutableListOf<TakeoffMarker>()
            val pins = mutableListOf<ReviewIssuePin>()
            val viewpoints = mutableListOf<Model3DViewpoint>()
            val bookmarks = mutableListOf<PageBookmark>()

            for (i in 1 until lines.size) {
                val cols = lines[i].split('|')
                when (cols.firstOrNull()) {
                    "DOC" -> if (cols.size >= 3) {
                        resolvedDocId = unesc(cols[1]).ifBlank { docId }
                        displayName = unesc(cols[2])
                    }
                    "MEAS" -> if (cols.size >= 13) {
                        val pts = cols[6].split(';').mapNotNull { tok ->
                            val xy = tok.split(',')
                            if (xy.size != 2) null else {
                                val x = xy[0].toFloatOrNull()
                                val y = xy[1].toFloatOrNull()
                                if (x != null && y != null && x.isFinite() && y.isFinite()) x to y else null
                            }
                        }
                        measurements.add(
                            SavedMeasurement(
                                id = unesc(cols[1]),
                                pageIndex = cols[2].toIntOrNull() ?: 0,
                                name = unesc(cols[3]),
                                category = unesc(cols[4]),
                                mode = MeasureMode.entries.firstOrNull { it.name == cols[5] } ?: MeasureMode.LINE,
                                points = pts,
                                valueText = unesc(cols[7]),
                                perimeterText = unesc(cols[8]).ifBlank { null },
                                calibrationRatio = cols[9].toIntOrNull(),
                                calibrationUnit = unesc(cols[10]).ifBlank { "m" },
                                normDistancePerUnit = cols[11].toFloatOrNull() ?: 0f,
                                createdAtMs = cols[12].toLongOrNull() ?: 0L
                            )
                        )
                    }
                    "TCAT" -> if (cols.size >= 4) {
                        cats.add(
                            TakeoffCategory(
                                id = unesc(cols[1]),
                                label = unesc(cols[2]),
                                colorArgb = cols[3].toIntOrNull() ?: 0xFF2FB67C.toInt()
                            )
                        )
                    }
                    "TMK" -> if (cols.size >= 8) {
                        val x = cols[3].toFloatOrNull() ?: continue
                        val y = cols[4].toFloatOrNull() ?: continue
                        markers.add(
                            TakeoffMarker(
                                id = unesc(cols[1]),
                                pageIndex = cols[2].toIntOrNull() ?: 0,
                                xNorm = x.coerceIn(0f, 1f),
                                yNorm = y.coerceIn(0f, 1f),
                                categoryId = unesc(cols[5]),
                                label = unesc(cols[6]),
                                createdAtMs = cols[7].toLongOrNull() ?: 0L
                            )
                        )
                    }
                    "PIN" -> if (cols.size >= 15) {
                        val x = cols[4].toFloatOrNull() ?: continue
                        val y = cols[5].toFloatOrNull() ?: continue
                        val photos = cols[11].split(';').map { unesc(it) }.filter { it.isNotBlank() }
                        pins.add(
                            ReviewIssuePin(
                                id = unesc(cols[1]),
                                number = cols[2].toIntOrNull() ?: (pins.size + 1),
                                pageIndex = cols[3].toIntOrNull() ?: 0,
                                xNorm = x.coerceIn(0f, 1f),
                                yNorm = y.coerceIn(0f, 1f),
                                title = unesc(cols[6]),
                                description = unesc(cols[7]),
                                category = ReviewIssueCategory.fromName(cols[8]),
                                priority = ReviewIssuePriority.fromName(cols[9]),
                                status = ReviewIssueStatus.fromName(cols[10]),
                                photoUris = photos,
                                lat = cols[12].toDoubleOrNull(),
                                lon = cols[13].toDoubleOrNull(),
                                createdAtMs = cols[14].toLongOrNull() ?: 0L
                            )
                        )
                    }
                    "VIEW" -> if (cols.size >= 9) {
                        val vis = cols[8].split(',').mapNotNull { it.toIntOrNull() }.toSet()
                        viewpoints.add(
                            Model3DViewpoint(
                                id = unesc(cols[1]),
                                name = unesc(cols[2]),
                                yawDeg = cols[3].toFloatOrNull() ?: 38f,
                                pitchDeg = cols[4].toFloatOrNull() ?: 26f,
                                distanceFactor = cols[5].toFloatOrNull() ?: 2.65f,
                                panX = cols[6].toFloatOrNull() ?: 0f,
                                panY = cols[7].toFloatOrNull() ?: 0f,
                                visiblePartIds = vis
                            )
                        )
                    }
                    "BMK" -> if (cols.size >= 3) {
                        val idx = cols[1].toIntOrNull() ?: continue
                        bookmarks.add(PageBookmark(pageIndex = idx, label = unesc(cols[2])))
                    }
                }
            }

            return DocumentReviewBundle(
                docId = resolvedDocId,
                displayName = displayName,
                measurements = measurements,
                takeoffCategories = cats.ifEmpty { DocumentReviewBundle.defaultTakeoffCategories() },
                takeoffMarkers = markers,
                issuePins = pins,
                viewpoints = viewpoints,
                bookmarks = bookmarks
            )
        }

        private fun esc(s: String): String =
            s.replace("\\", "\\\\")
                .replace("|", "\\p")
                .replace(";", "\\s")
                .replace("\n", "\\n")
                .replace("\r", "")

        private fun unesc(s: String): String {
            val sb = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        '\\' -> sb.append('\\')
                        'p' -> sb.append('|')
                        's' -> sb.append(';')
                        'n' -> sb.append('\n')
                        else -> sb.append(s[i + 1])
                    }
                    i += 2
                } else {
                    sb.append(c)
                    i++
                }
            }
            return sb.toString()
        }
    }

    fun fileForDoc(docId: String): File {
        val safe = docId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(dir, "$safe.dvproj")
    }

    fun load(docId: String): DocumentReviewBundle {
        val file = fileForDoc(docId)
        if (!file.isFile) return DocumentReviewBundle(docId = docId)
        return runCatching {
            deserialize(docId, file.readText(Charsets.UTF_8))
        }.getOrDefault(DocumentReviewBundle(docId = docId))
    }

    private val ioLock = Any()

    fun save(bundle: DocumentReviewBundle) {
        if (bundle.docId.isBlank()) return
        synchronized(ioLock) {
            val file = fileForDoc(bundle.docId)
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                val tmp = File.createTempFile("proj_", ".tmp", dir)
                try {
                    // Write to temp file with fsync for durability
                    FileOutputStream(tmp).use { fos ->
                        fos.channel.use { channel ->
                            fos.write(serialize(bundle).encodeToByteArray())
                            channel.force(true) // fsync - ensures data is written to disk
                        }
                    }
                    if (file.exists()) file.delete()
                    if (!tmp.renameTo(file)) {
                        // Fallback: write directly to target file with fsync
                        FileOutputStream(file).use { fos ->
                            fos.channel.use { channel ->
                                fos.write(serialize(bundle).encodeToByteArray())
                                channel.force(true) // fsync
                            }
                        }
                    }
                } finally {
                    tmp.delete()
                }
            }
        }
    }
}
