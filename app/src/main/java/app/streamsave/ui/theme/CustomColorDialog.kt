package app.streamsave.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.streamsave.data.LiquidGlassMode
import app.streamsave.data.ThemeColorStyle
import app.streamsave.ui.glass.GlassButtonStyle
import app.streamsave.ui.glass.GlassShapes
import app.streamsave.ui.glass.GlassText
import app.streamsave.ui.glass.GlassTypography
import app.streamsave.ui.glass.HctColorEngine
import app.streamsave.ui.glass.LiquidAlertDialog
import app.streamsave.ui.glass.LiquidButton
import app.streamsave.ui.glass.LiquidTextField
import app.streamsave.ui.glass.LocalGlassPalette
import kotlin.math.roundToInt

/**
 * Custom color picker dialog built strictly with bilalgursen/liquid-glass `LiquidAlertDialog`
 * (`38dp` concentric geometry + spring enter/exit), featuring side-by-side Light & Dark live
 * `MiniScreen` previews, `#RRGGBB` hex input, and interactive 2D Saturation/Value + Hue picker.
 */
@Composable
fun CustomColorDialog(
    title: String,
    initialArgb: Int,
    colorStyle: ThemeColorStyle,
    pureBlack: Boolean,
    floatingBar: Boolean,
    glassMode: LiquidGlassMode,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val palette = LocalGlassPalette.current
    val haptic = LocalHapticFeedback.current

    val initHsv = remember(initialArgb) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(initialArgb, hsv)
        hsv
    }
    var hue by remember(initialArgb) { mutableFloatStateOf(initHsv[0]) }
    var sat by remember(initialArgb) { mutableFloatStateOf(initHsv[1].coerceIn(0f, 1f)) }
    var value by remember(initialArgb) { mutableFloatStateOf(initHsv[2].coerceIn(0f, 1f)) }

    val currentArgb = remember(hue, sat, value) {
        android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value))
    }
    var hexText by remember(initialArgb) { mutableStateOf(formatRgbHex(initialArgb)) }

    fun syncHexFromHsv() {
        hexText = formatRgbHex(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
    }

    val lightPreview = rememberPreviewPalette(
        dark = false,
        pureBlack = false,
        seedArgb = currentArgb,
        style = colorStyle,
    )
    val darkPreview = rememberPreviewPalette(
        dark = true,
        pureBlack = pureBlack,
        seedArgb = currentArgb,
        style = colorStyle,
    )

    LiquidAlertDialog(
        onDismissRequest = onDismiss,
        title = title,
        message = "",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Side-by-side Light + Dark MiniScreen live preview (exact 72x96dp compact ratio)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(78.dp)
                        .height(104.dp)
                        .clip(GlassShapes.md)
                        .border(0.6.dp, palette.cardBorder, GlassShapes.md),
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawMiniPhoneScreen(lightPreview, floatingBar, glassMode)
                    }
                }
                Box(
                    modifier = Modifier
                        .width(78.dp)
                        .height(104.dp)
                        .clip(GlassShapes.md)
                        .border(0.6.dp, palette.cardBorder, GlassShapes.md),
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawMiniPhoneScreen(darkPreview, floatingBar, glassMode)
                    }
                }
            }

            // Editable #RRGGBB hex field + live color dot
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(GlassShapes.capsule)
                        .background(Color(currentArgb))
                        .border(1.dp, palette.cardBorder, GlassShapes.capsule),
                )
                LiquidTextField(
                    value = hexText,
                    onValueChange = { raw ->
                        val cleaned = raw.uppercase().filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }.take(7)
                        hexText = cleaned
                        parseHexRgb(cleaned)?.let { parsed ->
                            val hsv = FloatArray(3)
                            android.graphics.Color.colorToHSV(parsed, hsv)
                            hue = hsv[0]
                            sat = hsv[1]
                            value = hsv[2]
                        }
                    },
                    placeholder = "#007AFF",
                    minHeight = 46.dp,
                    maxLines = 1,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.weight(1f),
                )
            }

            // 2D Saturation / Value Color Panel
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(GlassShapes.md)
                    .border(0.75.dp, palette.cardBorder, GlassShapes.md)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            fun applyPos(pos: Offset) {
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                sat = (pos.x / w).coerceIn(0f, 1f)
                                value = (1f - pos.y / h).coerceIn(0f, 1f)
                                syncHexFromHsv()
                            }
                            applyPos(down.position)
                            val pid = down.id
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == pid } ?: break
                                if (ch.changedToUpIgnoreConsumed() || !ch.pressed) break
                                ch.consume()
                                applyPos(ch.position)
                            }
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val pureHue = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                    drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHue)))
                    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val pad = 11.dp.toPx()
                    val cx = (sat * size.width).coerceIn(pad, (size.width - pad).coerceAtLeast(pad))
                    val cy = ((1f - value) * size.height).coerceIn(pad, (size.height - pad).coerceAtLeast(pad))
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.35f),
                        radius = 10.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 8.5.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.4.dp.toPx()),
                    )
                }
            }

            // Hue Spectrum Slider Bar
            val hueStops = remember {
                listOf(
                    Color(0xFFFF0000),
                    Color(0xFFFFFF00),
                    Color(0xFF00FF00),
                    Color(0xFF00FFFF),
                    Color(0xFF0000FF),
                    Color(0xFFFF00FF),
                    Color(0xFFFF0000),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(GlassShapes.capsule)
                    .border(0.75.dp, palette.cardBorder, GlassShapes.capsule)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var lastStep = (hue / 15f).roundToInt()
                            fun applyX(x: Float) {
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                hue = ((x / w).coerceIn(0f, 1f) * 360f).coerceAtMost(359.9f)
                                val step = (hue / 15f).roundToInt()
                                if (step != lastStep) {
                                    lastStep = step
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                syncHexFromHsv()
                            }
                            applyX(down.position.x)
                            val pid = down.id
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == pid } ?: break
                                if (ch.changedToUpIgnoreConsumed() || !ch.pressed) break
                                ch.consume()
                                applyX(ch.position.x)
                            }
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.height * 0.5f
                    drawRoundRect(
                        brush = Brush.horizontalGradient(hueStops),
                        cornerRadius = CornerRadius(r, r),
                    )
                    val cx = (hue / 360f).coerceIn(0f, 1f) * (size.width - size.height) + r
                    drawCircle(
                        color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))),
                        radius = r - 2.dp.toPx(),
                        center = Offset(cx, r),
                    )
                    drawCircle(
                        color = Color.White,
                        radius = r - 2.dp.toPx(),
                        center = Offset(cx, r),
                        style = Stroke(width = 2.4.dp.toPx()),
                    )
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LiquidButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    style = GlassButtonStyle.SECONDARY,
                    minHeight = 46.dp,
                )
                LiquidButton(
                    text = "确定",
                    onClick = { onConfirm(currentArgb) },
                    modifier = Modifier.weight(1f),
                    style = GlassButtonStyle.PRIMARY,
                    minHeight = 46.dp,
                )
            }
        }
    }
}

private fun formatRgbHex(argb: Int): String =
    String.format("#%06X", argb and 0xFFFFFF)

private fun parseHexRgb(text: String): Int? {
    val clean = text.removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toIntOrNull(16) ?: return null
    return (0xFF shl 24) or rgb
}
