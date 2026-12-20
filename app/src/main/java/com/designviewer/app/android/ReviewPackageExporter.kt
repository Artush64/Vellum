package com.designviewer.app.android

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ReviewPackImportResult(
    val success: Boolean,
    val workspaceName: String = "",
    val importedBundles: Int = 0,
    val missingDocuments: List<WorkspaceDocumentRef> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Pure-Kotlin portable `.zip` Review Pack exporter and corrupt-safe importer (DV-08).
 * Bundles project manifest, `.dvproj` structured review data, `.dvann` S Pen markups,
 * and SHA-256 entry verification — never overwriting local files if zip is truncated or invalid.
 */
object ReviewPackageExporter {

    private const val MANIFEST_HEADER = "DVPACK1"
    private const val MAX_COMPRESSED_BYTES = 16 * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 8 * 1024 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 32L * 1024 * 1024
    private const val MAX_ENTRY_COUNT = 512
    private const val SIZE_LIMIT_ERROR = "Review package exceeds size limit"

    private class PackageLimitExceededException : Exception()

    fun buildZipBytes(
        workspace: ProjectWorkspace,
        projectDataStore: ProjectDataStore,
        annotationStore: AnnotationStore,
        maxPagesPerDoc: Int = 32
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        val manifestLines = mutableListOf(
            MANIFEST_HEADER,
            "WS|${workspace.id}|${workspace.name}|${workspace.notes}"
        )

        ZipOutputStream(baos).use { zip ->
            val wsBytes = ProjectWorkspaceStore.serialize(workspace).toByteArray(Charsets.UTF_8)
            addZipEntry(zip, "workspace.dvws", wsBytes, manifestLines)

            for (doc in workspace.documents) {
                val bundle = projectDataStore.load(doc.docId)
                val projBytes = ProjectDataStore.serialize(bundle).toByteArray(Charsets.UTF_8)
                addZipEntry(zip, "project_data/${doc.docId}.dvproj", projBytes, manifestLines)

                for (p in 0 until maxPagesPerDoc) {
                    val strokes = annotationStore.loadForDocument(doc.docId, doc.fileName, p)
                    if (strokes.isNotEmpty()) {
                        val annBytes = AnnotationStore.serialize(strokes).toByteArray(Charsets.UTF_8)
                        addZipEntry(zip, "annotations/${doc.docId}_p$p.dvann", annBytes, manifestLines)
                    }
                }
            }

            val manBytes = manifestLines.joinToString("\n").toByteArray(Charsets.UTF_8)
            zip.putNextEntry(ZipEntry("manifest.dvpack"))
            zip.write(manBytes)
            zip.closeEntry()
        }
        return baos.toByteArray()
    }

    /**
     * Validates entire zip in memory before writing a single byte to local stores.
     * Rejects corrupt zips, missing manifest, or SHA-256 entry mismatches safely.
     */
    fun importZipBytesSafe(
        zipBytes: ByteArray,
        workspaceStore: ProjectWorkspaceStore,
        projectDataStore: ProjectDataStore,
        annotationStore: AnnotationStore,
        knownDocIds: Set<String> = emptySet()
    ): ReviewPackImportResult {
        if (zipBytes.size > MAX_COMPRESSED_BYTES) {
            return ReviewPackImportResult(false, errorMessage = SIZE_LIMIT_ERROR)
        }

        val entries = linkedMapOf<String, ByteArray>()
        var totalUncompressedBytes = 0L
        var entryCount = 0
        val readFailure = runCatching {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryCount++
                    if (entryCount > MAX_ENTRY_COUNT || entries.containsKey(entry.name) ||
                        entry.name.contains("..") || entry.name.contains('\\') || entry.name.startsWith("/")
                    ) {
                        throw IllegalArgumentException("Invalid review package entries")
                    }
                    if (!entry.isDirectory) {
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val r = zis.read(buf)
                            if (r < 0) break
                            if (r == 0) continue
                            if (out.size().toLong() + r > MAX_ENTRY_BYTES ||
                                totalUncompressedBytes + r > MAX_TOTAL_UNCOMPRESSED_BYTES
                            ) {
                                throw PackageLimitExceededException()
                            }
                            out.write(buf, 0, r)
                            totalUncompressedBytes += r
                        }
                        entries[entry.name] = out.toByteArray()
                    }
                    zis.closeEntry()
                }
            }
        }.exceptionOrNull()

        if (readFailure != null) {
            val error = if (readFailure is PackageLimitExceededException) {
                SIZE_LIMIT_ERROR
            } else {
                "Corrupt or unreadable zip package"
            }
            return ReviewPackImportResult(false, errorMessage = error)
        }
        if (entries.isEmpty()) {
            return ReviewPackImportResult(false, errorMessage = "Corrupt or unreadable zip package")
        }

        val manifestRaw = entries["manifest.dvpack"]?.toString(Charsets.UTF_8)
            ?: return ReviewPackImportResult(false, errorMessage = "Missing manifest.dvpack")
        val manLines = manifestRaw.lineSequence().filter { it.isNotBlank() }.toList()
        if (manLines.isEmpty() || manLines.first() != MANIFEST_HEADER) {
            return ReviewPackImportResult(false, errorMessage = "Invalid manifest header")
        }

        // Verify SHA-256 digest for every listed entry before committing, and reject any unhashed entries
        val hashedEntries = HashSet<String>()
        for (line in manLines) {
            if (!line.startsWith("HASH|")) continue
            val cols = line.split('|')
            if (cols.size != 3) return ReviewPackImportResult(false, errorMessage = "Malformed manifest entry")
            val entryName = cols[1]
            val expectedHash = cols[2]
            val payload = entries[entryName]
                ?: return ReviewPackImportResult(false, errorMessage = "Incomplete zip: missing $entryName")
            if (sha256Hex(payload) != expectedHash) {
                return ReviewPackImportResult(false, errorMessage = "Checksum mismatch on $entryName")
            }
            hashedEntries.add(entryName)
        }
        for (entryName in entries.keys) {
            if (entryName != "manifest.dvpack" && entryName !in hashedEntries) {
                return ReviewPackImportResult(false, errorMessage = "Manifest missing checksum for $entryName")
            }
        }

        val wsRaw = entries["workspace.dvws"]?.toString(Charsets.UTF_8)
            ?: return ReviewPackImportResult(false, errorMessage = "Missing workspace.dvws")
        val ws = ProjectWorkspaceStore.deserialize(wsRaw)
            ?: return ReviewPackImportResult(false, errorMessage = "Invalid workspace descriptor")

        // Atomic commit after full validation succeeds
        workspaceStore.saveWorkspace(ws)

        var bundlesCount = 0
        for ((name, bytes) in entries) {
            when {
                name.startsWith("project_data/") && name.endsWith(".dvproj") -> {
                    val docId = name.removePrefix("project_data/").removeSuffix(".dvproj")
                    val bundle = ProjectDataStore.deserialize(docId, bytes.toString(Charsets.UTF_8))
                    projectDataStore.save(bundle)
                    bundlesCount++
                }
                name.startsWith("annotations/") && name.endsWith(".dvann") -> {
                    val stem = name.removePrefix("annotations/").removeSuffix(".dvann")
                    val splitIdx = stem.lastIndexOf("_p")
                    if (splitIdx > 0) {
                        val docId = stem.substring(0, splitIdx)
                        val pageIdx = stem.substring(splitIdx + 2).toIntOrNull() ?: 0
                        val strokes = AnnotationStore.deserialize(bytes.toString(Charsets.UTF_8))
                        if (strokes.isNotEmpty()) {
                            annotationStore.saveForDocument(docId, pageIdx, strokes)
                        }
                    }
                }
            }
        }

        val missing = ws.documents.filter { it.docId !in knownDocIds }
        return ReviewPackImportResult(
            success = true,
            workspaceName = ws.name,
            importedBundles = bundlesCount,
            missingDocuments = missing
        )
    }

    fun exportToUri(
        context: Context,
        destUri: Uri,
        workspace: ProjectWorkspace,
        projectDataStore: ProjectDataStore,
        annotationStore: AnnotationStore
    ): ExportResult {
        return try {
            val bytes = buildZipBytes(workspace, projectDataStore, annotationStore)
            context.contentResolver.openOutputStream(destUri)?.use { it.write(bytes) }
                ?: return ExportResult(false, "", "Unable to open destination URI")
            ExportResult(true, "${workspace.name}.zip")
        } catch (t: Throwable) {
            ExportResult(false, "", t.message ?: "Export failed")
        }
    }

    fun importFromUri(
        context: Context,
        srcUri: Uri,
        workspaceStore: ProjectWorkspaceStore,
        projectDataStore: ProjectDataStore,
        annotationStore: AnnotationStore,
        knownDocIds: Set<String>
    ): ReviewPackImportResult {
        val bytes = try {
            context.contentResolver.openInputStream(srcUri)?.use(::readBoundedZip)
                ?: return ReviewPackImportResult(false, errorMessage = "Unable to read zip URI")
        } catch (_: PackageLimitExceededException) {
            return ReviewPackImportResult(false, errorMessage = SIZE_LIMIT_ERROR)
        } catch (e: Exception) {
            return ReviewPackImportResult(false, errorMessage = e.message ?: "Unable to read zip URI")
        }
        return importZipBytesSafe(bytes, workspaceStore, projectDataStore, annotationStore, knownDocIds)
    }

    private fun readBoundedZip(input: InputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var totalBytes = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            if (totalBytes + count > MAX_COMPRESSED_BYTES) {
                throw PackageLimitExceededException()
            }
            output.write(buffer, 0, count)
            totalBytes += count
        }
        return output.toByteArray()
    }

    private fun addZipEntry(
        zip: ZipOutputStream,
        entryName: String,
        bytes: ByteArray,
        manifestLines: MutableList<String>
    ) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(bytes)
        zip.closeEntry()
        manifestLines.add("HASH|$entryName|${sha256Hex(bytes)}")
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
