package dev.nostafobic.qefto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipInputStream

/**
 * rc36 (the owner's stable audit, 2026-12-15; N-310): the engine's archives without what nothing QEFTO runs loads or
 * imports (`app/engine/prepare_engine.py`; the build itself stops if a kept file would miss a library), and QEFTO's own
 * FFmpeg runs with Python's library folder on their path, as youtubedl-android gives yt-dlp's.
 */
class Rc36Test {
    private val abis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    /** The entry names of the zip [inner] inside the AAR [aar]. */
    private fun names(aar: String, inner: String): Set<String> {
        val archive = File("build/engine/$aar")
        assertTrue("$archive is built before the tests", archive.isFile)
        ZipInputStream(archive.inputStream().buffered()).use { outer ->
            generateSequence { outer.nextEntry }.forEach { entry ->
                if (entry.name == inner) {
                    val zip = ZipInputStream(outer.readBytes().inputStream())
                    return generateSequence { zip.nextEntry }.map { it.name }.toSet()
                }
            }
        }
        throw AssertionError("$inner isn't in $aar")
    }

    @Test fun ffmpegFindsPythonsLibrariesFirst() {
        val packages = File("/data/user/0/dev.nostafobic.qefto/no_backup/youtubedl-android/packages")
        assertEquals("$packages/python/usr/lib:$packages/ffmpeg/usr/lib", MediaEngine.libraryPath(packages))
    }

    @Test fun ffmpegArchiveKeepsWhatItLoadsOnly() {
        for (abi in abis) {
            val files = names("ffmpeg-universal.aar", "jni/$abi/libffmpeg.zip.so").map { it.removePrefix("usr/lib/") }
            for (kept in listOf("libavcodec.so.61", "libavformat.so.61", "libavfilter.so.10", "libswresample.so.5",
                "libx264.so.164", "libmp3lame.so", "libopus.so", "libwebp.so", "libwebpmux.so", "libz.so.1",
                "libv4l2.so", "libv4lconvert.so", "libtheora.so", "libtheoradec.so")) {
                assertTrue("$abi keeps $kept", kept in files)
            }
            for (gone in listOf("libgirepository-2.0.so.0", "libgio-2.0.so.0.8600.0", "libgobject-2.0.so.0.8600.0",
                "libfftw3l.so", "libfftw3f.so", "libharfbuzz-subset.so", "libbrotlienc.so", "libpcre2-16.so",
                "librubberband-jni.so", "libOpenCL.a", "libOpenCL.la", "glib-2.0/include/glibconfig.h",
                "girepository-1.0/Gio-2.0.typelib", "libv4l/plugins/libv4l-mplane.so")) {
                assertTrue("$abi leaves out $gone", gone !in files)
            }
        }
    }

    @Test fun pythonArchiveKeepsWhatYtDlpImports() {
        for (abi in abis) {
            val files = names("youtubedl-library.aar", "jni/$abi/libpython.zip.so")
            val python = "usr/lib/python3.12/"
            for (kept in listOf("usr/lib/libc++_shared.so", "usr/lib/libcrypto.so.3", "usr/lib/libexpat.so.1",
                "usr/lib/libandroid-support.so", "usr/lib/libsqlite3.so.3.50.4", "usr/etc/tls/cert.pem",
                "${python}sqlite3/__init__.py", "${python}ctypes/__init__.py", "${python}asyncio/__init__.py",
                "${python}encodings/utf_8.py", "${python}lib-dynload/_ssl.cpython-312.so",
                "${python}lib-dynload/_sqlite3.cpython-312.so", "${python}lib-dynload/_ctypes.cpython-312.so")) {
                assertTrue("$abi keeps $kept", kept in files)
            }
            for (gone in listOf("usr/lib/quickjs/libquickjs.a", "usr/lib/libncursesw.so.6.5", "usr/lib/libreadline.so.8.3",
                "${python}lib2to3/__init__.py", "${python}curses/__init__.py", "${python}venv/__init__.py",
                "${python}xmlrpc/client.py", "${python}wsgiref/__init__.py", "${python}dbm/__init__.py",
                "${python}__phello__/__init__.py", "${python}lib-dynload/_testcapi.cpython-312.so",
                "${python}lib-dynload/readline.cpython-312.so", "${python}lib-dynload/_curses.cpython-312.so",
                "${python}lib-dynload/xxlimited.cpython-312.so")) {
                assertTrue("$abi leaves out $gone", gone !in files)
            }
        }
    }
}
