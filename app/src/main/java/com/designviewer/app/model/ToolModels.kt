package com.designviewer.app.model

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin

enum class CanvasToolMode {
    PAN_ZOOM,
    ANNOTATE,
    MEASURE,
    EYEDROPPER,
    COMPARE,
    REVIEW_PINS
}

enum class AnnotationToolType {
    PEN,
    HIGHLIGHTER,
    LINE,
    ARROW;

    companion object {
        fun fromName(raw: String?): AnnotationToolType =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: PEN
    }
}

data class AnnotationStroke(
    val points: List<Pair<Float, Float>>,
    val colorArgb: Int,
    val strokeWidthNorm: Float,
    val isEraser: Boolean = false,
    val toolType: AnnotationToolType = AnnotationToolType.PEN
)

enum class MeasureMode {
    LINE,
    PATH,
    AREA,
    COUNT
}

data class MeasureShape(
    val mode: MeasureMode,
    val points: List<Pair<Float, Float>>
) {
    fun totalIsotropicLength(aspectRatio: Float, closed: Boolean = (mode == MeasureMode.AREA)): Float {
        if (points.size < 2) return 0f
        val ar = aspectRatio.coerceAtLeast(0.05f)
        var sum = 0.0
        for (i in 0 until points.size - 1) {
            val dx = (points[i + 1].first - points[i].first).toDouble()
            val dy = ((points[i + 1].second - points[i].second) / ar).toDouble()
            sum += hypot(dx, dy)
        }
        if (closed && points.size >= 3) {
            val dx = (points.first().first - points.last().first).toDouble()
            val dy = ((points.first().second - points.last().second) / ar).toDouble()
            sum += hypot(dx, dy)
        }
        return sum.toFloat()
    }

    /**
     * Shoelace polygon area in isotropic width-squared normalized units.
     * Multiply by (realWidthInUnit)^2 to obtain real-world area in unit^2.
     */
    fun isotropicArea(aspectRatio: Float): Float {
        if (points.size < 3) return 0f
        val ar = aspectRatio.coerceAtLeast(0.05f)
        var acc = 0.0
        for (i in points.indices) {
            val j = (i + 1) % points.size
            val xi = points[i].first.toDouble()
            val yi = (points[i].second / ar).toDouble()
            val xj = points[j].first.toDouble()
            val yj = (points[j].second / ar).toDouble()
            acc += xi * yj - xj * yi
        }
        return (abs(acc) * 0.5).toFloat()
    }

    /** Acute angle from horizontal (0° = horizontal, 90° = vertical) for the active segment. */
    fun angleDegrees(aspectRatio: Float): Float? {
        if (points.size < 2) return null
        val ar = aspectRatio.coerceAtLeast(0.05f)
        val p1 = points[points.size - 2]
        val p2 = points.last()
        val dx = abs((p2.first - p1.first).toDouble())
        val dy = abs(((p2.second - p1.second) / ar).toDouble())
        if (hypot(dx, dy) < 1e-5) return null
        return Math.toDegrees(atan2(dy, dx)).toFloat()
    }
}

data class MeasureLine(
    val start: Pair<Float, Float>,
    val end: Pair<Float, Float>
) {
    val normalizedLength: Float
        get() = hypot((end.first - start.first).toDouble(), (end.second - start.second).toDouble()).toFloat()

    /**
     * Aspect-ratio-corrected Euclidean length expressed as a fraction of image width.
     * Guarantees identical physical distances for horizontal, vertical, and diagonal lines
     * on non-square canvases (e.g., A3/A1 landscape or portrait plans).
     */
    fun isotropicLength(aspectRatio: Float): Float {
        val ar = aspectRatio.coerceAtLeast(0.05f)
        val dx = (end.first - start.first).toDouble()
        val dy = ((end.second - start.second) / ar).toDouble()
        return hypot(dx, dy).toFloat()
    }
}

data class ScaleCalibration(
    val normDistancePerUnit: Float,
    val unitLabel: String,
    val scaleRatio: Int? = null,
    val sourceLabel: String? = null
)

data class DetectedScaleBar(
    val startNorm: Pair<Float, Float>,
    val endNorm: Pair<Float, Float>,
    val topNorm: Float,
    val bottomNorm: Float,
    val segmentCount: Int,
    val confidence: Float,
    val suggestedRealValue: Float? = null,
    val suggestedUnit: MeasureUnit? = null,
    val kind: String = "alternating"
)

enum class MeasureUnit(val label: String, val perMeter: Float) {
    M("m", 1f),
    CM("cm", 100f),
    MM("mm", 1000f);

    companion object {
        fun fromLabel(label: String): MeasureUnit? = when (label.trim().lowercase()) {
            "m", "meter", "meters" -> M
            "cm" -> CM
            "mm" -> MM
            else -> null
        }
    }
}

data class ColorSample(
    val argb: Int,
    val hex: String,
    val r: Int,
    val g: Int,
    val b: Int,
    val c: Int,
    val m: Int,
    val y: Int,
    val k: Int
)

enum class AppLanguage(val code: String, val label: String) {
    EN("en", "English"),
    NL("nl", "Nederlands");

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: EN
    }
}

enum class AppThemeMode(val code: String) {
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromCode(code: String?): AppThemeMode = entries.firstOrNull { it.code == code } ?: DARK
    }
}

enum class CanvasBackdrop(val code: String) {
    DARK("dark"),
    MID_GRAY("gray"),
    LIGHT("light"),
    WHITE("white");

    companion object {
        fun fromCode(code: String?): CanvasBackdrop = entries.firstOrNull { it.code == code } ?: DARK
    }
}

enum class WorkspaceProfile(val code: String) {
    ARCHITECT_CAD("cad"),
    FIELD_SITE("site"),
    PRESENTATION("present"),
    CUSTOM("custom");

    companion object {
        fun fromCode(code: String?): WorkspaceProfile = entries.firstOrNull { it.code == code } ?: ARCHITECT_CAD
    }
}

enum class AiAssistantProvider(val code: String) {
    OFFLINE_LOCAL("offline"),
    GEMINI("gemini"),
    OPENAI_COMPATIBLE("openai");

    companion object {
        fun fromCode(code: String?): AiAssistantProvider =
            entries.firstOrNull { it.code == code } ?: OFFLINE_LOCAL
    }
}

data class CustomProfileSnapshot(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val backdrop: CanvasBackdrop = CanvasBackdrop.DARK,
    val backdropFollowsTheme: Boolean = true,
    val showGrid: Boolean = true,
    val showRulers: Boolean = true,
    val palmRejection: Boolean = true,
    val toolRailOnRight: Boolean = false
)

data class AppSettings(
    val language: AppLanguage = AppLanguage.NL,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val backdrop: CanvasBackdrop = CanvasBackdrop.DARK,
    val backdropFollowsTheme: Boolean = true,
    val showGrid: Boolean = false,
    val showRulers: Boolean = false,
    val palmRejection: Boolean = true,
    val autoCollapsePanelOnTool: Boolean = true,
    val hasSeenQuickGuide: Boolean = false,
    val toolRailOnRight: Boolean = false,
    val enableDesktopBridge: Boolean = false,
    val bridgeHostUrl: String = "",
    val bridgePin: String = "",
    val activeProfile: WorkspaceProfile = WorkspaceProfile.ARCHITECT_CAD,
    val autoBackupEnabled: Boolean = true,
    val lastBackupMs: Long = 0L,
    val aiProvider: AiAssistantProvider = AiAssistantProvider.OFFLINE_LOCAL,
    val aiApiKey: String = "",
    val aiModelName: String = "gemini-4-hydrogen",
    val aiCustomEndpoint: String = ""
)

fun AppSettings.applyWorkspaceProfile(
    profile: WorkspaceProfile,
    customSnapshot: CustomProfileSnapshot? = null
): AppSettings = when (profile) {
    WorkspaceProfile.ARCHITECT_CAD -> copy(
        activeProfile = WorkspaceProfile.ARCHITECT_CAD,
        themeMode = AppThemeMode.DARK,
        backdropFollowsTheme = true,
        backdrop = CanvasBackdrop.DARK,
        showGrid = true,
        showRulers = true,
        palmRejection = true,
        autoCollapsePanelOnTool = true
    )
    WorkspaceProfile.FIELD_SITE -> copy(
        activeProfile = WorkspaceProfile.FIELD_SITE,
        themeMode = AppThemeMode.LIGHT,
        backdropFollowsTheme = true,
        backdrop = CanvasBackdrop.LIGHT,
        showGrid = false,
        showRulers = false,
        palmRejection = true,
        autoCollapsePanelOnTool = true
    )
    WorkspaceProfile.PRESENTATION -> copy(
        activeProfile = WorkspaceProfile.PRESENTATION,
        themeMode = AppThemeMode.DARK,
        backdropFollowsTheme = false,
        backdrop = CanvasBackdrop.DARK,
        showGrid = false,
        showRulers = false,
        palmRejection = true,
        autoCollapsePanelOnTool = true
    )
    WorkspaceProfile.CUSTOM -> if (customSnapshot != null) {
        copy(
            activeProfile = WorkspaceProfile.CUSTOM,
            themeMode = customSnapshot.themeMode,
            backdrop = customSnapshot.backdrop,
            backdropFollowsTheme = customSnapshot.backdropFollowsTheme,
            showGrid = customSnapshot.showGrid,
            showRulers = customSnapshot.showRulers,
            palmRejection = customSnapshot.palmRejection,
            toolRailOnRight = customSnapshot.toolRailOnRight
        )
    } else {
        copy(activeProfile = WorkspaceProfile.CUSTOM)
    }
}

object ToolMath {

    fun computeRealDistance(line: MeasureLine, calibration: ScaleCalibration?): String {
        val normLen = line.normalizedLength
        if (calibration == null || calibration.normDistancePerUnit <= 0f) {
            return "${(normLen * 100f).roundToInt()}%"
        }
        val realValue = normLen / calibration.normDistancePerUnit
        return if (realValue >= 100f) {
            "${realValue.roundToInt()} ${calibration.unitLabel}"
        } else {
            "%.2f %s".format(java.util.Locale.US, realValue, calibration.unitLabel)
        }
    }

    /**
     * Computes exact [ScaleCalibration] (in meters, isotropic to image width) from a PDF/AI page's
     * physical width in PostScript points (72 pt = 25.4 mm) and a drawing scale ratio `1 : ratioDenominator`.
     */
    fun calibrationFromRatio(pageWidthPt: Float, ratioDenominator: Int): ScaleCalibration? {
        if (pageWidthPt <= 1f || ratioDenominator <= 0) return null
        val pageWidthMm = pageWidthPt * 25.4f / 72f
        val realWidthMeters = (pageWidthMm * ratioDenominator) / 1000f
        if (realWidthMeters <= 0f) return null
        return ScaleCalibration(
            normDistancePerUnit = 1f / realWidthMeters,
            unitLabel = "m",
            scaleRatio = ratioDenominator,
            sourceLabel = "1:$ratioDenominator"
        )
    }

    /**
     * Snaps a line or arrow endpoint to the nearest 45-degree multiple in isotropic coordinates
     * when within [snapThresholdDeg] degrees, clamping the result into normalized 0..1 bounds.
     */
    fun snapLineEndpoint(
        start: Pair<Float, Float>,
        rawEnd: Pair<Float, Float>,
        aspectRatio: Float = 1f,
        snapThresholdDeg: Float = 5f
    ): Pair<Float, Float> {
        val ar = aspectRatio.coerceAtLeast(0.05f)
        val dx = (rawEnd.first - start.first).toDouble()
        val dyIso = ((rawEnd.second - start.second) / ar).toDouble()
        val len = hypot(dx, dyIso)
        if (len < 1e-4) return rawEnd

        val angleDeg = Math.toDegrees(atan2(dyIso, dx))
        val nearest45 = round(angleDeg / 45.0) * 45.0
        if (abs(angleDeg - nearest45) > snapThresholdDeg) {
            return rawEnd
        }

        val snappedRad = Math.toRadians(nearest45)
        val nx = (start.first + len * cos(snappedRad)).toFloat().coerceIn(0f, 1f)
        val ny = (start.second + len * sin(snappedRad) * ar).toFloat().coerceIn(0f, 1f)
        return nx to ny
    }

    /**
     * Converts and formats a normalized isotropic length into [displayUnit] (`m`, `cm`, `mm`).
     */
    fun formatLength(
        normLen: Float,
        calibration: ScaleCalibration?,
        displayUnit: MeasureUnit,
        language: AppLanguage
    ): String {
        if (normLen <= 0.0005f) return "—"
        val locale = if (language == AppLanguage.NL) java.util.Locale("nl", "NL") else java.util.Locale.US
        if (calibration == null || calibration.normDistancePerUnit <= 0f) {
            val pct = normLen * 100f
            val fmt = java.text.NumberFormat.getNumberInstance(locale).apply {
                minimumFractionDigits = 0
                maximumFractionDigits = 1
                isGroupingUsed = true
            }
            return "${fmt.format(pct)}%"
        }
        val rawInCalUnit = normLen / calibration.normDistancePerUnit
        val calUnit = MeasureUnit.fromLabel(calibration.unitLabel)
        val (value, unitText) = if (calUnit != null) {
            val inMeters = rawInCalUnit / calUnit.perMeter
            (inMeters * displayUnit.perMeter) to displayUnit.label
        } else {
            rawInCalUnit to calibration.unitLabel
        }

        val maxFrac = when {
            value >= 100f || displayUnit == MeasureUnit.MM -> 0
            value >= 10f -> 1
            else -> 2
        }
        val fmt = java.text.NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = if (maxFrac == 2) 2 else 0
            maximumFractionDigits = maxFrac
            isGroupingUsed = true
        }
        return "${fmt.format(value)} $unitText"
    }

    /**
     * Converts and formats the measured distance into the requested [displayUnit] (`m`, `cm`, `mm`)
     * using Dutch (`12,45 m` / `1.245 cm`) or English (`12.45 m` / `1,245 cm`) number formatting.
     */
    fun formatDistance(
        line: MeasureLine?,
        calibration: ScaleCalibration?,
        displayUnit: MeasureUnit,
        language: AppLanguage,
        aspectRatio: Float = 1f
    ): String {
        if (line == null) return "—"
        return formatLength(line.isotropicLength(aspectRatio), calibration, displayUnit, language)
    }

    fun formatArea(
        isotropicAreaNormSq: Float,
        calibration: ScaleCalibration?,
        displayUnit: MeasureUnit,
        language: AppLanguage,
        aspectRatio: Float = 1f
    ): String {
        if (isotropicAreaNormSq <= 1e-6f) return "—"
        val locale = if (language == AppLanguage.NL) java.util.Locale("nl", "NL") else java.util.Locale.US
        if (calibration == null || calibration.normDistancePerUnit <= 0f) {
            val pct = (isotropicAreaNormSq * aspectRatio.coerceAtLeast(0.05f) * 100f).coerceIn(0f, 100f)
            val fmt = java.text.NumberFormat.getNumberInstance(locale).apply {
                minimumFractionDigits = 0
                maximumFractionDigits = 1
                isGroupingUsed = true
            }
            return "${fmt.format(pct)}%"
        }
        val rawAreaInCalUnitSq = isotropicAreaNormSq / (calibration.normDistancePerUnit * calibration.normDistancePerUnit)
        val calUnit = MeasureUnit.fromLabel(calibration.unitLabel)
        if (calUnit != null) {
            val areaSqMeters = rawAreaInCalUnitSq / (calUnit.perMeter * calUnit.perMeter)
            if (displayUnit == MeasureUnit.M && areaSqMeters >= 10_000f) {
                val ha = areaSqMeters / 10_000f
                val fmt = java.text.NumberFormat.getNumberInstance(locale).apply {
                    minimumFractionDigits = 2
                    maximumFractionDigits = 2
                    isGroupingUsed = true
                }
                return "${fmt.format(ha)} ha"
            }
            val areaVal = areaSqMeters * (displayUnit.perMeter * displayUnit.perMeter)
            val maxFrac = when {
                areaVal >= 100f || displayUnit == MeasureUnit.MM -> 0
                areaVal >= 10f -> 1
                else -> 2
            }
            val fmt = java.text.NumberFormat.getNumberInstance(locale).apply {
                minimumFractionDigits = if (maxFrac == 2) 2 else 0
                maximumFractionDigits = maxFrac
                isGroupingUsed = true
            }
            return "${fmt.format(areaVal)} ${displayUnit.label}²"
        }

        val maxFrac = if (rawAreaInCalUnitSq >= 100f) 0 else if (rawAreaInCalUnitSq >= 10f) 1 else 2
        val fmt = java.text.NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = if (maxFrac == 2) 2 else 0
            maximumFractionDigits = maxFrac
            isGroupingUsed = true
        }
        return "${fmt.format(rawAreaInCalUnitSq)} ${calibration.unitLabel}²"
    }

    fun formatAngle(angleDeg: Float?, language: AppLanguage): String? {
        if (angleDeg == null) return null
        val locale = if (language == AppLanguage.NL) java.util.Locale("nl", "NL") else java.util.Locale.US
        val fmt = java.text.NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = 1
            isGroupingUsed = false
        }
        return "${fmt.format(angleDeg)}°"
    }

    fun formatShapePrimary(
        shape: MeasureShape,
        calibration: ScaleCalibration?,
        displayUnit: MeasureUnit,
        language: AppLanguage,
        aspectRatio: Float = 1f
    ): String = when (shape.mode) {
        MeasureMode.LINE -> formatLength(shape.totalIsotropicLength(aspectRatio, closed = false), calibration, displayUnit, language)
        MeasureMode.PATH -> formatLength(shape.totalIsotropicLength(aspectRatio, closed = false), calibration, displayUnit, language)
        MeasureMode.AREA -> if (shape.points.size >= 3) {
            formatArea(shape.isotropicArea(aspectRatio), calibration, displayUnit, language, aspectRatio)
        } else {
            formatLength(shape.totalIsotropicLength(aspectRatio, closed = false), calibration, displayUnit, language)
        }
        MeasureMode.COUNT -> "${shape.points.size}×"
    }

    fun formatColorInfo(argb: Int): ColorSample {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        val hex = String.format(java.util.Locale.US, "#%02X%02X%02X", r, g, b)

        val rf = r / 255.0
        val gf = g / 255.0
        val bf = b / 255.0
        val kF = 1.0 - maxOf(rf, gf, bf)
        val cF = if (kF < 1.0) (1.0 - rf - kF) / (1.0 - kF) else 0.0
        val mF = if (kF < 1.0) (1.0 - gf - kF) / (1.0 - kF) else 0.0
        val yF = if (kF < 1.0) (1.0 - bf - kF) / (1.0 - kF) else 0.0

        return ColorSample(
            argb = argb,
            hex = hex,
            r = r,
            g = g,
            b = b,
            c = (cF * 100.0).roundToInt().coerceIn(0, 100),
            m = (mF * 100.0).roundToInt().coerceIn(0, 100),
            y = (yF * 100.0).roundToInt().coerceIn(0, 100),
            k = (kF * 100.0).roundToInt().coerceIn(0, 100)
        )
    }

    /**
     * Computes isotropic source-crop and destination rectangles for a circular magnifying loupe
     * so the crosshair at `(loupeCenterX, loupeCenterY)` always stays locked onto `(normX, normY)`
     * at every zoom level, aspect ratio, and image edge (filling out-of-bounds areas with backdrop).
     */
    fun computeLoupeMapping(
        normX: Float,
        normY: Float,
        bitmapWidth: Int,
        bitmapHeight: Int,
        artWidthPx: Float,
        artHeightPx: Float,
        zoomScale: Float,
        loupeCenterX: Float,
        loupeCenterY: Float,
        loupeRadiusPx: Float,
        magnification: Float = 2.5f
    ): LoupeImageMapping? {
        if (bitmapWidth <= 0 || bitmapHeight <= 0 ||
            artWidthPx <= 0f || artHeightPx <= 0f ||
            zoomScale <= 0f || loupeRadiusPx <= 0f || magnification <= 0f
        ) {
            return null
        }

        val loupeDiameter = loupeRadiusPx * 2f
        val pxPerScreenPx = bitmapWidth.toFloat() / (artWidthPx * zoomScale)
        val cropPx = ((loupeDiameter / magnification) * pxPerScreenPx)
            .coerceIn(8f, maxOf(bitmapWidth, bitmapHeight).toFloat())

        val centerPxX = normX.coerceIn(0f, 1f) * bitmapWidth.toFloat()
        val centerPxY = normY.coerceIn(0f, 1f) * bitmapHeight.toFloat()
        val srcLeftF = centerPxX - cropPx * 0.5f
        val srcTopF = centerPxY - cropPx * 0.5f
        val srcRightF = srcLeftF + cropPx
        val srcBottomF = srcTopF + cropPx

        val visLeftF = srcLeftF.coerceIn(0f, bitmapWidth.toFloat())
        val visTopF = srcTopF.coerceIn(0f, bitmapHeight.toFloat())
        val visRightF = srcRightF.coerceIn(0f, bitmapWidth.toFloat())
        val visBottomF = srcBottomF.coerceIn(0f, bitmapHeight.toFloat())
        if (visRightF <= visLeftF || visBottomF <= visTopF) return null

        val dstOriginX = loupeCenterX - loupeRadiusPx
        val dstOriginY = loupeCenterY - loupeRadiusPx
        val invCrop = loupeDiameter / cropPx

        val dstLeftF = dstOriginX + (visLeftF - srcLeftF) * invCrop
        val dstTopF = dstOriginY + (visTopF - srcTopF) * invCrop
        val dstRightF = dstOriginX + (visRightF - srcLeftF) * invCrop
        val dstBottomF = dstOriginY + (visBottomF - srcTopF) * invCrop

        val srcLeft = visLeftF.roundToInt().coerceIn(0, (bitmapWidth - 1).coerceAtLeast(0))
        val srcTop = visTopF.roundToInt().coerceIn(0, (bitmapHeight - 1).coerceAtLeast(0))
        val srcWidth = (visRightF - visLeftF).roundToInt().coerceIn(1, (bitmapWidth - srcLeft).coerceAtLeast(1))
        val srcHeight = (visBottomF - visTopF).roundToInt().coerceIn(1, (bitmapHeight - srcTop).coerceAtLeast(1))

        val dstLeft = dstLeftF.roundToInt()
        val dstTop = dstTopF.roundToInt()
        val dstWidth = (dstRightF - dstLeftF).roundToInt().coerceAtLeast(1)
        val dstHeight = (dstBottomF - dstTopF).roundToInt().coerceAtLeast(1)

        return LoupeImageMapping(
            srcLeft = srcLeft,
            srcTop = srcTop,
            srcWidth = srcWidth,
            srcHeight = srcHeight,
            dstLeft = dstLeft,
            dstTop = dstTop,
            dstWidth = dstWidth,
            dstHeight = dstHeight
        )
    }

    /**
     * Clamps the vertical center of the circular magnifying loupe within the viewport safe bounds,
     * falling back to the vertical midpoint when the viewport is shorter than the loupe + margins.
     */
    fun clampLoupeCenterY(
        pointerY: Float,
        viewportHeight: Float,
        loupeRadiusPx: Float,
        flipThresholdPx: Float,
        offsetDistPx: Float,
        marginPx: Float = 12f
    ): Float {
        val rawY = if (pointerY < flipThresholdPx) pointerY + offsetDistPx else pointerY - offsetDistPx
        val pad = loupeRadiusPx + marginPx
        return if (viewportHeight <= pad * 2f) {
            viewportHeight * 0.5f
        } else {
            rawY.coerceIn(pad, viewportHeight - pad)
        }
    }
}

data class LoupeImageMapping(
    val srcLeft: Int,
    val srcTop: Int,
    val srcWidth: Int,
    val srcHeight: Int,
    val dstLeft: Int,
    val dstTop: Int,
    val dstWidth: Int,
    val dstHeight: Int
)
