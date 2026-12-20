package com.designviewer.app.android

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.designviewer.app.model.DesignFormat
import com.designviewer.app.model.LoadedDesignDocument
import com.designviewer.app.parser.AiParser
import com.designviewer.app.parser.IdmlParser
import com.designviewer.app.parser.InddParser
import com.designviewer.app.parser.Model3DParser
import com.designviewer.app.parser.PsdParser
import com.designviewer.app.parser.SvgParser
import com.designviewer.app.parser.TiffParser
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream

object DocumentLoader {

    fun loadFromUri(context: Context, uri: Uri): LoadedDesignDocument {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val rawPath = uri.path.orEmpty()
            if (rawPath.isNotEmpty()) {
                val target = File(rawPath).canonicalFile
                val appDataDir = File(context.applicationInfo.dataDir).canonicalFile
                val appDataPrefix = appDataDir.path.trimEnd(File.separatorChar) + File.separator
                if (target == appDataDir || target.path.startsWith(appDataPrefix)) {
                    throw SecurityException("Access to private application storage is not permitted")
                }
            }
        }
        val fileName = resolveDisplayName(context, uri)
        val rawStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to read file from URI: $uri")

        BufferedInputStream(rawStream, 65_536).use { input ->
            input.mark(64)
            val header = ByteArray(32)
            val headerRead = input.read(header)
            require(headerRead > 0) { "Selected file '$fileName' is empty" }
            input.reset()

            val headerSlice = if (headerRead == header.size) header else header.copyOf(headerRead)
            val format = DesignFormat.fromFileNameOrBytes(fileName, headerSlice)
                ?: throw IllegalArgumentException(
                    "Unsupported file format for '$fileName'. Supported: .psd, .ai, .pdf, .indd, .idml, .svg, .tiff, .obj, .stl, .glb, .pln, .pla"
                )

            if (format == DesignFormat.AI || format == DesignFormat.PDF) {
                val tempFile = File.createTempFile("ai_doc_", ".pdf", context.cacheDir)
                FileOutputStream(tempFile).use { out ->
                    input.copyTo(out, bufferSize = 65_536)
                }
                val aiDoc = try {
                    AiParser.parseFile(tempFile)
                } catch (t: Throwable) {
                    tempFile.delete()
                    throw t
                }
                if (aiDoc.pdfFilePath != tempFile.absolutePath) {
                    tempFile.delete()
                }
                return LoadedDesignDocument.Ai(fileName, aiDoc, format)
            }

            val bytes = input.readBytes()
            require(bytes.isNotEmpty()) { "Selected file '$fileName' is empty" }
            return when (format) {
                DesignFormat.PSD -> LoadedDesignDocument.Psd(fileName, PsdParser.parse(bytes))
                DesignFormat.AI, DesignFormat.PDF -> error("Handled above")
                DesignFormat.INDD -> LoadedDesignDocument.Indd(fileName, InddParser.parse(bytes))
                DesignFormat.IDML -> LoadedDesignDocument.Idml(fileName, IdmlParser.parse(bytes))
                DesignFormat.SVG -> LoadedDesignDocument.Svg(fileName, SvgParser.parse(bytes))
                DesignFormat.TIFF -> LoadedDesignDocument.Tiff(fileName, TiffParser.parse(bytes))
                DesignFormat.ARCHICAD_3D -> LoadedDesignDocument.Model3D(fileName, Model3DParser.parse(fileName, bytes))
            }
        }
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "design_file"
    }
}
