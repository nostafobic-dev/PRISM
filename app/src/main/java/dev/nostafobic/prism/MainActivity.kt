package dev.nostafobic.prism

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
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.metrics.performance.JankStats
import androidx.metrics.performance.PerformanceMetricsState
import dev.nostafobic.prism.design.GlassChoiceChip
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.rememberGlassQuality
import dev.nostafobic.prism.ui.shell.Destination
import dev.nostafobic.prism.ui.shell.PrismScaffold

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf(Incoming())
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private var jankStats: JankStats? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setOnExitAnimationListener { it.remove() }
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        receive(intent)
        resumeQueue()
        val fromLauncher = intent?.action == Intent.ACTION_MAIN && !incoming.utility
        val hasMotion = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        val touchExploration = getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        // The film always plays from the launcher; only accessibility and utility launches bypass it (D-5).
        val playIntro = savedInstanceState == null && fromLauncher && hasMotion && !touchExploration
        setContent {
            val store = remember { GrabStore.get(this) }
            val preferences by store.settings.collectAsState()
            var introActive by remember { mutableStateOf(playIntro) }
            var prepared by remember { mutableStateOf(false) }
            val request = incoming
            LaunchedEffect(request.event) { if (request.utility || request.link != null) introActive = false }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                if (!introActive || prepared) PrismApp(store, request, ::requestNotifications)
                if (introActive) PrismIntro(preferences.rgb, onPrepare = { prepared = true }, onFinish = { introActive = false })
            }
        }
        // Frame timing per section for Settings → Diagnostics (docs/TEST_REPORT.md compares before/after with it).
        jankStats = runCatching { JankStats.createAndTrack(window) { FrameStats.record(it) } }.getOrNull()
    }

    override fun onResume() {
        super.onResume()
        jankStats?.isTrackingEnabled = true
    }

    override fun onPause() {
        jankStats?.isTrackingEnabled = false
        android.util.Log.i("PrismFrames", FrameStats.text())
        super.onPause()
    }

    /**
     * Android only lets the focused app read the clipboard, so PRISM checks when it gains focus. A copied
     * link is offered once (remembered by value), never downloaded without a tap.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || !GrabStore.get(this).settings.value.offerClipboard) return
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
        )
    }

    /** Restarts waiting downloads after the app was closed, and re-arms scheduled ones. */
    private fun resumeQueue() = runCatching {
        val unmetered = DownloadScheduler.unmetered(this)
        if (GrabStore.get(this).downloads.value.any { DownloadScheduler.ready(it, System.currentTimeMillis(), unmetered) }) DownloadService.start(this)
        DownloadScheduler.schedule(this)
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

data class Incoming(val link: String? = null, val queue: Boolean = false, val event: Long = 0, val hub: Boolean = false,
    val clipboard: String? = null) {
    val utility get() = queue || hub
}

@Composable
internal fun PrismApp(store: GrabStore, incoming: Incoming, requestNotifications: () -> Unit,
    start: Destination = Destination.Start, startHub: HubPage = HubPage.Home) {
    val context = LocalContext.current
    val prefs by store.settings.collectAsState()
    val queue by store.downloads.collectAsState()
    var route by rememberSaveable { mutableStateOf(start.route) }
    var link by rememberSaveable { mutableStateOf("") }
    var hubPage by rememberSaveable { mutableStateOf(startHub.name) }
    var carrier by remember { mutableStateOf<Uri?>(null) }
    val toast = remember { ToastState() }
    val active = queue.count { it.state.active }
    LaunchedEffect(incoming.event) {
        if (incoming.hub) route = Destination.Hub.route
        if (incoming.queue) route = Destination.Queue.route
        incoming.link?.let { link = it; route = Destination.Download.route }
        incoming.clipboard?.let { copied ->
            val host = runCatching { java.net.URI(copied).host?.removePrefix("www.") }.getOrNull() ?: "a site"
            toast.show("Copied link from $host", "Download") { link = copied; route = Destination.Download.route }
        }
    }
    BackHandler(route != Destination.Start.route) { route = Destination.Start.route }
    val view = LocalView.current
    LaunchedEffect(route) { PerformanceMetricsState.getHolderForHierarchy(view).state?.putState(FrameStats.SECTION, route) }
    val play: (Uri, String) -> Unit = { uri, name -> PlayerActivity.open(context, listOf(uri), listOf(name)) }

    PrismTheme(spectrum = prefs.rgb, glass = GlassStyle(prefs.glassIntensity, rememberGlassQuality())) {
        val tabs = Destination.tabs.map { GlassTab(it.route, it.label, it.icon, if (it == Destination.Queue) active else 0) }
        PrismScaffold(
            tabs = tabs,
            selected = route,
            onSelect = { route = it },
            toast = toast,
            brand = {
                PrismLogo(prefs.rgb, Modifier.size(30.dp))
                PrismWordmark(fontSize = 21.sp)
            },
            actions = {
                GlassChoiceChip("RGB", prefs.rgb, { store.setPreferences { it.copy(rgb = !it.rgb) } })
                GlassIconButton(R.drawable.ic_settings, "Settings", { route = Destination.Settings.route },
                    tint = if (route == Destination.Settings.route) PrismColors.White else PrismColors.Muted)
            },
        ) { current ->
            when (Destination.fromRoute(current)) {
                Destination.Download -> DownloadScreen(link, { link = it }, prefs, requestNotifications) { route = Destination.Queue.route }
                Destination.Queue -> QueueScreen(queue, store, requestNotifications, play) { carrier = it; route = Destination.Vault.route }
                Destination.Library -> LibraryScreen(prefs) { items, index -> PlayerActivity.open(context, items.map { it.uri }, items.map { it.name }, index) }
                Destination.Vault -> VaultScreen(store, prefs, carrier, { carrier = null })
                Destination.Hub -> HubScreen(prefs, HubPage.valueOf(hubPage), { hubPage = it.name }, requestNotifications)
                Destination.Settings -> SettingsScreen(store, prefs)
            }
        }
    }
}
