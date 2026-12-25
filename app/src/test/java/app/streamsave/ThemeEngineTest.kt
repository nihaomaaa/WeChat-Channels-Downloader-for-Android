package app.streamsave

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.streamsave.data.ThemeColorStyle
import app.streamsave.data.ThemeDefaults
import app.streamsave.ui.glass.HctColorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ThemeEngineTest {

    @Test
    fun hctRoundTripPreservesToneAndHueAcrossAllPresets() {
        for (argb in ThemeDefaults.DEFAULT_PRIMARY_COLORS) {
            val hct = HctColorEngine.argbToHct(argb)
            val rebuilt = HctColorEngine.hctToArgb(hct.hue, hct.chroma, hct.tone)
            val hct2 = HctColorEngine.argbToHct(rebuilt)
            assertTrue("Tone drifted for ${Integer.toHexString(argb)}: ${hct.tone} vs ${hct2.tone}", abs(hct.tone - hct2.tone) < 1.2)
            if (hct.chroma > 10.0) {
                val hueDiff = 180.0 - abs(abs(hct.hue - hct2.hue) - 180.0)
                assertTrue("Hue drifted for ${Integer.toHexString(argb)}: $hueDiff", hueDiff < 2.5)
            }
        }
    }

    @Test
    fun pureBlackAppliesOnlyInDarkModeAndShiftsCardDarker() {
        val seed = ThemeDefaults.DEFAULT_PRIMARY_COLOR
        val darkStd = HctColorEngine.buildPalette(dark = true, pureBlack = false, seedArgb = seed, style = ThemeColorStyle.TINTED)
        val darkPure = HctColorEngine.buildPalette(dark = true, pureBlack = true, seedArgb = seed, style = ThemeColorStyle.TINTED)
        val lightPure = HctColorEngine.buildPalette(dark = false, pureBlack = true, seedArgb = seed, style = ThemeColorStyle.TINTED)

        assertEquals(Color.Black, darkPure.background)
        assertNotEquals(Color.Black, darkStd.background)
        assertTrue(
            "Pure black card tone should be darker than standard dark card",
            HctColorEngine.argbToHct(darkPure.card.toArgb()).tone < HctColorEngine.argbToHct(darkStd.card.toArgb()).tone,
        )
        assertTrue(
            "Light mode must stay bright even if pureBlack=true",
            HctColorEngine.argbToHct(lightPure.background.toArgb()).tone > 90.0,
        )
    }

    @Test
    fun fourColorStylesDifferAsSpecified() {
        val seed = 0xFF007AFF.toInt()
        val vivid = HctColorEngine.buildPalette(dark = true, pureBlack = false, seedArgb = seed, style = ThemeColorStyle.VIVID)
        val tinted = HctColorEngine.buildPalette(dark = true, pureBlack = false, seedArgb = seed, style = ThemeColorStyle.TINTED)
        val soft = HctColorEngine.buildPalette(dark = true, pureBlack = false, seedArgb = seed, style = ThemeColorStyle.SOFT)
        val mono = HctColorEngine.buildPalette(dark = true, pureBlack = false, seedArgb = seed, style = ThemeColorStyle.MONOCHROME)

        val vividCardChroma = HctColorEngine.argbToHct(vivid.card.toArgb()).chroma
        val tintedCardChroma = HctColorEngine.argbToHct(tinted.card.toArgb()).chroma
        assertTrue(
            "Tinted (氛围) card chroma ($tintedCardChroma) must exceed vivid card chroma ($vividCardChroma)",
            tintedCardChroma > vividCardChroma + 2.0,
        )

        val vividPrimaryChroma = HctColorEngine.argbToHct(vivid.primary.toArgb()).chroma
        val softPrimaryChroma = HctColorEngine.argbToHct(soft.primary.toArgb()).chroma
        assertTrue(
            "Soft (柔和) primary should be gentler than vivid ($softPrimaryChroma < $vividPrimaryChroma)",
            softPrimaryChroma < vividPrimaryChroma,
        )

        val monoPrimaryChroma = HctColorEngine.argbToHct(mono.primary.toArgb()).chroma
        val monoCardChroma = HctColorEngine.argbToHct(mono.card.toArgb()).chroma
        assertTrue("Monochrome primary must have near-zero chroma ($monoPrimaryChroma)", monoPrimaryChroma < 2.0)
        assertTrue("Monochrome card must have near-zero chroma ($monoCardChroma)", monoCardChroma < 2.0)
    }

    @Test
    fun textScaleSnapsToFivePercentIncrementsWithinBounds() {
        assertEquals(0.80f, ThemeDefaults.snapTextScale(0.50f), 1e-4f)
        assertEquals(0.80f, ThemeDefaults.snapTextScale(0.80f), 1e-4f)
        assertEquals(0.95f, ThemeDefaults.snapTextScale(0.93f), 1e-4f)
        assertEquals(1.00f, ThemeDefaults.snapTextScale(1.00f), 1e-4f)
        assertEquals(1.20f, ThemeDefaults.snapTextScale(1.22f), 1e-4f)
        assertEquals(1.40f, ThemeDefaults.snapTextScale(1.40f), 1e-4f)
        assertEquals(1.40f, ThemeDefaults.snapTextScale(2.10f), 1e-4f)
    }
}
