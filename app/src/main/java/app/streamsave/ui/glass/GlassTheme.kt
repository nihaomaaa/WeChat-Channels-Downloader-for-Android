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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangle

@Immutable
data class GlassColorPalette(
    val dark: Boolean,
    val background: Color,
    val card: Color,
    val cardBorder: Color,
    val inputFill: Color,
    val secondaryFill: Color,
    val trackFill: Color,
    val segmentThumb: Color,
    val primary: Color,
    val onPrimary: Color,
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
)

val LightGlassPalette = GlassColorPalette(
    dark = false,
    background = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    cardBorder = Color(0x0D000000),
    inputFill = Color(0xFFF2F2F7),
    secondaryFill = Color(0xFFE9E9EE),
    trackFill = Color(0xFFE5E5EA),
    segmentThumb = Color(0xFFFFFFFF),
    primary = Color(0xFF0088FF),
    onPrimary = Color(0xFFFFFFFF),
    destructive = Color(0xFFFF383C),
    onDestructive = Color(0xFFFFFFFF),
    success = Color(0xFF34C759),
    warning = Color(0xFFFF9500),
    onBackground = Color(0xFF000000),
    onSurface = Color(0xFF1C1C1E),
    onSurfaceSecondary = Color(0xFF6C6C70),
    onSurfaceTertiary = Color(0xFF8E8E93),
    divider = Color(0x18000000),
    scrim = Color(0x4D000000),
    dockSurface = Color(0x9EF9F9FB),
    modalSurface = Color(0xB8FAFAFC),
)

val DarkGlassPalette = GlassColorPalette(
    dark = true,
    background = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    cardBorder = Color(0x18FFFFFF),
    inputFill = Color(0xFF2C2C2E),
    secondaryFill = Color(0xFF2C2C2E),
    trackFill = Color(0xFF2C2C2E),
    segmentThumb = Color(0xFF48484A),
    primary = Color(0xFF0091FF),
    onPrimary = Color(0xFFFFFFFF),
    destructive = Color(0xFFFF4245),
    onDestructive = Color(0xFFFFFFFF),
    success = Color(0xFF30D158),
    warning = Color(0xFFFF9F0A),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFF2F2F7),
    onSurfaceSecondary = Color(0xFF98989F),
    onSurfaceTertiary = Color(0xFF636366),
    divider = Color(0x22FFFFFF),
    scrim = Color(0x88000000),
    dockSurface = Color(0x8A1A1A1E),
    modalSurface = Color(0xA81C1C1E),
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
 * Non-static CompositionLocal so animated Light <-> Dark theme transitions smoothly update
 * ONLY color readers at 120fps without invalidating or resetting scroll/backdrop state!
 */
val LocalGlassPalette = compositionLocalOf { LightGlassPalette }
val LocalPageBackdrop = staticCompositionLocalOf<Backdrop> { emptyBackdrop() }
val LocalGlassOverlayHost = staticCompositionLocalOf<GlassOverlayHostState?> { null }

@Composable
private fun rememberAnimatedPalette(dark: Boolean): GlassColorPalette {
    val target = if (dark) DarkGlassPalette else LightGlassPalette
    val spec = tween<Color>(durationMillis = 280, easing = LiquidGlassEasings.OutQuint)
    val background by animateColorAsState(target.background, spec, label = "theme_bg")
    val card by animateColorAsState(target.card, spec, label = "theme_card")
    val cardBorder by animateColorAsState(target.cardBorder, spec, label = "theme_card_border")
    val inputFill by animateColorAsState(target.inputFill, spec, label = "theme_input")
    val secondaryFill by animateColorAsState(target.secondaryFill, spec, label = "theme_secondary")
    val trackFill by animateColorAsState(target.trackFill, spec, label = "theme_track")
    val segmentThumb by animateColorAsState(target.segmentThumb, spec, label = "theme_thumb")
    val primary by animateColorAsState(target.primary, spec, label = "theme_primary")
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

    return GlassColorPalette(
        dark = dark,
        background = background,
        card = card,
        cardBorder = cardBorder,
        inputFill = inputFill,
        secondaryFill = secondaryFill,
        trackFill = trackFill,
        segmentThumb = segmentThumb,
        primary = primary,
        onPrimary = target.onPrimary,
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
    )
}

@Composable
fun LiquidGlassTheme(
    dark: Boolean,
    pageBackdrop: Backdrop = emptyBackdrop(),
    overlayHost: GlassOverlayHostState? = null,
    content: @Composable () -> Unit,
) {
    val palette = rememberAnimatedPalette(dark)
    CompositionLocalProvider(
        LocalGlassPalette provides palette,
        LocalPageBackdrop provides pageBackdrop,
        LocalGlassOverlayHost provides overlayHost,
        content = content,
    )
}
