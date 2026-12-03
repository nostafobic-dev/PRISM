package dev.nostafobic.prism

import dev.nostafobic.prism.design.GlassMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassMathTest {
    @Test
    fun intensityIsClampedAndNanFallsBackToDefault() {
        assertEquals(0f, GlassMath.clampIntensity(-3f))
        assertEquals(1f, GlassMath.clampIntensity(9f))
        assertEquals(0.5f, GlassMath.clampIntensity(Float.NaN))
    }

    @Test
    fun tintedGlassIsMoreOpaqueThanClearGlassButNeverSolid() {
        val clear = GlassMath.fillAlpha(0f)
        val tinted = GlassMath.fillAlpha(1f)
        assertTrue(clear < tinted)
        assertTrue(clear > 0f)
        assertTrue(tinted < 1f)
    }

    @Test
    fun rimStaysVisibleAtEveryIntensity() {
        for (step in 0..10) {
            assertTrue(GlassMath.rimAlpha(step / 10f) >= 0.4f)
        }
    }
}
