package dev.nostafobic.prism

import dev.nostafobic.prism.cloud.CameraBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** beta56 (owner's beta log): folder backup's "back up now" no longer crashes with "Only while charging"; folders upload from Files. */
class Beta56Test {
    @Test fun backingUpNowWorksWithEveryCondition() {
        // Android refuses an expedited job that also needs the charger; the request must build either way.
        val charging = CameraBackup.nowRequest(CameraBackup.Settings(folders = listOf("/storage/emulated/0/Notes"), charging = true))
        // beta96 (owner): Back up now doesn't wait for the charger, even with "Only while charging" on.
        assertTrue(charging.workSpec.expedited)
        assertFalse(charging.workSpec.constraints.requiresCharging())
        val any = CameraBackup.nowRequest(CameraBackup.Settings(folders = listOf("/storage/emulated/0/Notes"), wifiOnly = false))
        assertTrue(any.workSpec.expedited)
    }

    @Test fun theToastSaysWhatGoesUp() {
        val a = File("/x/clip.mp4"); val b = File("/x/b.pdf"); val holiday = File("/x/Holiday"); val work = File("/x/Work")
        assertEquals("Uploading clip.mp4", uploadMessage(listOf(a), emptyList()))
        assertEquals("Uploading 2 files", uploadMessage(listOf(a, b), emptyList()))
        assertEquals("Uploading Holiday", uploadMessage(emptyList(), listOf(holiday)))
        assertEquals("Uploading Holiday and 1 file", uploadMessage(listOf(a), listOf(holiday)))
        assertEquals("Uploading 2 folders and 2 files", uploadMessage(listOf(a, b), listOf(holiday, work)))
    }
}
