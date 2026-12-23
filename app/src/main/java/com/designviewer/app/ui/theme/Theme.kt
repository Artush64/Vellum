package com.designviewer.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.designviewer.app.R
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.DesignFormat

// ---- Section 2.2 Canvas Backdrops ----
val CanvasBgDark = Color(0xFF14161A)
val CanvasBgGrey = Color(0xFF7C8189)
val CanvasBgLight = Color(0xFFE8E9EC)
val CanvasBgWhite = Color(0xFFFFFFFF)

fun CanvasBackdrop.toColor(): Color = when (this) {
    CanvasBackdrop.DARK -> CanvasBgDark
    CanvasBackdrop.MID_GRAY -> CanvasBgGrey
    CanvasBackdrop.LIGHT -> CanvasBgLight
    CanvasBackdrop.WHITE -> CanvasBgWhite
}

// ---- Section 2.3 Sketch, Measure & Analysis Palette ----
val SketchRed = Color(0xFFE5484D)
val SketchBlue = Color(0xFF3E7BFA)
val SketchOrange = Color(0xFFF5A524)
val SketchGreen = Color(0xFF2FB67C)
val SketchWhite = Color(0xFFFFFFFF)
val SketchBlack = Color(0xFF14161A)
val MeasureAmber = Color(0xFFF5A524)

val DvSketchColors: List<Color> = listOf(
    SketchRed,
    SketchBlue,
    SketchOrange,
    SketchGreen,
    SketchWhite,
    SketchBlack
)

// Legacy accent aliases kept so Fase 2/3 screens continue compiling without disruption
val AccentBlue = Color(0xFF8AB4FF)
val AccentCoral = Color(0xFFE5484D)
val AccentEmerald = Color(0xFF2FB67C)
val AccentViolet = Color(0xFF9C7AFF)
val AccentAmber = Color(0xFFF5A524)
val AccentTeal = Color(0xFF28B8C5)

val SurfaceDark = CanvasBgDark
val PanelDark = Color(0xFF1B1E23)
val ToolbarDark = Color(0xFF1B1E23)
val CardDark = Color(0xFF24282F)
val BorderDark = Color(0xFF2E333C)
val TextPrimary = Color(0xFFE9EBEE)
val TextSecondary = Color(0xFFA9AFB8)

val StudioShape = RoundedCornerShape(14.dp)

// ---- Format Badge Accent Colors (Gallery Cards) ----
fun formatBadgeColor(format: DesignFormat): Color = when (format) {
    DesignFormat.AI -> Color(0xFFFF9A00)
    DesignFormat.PDF -> Color(0xFFE5484D)
    DesignFormat.PSD -> Color(0xFF31A8FF)
    DesignFormat.INDD -> Color(0xFFFF3366)
    DesignFormat.IDML -> Color(0xFFE84C88)
    DesignFormat.SVG -> Color(0xFF2FB67C)
    DesignFormat.TIFF -> Color(0xFF8E7CF6)
    DesignFormat.JPEG -> Color(0xFFF2994A)
    DesignFormat.ARCHICAD_3D -> Color(0xFF00A8E8)
}

// ---- Section 2.1 Stille Studio Chrome & Gallery Colors ----
@Immutable
data class DvColors(
    val isDark: Boolean,
    val canvasBackground: Color,
    val homeBg: Color,
    val sidebarSurface: Color,
    val cardSurface: Color,
    val thumbMatte: Color,
    val hairlineBorder: Color,
    val glass: Color,
    val solid: Color,
    val hover: Color,
    val pressed: Color,
    val soft: Color,
    val accent: Color,
    val onAccent: Color,
    val accentTint: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val warnTint: Color,
    val warnText: Color,
    val shadowAmbient: Color,
    val shadowSpot: Color
)

val DarkDvColors = DvColors(
    isDark = true,
    canvasBackground = CanvasBgDark,
    homeBg = Color(0xFF121316),
    sidebarSurface = Color(0xFF1B1D22),
    cardSurface = Color(0xFF22252C),
    thumbMatte = Color(0xFF181A20),
    hairlineBorder = Color(0x14FFFFFF), // 8% white
    glass = Color(0xFA1B1D22),          // #1B1D22 @ 98%
    solid = Color(0xFF282C34),
    hover = Color(0x12FFFFFF),          // white @ 7%
    pressed = Color(0x21FFFFFF),        // white @ 13%
    soft = Color(0x0FFFFFFF),           // white @ 6%
    accent = Color(0xFF6E9EFF),         // calm studio slate-blue
    onAccent = Color(0xFF0A162B),
    accentTint = Color(0x266E9EFF),     // #6E9EFF @ 15%
    text = Color(0xFFEAECEF),
    text2 = Color(0xFFA0A7B3),
    text3 = Color(0xFF949CAA),
    warnTint = Color(0x33E5484D),       // #E5484D @ 20%
    warnText = Color(0xFFFF8589),
    shadowAmbient = Color(0x47000000),  // 28%
    shadowSpot = Color(0x66000000)      // 40%
)

val LightDvColors = DvColors(
    isDark = false,
    canvasBackground = CanvasBgLight,
    homeBg = Color(0xFFF4F5F7),
    sidebarSurface = Color(0xFFFAFBFD),
    cardSurface = Color(0xFFFFFFFF),
    thumbMatte = Color(0xFFEBEEF3),
    hairlineBorder = Color(0x1414181F), // 8% dark
    glass = Color(0xFAFCFCFD),          // #FCFCFD @ 98%
    solid = Color(0xFFFFFFFF),
    hover = Color(0x0F14181F),          // #14181F @ 6%
    pressed = Color(0x1C14181F),        // #14181F @ 11%
    soft = Color(0x0D14181F),           // #14181F @ 5%
    accent = Color(0xFF2F62D6),
    onAccent = Color(0xFFFFFFFF),
    accentTint = Color(0x1F2F62D6),     // #2F62D6 @ 12%
    text = Color(0xFF181B20),
    text2 = Color(0xFF555C66),
    text3 = Color(0xFF5F6773),
    warnTint = Color(0x24E5484D),       // #E5484D @ 14%
    warnText = Color(0xFFC73338),
    shadowAmbient = Color(0x12141C28),  // 7%
    shadowSpot = Color(0x24141C28)      // 14%
)

// ---- Section 2.4 Offline Bundled Fonts & Typography ----
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium)
)

object DvType {
    val display = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp
    )
    val title = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp
    )
    val fileName = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    )
    val body = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
    val bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
    val bodySemiBold = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
    val label = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
    val hint = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 16.sp
    )
    val hintMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 16.sp
    )
    val sectionHeading = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    )
    val cardTitle = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 19.sp
    )
    val cardMeta = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
    val value = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 19.sp,
        lineHeight = 24.sp
    )
    val valueSmall = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    )
}

private val DvMaterialTypography = Typography(
    headlineMedium = DvType.display,
    titleLarge = DvType.title,
    titleMedium = DvType.fileName,
    bodyLarge = DvType.body,
    bodyMedium = DvType.body,
    bodySmall = DvType.hint,
    labelLarge = DvType.label,
    labelMedium = DvType.hintMedium,
    labelSmall = DvType.hint
)

// ---- Section 2.5 Shapes ----
object DvShapes {
    val pill = RoundedCornerShape(26.dp)
    val bar = RoundedCornerShape(32.dp)
    val panel = RoundedCornerShape(24.dp)
    val menu = RoundedCornerShape(22.dp)
    val card = RoundedCornerShape(18.dp)
    val galleryCard = RoundedCornerShape(16.dp)
    val button = RoundedCornerShape(14.dp)
    val control = RoundedCornerShape(12.dp)
    val full = CircleShape
}

// ---- Section 2.6 Elevation ----
object DvElevation {
    val floatPrimary: Dp = 8.dp
    val floatMenu: Dp = 12.dp
    val segmentSelected: Dp = 2.dp
}

// ---- Section 2.7 Spacing & Sizes ----
object DvSpacing {
    val edgeMargin: Dp = 16.dp
    val pillHeight: Dp = 52.dp
    val pillPadding: Dp = 6.dp
    val barHeight: Dp = 64.dp
    val barPadding: Dp = 8.dp
    val railButton: Dp = 48.dp
    val iconButton: Dp = 44.dp
    val compactButton: Dp = 40.dp
    val layerRowHeight: Dp = 48.dp
    val chipHeight: Dp = 36.dp
    val segmentHeight: Dp = 34.dp
    val segmentMinWidth: Dp = 48.dp
    val colorDotVisual: Dp = 24.dp
    val colorDotTouch: Dp = 44.dp
    val sliderThumb: Dp = 22.dp
    val panelWidth: Dp = 344.dp
    val panelMaxHeight: Dp = 560.dp
    val clusterGap: Dp = 2.dp
    val betweenClusterGap: Dp = 8.dp
    val indentStep: Dp = 16.dp
}

// ---- Section 2.8 Motion (respecting Android "Remove animations") ----
@Immutable
data class DvMotionTokens(
    val fastMs: Int = 130,
    val baseMs: Int = 180,
    val enterMs: Int = 220,
    val exitMs: Int = 150,
    val reduced: Boolean = false
) {
    fun <T> crispSpring(): SpringSpec<T> = if (reduced) {
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh * 100f)
    } else {
        spring(dampingRatio = 0.88f, stiffness = 480f)
    }

    fun <T> snappySpring(): SpringSpec<T> = if (reduced) {
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh * 100f)
    } else {
        spring(dampingRatio = 0.86f, stiffness = 560f)
    }

    fun <T> enterTween(): TweenSpec<T> = tween(durationMillis = enterMs, easing = FastOutSlowInEasing)
    fun <T> exitTween(): TweenSpec<T> = tween(durationMillis = exitMs, easing = FastOutSlowInEasing)
    fun <T> fastTween(): TweenSpec<T> = tween(durationMillis = fastMs, easing = FastOutSlowInEasing)

    companion object {
        val Default = DvMotionTokens()
        val Reduced = DvMotionTokens(fastMs = 0, baseMs = 0, enterMs = 0, exitMs = 0, reduced = true)
    }
}

val LocalDvColors = staticCompositionLocalOf { DarkDvColors }
val LocalDvMotion = staticCompositionLocalOf { DvMotionTokens.Default }

// ---- Compatibility bridge for legacy screens until Fase 2 & 3 replace them ----
data class StudioPalette(
    val isDark: Boolean,
    val surface: Color,
    val panel: Color,
    val toolbar: Color,
    val card: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val danger: Color
)

val DarkStudioPalette = StudioPalette(
    isDark = true,
    surface = DarkDvColors.canvasBackground,
    panel = Color(0xFF1B1E23),
    toolbar = Color(0xFF1B1E23),
    card = Color(0xFF23272E),
    border = Color(0x18FFFFFF),
    textPrimary = DarkDvColors.text,
    textSecondary = DarkDvColors.text2,
    accent = DarkDvColors.accent,
    accentSoft = DarkDvColors.accentTint,
    onAccent = DarkDvColors.onAccent,
    danger = SketchRed
)

val LightStudioPalette = StudioPalette(
    isDark = false,
    surface = LightDvColors.canvasBackground,
    panel = Color(0xFFFCFCFD),
    toolbar = Color(0xFFFCFCFD),
    card = Color(0xFFF3F4F7),
    border = Color(0x1414181F),
    textPrimary = LightDvColors.text,
    textSecondary = LightDvColors.text2,
    accent = LightDvColors.accent,
    accentSoft = LightDvColors.accentTint,
    onAccent = LightDvColors.onAccent,
    danger = Color(0xFFC73338)
)

val LocalStudioColors = staticCompositionLocalOf { DarkStudioPalette }

private val DarkMaterialScheme = darkColorScheme(
    primary = DarkDvColors.accent,
    onPrimary = DarkDvColors.onAccent,
    primaryContainer = DarkDvColors.accentTint,
    onPrimaryContainer = DarkDvColors.accent,
    secondary = SketchGreen,
    onSecondary = Color.White,
    tertiary = SketchOrange,
    background = DarkDvColors.canvasBackground,
    onBackground = DarkDvColors.text,
    surface = Color(0xFF1B1E23),
    onSurface = DarkDvColors.text,
    surfaceVariant = Color(0xFF24282F),
    onSurfaceVariant = DarkDvColors.text2,
    outline = Color(0x1AFFFFFF)
)

private val LightMaterialScheme = lightColorScheme(
    primary = LightDvColors.accent,
    onPrimary = LightDvColors.onAccent,
    primaryContainer = LightDvColors.accentTint,
    onPrimaryContainer = LightDvColors.accent,
    secondary = SketchGreen,
    onSecondary = Color.White,
    tertiary = SketchOrange,
    background = LightDvColors.canvasBackground,
    onBackground = LightDvColors.text,
    surface = Color(0xFFFCFCFD),
    onSurface = LightDvColors.text,
    surfaceVariant = Color(0xFFF2F4F7),
    onSurfaceVariant = LightDvColors.text2,
    outline = Color(0x1414181F)
)

@Composable
fun DesignViewerTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val animationsDisabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val motion = if (animationsDisabled) DvMotionTokens.Reduced else DvMotionTokens.Default
    val animSpec = tween<Color>(durationMillis = motion.baseMs)

    val targetDv = if (themeMode == AppThemeMode.DARK) DarkDvColors else LightDvColors
    val canvasBg by animateColorAsState(targetDv.canvasBackground, animSpec, label = "dvCanvasBg")
    val homeBg by animateColorAsState(targetDv.homeBg, animSpec, label = "dvHomeBg")
    val sidebarSurface by animateColorAsState(targetDv.sidebarSurface, animSpec, label = "dvSidebar")
    val cardSurface by animateColorAsState(targetDv.cardSurface, animSpec, label = "dvCard")
    val thumbMatte by animateColorAsState(targetDv.thumbMatte, animSpec, label = "dvThumbMatte")
    val hairlineBorder by animateColorAsState(targetDv.hairlineBorder, animSpec, label = "dvHairline")
    val glass by animateColorAsState(targetDv.glass, animSpec, label = "dvGlass")
    val solid by animateColorAsState(targetDv.solid, animSpec, label = "dvSolid")
    val soft by animateColorAsState(targetDv.soft, animSpec, label = "dvSoft")
    val accent by animateColorAsState(targetDv.accent, animSpec, label = "dvAccent")
    val accentTint by animateColorAsState(targetDv.accentTint, animSpec, label = "dvAccentTint")
    val text by animateColorAsState(targetDv.text, animSpec, label = "dvText")
    val text2 by animateColorAsState(targetDv.text2, animSpec, label = "dvText2")
    val text3 by animateColorAsState(targetDv.text3, animSpec, label = "dvText3")

    val dvColors = targetDv.copy(
        canvasBackground = canvasBg,
        homeBg = homeBg,
        sidebarSurface = sidebarSurface,
        cardSurface = cardSurface,
        thumbMatte = thumbMatte,
        hairlineBorder = hairlineBorder,
        glass = glass,
        solid = solid,
        soft = soft,
        accent = accent,
        accentTint = accentTint,
        text = text,
        text2 = text2,
        text3 = text3
    )

    val targetStudio = if (themeMode == AppThemeMode.DARK) DarkStudioPalette else LightStudioPalette
    val studioPalette = targetStudio.copy(
        surface = canvasBg,
        panel = solid,
        toolbar = solid,
        textPrimary = text,
        textSecondary = text2,
        accent = accent,
        accentSoft = accentTint
    )

    val colorScheme = if (themeMode == AppThemeMode.DARK) DarkMaterialScheme else LightMaterialScheme

    CompositionLocalProvider(
        LocalDvColors provides dvColors,
        LocalDvMotion provides motion,
        LocalStudioColors provides studioPalette
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DvMaterialTypography,
            content = content
        )
    }
}
