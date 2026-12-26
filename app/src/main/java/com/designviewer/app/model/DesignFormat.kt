package com.designviewer.app.model

import java.nio.charset.StandardCharsets

enum class DesignFormat(
    val extension: String,
    val displayName: String,
    val description: String
) {
    PSD("psd", "PSD", "Adobe Photoshop Document"),
    AI("ai", "AI", "Adobe Illustrator Vector Document"),
    PDF("pdf", "PDF", "Portable Document Format"),
    INDD("indd", "INDD", "Adobe InDesign Document"),
    IDML("idml", "IDML", "InDesign Markup Language Package"),
    SVG("svg", "SVG", "Scalable Vector Graphics"),
    TIFF("tiff", "TIFF", "Tagged Image File Format"),
    JPEG("jpg", "JPG", "JPEG Image"),
    ARCHICAD_3D("obj", "3D", "Archicad / 3D Model");

    companion object {
        private val INDD_GUID = byteArrayOf(
            0x06, 0x06, 0xED.toByte(), 0xF5.toByte(),
            0xD8.toByte(), 0x1D, 0x46, 0xE5.toByte(),
            0xBD.toByte(), 0x31, 0xEF.toByte(), 0xE7.toByte(),
            0xFE.toByte(), 0x74, 0xB7.toByte(), 0x1D
        )

        fun fromExtension(fileName: String?): DesignFormat? {
            if (fileName.isNullOrBlank()) return null
            return when (val lower = fileName.substringAfterLast('.', "").lowercase()) {
                "tif", "tiff" -> TIFF
                "jpg", "jpeg" -> JPEG
                "obj", "stl", "glb", "dae", "pln", "pla" -> ARCHICAD_3D
                else -> entries.firstOrNull { it.extension == lower }
            }
        }

        fun hasJpegSignature(headerBytes: ByteArray): Boolean =
            headerBytes.size >= 3 &&
                headerBytes[0] == 0xFF.toByte() &&
                headerBytes[1] == 0xD8.toByte() &&
                headerBytes[2] == 0xFF.toByte()

        fun fromFileNameOrBytes(fileName: String?, headerBytes: ByteArray): DesignFormat? {
            val extFormat = fromExtension(fileName)
            if (hasJpegSignature(headerBytes)) {
                return JPEG
            }
            if (headerBytes.size >= 4) {
                // 8BPS -> PSD
                if (headerBytes[0] == '8'.code.toByte() &&
                    headerBytes[1] == 'B'.code.toByte() &&
                    headerBytes[2] == 'P'.code.toByte() &&
                    headerBytes[3] == 'S'.code.toByte()
                ) {
                    return PSD
                }
                // %PDF -> PDF (preserve AI when .ai extension is present, as AI is PDF-compatible)
                if (headerBytes[0] == '%'.code.toByte() &&
                    headerBytes[1] == 'P'.code.toByte() &&
                    headerBytes[2] == 'D'.code.toByte() &&
                    headerBytes[3] == 'F'.code.toByte()
                ) {
                    return if (extFormat == AI) AI else PDF
                }
                // PK\x03\x04 -> IDML (ZIP package)
                if (headerBytes[0] == 0x50.toByte() &&
                    headerBytes[1] == 0x4B.toByte() &&
                    headerBytes[2] == 0x03.toByte() &&
                    headerBytes[3] == 0x04.toByte()
                ) {
                    return IDML
                }
                // II*\0 or MM\0* -> TIFF
                val isLeTiff = headerBytes[0] == 0x49.toByte() &&
                    headerBytes[1] == 0x49.toByte() &&
                    headerBytes[2] == 0x2A.toByte() &&
                    headerBytes[3] == 0x00.toByte()
                val isBeTiff = headerBytes[0] == 0x4D.toByte() &&
                    headerBytes[1] == 0x4D.toByte() &&
                    headerBytes[2] == 0x00.toByte() &&
                    headerBytes[3] == 0x2A.toByte()
                if (isLeTiff || isBeTiff) {
                    return TIFF
                }
                // glTF -> Binary glTF 2.0 (.glb)
                if (headerBytes[0] == 'g'.code.toByte() &&
                    headerBytes[1] == 'l'.code.toByte() &&
                    headerBytes[2] == 'T'.code.toByte() &&
                    headerBytes[3] == 'F'.code.toByte()
                ) {
                    return ARCHICAD_3D
                }
            }
            if (headerBytes.size >= 16) {
                var matchesGuid = true
                for (i in 0 until 16) {
                    if (headerBytes[i] != INDD_GUID[i]) {
                        matchesGuid = false
                        break
                    }
                }
                if (matchesGuid) return INDD
            }
            if (headerBytes.isNotEmpty()) {
                val headStr = String(headerBytes, StandardCharsets.UTF_8).lowercase()
                if (headStr.contains("<collada")) {
                    return ARCHICAD_3D
                }
                if (headStr.contains("<svg")) {
                    return SVG
                }
            }
            return extFormat
        }
    }
}
