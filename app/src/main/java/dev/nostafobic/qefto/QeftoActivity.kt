package dev.nostafobic.qefto

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.rememberGlassQuality
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import dev.nostafobic.qefto.cloud.resume

class QeftoActivity : ComponentActivity() {
    /** beta89: where each touch lands, so a dialog or menu it opens grows from there ([dev.nostafobic.qefto.design.TapOrigin]). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) dev.nostafobic.qefto.design.TapOrigin.down(ev.rawX, ev.rawY)
        return super.dispatchTouchEvent(ev)
    }

    private var incoming by mutableStateOf(Incoming())
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setOnExitAnimationListener { it.remove() }
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        // rc31 (owner: "the screen should stay static" when a sideways video is minimized; N-304): when the screen turns
        // with QEFTO in front (back from a sideways player, or the phone turned), it cuts to the new side instead of
        // Android's turning picture over black, as the player's own window does.
        window.attributes = window.attributes.apply { rotationAnimation = android.view.WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT }
        // 2.1.0 (N-341): the effect level's engine, once per process.
        EffectQuality.install(this)
        receive(intent)
        resumeQueue()
        // beta28: while the opening plays, look at the phone (network, storage, savers) and quietly start the cloud, so
        // a session ended from another device shows on the account photo without opening the Cloud side.
        if (savedInstanceState == null) {
            SystemCheck.run(this)
            // rc32: the account on screen, and any other with uploads to carry on (N-305).
            runCatching { dev.nostafobic.qefto.cloud.CloudAccounts.resumeAll(this) }
        }
        val fromLauncher = intent?.action == Intent.ACTION_MAIN && !incoming.utility
        val hasMotion = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        val touchExploration = getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        // The opening always plays from the launcher; only accessibility and utility launches bypass it (D-5).
        val playIntro = savedInstanceState == null && fromLauncher && hasMotion && !touchExploration
        setContent { dev.nostafobic.qefto.AppLockGate {
            val store = remember { GrabStore.get(this) }
            val preferences by store.settings.collectAsState()
            var introActive by remember { mutableStateOf(playIntro) }
            var prepared by remember { mutableStateOf(false) }
            val request = incoming
            LaunchedEffect(request.event) { if (request.utility || request.link != null) introActive = false }
            var agreed by remember { mutableStateOf(PrivacyPolicy.accepted(this)) }
            // beta21: with the app lock on, the opening waits behind the lock cover and plays once you're in.
            val locked by AppLock.locked.collectAsState()
            val touring = !preferences.toured && !incoming.utility
            // beta66: the window and the next launch screen take the theme's colour, so nothing flashes paper or black.
            val shownLook = dev.nostafobic.qefto.design.rememberLook(preferences.dark, preferences.dayLook, preferences.nightLook)
            LaunchedEffect(shownLook.key) { window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(shownLook.palette.background.toArgb())) }
            LaunchedEffect(preferences.dark, preferences.dayLook, preferences.nightLook) {
                SplashLooks.remember(this@QeftoActivity, preferences.dark, preferences.dayLook, preferences.nightLook)
            }
            // rc28: the privacy page stays up while it fades out over the app, after Agree.
            var consent by remember { mutableStateOf(!agreed) }
            Box(Modifier.fillMaxSize()) {
                // rc28 (owner: the home showed for a moment before the privacy policy, and the policy could be skipped):
                // the app is drawn only once the policy is agreed to, so nothing of it shows or answers before.
                if (agreed && (!introActive || prepared)) QeftoApp(store, request, ::requestNotifications)
                // First launch: the tour sits right under the opening, so the opening fades into the tour, never into
                // the home screen first (beta11). Then the privacy policy (once, and again when it changes): a full page
                // that the tour ends straight into and the opening fades into (rc28).
                if (touring && (!introActive || prepared)) QeftoTheme(look = dev.nostafobic.qefto.design.rememberLook(preferences.dark, preferences.dayLook, preferences.nightLook)) {
                    WelcomeTour { store.setPreferences { it.copy(toured = true) } }
                }
                if (!touring && consent && (!introActive || prepared)) QeftoTheme(look = dev.nostafobic.qefto.design.rememberLook(preferences.dark, preferences.dayLook, preferences.nightLook)) {
                    PrivacyAgreement(onAgree = { PrivacyPolicy.accept(this@QeftoActivity); agreed = true }, onDecline = { finish() },
                        shown = !introActive, leaving = agreed, onGone = { consent = false })
                }
                if (introActive && !locked) QeftoIntro(shownLook, onPrepare = { prepared = true }, onFinish = { introActive = false })
            }
            // beta94 (owner: "QEFTO doesn't ask for notification permission in its first launch, it asks only when the user
            // turns on the hub"): asked once, as the app opens after the tour and the privacy policy (Android 13+).
            LaunchedEffect(touring, agreed, introActive) {
                if (!touring && agreed && !introActive && !request.utility) { kotlinx.coroutines.delay(700); requestNotifications() }
            }
        } }
        FrameStats.attach(this)
    }

    override fun onDestroy() {
        FrameStats.detach()
        super.onDestroy()
    }

    /**
     * Android only lets the focused app read the clipboard, so QEFTO checks when it gains focus. A copied
     * link is offered once (remembered by value), never downloaded without a tap.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || !GrabStore.get(this).settings.value.offerClipboard) return
        // rc28: nothing is read before the privacy policy is agreed to.
        if (!PrivacyPolicy.accepted(this)) return
        val text = runCatching {
            getSystemService(android.content.ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        }.getOrNull() ?: return
        val link = normalizedLink(text)?.takeIf { text.trim().startsWith("http", true) } ?: return
        val prefs = getSharedPreferences("grab", MODE_PRIVATE)
        if (prefs.getString("offeredClip", null) == link) return
        prefs.edit().putString("offeredClip", link).apply()
        incoming = incoming.copy(clipboard = link, event = System.nanoTime())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent?) {
        incoming = Incoming(
            if (intent?.action == Intent.ACTION_SEND) normalizedLink(intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()) else null,
            intent?.getBooleanExtra("queue", false) == true,
            System.nanoTime(),
            intent?.getBooleanExtra("hub", false) == true,
            intent?.getStringExtra("job"),
            cloud = intent?.getBooleanExtra("cloud", false) == true,
            share = intent?.getStringExtra("share"),
        )
    }

    /** Restarts waiting downloads after the app was closed, and re-arms scheduled ones. */
    private fun resumeQueue() = runCatching {
        val unmetered = DownloadScheduler.unmetered(this)
        if (GrabStore.get(this).downloads.value.any { DownloadScheduler.ready(it, System.currentTimeMillis(), unmetered) }) DownloadService.start(this)
        DownloadScheduler.schedule(this)
        // beta79: new photos are sorted into albums in the background while albums are on.
        dev.nostafobic.qefto.photos.PhotoAlbums.armPhone(this)
    }

    private fun requestNotifications() {
        val prefs = getSharedPreferences("grab", MODE_PRIVATE)
        // Notifications need a runtime permission only from Android 13.
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("askedNotifications", false)) {
            prefs.edit().putBoolean("askedNotifications", true).apply()
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** What opened QeftoActivity: a shared link, the Queue (optionally a specific [job]), the Hub, or a copied link. */
data class Incoming(val link: String? = null, val queue: Boolean = false, val event: Long = 0, val hub: Boolean = false,
    val job: String? = null, val clipboard: String? = null, val cloud: Boolean = false,
    /** rc4: a hub transfer notification's tap: "receive" or "send" opens Share on that view. */
    val share: String? = null) {
    val utility get() = queue || hub || cloud || share != null
}
