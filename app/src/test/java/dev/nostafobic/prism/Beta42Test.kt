package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Socket

/**
 * beta42: a Facebook video saved without ".mp4" (its title is the whole post, and the name was cut after the
 * extension was added), and the phone-to-phone link's shutdown racing a connection that ends at the same moment.
 */
class Beta42Test {
    /** What MediaEngine does: the title cleaned, the format added, and the whole name cleaned again when saved. */
    private fun saved(title: String, format: String) = sanitizeName("${sanitizeName(title)}.$format")

    @Test fun aLongFacebookTitleKeepsItsExtension() {
        val post = "1.2M views · 34K reactions | " + "What a day at the river with everyone, we did not expect this at all. ".repeat(6) + "| Some Page"
        for (format in listOf("mp4", "mkv", "webm")) {
            val name = saved(post, format)
            assertTrue(name, name.endsWith(".$format"))
            assertTrue("${name.toByteArray().size} bytes", name.toByteArray().size <= 240)
            assertTrue(name, name.startsWith("1.2M views · 34K reactions _ What a day"))
        }
    }

    @Test fun bengaliAndEmojiTitlesFitAndKeepWholeCharacters() {
        val bengali = "আমার সোনার বাংলা, আমি তোমায় ভালোবাসি। চিরদিন তোমার আকাশ, তোমার বাতাস ".repeat(5)
        val emoji = "Family trip 👨‍👩‍👧‍👦🏖️🇧🇩 ".repeat(30)
        for (title in listOf(bengali, emoji, bengali + emoji)) {
            val name = saved(title, "mp4")
            assertTrue(name, name.endsWith(".mp4"))
            assertTrue("${name.toByteArray().size} bytes", name.toByteArray().size <= 240)
            // No half emoji or broken character: the name survives a round trip through UTF-8.
            assertEquals(name, String(name.toByteArray()))
            assertTrue(name, title.startsWith(name.removeSuffix(".mp4").trimEnd()))
        }
    }

    @Test fun ordinaryNamesAreUnchanged() {
        assertEquals("Song.mp3", sanitizeName("Song.mp3"))
        assertEquals("Lecture 04 (part 2).mp4", sanitizeName("Lecture 04 (part 2).mp4"))
        assertEquals("b_c.mkv", sanitizeName("a/b:c.mkv"))
        assertEquals("grab-file", sanitizeName(""))
        assertEquals("grab-file.mp4", saved("", "mp4"))
        assertEquals("Version 2.0.mp4", saved("Version 2.0", "mp4"))
        assertEquals("x".repeat(170), sanitizeName("x".repeat(300)))
    }

    /** A live collection that loses its one item between being counted and being read, as a connection ending does. */
    private class EndsWhileCopied : AbstractCollection<Socket>() {
        override val size get() = 1
        override fun iterator(): Iterator<Socket> = emptyList<Socket>().iterator()
    }

    @Test fun copyingConnectionsThatEndMeanwhileNeverThrows() {
        // The old copy failed exactly like the link's shutdown did.
        assertThrows(NoSuchElementException::class.java) { EndsWhileCopied().toList() }
        assertEquals(emptyList<Socket>(), EndsWhileCopied().snapshot())
    }
}
