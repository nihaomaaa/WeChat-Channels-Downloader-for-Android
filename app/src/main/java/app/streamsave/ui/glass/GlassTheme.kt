package app.streamsave.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.streamsave.data.LiquidGlassMode
import app.streamsave.data.ThemeColorStyle
import app.streamsave.data.ThemeDefaults
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangle

@Immutable
data class GlassColorPalette(
    val dark: Boolean,
    val pureBlack: Boolean,
    val background: Color,
    val card: Color,
    val cardBorder: Color,
    val inputFill: Color,
    val secondaryFill: Color,
    val trackFill: Color,
    val segmentThumb: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val destructive: Color,
    val onDestructive: Color,
    val success: Color,
    val warning: Color,
    val onBackground: Color,
    val onSurface: Color,
    val onSurfaceSecondary: Color,
    val onSurfaceTertiary: Color,
    val divider: Color,
    val scrim: Color,
    val dockSurface: Color,
    val modalSurface: Color,
    val glyphFills: GlyphFills,
)

val LightGlassPalette: GlassColorPalette = HctColorEngine.buildPalette(
    dark = false,
    pureBlack = false,
    seedArgb = ThemeDefaults.DEFAULT_PRIMARY_COLOR,
    style = ThemeColorStyle.VIVID,
)

val DarkGlassPalette: GlassColorPalette = HctColorEngine.buildPalette(
    dark = true,
    pureBlack = true,
    seedArgb = ThemeDefaults.DEFAULT_PRIMARY_COLOR,
    style = ThemeColorStyle.VIVID,
)

object GlassShapes {
    val xs = RoundedRectangle(10.dp, RoundedCornerStyle.Continuous)
    val sm = RoundedRectangle(14.dp, RoundedCornerStyle.Continuous)
    val md = RoundedRectangle(16.dp, RoundedCornerStyle.Continuous)
    val card = RoundedRectangle(24.dp, RoundedCornerStyle.Continuous)
    val popover = RoundedRectangle(24.dp, RoundedCornerStyle.Continuous)
    /** Exact bilalgursen/liquid-glass GlassDialog concentric radius: 14dp button padding + 24dp button radius = 38dp. */
    val alert = RoundedRectangle(38.dp, RoundedCornerStyle.Continuous)
    val capsule = Capsule(RoundedCornerStyle.Continuous)
}

object GlassTypography {
    val largeTitle = TextStyle(fontSize = 33.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
    val title1 = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.35).sp)
    val title2 = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
    val headline = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal)
    val bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
    val subheadline = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    val subheadlineMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val footnote = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal)
    val caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    val tabLabel = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold)
}

data class PopoverOverlaySpec(
    val expanded: Boolean,
    val anchorBounds: Rect,
    val triggerLabel: String,
    val triggerDotColor: Color?,
    val items: List<PopoverMenuItem>,
    val alignEnd: Boolean = false,
    val minWidthDp: Dp = 268.dp,
    val maxWidthDp: Dp = 324.dp,
    val onDismiss: () -> Unit,
)

data class DialogOverlaySpec(
    val visible: Boolean,
    val title: String,
    val message: String,
    val backdrop: Backdrop,
    val onDismissRequest: () -> Unit,
    val content: @Composable ColumnScope.() -> Unit,
)

/**
 * In-window overlay host rendered at the root of StreamSaveScreen (same Window as pageBackdrop).
 * Keeps Popover & Dialog overlays mounted throughout BOTH their enter AND exit animations so
 * dismissing smoothly shrinks/fades out instead of snapping away in 1 frame.
 */
class GlassOverlayHostState {
    var popoverSpec by mutableStateOf<PopoverOverlaySpec?>(null)
    var dialogSpec by mutableStateOf<DialogOverlaySpec?>(null)

    /** 0 = resting pill, 1 = fully expanded menu; lets trigger pill hand off seamlessly to the morphing glass. */
    var popoverMorphProgress by mutableFloatStateOf(0f)

    val hasActiveOverlay: Boolean
        get() = popoverSpec?.expanded == true || dialogSpec?.visible == true
}

/**
 * Non-static CompositionLocals so animated theme/style/color/glass changes smoothly update
 * ONLY readers at 120fps without invalidating or resetting scroll/backdrop state!
 */
val LocalGlassPalette = compositionLocalOf { LightGlassPalette }
val LocalLiquidGlassMode = compositionLocalOf { LiquidGlassMode.ULTRA }
val LocalFilledListIcons = compositionLocalOf { true }
val LocalGlassFontFamily = compositionLocalOf<FontFamily> { FontFamily.Default }
val LocalPageBackdrop = staticCompositionLocalOf<Backdrop> { emptyBackdrop() }
val LocalGlassOverlayHost = staticCompositionLocalOf<GlassOverlayHostState?> { null }

@Composable
private fun rememberAnimatedPalette(target: GlassColorPalette): GlassColorPalette {
    val spec = tween<Color>(durationMillis = 280, easing = LiquidGlassEasings.OutQuint)
    val background by animateColorAsState(target.background, spec, label = "theme_bg")
    val card by animateColorAsState(target.card, spec, label = "theme_card")
    val cardBorder by animateColorAsState(target.cardBorder, spec, label = "theme_card_border")
    val inputFill by animateColorAsState(target.inputFill, spec, label = "theme_input")
    val secondaryFill by animateColorAsState(target.secondaryFill, spec, label = "theme_secondary")
    val trackFill by animateColorAsState(target.trackFill, spec, label = "theme_track")
    val segmentThumb by animateColorAsState(target.segmentThumb, spec, label = "theme_thumb")
    val primary by animateColorAsState(target.primary, spec, label = "theme_primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "theme_on_primary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "theme_primary_c")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "theme_on_primary_c")
    val destructive by animateColorAsState(target.destructive, spec, label = "theme_destructive")
    val success by animateColorAsState(target.success, spec, label = "theme_success")
    val warning by animateColorAsState(target.warning, spec, label = "theme_warning")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "theme_on_bg")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "theme_on_surface")
    val onSurfaceSecondary by animateColorAsState(target.onSurfaceSecondary, spec, label = "theme_on_sec")
    val onSurfaceTertiary by animateColorAsState(target.onSurfaceTertiary, spec, label = "theme_on_tert")
    val divider by animateColorAsState(target.divider, spec, label = "theme_divider")
    val scrim by animateColorAsState(target.scrim, spec, label = "theme_scrim")
    val dockSurface by animateColorAsState(target.dockSurface, spec, label = "theme_dock")
    val modalSurface by animateColorAsState(target.modalSurface, spec, label = "theme_modal")

    val connBg by animateColorAsState(target.glyphFills.connection.container, spec, label = "glyph_conn_bg")
    val connFg by animateColorAsState(target.glyphFills.connection.content, spec, label = "glyph_conn_fg")
    val dataBg by animateColorAsState(target.glyphFills.data.container, spec, label = "glyph_data_bg")
    val dataFg by animateColorAsState(target.glyphFills.data.content, spec, label = "glyph_data_fg")
    val setBg by animateColorAsState(target.glyphFills.settings.container, spec, label = "glyph_set_bg")
    val setFg by animateColorAsState(target.glyphFills.settings.content, spec, label = "glyph_set_fg")
    val sysBg by animateColorAsState(target.glyphFills.system.container, spec, label = "glyph_sys_bg")
    val sysFg by animateColorAsState(target.glyphFills.system.content, spec, label = "glyph_sys_fg")

    return GlassColorPalette(
        dark = target.dark,
        pureBlack = target.pureBlack,
        background = background,
        card = card,
        cardBorder = cardBorder,
        inputFill = inputFill,
        secondaryFill = secondaryFill,
        trackFill = trackFill,
        segmentThumb = segmentThumb,
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        destructive = destructive,
        onDestructive = target.onDestructive,
        success = success,
        warning = warning,
        onBackground = onBackground,
        onSurface = onSurface,
        onSurfaceSecondary = onSurfaceSecondary,
        onSurfaceTertiary = onSurfaceTertiary,
        divider = divider,
        scrim = scrim,
        dockSurface = dockSurface,
        modalSurface = modalSurface,
        glyphFills = GlyphFills(
            connection = GlyphFillPair(connBg, connFg),
            data = GlyphFillPair(dataBg, dataFg),
            settings = GlyphFillPair(setBg, setFg),
            system = GlyphFillPair(sysBg, sysFg),
        ),
    )
}

@Composable
fun LiquidGlassTheme(
    dark: Boolean,
    pureBlack: Boolean = false,
    seedColorArgb: Int = ThemeDefaults.DEFAULT_PRIMARY_COLOR,
    colorStyle: ThemeColorStyle = ThemeDefaults.DEFAULT_COLOR_STYLE,
    glassMode: LiquidGlassMode = LiquidGlassMode.ULTRA,
    filledListIcons: Boolean = true,
    fontFamily: FontFamily = FontFamily.Default,
    pageBackdrop: Backdrop = emptyBackdrop(),
    overlayHost: GlassOverlayHostState? = null,
    content: @Composable () -> Unit,
) {
    val targetPalette = remember(dark, pureBlack, seedColorArgb, colorStyle) {
        HctColorEngine.buildPalette(
            dark = dark,
            pureBlack = pureBlack,
            seedArgb = seedColorArgb,
            style = colorStyle,
        )
    }
    val palette = rememberAnimatedPalette(targetPalette)
    CompositionLocalProvider(
        LocalGlassPalette provides palette,
        LocalLiquidGlassMode provides glassMode,
        LocalFilledListIcons provides filledListIcons,
        LocalGlassFontFamily provides fontFamily,
        LocalPageBackdrop provides pageBackdrop,
        LocalGlassOverlayHost provides overlayHost,
        content = content,
    )
}
