package dev.nostafobic.prism

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2.0.0-rc1 (N-241, the owner's item 13): release builds are shrunk by R8 with a startup profile. R8 can't be run in a
 * unit test, so this guards the settings and the keep rules that code reached by name (from native code or by
 * reflection) depends on: losing one breaks that feature only in the shrunk APK, where no test would see it.
 */
class Rc1Test {
    private fun file(path: String) = (File(path).takeIf { it.isFile } ?: File("app/$path")).readText()

    @Test fun releaseBuildsAreShrunk() {
        val gradle = file("build.gradle.kts")
        val release = gradle.substringAfter("release {").substringBefore("}")
        assertTrue("R8 on for release (and so for optimized, which starts from it)", "isMinifyEnabled = true" in release)
        assertTrue("unused resources removed", "isShrinkResources = true" in release)
        assertTrue("optimized starts from release", "initWith(getByName(\"release\"))" in gradle)
    }

    @Test fun codeReachedByNameIsKept() {
        val rules = file("proguard-rules.pro").lines().map { it.trim() }.filter { !it.startsWith("#") }
        listOf(
            "-dontobfuscate",
            "-keep class org.drinkless.tdlib.** { *; }",
            "-keep class com.yausername.** { *; }",
            "-keep class com.fasterxml.jackson.** { *; }",
            "-keep class org.mozilla.javascript.** { *; }",
            "-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }",
            "-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }",
            "-keep class org.tensorflow.lite.** { *; }",
        ).forEach { assertTrue("missing rule: $it", it in rules) }
    }

    @Test fun theStartupProfileCoversTheInterface() {
        val profile = file("src/main/baseline-prof.txt").lines().filter { it.isNotBlank() && !it.startsWith("#") }
        listOf("PrismActivity", "ui/", "design/", "LibraryScreen", "HubScreen", "CloudScreen", "FilesScreen", "PlayerUi").forEach { part ->
            assertTrue("profile lists $part", profile.any { "dev/nostafobic/prism/$part" in it })
        }
        assertTrue("rules are well formed", profile.all { Regex("""^H?S?P?Ldev/nostafobic/prism/[A-Za-z/*]+->\*\*\(\*\*\)\*\*$""").matches(it) })
    }
}
