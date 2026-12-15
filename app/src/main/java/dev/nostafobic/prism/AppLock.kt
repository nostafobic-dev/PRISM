package dev.nostafobic.prism

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.cloud.SafeLock
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.LocalCovered
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App lock (beta11): when it's on, PRISM is covered whenever it starts or comes back from the background, until the
 * fingerprint, face or screen lock confirms it's you. The cover is opaque and takes every touch, and the recent-apps
 * preview is blanked, so nothing of PRISM can be seen or used before that.
 *
 * beta21: it can wait before locking ([after]): right away when you leave PRISM, or after 1, 2, 5 or 10 minutes away.
 *
 * rc16 (owner: "The timer on lock app isn't working, it locks immediately"): the time PRISM went to the background was
 * kept only in memory, so whenever Android closed PRISM's process in the background (ColorOS does this within seconds
 * to save memory), coming back counted as a fresh start and locked at once. Where PRISM left off ([Away]) is now kept
 * on disk with the phone's boot count, and the delay holds across a closed process. It still always locks after the
 * phone restarted, when PRISM stopped while on screen (a crash), when it was closed from the recent apps (where
 * Android says so) or backed out of, and when the clock went backwards. Uptime is used, not the clock, so changing the
 * phone's time can't stretch the delay. The lock cover's own check no longer counts as leaving (its screen-lock page
 * stopped PRISM, which with "When I leave" locked again right after unlocking).
 */
object AppLock {
    private val lockedState = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = lockedState.asStateFlow()
    private var started = 0
    /** rc16: no PRISM screen has started in this process yet. */
    private var fresh = true
    /** rc16: Android says the last process was closed from the recent apps (read once, at the process's start). */
    private var closedFromRecents = false
    /** rc16: the lock cover's check is up; its screen-lock page stopping PRISM isn't leaving it. */
    @Volatile private var confirming = false

    /** The choices for [after]: 0 is right away. */
    val delays: List<Pair<Long, String>> = listOf(0L to "When I leave", 60_000L to "1 min", 120_000L to "2 min", 300_000L to "5 min", 600_000L to "10 min")

    private fun prefs(context: Context) = context.getSharedPreferences("prism.lock", Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("on", false)

    /** How long PRISM may stay in the background before it locks. */
    fun after(context: Context): Long = prefs(context).getLong("after", 0L)
    fun setAfter(context: Context, millis: Long) = prefs(context).edit().putLong("after", millis).apply()

    /** Whether time away [away] (ms) is long enough to lock, for a delay of [after] ms. */
    fun due(away: Long, after: Long): Boolean = away >= after

    /** rc16: when the last PRISM screen went to the background ([at], uptime ms), in which boot, and whether PRISM was closed. */
    internal data class Away(val at: Long, val boot: Int, val closed: Boolean)

    /**
     * rc16: whether PRISM locks as a screen of it comes back, [now] in uptime ms of boot [boot]. Without an [away] (PRISM
     * never went to the background: its first start, or it stopped while on screen), after a restart, a clock that went
     * backwards or a close, always; otherwise once it has been away [after] ms.
     */
    internal fun shouldLock(away: Away?, now: Long, boot: Int, after: Long, closedFromRecents: Boolean = false): Boolean = when {
        away == null || away.closed || closedFromRecents -> true
        away.boot != boot || now < away.at -> true
        else -> due(now - away.at, after)
    }

    private fun boot(context: Context): Int =
        runCatching { android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1) }.getOrDefault(-1)

    private fun readAway(context: Context): Away? = prefs(context).let { p ->
        if (!p.contains("awayAt")) null else Away(p.getLong("awayAt", 0L), p.getInt("awayBoot", -1), p.getBoolean("awayClosed", true))
    }

    fun set(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("on", on).apply()
        if (!on) lockedState.value = false
    }

    fun unlock() { lockedState.value = false }

    /** rc16: the lock cover's check; while it's up, PRISM going behind its screen-lock page isn't leaving. */
    fun confirm(context: Context, done: (Boolean, String?) -> Unit) {
        confirming = true
        SafeLock.confirm(context) { ok, message -> confirming = false; done(ok, message) }
    }

    /** Locks at start and each time the last PRISM screen goes to the background. */
    fun install(app: Application) {
        processStarted(app, enabled(app) && exitedFromRecents(app))
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, state: Bundle?) = protect(activity)
            override fun onActivityStarted(activity: Activity) {
                screenStarted(app)
                protect(activity)
            }
            override fun onActivityStopped(activity: Activity) =
                screenStopped(app, activity.isChangingConfigurations, activity is PrismActivity && activity.isFinishing)
            override fun onActivityDestroyed(activity: Activity) {
                // Closed from the recent apps while in the background, with the process kept (a service runs).
                if (started == 0 && activity is PrismActivity && activity.isFinishing && !activity.isChangingConfigurations)
                    prefs(app).edit().putBoolean("awayClosed", true).apply()
            }
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        })
    }

    /** rc16: a new process: locked if a PRISM screen showing now would be ([shouldLock]). */
    internal fun processStarted(context: Context, closedFromRecents: Boolean) {
        started = 0; fresh = true; confirming = false
        this.closedFromRecents = closedFromRecents
        lockedState.value = enabled(context) &&
            shouldLock(readAway(context), SystemClock.elapsedRealtime(), boot(context), after(context), closedFromRecents)
    }

    /** rc16: a PRISM screen started; the first one after the background (or of this process) checks the time away. */
    internal fun screenStarted(context: Context) {
        if (started == 0) {
            val away = readAway(context)
            // Without a record in a process that has shown PRISM already, the stop was the lock cover's own check.
            if (enabled(context) && (away != null || fresh) &&
                shouldLock(away, SystemClock.elapsedRealtime(), boot(context), after(context), fresh && closedFromRecents)) lockedState.value = true
            if (away != null) prefs(context).edit().remove("awayAt").remove("awayBoot").remove("awayClosed").apply()
            fresh = false
        }
        started++
    }

    /** rc16: a PRISM screen stopped; the last one going to the background writes down when, so the delay survives Android closing PRISM. */
    internal fun screenStopped(context: Context, changing: Boolean, closing: Boolean) {
        started = (started - 1).coerceAtLeast(0)
        if (started != 0 || changing || confirming) return
        prefs(context).edit().putLong("awayAt", SystemClock.elapsedRealtime()).putInt("awayBoot", boot(context)).putBoolean("awayClosed", closing).apply()
        if (enabled(context) && (after(context) == 0L || closing)) lockedState.value = true
    }

    /**
     * rc16: whether Android closed PRISM's last process because it was removed from the recent apps (or the user was
     * stopped). A process closed to save memory, or by the phone maker's battery rules, doesn't count.
     */
    private fun exitedFromRecents(context: Context): Boolean = runCatching {
        val last = context.getSystemService(android.app.ActivityManager::class.java)
            ?.getHistoricalProcessExitReasons(context.packageName, 0, 1)?.firstOrNull() ?: return false
        last.reason == android.app.ApplicationExitInfo.REASON_USER_STOPPED ||
            (last.reason == android.app.ApplicationExitInfo.REASON_USER_REQUESTED && last.description.orEmpty().contains("remove task", ignoreCase = true))
    }.getOrDefault(false)

    /** No PRISM content in the recent-apps preview while the lock is on. */
    private fun protect(activity: Activity) {
        val on = enabled(activity)
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!on)
        else if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/**
 * Puts the lock cover over [content] while PRISM is locked.
 *
 * rc28 (security check before stable): the cover only took touches. A pop-up left open when PRISM locked is a window
 * of its own, above the cover, so it showed and worked; and a screen reader could still read and press everything under
 * the cover. Now pop-ups hide while PRISM is covered ([LocalCovered], read by `PrismSheet` and the QR scanner) and come
 * back once it's unlocked, and the screens under the cover are left out of what accessibility services see.
 */
@Composable
fun AppLockGate(content: @Composable () -> Unit) {
    val locked by AppLock.locked.collectAsState()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().then(if (locked) Modifier.clearAndSetSemantics {} else Modifier)) {
            CompositionLocalProvider(LocalCovered provides locked) { content() }
        }
        if (locked) { val prefs = GrabStore.get(LocalContext.current).settings.value; dev.nostafobic.prism.design.PrismTheme(look = dev.nostafobic.prism.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) { LockCover() } }
    }
}

/**
 * rc28 (security check before stable): the share sheet's windows (Upload to PRISM Cloud, which lists every cloud folder
 * by name; Send with PRISM Hub, which lists the devices) show nothing of PRISM while it's locked: the phone's own check
 * comes first, and turning it down closes the window.
 */
@Composable
fun QuickLockGate(content: @Composable () -> Unit) {
    val locked by AppLock.locked.collectAsState()
    if (!locked) content()
    else {
        val context = LocalContext.current
        LaunchedEffect(Unit) { AppLock.confirm(context) { ok, _ -> if (ok) AppLock.unlock() else (context as? Activity)?.finish() } }
    }
}

@Composable
private fun LockCover() {
    val context = LocalContext.current
    var error by remember { mutableStateOf("") }
    val ask = {
        AppLock.confirm(context) { ok, message -> if (ok) AppLock.unlock() else error = message.orEmpty() }
    }
    LaunchedEffect(Unit) { ask() }
    BackHandler { (context as? Activity)?.moveTaskToBack(true) }
    Box(Modifier.fillMaxSize().background(PrismColors.Background).clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center) {
        Column(Modifier.padding(PrismSpace.xxl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            // rc38 (owner: "the logos in the lock screen stays the default dark and light mode logo, they don't change if
            // the theme is changed"): the icon of the theme on screen, as the launcher shows it, not the plain mark tile.
            AppIconImage(dev.nostafobic.prism.design.LocalLook.current.key, 72.dp)
            PrismText("PRISM is locked", style = Prism.type.title, textAlign = TextAlign.Center)
            Note(error.ifBlank { "Confirm it's you with your fingerprint, face or screen lock." })
            GlassButton("Unlock", { error = ""; ask() }, icon = R.drawable.ic_fingerprint, kind = ButtonKind.Primary)
        }
    }
}
