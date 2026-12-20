package com.designviewer.app.model

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float)

data class Ray3D(val origin: Vec3, val dir: Vec3)

data class RaycastHit3D(
    val partId: Int,
    val partName: String,
    val distance: Float,
    val hitPoint: Vec3,
    val snappedVertex: Vec3,
    val triangleCount: Int
)

data class Distance3DResult(
    val totalDistance: Float,
    val deltaZ: Float,
    val horizontalDistance: Float
)

data class VboDrawRange(
    val vertexOffset: Int,
    val vertexCount: Int
)

/**
 * Pure-Kotlin 3D raycasting, vertex snapping, section-plane distance, and >65k vertex chunking math.
 */
object Model3DRaycast {

    private const val GLES2_SHORT_SAFE_VERTICES = 65532 // divisible by 3 triangles

    fun splitTriangleVertexRanges(totalVertices: Int): List<VboDrawRange> {
        if (totalVertices <= 0) return emptyList()
        if (totalVertices <= GLES2_SHORT_SAFE_VERTICES) {
            return listOf(VboDrawRange(0, totalVertices))
        }
        val chunks = mutableListOf<VboDrawRange>()
        var offset = 0
        while (offset < totalVertices) {
            val count = minOf(GLES2_SHORT_SAFE_VERTICES, totalVertices - offset)
            val aligned = (count / 3) * 3
            if (aligned > 0) {
                chunks.add(VboDrawRange(offset, aligned))
                offset += aligned
            } else {
                break
            }
        }
        return chunks
    }

    /**
     * Unprojects screen coordinates `(screenX, screenY)` through inverse View-Projection matrix `invVp`
     * into a normalized world-space [Ray3D].
     */
    fun screenPointToRay(
        screenX: Float,
        screenY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        invVp: FloatArray
    ): Ray3D? {
        if (viewportWidth <= 1f || viewportHeight <= 1f || invVp.size < 16) return null
        val ndcX = (2f * screenX / viewportWidth) - 1f
        val ndcY = 1f - (2f * screenY / viewportHeight)

        val near = unprojectPoint(ndcX, ndcY, -1f, invVp) ?: return null
        val far = unprojectPoint(ndcX, ndcY, 1f, invVp) ?: return null

        val dx = far.x - near.x
        val dy = far.y - near.y
        val dz = far.z - near.z
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 1e-6f) return null
        return Ray3D(near, Vec3(dx / len, dy / len, dz / len))
    }

    private fun unprojectPoint(x: Float, y: Float, z: Float, m: FloatArray): Vec3? {
        val rx = m[0] * x + m[4] * y + m[8] * z + m[12]
        val ry = m[1] * x + m[5] * y + m[9] * z + m[13]
        val rz = m[2] * x + m[6] * y + m[10] * z + m[14]
        val rw = m[3] * x + m[7] * y + m[11] * z + m[15]
        if (abs(rw) < 1e-6f) return null
        return Vec3(rx / rw, ry / rw, rz / rw)
    }

    /**
     * Fast ray-AABB slab intersection test; returns hit distance >= 0 or null.
     */
    fun intersectAabb(ray: Ray3D, minP: Vec3, maxP: Vec3): Float? {
        var tMin = 0f
        var tMax = Float.MAX_VALUE

        fun slab(orig: Float, dir: Float, bMin: Float, bMax: Float): Boolean {
            if (abs(dir) < 1e-7f) {
                return orig in bMin..bMax
            }
            val invD = 1f / dir
            var t0 = (bMin - orig) * invD
            var t1 = (bMax - orig) * invD
            if (t0 > t1) {
                val tmp = t0; t0 = t1; t1 = tmp
            }
            tMin = max(tMin, t0)
            tMax = min(tMax, t1)
            return tMax >= tMin
        }

        if (!slab(ray.origin.x, ray.dir.x, minP.x, maxP.x)) return null
        if (!slab(ray.origin.y, ray.dir.y, minP.y, maxP.y)) return null
        if (!slab(ray.origin.z, ray.dir.z, minP.z, maxP.z)) return null
        return tMin
    }

    /**
     * Möller–Trumbore ray-triangle intersection test returning distance along ray.
     */
    fun intersectTriangle(ray: Ray3D, v0: Vec3, v1: Vec3, v2: Vec3): Float? {
        val eps = 1e-6f
        val e1x = v1.x - v0.x
        val e1y = v1.y - v0.y
        val e1z = v1.z - v0.z
        val e2x = v2.x - v0.x
        val e2y = v2.y - v0.y
        val e2z = v2.z - v0.z

        // h = ray.dir x e2
        val hx = ray.dir.y * e2z - ray.dir.z * e2y
        val hy = ray.dir.z * e2x - ray.dir.x * e2z
        val hz = ray.dir.x * e2y - ray.dir.y * e2x
        val a = e1x * hx + e1y * hy + e1z * hz
        if (abs(a) < eps) return null

        val f = 1f / a
        val sx = ray.origin.x - v0.x
        val sy = ray.origin.y - v0.y
        val sz = ray.origin.z - v0.z
        val u = f * (sx * hx + sy * hy + sz * hz)
        if (u < 0f || u > 1f) return null

        val qx = sy * e1z - sz * e1y
        val qy = sz * e1x - sx * e1z
        val qz = sx * e1y - sy * e1x
        val v = f * (ray.dir.x * qx + ray.dir.y * qy + ray.dir.z * qz)
        if (v < 0f || u + v > 1f) return null

        val t = f * (e2x * qx + e2y * qy + e2z * qz)
        return if (t > eps) t else null
    }

    private val partAabbCache = java.util.WeakHashMap<MeshPart, FloatArray>()

    private fun getOrComputeCenteredAabb(part: MeshPart, cx: Float, cy: Float, cz: Float): FloatArray {
        synchronized(partAabbCache) {
            partAabbCache[part]?.let { return it }
        }
        val pos = part.positions
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        var i = 0
        while (i + 2 < pos.size) {
            val px = pos[i] - cx
            val py = pos[i + 1] - cy
            val pz = pos[i + 2] - cz
            if (px < minX) minX = px; if (px > maxX) maxX = px
            if (py < minY) minY = py; if (py > maxY) maxY = py
            if (pz < minZ) minZ = pz; if (pz > maxZ) maxZ = pz
            i += 3
        }
        val aabb = floatArrayOf(minX, minY, minZ, maxX, maxY, maxZ)
        synchronized(partAabbCache) {
            partAabbCache[part] = aabb
        }
        return aabb
    }

    private fun intersectTriangleScalar(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        v0x: Float, v0y: Float, v0z: Float,
        v1x: Float, v1y: Float, v1z: Float,
        v2x: Float, v2y: Float, v2z: Float
    ): Float {
        val eps = 1e-6f
        val e1x = v1x - v0x; val e1y = v1y - v0y; val e1z = v1z - v0z
        val e2x = v2x - v0x; val e2y = v2y - v0y; val e2z = v2z - v0z
        val hx = dy * e2z - dz * e2y
        val hy = dz * e2x - dx * e2z
        val hz = dx * e2y - dy * e2x
        val a = e1x * hx + e1y * hy + e1z * hz
        if (abs(a) < eps) return -1f
        val f = 1f / a
        val sx = ox - v0x; val sy = oy - v0y; val sz = oz - v0z
        val u = f * (sx * hx + sy * hy + sz * hz)
        if (u < 0f || u > 1f) return -1f
        val qx = sy * e1z - sz * e1y
        val qy = sz * e1x - sx * e1z
        val qz = sx * e1y - sy * e1x
        val v = f * (dx * qx + dy * qy + dz * qz)
        if (v < 0f || u + v > 1f) return -1f
        val t = f * (e2x * qx + e2y * qy + e2z * qz)
        return if (t > eps) t else -1f
    }

    /**
     * Raycasts visible mesh parts (centered around document center) with AABB culling
     * and optional section-plane discard (`dot(p, clipNormal) + clipOffset < 0`).
     */
    fun pickMeshPart(
        ray: Ray3D,
        document: Model3DDocument,
        visiblePartIds: Set<Int>,
        clipEnabled: Boolean = false,
        clipNormal: Vec3 = Vec3(0f, 1f, 0f),
        clipOffset: Float = 0f
    ): RaycastHit3D? {
        val cx = (document.boundsMin[0] + document.boundsMax[0]) * 0.5f
        val cy = (document.boundsMin[1] + document.boundsMax[1]) * 0.5f
        val cz = (document.boundsMin[2] + document.boundsMax[2]) * 0.5f
        val ox = ray.origin.x; val oy = ray.origin.y; val oz = ray.origin.z
        val rdx = ray.dir.x; val rdy = ray.dir.y; val rdz = ray.dir.z
        val snapMaxDist = (document.radius * 0.04f).coerceIn(0.02f, 0.35f)
        val snapMaxDistSq = snapMaxDist * snapMaxDist

        var bestHit: RaycastHit3D? = null
        var bestT = Float.MAX_VALUE

        for (part in document.parts) {
            if (part.id !in visiblePartIds) continue
            val pos = part.positions
            if (pos.size < 9) continue

            val aabb = getOrComputeCenteredAabb(part, cx, cy, cz)
            val boxT = intersectAabb(
                ray,
                Vec3(aabb[0], aabb[1], aabb[2]),
                Vec3(aabb[3], aabb[4], aabb[5])
            ) ?: continue
            if (boxT > bestT) continue

            var tIdx = 0
            while (tIdx + 8 < pos.size) {
                val v0x = pos[tIdx] - cx; val v0y = pos[tIdx + 1] - cy; val v0z = pos[tIdx + 2] - cz
                val v1x = pos[tIdx + 3] - cx; val v1y = pos[tIdx + 4] - cy; val v1z = pos[tIdx + 5] - cz
                val v2x = pos[tIdx + 6] - cx; val v2y = pos[tIdx + 7] - cy; val v2z = pos[tIdx + 8] - cz
                val t = intersectTriangleScalar(ox, oy, oz, rdx, rdy, rdz, v0x, v0y, v0z, v1x, v1y, v1z, v2x, v2y, v2z)
                if (t > 0f && t < bestT) {
                    val hpx = ox + rdx * t
                    val hpy = oy + rdy * t
                    val hpz = oz + rdz * t
                    val passesClip = !clipEnabled ||
                        (hpx * clipNormal.x + hpy * clipNormal.y + hpz * clipNormal.z + clipOffset) >= 0f
                    if (passesClip) {
                        val hp = Vec3(hpx, hpy, hpz)
                        val d0 = (v0x - hpx) * (v0x - hpx) + (v0y - hpy) * (v0y - hpy) + (v0z - hpz) * (v0z - hpz)
                        val d1 = (v1x - hpx) * (v1x - hpx) + (v1y - hpy) * (v1y - hpy) + (v1z - hpz) * (v1z - hpz)
                        val d2 = (v2x - hpx) * (v2x - hpx) + (v2y - hpy) * (v2y - hpy) + (v2z - hpz) * (v2z - hpz)
                        val snap = when {
                            d0 <= d1 && d0 <= d2 && d0 <= snapMaxDistSq -> Vec3(v0x, v0y, v0z)
                            d1 <= d0 && d1 <= d2 && d1 <= snapMaxDistSq -> Vec3(v1x, v1y, v1z)
                            d2 <= snapMaxDistSq -> Vec3(v2x, v2y, v2z)
                            else -> hp
                        }
                        bestT = t
                        bestHit = RaycastHit3D(
                            partId = part.id,
                            partName = part.name,
                            distance = t,
                            hitPoint = hp,
                            snappedVertex = snap,
                            triangleCount = part.triangleCount
                        )
                    }
                }
                tIdx += 9
            }
        }
        return bestHit
    }

    fun measureBetween(a: Vec3, b: Vec3): Distance3DResult {
        val dx = b.x - a.x
        val dy = b.y - a.y // Y-up height delta in GL space (architectural vertical axis)
        val dz = b.z - a.z
        val dist = sqrt(dx * dx + dy * dy + dz * dz)
        val horiz = hypot(dx.toDouble(), dz.toDouble()).toFloat()
        return Distance3DResult(
            totalDistance = dist,
            deltaZ = abs(dy),
            horizontalDistance = horiz
        )
    }
}
