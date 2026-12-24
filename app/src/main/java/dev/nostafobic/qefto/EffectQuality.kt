package dev.nostafobic.qefto

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.metrics.performance.FrameData
import androidx.metrics.performance.FrameDataApi24
import androidx.metrics.performance.FrameDataApi31
import dev.nostafobic.qefto.design.EffectLevel
import dev.nostafobic.qefto.design.QeftoEffects
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * 2.1.0 adaptive effect quality (the owner's prompt, docs/redesign/ADAPTIVE-QUALITY-PROMPT.md, N-341): the engine. One
 * place decides how much of QEFTO's costly drawing is on ([EffectLevel]: High, Balanced, Basic) and hands it to the
 * design kit ([QeftoEffects]); no component looks at the phone itself.
 *
 * - You → Style → Effects ([EffectsChoice]): Auto (the default) lets the engine decide; High, Balanced or Basic locks
 *   it there, and nothing automatic changes a locked level.
 * - Where Auto starts ([assessDevice]): read once per process from what the phone says about itself (its maker's
 *   performance class, the heap Android gives apps, memory, cores, low-RAM flag), never from RAM alone and never with a
 *   benchmark; then the level the frames settled on last time ([EffectGovernor.learned], kept between launches).
 * - What moves it ([EffectGovernor]): frames that run late because drawing them (the render thread and the GPU) took a
 *   whole frame or more, counted over windows of [EffectGovernor.WINDOW] frames, from the JankStats QEFTO already runs
 *   ([FrameStats]); the phone's heat (thermal status), memory pressure and battery saver as ceilings. Down one step
 *   after sustained slow windows, up one step only after a long calm and a wait that doubles if it had to come down
 *   again soon after; never on a single dropped frame, never back and forth.
 * - Lifecycle: the thermal listener and the battery saver receiver run only while a QEFTO screen is started; frames are
 *   only counted while QEFTO draws them, and not at all while a level is locked.
 */

/** You → Style → Effects. */
enum class EffectsChoice(val key: String, private val called: String, private val about: String, val level: EffectLevel?) {
    Auto("auto", msg("Auto"), msg("Steps down when Qefto stutters, the phone runs hot or battery saver is on, and back up once it's smooth"), null),
    High("high", msg("High"), msg("Real blur behind the top bar's buttons; light and shadows that settle as you press"), EffectLevel.High),
    Balanced("balanced", msg("Balanced"), msg("One light blur under the top bar, none behind its buttons; light and shadows stay still"), EffectLevel.Balanced),
    Basic("basic", msg("Basic"), msg("No live blur, no weave on the page; solid glass in your theme's colours, no shadows"), EffectLevel.Basic);

    val label: String get() = tr(called)
    val mood: String get() = tr(about)

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Auto }
}

/** What the phone says about itself, read once ([read]). */
internal data class DeviceSignals(
    val lowRam: Boolean,
    /** The heap Android gives each app, MB: the maker's own sizing of the phone. */
    val memoryClassMb: Int,
    /** The memory the phone reports, MB (a little under what it's sold with). */
    val totalMemMb: Long,
    val cores: Int,
    /** The media performance class its maker declares (Android 12+); 0 where none is declared. */
    val performanceClass: Int,
) {
    companion object {
        fun read(context: Context): DeviceSignals {
            val am = context.getSystemService(ActivityManager::class.java)
            val memory = ActivityManager.MemoryInfo().also { info -> runCatching { am?.getMemoryInfo(info) } }
            return DeviceSignals(
                lowRam = am?.isLowRamDevice == true,
                memoryClassMb = am?.memoryClass ?: 0,
                totalMemMb = memory.totalMem / (1024 * 1024),
                cores = Runtime.getRuntime().availableProcessors(),
                performanceClass = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.VERSION.MEDIA_PERFORMANCE_CLASS else 0,
            )
        }
    }
}

/** Where Auto starts on a phone, and the highest it may go there. */
internal data class DeviceStart(val start: EffectLevel, val ceiling: EffectLevel)

/**
 * Auto's first guess, before any frame is drawn: a phone its maker declares a performance class for starts at High; a
 * low-RAM (Android Go) phone at Basic and never above Balanced; any other phone at Balanced, or at Basic if three
 * signals together (none enough alone: the heap Android gives apps, memory, cores) say it's a small one. The frames
 * correct the guess either way. N-366 (the checkup's C5): memory and cores alone no longer start a phone at High, as an
 * older 6 GB phone with eight cores and a slow GPU did; its frames can still take it there.
 */
internal fun assessDevice(d: DeviceSignals): DeviceStart {
    if (d.lowRam) return DeviceStart(EffectLevel.Basic, EffectLevel.Balanced)
    if (d.performanceClass >= Build.VERSION_CODES.R) return DeviceStart(EffectLevel.High, EffectLevel.High)
    var score = 0
    if (d.memoryClassMb >= 256) score++ else if (d.memoryClassMb in 1..127) score--
    if (d.totalMemMb >= 5 * 1024) score++ else if (d.totalMemMb in 1 until 2560) score--
    if (d.cores >= 8) score++ else if (d.cores in 1..4) score--
    return DeviceStart(if (score >= 0) EffectLevel.Balanced else EffectLevel.Basic, EffectLevel.High)
}

/** The phone's heat ([PowerManager.getCurrentThermalStatus]) as a ceiling: moderate keeps Balanced, severe and up Basic. */
internal fun thermalCeiling(status: Int): EffectLevel = when {
    status >= PowerManager.THERMAL_STATUS_SEVERE -> EffectLevel.Basic
    status >= PowerManager.THERMAL_STATUS_MODERATE -> EffectLevel.Balanced
    else -> EffectLevel.High
}

/** Android's memory warnings ([ComponentCallbacks2.onTrimMemory] while running) as a ceiling. */
@Suppress("DEPRECATION")
internal fun memoryCeiling(trimLevel: Int): EffectLevel? = when (trimLevel) {
    ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> EffectLevel.Basic
    ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> EffectLevel.Balanced
    else -> null
}

/**
 * Auto's decisions, kept apart from Android so they can be tested with a clock of their own. Not thread-safe:
 * [EffectQuality] calls it under its lock.
 */
internal class EffectGovernor(start: EffectLevel, private val deviceCeiling: EffectLevel = EffectLevel.High, private val clock: () -> Long) {
    companion object {
        /** Frames per window. */
        const val WINDOW = 120
        /** A window is slow with this many slow-to-draw frames in it (about 8 %), calm with at most [CALM]. */
        const val SLOW = 10
        const val CALM = 1
        /** Slow windows in a row before stepping down; calm windows in a row before stepping up. */
        const val DOWN_AFTER = 2
        const val UP_AFTER = 10
        /** After any change: the next window isn't judged (new layers are made then), nor a step down before this. */
        const val SETTLE_MS = 5_000L
        /** The least time at a level before stepping up; it doubles (to [MAX_RESTORE_WAIT_MS]) on a step down soon after a step up. */
        const val RESTORE_WAIT_MS = 60_000L
        const val MAX_RESTORE_WAIT_MS = 32 * 60_000L
        const val FLAP_MS = 180_000L
    }

    var level: EffectLevel = EffectLevel.min(start, deviceCeiling); private set
    /** The level the frames last settled on, kept between launches: where Auto starts next time. */
    var learned: EffectLevel = level; private set
    var restoreWait = RESTORE_WAIT_MS; private set
    /** Why the level last changed (the beta log). */
    var reason = "start"; private set

    private var thermal = EffectLevel.High
    private var memory = EffectLevel.High
    private var saver = EffectLevel.High
    val ceiling: EffectLevel get() = EffectLevel.min(EffectLevel.min(deviceCeiling, thermal), EffectLevel.min(memory, saver))

    private var frames = 0
    private var slow = 0
    private var slowRun = 0
    private var calmRun = 0
    private var settling = false
    private var changedAt = clock()
    private var raisedAt = Long.MIN_VALUE / 2

    /**
     * One frame drawn; [slowToDraw] if it ran late with the drawing itself taking a whole frame or more. [check] is asked
     * before a step up, to bring the ceilings up to date. True when the level changed.
     */
    fun frame(slowToDraw: Boolean, check: () -> Unit = {}): Boolean {
        frames++
        if (slowToDraw) slow++
        if (frames < WINDOW) return false
        val counted = slow
        frames = 0; slow = 0
        if (settling) { settling = false; return false }
        val now = clock()
        return when {
            counted >= SLOW -> {
                calmRun = 0; slowRun++
                if (slowRun < DOWN_AFTER || level == EffectLevel.Basic || now - changedAt < SETTLE_MS) false else {
                    if (now - raisedAt < FLAP_MS) restoreWait = (restoreWait * 2).coerceAtMost(MAX_RESTORE_WAIT_MS)
                    move(level.lower(), now, "$counted of $WINDOW frames slow to draw, twice in a row")
                    learned = level
                    true
                }
            }
            counted <= CALM -> {
                slowRun = 0; calmRun++
                if (calmRun < UP_AFTER || now - changedAt < restoreWait) false else {
                    val before = level
                    check()
                    if (level != before) true else if (level >= ceiling) false else {
                        move(level.higher(), now, "$UP_AFTER calm windows of $WINDOW frames")
                        raisedAt = now
                        if (level > learned) learned = level
                        true
                    }
                }
            }
            else -> { slowRun = 0; calmRun = 0; false }
        }
    }

    /** The phone's heat, memory pressure and battery saver as ceilings; a lower one takes the level down at once. */
    fun limits(thermal: EffectLevel = this.thermal, memory: EffectLevel = this.memory, saver: EffectLevel = this.saver, why: String = ""): Boolean {
        this.thermal = thermal; this.memory = memory; this.saver = saver
        if (level <= ceiling) return false
        move(ceiling, clock(), why)
        return true
    }

    private fun move(to: EffectLevel, now: Long, why: String) {
        level = to
        changedAt = now
        frames = 0; slow = 0; slowRun = 0; calmRun = 0
        settling = true
        reason = why
    }
}

/** The engine: QEFTO's one place for the effect level. */
object EffectQuality {
    private const val TAG = "Effects"
    private const val PREFS = "qefto.effects"
    private const val LEARNED = "learned"

    private val lock = Any()
    @Volatile private var choice = EffectsChoice.Auto
    private var governor: EffectGovernor? = null
    private var app: Application? = null
    private var started = 0
    /** The screen's frame time, for frames Android 11 reports without their deadline. */
    @Volatile private var periodNs = 16_666_667L

    private val auto = MutableStateFlow(EffectLevel.High)
    /** Auto's level right now (You → Style shows it while Auto is chosen). */
    val autoLevel: StateFlow<EffectLevel> = auto.asStateFlow()

    /** You → Style → Effects (from the settings, [GrabStore]). */
    fun choose(key: String) {
        choice = EffectsChoice.of(key)
        publish()
    }

    /** Starts the engine for this process (idempotent): the first QEFTO screen calls it as it's made. */
    fun install(activity: Activity) {
        val application = activity.application
        synchronized(lock) {
            if (app != null) return
            app = application
            val device = assessDevice(DeviceSignals.read(application))
            val learned = EffectLevel.of(application.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LEARNED, null))
            governor = EffectGovernor(learned ?: device.start, device.ceiling, ::now)
            QeftoLog.i(TAG, "start ${governor?.level?.key}: device ${device.start.key} (ceiling ${device.ceiling.key})" +
                (learned?.let { ", frames last settled on ${it.key}" } ?: ""))
        }
        application.registerActivityLifecycleCallbacks(Screens)
        application.registerComponentCallbacks(Memory)
        publish()
    }

    /** For the beta log: the choice, the level shown, and Auto's state. */
    fun describe(): String = synchronized(lock) {
        val g = governor
        "${choice.key} · drawing ${QeftoEffects.level.key}" + (g?.let { " · auto ${it.level.key} (frames settled on ${it.learned.key}, " +
            "ceiling ${it.ceiling.key}, next step up after ${it.restoreWait / 1000} s at a level; last change: ${it.reason})" } ?: " · auto not started")
    }

    /** Tests: Auto decided by [governor] (null: as before [install], High). */
    internal fun useForTests(governor: EffectGovernor?) {
        synchronized(lock) { this.governor = governor }
        publish()
    }

    /** One frame from JankStats ([FrameStats]). Cheap: a few sums, nothing made. */
    internal fun frame(frame: FrameData) {
        if (choice != EffectsChoice.Auto) return
        val slow = frame.isJank && when (frame) {
            // Android 12+: the drawing's own part (render thread and GPU) took at least the frame's whole deadline.
            is FrameDataApi31 -> frame.frameDurationTotalNanos - frame.frameDurationUiNanos >=
                (frame.frameDurationTotalNanos - frame.frameOverrunNanos).coerceAtLeast(MIN_DEADLINE_NS)
            // Android 11: the render thread's part took a whole frame of the screen's rate.
            is FrameDataApi24 -> frame.frameDurationCpuNanos - frame.frameDurationUiNanos >= periodNs
            else -> false
        }
        val changed = synchronized(lock) { governor?.frame(slow) { checkMemory() } ?: false }
        if (changed) changed()
    }

    private fun now() = android.os.SystemClock.elapsedRealtime()

    private fun publish() {
        val level = synchronized(lock) { governor?.level } ?: EffectLevel.High
        auto.value = level
        QeftoEffects.set(choice.level ?: level)
    }

    private fun changed() {
        val (level, learned, reason) = synchronized(lock) { governor?.let { Triple(it.level, it.learned, it.reason) } } ?: return
        QeftoLog.i(TAG, "auto ${level.key}: $reason")
        app?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.let { prefs ->
            if (prefs.getString(LEARNED, null) != learned.key) prefs.edit().putString(LEARNED, learned.key).apply()
        }
        publish()
    }

    private fun limit(update: EffectGovernor.() -> Boolean) {
        val moved = synchronized(lock) { governor?.update() ?: false }
        if (moved) changed()
    }

    /**
     * Whether Android says memory is low right now (as a screen starts, and before a step up: its running warnings
     * stopped coming on Android 14). Called under [lock]. True when that took the level down.
     */
    private fun checkMemory(): Boolean {
        val context = app ?: return false
        val info = ActivityManager.MemoryInfo()
        runCatching { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(info) }
        return governor?.limits(memory = if (info.lowMemory) EffectLevel.Balanced else EffectLevel.High, why = "memory low") ?: false
    }

    // -- Lifecycle: listeners only while a QEFTO screen is started.

    private val thermal = PowerManager.OnThermalStatusChangedListener { status ->
        limit { limits(thermal = thermalCeiling(status), why = "thermal status $status") }
    }

    private val saver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = readSaver(context)
    }

    private fun readSaver(context: Context) {
        val on = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        limit { limits(saver = if (on) EffectLevel.Balanced else EffectLevel.High, why = "battery saver on") }
    }

    private fun watch(context: Context) {
        val power = context.getSystemService(PowerManager::class.java)
        runCatching { power?.addThermalStatusListener(context.mainExecutor, thermal) }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(context, saver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        readSaver(context)
        if (synchronized(lock) { checkMemory() }) changed()
    }

    private fun unwatch(context: Context) {
        runCatching { context.getSystemService(PowerManager::class.java)?.removeThermalStatusListener(thermal) }
        runCatching { context.unregisterReceiver(saver) }
    }

    private object Screens : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            if (started++ == 0) watch(activity.applicationContext)
        }
        override fun onActivityStopped(activity: Activity) {
            if (--started == 0) unwatch(activity.applicationContext)
        }
        override fun onActivityResumed(activity: Activity) {
            val rate = runCatching { activity.display?.refreshRate }.getOrNull() ?: 0f
            if (rate >= 30f) periodNs = (1_000_000_000L / rate).toLong()
        }
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private object Memory : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            val ceiling = memoryCeiling(level) ?: return
            limit { limits(memory = ceiling, why = "memory warning $level") }
        }
        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = limit { limits(memory = EffectLevel.Basic, why = "memory critical") }
        override fun onConfigurationChanged(newConfig: Configuration) = Unit
    }

    /** A deadline shorter than this is read as missing (a 240 Hz screen's is 4.2 ms). */
    private const val MIN_DEADLINE_NS = 4_000_000L
}
