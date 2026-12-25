package app.streamsave.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import app.streamsave.data.LiquidGlassMode
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

data class DockDestination(
    val label: String,
    val icon: ImageVector,
)

private val LocalTabMagnifyScale = staticCompositionLocalOf { { 1f } }

/**
 * 120fps Floating Liquid Glass Bottom Bar combining Kyant0's native `vibrancy() + blur() + lens()`
 * GPU pipeline with bilalgursen/liquid-glass `GlassLens` spring dynamics (`SPRINGS.slide`,
 * `SPRINGS.drag`, `SPRINGS.press`, `TRAVEL_W = +12%`, `TRAVEL_H = +26%`, clear lens until within 6%
 * of destination, then settling smoothly back into the pill).
 * Adapts cleanly across all 3 `LiquidGlassMode` tiers (`NONE`, `STANDARD`, `ULTRA`).
 */
@Composable
fun LiquidBottomBar(
    destinations: List<DockDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: Backdrop = LocalPageBackdrop.current,
    modifier: Modifier = Modifier,
) {
    if (destinations.isEmpty()) return
    val palette = LocalGlassPalette.current
    val glassMode = LocalLiquidGlassMode.current
    val haptic = LocalHapticFeedback.current
    val isLightTheme = !palette.dark
    val tabsCount = destinations.size
    val clampedSelected = selectedIndex.coerceIn(0, tabsCount - 1)

    val accentColor = palette.primary
    val idleIconColor = if (isLightTheme) Color(0xFF1C1C1E) else Color(0xFFE5E5EA)
    val containerColor = palette.dockSurface
    val tabsBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .widthIn(max = 368.dp)
            .fillMaxWidth()
            .testTag("liquid_navigation"),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val barHorizontalPadPx = with(density) { 4.dp.toPx() }
        val innerWidthPx = (constraints.maxWidth.toFloat() - barHorizontalPadPx * 2f).coerceAtLeast(1f)
        val tabWidth = innerWidthPx / tabsCount

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth.coerceAtLeast(1)).fastCoerceIn(-1f, 1f)
                with(density) {
                    6f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        var currentIndex by remember { mutableIntStateOf(clampedSelected) }

        val dampedDragAnimation = remember(animationScope, tabsCount) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = clampedSelected.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScaleX = 1.12f,
                pressedScaleY = 1.26f,
                slideSpring = SpringConfig.Slide,
                dragSpring = SpringConfig.Drag,
                pressSpring = SpringConfig.Press,
                travelSettleFraction = 0.06f,
            )
        }

        fun selectTab(idx: Int) {
            val clamped = idx.coerceIn(0, tabsCount - 1)
            if (clamped != currentIndex) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentIndex = clamped
                dampedDragAnimation.animateToValue(clamped.toFloat())
                onSelect(clamped)
            } else {
                dampedDragAnimation.animateToValue(clamped.toFloat())
            }
        }

        LaunchedEffect(clampedSelected) {
            if (currentIndex != clampedSelected) {
                currentIndex = clampedSelected
                dampedDragAnimation.animateToValue(clampedSelected.toFloat())
            }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + barHorizontalPadPx + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth - barHorizontalPadPx + panelOffset,
                        size.height * 0.5f,
                    )
                },
            )
        }

        val tabsContent: @Composable RowScope.(tinted: Boolean) -> Unit = { tinted ->
            destinations.forEachIndexed { idx, dest ->
                val isSelected = idx == clampedSelected
                val scaleProvider = LocalTabMagnifyScale.current
                val targetColor = when {
                    tinted -> accentColor
                    isSelected -> accentColor
                    else -> idleIconColor
                }
                val itemColor by animateColorAsState(
                    targetValue = targetColor,
                    animationSpec = tween(220, easing = LiquidGlassEasings.OutQuint),
                    label = "tab_tint_$idx",
                )
                Column(
                    modifier = Modifier
                        .clip(Capsule())
                        .then(
                            if (!tinted) {
                                Modifier.semantics(mergeDescendants = true) {
                                    role = Role.Tab
                                    selected = isSelected
                                    onClick {
                                        selectTab(idx)
                                        true
                                    }
                                }
                            } else {
                                Modifier
                            },
                        )
                        .fillMaxHeight()
                        .weight(1f)
                        .graphicsLayer {
                            val s = scaleProvider()
                            scaleX = s
                            scaleY = s
                        },
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GlassIcon(
                        imageVector = dest.icon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = itemColor,
                    )
                    GlassText(
                        text = dest.label,
                        style = GlassTypography.tabLabel,
                        color = itemColor,
                        maxLines = 1,
                    )
                }
            }
        }

        // Unified tap + drag gesture: zero conflict between tapping any tab and sliding the lens across!
        val barGestureModifier = Modifier.pointerInput(tabsCount, tabWidth, isLtr) {
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startX = down.position.x
                val downIdx = (if (isLtr) (startX - barHorizontalPadPx) / tabWidth else (size.width - startX - barHorizontalPadPx) / tabWidth)
                    .toInt()
                    .coerceIn(0, tabsCount - 1)
                var dragged = false
                var dragValue = currentIndex.toFloat()
                var lastRounded = currentIndex
                dampedDragAnimation.press()

                val pid = down.id
                var completedCleanly = false
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == pid } ?: break
                    if (ch.changedToUpIgnoreConsumed() || !ch.pressed) {
                        completedCleanly = ch.changedToUpIgnoreConsumed()
                        break
                    }
                    val totalDx = ch.position.x - startX
                    if (!dragged && abs(totalDx) >= touchSlop) {
                        dragged = true
                        dragValue = ((if (isLtr) ch.position.x - barHorizontalPadPx else size.width - ch.position.x - barHorizontalPadPx) / tabWidth - 0.5f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    }
                    if (dragged) {
                        val deltaX = ch.positionChange().x
                        ch.consume()
                        dragValue = (dragValue + deltaX / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                        val rounded = dragValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                        if (rounded != lastRounded) {
                            lastRounded = rounded
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        dampedDragAnimation.updateValue(dragValue)
                        animationScope.launch {
                            offsetAnimation.snapTo(offsetAnimation.value + deltaX)
                        }
                    }
                }

                animationScope.launch {
                    offsetAnimation.animateTo(0f, SpringConfig.PullRelease.toComposeSpring(0.5f))
                }
                if (completedCleanly) {
                    val finalIdx = if (dragged) dragValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1) else downIdx
                    selectTab(finalIdx)
                } else {
                    dampedDragAnimation.animateToValue(currentIndex.toFloat())
                }
                dampedDragAnimation.release()
            }
        }

        // 1. Main Floating Capsule Bar (adapts smoothly to NONE / STANDARD / ULTRA)
        val barSurfaceModifier = if (glassMode == LiquidGlassMode.NONE) {
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                    val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1.15f)
                    val scale = lerp(1f, 1f + 8f.dp.toPx() / size.width.coerceAtLeast(1f), progress)
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(
                    elevation = 16.dp,
                    shape = GlassShapes.capsule,
                    ambientColor = Color.Black.copy(alpha = if (isLightTheme) 0.12f else 0.48f),
                    spotColor = Color.Black.copy(alpha = if (isLightTheme) 0.14f else 0.50f),
                )
                .clip(GlassShapes.capsule)
                .background(palette.card)
                .border(0.75.dp, palette.cardBorder, GlassShapes.capsule)
        } else {
            val isUltra = glassMode == LiquidGlassMode.ULTRA
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        if (isUltra) vibrancy()
                        blur((if (isUltra) 10f else 8f).dp.toPx())
                        lens((if (isUltra) 20f else 14f).dp.toPx(), (if (isUltra) 24f else 18f).dp.toPx())
                    },
                    highlight = { Highlight.Default.copy(alpha = if (isLightTheme) 0.72f else 0.45f) },
                    shadow = {
                        Shadow(
                            radius = 22.dp,
                            offset = DpOffset(0.dp, 8.dp),
                            color = Color.Black,
                            alpha = if (isLightTheme) 0.10f else 0.42f,
                        )
                    },
                    layerBlock = {
                        val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1.15f)
                        val scale = lerp(1f, 1f + 10f.dp.toPx() / size.width.coerceAtLeast(1f), progress)
                        scaleX = scale
                        scaleY = scale
                    },
                    onDrawSurface = { drawRect(containerColor) },
                )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = barSurfaceModifier
                    .then(interactiveHighlight.modifier)
                    .then(interactiveHighlight.gestureModifier)
                    .then(barGestureModifier)
                    .height(64.dp)
                    .fillMaxWidth()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabsContent(false)
            }

            if (glassMode == LiquidGlassMode.NONE) {
                // Clean solid spring-sliding pill indicator (zero refraction shader)
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .graphicsLayer {
                            translationX =
                                if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                                else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                            val p = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                            scaleX = lerp(1f, 1.05f, p)
                            scaleY = lerp(1f, 1.07f, p)
                        }
                        .clip(GlassShapes.capsule)
                        .background(
                            if (isLightTheme) palette.primary.copy(alpha = 0.12f)
                            else palette.primary.copy(alpha = 0.20f),
                        )
                        .height(56.dp)
                        .fillMaxWidth(1f / tabsCount),
                )
            } else {
                val isUltra = glassMode == LiquidGlassMode.ULTRA
                // 2. Hidden magnified (1.16×) vibrant accent layer captured ONLY for Ultra lifted lens
                if (isUltra) {
                    CompositionLocalProvider(
                        LocalTabMagnifyScale provides { lerp(1f, 1.16f, dampedDragAnimation.pressProgress.coerceIn(0f, 1f)) },
                    ) {
                        Row(
                            modifier = Modifier
                                .clearAndSetSemantics {}
                                .alpha(0f)
                                .layerBackdrop(tabsBackdrop)
                                .graphicsLayer { translationX = panelOffset }
                                .drawBackdrop(
                                    backdrop = backdrop,
                                    shape = { Capsule() },
                                    effects = {
                                        val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                                        vibrancy()
                                        blur(10f.dp.toPx())
                                        lens(20f.dp.toPx() * progress, 24f.dp.toPx() * progress)
                                    },
                                    highlight = {
                                        Highlight.Default.copy(alpha = dampedDragAnimation.pressProgress.coerceIn(0f, 1f))
                                    },
                                    onDrawSurface = { drawRect(containerColor) },
                                )
                                .then(interactiveHighlight.modifier)
                                .height(56.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                                .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            tabsContent(true)
                        }
                    }
                }

                // 3. Lifted Magnifying GlassLens (STANDARD omits chromatic aberration & second lens warp)
                val lensBackdrop = if (isUltra) rememberCombinedBackdrop(backdrop, tabsBackdrop) else backdrop
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .graphicsLayer {
                            translationX =
                                if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                                else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                        }
                        .drawBackdrop(
                            backdrop = lensBackdrop,
                            shape = { Capsule() },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                                lens(
                                    (if (isUltra) 10f else 7f).dp.toPx() * progress,
                                    (if (isUltra) 15f else 11f).dp.toPx() * progress,
                                    chromaticAberration = isUltra,
                                )
                            },
                            highlight = {
                                val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                                Highlight.Default.copy(alpha = progress)
                            },
                            shadow = {
                                val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                                Shadow(
                                    radius = 16.dp,
                                    offset = DpOffset(0.dp, 6.dp),
                                    alpha = progress * if (isLightTheme) 0.14f else 0.40f,
                                )
                            },
                            innerShadow = {
                                val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                                InnerShadow(radius = 8.dp * progress, alpha = progress * 0.6f)
                            },
                            layerBlock = {
                                scaleX = dampedDragAnimation.scaleX
                                scaleY = dampedDragAnimation.scaleY
                            },
                            onDrawSurface = {
                                val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                                drawRect(
                                    if (isLightTheme) Color.Black.copy(alpha = 0.08f * (1f - progress))
                                    else Color.White.copy(alpha = 0.14f * (1f - progress)),
                                )
                            },
                        )
                        .height(56.dp)
                        .fillMaxWidth(1f / tabsCount),
                )
            }
        }
    }
}

/**
 * Fixed Docked Bottom Bar (`底栏 = 固定`), anchored flush to the bottom edge with a smooth
 * bilalgursen-spring pill indicator (`64×32dp` capsule) and tactile press feedback.
 */
@Composable
fun LiquidDockedBottomBar(
    destinations: List<DockDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (destinations.isEmpty()) return
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val clampedSelected = selectedIndex.coerceIn(0, destinations.size - 1)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.card)
            .testTag("liquid_navigation"),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.6.dp)
                .background(palette.divider),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(68.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEachIndexed { idx, dest ->
                val isSelected = idx == clampedSelected
                val pillScale by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0.35f,
                    animationSpec = SpringConfig.Slide.toComposeSpring(0.002f),
                    label = "dock_pill_scale_$idx",
                )
                val pillAlpha by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = tween(220, easing = LiquidGlassEasings.OutQuint),
                    label = "dock_pill_alpha_$idx",
                )
                val iconColor by animateColorAsState(
                    targetValue = if (isSelected) palette.primary else palette.onSurfaceSecondary,
                    animationSpec = tween(220, easing = LiquidGlassEasings.OutQuint),
                    label = "dock_icon_$idx",
                )
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) palette.onSurface else palette.onSurfaceSecondary,
                    animationSpec = tween(220, easing = LiquidGlassEasings.OutQuint),
                    label = "dock_label_$idx",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .tactilePress(pressedScale = 0.94f)
                        .semantics(mergeDescendants = true) {
                            role = Role.Tab
                            selected = isSelected
                            onClick {
                                if (idx != clampedSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(idx)
                                }
                                true
                            }
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (idx != clampedSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    scaleX = pillScale
                                    alpha = pillAlpha
                                }
                                .clip(GlassShapes.capsule)
                                .background(
                                    palette.primary.copy(alpha = if (palette.dark) 0.22f else 0.14f),
                                ),
                        )
                        GlassIcon(
                            imageVector = dest.icon,
                            contentDescription = null,
                            modifier = Modifier.size(23.dp),
                            tint = iconColor,
                        )
                    }
                    GlassText(
                        text = dest.label,
                        style = GlassTypography.tabLabel,
                        color = labelColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
