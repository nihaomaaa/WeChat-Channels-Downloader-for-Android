package app.streamsave.ui.glass

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.streamsave.data.LiquidGlassMode
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign

data class PopoverMenuItem(
    val title: String,
    val subtitle: String = "",
    val icon: ImageVector? = null,
    val selected: Boolean = false,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Registers a bilalgursen/liquid-glass `GlassMenu` (`opening: 'grow'`) popover with the root
 * `LocalGlassOverlayHost`. Unlike naive popups that snap out on dismiss, the root overlay host
 * keeps this menu mounted while it smoothly morphs back into the exact trigger pill rect!
 */
@Composable
fun LiquidPopoverMenu(
    expanded: Boolean,
    anchorBounds: Rect,
    triggerLabel: String,
    triggerDotColor: Color? = null,
    alignEnd: Boolean = false,
    minWidthDp: Dp = 268.dp,
    maxWidthDp: Dp = 324.dp,
    onDismiss: () -> Unit,
    items: List<PopoverMenuItem>,
) {
    val host = LocalGlassOverlayHost.current ?: return
    val currentDismiss by rememberUpdatedState(onDismiss)

    LaunchedEffect(host, expanded, anchorBounds, triggerLabel, triggerDotColor, alignEnd, minWidthDp, maxWidthDp, items) {
        if (expanded) {
            host.popoverSpec = PopoverOverlaySpec(
                expanded = true,
                anchorBounds = anchorBounds,
                triggerLabel = triggerLabel,
                triggerDotColor = triggerDotColor,
                items = items,
                alignEnd = alignEnd,
                minWidthDp = minWidthDp,
                maxWidthDp = maxWidthDp,
                onDismiss = { currentDismiss() },
            )
        } else if (host.popoverSpec != null) {
            host.popoverSpec = host.popoverSpec?.copy(
                expanded = false,
                anchorBounds = if (anchorBounds.width > 0f) anchorBounds else host.popoverSpec!!.anchorBounds,
                triggerLabel = triggerLabel,
                triggerDotColor = triggerDotColor,
            )
        }
    }

    DisposableEffect(host) {
        onDispose {
            host.popoverSpec = host.popoverSpec?.copy(expanded = false)
        }
    }
}

/**
 * Registers a bilalgursen/liquid-glass `GlassDialog` with the root `LocalGlassOverlayHost`.
 * Even when removed from conditional composition (`if (show) LiquidAlertDialog(...)`), the root
 * overlay host smoothly plays the exact 150ms exit sink (`scale -> 0.97`, `opacity -> 0`) before unmounting!
 */
@Composable
fun LiquidAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    message: String,
    backdrop: Backdrop = LocalPageBackdrop.current,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalGlassOverlayHost.current ?: return
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val currentContent by rememberUpdatedState(content)

    LaunchedEffect(host, title, message, backdrop) {
        host.dialogSpec = DialogOverlaySpec(
            visible = true,
            title = title,
            message = message,
            backdrop = backdrop,
            onDismissRequest = { currentDismiss() },
            content = { currentContent() },
        )
    }

    DisposableEffect(host) {
        onDispose {
            host.dialogSpec = host.dialogSpec?.copy(visible = false)
        }
    }
}

/**
 * Root overlay renderer mounted inside `StreamSaveScreen` (same Window as `pageBackdrop`).
 */
@Composable
fun LiquidOverlayHost(host: GlassOverlayHostState) {
    host.popoverSpec?.let { spec ->
        BackHandler(enabled = spec.expanded) { spec.onDismiss() }
        LiquidPopoverMenuBody(
            spec = spec,
            host = host,
            onClosed = {
                host.popoverMorphProgress = 0f
                if (host.popoverSpec?.expanded == false) {
                    host.popoverSpec = null
                }
            },
        )
    }

    host.dialogSpec?.let { spec ->
        BackHandler(enabled = spec.visible) { spec.onDismissRequest() }
        LiquidAlertDialogBody(
            spec = spec,
            onClosed = {
                if (host.dialogSpec?.visible == false) {
                    host.dialogSpec = null
                }
            },
        )
    }
}

private data class AxisMorph(val mid: Float, val half: Float)

private fun morphAxis(c0: Float, h0: Float, c1: Float, h1: Float, e: Float, s: Float): AxisMorph {
    val dh = h1 - h0
    val w = (abs(c1 - c0) / max(abs(dh), 1f)).coerceIn(0f, 1f)
    val q = lerp(e, s, w)
    val half = max(h0 + dh * q, 1f)
    val mid = c0 + (c1 - c0) * e + w * sign(c1 - c0) * dh * (e - q)
    return AxisMorph(mid = mid, half = half)
}

@Composable
private fun LiquidPopoverMenuBody(
    spec: PopoverOverlaySpec,
    host: GlassOverlayHostState,
    onClosed: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val glassMode = LocalLiquidGlassMode.current
    val backdrop = LocalPageBackdrop.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isLight = !palette.dark
    val currentOnClosed by rememberUpdatedState(onClosed)

    val openSpring = remember { ContinuousSpring(0f) }
    val edgeASpring = remember { ContinuousSpring(0f) }
    val sizeASpring = remember { ContinuousSpring(0f) }
    val edgeXSpring = remember { ContinuousSpring(0f) }
    val sizeXSpring = remember { ContinuousSpring(0f) }

    var openVal by remember { mutableFloatStateOf(0f) }
    var edgeAVal by remember { mutableFloatStateOf(0f) }
    var sizeAVal by remember { mutableFloatStateOf(0f) }
    var edgeXVal by remember { mutableFloatStateOf(0f) }
    var sizeXVal by remember { mutableFloatStateOf(0f) }
    var contentAlpha by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(spec.expanded) {
        val goal = if (spec.expanded) 1f else 0f
        if (spec.expanded) {
            openSpring.springTo(1f, SpringConfig.MenuOpen)
            edgeASpring.springTo(1f, SpringConfig.MenuReach)
            sizeASpring.springTo(1f, SpringConfig.MenuSize)
            edgeXSpring.springTo(1f, SpringConfig.MenuReachAcross)
            sizeXSpring.springTo(1f, SpringConfig.MenuSizeAcross)
        } else {
            openSpring.springTo(0f, SpringConfig.MenuClose)
            edgeASpring.springTo(0f, SpringConfig.MenuClose)
            sizeASpring.springTo(0f, SpringConfig.MenuClose)
            edgeXSpring.springTo(0f, SpringConfig.MenuClose)
            sizeXSpring.springTo(0f, SpringConfig.MenuClose)
        }

        var lastNanos = 0L
        while (true) {
            val stillRunning = withFrameNanos { frameNanos ->
                val dt = if (lastNanos == 0L) 1f / 60f else ((frameNanos - lastNanos) / 1e9f).coerceIn(1e-4f, 0.05f)
                lastNanos = frameNanos

                val m0 = openSpring.step(dt)
                val m1 = edgeASpring.step(dt)
                val m2 = sizeASpring.step(dt)
                val m3 = edgeXSpring.step(dt)
                val m4 = sizeXSpring.step(dt)

                openVal = openSpring.value
                edgeAVal = edgeASpring.value
                sizeAVal = sizeASpring.value
                edgeXVal = edgeXSpring.value
                sizeXVal = sizeXSpring.value
                host.popoverMorphProgress = openVal.coerceIn(0f, 1f)

                contentAlpha = if (goal > 0.5f) {
                    smoothStep(MenuMotionSpec.ContentFrom, MenuMotionSpec.ContentTo, openVal.coerceIn(0f, 1f))
                } else {
                    max(0f, contentAlpha - dt / MenuMotionSpec.CloseFadeSeconds)
                }

                if (goal < 0.5f && openSpring.value <= 0.012f && abs(openSpring.velocity) <= 0.15f) {
                    openSpring.snapTo(0f)
                    edgeASpring.snapTo(0f)
                    sizeASpring.snapTo(0f)
                    edgeXSpring.snapTo(0f)
                    sizeXSpring.snapTo(0f)
                    openVal = 0f
                    edgeAVal = 0f
                    sizeAVal = 0f
                    edgeXVal = 0f
                    sizeXVal = 0f
                    contentAlpha = 0f
                    host.popoverMorphProgress = 0f
                    false
                } else {
                    m0 || m1 || m2 || m3 || m4 || (goal < 0.5f && contentAlpha > 0.001f)
                }
            }
            if (!stillRunning) break
        }
        if (!spec.expanded) {
            currentOnClosed()
        }
    }

    val panelRadiusPx = with(density) { 24.dp.toPx() }
    val marginPx = with(density) { 20.dp.toPx() }
    val gapPx = with(density) { 8.dp.toPx() }
    val minMenuWPx = with(density) { spec.minWidthDp.toPx().roundToInt() }
    val maxMenuWPx = with(density) { spec.maxWidthDp.toPx().roundToInt() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                enabled = spec.expanded,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = spec.onDismiss,
            ),
    ) {
        val anchor = if (spec.anchorBounds.width > 4f && spec.anchorBounds.height > 4f) {
            spec.anchorBounds
        } else {
            val fallbackY = with(density) { 120.dp.toPx() }
            Rect(marginPx, fallbackY, marginPx + with(density) { 160.dp.toPx() }, fallbackY + with(density) { 32.dp.toPx() })
        }

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                MorphingGlassSurface(
                    spec = spec,
                    anchor = anchor,
                    backdrop = backdrop,
                    palette = palette,
                    glassMode = glassMode,
                    isLight = isLight,
                    openVal = openVal,
                    edgeAVal = edgeAVal,
                    sizeAVal = sizeAVal,
                    edgeXVal = edgeXVal,
                    sizeXVal = sizeXVal,
                    contentAlpha = contentAlpha,
                    panelRadiusPx = panelRadiusPx,
                    marginPx = marginPx,
                    gapPx = gapPx,
                    minMenuWPx = minMenuWPx,
                    maxMenuWPx = maxMenuWPx,
                    haptic = haptic,
                )
            },
        ) { measurables, constraints ->
            val p = measurables[0].measure(constraints)
            layout(constraints.maxWidth, constraints.maxHeight) {
                p.place(0, 0)
            }
        }
    }
}

@Composable
private fun MorphingGlassSurface(
    spec: PopoverOverlaySpec,
    anchor: Rect,
    backdrop: Backdrop,
    palette: GlassColorPalette,
    glassMode: LiquidGlassMode,
    isLight: Boolean,
    openVal: Float,
    edgeAVal: Float,
    sizeAVal: Float,
    edgeXVal: Float,
    sizeXVal: Float,
    contentAlpha: Float,
    panelRadiusPx: Float,
    marginPx: Float,
    @Suppress("UNUSED_PARAMETER") gapPx: Float,
    minMenuWPx: Int,
    maxMenuWPx: Int,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    val density = LocalDensity.current

    var lastWidthPx by remember { mutableFloatStateOf(anchor.width) }
    var lastHeightPx by remember { mutableFloatStateOf(anchor.height) }
    var lastCornerPx by remember { mutableFloatStateOf(min(anchor.width, anchor.height) * 0.5f) }
    var lastOutProgress by remember { mutableFloatStateOf(0f) }

    val clampedOpen = openVal.coerceIn(0f, 1f)
    val labelAway = smoothStep(MenuMotionSpec.LabelFrom, MenuMotionSpec.LabelTo, clampedOpen)
    val labelAlpha = if (spec.triggerLabel.isNotBlank()) (1f - labelAway).coerceIn(0f, 1f) else 0f
    val labelBlurDp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && labelAway > 0.02f && labelAlpha > 0.02f) {
        (MenuMotionSpec.LabelBlurDp * labelAway).dp
    } else {
        0.dp
    }

    val zoomFar = ((clampedOpen - MenuMotionSpec.ContentZoomFrom) / max(1f - MenuMotionSpec.ContentZoomFrom, 0.01f)).coerceIn(0f, 1f)
    val contentZoom = if (contentAlpha > 0.005f) {
        1f + MenuMotionSpec.ContentZoom * (1f - zoomFar).pow(1.5f)
    } else {
        1f
    }
    val contentBlurDp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && contentAlpha > 0.01f && contentAlpha < 0.99f) {
        (MenuMotionSpec.ContentBlurDp * (1f - contentAlpha)).dp
    } else {
        0.dp
    }

    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            // Slot 0: Fixed-width Menu Column
            Column(
                modifier = Modifier
                    .widthIn(min = spec.minWidthDp, max = spec.maxWidthDp)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                spec.items.forEachIndexed { idx, item ->
                    val fg = when {
                        item.destructive -> palette.destructive
                        item.selected -> palette.primary
                        else -> palette.onSurface
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tactilePress(enabled = spec.expanded, pressedScale = 0.975f)
                            .clip(GlassShapes.md)
                            .background(
                                if (item.selected) palette.primary.copy(alpha = if (palette.dark) 0.16f else 0.10f)
                                else Color.Transparent,
                            )
                            .clickable(enabled = spec.expanded) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                spec.onDismiss()
                                item.onClick()
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        if (item.icon != null) {
                            GlassIcon(
                                imageVector = item.icon,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                                tint = fg,
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            GlassText(item.title, style = GlassTypography.bodyMedium, color = fg)
                            if (item.subtitle.isNotBlank()) {
                                GlassText(
                                    text = item.subtitle,
                                    style = GlassTypography.caption,
                                    color = palette.onSurfaceSecondary,
                                )
                            }
                        }
                        if (item.selected) {
                            GlassIcon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = palette.primary,
                            )
                        }
                    }
                    if (idx < spec.items.lastIndex) {
                        InsetDivider(Modifier.padding(horizontal = 10.dp))
                    }
                }
            }

            // Slot 1: Trigger Label Ghost
            Row(
                modifier = Modifier
                    .graphicsLayer { alpha = labelAlpha }
                    .then(if (labelBlurDp > 0.1.dp) Modifier.blur(labelBlurDp) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (spec.triggerDotColor != null) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(GlassShapes.capsule)
                            .background(spec.triggerDotColor),
                    )
                }
                GlassText(
                    text = spec.triggerLabel,
                    style = GlassTypography.caption,
                    color = palette.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                GlassIcon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier
                        .size(15.dp)
                        .graphicsLayer { rotationZ = lerp(0f, 180f, clampedOpen) },
                    tint = palette.onSurfaceSecondary,
                )
            }

            // Slot 2: Morphing Liquid Glass Shell (adapts cleanly across NONE / STANDARD / ULTRA)
            val shellShape = RoundedRectangle(
                with(density) { lastCornerPx.coerceAtLeast(1f).toDp() },
                RoundedCornerStyle.Continuous,
            )
            val shellModifier = if (glassMode == LiquidGlassMode.NONE) {
                Modifier
                    .shadow(
                        elevation = lerp(4f, 18f, lastOutProgress).dp,
                        shape = shellShape,
                        ambientColor = Color.Black.copy(alpha = if (isLight) 0.14f else 0.45f),
                        spotColor = Color.Black.copy(alpha = if (isLight) 0.16f else 0.48f),
                    )
                    .clip(shellShape)
                    .background(palette.card)
                    .border(0.75.dp, palette.cardBorder, shellShape)
            } else {
                val isUltra = glassMode == LiquidGlassMode.ULTRA
                Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = {
                        val rDp = with(density) { lastCornerPx.coerceAtLeast(1f).toDp() }
                        RoundedRectangle(rDp, RoundedCornerStyle.Continuous)
                    },
                    effects = {
                        val minDim = min(size.width, size.height)
                        if (isUltra) {
                            colorControls(
                                brightness = if (isLight) 0.14f else 0f,
                                saturation = 1.45f,
                            )
                        }
                        blur((if (isLight) (if (isUltra) 16f else 12f) else (if (isUltra) 11f else 8f)).dp.toPx())
                        if (minDim > 8f) {
                            val rH = min((if (isUltra) 16f else 11f).dp.toPx(), minDim * 0.36f).coerceAtLeast(1f)
                            val rA = min((if (isUltra) 30f else 20f).dp.toPx(), minDim * 0.56f).coerceAtLeast(1f)
                            lens(rH, rA, depthEffect = isUltra)
                        }
                    },
                    highlight = { Highlight.Default.copy(alpha = if (isLight) 0.85f else 0.55f) },
                    shadow = {
                        Shadow(
                            radius = lerp(8f, 28f, lastOutProgress).dp,
                            offset = DpOffset(0.dp, lerp(3f, 12f, lastOutProgress).dp),
                            color = Color.Black,
                            alpha = (if (isLight) 0.15f else 0.48f) * lerp(0.25f, 1f, lastOutProgress),
                        )
                    },
                    onDrawSurface = { drawRect(palette.modalSurface) },
                )
            }

            Box(
                modifier = shellModifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            )
        },
    ) { measurables, constraints ->
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val safeMaxW = min(maxMenuWPx, (screenW - marginPx * 2f).roundToInt().coerceAtLeast(120))
        val safeMinW = min(minMenuWPx, safeMaxW)
        val menuPlaceable = measurables[0].measure(
            Constraints(minWidth = safeMinW, maxWidth = safeMaxW, minHeight = 0, maxHeight = constraints.maxHeight),
        )
        val cW = menuPlaceable.width.toFloat()
        val cH = menuPlaceable.height.toFloat()

        val rawLeft = if (spec.alignEnd) anchor.right - cW else anchor.left
        val cLeft = rawLeft.coerceIn(marginPx, max(marginPx, screenW - marginPx - cW))
        val fitsBelow = anchor.top + cH <= screenH - marginPx
        val cTop = if (fitsBelow) {
            anchor.top.coerceAtLeast(marginPx)
        } else {
            (anchor.bottom - cH).coerceAtLeast(marginPx)
        }
        val cCx = cLeft + cW * 0.5f
        val cCy = cTop + cH * 0.5f

        val aCx = (anchor.left + anchor.right) * 0.5f
        val aCy = (anchor.top + anchor.bottom) * 0.5f
        val aHx = max(anchor.width * 0.5f, 1f)
        val aHy = max(anchor.height * 0.5f, 1f)

        val xMorph = morphAxis(aCx, aHx, cCx, cW * 0.5f, edgeXVal, sizeXVal)
        val yMorph = morphAxis(aCy, aHy, cCy, cH * 0.5f, edgeAVal, sizeAVal)

        val curHx = max(xMorph.half, 4f)
        val curHy = max(yMorph.half, 4f)
        val curW = (curHx * 2f).roundToInt().coerceIn(8, constraints.maxWidth)
        val curH = (curHy * 2f).roundToInt().coerceIn(8, constraints.maxHeight)
        val curLeft = (xMorph.mid - curHx).roundToInt()
        val curTop = (yMorph.mid - curHy).roundToInt()

        val minHalf = min(curHx, curHy)
        val ownR = lerp(min(aHx, aHy), min(panelRadiusPx, minHalf), clampedOpen)
        val roundR = min(minHalf, max(ownR, 2f * MenuMotionSpec.RoundFactor * minHalf))
        val curR = min(
            minHalf,
            lerp(ownR, roundR, 1f - smoothStep(MenuMotionSpec.RoundFrom, MenuMotionSpec.RoundUntil, clampedOpen)),
        )
        val outProg = smoothStep(0f, 48f * density.density, 2f * max(curHx - aHx, curHy - aHy))

        lastWidthPx = curW.toFloat()
        lastHeightPx = curH.toFloat()
        lastCornerPx = curR
        lastOutProgress = outProg

        val labelPlaceable = measurables[1].measure(
            Constraints(maxWidth = curW, maxHeight = curH),
        )
        val glassPlaceable = measurables[2].measure(Constraints.fixed(curW, curH))

        val dirSign = if (cCy >= aCy) 1f else -1f
        val pivotY = if (dirSign > 0f) 0f else 1f
        val rideY = dirSign * (contentZoom - 1f) * cH * 0.5f
        val contentX = cLeft.roundToInt()
        val contentY = cTop.roundToInt()

        val z = contentZoom.coerceAtLeast(0.1f)
        val px = contentX + cW * 0.5f
        val py = contentY + cH * pivotY
        val clipLeft = cW * 0.5f + (curLeft - px) / z
        val clipRight = cW * 0.5f + (curLeft + curW - px) / z
        val clipTop = cH * pivotY + (curTop - py - rideY) / z
        val clipBottom = cH * pivotY + (curTop + curH - py - rideY) / z
        val clipR = (curR / z).coerceAtLeast(0f)
        val morphClipShape = object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                return Outline.Rounded(
                    RoundRect(
                        left = clipLeft,
                        top = clipTop,
                        right = max(clipLeft + 1f, clipRight),
                        bottom = max(clipTop + 1f, clipBottom),
                        cornerRadius = CornerRadius(clipR, clipR),
                    ),
                )
            }
        }

        layout(constraints.maxWidth, constraints.maxHeight) {
            glassPlaceable.place(curLeft, curTop)

            if (labelAlpha > 0.01f) {
                val lx = curLeft + ((curW - labelPlaceable.width) * 0.5f).roundToInt()
                val ly = curTop + ((curH - labelPlaceable.height) * 0.5f).roundToInt()
                labelPlaceable.place(lx, ly)
            }

            if (contentAlpha > 0.005f) {
                menuPlaceable.placeWithLayer(contentX, contentY) {
                    alpha = contentAlpha
                    scaleX = z
                    scaleY = z
                    translationY = rideY
                    transformOrigin = TransformOrigin(0.5f, pivotY)
                    if (contentBlurDp > 0.1.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val bPx = contentBlurDp.toPx()
                        renderEffect = BlurEffect(bPx, bPx, TileMode.Clamp)
                    }
                    val needsClip = curW < menuPlaceable.width - 1 || curH < menuPlaceable.height - 1 ||
                        abs(curLeft - contentX) > 1 || abs(curTop - contentY) > 1
                    if (needsClip) {
                        clip = true
                        shape = morphClipShape
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidAlertDialogBody(
    spec: DialogOverlaySpec,
    onClosed: () -> Unit,
) {
    val palette = LocalGlassPalette.current
    val glassMode = LocalLiquidGlassMode.current
    val isLight = !palette.dark
    val currentOnClosed by rememberUpdatedState(onClosed)

    val scaleAnim = remember { Animatable(0.92f) }
    val alphaAnim = remember { Animatable(0f) }
    val dimAnim = remember { Animatable(0f) }

    LaunchedEffect(spec.visible) {
        if (spec.visible) {
            val scaleJob = launch {
                scaleAnim.animateTo(1f, SpringConfig.DialogEnter.toComposeSpring(0.0005f))
            }
            val alphaJob = launch {
                alphaAnim.animateTo(1f, tween(durationMillis = 200, easing = EaseOut))
            }
            val dimJob = launch {
                dimAnim.animateTo(1f, tween(durationMillis = 200, easing = EaseOut))
            }
            scaleJob.join()
            alphaJob.join()
            dimJob.join()
        } else {
            val exitSpec = tween<Float>(durationMillis = 150, easing = LiquidGlassEasings.OutQuint)
            val scaleJob = launch { scaleAnim.animateTo(0.97f, exitSpec) }
            val alphaJob = launch { alphaAnim.animateTo(0f, exitSpec) }
            val dimJob = launch { dimAnim.animateTo(0f, exitSpec) }
            scaleJob.join()
            alphaJob.join()
            dimJob.join()
            currentOnClosed()
        }
    }

    val currentAlpha = alphaAnim.value.coerceIn(0f, 1f)
    val currentDim = dimAnim.value.coerceIn(0f, 1f)
    val currentScale = scaleAnim.value

    val dialogSurfaceModifier = if (glassMode == LiquidGlassMode.NONE) {
        Modifier
            .widthIn(max = 336.dp)
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = currentScale
                scaleY = currentScale
                alpha = currentAlpha
                transformOrigin = TransformOrigin.Center
            }
            .shadow(
                elevation = 24.dp,
                shape = GlassShapes.alert,
                ambientColor = Color.Black.copy(alpha = if (isLight) 0.16f else 0.50f),
                spotColor = Color.Black.copy(alpha = if (isLight) 0.18f else 0.52f),
            )
            .clip(GlassShapes.alert)
            .background(palette.card)
            .border(0.75.dp, palette.cardBorder, GlassShapes.alert)
    } else {
        val isUltra = glassMode == LiquidGlassMode.ULTRA
        Modifier
            .widthIn(max = 336.dp)
            .fillMaxWidth()
            .drawBackdrop(
                backdrop = spec.backdrop,
                shape = { GlassShapes.alert },
                effects = {
                    if (isUltra) {
                        colorControls(
                            brightness = if (isLight) 0.16f else 0f,
                            saturation = 1.5f,
                        )
                    }
                    blur((if (isLight) (if (isUltra) 16f else 12f) else (if (isUltra) 10f else 8f)).dp.toPx())
                    lens((if (isUltra) 20f else 12f).dp.toPx(), (if (isUltra) 40f else 24f).dp.toPx(), depthEffect = isUltra)
                },
                highlight = { Highlight.Plain },
                shadow = {
                    Shadow(
                        radius = 32.dp,
                        offset = DpOffset(0.dp, 14.dp),
                        color = Color.Black,
                        alpha = (if (isLight) 0.16f else 0.50f) * currentAlpha,
                    )
                },
                layerBlock = {
                    scaleX = currentScale
                    scaleY = currentScale
                    alpha = currentAlpha
                    transformOrigin = TransformOrigin.Center
                },
                onDrawSurface = { drawRect(palette.modalSurface) },
            )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.scrim.copy(alpha = palette.scrim.alpha * currentDim))
            .clickable(
                enabled = spec.visible,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = spec.onDismissRequest,
            )
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = dialogSurfaceModifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(top = 23.dp, bottom = 14.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassText(
                    text = spec.title,
                    style = GlassTypography.headline.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                    color = palette.onSurface,
                )
                if (spec.message.isNotBlank()) {
                    GlassText(
                        text = spec.message,
                        style = GlassTypography.subheadline,
                        color = palette.onSurfaceSecondary,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = spec.content,
            )
        }
    }
}
