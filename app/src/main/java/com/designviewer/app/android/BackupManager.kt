package com.designviewer.app.android

import android.content.Context
import android.net.Uri
import com.designviewer.app.parser.SafeXml
import org.w3c.dom.Element
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.StringWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.XMLConstants
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

data class BackupSummary(
    val entryCount: Int,
    val sizeBytes: Long,
    val timestampMs: Long,
    val fileName: String
)

/**
 * Automated local & portable ZIP backup for annotations, review pins/measurements,
 * document version history, workspaces, and settings — compatible with any SAF cloud-synced
 * provider (Google Drive, OneDrive, Nextcloud, Downloads).
 */
object BackupManager {

    private val BACKUP_SUBDIRS = listOf(
        "annotations",
        "project_data",
        "version_history",
        "workspaces"
    )

    internal val EXCLUDED_PREF_KEYS = setOf("bridge_pin", "ai_assistant_api_key")
    private const val MAX_ENTRY_COUNT = 2048
    private const val MAX_ENTRY_BYTES = 16 * 1024 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 64L * 1024 * 1024

    fun runRollingLocalAutoBackup(context: Context, maxKeep: Int = 5): Result<BackupSummary> = runCatching {
        val backupsDir = File(context.filesDir, "auto_backups").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(backupsDir, "Vellum_AutoBackup_$stamp.zip")
        val prefsFile = File(context.applicationInfo.dataDir, "shared_prefs/designviewer_prefs.xml")
            .takeIf { it.isFile }
        val summary = FileOutputStream(outFile).use { fos ->
            writeBackupZip(context.filesDir, prefsFile, fos, outFile.name)
        }
        // Keep only the newest maxKeep snapshots
        backupsDir.listFiles { f -> f.isFile && f.name.endsWith(".zip") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(maxKeep.coerceAtLeast(1))
            ?.forEach { it.delete() }
        summary.copy(sizeBytes = outFile.length())
    }

    fun exportBackupToUri(context: Context, destUri: Uri): Result<BackupSummary> = runCatching {
        val prefsFile = File(context.applicationInfo.dataDir, "shared_prefs/designviewer_prefs.xml")
            .takeIf { it.isFile }
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            writeBackupZip(context.filesDir, prefsFile, out, "Vellum_Backup.zip")
        } ?: error("Cannot open destination URI for backup")
    }

    fun restoreBackupFromUri(context: Context, srcUri: Uri): Result<Int> = runCatching {
        context.contentResolver.openInputStream(srcUri)?.use { input ->
            val outcome = restoreBackupFromStreamInternal(context.filesDir, null, input).getOrThrow()
            var count = outcome.restoredFiles
            outcome.sanitizedPrefsBytes?.let { prefsBytes ->
                applySanitizedPrefsToSharedPreferences(context, prefsBytes)
                count++
            }
            count
        } ?: error("Cannot read selected backup file")
    }

    fun writeBackupZip(
        appRootFilesDir: File,
        prefsFile: File?,
        outStream: OutputStream,
        fileName: String = "Vellum_Backup.zip"
    ): BackupSummary {
        val nowMs = System.currentTimeMillis()
        var entryCount = 0

        ZipOutputStream(outStream).use { zos ->
            val filesToArchive = ArrayList<Pair<String, File>>()
            for (sub in BACKUP_SUBDIRS) {
                val dir = File(appRootFilesDir, sub)
                if (!dir.isDirectory) continue
                dir.walkTopDown()
                    .filter { it.isFile }
                    .forEach { file ->
                        val rel = file.relativeTo(appRootFilesDir).invariantSeparatorsPath
                        filesToArchive.add("files/$rel" to file)
                    }
            }
            if (prefsFile != null && prefsFile.isFile) {
                filesToArchive.add("prefs/designviewer_prefs.xml" to prefsFile)
            }

            val manifest = buildString {
                append("{\n")
                append("  \"format\": \"VELLUM_BACKUP_V1\",\n")
                append("  \"createdAtMs\": ").append(nowMs).append(",\n")
                append("  \"entryCount\": ").append(filesToArchive.size).append('\n')
                append("}")
            }.toByteArray(StandardCharsets.UTF_8)

            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifest)
            zos.closeEntry()

            val buffer = ByteArray(16_384)
            for ((entryName, file) in filesToArchive) {
                zos.putNextEntry(ZipEntry(entryName))
                if (entryName == "prefs/designviewer_prefs.xml") {
                    zos.write(sanitizePrefsXml(file.readBytes()))
                } else {
                    FileInputStream(file).use { fis ->
                        while (true) {
                            val n = fis.read(buffer)
                            if (n <= 0) break
                            zos.write(buffer, 0, n)
                        }
                    }
                }
                zos.closeEntry()
                entryCount++
            }
        }
        return BackupSummary(
            entryCount = entryCount,
            sizeBytes = 0L,
            timestampMs = nowMs,
            fileName = fileName
        )
    }

    private data class RestoreOutcome(
        val restoredFiles: Int,
        val sanitizedPrefsBytes: ByteArray?
    )

    fun restoreBackupFromStream(
        appRootFilesDir: File,
        prefsTarget: File?,
        inStream: InputStream
    ): Result<Int> = restoreBackupFromStreamInternal(appRootFilesDir, prefsTarget, inStream).map { outcome ->
        outcome.restoredFiles + if (prefsTarget != null && outcome.sanitizedPrefsBytes != null) 1 else 0
    }

    private fun restoreBackupFromStreamInternal(
        appRootFilesDir: File,
        prefsTarget: File?,
        inStream: InputStream
    ): Result<RestoreOutcome> = runCatching {
        val canonicalFilesRoot = appRootFilesDir.canonicalFile
        val canonicalRootPrefix = canonicalFilesRoot.path.trimEnd(File.separatorChar) + File.separator
        var hasManifest = false
        var restored = 0
        val stagedFiles = ArrayList<Pair<File, ByteArray>>()
        var stagedPrefs: ByteArray? = null
        var entryCount = 0
        var totalBytes = 0L
        val readBuf = ByteArray(16_384)

        ZipInputStream(inStream).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                entryCount++
                require(entryCount <= MAX_ENTRY_COUNT) { "Backup archive exceeds entry limit" }
                val name = entry.name
                if (!entry.isDirectory) {
                    require(!name.contains("..") && !name.contains('\\') && !name.startsWith("/")) {
                        "Unsafe zip entry path: $name"
                    }
                    val entryOut = ByteArrayOutputStream()
                    while (true) {
                        val n = zis.read(readBuf)
                        if (n < 0) break
                        if (n == 0) continue
                        totalBytes += n
                        require(entryOut.size() + n <= MAX_ENTRY_BYTES && totalBytes <= MAX_TOTAL_UNCOMPRESSED_BYTES) {
                            "Backup archive exceeds safe size limit"
                        }
                        entryOut.write(readBuf, 0, n)
                    }
                    val bytes = entryOut.toByteArray()
                    when {
                        name == "manifest.json" -> {
                            val txt = String(bytes, StandardCharsets.UTF_8)
                            require(txt.contains("VELLUM_BACKUP_V1")) { "Unrecognized backup manifest" }
                            hasManifest = true
                        }
                        name.startsWith("files/") -> {
                            val rel = name.removePrefix("files/")
                            val topDir = rel.substringBefore('/')
                            if (topDir in BACKUP_SUBDIRS) {
                                val target = File(canonicalFilesRoot, rel).canonicalFile
                                require(target.path.startsWith(canonicalRootPrefix)) { "Path traversal blocked" }
                                stagedFiles.add(target to bytes)
                            }
                        }
                        name == "prefs/designviewer_prefs.xml" -> {
                            stagedPrefs = sanitizePrefsXml(bytes)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        require(hasManifest) { "Invalid backup archive (missing VELLUM_BACKUP_V1 manifest)" }

        for ((target, bytes) in stagedFiles) {
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            restored++
        }
        val prefsBytes = stagedPrefs
        if (prefsTarget != null && prefsBytes != null) {
            prefsTarget.parentFile?.mkdirs()
            prefsTarget.writeBytes(prefsBytes)
        }
        RestoreOutcome(restoredFiles = restored, sanitizedPrefsBytes = prefsBytes)
    }

    internal fun sanitizePrefsXml(rawBytes: ByteArray): ByteArray {
        return runCatching {
            val doc = SafeXml.parse(rawBytes, namespaceAware = false)
            val root = doc.documentElement
            val children = root.childNodes
            val toRemove = ArrayList<Element>()
            for (i in 0 until children.length) {
                val el = children.item(i) as? Element ?: continue
                if (el.getAttribute("name") in EXCLUDED_PREF_KEYS) {
                    toRemove.add(el)
                }
            }
            for (el in toRemove) {
                root.removeChild(el)
            }
            if (toRemove.isEmpty()) {
                return rawBytes
            }
            val tf = TransformerFactory.newInstance().apply {
                runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            }
            val writer = StringWriter()
            tf.newTransformer().apply {
                setOutputProperty(OutputKeys.ENCODING, "UTF-8")
                setOutputProperty(OutputKeys.INDENT, "yes")
            }.transform(DOMSource(doc), StreamResult(writer))
            writer.toString().toByteArray(StandardCharsets.UTF_8)
        }.getOrElse {
            val rawText = String(rawBytes, StandardCharsets.UTF_8)
            rawText.lineSequence()
                .filterNot { line -> EXCLUDED_PREF_KEYS.any { k -> line.contains("name=\"$k\"") } }
                .joinToString("\n")
                .toByteArray(StandardCharsets.UTF_8)
        }
    }

    private fun applySanitizedPrefsToSharedPreferences(context: Context, prefsBytes: ByteArray) {
        val doc = runCatching { SafeXml.parse(prefsBytes, namespaceAware = false) }.getOrNull() ?: return
        val prefs = context.getSharedPreferences("designviewer_prefs", Context.MODE_PRIVATE)
        val editor = prefs.edit()
        val children = doc.documentElement.childNodes
        for (i in 0 until children.length) {
            val el = children.item(i) as? Element ?: continue
            val key = el.getAttribute("name")
            if (key.isBlank() || key in EXCLUDED_PREF_KEYS) continue
            when (el.tagName) {
                "string" -> editor.putString(key, el.textContent.orEmpty())
                "boolean" -> el.getAttribute("value").toBooleanStrictOrNull()?.let { editor.putBoolean(key, it) }
                "int" -> el.getAttribute("value").toIntOrNull()?.let { editor.putInt(key, it) }
                "long" -> el.getAttribute("value").toLongOrNull()?.let { editor.putLong(key, it) }
                "float" -> el.getAttribute("value").toFloatOrNull()?.let { editor.putFloat(key, it) }
            }
        }
        editor.commit()
    }

    fun suggestedBackupName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "Vellum_Backup_$stamp.zip"
    }
}
