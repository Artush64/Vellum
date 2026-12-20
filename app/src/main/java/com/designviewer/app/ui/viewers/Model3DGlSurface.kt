package com.designviewer.app.ui.viewers

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.designviewer.app.model.Camera3DPreset
import com.designviewer.app.model.Lighting3DPreset
import com.designviewer.app.model.MeshPart
import com.designviewer.app.model.Model3DCameraMath
import com.designviewer.app.model.Model3DDocument
import com.designviewer.app.model.Model3DRaycast
import com.designviewer.app.model.Projection3DMode
import com.designviewer.app.model.Render3DMode
import com.designviewer.app.model.Vec3
import com.designviewer.app.model.VboDrawRange
import kotlinx.coroutines.delay
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class Camera3DTarget(
    val yawDeg: Float,
    val pitchDeg: Float,
    val distanceFactor: Float = 2.65f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val revision: Int = 0
)

class Model3DCameraState(
    var yawDeg: Float = 38f,
    var pitchDeg: Float = 26f,
    var distanceFactor: Float = 2.65f,
    var panX: Float = 0f,
    var panY: Float = 0f
) {
    fun applyPreset(preset: Camera3DPreset) {
        panX = 0f
        panY = 0f
        distanceFactor = 2.65f
        when (preset) {
            Camera3DPreset.ISO -> { yawDeg = 38f; pitchDeg = 26f }
            Camera3DPreset.TOP -> { yawDeg = 0f; pitchDeg = 86f }
            Camera3DPreset.FRONT -> { yawDeg = 0f; pitchDeg = 4f }
            Camera3DPreset.SIDE -> { yawDeg = 90f; pitchDeg = 4f }
        }
    }

    fun targetForPreset(preset: Camera3DPreset, revision: Int): Camera3DTarget {
        return when (preset) {
            Camera3DPreset.ISO -> Camera3DTarget(38f, 26f, 2.65f, 0f, 0f, revision)
            Camera3DPreset.TOP -> Camera3DTarget(0f, 86f, 2.65f, 0f, 0f, revision)
            Camera3DPreset.FRONT -> Camera3DTarget(0f, 4f, 2.65f, 0f, 0f, revision)
            Camera3DPreset.SIDE -> Camera3DTarget(90f, 4f, 2.65f, 0f, 0f, revision)
        }
    }
}

private class GlVboPart(
    val id: Int,
    val posVboId: Int,
    val normVboId: Int,
    var wireVboId: Int,
    val drawRanges: List<VboDrawRange>,
    val colorRgba: FloatArray,
    var wireVertexCount: Int,
    var centeredPos: FloatArray?
)

private class Model3DRenderer(
    private val camera: Model3DCameraState
) : GLSurfaceView.Renderer {

    @Volatile var document: Model3DDocument? = null
    @Volatile var visiblePartIds: Set<Int> = emptySet()
    @Volatile var renderMode: Render3DMode = Render3DMode.SHADED
    @Volatile var projectionMode: Projection3DMode = Projection3DMode.PERSPECTIVE
    @Volatile var lightingPreset: Lighting3DPreset = Lighting3DPreset.STUDIO
    @Volatile var showGrid: Boolean = true
    @Volatile var clearColor: Color = Color(0xFF14161A)
    @Volatile var selectedPartId: Int? = null
    @Volatile var clipEnabled: Boolean = false
    @Volatile var clipAxis: Int = 1 // 0=X, 1=Y (horizontal plan cut), 2=Z
    @Volatile var clipNormalized: Float = 0.5f // 0..1 across model span
    @Volatile var clipInvert: Boolean = false
    @Volatile var onCameraMatricesUpdated: (() -> Unit)? = null

    private var compiledDocRef: Model3DDocument? = null
    private var gpuParts: List<GlVboPart> = emptyList()
    private var gridVboId: Int = 0
    private var gridVertexCount: Int = 0

    private var program = 0
    private var hasReportedMvp = false
    private var uMvpHandle = 0
    private var uViewHandle = 0
    private var uColorHandle = 0
    private var uUnlitHandle = 0
    private var uClipEnabledHandle = 0
    private var uClipPlaneHandle = 0
    private var uHighlightHandle = 0
    private var uKeyDirHandle = 0
    private var uFillDirHandle = 0
    private var uLightTintHandle = 0
    private var uAmbientHandle = 0
    private var aPosHandle = 0
    private var aNormHandle = 0

    // Pre-allocated matrices — zero heap allocations inside onDrawFrame()
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val invVpMatrix = FloatArray(16)
    private val snapshotMvp = FloatArray(16)
    private val snapshotInvVp = FloatArray(16)
    private val matrixLock = Any()
    private var viewportW = 1
    private var viewportH = 1
    private var viewportAspect = 1.6f

    fun snapshotCameraMatrices(
        outMvp: FloatArray,
        outInvVp: FloatArray
    ): Pair<Int, Int> {
        synchronized(matrixLock) {
            snapshotMvp.copyInto(outMvp)
            snapshotInvVp.copyInto(outInvVp)
            return viewportW to viewportH
        }
    }

    fun currentClipPlane(doc: Model3DDocument?): Pair<Vec3, Float> {
        val d = doc ?: return Vec3(0f, 1f, 0f) to 0f
        val halfSpanX = ((d.boundsMax[0] - d.boundsMin[0]) * 0.5f).coerceAtLeast(0.05f)
        val halfSpanY = ((d.boundsMax[1] - d.boundsMin[1]) * 0.5f).coerceAtLeast(0.05f)
        val halfSpanZ = ((d.boundsMax[2] - d.boundsMin[2]) * 0.5f).coerceAtLeast(0.05f)
        val t = (clipNormalized.coerceIn(0f, 1f) * 2f) - 1f
        val sign = if (clipInvert) -1f else 1f
        return when (clipAxis) {
            0 -> {
                val n = Vec3(sign, 0f, 0f)
                val cutX = t * halfSpanX
                n to -(n.x * cutX)
            }
            2 -> {
                val n = Vec3(0f, 0f, sign)
                val cutZ = t * halfSpanZ
                n to -(n.z * cutZ)
            }
            else -> {
                val n = Vec3(0f, sign, 0f)
                val cutY = t * halfSpanY
                n to -(n.y * cutY)
            }
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)

        val vs = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uViewMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            varying vec3 vViewNormal;
            varying vec3 vWorldPos;
            void main() {
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
                vViewNormal = normalize((uViewMatrix * vec4(aNormal, 0.0)).xyz);
                vWorldPos = aPosition;
            }
        """.trimIndent()

        val fs = """
            precision mediump float;
            uniform vec4 uColor;
            uniform float uUnlit;
            uniform int uClipEnabled;
            uniform vec4 uClipPlane;
            uniform float uHighlight;
            uniform vec3 uKeyDir;
            uniform vec3 uFillDir;
            uniform vec3 uLightTint;
            uniform float uAmbient;
            varying vec3 vViewNormal;
            varying vec3 vWorldPos;
            void main() {
                if (uClipEnabled == 1 && (dot(vWorldPos, uClipPlane.xyz) + uClipPlane.w) < 0.0) {
                    discard;
                }
                if (uUnlit > 0.5) {
                    gl_FragColor = uColor;
                    return;
                }
                if (uClipEnabled == 1 && !gl_FrontFacing) {
                    // Architectural dark poche fill for sliced interiors
                    gl_FragColor = vec4(0.165, 0.184, 0.227, uColor.a);
                    return;
                }
                vec3 n = normalize(vViewNormal);
                if (!gl_FrontFacing) n = -n;
                vec3 keyDir = normalize(uKeyDir);
                vec3 fillDir = normalize(uFillDir);
                float key = max(dot(n, keyDir), 0.0);
                float fill = max(dot(n, fillDir), 0.0);
                float hemi = 0.5 + 0.5 * n.y;
                float shade = uAmbient + 0.14 * hemi + 0.58 * key + 0.22 * fill;
                vec3 baseRgb = clamp(uColor.rgb * uLightTint * shade, 0.0, 1.0);
                if (uHighlight > 0.5) {
                    baseRgb = mix(baseRgb, vec3(0.43, 0.62, 1.0), 0.42);
                }
                gl_FragColor = vec4(baseRgb, uColor.a);
            }
        """.trimIndent()

        val vertShader = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val fragShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        program = GLES20.glCreateProgram().let { prog ->
            GLES20.glAttachShader(prog, vertShader)
            GLES20.glAttachShader(prog, fragShader)
            GLES20.glLinkProgram(prog)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] == 0) {
                Log.e("Model3DGlSurface", "Program link failed: ${GLES20.glGetProgramInfoLog(prog)}")
                GLES20.glDeleteProgram(prog)
                0
            } else {
                prog
            }
        }
        GLES20.glDeleteShader(vertShader)
        GLES20.glDeleteShader(fragShader)
        uMvpHandle = GLES20.glGetUniformLocation(program, "uMvpMatrix")
        uViewHandle = GLES20.glGetUniformLocation(program, "uViewMatrix")
        uColorHandle = GLES20.glGetUniformLocation(program, "uColor")
        uUnlitHandle = GLES20.glGetUniformLocation(program, "uUnlit")
        uClipEnabledHandle = GLES20.glGetUniformLocation(program, "uClipEnabled")
        uClipPlaneHandle = GLES20.glGetUniformLocation(program, "uClipPlane")
        uHighlightHandle = GLES20.glGetUniformLocation(program, "uHighlight")
        uKeyDirHandle = GLES20.glGetUniformLocation(program, "uKeyDir")
        uFillDirHandle = GLES20.glGetUniformLocation(program, "uFillDir")
        uLightTintHandle = GLES20.glGetUniformLocation(program, "uLightTint")
        uAmbientHandle = GLES20.glGetUniformLocation(program, "uAmbient")
        aPosHandle = GLES20.glGetAttribLocation(program, "aPosition")
        aNormHandle = GLES20.glGetAttribLocation(program, "aNormal")

        releaseGpuBuffers()
        compiledDocRef = null
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = max(1, width)
        viewportH = max(1, height)
        GLES20.glViewport(0, 0, viewportW, viewportH)
        viewportAspect = viewportW.toFloat() / viewportH.toFloat()
        val (near, far) = Model3DCameraMath.computeClipPlanes(document?.radius ?: 10f, camera.distanceFactor)
        Matrix.perspectiveM(projMatrix, 0, 42f, viewportAspect, near, far)
    }

    override fun onDrawFrame(gl: GL10?) {
        val bg = clearColor
        GLES20.glClearColor(bg.red, bg.green, bg.blue, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val doc = document ?: return
        if (compiledDocRef !== doc) {
            rebuildVboBuffers(doc)
            compiledDocRef = doc
        }
        if (gpuParts.isEmpty() || program == 0) return

        val radius = doc.radius.coerceAtLeast(0.01f)
        val (near, far) = Model3DCameraMath.computeClipPlanes(radius, camera.distanceFactor)
        if (projectionMode == Projection3DMode.ORTHOGRAPHIC) {
            val (halfW, halfH) = Model3DCameraMath.computeOrthoHalfExtents(radius, camera.distanceFactor, viewportAspect)
            Matrix.orthoM(projMatrix, 0, -halfW, halfW, -halfH, halfH, near, far)
        } else {
            Matrix.perspectiveM(projMatrix, 0, 42f, viewportAspect, near, far)
        }

        val yawRad = Math.toRadians(camera.yawDeg.toDouble())
        val pitchRad = Math.toRadians(camera.pitchDeg.toDouble())
        val dist = radius * camera.distanceFactor

        val eyeX = (dist * cos(pitchRad) * sin(yawRad)).toFloat()
        val eyeY = (dist * sin(pitchRad)).toFloat()
        val eyeZ = (dist * cos(pitchRad) * cos(yawRad)).toFloat()

        val rightX = cos(yawRad).toFloat()
        val rightZ = -sin(yawRad).toFloat()
        val targetX = -camera.panX * radius * rightX
        val targetY = camera.panY * radius
        val targetZ = -camera.panX * radius * rightZ

        Matrix.setLookAtM(
            viewMatrix, 0,
            eyeX + targetX, eyeY + targetY, eyeZ + targetZ,
            targetX, targetY, targetZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        Matrix.invertM(invVpMatrix, 0, mvpMatrix, 0)
        var matrixChanged = !hasReportedMvp
        synchronized(matrixLock) {
            if (!matrixChanged) {
                for (k in 0 until 16) {
                    if (abs(mvpMatrix[k] - snapshotMvp[k]) > 1e-6f) {
                        matrixChanged = true
                        break
                    }
                }
            }
            if (matrixChanged) {
                mvpMatrix.copyInto(snapshotMvp)
                invVpMatrix.copyInto(snapshotInvVp)
                hasReportedMvp = true
            }
        }
        if (matrixChanged) {
            onCameraMatricesUpdated?.invoke()
        }

        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(uMvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uViewHandle, 1, false, viewMatrix, 0)
        when (lightingPreset) {
            Lighting3DPreset.STUDIO -> {
                GLES20.glUniform3f(uKeyDirHandle, 0.45f, 0.72f, 0.55f)
                GLES20.glUniform3f(uFillDirHandle, -0.60f, 0.25f, -0.35f)
                GLES20.glUniform3f(uLightTintHandle, 1.0f, 1.0f, 1.0f)
                GLES20.glUniform1f(uAmbientHandle, 0.30f)
            }
            Lighting3DPreset.DAYLIGHT -> {
                GLES20.glUniform3f(uKeyDirHandle, 0.35f, 0.88f, 0.32f)
                GLES20.glUniform3f(uFillDirHandle, -0.50f, 0.50f, -0.25f)
                GLES20.glUniform3f(uLightTintHandle, 1.0f, 0.99f, 0.94f)
                GLES20.glUniform1f(uAmbientHandle, 0.40f)
            }
            Lighting3DPreset.WARM -> {
                GLES20.glUniform3f(uKeyDirHandle, 0.70f, 0.35f, 0.62f)
                GLES20.glUniform3f(uFillDirHandle, -0.45f, 0.30f, -0.45f)
                GLES20.glUniform3f(uLightTintHandle, 1.05f, 0.92f, 0.78f)
                GLES20.glUniform1f(uAmbientHandle, 0.32f)
            }
            Lighting3DPreset.HIGH_CONTRAST -> {
                GLES20.glUniform3f(uKeyDirHandle, 0.58f, 0.75f, 0.32f)
                GLES20.glUniform3f(uFillDirHandle, -0.30f, 0.15f, -0.30f)
                GLES20.glUniform3f(uLightTintHandle, 1.04f, 1.04f, 1.08f)
                GLES20.glUniform1f(uAmbientHandle, 0.18f)
            }
        }
        GLES20.glEnableVertexAttribArray(aPosHandle)
        GLES20.glEnableVertexAttribArray(aNormHandle)

        if (clipEnabled) {
            val (clipNormal, clipOffset) = currentClipPlane(doc)
            GLES20.glDisable(GLES20.GL_CULL_FACE)
            GLES20.glUniform1i(uClipEnabledHandle, 1)
            GLES20.glUniform4f(uClipPlaneHandle, clipNormal.x, clipNormal.y, clipNormal.z, clipOffset)
        } else {
            GLES20.glUniform1i(uClipEnabledHandle, 0)
            GLES20.glUniform4f(uClipPlaneHandle, 0f, 1f, 0f, 0f)
        }

        // Ground grid (unclipped, unlit)
        if (showGrid && gridVboId != 0 && gridVertexCount > 0) {
            GLES20.glUniform1i(uClipEnabledHandle, 0)
            GLES20.glUniform1f(uUnlitHandle, 1f)
            GLES20.glUniform1f(uHighlightHandle, 0f)
            val isLight = (bg.red + bg.green + bg.blue) > 1.5f
            if (isLight) {
                GLES20.glUniform4f(uColorHandle, 0.25f, 0.28f, 0.34f, 0.28f)
            } else {
                GLES20.glUniform4f(uColorHandle, 0.55f, 0.62f, 0.72f, 0.26f)
            }
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glLineWidth(1.5f)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, gridVboId)
            GLES20.glVertexAttribPointer(aPosHandle, 3, GLES20.GL_FLOAT, false, 0, 0)
            GLES20.glVertexAttribPointer(aNormHandle, 3, GLES20.GL_FLOAT, false, 0, 0)
            GLES20.glDrawArrays(GLES20.GL_LINES, 0, gridVertexCount)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glUniform1i(uClipEnabledHandle, if (clipEnabled) 1 else 0)
        }

        val visIds = visiblePartIds
        val mode = renderMode
        val selId = selectedPartId

        for (part in gpuParts) {
            if (part.id !in visIds) continue
            GLES20.glUniform1f(uHighlightHandle, if (selId == part.id) 1f else 0f)
            when (mode) {
                Render3DMode.SHADED, Render3DMode.CLAY -> {
                    GLES20.glUniform1f(uUnlitHandle, 0f)
                    if (mode == Render3DMode.CLAY) {
                        GLES20.glUniform4f(uColorHandle, 0.91f, 0.90f, 0.88f, 1f)
                    } else {
                        val c = part.colorRgba
                        GLES20.glUniform4f(uColorHandle, c[0], c[1], c[2], c[3])
                    }
                    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, part.posVboId)
                    GLES20.glVertexAttribPointer(aPosHandle, 3, GLES20.GL_FLOAT, false, 0, 0)
                    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, part.normVboId)
                    GLES20.glVertexAttribPointer(aNormHandle, 3, GLES20.GL_FLOAT, false, 0, 0)
                    for (range in part.drawRanges) {
                        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, range.vertexOffset, range.vertexCount)
                    }
                }

                Render3DMode.WIREFRAME -> {
                    ensureWireframeVbo(part)
                    GLES20.glUniform1f(uUnlitHandle, 1f)
                    val c = part.colorRgba
                    GLES20.glUniform4f(uColorHandle, c[0], c[1], c[2], 1f)
                    GLES20.glLineWidth(1.75f)
                    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, part.wireVboId)
                    GLES20.glVertexAttribPointer(aPosHandle, 3, GLES20.GL_FLOAT, false, 0, 0)
                    GLES20.glVertexAttribPointer(aNormHandle, 3, GLES20.GL_FLOAT, false, 0, 0)
                    GLES20.glDrawArrays(GLES20.GL_LINES, 0, part.wireVertexCount)
                }
            }
        }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glDisableVertexAttribArray(aPosHandle)
        GLES20.glDisableVertexAttribArray(aNormHandle)
    }

    internal fun releaseGpuBuffers(deleteProgram: Boolean = false) {
        val ids = mutableListOf<Int>()
        for (p in gpuParts) {
            if (p.posVboId != 0) ids.add(p.posVboId)
            if (p.normVboId != 0) ids.add(p.normVboId)
            if (p.wireVboId != 0) ids.add(p.wireVboId)
        }
        if (gridVboId != 0) ids.add(gridVboId)
        if (ids.isNotEmpty()) {
            GLES20.glDeleteBuffers(ids.size, ids.toIntArray(), 0)
        }
        if (deleteProgram && program != 0) {
            GLES20.glDeleteProgram(program)
            program = 0
        }
        gpuParts = emptyList()
        compiledDocRef = null
        hasReportedMvp = false
        gridVboId = 0
        gridVertexCount = 0
    }

    private fun rebuildVboBuffers(doc: Model3DDocument) {
        releaseGpuBuffers()
        val cx = doc.center[0]
        val cy = doc.center[1]
        val cz = doc.center[2]

        gpuParts = doc.parts.map { part -> buildVboPart(part, cx, cy, cz) }

        val halfSpan = doc.radius * 1.45f
        val yFloor = doc.boundsMin[1] - cy - doc.radius * 0.01f
        val steps = 10
        val lines = FloatArray((steps + 1) * 2 * 6)
        var off = 0
        for (i in 0..steps) {
            val t = -halfSpan + (2f * halfSpan * i / steps.toFloat())
            lines[off++] = t; lines[off++] = yFloor; lines[off++] = -halfSpan
            lines[off++] = t; lines[off++] = yFloor; lines[off++] = halfSpan
            lines[off++] = -halfSpan; lines[off++] = yFloor; lines[off++] = t
            lines[off++] = halfSpan; lines[off++] = yFloor; lines[off++] = t
        }
        gridVboId = uploadVbo(toFloatBuffer(lines), lines.size * 4)
        gridVertexCount = lines.size / 3
    }

    private fun buildVboPart(part: MeshPart, cx: Float, cy: Float, cz: Float): GlVboPart {
        val srcPos = part.positions
        val centeredPos = FloatArray(srcPos.size)
        var i = 0
        while (i + 2 < srcPos.size) {
            centeredPos[i] = srcPos[i] - cx
            centeredPos[i + 1] = srcPos[i + 1] - cy
            centeredPos[i + 2] = srcPos[i + 2] - cz
            i += 3
        }

        val vertexCount = centeredPos.size / 3
        val posVbo = uploadVbo(toFloatBuffer(centeredPos), centeredPos.size * 4)
        val normVbo = uploadVbo(toFloatBuffer(part.normals), part.normals.size * 4)

        return GlVboPart(
            id = part.id,
            posVboId = posVbo,
            normVboId = normVbo,
            wireVboId = 0,
            drawRanges = Model3DRaycast.splitTriangleVertexRanges(vertexCount),
            colorRgba = part.colorRgba,
            wireVertexCount = 0,
            centeredPos = centeredPos
        )
    }

    private fun ensureWireframeVbo(part: GlVboPart) {
        if (part.wireVboId != 0) return
        val centeredPos = part.centeredPos ?: return
        val triCount = centeredPos.size / 9
        val wire = FloatArray(triCount * 18)
        var wOff = 0
        for (t in 0 until triCount) {
            val b = t * 9
            val ax = centeredPos[b]; val ay = centeredPos[b + 1]; val az = centeredPos[b + 2]
            val bx = centeredPos[b + 3]; val by = centeredPos[b + 4]; val bz = centeredPos[b + 5]
            val cxp = centeredPos[b + 6]; val cyp = centeredPos[b + 7]; val czp = centeredPos[b + 8]
            wire[wOff++] = ax; wire[wOff++] = ay; wire[wOff++] = az
            wire[wOff++] = bx; wire[wOff++] = by; wire[wOff++] = bz
            wire[wOff++] = bx; wire[wOff++] = by; wire[wOff++] = bz
            wire[wOff++] = cxp; wire[wOff++] = cyp; wire[wOff++] = czp
            wire[wOff++] = cxp; wire[wOff++] = cyp; wire[wOff++] = czp
            wire[wOff++] = ax; wire[wOff++] = ay; wire[wOff++] = az
        }
        part.wireVboId = uploadVbo(toFloatBuffer(wire), wire.size * 4)
        part.wireVertexCount = wire.size / 3
        part.centeredPos = null
    }

    private fun uploadVbo(buf: FloatBuffer, sizeBytes: Int): Int {
        val ids = IntArray(1)
        GLES20.glGenBuffers(1, ids, 0)
        val vbo = ids[0]
        if (vbo != 0) {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, sizeBytes, buf, GLES20.GL_STATIC_DRAW)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        }
        return vbo
    }

    private fun toFloatBuffer(data: FloatArray): FloatBuffer {
        return ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e("Model3DGlSurface", "Shader ($type) compile error: ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }
}

@Composable
fun Model3DGlSurface(
    document: Model3DDocument,
    cameraState: Model3DCameraState,
    visiblePartIds: Set<Int>,
    renderMode: Render3DMode,
    projectionMode: Projection3DMode = Projection3DMode.PERSPECTIVE,
    lightingPreset: Lighting3DPreset = Lighting3DPreset.STUDIO,
    showGrid: Boolean,
    backdropColor: Color,
    resetTrigger: Int,
    cameraTarget: Camera3DTarget? = null,
    selectedPartId: Int? = null,
    clipEnabled: Boolean = false,
    clipAxis: Int = 1,
    clipNormalized: Float = 0.5f,
    clipInvert: Boolean = false,
    suppressSingleTap: Boolean = false,
    onManualOrbitStart: () -> Unit = {},
    onCameraChanged: (Float, Float) -> Unit = { _, _ -> },
    onTapRay: ((com.designviewer.app.model.Ray3D) -> Unit)? = null,
    onSingleTap: () -> Unit,
    modifier: Modifier = Modifier,
    mvpMatrixOut: FloatArray? = null,
    viewportOut: ((IntSize) -> Unit)? = null
) {
    val renderer = remember { Model3DRenderer(cameraState) }
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val currentOnSingleTap by rememberUpdatedState(onSingleTap)
    val currentOnTapRay by rememberUpdatedState(onTapRay)
    val currentOnCameraChanged by rememberUpdatedState(onCameraChanged)
    val currentOnManualOrbitStart by rememberUpdatedState(onManualOrbitStart)
    val currentCameraTarget by rememberUpdatedState(cameraTarget)
    val currentSuppressSingleTap by rememberUpdatedState(suppressSingleTap)
    var lastMotionMs by remember { mutableLongStateOf(0L) }
    val flingVel = remember { floatArrayOf(0f, 0f) }
    var flingEpoch by remember { mutableIntStateOf(0) }
    var lastTapUptimeMs by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }

    // Smoothly animate camera transitions on preset/ViewCube/viewpoint changes + force immediate GL redraws
    LaunchedEffect(resetTrigger, glViewRef) {
        val view = glViewRef ?: return@LaunchedEffect
        if (resetTrigger <= 0) return@LaunchedEffect
        flingVel[0] = 0f
        flingVel[1] = 0f
        val target = currentCameraTarget ?: Camera3DTarget(38f, 26f, 2.65f, 0f, 0f, resetTrigger)
        val startYaw = cameraState.yawDeg
        val startPitch = cameraState.pitchDeg
        val startDist = cameraState.distanceFactor
        val startPanX = cameraState.panX
        val startPanY = cameraState.panY
        val deltaYaw = ((target.yawDeg - startYaw + 540f) % 360f) - 180f
        val anim = Animatable(0f)
        anim.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
        ) {
            val f = value
            cameraState.yawDeg = startYaw + deltaYaw * f
            cameraState.pitchDeg = startPitch + (target.pitchDeg - startPitch) * f
            cameraState.distanceFactor = startDist + (target.distanceFactor - startDist) * f
            cameraState.panX = startPanX + (target.panX - startPanX) * f
            cameraState.panY = startPanY + (target.panY - startPanY) * f
            currentOnCameraChanged(cameraState.yawDeg, cameraState.pitchDeg)
            view.requestRender()
        }
    }

    // Ensure every render state change (mode, projection, lighting, grid, parts, clip plane, theme) triggers an immediate frame
    LaunchedEffect(
        document,
        visiblePartIds,
        renderMode,
        projectionMode,
        lightingPreset,
        showGrid,
        backdropColor,
        selectedPartId,
        clipEnabled,
        clipAxis,
        clipNormalized,
        clipInvert,
        glViewRef
    ) {
        val view = glViewRef ?: return@LaunchedEffect
        renderer.document = document
        renderer.visiblePartIds = visiblePartIds
        renderer.renderMode = renderMode
        renderer.projectionMode = projectionMode
        renderer.lightingPreset = lightingPreset
        renderer.showGrid = showGrid
        renderer.clearColor = backdropColor
        renderer.selectedPartId = selectedPartId
        renderer.clipEnabled = clipEnabled
        renderer.clipAxis = clipAxis
        renderer.clipNormalized = clipNormalized
        renderer.clipInvert = clipInvert
        view.requestRender()
    }

    @Suppress("DEPRECATION")
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> glViewRef?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Android 11+ adaptive 120Hz frame rate while actively orbiting/flinging; reverts cleanly after 500 ms idle
    LaunchedEffect(lastMotionMs, glViewRef) {
        val view = glViewRef ?: return@LaunchedEffect
        if (lastMotionMs == 0L) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                view.holder.surface?.setFrameRate(120f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            }
        }
        delay(500L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                view.holder.surface?.setFrameRate(0f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            }
        }
    }

    // Inertial fling Choreographer loop (single coroutine per fling gesture)
    LaunchedEffect(flingEpoch, glViewRef) {
        val view = glViewRef ?: return@LaunchedEffect
        if (flingEpoch <= 0) return@LaunchedEffect
        if (abs(flingVel[0]) < 0.02f && abs(flingVel[1]) < 0.02f) return@LaunchedEffect
        var running = true
        val choreographer = Choreographer.getInstance()
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!running) return
                val vy = flingVel[0]
                val vp = flingVel[1]
                cameraState.yawDeg -= vy
                cameraState.pitchDeg = (cameraState.pitchDeg + vp).coerceIn(-86f, 86f)
                flingVel[0] = vy * 0.90f
                flingVel[1] = vp * 0.90f
                lastMotionMs = android.os.SystemClock.uptimeMillis()
                currentOnCameraChanged(cameraState.yawDeg, cameraState.pitchDeg)
                view.requestRender()
                if (abs(flingVel[0]) >= 0.02f || abs(flingVel[1]) >= 0.02f) {
                    choreographer.postFrameCallback(this)
                } else {
                    flingVel[0] = 0f
                    flingVel[1] = 0f
                }
            }
        }
        choreographer.postFrameCallback(cb)
        try {
            while (abs(flingVel[0]) >= 0.02f || abs(flingVel[1]) >= 0.02f) {
                delay(16L)
            }
        } finally {
            running = false
            choreographer.removeFrameCallback(cb)
        }
    }

    AndroidView(
        factory = { ctx ->
            GLSurfaceView(ctx).apply {
                setEGLContextClientVersion(2)
                setPreserveEGLContextOnPause(true)
                setRenderer(renderer)
                setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY)
                glViewRef = this
            }
        },
        update = { view ->
            @Suppress("UNUSED_EXPRESSION")
            resetTrigger
            glViewRef = view
            renderer.document = document
            renderer.visiblePartIds = visiblePartIds
            renderer.renderMode = renderMode
            renderer.projectionMode = projectionMode
            renderer.lightingPreset = lightingPreset
            renderer.showGrid = showGrid
            renderer.clearColor = backdropColor
            renderer.selectedPartId = selectedPartId
            renderer.clipEnabled = clipEnabled
            renderer.clipAxis = clipAxis
            renderer.clipNormalized = clipNormalized
            renderer.clipInvert = clipInvert
            renderer.onCameraMatricesUpdated = if (mvpMatrixOut != null) {
                {
                    mainHandler.post {
                        val tmpInv = FloatArray(16)
                        val (w, h) = renderer.snapshotCameraMatrices(mvpMatrixOut, tmpInv)
                        viewportOut?.invoke(IntSize(w, h))
                    }
                }
            } else null
        },
        onRelease = { view ->
            view.queueEvent { renderer.releaseGpuBuffers(deleteProgram = true) }
        },
        modifier = modifier
            .onSizeChanged { size -> viewportOut?.invoke(size) }
            .pointerInput(document, resetTrigger) {
                val touchSlop = viewConfiguration.touchSlop
                val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
                awaitEachGesture {
                    flingVel[0] = 0f
                    flingVel[1] = 0f
                    var downId: Long = -1L
                    var downPos = Offset.Zero
                    var totalDrag = Offset.Zero
                    var maxPointerCount = 0
                    var pastSlop = false
                    var lastPanYaw = 0f
                    var lastPanPitch = 0f

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        val pressedCount = pressed.size
                        if (downId == -1L && pressed.isNotEmpty()) {
                            downId = pressed.first().id.value
                            downPos = pressed.first().position
                        }
                        if (pressedCount > maxPointerCount) maxPointerCount = pressedCount
                        val isStylus = event.changes.any { it.type == PointerType.Stylus }

                        if (pressedCount == 1) {
                            val pan = event.calculatePan()
                            totalDrag += pan
                            val dragDist = hypot(totalDrag.x.toDouble(), totalDrag.y.toDouble()).toFloat()
                            if (!pastSlop && dragDist > touchSlop) {
                                pastSlop = true
                                currentOnManualOrbitStart()
                            }
                            if (pastSlop && pan != Offset.Zero) {
                                val dYaw = pan.x * if (isStylus) 0.28f else 0.34f
                                val dPitch = pan.y * if (isStylus) 0.28f else 0.34f
                                cameraState.yawDeg -= dYaw
                                cameraState.pitchDeg = (cameraState.pitchDeg + dPitch).coerceIn(-86f, 86f)
                                lastPanYaw = dYaw
                                lastPanPitch = dPitch
                                lastMotionMs = SystemClock.uptimeMillis()
                                currentOnCameraChanged(cameraState.yawDeg, cameraState.pitchDeg)
                                glViewRef?.requestRender()
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } else if (pressedCount >= 2) {
                            if (!pastSlop) currentOnManualOrbitStart()
                            pastSlop = true
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (zoom != 1f || pan != Offset.Zero) {
                                cameraState.distanceFactor = (cameraState.distanceFactor / zoom).coerceIn(0.6f, 8.0f)
                                cameraState.panX += pan.x * 0.0022f * cameraState.distanceFactor
                                cameraState.panY += pan.y * 0.0022f * cameraState.distanceFactor
                                lastMotionMs = SystemClock.uptimeMillis()
                                currentOnCameraChanged(cameraState.yawDeg, cameraState.pitchDeg)
                                glViewRef?.requestRender()
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }

                        if (pressedCount == 0) {
                            val upChange = event.changes.firstOrNull()
                            val upPos = upChange?.position ?: downPos
                            if (!pastSlop && maxPointerCount == 1) {
                                val now = SystemClock.uptimeMillis()
                                val tapDist = hypot((upPos.x - lastTapPos.x).toDouble(), (upPos.y - lastTapPos.y).toDouble()).toFloat()
                                val isDoubleTap = !currentSuppressSingleTap &&
                                    (now - lastTapUptimeMs) in 1L..doubleTapTimeout &&
                                    tapDist <= touchSlop * 4f
                                if (isDoubleTap) {
                                    lastTapUptimeMs = 0L
                                    flingVel[0] = 0f
                                    flingVel[1] = 0f
                                    cameraState.applyPreset(Camera3DPreset.ISO)
                                    currentOnCameraChanged(cameraState.yawDeg, cameraState.pitchDeg)
                                    glViewRef?.requestRender()
                                } else {
                                    lastTapUptimeMs = now
                                    lastTapPos = upPos
                                    val tapRayCb = currentOnTapRay
                                    if (tapRayCb != null) {
                                        val mvp = FloatArray(16)
                                        val invVp = FloatArray(16)
                                        val (w, h) = renderer.snapshotCameraMatrices(mvp, invVp)
                                        val ray = Model3DRaycast.screenPointToRay(
                                            upPos.x, upPos.y,
                                            w.toFloat(), h.toFloat(),
                                            invVp
                                        )
                                        if (ray != null) {
                                            tapRayCb(ray)
                                        }
                                    }
                                    if (!currentSuppressSingleTap) {
                                        currentOnSingleTap()
                                    }
                                }
                            } else if (pastSlop && maxPointerCount == 1 && (abs(lastPanYaw) > 0.8f || abs(lastPanPitch) > 0.8f)) {
                                flingVel[0] = (lastPanYaw * 0.65f).coerceIn(-6f, 6f)
                                flingVel[1] = (lastPanPitch * 0.65f).coerceIn(-5f, 5f)
                                flingEpoch++
                            }
                            break
                        }
                    }
                }
            }
    )
}
