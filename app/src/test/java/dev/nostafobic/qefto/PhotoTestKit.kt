package dev.nostafobic.qefto

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import dev.nostafobic.qefto.photos.Faces
import dev.nostafobic.qefto.photos.Kind
import dev.nostafobic.qefto.photos.PhotoEyes
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * beta77: stand-ins for the photo albums' tests. The real image model runs only on a phone (LiteRT has no desktop
 * build), so these eyes go by colour: red is an animal, green nature, blue food, anything else a thing, and a white
 * dot in the middle is a face.
 */
internal class FakeEyes(val seen: AtomicInteger = AtomicInteger(), val slow: Long = 0) : PhotoEyes {
    @Volatile var closed = false

    override fun kinds(picture: Bitmap): FloatArray {
        seen.incrementAndGet()
        if (slow > 0) Thread.sleep(slow)
        val c = picture.getPixel(2, 2)
        val k = FloatArray(Kind.entries.size)
        when {
            Color.red(c) > 200 && Color.green(c) < 100 -> k[Kind.Animal.ordinal] = 0.9f
            Color.green(c) > 200 && Color.red(c) < 100 -> k[Kind.Nature.ordinal] = 0.9f
            Color.blue(c) > 200 && Color.red(c) < 100 -> k[Kind.Food.ordinal] = 0.9f
            else -> k[Kind.Thing.ordinal] = 1f
        }
        return k
    }

    override fun faces(picture: Bitmap): Faces {
        val middle = picture.getPixel(picture.width / 2, picture.height / 2)
        return if (Color.red(middle) > 240 && Color.green(middle) > 240 && Color.blue(middle) > 240) Faces(1, 0.2f) else Faces.None
    }

    override fun close() { closed = true }
}

/**
 * Android's media index for tests: the files in [rows], answered for the queries PhoneFiles makes (by type, by
 * extension or folder, newest first). Register with Robolectric.buildContentProvider(FakeMedia::class.java).create("media").
 */
class FakeMedia : ContentProvider() {
    class Row(val file: File, val mime: String, val modified: Long)

    companion object {
        val rows = mutableListOf<Row>()
    }

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor {
        @Suppress("DEPRECATION")
        val columns = projection ?: arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.MIME_TYPE)
        val out = MatrixCursor(columns)
        val likes = args.orEmpty().filter { "%" in it }
        val matching = rows.filter { r ->
            r.file.isFile && (likes.isEmpty() || likes.any { a ->
                when {
                    a.endsWith("/%") && !a.startsWith("/") -> r.mime.startsWith(a.removeSuffix("%"))
                    a.startsWith("%.") -> r.file.name.endsWith(a.removePrefix("%"), ignoreCase = true)
                    a.startsWith("/") -> r.file.path.startsWith(a.removeSuffix("%"))
                    else -> r.file.name.contains(a.trim('%'), ignoreCase = true)
                }
            })
        }.sortedByDescending { it.modified }
        @Suppress("DEPRECATION")
        for (r in matching) out.addRow(columns.map { c ->
            when (c) {
                MediaStore.MediaColumns.DATA -> r.file.path
                MediaStore.MediaColumns.DISPLAY_NAME -> r.file.name
                MediaStore.MediaColumns.SIZE -> r.file.length()
                MediaStore.MediaColumns.DATE_MODIFIED -> r.modified / 1000
                MediaStore.MediaColumns.MIME_TYPE -> r.mime
                else -> null
            }
        }.toTypedArray())
        return out
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int {
        val path = args?.firstOrNull() ?: return 0
        return if (rows.removeIf { it.file.path == path }) 1 else 0
    }
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
}

/**
 * Robolectric's native graphics look up their Java classes on the thread that first decodes a picture, and abort the
 * test JVM ("Class not found: java/nio/FloatBuffer") when that's a background thread, as sorting's reads are. Decoding
 * once on the test thread first avoids it. (A Robolectric limit only: phones load these at start.)
 */
internal fun warmPictureDecoding(folder: File) {
    val file = File(folder, "warm.jpg")
    file.outputStream().use { Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }
    android.graphics.BitmapFactory.decodeFile(file.path)
    runCatching { android.media.ThumbnailUtils.createImageThumbnail(file, android.util.Size(16, 16), null) }
    runCatching { android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(file)) }
    file.delete()
}
