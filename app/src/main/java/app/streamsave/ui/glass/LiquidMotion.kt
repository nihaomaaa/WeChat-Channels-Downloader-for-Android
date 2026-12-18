package app.streamsave.ui.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastFirstOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

// --- 1. Exact bilalgursen/liquid-glass (MIT) spring & easing catalog ---

object LiquidGlassEasings {
    /** GlassDialog exit & quick label/view transitions: cubic-bezier(0.23, 1, 0.32, 1) */
    val OutQuint = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** GlassActionButton droplet merge, GlassInput clear droplet & GlassSwap: cubic-bezier(0.2, 0.8, 0.2, 1) */
    val Swap = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    /** GlassAccordion pill-to-card morph: cubic-bezier(0.645, 0.045, 0.355, 1) */
    val PillMorph = CubicBezierEasing(0.645f, 0.045f, 0.355f, 1f)

    /** GlassAccordion answer reveal: cubic-bezier(0.22, 1, 0.36, 1) */
    val Reveal = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
}

/**
 * Exact bilalgursen/liquid-glass `MENU` constants (measured frame-by-frame from iOS 26 menus
 * in `src/components/liquid-glass/engine.ts`).
 */
object MenuMotionSpec {
    const val OpenPeriod = 0.82f
    const val OpenBounce = 0.18f
    const val ClosePeriod = 0.50f
    const val CloseBounce = 0.10f

    const val ReachPeriod = 0.40f
    const val ReachBounce = 0.44f
    const val SizePeriod = 0.31f
    const val SizeBounce = 0.0f

    const val ReachAcrossPeriod = 0.49f
    const val ReachAcrossBounce = 0.26f
    const val SizeAcrossPeriod = 0.52f
    const val SizeAcrossBounce = 0.18f

    const val RoundFactor = 0.50f
    const val RoundFrom = 0.55f
    const val RoundUntil = 0.85f

    const val LabelFrom = 0.01f
    const val LabelTo = 0.14f
    const val LabelBlurDp = 3f

    const val ContentFrom = 0.28f
    const val ContentTo = 0.68f
    const val CloseFadeSeconds = 0.12f
    const val ContentBlurDp = 8f
    const val ContentZoom = 0.22f
    const val ContentZoomFrom = 0.45f
}

/**
 * Exact bilalgursen/liquid-glass `PULL` constants (`engine.ts`).
 */
object PullMotionSpec {
    const val PressScale = 1.055f
    const val MaxGrowDp = 5.5f
    const val SmallUntilDp = 72f
    const val SmallReachDp = 4f
    const val SmallReachPerDp = 0.12f
    const val ReachDp = 3f
    const val ReachPerDp = 0.035f
    const val ReachMaxDp = 9f
    const val Resistance = 0.55f
    const val Stretch = 0.45f
    const val SmallStretchMax = 0.14f
    const val StretchMax = 0.08f
}

/**
 * Analytical damped harmonic oscillator matching bilalgursen/liquid-glass `stepSpring` in `engine.ts`.
 */
@Immutable
data class SpringConfig(val omega: Float, val zeta: Float) {
    fun toComposeSpring(visibilityThreshold: Float = 0.001f): SpringSpec<Float> =
        spring(
            dampingRatio = zeta.coerceIn(0.15f, 1.5f),
            stiffness = (omega * omega).coerceAtLeast(10f),
            visibilityThreshold = visibilityThreshold,
        )

    companion object {
        fun fromPeriodAndBounce(periodSeconds: Float, bounce: Float): SpringConfig =
            SpringConfig(
                omega = (2.0 * PI / max(periodSeconds, 0.05f)).toFloat(),
                zeta = 1f - bounce.coerceIn(0f, 0.95f),
            )

        fun fromStiffnessAndRatio(stiffness: Float, dampingRatio: Float, mass: Float = 1f): SpringConfig =
            SpringConfig(omega = sqrt(stiffness / mass), zeta = dampingRatio)

        /** SPRINGS.press (`omega: 16, zeta: 0.6`) — button swell, GlassDialog scale-in, GlassLens lift. */
        val Press = SpringConfig(omega = 16f, zeta = 0.6f)

        /** SPRINGS.slide (`omega: 14, zeta: 0.75`) — GlassLens sliding to newly selected option. */
        val Slide = SpringConfig(omega = 14f, zeta = 0.75f)

        /** SPRINGS.drag (`omega: 40, zeta: 0.999`) — dragged lens tracking the finger 1:1. */
        val Drag = SpringConfig(omega = 40f, zeta = 0.999f)

        /** Switch.tsx (`omega: 15, zeta: 1 - 0.30 = 0.70`) — switch knob glide across track. */
        val SwitchSlide = SpringConfig(omega = 15f, zeta = 0.70f)

        /** SPRINGS.dropletOut (`omega: 5, zeta: 0.72`) — trailing droplet separating cleanly. */
        val DropletOut = SpringConfig(omega = 5f, zeta = 0.72f)

        /** SPRINGS.dropletIn (`omega: 13, zeta: 0.70`) — trailing droplet melting back into pill. */
        val DropletIn = SpringConfig(omega = 13f, zeta = 0.70f)

        /** PULL release (`release: 0.5, releaseBounce: 0.42`) — gel snap-back after drag pull. */
        val PullRelease = fromPeriodAndBounce(0.50f, 0.42f)

        /** GlassMenu (`opening: 'grow'`) springs. */
        val MenuOpen = fromPeriodAndBounce(MenuMotionSpec.OpenPeriod, MenuMotionSpec.OpenBounce)
        val MenuClose = fromPeriodAndBounce(MenuMotionSpec.ClosePeriod, MenuMotionSpec.CloseBounce)
        val MenuReach = fromPeriodAndBounce(MenuMotionSpec.ReachPeriod, MenuMotionSpec.ReachBounce)
        val MenuSize = fromPeriodAndBounce(MenuMotionSpec.SizePeriod, MenuMotionSpec.SizeBounce)
        val MenuReachAcross = fromPeriodAndBounce(MenuMotionSpec.ReachAcrossPeriod, MenuMotionSpec.ReachAcrossBounce)
        val MenuSizeAcross = fromPeriodAndBounce(MenuMotionSpec.SizeAcrossPeriod, MenuMotionSpec.SizeAcrossBounce)

        /** GlassDialog entrance scale (`omega: 16, zeta: 0.6`, 0.92 -> 1.0 with slight overshoot). */
        val DialogEnter = Press

        /** Critically damped settle (`zeta = 1.0`) for calm follow / no-overshoot reveals. */
        val CalmFollow = SpringConfig(omega = 18f, zeta = 1.0f)
    }
}

class ContinuousSpring(initial: Float = 0f, private val restTolerance: Float = 5e-4f) {
    var value: Float = initial
        private set
    var velocity: Float = 0f
        private set
    var target: Float = initial
        private set
    var config: SpringConfig = SpringConfig.Press
        private set
    var active: Boolean = false
        private set

    fun snapTo(newValue: Float) {
        value = newValue
        target = newValue
        velocity = 0f
        active = false
    }

    fun springTo(newTarget: Float, springConfig: SpringConfig = config) {
        target = newTarget
        config = springConfig
        val scale = max(1f, abs(target))
        if (abs(value - target) < restTolerance * scale && abs(velocity) < restTolerance * 10f * scale) {
            value = target
            velocity = 0f
            active = false
        } else {
            active = true
        }
    }

    fun step(dtSeconds: Float): Boolean {
        if (!active) return false
        val dt = dtSeconds.coerceIn(1e-4f, 0.05f)
        val omega = config.omega
        val zeta = config.zeta
        val d = value - target
        if (zeta >= 0.9995f) {
            val b = velocity + omega * d
            val e = exp(-omega * dt)
            value = target + (d + b * dt) * e
            velocity = (velocity - omega * b * dt) * e
        } else {
            val wd = omega * sqrt(max(1f - zeta * zeta, 1e-6f))
            val b = (velocity + zeta * omega * d) / wd
            val e = exp(-zeta * omega * dt)
            val c = cos(wd * dt)
            val s = sin(wd * dt)
            val x = (d * c + b * s) * e
            value = target + x
            velocity = e * wd * (b * c - d * s) - zeta * omega * x
        }
        val scale = max(1f, abs(target))
        if (abs(value - target) < restTolerance * scale && abs(velocity) < restTolerance * 10f * scale) {
            value = target
            velocity = 0f
            active = false
        }
        return active
    }
}

/** Exact bilalgursen/liquid-glass smoothstep (`smooth(a, b, v)` in `engine.ts`). */
fun smoothStep(edge0: Float, edge1: Float, value: Float): Float {
    val span = edge1 - edge0
    if (abs(span) < 1e-6f) return if (value >= edge1) 1f else 0f
    val t = ((value - edge0) / span).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Exact bilalgursen/liquid-glass rubber band (`rubberBand(offset, limit, resistance)` in `engine.ts`). */
fun rubberBand(offset: Float, limit: Float, resistance: Float = PullMotionSpec.Resistance): Float {
    if (limit <= 0f) return 0f
    val a = abs(offset)
    val pull = 1f - 1f / (a * resistance / limit + 1f)
    return sign(offset) * limit * pull
}

fun saturateTanh(x: Float): Float = 1f - 2f / (exp(2f * x.coerceIn(-6f, 6f)) + 1f)

fun riseAndFall(time: Float, peak: Float, sharpness: Float): Float {
    if (time <= 0f || peak <= 0f) return 0f
    val x = time / peak
    return x.pow(sharpness) * exp(sharpness * (1f - x))
}

// --- 2. 120fps Pointer Drag & Bilalgursen GlassLens / Switch Dynamics ---

suspend fun PointerInputScope.inspectDragGestures(
    onDragStart: (down: PointerInputChange) -> Unit = {},
    onDragEnd: (change: PointerInputChange) -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDrag: (change: PointerInputChange, dragAmount: Offset) -> Unit,
) {
    awaitEachGesture {
        val initialDown = awaitFirstDown(false, PointerEventPass.Initial)
        val down = awaitFirstDown(false)
        val drag = initialDown

        onDragStart(down)
        onDrag(drag, Offset.Zero)
        val upEvent = drag(
            pointerId = drag.id,
            onDrag = { onDrag(it, it.positionChange()) },
        )
        if (upEvent == null) {
            onDragCancel()
        } else {
            onDragEnd(upEvent)
        }
    }
}

private suspend inline fun AwaitPointerEventScope.drag(
    pointerId: PointerId,
    onDrag: (PointerInputChange) -> Unit,
): PointerInputChange? {
    val isPointerUp = currentEvent.changes.fastFirstOrNull { it.id == pointerId }?.pressed != true
    if (isPointerUp) return null
    var pointer = pointerId
    while (true) {
        val change = awaitDragOrUp(pointer) ?: return null
        if (change.isConsumed) return null
        if (change.changedToUpIgnoreConsumed()) return change
        onDrag(change)
        pointer = change.id
    }
}

private suspend inline fun AwaitPointerEventScope.awaitDragOrUp(
    pointerId: PointerId,
): PointerInputChange? {
    var pointer = pointerId
    while (true) {
        val event = awaitPointerEvent()
        val dragEvent = event.changes.fastFirstOrNull { it.id == pointer } ?: return null
        if (dragEvent.changedToUpIgnoreConsumed()) {
            val otherDown = event.changes.fastFirstOrNull { it.pressed }
            if (otherDown == null) {
                return dragEvent
            } else {
                pointer = otherDown.id
            }
        } else if (dragEvent.previousPosition != dragEvent.position) {
            return dragEvent
        }
    }
}

/**
 * High-FPS Lens Drag & Slide controller tuned directly to bilalgursen/liquid-glass's
 * `SPRINGS.slide` (`omega=14, zeta=0.75`), `SPRINGS.drag` (`omega=40, zeta=0.999`),
 * and `SPRINGS.press` (`omega=16, zeta=0.6`):
 * - Stays crystal clear and swollen (`pressedScaleX`, `pressedScaleY`) until within
 *   `travelSettleFraction` (6% for GlassLens, 8% for Switch) of its destination, then
 *   smoothly settles back into the resting frosted pill!
 */
class DampedDragAnimation(
    private val animationScope: CoroutineScope,
    val initialValue: Float,
    val valueRange: ClosedRange<Float>,
    val visibilityThreshold: Float,
    val initialScale: Float = 1f,
    val pressedScaleX: Float = 1.12f,
    val pressedScaleY: Float = 1.28f,
    val slideSpring: SpringConfig = SpringConfig.Slide,
    val dragSpring: SpringConfig = SpringConfig.Drag,
    val pressSpring: SpringConfig = SpringConfig.Press,
    val travelSettleFraction: Float = 0.06f,
    val onDragStarted: DampedDragAnimation.(position: Offset) -> Unit = {},
    val onDragStopped: DampedDragAnimation.() -> Unit = {},
    val onDrag: DampedDragAnimation.(size: IntSize, dragAmount: Offset) -> Unit = { _, _ -> },
) {
    private val slideSpec = slideSpring.toComposeSpring(visibilityThreshold)
    private val dragSpec = dragSpring.toComposeSpring(visibilityThreshold)
    private val pressSpec = pressSpring.toComposeSpring(0.001f)
    private val velocitySpec = spring(0.65f, 260f, visibilityThreshold * 10f)

    private val valueAnimation = Animatable(initialValue, visibilityThreshold)
    private val velocityAnimation = Animatable(0f, 5f)
    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val scaleXAnimation = Animatable(initialScale, 0.001f)
    private val scaleYAnimation = Animatable(initialScale, 0.001f)

    private val mutatorMutex = MutatorMutex()
    private val velocityTracker = VelocityTracker()

    val value: Float get() = valueAnimation.value
    val targetValue: Float get() = valueAnimation.targetValue
    val pressProgress: Float get() = pressProgressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    val velocity: Float get() = velocityAnimation.value

    val modifier: Modifier = Modifier.pointerInput(Unit) {
        inspectDragGestures(
            onDragStart = { down ->
                onDragStarted(down.position)
                press()
            },
            onDragEnd = {
                onDragStopped()
                release()
            },
            onDragCancel = {
                onDragStopped()
                release()
            },
        ) { _, dragAmount ->
            onDrag(size, dragAmount)
        }
    }

    fun press() {
        velocityTracker.resetTracking()
        animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressSpec) }
            launch { scaleXAnimation.animateTo(pressedScaleX, pressSpec) }
            launch { scaleYAnimation.animateTo(pressedScaleY, pressSpec) }
        }
    }

    fun release() {
        animationScope.launch {
            awaitFrame()
            val span = max(valueRange.endInclusive - valueRange.start, 1e-3f)
            val threshold = span * travelSettleFraction
            if (abs(valueAnimation.value - valueAnimation.targetValue) > threshold) {
                snapshotFlow { abs(valueAnimation.value - valueAnimation.targetValue) }
                    .filter { it <= threshold }
                    .first()
            }
            launch { pressProgressAnimation.animateTo(0f, pressSpec) }
            launch { scaleXAnimation.animateTo(initialScale, pressSpec) }
            launch { scaleYAnimation.animateTo(initialScale, pressSpec) }
        }
    }

    /** Tracks active finger drag using bilalgursen's crisp `SPRINGS.drag`. */
    fun updateValue(value: Float) {
        val target = value.coerceIn(valueRange)
        animationScope.launch {
            launch { valueAnimation.animateTo(target, dragSpec) { updateVelocity() } }
        }
    }

    /** Slides smoothly on tap or release using bilalgursen's liquid `SPRINGS.slide`. */
    fun animateToValue(value: Float) {
        animationScope.launch {
            mutatorMutex.mutate {
                press()
                val target = value.coerceIn(valueRange)
                launch { valueAnimation.animateTo(target, slideSpec) { updateVelocity() } }
                if (velocity != 0f) {
                    launch { velocityAnimation.animateTo(0f, velocitySpec) }
                }
                release()
            }
        }
    }

    private fun updateVelocity() {
        velocityTracker.addPosition(System.currentTimeMillis(), Offset(value, 0f))
        val span = max(valueRange.endInclusive - valueRange.start, 1e-3f)
        val targetVelocity = velocityTracker.calculateVelocity().x / span
        animationScope.launch { velocityAnimation.animateTo(targetVelocity, velocitySpec) }
    }
}

/**
 * Internal pointer light matching bilalgursen/liquid-glass `LIGHT` (`engine.ts` lines 501-516):
 * lit softly from within where the press lands, rising in ~240ms and sinking smoothly on release.
 */
class InteractiveHighlight(
    val animationScope: CoroutineScope,
    val position: (size: Size, offset: Offset) -> Offset = { _, offset -> offset },
) {
    private val riseSpec = SpringConfig.fromPeriodAndBounce(0.24f, 0.20f).toComposeSpring(0.001f)
    private val fadeSpec = SpringConfig.fromPeriodAndBounce(0.42f, 0.0f).toComposeSpring(0.001f)
    private val positionSpec = SpringConfig.Press.toComposeSpring(0.5f)

    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val positionAnimation = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)

    private var startPosition = Offset.Zero
    val pressProgress: Float get() = pressProgressAnimation.value
    val offset: Offset get() = positionAnimation.value - startPosition

    private val shader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        RuntimeShader(
            """
uniform float2 size;
layout(color) uniform half4 color;
uniform float radius;
uniform float2 position;

half4 main(float2 coord) {
    float dist = distance(coord, position);
    float intensity = smoothstep(radius, radius * 0.35, dist);
    return color * intensity;
}""",
        )
    } else {
        null
    }

    val modifier: Modifier = Modifier.drawWithContent {
        val progress = pressProgressAnimation.value.coerceIn(0f, 1.2f)
        if (progress > 0.005f) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
                drawRect(Color.White.copy(0.06f * progress.coerceAtMost(1f)), blendMode = BlendMode.Plus)
                shader.apply {
                    val pos = position(size, positionAnimation.value)
                    setFloatUniform("size", size.width, size.height)
                    setColorUniform("color", Color.White.copy(0.18f * progress.coerceAtMost(1f)).toArgb())
                    setFloatUniform("radius", (size.maxDimension * 0.90f).coerceIn(36f * density, 180f * density))
                    setFloatUniform(
                        "position",
                        pos.x.fastCoerceIn(0f, size.width),
                        pos.y.fastCoerceIn(0f, size.height),
                    )
                }
                drawRect(ShaderBrush(shader), blendMode = BlendMode.Plus)
            } else {
                drawRect(Color.White.copy(0.16f * progress.coerceAtMost(1f)), blendMode = BlendMode.Plus)
            }
        }
        drawContent()
    }

    val gestureModifier: Modifier = Modifier.pointerInput(animationScope) {
        inspectDragGestures(
            onDragStart = { down ->
                startPosition = down.position
                animationScope.launch {
                    launch { pressProgressAnimation.animateTo(1f, riseSpec) }
                    launch { positionAnimation.snapTo(startPosition) }
                }
            },
            onDragEnd = {
                animationScope.launch {
                    launch { pressProgressAnimation.animateTo(0f, fadeSpec) }
                    launch { positionAnimation.animateTo(startPosition, Offset.VectorConverter.let { spring(0.6f, 256f, Offset.VisibilityThreshold) }) }
                }
            },
            onDragCancel = {
                animationScope.launch {
                    launch { pressProgressAnimation.animateTo(0f, fadeSpec) }
                    launch { positionAnimation.animateTo(startPosition, spring(0.6f, 256f, Offset.VisibilityThreshold)) }
                }
            },
        ) { change, _ ->
            animationScope.launch { positionAnimation.snapTo(change.position) }
        }
    }
}

/**
 * Pure-GPU bilalgursen/liquid-glass button swell & rubber-band gel pull (`PULL` + `PRESS_SCALE`):
 * - On press: swells gently (`min(1.055, 1 + 5.5dp / maxDim)`) on `SPRINGS.press` (`omega=16, zeta=0.6`).
 * - While held & nudged: follows the finger through `rubberBand(offset, limit, 0.55)` and stretches
 *   subtly along the pull axis while thinning across by `1 / sqrt(stretch)`.
 * - On release: springs back like gel (`PULL.release = 0.5s, releaseBounce = 0.42`).
 * - Zero layout passes (100% GPU `graphicsLayer`), never intercepts vertical scrolling!
 */
fun Modifier.glassPullPress(
    enabled: Boolean = true,
    pullEnabled: Boolean = true,
): Modifier = composed {
    if (!enabled) return@composed this
    val scope = rememberCoroutineScope()
    val pressAnim = remember { Animatable(0f) }
    val pullX = remember { Animatable(0f) }
    val pullY = remember { Animatable(0f) }
    var boxSize = remember { IntSize.Zero }

    val pressSpec = remember { SpringConfig.Press.toComposeSpring(0.001f) }
    val releaseSpec = remember { SpringConfig.PullRelease.toComposeSpring(0.05f) }

    this
        .onSizeChanged { boxSize = it }
        .graphicsLayer {
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)
            val longer = max(w, h)
            val maxGrowPx = PullMotionSpec.MaxGrowDp * density
            val targetPressScale = min(PullMotionSpec.PressScale, 1f + maxGrowPx / longer)
            val p = pressAnim.value
            val baseScale = 1f + (targetPressScale - 1f) * p

            val px = pullX.value
            val py = pullY.value
            val small = longer <= PullMotionSpec.SmallUntilDp * density
            val maxStretch = if (small) PullMotionSpec.SmallStretchMax else PullMotionSpec.StretchMax
            val sxRaw = (1f + PullMotionSpec.Stretch * abs(px) / w).coerceAtMost(1f + maxStretch)
            val syRaw = (1f + PullMotionSpec.Stretch * abs(py) / h).coerceAtMost(1f + maxStretch)
            val stretchX = sxRaw / sqrt(syRaw)
            val stretchY = syRaw / sqrt(sxRaw)

            translationX = px
            translationY = py
            scaleX = baseScale * stretchX
            scaleY = baseScale * stretchY
            transformOrigin = TransformOrigin.Center
        }
        .pointerInput(enabled, pullEnabled) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val startPos = down.position
                scope.launch {
                    pressAnim.animateTo(1f, pressSpec)
                }
                val pid = down.id
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == pid } ?: break
                    if (ch.changedToUpIgnoreConsumed() || !ch.pressed) {
                        scope.launch {
                            launch { pressAnim.animateTo(0f, pressSpec) }
                            launch { pullX.animateTo(0f, releaseSpec) }
                            launch { pullY.animateTo(0f, releaseSpec) }
                        }
                        break
                    }
                    if (pullEnabled && boxSize.width > 0 && boxSize.height > 0) {
                        val longer = max(boxSize.width, boxSize.height).toFloat()
                        val small = longer <= PullMotionSpec.SmallUntilDp * density
                        val limit = if (small) {
                            PullMotionSpec.SmallReachDp * density + PullMotionSpec.SmallReachPerDp * longer
                        } else {
                            min(
                                PullMotionSpec.ReachDp * density + PullMotionSpec.ReachPerDp * longer,
                                PullMotionSpec.ReachMaxDp * density,
                            )
                        }
                        val dx = ch.position.x - startPos.x
                        val dy = ch.position.y - startPos.y
                        val rx = rubberBand(dx, limit, PullMotionSpec.Resistance)
                        val ry = rubberBand(dy, limit, PullMotionSpec.Resistance)
                        scope.launch {
                            pullX.snapTo(rx)
                            pullY.snapTo(ry)
                        }
                    }
                }
            }
        }
}

/**
 * Lightweight pure-GPU tactile spring press for cards & inset rows (0 layout passes, 120fps).
 */
fun Modifier.tactilePress(
    enabled: Boolean = true,
    pressedScale: Float = 0.985f,
): Modifier = composed {
    if (!enabled) return@composed this
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val pressSpec = remember { SpringConfig.Press.toComposeSpring(0.001f) }
    this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            transformOrigin = TransformOrigin.Center
        }
        .pointerInput(enabled, pressedScale) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                scope.launch { scale.animateTo(pressedScale, pressSpec) }
                val pid = down.id
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == pid } ?: break
                    if (ch.changedToUpIgnoreConsumed() || !ch.pressed) {
                        scope.launch { scale.animateTo(1f, pressSpec) }
                        break
                    }
                }
            }
        }
}
