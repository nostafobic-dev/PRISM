package dev.nostafobic.qefto

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size as Area
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Opens the live scanner (or, without the camera permission, the camera app), or the photo picker. */
internal class QrScanner(val camera: () -> Unit, val picture: () -> Unit)

/**
 * Reads QR codes. beta68 (owner: "the qr code scanner isn't live, it first takes the photo and decode"): [QrScanner.camera]
 * opens a live scanner that reads every camera frame on the phone and closes the moment it finds a code; nothing is
 * saved or sent. It asks for the camera the first time; if that's refused, the phone's camera app takes one photo
 * into QEFTO's cache instead, as before (beta11), deleted right after. [QrScanner.picture] reads a screenshot.
 * [onText] gets the code's text; [onFail] a short reason.
 */
@Composable
internal fun rememberQrScanner(onText: (String) -> Unit, onFail: (String) -> Unit): QrScanner {
    val context = LocalContext.current
    val text by rememberUpdatedState(onText)
    val fail by rememberUpdatedState(onFail)
    val scope = rememberCoroutineScope()
    val shot = remember { File(context.cacheDir, "qr-scan/scan.jpg") }
    var live by remember { mutableStateOf(false) }
    fun read(open: suspend () -> Bitmap?, cleanup: () -> Unit = {}) = scope.launch {
        val found = withContext(Dispatchers.Default) { runCatching { open()?.let(::decodeQr) }.getOrNull() }
        cleanup()
        if (found.isNullOrBlank()) fail(tr("No QR code found. Hold the phone steady with the whole code in the picture.")) else text(found)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) read({ loadScaled { BitmapFactory.decodeFile(shot.path, it) } }, { shot.delete() }) else shot.delete()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) read({ loadScaled { options -> context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } } })
    }
    fun photo() = runCatching {
        shot.parentFile?.mkdirs(); shot.delete()
        camera.launch(GrabFiles.uriFor(context, shot))
    }.onFailure { fail(tr("No camera app found. Pick a screenshot of the code instead.")) }
    fun screenshot() = runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        .onFailure { fail(tr("No photo picker on this phone.")) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) live = true else photo() }
    if (live) LiveQrScanner(
        onText = { live = false; text(it) },
        onPicture = { live = false; screenshot() },
        onPhoto = { live = false; photo() },
        onClose = { live = false },
    )
    return remember {
        QrScanner(
            camera = {
                if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) live = true
                else runCatching { permission.launch(Manifest.permission.CAMERA) }.onFailure { photo() }
            },
            picture = { screenshot() },
        )
    }
}

/** Reads QR codes from camera frames' brightness planes, reusing one buffer and one reader (one thread at a time). */
internal class QrFrameReader {
    private val reader = MultiFormatReader().apply { setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))) }
    private var buffer = ByteArray(0)
    private var frames = 0

    /**
     * The text of the QR code in a frame whose brightness rows are [rowStride] bytes apart in [plane], or null. Codes
     * shown light-on-dark (a phone in dark mode) are tried on every other frame, so each frame stays quick.
     */
    fun read(plane: ByteBuffer, rowStride: Int, width: Int, height: Int): String? {
        val size = rowStride * height
        if (buffer.size < size) buffer = ByteArray(size)
        plane.rewind()
        plane.get(buffer, 0, minOf(plane.remaining(), size))
        val source = PlanarYUVLuminanceSource(buffer, rowStride, height, 0, 0, width, height, false)
        frames++
        return try {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        } catch (_: Exception) {
            if (frames % 2 == 0) runCatching { reader.decodeWithState(BinaryBitmap(HybridBinarizer(source.invert()))).text }.getOrNull() else null
        } finally {
            reader.reset()
        }
    }
}

/** The live scanner: the back camera full screen, read frame by frame until a code turns up. */
@Composable
private fun LiveQrScanner(onText: (String) -> Unit, onPicture: () -> Unit, onPhoto: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    val done by rememberUpdatedState(onText)
    var found by remember { mutableStateOf<String?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val preview = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // A TextureView underneath, so the preview follows the screen's layers like any other view.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val taken = AtomicBoolean(false)
        val reader = QrFrameReader()
        val previewCase = Preview.Builder().build()
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(executor) { image ->
            image.use {
                if (taken.get()) return@use
                val plane = it.planes[0]
                val code = runCatching { reader.read(plane.buffer, plane.rowStride, it.width, it.height) }.getOrNull()
                if (!code.isNullOrBlank() && taken.compareAndSet(false, true)) context.mainExecutor.execute { found = code }
            }
        }
        var provider: ProcessCameraProvider? = null
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val p = future.get()
                provider = p
                previewCase.setSurfaceProvider(preview.surfaceProvider)
                camera = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, previewCase, analysis)
            }.onFailure { error ->
                QeftoLog.e("qr", "Live scanner couldn't open the camera: ${error.javaClass.simpleName}")
                failed = true
            }
        }, context.mainExecutor)
        onDispose {
            analysis.clearAnalyzer()
            runCatching { provider?.unbind(previewCase, analysis) }
            executor.shutdown()
            camera = null
        }
    }
    LaunchedEffect(camera, torch) { camera?.let { if (it.cameraInfo.hasFlashUnit()) it.cameraControl.enableTorch(torch) } }
    LaunchedEffect(found) {
        val code = found ?: return@LaunchedEffect
        QeftoHaptics.confirm(view)
        delay(320) // the frame turns green and locks on before the scanner closes
        done(code)
    }
    // rc28: no window over the app lock's cover.
    if (!dev.nostafobic.qefto.design.LocalCovered.current) Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        LiveQrScreen(
            preview = { modifier -> AndroidView({ preview }, modifier) },
            found = found != null,
            failed = failed,
            torchAvailable = camera?.cameraInfo?.hasFlashUnit() == true,
            torch = torch,
            onTorch = { torch = !torch },
            onClose = onClose,
            onPicture = onPicture,
            onPhoto = onPhoto,
        )
    }
}

/**
 * What the live scanner shows, over [preview]: the camera dimmed around a rounded frame with corner marks, a soft line
 * sweeping the frame while it looks, close and torch at the top, a screenshot button at the bottom. [found] turns the
 * marks green and draws them in. Always dark, whatever the theme, like the video player.
 */
@Composable
internal fun LiveQrScreen(
    preview: @Composable (Modifier) -> Unit,
    found: Boolean,
    failed: Boolean,
    torchAvailable: Boolean,
    torch: Boolean,
    onTorch: () -> Unit,
    onClose: () -> Unit,
    onPicture: () -> Unit,
    onPhoto: () -> Unit,
) {
    QeftoTheme(look = QeftoLooks.Dark) {
        val lock by animateFloatAsState(if (found) 1f else 0f, spring(dampingRatio = 1f, stiffness = 520f), label = "Lock on")
        val sweep = rememberInfiniteTransition(label = "Looking")
        val line by sweep.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "Sweep")
        val good = QeftoColors.Success
        Box(Modifier.fillMaxSize().background(Color.Black).semantics { contentDescription = tr("QR code scanner") }) {
            if (!failed) preview(Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val side = minOf(size.width * 0.70f, size.height * 0.42f) * (1f - 0.06f * lock)
                val left = (size.width - side) / 2f
                val top = (size.height - side) / 2f - size.height * 0.04f
                val radius = 26.dp.toPx()
                // The camera dimmed everywhere but the frame.
                val shade = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(Offset.Zero, size))
                    addRoundRect(RoundRect(left, top, left + side, top + side, CornerRadius(radius)))
                }
                drawPath(shade, Color.Black.copy(alpha = 0.58f))
                val mark = lerp(Color.White, good, lock)
                val arm = 18.dp.toPx()
                val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                // One corner mark (along the rounded corner and a little way down each side), turned to each corner.
                val corner = Path().apply {
                    moveTo(left, top + radius + arm)
                    lineTo(left, top + radius)
                    arcTo(Rect(left, top, left + radius * 2f, top + radius * 2f), 180f, 90f, false)
                    lineTo(left + radius + arm, top)
                }
                val middle = Offset(left + side / 2f, top + side / 2f)
                for (turn in 0 until 4) rotate(turn * 90f, middle) { drawPath(corner, mark, style = stroke) }
                if (!found && !failed) {
                    val y = top + side * (0.12f + 0.76f * line)
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.75f), Color.Transparent), left + side * 0.08f, left + side * 0.92f),
                        Offset(left + side * 0.08f, y - 1.dp.toPx()), Area(side * 0.84f, 2.dp.toPx()))
                }
                if (lock > 0f) drawRoundRect(good.copy(alpha = 0.12f * lock), Offset(left, top), Area(side, side), CornerRadius(radius))
            }
            Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(QeftoSpace.l),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(R.drawable.ic_close, tr("Close scanner"), onClose)
                if (torchAvailable) GlassIconButton(if (torch) R.drawable.ic_flash_on else R.drawable.ic_flash_off, if (torch) tr("Torch off") else tr("Torch on"), onTorch)
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(QeftoSpace.l),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                QeftoText(
                    when {
                        failed -> tr("The camera isn't available right now.")
                        found -> tr("Found it")
                        else -> tr("Point the camera at the QR code")
                    },
                    style = Qefto.type.headline, color = Color.White,
                )
                if (failed) GlassButton(tr("Take a photo instead"), onPhoto, icon = R.drawable.ic_photo, kind = ButtonKind.Primary)
                GlassButton(tr("Use a screenshot"), onPicture, icon = R.drawable.ic_image, kind = ButtonKind.Link)
            }
        }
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
