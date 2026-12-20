package com.designviewer.app.android

import android.content.Context
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Offline per-document, per-page S Pen markup store in `filesDir/annotations/`
 * keyed cleanly by content SHA-256 [docId] with transparent one-time migration
 * from legacy `fileName::pageIndex` files.
 */
class AnnotationStore private constructor(
    private val dir: File
) {
    constructor(context: Context) : this(File(context.filesDir, "annotations").apply { mkdirs() })

    fun fileFor(key: String, pageIndex: Int): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$key::$pageIndex".toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return File(dir, "$hex.dvann")
    }

    fun load(fileName: String, pageIndex: Int): List<AnnotationStroke> =
        loadForDocument(docId = null, legacyFileName = fileName, pageIndex = pageIndex)

    fun save(fileName: String, pageIndex: Int, strokes: List<AnnotationStroke>) =
        saveForDocument(docId = fileName, pageIndex = pageIndex, strokes = strokes)

    /**
     * Loads strokes by content [docId]; if none exist under [docId] and a legacy
     * [legacyFileName]::[pageIndex] file exists, transparently migrates it over.
     */
    fun loadForDocument(
        docId: String?,
        legacyFileName: String,
        pageIndex: Int
    ): List<AnnotationStroke> {
        if (!docId.isNullOrBlank()) {
            val primaryFile = fileFor(docId, pageIndex)
            if (primaryFile.isFile) {
                return runCatching {
                    deserialize(primaryFile.readText(Charsets.UTF_8))
                }.getOrDefault(emptyList())
            }
            val legacyFile = fileFor(legacyFileName, pageIndex)
            if (legacyFile.isFile) {
                val migrated = runCatching {
                    deserialize(legacyFile.readText(Charsets.UTF_8))
                }.getOrDefault(emptyList())
                if (migrated.isNotEmpty()) {
                    saveForDocument(docId, pageIndex, migrated)
                }
                return migrated
            }
            return emptyList()
        }
        val file = fileFor(legacyFileName, pageIndex)
        if (!file.isFile) return emptyList()
        return runCatching {
            deserialize(file.readText(Charsets.UTF_8))
        }.getOrDefault(emptyList())
    }

    private val ioLock = Any()

    fun saveForDocument(docId: String, pageIndex: Int, strokes: List<AnnotationStroke>) {
        synchronized(ioLock) {
            val file = fileFor(docId, pageIndex)
            val nonEraser = strokes.filter { !it.isEraser && it.points.isNotEmpty() }
            if (nonEraser.isEmpty()) {
                runCatching { if (file.exists()) file.delete() }
                return
            }
            runCatching {
                val parent = file.parentFile ?: return@runCatching
                if (!parent.exists()) parent.mkdirs()
                val tmp = File.createTempFile("ann_", ".tmp", parent)
                try {
                    tmp.writeText(serialize(nonEraser), Charsets.UTF_8)
                    if (file.exists()) file.delete()
                    if (!tmp.renameTo(file)) {
                        file.writeText(serialize(nonEraser), Charsets.UTF_8)
                    }
                } finally {
                    tmp.delete()
                }
            }
        }
    }

    companion object {
        private const val HEADER = "DVANN1"

        fun forDirectory(dir: File): AnnotationStore = AnnotationStore(dir.apply { mkdirs() })

        fun serialize(strokes: List<AnnotationStroke>): String {
            val sb = StringBuilder()
            sb.append(HEADER).append('\n')
            for (stroke in strokes) {
                if (stroke.isEraser || stroke.points.isEmpty()) continue
                sb.append(stroke.toolType.name)
                    .append('|')
                    .append(stroke.colorArgb)
                    .append('|')
                    .append(String.format(Locale.US, "%.5f", stroke.strokeWidthNorm))
                    .append('|')
                stroke.points.forEachIndexed { idx, (x, y) ->
                    if (idx > 0) sb.append(';')
                    sb.append(String.format(Locale.US, "%.5f,%.5f", x, y))
                }
                sb.append('\n')
            }
            return sb.toString()
        }

        fun deserialize(raw: String): List<AnnotationStroke> {
            val lines = raw.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
            if (lines.isEmpty() || lines.first() != HEADER) return emptyList()

            val result = ArrayList<AnnotationStroke>(lines.size - 1)
            for (i in 1 until lines.size) {
                val parts = lines[i].split('|')
                if (parts.size != 4) continue
                val toolType = AnnotationToolType.fromName(parts[0])
                val colorArgb = parts[1].toIntOrNull() ?: continue
                val strokeWidth = parts[2].toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: continue
                val pts = parts[3].split(';').mapNotNull { token ->
                    val xy = token.split(',')
                    if (xy.size != 2) return@mapNotNull null
                    val x = xy[0].toFloatOrNull()
                    val y = xy[1].toFloatOrNull()
                    if (x != null && y != null && x.isFinite() && y.isFinite()) {
                        x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)
                    } else {
                        null
                    }
                }
                if (pts.isEmpty()) continue
                result.add(
                    AnnotationStroke(
                        points = pts,
                        colorArgb = colorArgb,
                        strokeWidthNorm = strokeWidth,
                        isEraser = false,
                        toolType = toolType
                    )
                )
            }
            return result
        }
    }
}
