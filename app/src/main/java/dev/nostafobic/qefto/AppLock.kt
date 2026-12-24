package dev.nostafobic.qefto

import androidx.compose.ui.graphics.graphicsLayer
import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.SafeLock
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.LocalCovered
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App lock (beta11): when it's on, QEFTO is covered whenever it starts or comes back from the background, until the
 * fingerprint, face or screen lock confirms it's you. The cover is opaque and takes every touch, and the recent-apps
 * preview is blanked, so nothing of QEFTO can be seen or used before that.
 *
 * beta21: it can wait before locking ([after]): right away when you leave QEFTO, or after 1, 2, 5 or 10 minutes away.
 *
 * rc16 (owner: "The timer on lock app isn't working, it locks immediately"): the time QEFTO went to the background was
 * kept only in memory, so whenever Android closed QEFTO's process in the background (ColorOS does this within seconds
 * to save memory), coming back counted as a fresh start and locked at once. Where QEFTO left off ([Away]) is now kept
 * on disk with the phone's boot count, and the delay holds across a closed process. It still always locks after the
 * phone restarted, when QEFTO stopped while on screen (a crash), when it was closed from the recent apps (where
 * Android says so) or backed out of, and when the clock went backwards. Uptime is used, not the clock, so changing the
 * phone's time can't stretch the delay. The lock cover's own check no longer counts as leaving (its screen-lock page
 * stopped QEFTO, which with "When I leave" locked again right after unlocking).
 */
object AppLock {
    private val lockedState = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = lockedState.asStateFlow()
    private var started = 0
    /** rc16: no QEFTO screen has started in this process yet. */
    private var fresh = true
    /** rc16: Android says the last process was closed from the recent apps (read once, at the process's start). */
    private var closedFromRecents = false
    /** rc16: the lock cover's check is up; its screen-lock page stopping QEFTO isn't leaving it. */
    @Volatile private var confirming = false

    /** The choices for [after]: 0 is right away. */
    val delays: List<Pair<Long, String>> get() = listOf(0L to tr("When I leave"), 60_000L to tr("1 min"), 120_000L to tr("2 min"), 300_000L to tr("5 min"), 600_000L to tr("10 min"))

    private fun prefs(context: Context) = context.getSharedPreferences("qefto.lock", Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("on", false)

    /** How long QEFTO may stay in the background before it locks. */
    fun after(context: Context): Long = prefs(context).getLong("after", 0L)
    fun setAfter(context: Context, millis: Long) = prefs(context).edit().putLong("after", millis).apply()

    /** Whether time away [away] (ms) is long enough to lock, for a delay of [after] ms. */
    fun due(away: Long, after: Long): Boolean = away >= after

    /** rc16: when the last QEFTO screen went to the background ([at], uptime ms), in which boot, and whether QEFTO was closed. */
    internal data class Away(val at: Long, val boot: Int, val closed: Boolean)

    /**
     * rc16: whether QEFTO locks as a screen of it comes back, [now] in uptime ms of boot [boot]. Without an [away] (QEFTO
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

    /** rc16: the lock cover's check; while it's up, QEFTO going behind its screen-lock page isn't leaving. */
    fun confirm(context: Context, done: (Boolean, String?) -> Unit) {
        confirming = true
        SafeLock.confirm(context) { ok, message -> confirming = false; done(ok, message) }
    }

    /** Locks at start and each time the last QEFTO screen goes to the background. */
    fun install(app: Application) {
        processStarted(app, enabled(app) && exitedFromRecents(app))
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, state: Bundle?) = protect(activity)
            override fun onActivityStarted(activity: Activity) {
                screenStarted(app)
                protect(activity)
            }
            override fun onActivityStopped(activity: Activity) =
                screenStopped(app, activity.isChangingConfigurations, activity is QeftoActivity && activity.isFinishing)
            override fun onActivityDestroyed(activity: Activity) {
                // Closed from the recent apps while in the background, with the process kept (a service runs).
                if (started == 0 && activity is QeftoActivity && activity.isFinishing && !activity.isChangingConfigurations)
                    prefs(app).edit().putBoolean("awayClosed", true).apply()
            }
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        })
    }

    /** rc16: a new process: locked if a QEFTO screen showing now would be ([shouldLock]). */
    internal fun processStarted(context: Context, closedFromRecents: Boolean) {
        started = 0; fresh = true; confirming = false
        this.closedFromRecents = closedFromRecents
        lockedState.value = enabled(context) &&
            shouldLock(readAway(context), SystemClock.elapsedRealtime(), boot(context), after(context), closedFromRecents)
    }

    /** rc16: a QEFTO screen started; the first one after the background (or of this process) checks the time away. */
    internal fun screenStarted(context: Context) {
        if (started == 0) {
            val away = readAway(context)
            // Without a record in a process that has shown QEFTO already, the stop was the lock cover's own check.
            if (enabled(context) && (away != null || fresh) &&
                shouldLock(away, SystemClock.elapsedRealtime(), boot(context), after(context), fresh && closedFromRecents)) lockedState.value = true
            if (away != null) prefs(context).edit().remove("awayAt").remove("awayBoot").remove("awayClosed").apply()
            fresh = false
        }
        started++
    }

    /** rc16: a QEFTO screen stopped; the last one going to the background writes down when, so the delay survives Android closing QEFTO. */
    internal fun screenStopped(context: Context, changing: Boolean, closing: Boolean) {
        started = (started - 1).coerceAtLeast(0)
        if (started != 0 || changing || confirming) return
        prefs(context).edit().putLong("awayAt", SystemClock.elapsedRealtime()).putInt("awayBoot", boot(context)).putBoolean("awayClosed", closing).apply()
        if (enabled(context) && (after(context) == 0L || closing)) lockedState.value = true
    }

    /**
     * rc16: whether Android closed QEFTO's last process because it was removed from the recent apps (or the user was
     * stopped). A process closed to save memory, or by the phone maker's battery rules, doesn't count.
     */
    private fun exitedFromRecents(context: Context): Boolean = runCatching {
        val last = context.getSystemService(android.app.ActivityManager::class.java)
            ?.getHistoricalProcessExitReasons(context.packageName, 0, 1)?.firstOrNull() ?: return false
        last.reason == android.app.ApplicationExitInfo.REASON_USER_STOPPED ||
            (last.reason == android.app.ApplicationExitInfo.REASON_USER_REQUESTED && last.description.orEmpty().contains("remove task", ignoreCase = true))
    }.getOrDefault(false)

    /** No QEFTO content in the recent-apps preview while the lock is on. */
    private fun protect(activity: Activity) {
        val on = enabled(activity)
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!on)
        else if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/**
 * Nothing under the lock's cover can have the keyboard's focus while [on] (374): a field that had it lets it go, and none
 * can take it, so a hardware keyboard's Tab, arrows and Enter reach the cover's Unlock only.
 */
@Composable
private fun Modifier.outOfReach(on: Boolean): Modifier {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(on) { if (on) focus.clearFocus(force = true) }
    return focusProperties { if (on) onEnter = { cancelFocusChange() } }.focusGroup()
}

/**
 * Puts the lock cover over [content] while QEFTO is locked.
 *
 * rc28 (security check before stable): the cover only took touches. A pop-up left open when QEFTO locked is a window
 * of its own, above the cover, so it showed and worked; and a screen reader could still read and press everything under
 * the cover. Now pop-ups hide while QEFTO is covered ([LocalCovered], read by `QeftoSheet` and the QR scanner) and come
 * back once it's unlocked, and the screens under the cover are left out of what accessibility services see.
 */
@Composable
fun AppLockGate(content: @Composable () -> Unit) {
    val locked by AppLock.locked.collectAsState()
    // 376: the cover is whole from the very frame Qefto locks. Unlocked, it lifts off (nearer, and gone) instead of being
    // gone at once; Qefto under it can be used from that moment.
    val reduced = dev.nostafobic.qefto.design.rememberReducedMotion()
    val was = remember { booleanArrayOf(false) }
    val lift = remember(locked) { androidx.compose.animation.core.Animatable(0f) }
    var lifting by remember(locked) { mutableStateOf(was[0] && !locked && !reduced) }
    androidx.compose.runtime.SideEffect { was[0] = locked }
    LaunchedEffect(locked) { if (lifting) { lift.animateTo(1f, androidx.compose.animation.core.tween(COVER_LIFT_MS, easing = dev.nostafobic.qefto.design.QeftoEase)); lifting = false } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().outOfReach(locked).then(if (locked) Modifier.clearAndSetSemantics {} else Modifier)) {
            CompositionLocalProvider(LocalCovered provides locked) { content() }
        }
        if (locked || lifting) { val prefs = GrabStore.get(LocalContext.current).settings.value; dev.nostafobic.qefto.design.QeftoTheme(look = dev.nostafobic.qefto.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) { LockCover(locked) { lift.value } } }
    }
}

/**
 * rc28 (security check before stable): the share sheet's windows (Upload to QEFTO Cloud, which lists every cloud folder
 * by name; Send with QEFTO Hub, which lists the devices) show nothing of QEFTO while it's locked: the phone's own check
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

/** How long the cover takes to lift off once Qefto is unlocked (376). */
private const val COVER_LIFT_MS = 280

/** The cover while Qefto is [locked], and while it lifts off ([lift], 0 to 1, read while drawing): it then takes no taps and says nothing. */
@Composable
private fun LockCover(locked: Boolean, lift: () -> Float) {
    val context = LocalContext.current
    var error by remember { mutableStateOf("") }
    val ask = {
        AppLock.confirm(context) { ok, message -> if (ok) AppLock.unlock() else error = message.orEmpty() }
    }
    LaunchedEffect(locked) { if (locked) ask() }
    BackHandler(locked) { (context as? Activity)?.moveTaskToBack(true) }
    // It takes every touch, with no click of its own: that made the whole cover one button to TalkBack (after 373).
    Box(Modifier.fillMaxSize().graphicsLayer {
        val t = if (locked) 0f else lift()
        alpha = 1f - t
        val s = 1f + 0.06f * t
        scaleX = s; scaleY = s
    }.background(QeftoColors.Background).then(if (locked) Modifier.pointerInput(Unit) {} else Modifier.clearAndSetSemantics {}),
        contentAlignment = Alignment.Center) {
        Column(Modifier.padding(QeftoSpace.xxl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
            // rc38 (owner: "the logos in the lock screen stays the default dark and light mode logo, they don't change if
            // the theme is changed"): the icon of the theme on screen, as the launcher shows it, not the plain mark tile.
            AppIconImage(dev.nostafobic.qefto.design.LocalLook.current.key, 72.dp)
            QeftoText(tr("Qefto is locked"), Modifier.semantics { heading() }, style = Qefto.type.title, textAlign = TextAlign.Center)
            Note(error.ifBlank { tr("Confirm it's you with your fingerprint, face or screen lock.") })
            GlassButton(tr("Unlock"), { if (locked) { error = ""; ask() } }, icon = R.drawable.ic_fingerprint, kind = ButtonKind.Primary)
        }
    }
}
