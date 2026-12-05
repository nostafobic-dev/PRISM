package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Test

/** beta47: videos with similar names make groups (series, sequels), in watching order. */
class VideoGroupsTest {
    private fun titleOf(name: String) = VideoGroups.parse(name).title

    @Test fun titlesComeFromTheNameBeforeTheEpisodeOrTags() {
        assertEquals("Dark", titleOf("Dark S01E01 DS4K Hindi Studio Dub English ESub HDHub4u Ag.mkv"))
        assertEquals("Dark", titleOf("Dark.S01E01.1080p.HEVC.DS4K.WEB-DL.mkv"))
        assertEquals("Breaking Bad", titleOf("Breaking.Bad.2x05.720p.mkv"))
        assertEquals("Lecture", titleOf("Lecture Part 4.mp4"))
        assertEquals("John Wick", titleOf("John Wick 2 (2017) 1080p BluRay.mkv"))
        assertEquals("John Wick", titleOf("John Wick Chapter 3 2019.mkv"))
        assertEquals("Munna Bhai M B B S", titleOf("Munna Bhai M B B S 2003 1080p.mkv"))
        assertEquals("I Built a Jarvis Interface with Claude Code", titleOf("I Built a Jarvis Interface with Claude Code.mp4"))
        assertEquals("Xanon X2 Ultra - More Than We Expected", titleOf("Xanon X2 Ultra - More Than We Expected_.mp4"))
    }

    @Test fun similarNamesGroupInWatchingOrderWhereTheNewestWas() {
        val newestFirst = listOf(
            "Dark S01E03.mkv", "Xanon X2 Ultra.mp4", "Dark S01E01.mkv", "John Wick 2.mkv", "Dark S01E02 1080p.mkv",
            "John Wick (2014).mkv", "Single talk.mp4",
        )
        val entries = VideoGroups.group(newestFirst) { it }
        assertEquals(4, entries.size)
        val dark = entries[0] as VideoGroups.Entry.Group
        assertEquals("Dark", dark.title)
        assertEquals(listOf("Dark S01E01.mkv", "Dark S01E02 1080p.mkv", "Dark S01E03.mkv"), dark.items)
        assertEquals(VideoGroups.Entry.Single("Xanon X2 Ultra.mp4"), entries[1])
        val wick = entries[2] as VideoGroups.Entry.Group
        assertEquals("John Wick", wick.title)
        assertEquals(listOf("John Wick (2014).mkv", "John Wick 2.mkv"), wick.items)
        assertEquals(VideoGroups.Entry.Single("Single talk.mp4"), entries[3])
    }

    @Test fun oneVideoAloneIsNotAGroup() {
        assertEquals(listOf(VideoGroups.Entry.Single("Dark S01E01.mkv"), VideoGroups.Entry.Single("Other.mp4")),
            VideoGroups.group(listOf("Dark S01E01.mkv", "Other.mp4")) { it })
    }

    @Test fun seasonsComeBeforeEpisodes() {
        val g = VideoGroups.group(listOf("Show S02E01.mkv", "Show S01E10.mkv", "Show S01E02.mkv")) { it }.single() as VideoGroups.Entry.Group
        assertEquals(listOf("Show S01E02.mkv", "Show S01E10.mkv", "Show S02E01.mkv"), g.items)
    }
}
