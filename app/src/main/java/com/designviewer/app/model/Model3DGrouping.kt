package com.designviewer.app.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class Arch3DCategory {
    WALLS,
    SLABS_FLOORS,
    ROOFS,
    WINDOWS_GLASS,
    DOORS,
    STAIRS_RAILINGS,
    STRUCTURE,
    SITE_TERRAIN,
    OBJECTS_DETAILS
}

data class Model3DCategoryGroup(
    val category: Arch3DCategory,
    val parts: List<MeshPart>,
    val partIds: Set<Int>,
    val swatchRgba: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Model3DCategoryGroup) return false
        return category == other.category &&
            parts == other.parts &&
            partIds == other.partIds &&
            swatchRgba.contentEquals(other.swatchRgba)
    }

    override fun hashCode(): Int {
        var result = category.hashCode()
        result = 31 * result + parts.hashCode()
        result = 31 * result + partIds.hashCode()
        return result
    }
}

/**
 * Pure-Kotlin BIM classification, material/texture name recovery, auto-naming,
 * and automatic fragment consolidation (for Archicad DAE exports with hundreds/thousands
 * of unnamed `Material_#` surfaces).
 */
object Model3DGrouping {

    private val GENERIC_EXACT = setOf(
        "visualscenenode",
        "visual_scene",
        "visualscene",
        "scene",
        "rootnode",
        "root",
        "archicad",
        "model",
        "default",
        "untitled",
        "node",
        "group",
        "material",
        "mat",
        "surface",
        "layer",
        "element",
        "part",
        "mesh",
        "geom",
        "geometry",
        "poly",
        "id",
        "color",
        "texture"
    )

    private val GENERIC_NUMBERED_REGEX = Regex(
        "^(visualscenenode|visual_scene|scene|rootnode|node|geom|geometry|mesh|poly|surface|material|mat|m|layer|element|part|group|color|id)[-_:.\\s#]?\\d+(?:[-_.]\\d+)*$"
    )

    private val GENERIC_PREFIX_REGEX = Regex(
        "^(material|mat|surface|mesh|geom|node|id)[-_:\\s]+\\d+$"
    )

    fun isGenericPartName(raw: String): Boolean {
        val clean = raw.trim()
        if (clean.isEmpty()) return true
        val low = clean.lowercase(Locale.US)
        if (low in GENERIC_EXACT) return true
        if (GENERIC_NUMBERED_REGEX.matches(low) || GENERIC_PREFIX_REGEX.matches(low)) return true
        // Reject bare short codes or purely numeric names
        if (low.all { it.isDigit() || it == '_' || it == '-' || it == '.' || it == '#' }) return true
        return false
    }

    fun cleanTextureOrMaterialName(raw: String): String {
        var s = raw.trim()
            .removePrefix("#")
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
        s = s.replace(Regex("\\.(jpg|jpeg|png|tif|tiff|bmp|tga|webp|gif)$", RegexOption.IGNORE_CASE), "")
        s = s.replace(Regex("(-material|_material|-effect|_effect|-fx|_fx|-mat|_mat)$", RegexOption.IGNORE_CASE), "")
        s = s.replace('_', ' ').replace('-', ' ')
        s = s.replace(Regex("\\s+"), " ").trim()
        if (s.isEmpty()) return ""
        val hasUpper = s.any { it.isUpperCase() }
        if (!hasUpper) {
            s = s.split(' ').joinToString(" ") { w ->
                w.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString() }
            }
        }
        return s
    }

    fun describeColorFinish(rgba: FloatArray): String {
        val r = rgba.getOrElse(0) { 0.8f }.coerceIn(0f, 1f)
        val g = rgba.getOrElse(1) { 0.8f }.coerceIn(0f, 1f)
        val b = rgba.getOrElse(2) { 0.8f }.coerceIn(0f, 1f)
        val a = rgba.getOrElse(3) { 1f }.coerceIn(0f, 1f)

        if (a < 0.85f) return "Glass"
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val sat = if (maxC > 0.001f) (maxC - minC) / maxC else 0f
        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b

        if (sat < 0.16f) {
            return when {
                lum >= 0.86f -> "White Finish"
                lum >= 0.66f -> "Light Concrete"
                lum >= 0.36f -> "Concrete"
                else -> "Dark Slate"
            }
        }
        // Bluish glazed/tinted surface
        if (b > r + 0.14f && b >= g) return "Glass"
        // Greens (landscape, trees, grass)
        if (g > r + 0.07f && g > b + 0.05f) return "Foliage"
        // Reds / warm terracotta roofs & brick
        if (r > g + 0.18f && r > b + 0.18f) return "Terracotta"
        // Warm yellows / browns -> Timber vs Warm Finish
        if (r > b + 0.10f && g >= b) {
            return if (lum < 0.62f) "Timber" else "Warm Finish"
        }
        return "Metal Accent"
    }

    fun classifyByName(name: String): Arch3DCategory? {
        val low = name.lowercase(Locale.US)
        if (low.isBlank() || isGenericPartName(name)) return null
        return when {
            listOf("glass", "glas", "glaz", "window", "raam", "curtain", "mullion", "skylight", "sill", "kozijn").any { it in low } ->
                Arch3DCategory.WINDOWS_GLASS
            listOf("door", "deur", "poort", "gate", "shutter").any { it in low } ->
                Arch3DCategory.DOORS
            listOf("stair", "trap", "riser", "tread", "railing", "balustrade", "handrail", "ramp", "leuning").any { it in low } ->
                Arch3DCategory.STAIRS_RAILINGS
            listOf("roof", "dak", "gable", "ridge", "gutter", "fascia", "shingle", "pantile", "terracotta").any { it in low } ->
                Arch3DCategory.ROOFS
            listOf("slab", "floor", "vloer", "ceiling", "plafond", "deck", "screed", "terrace", "pavement").any { it in low } ->
                Arch3DCategory.SLABS_FLOORS
            listOf("wall", "wand", "muur", "brick", "baksteen", "masonry", "cladding", "gevel", "facade", "partition", "stucco", "plaster", "pleister").any { it in low } ->
                Arch3DCategory.WALLS
            listOf("column", "kolom", "beam", "balk", "pillar", "steel", "staal", "truss", "foundation", "fundering", "footing", "girder", "concrete", "beton").any { it in low } ->
                Arch3DCategory.STRUCTURE
            listOf("site", "terrain", "ground", "maaiveld", "grass", "gras", "tree", "boom", "foliage", "road", "weg", "street", "water", "soil", "earth", "landscape", "topo", "mesh_site").any { it in low } ->
                Arch3DCategory.SITE_TERRAIN
            listOf("object", "furniture", "meubel", "chair", "table", "cabinet", "lamp", "light", "sink", "kitchen", "bed", "sofa", "equip", "sanitary", "wood", "timber", "oak", "hout").any { it in low } ->
                Arch3DCategory.OBJECTS_DETAILS
            else -> null
        }
    }

    fun classifyPartGeometry(
        positions: FloatArray,
        normals: FloatArray,
        rgba: FloatArray,
        modelMinY: Float,
        modelMaxY: Float,
        modelMaxHorizSpan: Float
    ): Arch3DCategory {
        val alpha = rgba.getOrElse(3) { 1f }
        val r = rgba.getOrElse(0) { 0.8f }
        val g = rgba.getOrElse(1) { 0.8f }
        val b = rgba.getOrElse(2) { 0.8f }

        if (alpha < 0.85f) return Arch3DCategory.WINDOWS_GLASS
        if (b > r + 0.16f && b > g + 0.04f) return Arch3DCategory.WINDOWS_GLASS

        var minX = Float.POSITIVE_INFINITY; var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
        var i = 0
        while (i + 2 < positions.size) {
            val x = positions[i]; val y = positions[i + 1]; val z = positions[i + 2]
            if (x.isFinite() && y.isFinite() && z.isFinite()) {
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
            }
            i += 3
        }
        val dx = (maxX - minX).coerceAtLeast(0f)
        val dy = (maxY - minY).coerceAtLeast(0f)
        val dz = (maxZ - minZ).coerceAtLeast(0f)
        val modelH = (modelMaxY - modelMinY).coerceAtLeast(0.01f)
        val midYFrac = ((minY + maxY) * 0.5f - modelMinY) / modelH

        // Sample normal orientation across triangles
        var horizCount = 0
        var slopedCount = 0
        var vertCount = 0
        var triIdx = 0
        val step = max(1, (normals.size / 9) / 240) * 9
        while (triIdx + 2 < normals.size) {
            val ny = abs(normals[triIdx + 1])
            when {
                ny >= 0.88f -> horizCount++
                ny >= 0.25f -> slopedCount++
                else -> vertCount++
            }
            triIdx += step
        }
        val total = max(1, horizCount + slopedCount + vertCount)
        val horizFrac = horizCount.toFloat() / total
        val slopedFrac = slopedCount.toFloat() / total
        val vertFrac = vertCount.toFloat() / total
        val horizExtent = max(dx, dz)

        // Green outdoor material near base or wide extent -> Site
        if (g > r + 0.08f && g > b + 0.06f && (horizFrac > 0.45f || midYFrac < 0.25f)) {
            return Arch3DCategory.SITE_TERRAIN
        }

        // Large flat ground sheet or low wide mesh -> Site vs Slabs
        if (horizExtent > modelMaxHorizSpan * 0.65f && dy <= modelH * 0.18f && midYFrac < 0.15f) {
            return if (horizExtent > modelMaxHorizSpan * 0.85f) Arch3DCategory.SITE_TERRAIN else Arch3DCategory.SLABS_FLOORS
        }

        // Sloped top surfaces or terracotta top meshes -> Roofs
        if ((slopedFrac > 0.35f && midYFrac > 0.42f) || (r > g + 0.18f && r > b + 0.18f && midYFrac > 0.45f)) {
            return Arch3DCategory.ROOFS
        }

        // Predominantly horizontal thin plate -> Slabs & Floors (or flat top Roof)
        if (horizFrac >= 0.58f && horizExtent >= dy * 1.8f) {
            return if (midYFrac > 0.78f) Arch3DCategory.ROOFS else Arch3DCategory.SLABS_FLOORS
        }

        // Vertical planar faces -> Walls (tall/wide) vs Structure (slender vertical columns) vs Objects
        if (vertFrac >= 0.45f && dy >= 0.8f) {
            val minHoriz = min(dx, dz)
            return if (minHoriz < 0.65f && horizExtent < 0.85f && dy > horizExtent * 2.2f) {
                Arch3DCategory.STRUCTURE
            } else {
                Arch3DCategory.WALLS
            }
        }

        return if (max(dx, max(dy, dz)) < 1.2f) Arch3DCategory.OBJECTS_DETAILS else Arch3DCategory.STRUCTURE
    }

    fun classifyPart(
        part: MeshPart,
        modelMinY: Float,
        modelMaxY: Float,
        modelMaxHorizSpan: Float
    ): Arch3DCategory {
        return classifyByName(part.name)
            ?: classifyPartGeometry(
                positions = part.positions,
                normals = part.normals,
                rgba = part.colorRgba,
                modelMinY = modelMinY,
                modelMaxY = modelMaxY,
                modelMaxHorizSpan = modelMaxHorizSpan
            )
    }

    fun autoNameGenericPart(category: Arch3DCategory, rgba: FloatArray): String {
        val catPrefix = when (category) {
            Arch3DCategory.WALLS -> "Walls"
            Arch3DCategory.SLABS_FLOORS -> "Slabs"
            Arch3DCategory.ROOFS -> "Roofs"
            Arch3DCategory.WINDOWS_GLASS -> "Windows"
            Arch3DCategory.DOORS -> "Doors"
            Arch3DCategory.STAIRS_RAILINGS -> "Stairs"
            Arch3DCategory.STRUCTURE -> "Structure"
            Arch3DCategory.SITE_TERRAIN -> "Site"
            Arch3DCategory.OBJECTS_DETAILS -> "Details"
        }
        val finish = describeColorFinish(rgba)
        return if (category == Arch3DCategory.WINDOWS_GLASS && finish == "Glass") {
            "Windows · Glass"
        } else {
            "$catPrefix · $finish"
        }
    }

    fun quantizeColorKey(rgba: FloatArray): String {
        val r = (rgba.getOrElse(0) { 0.8f }.coerceIn(0f, 1f) * 20f).roundToInt()
        val g = (rgba.getOrElse(1) { 0.8f }.coerceIn(0f, 1f) * 20f).roundToInt()
        val b = (rgba.getOrElse(2) { 0.8f }.coerceIn(0f, 1f) * 20f).roundToInt()
        val a = (rgba.getOrElse(3) { 1f }.coerceIn(0f, 1f) * 10f).roundToInt()
        return "$r:$g:$b:$a"
    }

    /**
     * When an export fragments into > [threshold] tiny/repeated parts (e.g. 1,846 unnamed
     * `Material_#` surfaces), renames generic parts from geometry + finish and merges
     * fragments sharing the same resolved name and color bucket while keeping exact vertex geometry.
     */
    fun consolidatePartsIfFragmented(
        rawParts: List<MeshPart>,
        threshold: Int = 48
    ): List<MeshPart> {
        if (rawParts.size <= threshold) return rawParts

        var minX = Float.POSITIVE_INFINITY; var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY; var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY; var maxZ = Float.NEGATIVE_INFINITY
        for (p in rawParts) {
            val pos = p.positions
            var i = 0
            while (i + 2 < pos.size) {
                val x = pos[i]; val y = pos[i + 1]; val z = pos[i + 2]
                if (x.isFinite() && y.isFinite() && z.isFinite()) {
                    if (x < minX) minX = x; if (x > maxX) maxX = x
                    if (y < minY) minY = y; if (y > maxY) maxY = y
                    if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
                }
                i += 3
            }
        }
        val mMinY = if (minY.isFinite()) minY else 0f
        val mMaxY = if (maxY.isFinite()) maxY else 1f
        val maxHorizSpan = if (minX.isFinite() && minZ.isFinite()) max(maxX - minX, maxZ - minZ).coerceAtLeast(1f) else 10f

        data class Bucket(
            val displayName: String,
            val category: Arch3DCategory,
            val rgba: FloatArray,
            val parts: MutableList<MeshPart> = ArrayList()
        )

        val buckets = LinkedHashMap<String, Bucket>()
        for (part in rawParts) {
            val cat = classifyPart(part, mMinY, mMaxY, maxHorizSpan)
            val cleanName = if (isGenericPartName(part.name)) {
                autoNameGenericPart(cat, part.colorRgba)
            } else {
                cleanTextureOrMaterialName(part.name).ifBlank { autoNameGenericPart(cat, part.colorRgba) }
            }
            val key = "${cleanName.lowercase(Locale.US)}|${quantizeColorKey(part.colorRgba)}"
            val bucket = buckets.getOrPut(key) {
                Bucket(
                    displayName = cleanName,
                    category = cat,
                    rgba = part.colorRgba.copyOf()
                )
            }
            bucket.parts.add(part)
        }

        val sortedBuckets = buckets.values.sortedWith(
            compareBy<Bucket> { it.category.ordinal }
                .thenByDescending { b -> b.parts.sumOf { it.triangleCount } }
        )

        return sortedBuckets.mapIndexed { newId, bucket ->
            if (bucket.parts.size == 1) {
                bucket.parts[0].copy(id = newId, name = bucket.displayName)
            } else {
                var totalPos = 0
                var totalNorm = 0
                var totalTris = 0
                for (p in bucket.parts) {
                    totalPos += p.positions.size
                    totalNorm += p.normals.size
                    totalTris += p.triangleCount
                }
                val mergedPos = FloatArray(totalPos)
                val mergedNorm = FloatArray(totalNorm)
                var posOff = 0
                var normOff = 0
                for (p in bucket.parts) {
                    p.positions.copyInto(mergedPos, posOff)
                    posOff += p.positions.size
                    p.normals.copyInto(mergedNorm, normOff)
                    normOff += p.normals.size
                }
                MeshPart(
                    id = newId,
                    name = bucket.displayName,
                    positions = mergedPos,
                    normals = mergedNorm,
                    colorRgba = bucket.rgba,
                    triangleCount = totalTris
                )
            }
        }
    }

    fun buildCategoryGroups(document: Model3DDocument): List<Model3DCategoryGroup> {
        if (document.parts.isEmpty()) return emptyList()
        val mMinY = document.boundsMin[1]
        val mMaxY = document.boundsMax[1]
        val maxHoriz = max(document.spanX, document.spanZ).coerceAtLeast(1f)

        val grouped = LinkedHashMap<Arch3DCategory, MutableList<MeshPart>>()
        for (part in document.parts) {
            val cat = classifyPart(part, mMinY, mMaxY, maxHoriz)
            grouped.getOrPut(cat) { ArrayList() }.add(part)
        }

        return Arch3DCategory.entries.mapNotNull { cat ->
            val list = grouped[cat] ?: return@mapNotNull null
            val dominant = list.maxByOrNull { it.triangleCount } ?: list.first()
            Model3DCategoryGroup(
                category = cat,
                parts = list,
                partIds = list.map { it.id }.toSet(),
                swatchRgba = dominant.colorRgba.copyOf()
            )
        }
    }
}
