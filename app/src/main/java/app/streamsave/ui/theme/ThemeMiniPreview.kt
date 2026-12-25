package app.streamsave.ui.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.streamsave.data.LiquidGlassMode
import app.streamsave.data.Settings
import app.streamsave.data.TabAnimationMode
import app.streamsave.data.ThemeColorStyle
import app.streamsave.ui.glass.GlassColorPalette
import app.streamsave.ui.glass.GlassIcon
import app.streamsave.ui.glass.GlassShapes
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.HctColorEngine
import app.streamsave.ui.glass.LiquidGlassEasings
import app.streamsave.ui.glass.LocalGlassPalette
import app.streamsave.ui.glass.SystemFontCatalog
import kotlin.math.roundToInt

/**
 * Draws the miniature vector phone UI matching FlClash / StreamSave preview aesthetics:
 * status pill, hero card + primary circle button, sparkline cards, 3-segment pill, switch row,
 * and floating or fixed bottom navigation bar with optional Liquid Glass refraction sheen.
 */
internal fun DrawScope.drawMiniPhoneScreen(
    palette: GlassColorPalette,
    floatingBar: Boolean,
    glassMode: LiquidGlassMode,
    activeTab: Int = 0,
    tabSlideOffset: Float = 0f,
    tabFadeAlpha: Float = 1f,
) {
    val w = size.width
    val h = size.height
    val u = w / 20f

    // Background canvas
    drawRect(color = palette.background)

    // Top status pill & dot
    drawRoundRect(
        color = palette.onSurfaceTertiary.copy(alpha = 0.45f),
        topLeft = Offset(u * 1.3f, u * 1.1f),
        size = Size(u * 5.8f, u * 1.1f),
        cornerRadius = CornerRadius(u * 0.55f, u * 0.55f),
    )
    drawCircle(
        color = palette.secondaryFill,
        radius = u * 0.72f,
        center = Offset(w - u * 2.0f, u * 1.65f),
    )

    val contentTop = u * 3.1f
    val pad = u * 1.1f
    val cardW = w - pad * 2f

    fun drawPageCards(offsetX: Float, alpha: Float, pageIndex: Int) {
        if (alpha <= 0.02f) return
        val cardColor = palette.card.copy(alpha = palette.card.alpha * alpha)
        val inputColor = palette.inputFill.copy(alpha = palette.inputFill.alpha * alpha)
        val textMain = palette.onSurface.copy(alpha = 0.62f * alpha)
        val textSub = palette.onSurfaceTertiary.copy(alpha = 0.45f * alpha)
        val primary = palette.primary.copy(alpha = alpha)
        val onPrimary = palette.onPrimary.copy(alpha = alpha)
        val borderColor = palette.cardBorder.copy(alpha = palette.cardBorder.alpha * alpha)

        when (pageIndex % 3) {
            0 -> {
                // Hero card with primary action droplet
                val heroH = u * 5.6f
                drawRoundRect(
                    color = cardColor,
                    topLeft = Offset(pad + offsetX, contentTop),
                    size = Size(cardW, heroH),
                    cornerRadius = CornerRadius(u * 1.4f, u * 1.4f),
                )
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(pad + offsetX, contentTop),
                    size = Size(cardW, heroH),
                    cornerRadius = CornerRadius(u * 1.4f, u * 1.4f),
                    style = Stroke(width = 0.6f),
                )
                drawCircle(
                    color = textSub,
                    radius = u * 0.65f,
                    center = Offset(pad + offsetX + u * 1.6f, contentTop + u * 1.5f),
                )
                drawRoundRect(
                    color = textMain,
                    topLeft = Offset(pad + offsetX + u * 2.8f, contentTop + u * 1.1f),
                    size = Size(u * 4.5f, u * 0.85f),
                    cornerRadius = CornerRadius(u * 0.4f, u * 0.4f),
                )
                drawRoundRect(
                    color = textSub,
                    topLeft = Offset(pad + offsetX + u * 1.1f, contentTop + u * 3.1f),
                    size = Size(u * 5.2f, u * 0.7f),
                    cornerRadius = CornerRadius(u * 0.35f, u * 0.35f),
                )
                // Primary play/download circle
                val circleR = u * 1.75f
                val circleCx = pad + offsetX + cardW - u * 2.7f
                val circleCy = contentTop + heroH * 0.5f
                drawCircle(
                    color = primary.copy(alpha = 0.22f * alpha),
                    radius = circleR * 1.28f,
                    center = Offset(circleCx, circleCy),
                )
                drawCircle(
                    color = primary,
                    radius = circleR,
                    center = Offset(circleCx, circleCy),
                )
                drawRoundRect(
                    color = onPrimary,
                    topLeft = Offset(circleCx - u * 0.45f, circleCy - u * 0.65f),
                    size = Size(u * 0.32f, u * 1.3f),
                    cornerRadius = CornerRadius(u * 0.16f, u * 0.16f),
                )
                drawRoundRect(
                    color = onPrimary,
                    topLeft = Offset(circleCx + u * 0.13f, circleCy - u * 0.65f),
                    size = Size(u * 0.32f, u * 1.3f),
                    cornerRadius = CornerRadius(u * 0.16f, u * 0.16f),
                )

                // Twin sparkline / media preview card
                val row2Top = contentTop + heroH + u * 1.0f
                val row2H = u * 5.2f
                drawRoundRect(
                    color = cardColor,
                    topLeft = Offset(pad + offsetX, row2Top),
                    size = Size(cardW, row2H),
                    cornerRadius = CornerRadius(u * 1.4f, u * 1.4f),
                )
                val halfW = (cardW - u * 2.4f) / 2f
                for (col in 0..1) {
                    val bx = pad + offsetX + u * 0.8f + col * (halfW + u * 0.8f)
                    val by = row2Top + u * 1.5f
                    val bh = row2H - u * 2.2f
                    drawRoundRect(
                        color = inputColor,
                        topLeft = Offset(bx, by),
                        size = Size(halfW, bh),
                        cornerRadius = CornerRadius(u * 0.8f, u * 0.8f),
                    )
                    val wave = Path().apply {
                        moveTo(bx + u * 0.4f, by + bh * 0.72f)
                        cubicTo(
                            bx + halfW * 0.35f, by + bh * (if (col == 0) 0.15f else 0.45f),
                            bx + halfW * 0.65f, by + bh * (if (col == 0) 0.90f else 0.25f),
                            bx + halfW - u * 0.4f, by + bh * 0.58f,
                        )
                    }
                    drawPath(
                        path = wave,
                        color = primary.copy(alpha = 0.85f * alpha),
                        style = Stroke(width = (u * 0.24f).coerceAtLeast(1f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                // 3-segment control pill
                val segTop = row2Top + row2H + u * 1.0f
                val segH = u * 3.0f
                drawRoundRect(
                    color = cardColor,
                    topLeft = Offset(pad + offsetX, segTop),
                    size = Size(cardW, segH),
                    cornerRadius = CornerRadius(u * 1.2f, u * 1.2f),
                )
                val segInnerW = (cardW - u * 1.8f) / 3f
                drawRoundRect(
                    color = primary,
                    topLeft = Offset(pad + offsetX + u * 0.7f, segTop + u * 0.7f),
                    size = Size(segInnerW, segH - u * 1.4f),
                    cornerRadius = CornerRadius(u * 0.8f, u * 0.8f),
                )
                drawCircle(
                    color = onPrimary,
                    radius = u * 0.3f,
                    center = Offset(pad + offsetX + u * 0.7f + segInnerW * 0.5f, segTop + segH * 0.5f),
                )
                for (i in 1..2) {
                    drawRoundRect(
                        color = inputColor,
                        topLeft = Offset(pad + offsetX + u * 0.7f + i * (segInnerW + u * 0.2f), segTop + u * 0.7f),
                        size = Size(segInnerW, segH - u * 1.4f),
                        cornerRadius = CornerRadius(u * 0.8f, u * 0.8f),
                    )
                }

                // Toggle row card
                val swTop = segTop + segH + u * 1.0f
                val swH = u * 3.0f
                drawRoundRect(
                    color = cardColor,
                    topLeft = Offset(pad + offsetX, swTop),
                    size = Size(cardW, swH),
                    cornerRadius = CornerRadius(u * 1.2f, u * 1.2f),
                )
                drawCircle(
                    color = primary,
                    radius = u * 0.82f,
                    center = Offset(pad + offsetX + u * 1.8f, swTop + swH * 0.5f),
                )
                drawRoundRect(
                    color = textSub,
                    topLeft = Offset(pad + offsetX + u * 3.2f, swTop + swH * 0.5f - u * 0.32f),
                    size = Size(u * 3.6f, u * 0.64f),
                    cornerRadius = CornerRadius(u * 0.32f, u * 0.32f),
                )
                // Mini active switch
                val swW = u * 3.1f
                val swTrackH = u * 1.55f
                val swX = pad + offsetX + cardW - swW - u * 0.9f
                val swY = swTop + (swH - swTrackH) * 0.5f
                drawRoundRect(
                    color = primary,
                    topLeft = Offset(swX, swY),
                    size = Size(swW, swTrackH),
                    cornerRadius = CornerRadius(swTrackH * 0.5f, swTrackH * 0.5f),
                )
                drawCircle(
                    color = onPrimary,
                    radius = swTrackH * 0.38f,
                    center = Offset(swX + swW - swTrackH * 0.5f, swY + swTrackH * 0.5f),
                )

                // Bottom filler card (partially behind floating bar so glass translucency reads!)
                val fTop = swTop + swH + u * 1.0f
                drawRoundRect(
                    color = cardColor,
                    topLeft = Offset(pad + offsetX, fTop),
                    size = Size(cardW, u * 4.2f),
                    cornerRadius = CornerRadius(u * 1.2f, u * 1.2f),
                )
            }
            1 -> {
                // History list cards
                var y = contentTop
                repeat(4) { i ->
                    val itemH = u * 4.4f
                    drawRoundRect(
                        color = cardColor,
                        topLeft = Offset(pad + offsetX, y),
                        size = Size(cardW, itemH),
                        cornerRadius = CornerRadius(u * 1.3f, u * 1.3f),
                    )
                    drawRoundRect(
                        color = if (i == 0) primary.copy(alpha = 0.25f * alpha) else inputColor,
                        topLeft = Offset(pad + offsetX + u * 0.9f, y + u * 0.8f),
                        size = Size(u * 3.2f, itemH - u * 1.6f),
                        cornerRadius = CornerRadius(u * 0.7f, u * 0.7f),
                    )
                    drawRoundRect(
                        color = textMain,
                        topLeft = Offset(pad + offsetX + u * 4.8f, y + u * 1.2f),
                        size = Size(u * 7.6f, u * 0.85f),
                        cornerRadius = CornerRadius(u * 0.4f, u * 0.4f),
                    )
                    drawRoundRect(
                        color = textSub,
                        topLeft = Offset(pad + offsetX + u * 4.8f, y + u * 2.6f),
                        size = Size(u * 5.0f, u * 0.65f),
                        cornerRadius = CornerRadius(u * 0.32f, u * 0.32f),
                    )
                    y += itemH + u * 0.9f
                }
            }
            else -> {
                // Grouped Settings rows with colored badges
                var y = contentTop
                val badgeColors = listOf(
                    palette.glyphFills.connection.container,
                    palette.glyphFills.data.container,
                    palette.glyphFills.settings.container,
                    palette.glyphFills.system.container,
                )
                drawRoundRect(
                    color = cardColor,
                    topLeft = Offset(pad + offsetX, y),
                    size = Size(cardW, u * 11.4f),
                    cornerRadius = CornerRadius(u * 1.4f, u * 1.4f),
                )
                for (row in 0..3) {
                    val ry = y + u * (1.2f + row * 2.6f)
                    drawRoundRect(
                        color = badgeColors[row].copy(alpha = alpha),
                        topLeft = Offset(pad + offsetX + u * 1.1f, ry),
                        size = Size(u * 1.8f, u * 1.8f),
                        cornerRadius = CornerRadius(u * 0.5f, u * 0.5f),
                    )
                    drawRoundRect(
                        color = textMain,
                        topLeft = Offset(pad + offsetX + u * 3.7f, ry + u * 0.45f),
                        size = Size(u * (5.2f + (row % 2) * 2.2f), u * 0.8f),
                        cornerRadius = CornerRadius(u * 0.4f, u * 0.4f),
                    )
                }
                y += u * 12.6f
                drawRoundRect(
                    color = cardColor,
                    topLeft = Offset(pad + offsetX, y),
                    size = Size(cardW, u * 6.2f),
                    cornerRadius = CornerRadius(u * 1.4f, u * 1.4f),
                )
                for (row in 0..1) {
                    val ry = y + u * (1.1f + row * 2.6f)
                    drawRoundRect(
                        color = badgeColors[3].copy(alpha = alpha),
                        topLeft = Offset(pad + offsetX + u * 1.1f, ry),
                        size = Size(u * 1.8f, u * 1.8f),
                        cornerRadius = CornerRadius(u * 0.5f, u * 0.5f),
                    )
                    drawRoundRect(
                        color = textMain,
                        topLeft = Offset(pad + offsetX + u * 3.7f, ry + u * 0.45f),
                        size = Size(u * 5.8f, u * 0.8f),
                        cornerRadius = CornerRadius(u * 0.4f, u * 0.4f),
                    )
                }
            }
        }
    }

    drawPageCards(offsetX = tabSlideOffset * w, alpha = tabFadeAlpha, pageIndex = activeTab)

    // Bottom Navigation Bar (Floating Liquid Pill vs Fixed Docked)
    if (floatingBar) {
        val barMargin = u * 1.1f
        val barH = u * 3.2f
        val barTop = h - barH - u * 1.3f
        val barW = w - barMargin * 2f
        val barRadius = barH * 0.5f

        val barFill = when (glassMode) {
            LiquidGlassMode.NONE -> palette.card
            LiquidGlassMode.STANDARD -> palette.dockSurface.copy(alpha = if (palette.dark) 0.76f else 0.82f)
            LiquidGlassMode.ULTRA -> palette.dockSurface.copy(alpha = if (palette.dark) 0.62f else 0.70f)
        }
        drawRoundRect(
            color = barFill,
            topLeft = Offset(barMargin, barTop),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barRadius, barRadius),
        )
        // Liquid glass specular rim highlight (strongest in ULTRA, subtle in STANDARD, hairline in NONE)
        val rimBrush = when (glassMode) {
            LiquidGlassMode.ULTRA -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (palette.dark) 0.50f else 0.85f),
                    palette.primary.copy(alpha = 0.25f),
                    Color.White.copy(alpha = if (palette.dark) 0.22f else 0.45f),
                ),
                start = Offset(barMargin, barTop),
                end = Offset(barMargin + barW, barTop + barH),
            )
            LiquidGlassMode.STANDARD -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (palette.dark) 0.28f else 0.55f),
                    Color.White.copy(alpha = if (palette.dark) 0.10f else 0.25f),
                ),
                start = Offset(barMargin, barTop),
                end = Offset(barMargin + barW, barTop + barH),
            )
            LiquidGlassMode.NONE -> Brush.linearGradient(listOf(palette.cardBorder, palette.cardBorder))
        }
        drawRoundRect(
            brush = rimBrush,
            topLeft = Offset(barMargin, barTop),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barRadius, barRadius),
            style = Stroke(width = if (glassMode == LiquidGlassMode.ULTRA) 1.3f else 0.8f),
        )

        val tabCount = 3
        val cellW = (barW - u * 0.8f) / tabCount
        val selIdx = activeTab.coerceIn(0, tabCount - 1)
        val pillX = barMargin + u * 0.4f + selIdx * cellW
        drawRoundRect(
            color = palette.primary.copy(alpha = if (glassMode == LiquidGlassMode.ULTRA) 0.28f else 0.18f),
            topLeft = Offset(pillX, barTop + u * 0.35f),
            size = Size(cellW, barH - u * 0.7f),
            cornerRadius = CornerRadius((barH - u * 0.7f) * 0.5f, (barH - u * 0.7f) * 0.5f),
        )
        for (i in 0 until tabCount) {
            val cx = barMargin + u * 0.4f + (i + 0.5f) * cellW
            val color = if (i == selIdx) palette.primary else palette.onSurfaceSecondary.copy(alpha = 0.75f)
            drawCircle(color = color, radius = u * 0.55f, center = Offset(cx, barTop + barH * 0.42f))
            drawRoundRect(
                color = color.copy(alpha = 0.75f),
                topLeft = Offset(cx - u * 0.9f, barTop + barH * 0.68f),
                size = Size(u * 1.8f, u * 0.32f),
                cornerRadius = CornerRadius(u * 0.16f, u * 0.16f),
            )
        }
    } else {
        // Fixed docked bottom navigation bar
        val barH = u * 4.1f
        val barTop = h - barH
        drawRect(
            color = palette.card,
            topLeft = Offset(0f, barTop),
            size = Size(w, barH),
        )
        drawLine(
            color = palette.divider,
            start = Offset(0f, barTop),
            end = Offset(w, barTop),
            strokeWidth = 0.8f,
        )
        val tabCount = 3
        val cellW = w / tabCount
        val selIdx = activeTab.coerceIn(0, tabCount - 1)
        for (i in 0 until tabCount) {
            val cx = (i + 0.5f) * cellW
            val isSel = i == selIdx
            if (isSel) {
                drawRoundRect(
                    color = palette.primary.copy(alpha = if (palette.dark) 0.26f else 0.16f),
                    topLeft = Offset(cx - u * 1.7f, barTop + u * 0.55f),
                    size = Size(u * 3.4f, u * 1.55f),
                    cornerRadius = CornerRadius(u * 0.78f, u * 0.78f),
                )
            }
            val color = if (isSel) palette.primary else palette.onSurfaceSecondary.copy(alpha = 0.75f)
            drawCircle(color = color, radius = u * 0.52f, center = Offset(cx, barTop + u * 1.32f))
            drawRoundRect(
                color = color.copy(alpha = 0.75f),
                topLeft = Offset(cx - u * 0.85f, barTop + u * 2.65f),
                size = Size(u * 1.7f, u * 0.32f),
                cornerRadius = CornerRadius(u * 0.16f, u * 0.16f),
            )
        }
    }
}

/**
 * Compact 44×30dp thumbnail cropping the lower portion of the mini phone mockup where the setting differs.
 */
@Composable
fun MiniScreenThumb(
    palette: GlassColorPalette,
    floatingBar: Boolean,
    glassMode: LiquidGlassMode,
    modifier: Modifier = Modifier,
    tabSlideOffset: Float = 0f,
    tabFadeAlpha: Float = 1f,
) {
    Box(
        modifier = modifier
            .size(width = 44.dp, height = 30.dp)
            .clip(GlassShapes.xs)
            .border(0.6.dp, LocalGlassPalette.current.cardBorder, GlassShapes.xs)
            .clipToBounds(),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .align(Alignment.BottomCenter),
        ) {
            drawMiniPhoneScreen(
                palette = palette,
                floatingBar = floatingBar,
                glassMode = glassMode,
                activeTab = 0,
                tabSlideOffset = tabSlideOffset,
                tabFadeAlpha = tabFadeAlpha,
            )
        }
    }
}

/**
 * Diagonal Light/Dark split thumbnail for "自动" (`ThemeMode.SYSTEM`) matching Image 3 1:1.
 */
@Composable
fun MiniSplitScreenThumb(
    lightPalette: GlassColorPalette,
    darkPalette: GlassColorPalette,
    floatingBar: Boolean,
    glassMode: LiquidGlassMode,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(width = 44.dp, height = 30.dp)
            .clip(GlassShapes.xs)
            .border(0.6.dp, LocalGlassPalette.current.cardBorder, GlassShapes.xs)
            .clipToBounds(),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .align(Alignment.BottomCenter),
        ) {
            // Base dark bottom-right half
            drawMiniPhoneScreen(
                palette = darkPalette,
                floatingBar = floatingBar,
                glassMode = glassMode,
            )
            // Diagonal clip for light top-left half: (0.72w, cropTop) -> (0.32w, bottom)
            val cropTop = size.height - 30.dp.toPx()
            val lightPath = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width * 0.72f, cropTop)
                lineTo(size.width * 0.32f, size.height)
                lineTo(0f, size.height)
                close()
            }
            clipPath(lightPath) {
                drawMiniPhoneScreen(
                    palette = lightPalette,
                    floatingBar = floatingBar,
                    glassMode = glassMode,
                )
            }
        }
    }
}

/**
 * Interactive top hero live preview on the Theme screen (exact 1:1 layout from Image 3):
 * - Left: 120dp 9:17 tappable phone mockup with animated palette, floating/fixed bar, glass mode,
 *   and live tab transition (auto-advances when user switches `选项卡动画`!).
 * - Right: Large `Aa` in active font + font name + 3 live status pills (`配色风格`, `底栏`, `文本缩放`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeLivePreviewCard(
    settings: Settings,
    effectiveFontScale: Float,
    activeFontFamily: FontFamily,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    var previewTab by remember { mutableIntStateOf(0) }
    var lastTabAnim by remember { mutableIntStateOf(settings.tabAnimation.ordinal) }

    // Immediately demonstrate tab transition whenever user switches `滑动` <-> `淡入`
    LaunchedEffect(settings.tabAnimation) {
        if (lastTabAnim != settings.tabAnimation.ordinal) {
            lastTabAnim = settings.tabAnimation.ordinal
            previewTab = (previewTab + 1) % 3
        }
    }

    val fontLabel = SystemFontCatalog.displayNameFor(settings.fontFamily)
    val scalePercent = "${(effectiveFontScale * 100f).roundToInt()}%"

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        val horizontal = maxWidth >= 290.dp

        @Composable
        fun PhoneMockup() {
            Box(
                modifier = Modifier
                    .width(120.dp)
                    .aspectRatio(9f / 17f)
                    .shadow(
                        elevation = 16.dp,
                        shape = GlassShapes.card,
                        ambientColor = Color.Black.copy(alpha = if (palette.dark) 0.55f else 0.14f),
                        spotColor = Color.Black.copy(alpha = if (palette.dark) 0.55f else 0.16f),
                    )
                    .clip(GlassShapes.card)
                    .background(palette.background)
                    .border(0.75.dp, palette.cardBorder, GlassShapes.card),
            ) {
                AnimatedContent(
                    targetState = previewTab,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (settings.tabAnimation == TabAnimationMode.SLIDE) {
                            val dir = if (targetState > initialState || (initialState == 2 && targetState == 0)) 1 else -1
                            (slideInHorizontally(tween(280, easing = LiquidGlassEasings.OutQuint)) { it * dir } +
                                fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(tween(260, easing = LiquidGlassEasings.OutQuint)) { -it * dir } +
                                    fadeOut(tween(180)))
                        } else {
                            fadeIn(tween(240, easing = LiquidGlassEasings.OutQuint)) togetherWith
                                fadeOut(tween(180, easing = LiquidGlassEasings.OutQuint))
                        }
                    },
                    label = "preview_phone_tab",
                ) { tabIdx ->
                    Canvas(Modifier.fillMaxSize()) {
                        drawMiniPhoneScreen(
                            palette = palette,
                            floatingBar = settings.floatingBottomBar,
                            glassMode = settings.glassMode,
                            activeTab = tabIdx,
                        )
                    }
                }

                // Tappable bottom zone so users can test tab transitions live inside the mockup!
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(32.dp),
                ) {
                    repeat(3) { idx ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    if (previewTab != idx) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        previewTab = idx
                                    }
                                },
                        )
                    }
                }
            }
        }

        @Composable
        fun SummaryInfo(modifier: Modifier = Modifier) {
            Column(
                modifier = modifier,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GlassText(
                        text = "Aa",
                        style = GlassTypography.largeTitle.copy(
                            fontSize = 44.sp,
                            lineHeight = 48.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = activeFontFamily,
                        ),
                        color = palette.onBackground,
                    )
                    GlassText(
                        text = fontLabel,
                        modifier = Modifier.padding(bottom = 7.dp),
                        style = GlassTypography.subheadline,
                        color = palette.onSurfaceSecondary,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Pill 1: Color style
                    SummaryPill {
                        val dotColor by animateColorAsState(
                            palette.primary,
                            tween(240, easing = LiquidGlassEasings.OutQuint),
                            label = "summary_dot",
                        )
                        Box(
                            Modifier
                                .size(15.dp)
                                .clip(GlassShapes.capsule)
                                .background(dotColor),
                        )
                        GlassText(
                            text = settings.colorStyle.label,
                            style = GlassTypography.footnote.copy(fontWeight = FontWeight.Medium),
                            color = palette.onSurface,
                        )
                    }

                    // Pill 2: Floating / Fixed bar mini pictogram
                    SummaryPill {
                        MiniBarGlyph(floating = settings.floatingBottomBar, palette = palette)
                        GlassText(
                            text = if (settings.floatingBottomBar) "悬浮" else "固定",
                            style = GlassTypography.footnote.copy(fontWeight = FontWeight.Medium),
                            color = palette.onSurface,
                        )
                    }

                    // Pill 3: Text scale
                    SummaryPill {
                        GlassIcon(
                            imageVector = Icons.Rounded.FormatSize,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = palette.onSurface,
                        )
                        GlassText(
                            text = scalePercent,
                            style = GlassTypography.footnote.copy(fontWeight = FontWeight.Medium),
                            color = palette.onSurface,
                        )
                    }
                }
            }
        }

        if (horizontal) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                PhoneMockup()
                SummaryInfo(Modifier.weight(1f))
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                PhoneMockup()
                SummaryInfo()
            }
        }
    }
}

@Composable
private fun SummaryPill(content: @Composable () -> Unit) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .clip(GlassShapes.capsule)
            .background(palette.card)
            .border(0.6.dp, palette.cardBorder, GlassShapes.capsule)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        content()
    }
}

@Composable
private fun MiniBarGlyph(floating: Boolean, palette: GlassColorPalette) {
    Canvas(
        modifier = Modifier
            .size(width = 26.dp, height = 14.dp)
            .clip(GlassShapes.xs),
    ) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = palette.inputFill,
            size = size,
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
        val barH = 6.dp.toPx()
        val barW = if (floating) w * 0.82f else w
        val barX = (w - barW) * 0.5f
        val barY = if (floating) (h - barH) * 0.5f else h - barH
        val barR = if (floating) barH * 0.5f else 0f
        drawRoundRect(
            color = palette.background,
            topLeft = Offset(barX, barY),
            size = Size(barW, barH),
            cornerRadius = CornerRadius(barR, barR),
        )
        val dots = 4
        val step = barW / (dots + 1)
        for (i in 0 until dots) {
            val cx = barX + step * (i + 1)
            drawCircle(
                color = if (i == 0) palette.primary else palette.onSurfaceTertiary,
                radius = if (i == 0) 1.5.dp.toPx() else 1.0.dp.toPx(),
                center = Offset(cx, barY + barH * 0.5f),
            )
        }
    }
}

/**
 * Helper to build a full non-animated preview palette for thumbnails & custom color sheet.
 */
@Composable
internal fun rememberPreviewPalette(
    dark: Boolean,
    pureBlack: Boolean,
    seedArgb: Int,
    style: ThemeColorStyle,
): GlassColorPalette = remember(dark, pureBlack, seedArgb, style) {
    HctColorEngine.buildPalette(
        dark = dark,
        pureBlack = pureBlack,
        seedArgb = seedArgb,
        style = style,
    )
}
