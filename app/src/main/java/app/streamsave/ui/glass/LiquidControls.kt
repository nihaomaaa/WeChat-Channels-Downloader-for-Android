package app.streamsave.ui.glass

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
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
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun GlassText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = GlassTypography.body,
    color: Color = LocalGlassPalette.current.onSurface,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color),
        maxLines = maxLines,
        overflow = overflow,
    )
}

@Composable
fun GlassIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalGlassPalette.current.onSurface,
) {
    val painter = rememberVectorPainter(imageVector)
    androidx.compose.foundation.Image(
        painter = painter,
        contentDescription = contentDescription,
        modifier = modifier,
        colorFilter = ColorFilter.tint(tint),
    )
}

/**
 * Clean Apple iOS 26 Grouped Surface Card (#FFFFFF light / #1C1C1E dark).
 * Zero backdrop shader stacking on static list content -> silky 120fps scrolling and crisp typography.
 */
@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    shape: Shape = GlassShapes.card,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    accentTint: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalGlassPalette.current
    val fill = when {
        accentTint != null -> lerp(
            palette.card,
            accentTint,
            if (palette.dark) 0.14f else 0.07f,
        )
        else -> palette.card
    }
    val borderColor = when {
        accentTint != null -> accentTint.copy(alpha = if (palette.dark) 0.30f else 0.22f)
        else -> palette.cardBorder
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.tactilePress(enabled = true, pressedScale = 0.985f) else Modifier)
            .then(
                if (!palette.dark) {
                    Modifier.shadow(
                        elevation = 6.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = 0.04f),
                        spotColor = Color.Black.copy(alpha = 0.05f),
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(fill)
            .border(0.75.dp, borderColor, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
fun InsetDivider(modifier: Modifier = Modifier) {
    val palette = LocalGlassPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .height(0.6.dp)
            .background(palette.divider),
    )
}

enum class GlassButtonStyle { PRIMARY, SECONDARY, DESTRUCTIVE, ALERT_DESTRUCTIVE }

/**
 * bilalgursen/liquid-glass `GlassButton` port:
 * - Swells gently on press (`PRESS_SCALE`, `omega=16, zeta=0.6`) and stretches rubber-band style
 *   toward a held finger (`PULL`), snapping back cleanly on release.
 * - Internal touch bloom (`LIGHT` via `InteractiveHighlight`).
 * - Smooth `GlassSwap` label/icon transition (`cubic-bezier(0.2, 0.8, 0.2, 1)`) so state text changes
 *   never cut abruptly.
 */
@Composable
fun LiquidButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: GlassButtonStyle = GlassButtonStyle.SECONDARY,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    minHeight: Dp = 48.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val highlight = remember(scope) { InteractiveHighlight(scope) }

    val targetBg = when (style) {
        GlassButtonStyle.PRIMARY -> palette.primary
        GlassButtonStyle.DESTRUCTIVE -> palette.destructive
        GlassButtonStyle.ALERT_DESTRUCTIVE -> palette.onSurface.copy(alpha = 0.10f)
        GlassButtonStyle.SECONDARY -> palette.secondaryFill
    }
    val targetFg = when (style) {
        GlassButtonStyle.PRIMARY -> palette.onPrimary
        GlassButtonStyle.DESTRUCTIVE -> palette.onDestructive
        GlassButtonStyle.ALERT_DESTRUCTIVE -> palette.destructive
        GlassButtonStyle.SECONDARY -> palette.onSurface
    }
    val bgColor by animateColorAsState(targetBg, tween(220, easing = LiquidGlassEasings.OutQuint), label = "btn_bg")
    val fgColor by animateColorAsState(targetFg, tween(220, easing = LiquidGlassEasings.OutQuint), label = "btn_fg")
    val active = enabled && !busy

    Box(
        modifier = modifier
            .heightIn(min = minHeight)
            .alpha(if (enabled) 1f else 0.45f)
            .glassPullPress(enabled = active)
            .clip(GlassShapes.capsule)
            .background(bgColor)
            .then(if (active) highlight.modifier.then(highlight.gestureModifier) else Modifier)
            .clickable(
                enabled = active,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedContent(
                targetState = busy to icon,
                transitionSpec = {
                    (fadeIn(tween(220, easing = LiquidGlassEasings.Swap)) +
                        scaleIn(tween(220, easing = LiquidGlassEasings.Swap), initialScale = 0.72f)) togetherWith
                        (fadeOut(tween(140, easing = LiquidGlassEasings.Swap)) +
                            scaleOut(tween(140, easing = LiquidGlassEasings.Swap), targetScale = 0.72f))
                },
                label = "btn_icon_swap",
            ) { (isBusy, ic) ->
                if (isBusy) {
                    LiquidSpinner(color = fgColor, size = 17.dp)
                } else if (ic != null) {
                    GlassIcon(ic, contentDescription = null, modifier = Modifier.size(18.dp), tint = fgColor)
                }
            }
            AnimatedContent(
                targetState = text,
                transitionSpec = {
                    (fadeIn(tween(240, easing = LiquidGlassEasings.Swap)) +
                        scaleIn(tween(240, easing = LiquidGlassEasings.Swap), initialScale = 0.94f)) togetherWith
                        (fadeOut(tween(140, easing = LiquidGlassEasings.Swap)) +
                            scaleOut(tween(140, easing = LiquidGlassEasings.Swap), targetScale = 0.96f))
                },
                label = "btn_label_swap",
            ) { label ->
                GlassText(
                    text = label,
                    style = if (minHeight >= 50.dp) GlassTypography.headline else GlassTypography.subheadlineMedium,
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

enum class LiquidActionState { IDLE, PENDING, SUCCESS }

/**
 * 1:1 port of bilalgursen/liquid-glass `GlassActionButton` (`glass-action-button.tsx`):
 * - IDLE: `[ 下载到相册 ]  ( ↓ )` — main pill + separate circular trailing glass droplet!
 * - PENDING: the trailing droplet smoothly merges into the main pill (`300ms cubic-bezier(0.2, 0.8, 0.2, 1)`),
 *   the icon crossfades into a live spinner, and the label smoothly swaps.
 * - SUCCESS: stays merged, a checkmark draws itself in over 540ms (`glass-draw`), and the pill nods gently.
 */
@Composable
fun LiquidActionButton(
    text: String,
    state: LiquidActionState,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: GlassButtonStyle = GlassButtonStyle.PRIMARY,
    enabled: Boolean = true,
    height: Dp = 50.dp,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val highlight = remember(scope) { InteractiveHighlight(scope) }

    val merged = state != LiquidActionState.IDLE
    val active = enabled && state != LiquidActionState.PENDING

    val bgColor = when (style) {
        GlassButtonStyle.PRIMARY -> palette.primary
        GlassButtonStyle.DESTRUCTIVE -> palette.destructive
        GlassButtonStyle.ALERT_DESTRUCTIVE -> palette.onSurface.copy(alpha = 0.10f)
        GlassButtonStyle.SECONDARY -> palette.secondaryFill
    }
    val fgColor = when (style) {
        GlassButtonStyle.PRIMARY -> palette.onPrimary
        GlassButtonStyle.DESTRUCTIVE -> palette.onDestructive
        GlassButtonStyle.ALERT_DESTRUCTIVE -> palette.destructive
        GlassButtonStyle.SECONDARY -> palette.onSurface
    }

    val swapSpec = tween<Float>(durationMillis = 300, easing = LiquidGlassEasings.Swap)
    val apartProgress by animateFloatAsState(
        targetValue = if (merged) 0f else 1f,
        animationSpec = if (merged) {
            SpringConfig.DropletIn.toComposeSpring(0.002f)
        } else {
            SpringConfig.DropletOut.toComposeSpring(0.002f)
        },
        label = "action_droplet",
    )
    val gapDp by animateDpAsState(
        targetValue = if (merged) 0.dp else 10.dp,
        animationSpec = tween(durationMillis = 300, easing = LiquidGlassEasings.Swap),
        label = "action_gap",
    )
    val checkDraw by animateFloatAsState(
        targetValue = if (state == LiquidActionState.SUCCESS) 1f else 0f,
        animationSpec = tween(durationMillis = 540, easing = LiquidGlassEasings.OutQuint),
        label = "action_check",
    )
    // Gentle nod pulse when landing in SUCCESS (`GlassLayer.pulse`)
    val pulseScale = remember { Animatable(1f) }
    LaunchedEffect(state) {
        if (state == LiquidActionState.SUCCESS) {
            pulseScale.animateTo(1.035f, SpringConfig.Press.toComposeSpring(0.001f))
            pulseScale.animateTo(1f, SpringConfig.Press.toComposeSpring(0.001f))
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .graphicsLayer {
                scaleX = pulseScale.value
                scaleY = pulseScale.value
            }
            .glassPullPress(enabled = active)
            .clickable(
                enabled = active,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Main body pill (expands cleanly into full unified pill as droplet merges in!)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(GlassShapes.capsule)
                .background(bgColor)
                .then(if (active) highlight.modifier.then(highlight.gestureModifier) else Modifier)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedContent(
                    targetState = text,
                    transitionSpec = {
                        (fadeIn(tween(250, easing = LiquidGlassEasings.Swap)) +
                            scaleIn(tween(250, easing = LiquidGlassEasings.Swap), initialScale = 0.94f)) togetherWith
                            (fadeOut(tween(150, easing = LiquidGlassEasings.Swap)) +
                                scaleOut(tween(150, easing = LiquidGlassEasings.Swap), targetScale = 0.96f))
                    },
                    label = "action_label",
                ) { label ->
                    GlassText(
                        text = label,
                        style = GlassTypography.headline,
                        color = fgColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Merged trailing icon slot (fades & slides smoothly in when droplet merges!)
                AnimatedVisibility(
                    visible = merged,
                    enter = fadeIn(swapSpec) + scaleIn(swapSpec, initialScale = 0.55f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.55f),
                ) {
                    when (state) {
                        LiquidActionState.PENDING -> LiquidSpinner(color = fgColor, size = 18.dp)
                        LiquidActionState.SUCCESS -> AnimatedCheckmark(color = fgColor, progress = checkDraw, size = 18.dp)
                        LiquidActionState.IDLE -> Spacer(Modifier.size(18.dp))
                    }
                }
            }
        }

        // Trailing circular glass droplet (`data-glass-drop`) that separates cleanly at idle
        // and smoothly melts into the main pill on press!
        val dropletWidth = (height * apartProgress.coerceIn(0f, 1.06f)).coerceAtLeast(0.dp)
        if (gapDp > 0.5.dp) {
            Spacer(Modifier.width(gapDp))
        }
        if (dropletWidth > 1.dp) {
            Box(
                modifier = Modifier
                    .width(dropletWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val s = apartProgress.coerceIn(0.2f, 1.06f)
                        scaleX = s
                        scaleY = s
                        alpha = apartProgress.coerceIn(0f, 1f)
                    }
                    .clip(GlassShapes.capsule)
                    .background(bgColor),
                contentAlignment = Alignment.Center,
            ) {
                GlassIcon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = fgColor,
                )
            }
        }
    }
}

@Composable
private fun AnimatedCheckmark(
    color: Color,
    progress: Float,
    size: Dp,
) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val fullPath = Path().apply {
            moveTo(w * 0.18f, h * 0.53f)
            lineTo(w * 0.43f, h * 0.77f)
            lineTo(w * 0.84f, h * 0.24f)
        }
        val dst = Path()
        val measure = PathMeasure()
        measure.setPath(fullPath, false)
        measure.getSegment(0f, measure.length * progress.coerceIn(0f, 1f), dst, true)
        drawPath(
            path = dst,
            color = color,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Compact status or media-overlay badge with bilalgursen `GlassSwap` label transition and `glassPullPress`.
 */
@Composable
fun LiquidBadge(
    text: String,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    trailingIcon: ImageVector? = null,
    trailingRotation: Float = 0f,
    backdrop: Backdrop? = null,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val isGlass = backdrop != null
    val animatedDotColor = if (dotColor != null) {
        animateColorAsState(dotColor, tween(260, easing = LiquidGlassEasings.OutQuint), label = "badge_dot").value
    } else {
        null
    }
    val rot by animateFloatAsState(
        targetValue = trailingRotation,
        animationSpec = SpringConfig.Press.toComposeSpring(0.1f),
        label = "badge_rot",
    )

    val surfaceMod = if (isGlass) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { Capsule() },
            effects = {
                vibrancy()
                blur(6.dp.toPx())
                lens(10.dp.toPx(), 16.dp.toPx())
            },
            highlight = { Highlight.Default.copy(alpha = 0.65f) },
            onDrawSurface = {
                drawRect(if (palette.dark) Color(0x661C1C1E) else Color(0x88FFFFFF))
            },
        )
    } else {
        Modifier
            .clip(GlassShapes.capsule)
            .background(palette.secondaryFill)
    }

    Row(
        modifier = modifier
            .then(if (onClick != null) Modifier.glassPullPress(enabled = true) else Modifier)
            .then(surfaceMod)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        },
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (animatedDotColor != null) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(GlassShapes.capsule)
                    .background(animatedDotColor),
            )
        }
        AnimatedContent(
            targetState = text,
            transitionSpec = {
                fadeIn(tween(240, easing = LiquidGlassEasings.Swap)) togetherWith
                    fadeOut(tween(150, easing = LiquidGlassEasings.Swap))
            },
            label = "badge_text",
        ) { label ->
            GlassText(
                text = label,
                style = GlassTypography.caption,
                color = palette.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailingIcon != null) {
            GlassIcon(
                imageVector = trailingIcon,
                contentDescription = null,
                modifier = Modifier
                    .size(15.dp)
                    .graphicsLayer { rotationZ = rot },
                tint = palette.onSurfaceSecondary,
            )
        }
    }
}

/**
 * bilalgursen/liquid-glass `GlassInput` port:
 * - Clean recessed text well with animated blue focus ring.
 * - Clear `( × )` droplet pinches off cleanly (`300ms cubic-bezier(0.2, 0.8, 0.2, 1)`, scale `0.4 -> 1.0`,
 *   soft blur clear) when text is present and melts back in `150ms` when cleared!
 * - Plays `INPUT_SHAKE` (`[0, -3dp, 3dp, -3dp, 3dp, 0]` over 200ms) whenever `shakeTrigger` changes to non-empty!
 */
@Composable
fun LiquidTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    minHeight: Dp = 88.dp,
    maxLines: Int = 4,
    shakeTrigger: Any? = null,
) {
    val palette = LocalGlassPalette.current
    val density = LocalDensity.current
    var focused by remember { mutableStateOf(false) }
    val focusAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = SpringConfig.Press.toComposeSpring(0.005f),
        label = "input_focus",
    )

    // Exact `GlassInput` `INPUT_SHAKE`: 5 steps of 40ms easeIn = 200ms total
    val shakeX = remember { Animatable(0f) }
    LaunchedEffect(shakeTrigger) {
        val shouldShake = when (shakeTrigger) {
            null -> false
            is String -> shakeTrigger.isNotBlank()
            is Int -> shakeTrigger > 0
            else -> true
        }
        if (shouldShake) {
            val amp = with(density) { 3.dp.toPx() }
            val step = tween<Float>(durationMillis = 40, easing = EaseIn)
            shakeX.animateTo(-amp, step)
            shakeX.animateTo(amp, step)
            shakeX.animateTo(-amp, step)
            shakeX.animateTo(amp, step)
            shakeX.animateTo(0f, step)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = shakeX.value }
            .heightIn(min = minHeight)
            .clip(GlassShapes.md)
            .background(palette.inputFill)
            .border(
                width = if (focusAlpha > 0.05f) 1.5.dp else 0.75.dp,
                color = lerp(palette.cardBorder, palette.primary.copy(alpha = 0.72f), focusAlpha.coerceIn(0f, 1f)),
                shape = GlassShapes.md,
            )
            .padding(start = 14.dp, top = 13.dp, bottom = 13.dp, end = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f)) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                    textStyle = GlassTypography.body.copy(color = palette.onSurface),
                    cursorBrush = SolidColor(palette.primary),
                    maxLines = maxLines,
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    decorationBox = { inner ->
                        Box {
                            if (value.isEmpty()) {
                                GlassText(
                                    text = placeholder,
                                    style = GlassTypography.body,
                                    color = palette.onSurfaceTertiary,
                                )
                            }
                            inner()
                        }
                    },
                )
            }

            AnimatedVisibility(
                visible = value.isNotEmpty(),
                enter = scaleIn(tween(300, easing = LiquidGlassEasings.Swap), initialScale = 0.4f) +
                    fadeIn(tween(260, easing = LiquidGlassEasings.Swap)),
                exit = scaleOut(tween(150, easing = LiquidGlassEasings.Swap), targetScale = 0.4f) +
                    fadeOut(tween(150, easing = LiquidGlassEasings.Swap)),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .glassPullPress(enabled = true)
                        .clip(GlassShapes.capsule)
                        .background(palette.onSurfaceTertiary.copy(alpha = 0.24f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onValueChange("") },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassIcon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空链接",
                        modifier = Modifier.size(14.dp),
                        tint = palette.onSurface,
                    )
                }
            }
        }
    }
}

/**
 * 1:1 port of bilalgursen/liquid-glass `GlassTabs` + `GlassLens` (`glass-lens.tsx`):
 * - Uses the exact same zero-outer-alpha `drawBackdrop` architecture as `LiquidBottomBar`:
 *   NO outer `.graphicsLayer { alpha }` wrapper around `drawBackdrop` -> the `RoundedCornerShape(50)`
 *   pill clip stays hardware-locked at 100% on EVERY single frame (zero rectangular flash on enter/exit!).
 * - Uses a stable `CanvasBackdrop` reading `rememberUpdatedState(palette.card)` so Light <-> Dark
 *   color transitions NEVER recreate the backdrop or invalidate the draw cache mid-slide.
 * - Uses exact `SPRINGS.slide` (`omega=14, zeta=0.75`), `SPRINGS.drag` (`omega=40, zeta=0.999`),
 *   and `SPRINGS.press` (`omega=16, zeta=0.6`), staying crystal clear until within 6% of target!
 */
@Composable
fun LiquidSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val isLightTheme = !palette.dark
    val count = options.size
    val clampedSelected = selectedIndex.coerceIn(0, count - 1)

    val scope = rememberCoroutineScope()
    var currentIndex by remember { mutableIntStateOf(clampedSelected) }

    // Stable Backdrop references: never recreated during Light <-> Dark animated palette updates!
    val currentCardColor = rememberUpdatedState(palette.card)
    val cardDraw = remember { { drawScope: androidx.compose.ui.graphics.drawscope.DrawScope -> drawScope.drawRect(currentCardColor.value) } }
    val cardBackdrop = rememberCanvasBackdrop { cardDraw(this) }
    val lensBackdrop = rememberLayerBackdrop()
    val combinedBackdrop = rememberCombinedBackdrop(cardBackdrop, lensBackdrop)
    val pillShape = remember { RoundedCornerShape(50) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val insetPx = with(density) { 3.dp.toPx() }
        val segWidth = ((constraints.maxWidth.toFloat() - insetPx * 2f).coerceAtLeast(1f)) / count

        val dragAnim = remember(scope, count) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = clampedSelected.toFloat(),
                valueRange = 0f..(count - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScaleX = 1.10f,
                pressedScaleY = 1.24f,
                slideSpring = SpringConfig.Slide,
                dragSpring = SpringConfig.Drag,
                pressSpring = SpringConfig.Press,
                travelSettleFraction = 0.06f,
            )
        }

        fun selectSegment(idx: Int) {
            val clamped = idx.coerceIn(0, count - 1)
            if (clamped != currentIndex) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                currentIndex = clamped
                dragAnim.animateToValue(clamped.toFloat())
                onSelect(clamped)
            } else {
                dragAnim.animateToValue(clamped.toFloat())
            }
        }

        LaunchedEffect(clampedSelected) {
            if (currentIndex != clampedSelected) {
                currentIndex = clampedSelected
                dragAnim.animateToValue(clampedSelected.toFloat())
            }
        }

        val segGesture = Modifier.pointerInput(count, segWidth, isLtr) {
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startX = down.position.x
                val downIdx = (if (isLtr) startX / segWidth else (size.width - startX) / segWidth)
                    .toInt()
                    .coerceIn(0, count - 1)
                var dragged = false
                var dragValue = currentIndex.toFloat()
                var lastRounded = currentIndex
                dragAnim.press()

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
                        dragValue = ((if (isLtr) ch.position.x else size.width - ch.position.x) / segWidth - 0.5f)
                            .fastCoerceIn(0f, (count - 1).toFloat())
                    }
                    if (dragged) {
                        val deltaX = ch.positionChange().x
                        ch.consume()
                        dragValue = (dragValue + deltaX / segWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (count - 1).toFloat())
                        val rounded = dragValue.fastRoundToInt().fastCoerceIn(0, count - 1)
                        if (rounded != lastRounded) {
                            lastRounded = rounded
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        dragAnim.updateValue(dragValue)
                    }
                }

                if (completedCleanly) {
                    val finalIdx = if (dragged) dragValue.fastRoundToInt().fastCoerceIn(0, count - 1) else downIdx
                    selectSegment(finalIdx)
                } else {
                    dragAnim.animateToValue(currentIndex.toFloat())
                }
                dragAnim.release()
            }
        }

        // Reusable track + labels layer:
        // - Visible Layer 1 shows the flat resting pill behind labels (`restingAlpha = 1 - p`).
        // - Hidden Layer 2 (`lensBackdrop`) feeds the persistent `drawBackdrop` lens so at `p = 0` it
        //   passes through the exact resting pill+text seamlessly and at `p > 0` refracts clear labels!
        @Composable
        fun TrackAndLabels(
            interactive: Boolean,
            magnify: Boolean,
            modifier: Modifier = Modifier,
        ) {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .clip(pillShape)
                    .background(palette.trackFill),
                contentAlignment = Alignment.CenterStart,
            ) {
                // Resting elevated capsule behind text (fades smoothly out as clear lens lifts)
                Box(
                    modifier = Modifier
                        .padding(horizontal = 3.dp)
                        .graphicsLayer {
                            translationX =
                                if (isLtr) dragAnim.value * segWidth
                                else size.width - (dragAnim.value + 1f) * segWidth
                            alpha = (1f - dragAnim.pressProgress).coerceIn(0f, 1f)
                        }
                        .clip(pillShape)
                        .background(palette.segmentThumb)
                        .height(38.dp)
                        .fillMaxWidth(1f / count),
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 3.dp)
                        .then(if (interactive) segGesture else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    options.forEachIndexed { idx, label ->
                        val isSelected = idx == clampedSelected
                        val activeMix = (1f - abs(dragAnim.value - idx)).coerceIn(0f, 1f)
                        val labelColor = lerp(palette.onSurfaceSecondary, palette.onSurface, activeMix)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(
                                    if (interactive) {
                                        Modifier.semantics(mergeDescendants = true) {
                                            role = Role.Tab
                                            selected = isSelected
                                            onClick {
                                                selectSegment(idx)
                                                true
                                            }
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .graphicsLayer {
                                    if (magnify) {
                                        val s = lerp(1f, 1.07f, dragAnim.pressProgress.coerceIn(0f, 1f))
                                        scaleX = s
                                        scaleY = s
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            GlassText(
                                text = label,
                                style = GlassTypography.footnote.copy(
                                    fontWeight = if (activeMix > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = labelColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // 1. Visible Base Track + Resting Pill + Labels
        TrackAndLabels(interactive = true, magnify = false)

        // 2. Hidden backdrop copy (alpha 0f, semantics cleared, magnified labels) captured for the lifted glass lens
        TrackAndLabels(
            interactive = false,
            magnify = true,
            modifier = Modifier
                .clearAndSetSemantics {}
                .alpha(0f)
                .layerBackdrop(lensBackdrop),
        )

        // 3. Persistent Single Liquid Glass Lens (`alpha` is ALWAYS 1.0f -> ZERO HWUI rectangular clip loss!)
        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .graphicsLayer {
                    translationX =
                        if (isLtr) dragAnim.value * segWidth
                        else size.width - (dragAnim.value + 1f) * segWidth
                }
                .drawBackdrop(
                    backdrop = combinedBackdrop,
                    shape = { pillShape },
                    effects = {
                        val p = dragAnim.pressProgress.coerceIn(0f, 1f)
                        lens(
                            9f.dp.toPx() * p,
                            15f.dp.toPx() * p,
                            chromaticAberration = true,
                        )
                    },
                    highlight = {
                        val p = dragAnim.pressProgress.coerceIn(0f, 1f)
                        Highlight.Default.copy(alpha = p * if (isLightTheme) 0.92f else 0.78f)
                    },
                    shadow = {
                        val p = dragAnim.pressProgress.coerceIn(0f, 1f)
                        Shadow(
                            radius = lerp(4f, 14f, p).dp,
                            offset = DpOffset(0.dp, lerp(1.5f, 4.5f, p).dp),
                            alpha = if (isLightTheme) lerp(0.06f, 0.14f, p) else p * 0.36f,
                        )
                    },
                    innerShadow = {
                        val p = dragAnim.pressProgress.coerceIn(0f, 1f)
                        if (p > 0.02f) {
                            InnerShadow(radius = 6.dp * p, alpha = p * 0.45f)
                        } else {
                            null
                        }
                    },
                    layerBlock = {
                        scaleX = dragAnim.scaleX.coerceAtLeast(1f)
                        scaleY = dragAnim.scaleY.coerceAtLeast(1f)
                    },
                    onDrawSurface = {
                        val p = dragAnim.pressProgress.coerceIn(0f, 1f)
                        if (p > 0.005f) {
                            drawRect(Color.White.copy(alpha = if (isLightTheme) 0.10f * p else 0.05f * p))
                        }
                    },
                )
                .height(38.dp)
                .fillMaxWidth(1f / count),
        )
    }
}

/**
 * 1:1 port of bilalgursen/liquid-glass `Switch` (`controls/Switch.tsx`):
 * - Uses exact `Switch.tsx` spring constants: tap/release `omega=15, zeta=0.70`, drag `omega=40, zeta=1.0`,
 *   press lens swell `SPRINGS.press` (`omega=16, zeta=0.6`, `lensScale=1.48`), stays clear while
 *   `abs(pos - target) > 0.08`, then settles cleanly into the opaque white pill!
 * - Exact `64.dp × 28.dp` capsule track + `40.dp × 24.dp` thumb centered at `y = 0` (`2.dp` uniform inset).
 */
@Composable
fun LiquidSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val isLightTheme = !palette.dark

    val accentColor = palette.success
    val offTrackColor = if (isLightTheme) Color(0xFF787878).copy(alpha = 0.22f) else Color(0xFF787880).copy(alpha = 0.38f)

    val dragWidth = with(density) { 20f.dp.toPx() }
    val animationScope = rememberCoroutineScope()
    var didDrag by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }

    val dampedDragAnimation = remember(animationScope) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = fraction,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScaleX = 1.48f,
            pressedScaleY = 1.48f,
            slideSpring = SpringConfig.SwitchSlide,
            dragSpring = SpringConfig.Drag,
            pressSpring = SpringConfig.Press,
            travelSettleFraction = 0.08f,
            onDragStarted = {},
            onDragStopped = {
                if (didDrag) {
                    fraction = if (targetValue >= 0.5f) 1f else 0f
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(fraction == 1f)
                    didDrag = false
                } else {
                    fraction = if (checked) 0f else 1f
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(fraction == 1f)
                }
            },
            onDrag = { _, dragAmount ->
                if (!didDrag && abs(dragAmount.x) > 0.5f) {
                    didDrag = true
                }
                val delta = dragAmount.x / dragWidth
                fraction =
                    if (isLtr) (fraction + delta).fastCoerceIn(0f, 1f)
                    else (fraction - delta).fastCoerceIn(0f, 1f)
            },
        )
    }

    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { fraction }
            .collectLatest { value ->
                if (didDrag) {
                    dampedDragAnimation.updateValue(value)
                } else {
                    dampedDragAnimation.animateToValue(value)
                }
            }
    }
    LaunchedEffect(checked) {
        val target = if (checked) 1f else 0f
        if (target != fraction) {
            fraction = target
            dampedDragAnimation.animateToValue(target)
        }
    }

    val currentCardColor = rememberUpdatedState(palette.card)
    val cardDraw = remember { { drawScope: androidx.compose.ui.graphics.drawscope.DrawScope -> drawScope.drawRect(currentCardColor.value) } }
    val cardBackdrop = rememberCanvasBackdrop { cardDraw(this) }
    val trackBackdrop = rememberLayerBackdrop()
    val pillShape = remember { RoundedCornerShape(50) }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart,
    ) {
        // Track (64×28dp)
        Box(
            modifier = Modifier
                .layerBackdrop(trackBackdrop)
                .clip(Capsule())
                .drawBehind {
                    drawRect(lerp(offTrackColor, accentColor, dampedDragAnimation.value.coerceIn(0f, 1f)))
                }
                .size(64.dp, 28.dp),
        )

        // Thumb (40×24dp, exact 2dp inset all around, y = 0 centered automatically!)
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val v = dampedDragAnimation.value
                    val pad = 2f.dp.toPx()
                    translationX =
                        if (isLtr) lerp(pad, pad + dragWidth, v)
                        else lerp(-pad, -(pad + dragWidth), v)
                }
                .semantics { role = Role.Switch }
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(
                        cardBackdrop,
                        rememberBackdrop(trackBackdrop) { drawBackdrop ->
                            val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                            val sx = lerp(2f / 3f, 0.78f, progress)
                            val sy = lerp(0f, 0.78f, progress)
                            scale(sx, sy) { drawBackdrop() }
                        },
                    ),
                    shape = { pillShape },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                        blur(6f.dp.toPx() * (1f - progress))
                        lens(
                            5f.dp.toPx() * progress,
                            11f.dp.toPx() * progress,
                            chromaticAberration = true,
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                        Highlight.Ambient.copy(
                            width = Highlight.Ambient.width / 1.5f,
                            blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                            alpha = progress,
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 4.dp,
                            offset = DpOffset(0.dp, 1.dp),
                            color = Color.Black,
                            alpha = 0.10f,
                        )
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                        InnerShadow(radius = 4.dp * progress, alpha = progress * 0.7f)
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress.coerceIn(0f, 1f)
                        drawRect(Color.White.copy(alpha = 1f - progress))
                    },
                )
                .size(40.dp, 24.dp),
        )
    }
}

/**
 * Refined Apple iOS 26 soft-tinted squircle icon badge for section headers and inset rows.
 */
@Composable
fun GlassIconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    iconSize: Dp = 18.dp,
) {
    val palette = LocalGlassPalette.current
    val shape = if (size >= 44.dp) GlassShapes.md else GlassShapes.xs
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tint.copy(alpha = if (palette.dark) 0.22f else 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        GlassIcon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = tint,
        )
    }
}

@Composable
fun SettingsActionRow(
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = LocalGlassPalette.current.primary,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.tactilePress(enabled = true, pressedScale = 0.985f) else Modifier)
            .clip(GlassShapes.sm)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            GlassIconBadge(icon = icon, tint = iconTint, size = 32.dp, iconSize = 17.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GlassText(title, style = GlassTypography.bodyMedium, color = palette.onSurface)
            if (!subtitle.isNullOrBlank()) {
                GlassText(subtitle, style = GlassTypography.footnote, color = palette.onSurfaceSecondary)
            }
        }
        if (!trailingText.isNullOrBlank()) {
            GlassText(trailingText, style = GlassTypography.subheadline, color = palette.onSurfaceSecondary)
        }
        if (onClick != null) {
            GlassIcon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = palette.onSurfaceTertiary,
            )
        }
    }
}

@Composable
fun LiquidProgressBar(
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalGlassPalette.current
    val smoothProgress by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = SpringConfig.CalmFollow.toComposeSpring(0.002f),
        label = "progress",
    )
    val indeterminatePhase = if (progress == null) {
        val inf = rememberInfiniteTransition(label = "progress_indeterminate")
        inf.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing), RepeatMode.Restart),
            label = "phase",
        ).value
    } else {
        0f
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(GlassShapes.capsule)
            .background(palette.trackFill),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = h * 0.5f
            if (progress == null) {
                val barW = w * 0.36f
                val startX = indeterminatePhase * w - barW * 0.5f
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = 0.15f),
                            palette.primary,
                            palette.primary.copy(alpha = 0.15f),
                        ),
                        startX = startX,
                        endX = startX + barW,
                    ),
                    topLeft = Offset(startX.coerceAtLeast(0f), 0f),
                    size = Size((min(startX + barW, w) - max(startX, 0f)).coerceAtLeast(0f), h),
                    cornerRadius = CornerRadius(r, r),
                )
            } else {
                val fillW = (w * smoothProgress).coerceAtLeast(if (smoothProgress > 0f) h else 0f)
                if (fillW > 0f) {
                    drawRoundRect(
                        color = palette.primary,
                        size = Size(fillW, h),
                        cornerRadius = CornerRadius(r, r),
                    )
                }
            }
        }
    }
}

@Composable
fun LiquidSpinner(
    color: Color,
    size: Dp = 18.dp,
) {
    val inf = rememberInfiniteTransition(label = "spinner")
    val angle by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing)),
        label = "angle",
    )
    Canvas(Modifier.size(size)) {
        drawArc(
            brush = Brush.sweepGradient(listOf(Color.Transparent, color.copy(alpha = 0.35f), color)),
            startAngle = angle,
            sweepAngle = 270f,
            useCenter = false,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
