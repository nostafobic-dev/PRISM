package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Opens the camera app (or the photo picker) and reads the QR code in the picture. */
internal class QrScanner(val camera: () -> Unit, val picture: () -> Unit)

/**
 * Reads QR codes without a camera permission (beta11, owner: add a QR scanner where needed): the phone's own camera
 * app takes one photo into PRISM's cache, or the user picks a screenshot, and PRISM decodes it on the phone. The
 * photo is deleted right after. [onText] gets the code's text; [onFail] a short reason.
 */
@Composable
internal fun rememberQrScanner(onText: (String) -> Unit, onFail: (String) -> Unit): QrScanner {
    val context = LocalContext.current
    val text by rememberUpdatedState(onText)
    val fail by rememberUpdatedState(onFail)
    val scope = rememberCoroutineScope()
    val shot = remember { File(context.cacheDir, "qr-scan/scan.jpg") }
    fun read(open: suspend () -> Bitmap?, cleanup: () -> Unit = {}) = scope.launch {
        val found = withContext(Dispatchers.Default) { runCatching { open()?.let(::decodeQr) }.getOrNull() }
        cleanup()
        if (found.isNullOrBlank()) fail("No QR code found. Hold the phone steady with the whole code in the picture.") else text(found)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) read({ loadScaled { BitmapFactory.decodeFile(shot.path, it) } }, { shot.delete() }) else shot.delete()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) read({ loadScaled { options -> context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } } })
    }
    return remember {
        QrScanner(
            camera = {
                runCatching {
                    shot.parentFile?.mkdirs(); shot.delete()
                    camera.launch(GrabFiles.uriFor(context, shot))
                }.onFailure { fail("No camera app found. Pick a screenshot of the code instead.") }
            },
            picture = {
                runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    .onFailure { fail("No photo picker on this phone.") }
            },
        )
    }
}

/** Decodes a photo at most ~1600 px on its long side: plenty for a QR code, and light on memory. */
private fun loadScaled(decode: (BitmapFactory.Options?) -> Bitmap?): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    decode(bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
    return decode(BitmapFactory.Options().apply { inSampleSize = sample })
}

/** The text of the QR code in [bitmap], or null. Light-on-dark codes (dark mode screens) are read too. */
internal fun decodeQr(bitmap: Bitmap): String? {
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val source = RGBLuminanceSource(width, height, pixels)
    val reader = MultiFormatReader().apply {
        setHints(mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
    }
    return runCatching { reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text }
        .recoverCatching { reader.decodeWithState(BinaryBitmap(HybridBinarizer(source.invert()))).text }
        .getOrNull()
}
