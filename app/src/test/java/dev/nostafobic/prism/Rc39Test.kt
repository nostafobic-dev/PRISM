package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * rc39 (owner, 2026-12-15, with rc38's log: "I can't download anything, the app crashes when I click on analyse
 * button"): youtubedl-android unpacks Python and FFmpeg with Apache Commons Compress, whose ExtraFieldUtils makes each
 * zip extra field class by reflection; R8 had left them without constructors ("AsiExtraField is not a concrete class").
 * The build checks R8's output (`checkEngineKeeps`); these check that the keep rule covers every class it makes, and
 * that the engine's unpacking works with them.
 */
class Rc39Test {
    @get:Rule val temp = TemporaryFolder()

    /** The classes ExtraFieldUtils registers (commons-compress 1.12), as `checkEngineKeeps` lists them. */
    private val registered = listOf("AsiExtraField", "X5455_ExtendedTimestamp", "X7875_NewUnix", "JarMarker",
        "UnicodePathExtraField", "UnicodeCommentExtraField", "Zip64ExtendedInformationExtraField", "X000A_NTFS",
        "X0014_X509Certificates", "X0015_CertificateIdForFile", "X0016_CertificateIdForCentralDirectory",
        "X0017_StrongEncryptionHeader", "X0019_EncryptionRecipientCertificateList")

    private fun projectFile(path: String): File = listOf(File(path), File("app", path)).first { it.exists() }

    @Test fun theKeepRuleCoversEveryExtraFieldTheUnpackingMakes() {
        val rules = projectFile("proguard-rules.pro").readText()
        assertTrue("proguard-rules.pro keeps the zip extra fields' constructors",
            "-keep class * implements org.apache.commons.compress.archivers.zip.ZipExtraField { <init>(); }" in rules)
        // (Commons Compress is only on the runtime classpath, as in the app: reached by name here.)
        val extraField = Class.forName("org.apache.commons.compress.archivers.zip.ZipExtraField")
        registered.forEach { name ->
            val type = Class.forName("org.apache.commons.compress.archivers.zip.$name")
            assertTrue("$name is a ZipExtraField, so the rule keeps it", extraField.isAssignableFrom(type))
            // What ExtraFieldUtils does with each one (Class.newInstance), here without R8.
            assertTrue(extraField.isInstance(type.getDeclaredConstructor().newInstance()))
        }
        // The build's own list is the same, so a check that passes covers them all.
        val build = projectFile("build.gradle.kts").readText()
        registered.forEach { assertTrue("checkEngineKeeps lists $it", "\"$it\"" in build) }
    }

    @Test fun anArchiveWithExtraFieldsUnpacksAsTheEngineDoes() {
        // A zip like the engine's: an entry carrying the extended timestamp (0x5455) and Unix owner (0x7875) extra
        // fields, as Info-ZIP and Termux-built archives do. Unpacking parses them, making each by reflection.
        val zip = File(temp.root, "libpython.zip.so")
        val timestamp = byteArrayOf(0x55, 0x54, 5, 0, 1, 0, 0xF1.toByte(), 0x53, 0x65)
        val owner = byteArrayOf(0x75, 0x78, 11, 0, 1, 4, 0xE8.toByte(), 3, 0, 0, 4, 0xE8.toByte(), 3, 0, 0)
        java.util.zip.ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(java.util.zip.ZipEntry("usr/lib/python3.12/os.py").apply { extra = timestamp + owner })
            out.write("print('ok')".toByteArray()); out.closeEntry()
        }
        val target = temp.newFolder("python")
        com.yausername.youtubedl_common.utils.ZipUtils.unzip(zip, target)
        assertEquals("print('ok')", File(target, "usr/lib/python3.12/os.py").readText())
    }
}
