package dev.nostafobic.prism.photos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.media.FaceDetector
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/** What looks at a picture (beta77, N-170): the image model's groups and the faces. Tests use their own. */
interface PhotoEyes : AutoCloseable {
    fun kinds(picture: Bitmap): FloatArray
    fun faces(picture: Bitmap): Faces
}

/**
 * The phone's own eyes: Google's EfficientNet-Lite0 image model (int8, ImageNet's 1,000 labels, assets/photos/kinds.tflite)
 * run by LiteRT (TensorFlow Lite) on the CPU, and Android's built-in face finder. Nothing is sent anywhere; the model
 * file is read from the app itself. Close it when done: the model holds about 10 MB.
 */
internal class PhoneEyes(context: Context, threads: Int = 2) : PhotoEyes {
    private val groups: IntArray = context.assets.open(LABELS).bufferedReader().readLines().filter { it.isNotBlank() }
        .map { line -> Kind.entries.first { it.name.equals(line.trim(), ignoreCase = true) }.ordinal }.toIntArray()
        .also { check(it.size == LABEL_COUNT) { "kinds.txt has ${it.size} lines" } }
    private val interpreter: Interpreter = context.assets.open(MODEL).use { stream ->
        val bytes = stream.readBytes()
        val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }
        Interpreter(model, Interpreter.Options().setNumThreads(threads))
    }
    private val input = ByteBuffer.allocateDirect(INPUT * INPUT * 3).order(ByteOrder.nativeOrder())
    private val output = Array(1) { ByteArray(LABEL_COUNT) }
    private val pixels = IntArray(INPUT * INPUT)

    override fun kinds(picture: Bitmap): FloatArray {
        val square = PhotoPictures.square(picture, INPUT)
        square.getPixels(pixels, 0, INPUT, 0, 0, INPUT, INPUT)
        if (square !== picture) square.recycle()
        input.rewind()
        for (p in pixels) { input.put((p shr 16 and 255).toByte()); input.put((p shr 8 and 255).toByte()); input.put((p and 255).toByte()) }
        input.rewind()
        interpreter.run(input, output)
        return AlbumRules.kinds(output[0], groups)
    }

    override fun faces(picture: Bitmap): Faces = PhotoPictures.faces(picture)

    override fun close() = interpreter.close()

    companion object {
        const val MODEL = "photos/kinds.tflite"
        const val LABELS = "photos/kinds.txt"
        const val INPUT = 224
        const val LABEL_COUNT = 1000
    }
}

/** Picture helpers shared by the model, the face finder and the look-alike prints. */
internal object PhotoPictures {
    /** The longest side pictures are read at for sorting: enough for faces in a group photo, small enough to be quick. */
    const val SORT_SIDE = 384

    /** The middle square of [picture], scaled to [side] (the model sees squares). */
    fun square(picture: Bitmap, side: Int): Bitmap {
        val s = min(picture.width, picture.height)
        val from = Rect((picture.width - s) / 2, (picture.height - s) / 2, (picture.width + s) / 2, (picture.height + s) / 2)
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(picture, from, Rect(0, 0, side, side), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** [picture] scaled to exactly [w]×[h] as RGB pixels. */
    fun pixels(picture: Bitmap, w: Int, h: Int): IntArray {
        val scaled = Bitmap.createScaledBitmap(picture, w, h, true)
        val out = IntArray(w * h)
        scaled.getPixels(out, 0, w, 0, 0, w, h)
        if (scaled !== picture) scaled.recycle()
        return out
    }

    /** The look-alike print of [picture]: (hash, average colour). */
    fun print(picture: Bitmap): Pair<Long, Int> {
        val rgb = pixels(picture, PhotoPrint.SIDE, PhotoPrint.SIDE)
        return PhotoPrint.hash(IntArray(rgb.size) { PhotoPrint.grey(rgb[it]) }) to PhotoPrint.colour(rgb)
    }

    /** Grey pixels at a fixed size, for comparing two screenshots ([PhotoPrint.samePixels]). */
    fun greyForCompare(picture: Bitmap): IntArray {
        val rgb = pixels(picture, 120, 240)
        return IntArray(rgb.size) { PhotoPrint.grey(rgb[it]) }
    }

    /** Android's own face finder (android.media.FaceDetector): it wants RGB_565 and an even width. */
    fun faces(picture: Bitmap): Faces = runCatching {
        val scale = min(1f, SORT_SIDE.toFloat() / maxOf(picture.width, picture.height))
        val w = ((picture.width * scale).toInt() and 1.inv()).coerceAtLeast(2)
        val h = (picture.height * scale).toInt().coerceAtLeast(2)
        val copy = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        Canvas(copy).drawBitmap(picture, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        val found = arrayOfNulls<FaceDetector.Face>(MAX_FACES)
        val count = FaceDetector(w, h, MAX_FACES).findFaces(copy, found)
        copy.recycle()
        val eyes = found.take(count).filterNotNull().maxOfOrNull { it.eyesDistance() } ?: 0f
        Faces(count, eyes / min(w, h))
    }.getOrDefault(Faces.None)

    private const val MAX_FACES = 8
}
