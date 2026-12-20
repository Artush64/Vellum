package com.designviewer.app.android

import android.content.Context
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID

data class DocumentVersionSnapshot(
    val id: String,
    val timestampMs: Long,
    val label: String,
    val isAutoSave: Boolean,
    val pageIndex: Int,
    val annotations: List<AnnotationStroke>,
    val visibleLayerIds: Set<Int>,
    val layerOrder: List<Int>
)

/**
 * Persistent offline document version history (markup strokes + page + visible layers + layer stack order).
 */
class VersionHistoryStore(private val baseDir: File) {

    constructor(context: Context) : this(File(context.filesDir, "version_history"))

    fun docFolderKey(docKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(docKey.toByteArray(StandardCharsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun snapshotsFile(docKey: String): File {
        val dir = File(baseDir, docFolderKey(docKey))
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "snapshots.json")
    }

    fun listSnapshots(docKey: String): List<DocumentVersionSnapshot> {
        val f = snapshotsFile(docKey)
        if (!f.isFile) return emptyList()
        return runCatching { decodeSnapshots(f.readText(StandardCharsets.UTF_8)) }
            .getOrDefault(emptyList())
            .sortedByDescending { it.timestampMs }
    }

    fun saveSnapshot(
        docKey: String,
        label: String,
        isAutoSave: Boolean,
        pageIndex: Int,
        annotations: List<AnnotationStroke>,
        visibleLayerIds: Set<Int>,
        layerOrder: List<Int>,
        timestampMs: Long = System.currentTimeMillis(),
        maxPerDoc: Int = 25
    ): List<DocumentVersionSnapshot> {
        val snapshot = DocumentVersionSnapshot(
            id = UUID.randomUUID().toString(),
            timestampMs = timestampMs,
            label = label.trim().ifBlank { if (isAutoSave) "Auto-save" else "Snapshot" },
            isAutoSave = isAutoSave,
            pageIndex = pageIndex,
            annotations = annotations,
            visibleLayerIds = visibleLayerIds,
            layerOrder = layerOrder
        )
        val merged = (listOf(snapshot) + listSnapshots(docKey))
            .sortedByDescending { it.timestampMs }
            .take(maxPerDoc.coerceAtLeast(1))
        persist(docKey, merged)
        return merged
    }

    fun deleteSnapshot(docKey: String, snapshotId: String): List<DocumentVersionSnapshot> {
        val updated = listSnapshots(docKey).filterNot { it.id == snapshotId }
        persist(docKey, updated)
        return updated
    }

    private val ioLock = Any()

    private fun persist(docKey: String, snapshots: List<DocumentVersionSnapshot>) {
        synchronized(ioLock) {
            val f = snapshotsFile(docKey)
            val parent = f.parentFile ?: return
            parent.mkdirs()
            val tmp = File.createTempFile("hist_", ".tmp", parent)
            try {
                tmp.writeText(encodeSnapshots(snapshots), StandardCharsets.UTF_8)
                if (f.exists()) f.delete()
                if (!tmp.renameTo(f)) {
                    f.writeText(encodeSnapshots(snapshots), StandardCharsets.UTF_8)
                }
            } finally {
                tmp.delete()
            }
        }
    }

    companion object {
        private const val HEADER = "DVHIST1"

        private fun esc(raw: String): String = buildString(raw.length) {
            for (ch in raw) {
                when (ch) {
                    '\\' -> append("\\\\")
                    '|' -> append("\\p")
                    '\n' -> append("\\n")
                    '\r' -> Unit
                    else -> append(ch)
                }
            }
        }

        private fun unesc(raw: String): String = buildString(raw.length) {
            var i = 0
            while (i < raw.length) {
                val ch = raw[i]
                if (ch == '\\' && i + 1 < raw.length) {
                    when (raw[i + 1]) {
                        '\\' -> { append('\\'); i += 2; continue }
                        'p' -> { append('|'); i += 2; continue }
                        'n' -> { append('\n'); i += 2; continue }
                    }
                }
                append(ch)
                i++
            }
        }

        fun encodeSnapshots(snapshots: List<DocumentVersionSnapshot>): String {
            val sb = StringBuilder()
            sb.append(HEADER).append('\n')
            for (s in snapshots) {
                val vis = s.visibleLayerIds.sorted().joinToString(",")
                val ord = s.layerOrder.joinToString(",")
                val strokes = s.annotations.joinToString(";") { st ->
                    val pts = st.points.joinToString("+") { (x, y) -> "$x:$y" }
                    "${st.colorArgb},${st.strokeWidthNorm},${st.isEraser},${st.toolType.name}@$pts"
                }
                sb.append("SNAP|")
                    .append(esc(s.id)).append('|')
                    .append(s.timestampMs).append('|')
                    .append(esc(s.label)).append('|')
                    .append(s.isAutoSave).append('|')
                    .append(s.pageIndex).append('|')
                    .append(vis).append('|')
                    .append(ord).append('|')
                    .append(strokes).append('\n')
            }
            return sb.toString()
        }

        fun decodeSnapshots(raw: String): List<DocumentVersionSnapshot> {
            val lines = raw.lines()
            if (lines.isEmpty() || lines[0].trim() != HEADER) return emptyList()
            val out = ArrayList<DocumentVersionSnapshot>()
            for (line in lines.drop(1)) {
                if (!line.startsWith("SNAP|")) continue
                val parts = line.split('|')
                if (parts.size < 9) continue
                val vis = parts[6].split(',').mapNotNull { it.trim().toIntOrNull() }.toCollection(LinkedHashSet())
                val ord = parts[7].split(',').mapNotNull { it.trim().toIntOrNull() }
                val strokesRaw = parts.drop(8).joinToString("|")
                val strokes = if (strokesRaw.isBlank()) emptyList() else strokesRaw.split(';').mapNotNull { chunk ->
                    val at = chunk.indexOf('@')
                    if (at < 0) return@mapNotNull null
                    val meta = chunk.substring(0, at).split(',')
                    if (meta.size < 4) return@mapNotNull null
                    val ptsStr = chunk.substring(at + 1)
                    val pts = if (ptsStr.isBlank()) emptyList() else ptsStr.split('+').mapNotNull { pair ->
                        val xy = pair.split(':')
                        if (xy.size != 2) null else {
                            val x = xy[0].toFloatOrNull()
                            val y = xy[1].toFloatOrNull()
                            if (x != null && y != null) x to y else null
                        }
                    }
                    if (pts.isEmpty()) return@mapNotNull null
                    AnnotationStroke(
                        points = pts,
                        colorArgb = meta[0].toIntOrNull() ?: 0xFFEF4444.toInt(),
                        strokeWidthNorm = meta[1].toFloatOrNull() ?: 0.005f,
                        isEraser = meta[2].toBooleanStrictOrNull() ?: false,
                        toolType = AnnotationToolType.fromName(meta[3])
                    )
                }
                out.add(
                    DocumentVersionSnapshot(
                        id = unesc(parts[1]),
                        timestampMs = parts[2].toLongOrNull() ?: 0L,
                        label = unesc(parts[3]),
                        isAutoSave = parts[4].toBooleanStrictOrNull() ?: false,
                        pageIndex = parts[5].toIntOrNull() ?: 0,
                        annotations = strokes,
                        visibleLayerIds = vis,
                        layerOrder = ord
                    )
                )
            }
            return out
        }
    }
}
