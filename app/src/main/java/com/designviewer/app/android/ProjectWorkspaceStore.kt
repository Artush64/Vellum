package com.designviewer.app.android

import android.content.Context
import java.io.File

data class WorkspaceDocumentRef(
    val docId: String,
    val fileName: String,
    val uriString: String,
    val formatName: String,
    val roleLabel: String = "Primary"
)

data class ProjectWorkspace(
    val id: String,
    val name: String,
    val notes: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val documents: List<WorkspaceDocumentRef> = emptyList()
)

/**
 * Pure-Kotlin offline Project Workspace store (`DVWS1` in `filesDir/workspaces/`)
 * grouping multi-discipline drawings, revisions, and 3D models into one offline project.
 */
class ProjectWorkspaceStore private constructor(
    private val dir: File
) {
    constructor(context: Context) : this(File(context.filesDir, "workspaces").apply { mkdirs() })

    companion object {
        private const val HEADER = "DVWS1"

        fun forDirectory(rootDir: File): ProjectWorkspaceStore =
            ProjectWorkspaceStore(rootDir.apply { mkdirs() })

        fun serialize(ws: ProjectWorkspace): String {
            val sb = StringBuilder()
            sb.append(HEADER).append('\n')
            sb.append("WS|").append(esc(ws.id)).append('|')
                .append(esc(ws.name)).append('|')
                .append(esc(ws.notes)).append('|')
                .append(ws.updatedAtMs).append('\n')
            for (d in ws.documents) {
                sb.append("REF|")
                    .append(esc(d.docId)).append('|')
                    .append(esc(d.fileName)).append('|')
                    .append(esc(d.uriString)).append('|')
                    .append(esc(d.formatName)).append('|')
                    .append(esc(d.roleLabel))
                    .append('\n')
            }
            return sb.toString()
        }

        fun deserialize(raw: String): ProjectWorkspace? {
            val lines = raw.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
            if (lines.isEmpty() || lines.first() != HEADER) return null
            var ws: ProjectWorkspace? = null
            val refs = mutableListOf<WorkspaceDocumentRef>()
            for (i in 1 until lines.size) {
                val cols = lines[i].split('|')
                when (cols.firstOrNull()) {
                    "WS" -> if (cols.size >= 5) {
                        ws = ProjectWorkspace(
                            id = unesc(cols[1]),
                            name = unesc(cols[2]),
                            notes = unesc(cols[3]),
                            updatedAtMs = cols[4].toLongOrNull() ?: 0L
                        )
                    }
                    "REF" -> if (cols.size >= 6) {
                        refs.add(
                            WorkspaceDocumentRef(
                                docId = unesc(cols[1]),
                                fileName = unesc(cols[2]),
                                uriString = unesc(cols[3]),
                                formatName = unesc(cols[4]),
                                roleLabel = unesc(cols[5])
                            )
                        )
                    }
                }
            }
            return ws?.copy(documents = refs)
        }

        private fun esc(s: String): String =
            s.replace("\\", "\\\\").replace("|", "\\p").replace("\n", "\\n").replace("\r", "")

        private fun unesc(s: String): String {
            val sb = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                if (s[i] == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        '\\' -> sb.append('\\')
                        'p' -> sb.append('|')
                        'n' -> sb.append('\n')
                        else -> sb.append(s[i + 1])
                    }
                    i += 2
                } else {
                    sb.append(s[i])
                    i++
                }
            }
            return sb.toString()
        }
    }

    fun listWorkspaces(): List<ProjectWorkspace> {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".dvws") } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching { deserialize(file.readText(Charsets.UTF_8)) }.getOrNull()
        }.sortedByDescending { it.updatedAtMs }
    }

    private val ioLock = Any()

    fun saveWorkspace(ws: ProjectWorkspace) {
        synchronized(ioLock) {
            val safe = ws.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(dir, "$safe.dvws")
            runCatching {
                if (!dir.exists()) dir.mkdirs()
                val tmp = File.createTempFile("ws_", ".tmp", dir)
                try {
                    tmp.writeText(serialize(ws), Charsets.UTF_8)
                    if (file.exists()) file.delete()
                    if (!tmp.renameTo(file)) {
                        file.writeText(serialize(ws), Charsets.UTF_8)
                    }
                } finally {
                    tmp.delete()
                }
            }
        }
    }

    fun deleteWorkspace(id: String) {
        val safe = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        runCatching { File(dir, "$safe.dvws").delete() }
    }
}
