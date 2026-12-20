package com.designviewer.app.model

enum class Render3DMode {
    SHADED,
    CLAY,
    WIREFRAME
}

enum class Camera3DPreset {
    ISO,
    TOP,
    FRONT,
    SIDE
}

enum class Projection3DMode {
    PERSPECTIVE,
    ORTHOGRAPHIC
}

enum class Lighting3DPreset {
    STUDIO,
    DAYLIGHT,
    WARM,
    HIGH_CONTRAST;

    fun next(): Lighting3DPreset = entries[(ordinal + 1) % entries.size]
}

object Model3DCameraMath {
    fun computeClipPlanes(radius: Float, distanceFactor: Float): Pair<Float, Float> {
        val r = radius.coerceAtLeast(0.01f)
        val dist = r * distanceFactor.coerceIn(0.4f, 12f)
        val near = (dist - r * 2.6f).coerceAtLeast(r * 0.01f)
        val far = (dist + r * 6.5f).coerceAtLeast(near + r * 4f)
        return near to far
    }

    fun computeOrthoHalfExtents(radius: Float, distanceFactor: Float, aspect: Float): Pair<Float, Float> {
        val r = radius.coerceAtLeast(0.01f)
        val halfH = (r * distanceFactor.coerceIn(0.4f, 12f) * 0.383864f).coerceAtLeast(0.005f)
        val halfW = halfH * aspect.coerceAtLeast(0.1f)
        return halfW to halfH
    }
}

/**
 * Triangle mesh part inside a 3D model (e.g., Archicad Slab, Wall, Roof, or glTF primitive).
 * [positions] and [normals] hold tightly packed `(x, y, z)` vertex triplets (`triangleCount * 9` floats).
 */
data class MeshPart(
    val id: Int,
    val name: String,
    val positions: FloatArray,
    val normals: FloatArray,
    val colorRgba: FloatArray,
    val triangleCount: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MeshPart) return false
        return id == other.id &&
            name == other.name &&
            triangleCount == other.triangleCount &&
            positions.contentEquals(other.positions) &&
            normals.contentEquals(other.normals) &&
            colorRgba.contentEquals(other.colorRgba)
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + name.hashCode()
        result = 31 * result + triangleCount
        result = 31 * result + positions.contentHashCode()
        result = 31 * result + normals.contentHashCode()
        result = 31 * result + colorRgba.contentHashCode()
        return result
    }
}

data class Model3DDocument(
    val title: String?,
    val sourceFormatLabel: String,
    val parts: List<MeshPart>,
    val totalVertices: Int,
    val totalTriangles: Int,
    val boundsMin: FloatArray,
    val boundsMax: FloatArray,
    val center: FloatArray,
    val radius: Float,
    val fileSizeBytes: Long,
    val embeddedPreviewBytes: ByteArray? = null,
    val isNativeProjectPreviewOnly: Boolean = false,
    val metadataNotes: List<Pair<String, String>> = emptyList()
) {
    val spanX: Float get() = (boundsMax[0] - boundsMin[0]).coerceAtLeast(0f)
    val spanY: Float get() = (boundsMax[1] - boundsMin[1]).coerceAtLeast(0f)
    val spanZ: Float get() = (boundsMax[2] - boundsMin[2]).coerceAtLeast(0f)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Model3DDocument) return false
        return title == other.title &&
            sourceFormatLabel == other.sourceFormatLabel &&
            parts == other.parts &&
            totalVertices == other.totalVertices &&
            totalTriangles == other.totalTriangles &&
            radius == other.radius &&
            fileSizeBytes == other.fileSizeBytes &&
            isNativeProjectPreviewOnly == other.isNativeProjectPreviewOnly &&
            metadataNotes == other.metadataNotes &&
            boundsMin.contentEquals(other.boundsMin) &&
            boundsMax.contentEquals(other.boundsMax) &&
            center.contentEquals(other.center) &&
            ((embeddedPreviewBytes == null && other.embeddedPreviewBytes == null) ||
                (embeddedPreviewBytes != null && other.embeddedPreviewBytes != null &&
                    embeddedPreviewBytes.contentEquals(other.embeddedPreviewBytes)))
    }

    override fun hashCode(): Int {
        var result = title?.hashCode() ?: 0
        result = 31 * result + sourceFormatLabel.hashCode()
        result = 31 * result + parts.hashCode()
        result = 31 * result + totalVertices
        result = 31 * result + totalTriangles
        result = 31 * result + radius.hashCode()
        result = 31 * result + fileSizeBytes.hashCode()
        return result
    }
}
