package dev.nostafobic.qefto

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer

/**
 * beta68 (owner: "the qr code scanner isn't live, it first takes the photo and decode"): a live scanner that reads
 * camera frames as they come. Robolectric has no camera, so the frame reader is fed frames built here and the screen
 * is shown over a stand-in picture. Pictures: app/build/screenshots/beta68-scanner*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta68Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val link = "https://192.168.1.5:11410/pair#k=7f3a9c&code=K7Q2XW9P"

    /** A camera frame's brightness plane, [width] x [height], each row [stride] bytes with junk after the picture. */
    private fun frame(width: Int, height: Int, stride: Int, inverted: Boolean = false): ByteBuffer {
        val matrix = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, height * 3 / 5, height * 3 / 5)
        val left = (width - matrix.width) / 2
        val top = (height - matrix.height) / 2
        val bytes = ByteArray(stride * height) { 77 }
        for (y in 0 until height) for (x in 0 until width) {
            val inside = x - left in 0 until matrix.width && y - top in 0 until matrix.height
            val dark = inside && matrix[x - left, y - top]
            val light = if (inverted) 30 else 225
            val ink = if (inverted) 225 else 30
            bytes[y * stride + x] = (if (dark) ink else light).toByte()
        }
        return ByteBuffer.wrap(bytes)
    }

    @Test fun readsACodeFromACameraFrame() {
        val reader = QrFrameReader()
        assertEquals(link, reader.read(frame(1280, 720, 1344), 1344, 1280, 720))
        // Frames keep coming: the same reader reads the next one too.
        assertEquals(link, reader.read(frame(1280, 720, 1344), 1344, 1280, 720))
    }

    @Test fun readsALightOnDarkCodeWithinTwoFrames() {
        val reader = QrFrameReader()
        val first = reader.read(frame(960, 720, 960, inverted = true), 960, 960, 720)
        val second = reader.read(frame(960, 720, 960, inverted = true), 960, 960, 720)
        assertEquals(link, first ?: second)
    }

    @Test fun anEmptyFrameReadsNothing() {
        val blank = ByteBuffer.wrap(ByteArray(640 * 480) { 128.toByte() })
        assertNull(QrFrameReader().read(blank, 640, 640, 480))
    }

    @Test fun theCameraIsAskedForButNotRequired() {
        val info = compose.activity.packageManager.getPackageInfo(compose.activity.packageName, PackageManager.GET_PERMISSIONS)
        assertTrue(info.requestedPermissions!!.contains(Manifest.permission.CAMERA))
        val manifest = (File("src/main/AndroidManifest.xml").takeIf { it.isFile } ?: File("app/src/main/AndroidManifest.xml")).readText()
        assertTrue(Regex("""android\.hardware\.camera\.any"\s+android:required="false"""").containsMatchIn(manifest))
    }

    @Test fun theScannerScreen() {
        var found by androidx.compose.runtime.mutableStateOf(false)
        compose.mainClock.autoAdvance = false // the sweep keeps moving while it looks
        compose.setContent {
            LiveQrScreen(
                preview = { modifier -> StandIn(modifier) },
                found = found, failed = false, torchAvailable = true, torch = false,
                onTorch = {}, onClose = {}, onPicture = {}, onPhoto = {},
            )
        }
        compose.mainClock.advanceTimeBy(700)
        compose.onNodeWithText("Point the camera at the QR code").assertExists()
        compose.onNodeWithContentDescription("Close scanner").assertExists()
        compose.onNodeWithContentDescription("Torch on").assertExists()
        compose.onNodeWithText("Use a screenshot").assertExists()
        shoot("beta68-scanner")
        compose.runOnIdle { found = true }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Found it").assertExists()
        shoot("beta68-scanner-found")
    }

    @Test fun withoutTheCameraItOffersAPhoto() {
        compose.setContent {
            LiveQrScreen(preview = {}, found = false, failed = true, torchAvailable = false, torch = false,
                onTorch = {}, onClose = {}, onPicture = {}, onPhoto = {})
        }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("The camera isn't available right now.").assertExists()
        compose.onNodeWithText("Take a photo instead").assertExists()
        compose.onNodeWithContentDescription("Torch on").assertDoesNotExist()
    }

    /** A stand-in for the camera: a desk-coloured picture with a QR code on a phone-sized card. */
    @androidx.compose.runtime.Composable
    private fun StandIn(modifier: Modifier) {
        val matrix = androidx.compose.runtime.remember { QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 0, 0) }
        Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF5B4A3E), Color(0xFF8C7A68), Color(0xFF3E342C))))) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val side = size.width * 0.5f
                val origin = Offset((size.width - side) / 2f, size.height * 0.46f - side / 2f)
                drawRoundRect(Color.White, origin - Offset(24f, 24f), Size(side + 48f, side + 48f), androidx.compose.ui.geometry.CornerRadius(24f))
                val cell = side / matrix.width
                for (y in 0 until matrix.height) for (x in 0 until matrix.width) if (matrix[x, y])
                    drawRect(Color.Black, origin + Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
