package app.streamsave.ui.glass

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import app.streamsave.data.ThemeColorStyle
import app.streamsave.data.ThemeDefaults
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Semantic icon badge roles modeled after prism_ui's 4-role `GlyphTone` system.
 */
enum class GlyphTone {
    CONNECTION,
    DATA,
    SETTINGS,
    SYSTEM,
}

@Immutable
data class GlyphFillPair(
    val container: Color,
    val content: Color,
)

@Immutable
data class GlyphFills(
    val connection: GlyphFillPair,
    val data: GlyphFillPair,
    val settings: GlyphFillPair,
    val system: GlyphFillPair,
) {
    fun of(tone: GlyphTone): GlyphFillPair = when (tone) {
        GlyphTone.CONNECTION -> connection
        GlyphTone.DATA -> data
        GlyphTone.SETTINGS -> settings
        GlyphTone.SYSTEM -> system
    }
}

/**
 * Perceptually uniform HCT-compatible color space (OkLCH hue/chroma + CIE L* tone in [0..100])
 * written in pure Kotlin with zero external dependencies.
 * Implements prism_ui's exact 4 ColorStyle algorithms (鲜明 / 氛围 / 柔和 / 单色),
 * `toPureBlack` tone shifting, and 4-role `GlyphFills` hue rotation with error avoidance.
 */
object HctColorEngine {

    data class Hct(val hue: Double, val chroma: Double, val tone: Double)

    // --- sRGB <-> Linear RGB <-> CIE XYZ (D65) <-> CIE L* & OkLab ---

    private fun srgbToLinear(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun linearToSrgb(c: Double): Double {
        val clamped = c.coerceIn(0.0, 1.0)
        return if (clamped <= 0.0031308) 12.92 * clamped else 1.055 * clamped.pow(1.0 / 2.4) - 0.055
    }

    private fun labF(t: Double): Double =
        if (t > 0.008856451679035631) cbrt(t) else (7.787037037037037 * t + 16.0 / 116.0)

    private fun labFInv(ft: Double): Double =
        if (ft > 0.20689655172413793) ft * ft * ft else (ft - 16.0 / 116.0) / 7.787037037037037

    private fun yFromTone(tone: Double): Double {
        val ft = (tone.coerceIn(0.0, 100.0) + 16.0) / 116.0
        return labFInv(ft)
    }

    private fun toneFromY(y: Double): Double =
        (116.0 * labF(y.coerceIn(0.0, 1.0)) - 16.0).coerceIn(0.0, 100.0)

    fun argbToHct(argb: Int): Hct {
        val r = srgbToLinear(((argb shr 16) and 0xFF) / 255.0)
        val g = srgbToLinear(((argb shr 8) and 0xFF) / 255.0)
        val b = srgbToLinear((argb and 0xFF) / 255.0)

        // CIE Y luminance -> exact CIE L* tone in [0, 100]
        val y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b
        val tone = toneFromY(y)

        // OkLab for perceptual hue & chroma (scaled to HCT-comparable 0..120 range)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)

        val a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
        val bk = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s

        val okC = sqrt(a * a + bk * bk)
        val hueDeg = ((atan2(bk, a) * 180.0 / PI) % 360.0 + 360.0) % 360.0
        // Scale OkLab chroma (~0..0.32) to HCT chroma (~0..115) so prism_ui's exact thresholds apply!
        val hctChroma = (okC * 355.0).coerceIn(0.0, 130.0)
        return Hct(hue = hueDeg, chroma = hctChroma, tone = tone)
    }

    private fun oklchToLinearRgb(okL: Double, okC: Double, hueRad: Double): Triple<Double, Double, Double> {
        val a = okC * cos(hueRad)
        val bk = okC * sin(hueRad)
        val l_ = okL + 0.3963377774 * a + 0.2158037573 * bk
        val m_ = okL - 0.1055613458 * a - 0.0638541728 * bk
        val s_ = okL - 0.0894841775 * a - 1.2914855480 * bk

        val l = l_ * l_ * l_
        val m = m_ * m_ * m_
        val s = s_ * s_ * s_

        val r = +4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
        val g = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
        val b = -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s
        return Triple(r, g, b)
    }

    private fun inGamut(r: Double, g: Double, b: Double): Boolean =
        r in -1e-4..1.0001 && g in -1e-4..1.0001 && b in -1e-4..1.0001

    /**
     * Solves for exact target CIE L* tone and maximum in-gamut chroma up to [chroma] at [hue].
     */
    fun hctToArgb(hue: Double, chroma: Double, tone: Double): Int {
        val clampedTone = tone.coerceIn(0.0, 100.0)
        if (clampedTone <= 0.05) return 0xFF000000.toInt()
        if (clampedTone >= 99.95) return 0xFFFFFFFF.toInt()

        val targetY = yFromTone(clampedTone)
        val targetOkC = (chroma.coerceAtLeast(0.0)) / 355.0
        val normHue = ((hue % 360.0) + 360.0) % 360.0
        val hueRad = normHue * PI / 180.0

        fun solveOkL(c: Double): Pair<Double, Triple<Double, Double, Double>> {
            var lo = 0.0
            var hi = 1.0
            var mid = cbrt(targetY)
            var rgb = oklchToLinearRgb(mid, c, hueRad)
            repeat(18) {
                mid = (lo + hi) * 0.5
                rgb = oklchToLinearRgb(mid, c, hueRad)
                val y = 0.2126729 * rgb.first + 0.7151522 * rgb.second + 0.0721750 * rgb.third
                if (y < targetY) lo = mid else hi = mid
            }
            return mid to rgb
        }

        val (_, fullRgb) = solveOkL(targetOkC)
        val finalRgb = if (inGamut(fullRgb.first, fullRgb.second, fullRgb.third)) {
            fullRgb
        } else {
            var loC = 0.0
            var hiC = targetOkC
            var bestRgb = solveOkL(0.0).second
            repeat(16) {
                val midC = (loC + hiC) * 0.5
                val (_, candidate) = solveOkL(midC)
                if (inGamut(candidate.first, candidate.second, candidate.third)) {
                    bestRgb = candidate
                    loC = midC
                } else {
                    hiC = midC
                }
            }
            bestRgb
        }

        val r8 = (linearToSrgb(finalRgb.first) * 255.0).roundToInt().coerceIn(0, 255)
        val g8 = (linearToSrgb(finalRgb.second) * 255.0).roundToInt().coerceIn(0, 255)
        val b8 = (linearToSrgb(finalRgb.third) * 255.0).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r8 shl 16) or (g8 shl 8) or b8
    }

    fun hctColor(hue: Double, chroma: Double, tone: Double, alpha: Float = 1f): Color =
        Color(hctToArgb(hue, chroma, tone)).copy(alpha = alpha)

    fun sanitizeHue(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    private fun hueDiff(a: Double, b: Double): Double =
        180.0 - abs(abs(sanitizeHue(a) - sanitizeHue(b)) - 180.0)

    /** prism_ui `_accent()`: Light clamps tone [35, 60], Dark lifts +3 clamped [50, 75]. */
    private fun accentPair(seed: Hct, dark: Boolean): Pair<Color, Color> {
        val tone = if (dark) (seed.tone + 3.0).coerceIn(50.0, 75.0) else seed.tone.coerceIn(35.0, 60.0)
        val primary = hctColor(seed.hue, seed.chroma, tone)
        val onPrimary = if (tone <= 60.0) Color.White else hctColor(seed.hue, seed.chroma.coerceAtMost(48.0), 10.0)
        return primary to onPrimary
    }

    /** Readable foreground (white or black) matching prism_ui `(L + 0.05)^2 > 0.15`. */
    fun highContrastInk(background: Color): Color {
        val lum = background.luminance().toDouble()
        return if ((lum + 0.05).pow(2.0) > 0.15) Color.Black else Color.White
    }

    /**
     * Generates a complete `GlassColorPalette` adhering 1:1 to `prism_ui` ColorStyle + PureBlack
     * + 4-role `GlyphFills`, mapped cleanly onto StreamSave's Liquid Glass tokens.
     */
    fun buildPalette(
        dark: Boolean,
        pureBlack: Boolean,
        seedArgb: Int,
        style: ThemeColorStyle,
    ): GlassColorPalette {
        val seed = argbToHct(seedArgb)
        val isMono = style == ThemeColorStyle.MONOCHROME
        val isTinted = style == ThemeColorStyle.TINTED
        val isSoft = style == ThemeColorStyle.SOFT

        // 1. Primary & OnPrimary
        val (primary, onPrimary, primaryTone, primaryChroma) = when (style) {
            ThemeColorStyle.VIVID, ThemeColorStyle.TINTED -> {
                val (p, onP) = accentPair(seed, dark)
                val pHct = argbToHct(p.toArgb())
                Quad(p, onP, pHct.tone, pHct.chroma)
            }
            ThemeColorStyle.SOFT -> {
                val softChroma = min(seed.chroma, 48.0).coerceAtLeast(if (seed.chroma < 8.0) seed.chroma else 28.0)
                val pTone = if (dark) 78.0 else 42.0
                val onTone = if (dark) 18.0 else 100.0
                Quad(
                    hctColor(seed.hue, softChroma, pTone),
                    hctColor(seed.hue, softChroma, onTone),
                    pTone,
                    softChroma,
                )
            }
            ThemeColorStyle.MONOCHROME -> {
                val pTone = if (dark) 92.0 else 16.0
                val onTone = if (dark) 12.0 else 100.0
                Quad(
                    hctColor(seed.hue, 0.0, pTone),
                    hctColor(seed.hue, 0.0, onTone),
                    pTone,
                    0.0,
                )
            }
        }

        val containerChroma = if (isMono) 0.0 else min(primaryChroma, 48.0)
        val primaryContainer = hctColor(seed.hue, containerChroma, if (dark) 28.0 else 90.0)
        val onPrimaryContainer = hctColor(seed.hue, containerChroma, if (dark) 90.0 else 28.0)

        // 2. Neutral & Surface Chroma (exact prism_ui caps)
        val tintChroma = min(seed.chroma / 6.0, 10.0)
        val bgChroma = when {
            isMono -> 0.0
            isTinted -> tintChroma
            else -> if (dark) 3.0 else 1.5
        }
        val surfaceChroma = when {
            isMono -> 0.0
            isTinted -> tintChroma
            else -> 3.0
        }
        val outlineChroma = when {
            isMono -> 0.0
            isTinted -> tintChroma
            else -> 4.0
        }

        // 3. Surface Tones + Exact `toPureBlack` shift when dark && pureBlack
        val baseBgTone = if (dark) 7.0 else 95.5
        val shift = if (dark && pureBlack) baseBgTone else 0.0

        val background = if (dark && pureBlack) {
            Color.Black
        } else {
            hctColor(seed.hue, bgChroma, baseBgTone)
        }
        val card = if (!dark) {
            if (isTinted) hctColor(seed.hue, (tintChroma * 0.45).coerceAtMost(4.5), 99.5) else Color.White
        } else {
            hctColor(seed.hue, surfaceChroma, (15.0 - shift * 0.65).coerceAtLeast(8.5))
        }
        val inputFill = if (!dark) {
            hctColor(seed.hue, surfaceChroma, 94.5)
        } else {
            hctColor(seed.hue, surfaceChroma, (21.0 - shift * 0.65).coerceAtLeast(13.5))
        }
        val secondaryFill = if (!dark) {
            hctColor(seed.hue, surfaceChroma, 92.0)
        } else {
            hctColor(seed.hue, surfaceChroma, (22.0 - shift * 0.60).coerceAtLeast(14.5))
        }
        val trackFill = if (!dark) {
            hctColor(seed.hue, surfaceChroma, 90.5)
        } else {
            hctColor(seed.hue, surfaceChroma, (23.0 - shift * 0.55).coerceAtLeast(16.0))
        }
        val segmentThumb = if (!dark) {
            Color.White
        } else {
            hctColor(seed.hue, surfaceChroma, (32.0 - shift * 0.45).coerceAtLeast(25.0))
        }

        val onBackground = if (dark) hctColor(seed.hue, if (isMono) 0.0 else 2.0, 98.0) else Color(0xFF000000)
        val onSurface = if (dark) hctColor(seed.hue, if (isMono) 0.0 else 2.5, 97.0) else Color(0xFF1C1C1E)
        val onSurfaceSecondary = if (dark) {
            hctColor(seed.hue, if (isMono) 0.0 else surfaceChroma * 0.8, 67.0)
        } else {
            hctColor(seed.hue, if (isMono) 0.0 else surfaceChroma * 0.8, 45.0)
        }
        val onSurfaceTertiary = if (dark) {
            hctColor(seed.hue, if (isMono) 0.0 else surfaceChroma * 0.7, 46.0)
        } else {
            hctColor(seed.hue, if (isMono) 0.0 else surfaceChroma * 0.7, 58.0)
        }

        val cardBorder = if (dark) {
            hctColor(seed.hue, outlineChroma, 92.0, alpha = if (pureBlack) 0.14f else 0.12f)
        } else {
            hctColor(seed.hue, outlineChroma, 12.0, alpha = 0.06f)
        }
        val divider = if (dark) {
            hctColor(seed.hue, outlineChroma, 90.0, alpha = 0.14f)
        } else {
            hctColor(seed.hue, outlineChroma, 12.0, alpha = 0.10f)
        }

        val dockSurface = if (dark) {
            hctColor(seed.hue, surfaceChroma, (18.0 - shift * 0.5).coerceAtLeast(12.0), alpha = 0.58f)
        } else {
            hctColor(seed.hue, if (isTinted) tintChroma * 0.5 else 1.5, 98.0, alpha = 0.66f)
        }
        val modalSurface = if (dark) {
            hctColor(seed.hue, surfaceChroma, (20.0 - shift * 0.45).coerceAtLeast(14.0), alpha = 0.72f)
        } else {
            hctColor(seed.hue, if (isTinted) tintChroma * 0.5 else 1.5, 98.5, alpha = 0.78f)
        }
        val scrim = if (dark) Color.Black.copy(alpha = 0.54f) else Color.Black.copy(alpha = 0.28f)

        // 4. Status Fills (`vivid`/`tinted` vs `soft`/`monochrome`)
        val destructive = if (dark) Color(0xFFFF4245) else Color(0xFFFF383C)
        val success = if (isSoft || isMono) {
            val gHct = argbToHct(0xFF4CAF50.toInt())
            hctColor(gHct.hue, if (isMono) 0.0 else gHct.chroma.coerceAtMost(48.0), if (dark) 78.0 else 42.0)
        } else {
            accentPair(argbToHct(0xFF34C759.toInt()), dark).first
        }
        val warning = if (isSoft || isMono) {
            val oHct = argbToHct(0xFFFF9800.toInt())
            hctColor(oHct.hue, if (isMono) 0.0 else oHct.chroma.coerceAtMost(48.0), if (dark) 78.0 else 48.0)
        } else {
            accentPair(argbToHct(0xFFFF8D28.toInt()), dark).first
        }

        // 5. 4-Role Semantic `GlyphFills` (exact prism_ui hue rotation & monochrome step rules)
        val errorHue = argbToHct(destructive.toArgb()).hue
        val glyphFills = if (isMono) {
            val toneNudge = ((seed.tone - 50.0) / 10.0).coerceIn(-2.0, 2.0)
            fun monoPair(lightT: Double, darkT: Double): GlyphFillPair {
                val t = (if (dark) darkT else lightT) + toneNudge
                val bg = hctColor(seed.hue, 0.0, t.coerceIn(8.0, 96.0))
                return GlyphFillPair(bg, highContrastInk(bg))
            }
            GlyphFills(
                connection = monoPair(16.0, 92.0),
                data = monoPair(30.0, 80.0),
                settings = monoPair(44.0, 68.0),
                system = monoPair(56.0, 54.0),
            )
        } else {
            val baseTone = primaryTone.coerceIn(if (dark) 48.0 else 40.0, if (dark) 68.0 else 56.0)
            val dataHueRaw = sanitizeHue(seed.hue + 108.0)
            val dataHue = if (hueDiff(dataHueRaw, errorHue) < 35.0) sanitizeHue(errorHue + 45.0) else dataHueRaw
            val settingsHueRaw = sanitizeHue(seed.hue - 60.0)
            val settingsHue = if (hueDiff(settingsHueRaw, errorHue) < 35.0) sanitizeHue(errorHue - 45.0) else settingsHueRaw

            val badgeChroma = seed.chroma.coerceIn(32.0, 88.0)
            val connBg = primary
            val dataBg = hctColor(dataHue, badgeChroma, baseTone)
            val settingsBg = hctColor(settingsHue, badgeChroma, baseTone)
            val sysTone = if (seed.chroma < 24.0) {
                (baseTone + if (dark) -14.0 else 14.0).coerceIn(28.0, 74.0)
            } else {
                if (dark) 54.0 else 52.0
            }
            val sysBg = hctColor(seed.hue, min(seed.chroma / 4.0, 12.0), sysTone)

            GlyphFills(
                connection = GlyphFillPair(connBg, onPrimary),
                data = GlyphFillPair(dataBg, highContrastInk(dataBg)),
                settings = GlyphFillPair(settingsBg, highContrastInk(settingsBg)),
                system = GlyphFillPair(sysBg, highContrastInk(sysBg)),
            )
        }

        return GlassColorPalette(
            dark = dark,
            pureBlack = pureBlack,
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
            onDestructive = Color.White,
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
            glyphFills = glyphFills,
        )
    }

    /**
     * Reads Android 12+ Material You system wallpaper accent color (`system_accent1_500`),
     * falling back cleanly to `DEFAULT_PRIMARY_COLOR` on Android 10–11.
     */
    fun resolveSystemAccentArgb(context: Context, dark: Boolean): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val resId = if (dark) android.R.color.system_accent1_300 else android.R.color.system_accent1_600
            return try {
                context.getColor(resId)
            } catch (_: Exception) {
                ThemeDefaults.DEFAULT_PRIMARY_COLOR
            }
        }
        return ThemeDefaults.DEFAULT_PRIMARY_COLOR
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}

/**
 * Font catalog supporting "默认" (system default), built-in platform families, and dynamically
 * discovered installed Android system fonts (enumerated from `/system/etc/fonts.xml` and `/system/fonts`).
 */
data class FontOption(
    val id: String,
    val displayName: String,
    val subtitle: String = "",
    val fontPath: String? = null,
)

object SystemFontCatalog {
    const val KEY_DEFAULT = ""
    const val KEY_SANS = "builtin:sans"
    const val KEY_SERIF = "builtin:serif"
    const val KEY_MONOSPACE = "builtin:monospace"

    private val cachedTypefaces = java.util.concurrent.ConcurrentHashMap<String, FontFamily>()

    fun displayNameFor(fontKey: String): String = when {
        fontKey.isBlank() -> "默认"
        fontKey == KEY_SANS -> "无衬线体"
        fontKey == KEY_SERIF -> "衬线体"
        fontKey == KEY_MONOSPACE -> "等宽体"
        fontKey.startsWith("file:") -> {
            val file = File(fontKey.removePrefix("file:"))
            formatFontFileName(file.nameWithoutExtension)
        }
        else -> fontKey
    }

    fun resolveFontFamily(fontKey: String): FontFamily = when {
        fontKey.isBlank() -> FontFamily.Default
        fontKey == KEY_SANS -> FontFamily.SansSerif
        fontKey == KEY_SERIF -> FontFamily.Serif
        fontKey == KEY_MONOSPACE -> FontFamily.Monospace
        fontKey.startsWith("file:") -> {
            cachedTypefaces.getOrPut(fontKey) {
                val path = fontKey.removePrefix("file:")
                try {
                    val f = File(path)
                    if (f.exists() && f.canRead()) {
                        FontFamily(Typeface.createFromFile(f))
                    } else {
                        FontFamily.Default
                    }
                } catch (_: Exception) {
                    FontFamily.Default
                }
            }
        }
        else -> {
            cachedTypefaces.getOrPut(fontKey) {
                try {
                    FontFamily(Typeface.create(fontKey, Typeface.NORMAL))
                } catch (_: Exception) {
                    FontFamily.Default
                }
            }
        }
    }

    /** Enumerates built-in & installed Android system font files (call off main thread). */
    fun loadInstalledFonts(): List<FontOption> {
        val result = mutableListOf(
            FontOption(KEY_SANS, "Sans Serif", "系统无衬线字体"),
            FontOption(KEY_SERIF, "Serif", "系统衬线字体"),
            FontOption(KEY_MONOSPACE, "Monospace", "系统等宽字体"),
        )
        val seenNames = mutableSetOf("sans serif", "serif", "monospace")
        val fontDirs = listOf(File("/system/fonts"), File("/product/fonts"), File("/system_ext/fonts"))
        val candidates = mutableListOf<Pair<String, File>>()

        for (dir in fontDirs) {
            val files = try {
                dir.listFiles()
            } catch (_: SecurityException) {
                null
            } ?: continue
            for (file in files) {
                val lower = file.name.lowercase()
                if (!file.isFile || (!lower.endsWith(".ttf") && !lower.endsWith(".otf"))) continue
                // Skip emoji, symbols, italic/bold variants — keep clean Regular / base faces
                if (lower.contains("emoji") || lower.contains("symbol") || lower.contains("math") ||
                    lower.contains("italic") || lower.contains("bold") || lower.contains("thin") ||
                    lower.contains("light") || lower.contains("black") || lower.contains("condensed") ||
                    lower.contains("medium") || lower.contains("braille") || lower.contains("egyptian") ||
                    lower.contains("cuneiform") || lower.contains("hieroglyph")
                ) continue
                val nice = formatFontFileName(file.nameWithoutExtension)
                if (nice.length < 3) continue
                if (seenNames.add(nice.lowercase())) {
                    candidates += nice to file
                }
            }
        }

        // Prioritize familiar Latin & CJK families first, then alphabetical
        candidates.sortWith(
            compareBy<Pair<String, File>>(
                {
                    val l = it.first.lowercase()
                    when {
                        l.contains("roboto") -> 0
                        l.contains("noto sans cjk") || l.contains("notosanssc") -> 1
                        l.contains("noto serif") -> 2
                        l.contains("noto sans") -> 3
                        l.contains("cutive") || l.contains("droid") || l.contains("carrois") || l.contains("coming") -> 4
                        else -> 5
                    }
                },
                { it.first.lowercase() },
            ),
        )

        candidates.take(28).forEach { (name, file) ->
            result += FontOption(
                id = "file:${file.absolutePath}",
                displayName = name,
                subtitle = file.name,
                fontPath = file.absolutePath,
            )
        }
        return result
    }

    private fun formatFontFileName(raw: String): String =
        raw.removeSuffix("-Regular")
            .removeSuffix("_Regular")
            .removeSuffix("Regular")
            .replace('-', ' ')
            .replace('_', ' ')
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .trim()
}
