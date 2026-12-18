package app.streamsave

import app.streamsave.ui.glass.ContinuousSpring
import app.streamsave.ui.glass.SpringConfig
import app.streamsave.ui.glass.riseAndFall
import app.streamsave.ui.glass.rubberBand
import app.streamsave.ui.glass.saturateTanh
import app.streamsave.ui.glass.smoothStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LiquidGlassPhysicsTest {
    @Test
    fun bilalgursenPressSpringOvershootsAndSettlesCleanly() {
        val spring = ContinuousSpring(0f)
        spring.springTo(1f, SpringConfig.Press)
        var peak = 0f
        var steps = 0
        while (spring.step(1f / 120f) && steps < 400) {
            if (spring.value > peak) peak = spring.value
            steps++
        }
        // bilalgursen SPRINGS.press (omega=16, zeta=0.6) peaks around 1.094 before settling!
        assertTrue("Underdamped bilalgursen Press spring must overshoot past 1.08 (peak=$peak)", peak > 1.08f)
        assertEquals(1f, spring.value, 1e-3f)
        assertFalse(spring.active)
    }

    @Test
    fun retargetingMenuSpringMidFlightPreservesInstantaneousVelocity() {
        val spring = ContinuousSpring(0f)
        spring.springTo(1f, SpringConfig.MenuReach)
        repeat(10) { spring.step(1f / 120f) }
        val vBefore = spring.velocity
        assertTrue("Menu spring should have positive velocity mid-flight", vBefore > 0.5f)
        spring.springTo(0f, SpringConfig.MenuClose)
        assertEquals("Mid-flight interruption must preserve velocity without snap", vBefore, spring.velocity, 1e-5f)
    }

    @Test
    fun calmFollowSpringSettlesWithoutOvershoot() {
        val spring = ContinuousSpring(0f)
        spring.springTo(1f, SpringConfig.CalmFollow)
        var peak = 0f
        var steps = 0
        while (spring.step(1f / 120f) && steps < 400) {
            if (spring.value > peak) peak = spring.value
            steps++
        }
        assertTrue("Critically damped CalmFollow must not overshoot (peak=$peak)", peak <= 1.002f)
        assertEquals(1f, spring.value, 1e-3f)
    }

    @Test
    fun rubberBandIsMonotonicBoundedAndSymmetric() {
        val limit = 20f
        val small = rubberBand(2f, limit)
        val large = rubberBand(200f, limit)
        val huge = rubberBand(2000f, limit)
        assertTrue(small > 0f && small < large)
        assertTrue(large < huge && huge < limit)
        assertEquals(-large, rubberBand(-200f, limit), 1e-5f)
        assertEquals(0f, rubberBand(0f, limit), 1e-6f)
    }

    @Test
    fun smoothStepMatchesHermiteCurve() {
        assertEquals(0f, smoothStep(0.2f, 0.8f, 0.1f), 1e-6f)
        assertEquals(0.5f, smoothStep(0.2f, 0.8f, 0.5f), 1e-6f)
        assertEquals(1f, smoothStep(0.2f, 0.8f, 0.9f), 1e-6f)
    }

    @Test
    fun riseAndFallPeaksAtOne() {
        assertEquals(0f, riseAndFall(0f, 0.098f, 3.3f), 1e-6f)
        assertEquals(1f, riseAndFall(0.098f, 0.098f, 3.3f), 1e-4f)
        assertTrue(riseAndFall(0.35f, 0.098f, 3.3f) < 0.05f)
    }

    @Test
    fun saturateTanhStaysInUnitRange() {
        assertEquals(0f, saturateTanh(0f), 1e-6f)
        assertTrue(saturateTanh(3f) in 0.99f..1f)
        assertTrue(abs(saturateTanh(-3f) + saturateTanh(3f)) < 1e-5f)
    }
}
