package dev.nostafobic.qefto

import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Countries
import dev.nostafobic.qefto.design.PAD_KEY
import dev.nostafobic.qefto.design.padHeight
import dev.nostafobic.qefto.design.padKeyFor
import dev.nostafobic.qefto.design.sideLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** beta21's logic: the country list, the app lock's delay, the logo's lit piece and the pad's size. */
class Beta21Test {
    @Test fun everyCountryHasAFlagAndACode() {
        val all = Countries.all
        assertTrue(all.size > 200)
        assertEquals(all.size, all.map { it.iso }.toSet().size)
        for (c in all) {
            assertTrue("${c.name} has a bad code", c.dial.isNotEmpty() && c.dial.all(Char::isDigit))
            // Two regional-indicator letters: 4 UTF-16 units.
            assertEquals("${c.name}'s flag", 4, c.flag.length)
        }
        assertEquals("🇧🇩", Countries.byIso("bd")!!.flag)
        assertEquals("880", Countries.byIso("BD")!!.dial)
    }

    @Test fun searchFindsNamesAndCodes() {
        assertTrue(Countries.search("bangla").any { it.iso == "BD" })
        assertTrue(Countries.search("+880").any { it.iso == "BD" })
        assertTrue(Countries.search("gb").any { it.iso == "GB" })
        assertEquals(Countries.all.size, Countries.search("  ").size)
        assertTrue(Countries.search("zzzz").isEmpty())
    }

    @Test fun aPastedNumberPicksItsCountry() {
        val (bd, rest) = Countries.split("+880 1712-345678", null)!!
        assertEquals("BD", bd.iso); assertEquals("1712345678", rest)
        // +1 is shared: the country already picked wins, otherwise the United States.
        assertEquals("CA", Countries.split("+1 416 555 0100", Countries.byIso("CA"))!!.first.iso)
        assertEquals("US", Countries.split("+1 212 555 0100", Countries.byIso("BD"))!!.first.iso)
        // The longest code wins: Jamaica's 1876 over +1.
        assertEquals("JM", Countries.split("+1 876 555 0100", null)!!.first.iso)
        // Without a + it's just the number.
        assertNull(Countries.split("01712345678", null))
    }

    @Test fun appLockWaitsAsChosen() {
        assertTrue(AppLock.due(away = 0, after = 0))
        assertFalse(AppLock.due(away = 59_000, after = 60_000))
        assertTrue(AppLock.due(away = 60_000, after = 60_000))
        assertEquals(listOf(0L, 60_000L, 120_000L, 300_000L, 600_000L), AppLock.delays.map { it.first })
    }

    @Test fun theLitPieceFollowsTheSide() {
        assertEquals(1f, sideLight(0f, 0), 0.001f)
        assertEquals(0f, sideLight(0f, 1), 0.001f)
        // Half way from Media to Hub, both half lit.
        assertEquals(0.5f, sideLight(0.5f, 0), 0.001f)
        assertEquals(0.5f, sideLight(0.5f, 1), 0.001f)
        // The position keeps counting while the mark turns: 4 is Media again, 3.5 lights Files and Media.
        assertEquals(1f, sideLight(4f, 0), 0.001f)
        assertEquals(0.5f, sideLight(3.5f, 0), 0.001f)
        assertEquals(0.5f, sideLight(3.5f, 3), 0.001f)
    }

    @Test fun thePadShrinksToFitShortScreens() {
        assertEquals(PAD_KEY, padKeyFor(900.dp, 450.dp))
        val small = padKeyFor(760.dp, 450.dp)
        assertTrue(small < PAD_KEY && small >= 52.dp)
        assertTrue(padHeight(small) <= 760.dp - 450.dp + 1.dp)
        assertEquals(52.dp, padKeyFor(500.dp, 450.dp))
    }
}
