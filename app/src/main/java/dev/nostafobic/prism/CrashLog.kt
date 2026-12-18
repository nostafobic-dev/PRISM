package dev.nostafobic.prism

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File
import java.util.Date

/** PRISM's application: sets up the local crash report before anything else runs. */
class PrismApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PrismLog.init(this)
        CrashLog.install(this)
        AppLock.install(this)
        // 2.0.1: before any account opens, copies whose time ran out while PRISM was stopped are cleared (item 6).
        runCatching { dev.nostafobic.prism.cloud.CopiesAutoClear.install(this) }
        runCatching { dev.nostafobic.prism.cloud.CameraBackup.migrate(this) }
        // rc13: the automatic folder backup is set up again if anything dropped it (N-279).
        runCatching { dev.nostafobic.prism.cloud.CameraBackup.ensureScheduled(this) }
        // rc17: a received file left half-written in Received when PRISM closed is removed.
        runCatching { HubReceived.clearLeftovers(this) }
        // rc26 (owner's 8.37 GB of Data): copies and work files nothing uses any more go, and the beta log says where
        // PRISM's storage goes.
        runCatching { StorageTidy.run(this) }
        dev.nostafobic.prism.design.PrismHaptics.load(this)
        // rc18: the day and night themes' textures are made in the background now, so the first screen has its texture.
        Thread({
            runCatching {
                val prefs = GrabStore.get(this).settings.value
                listOf(prefs.dayLook, prefs.nightLook).forEach { dev.nostafobic.prism.design.Textures.load(this, it) }
            }
        }, "textures").apply { priority = Thread.MIN_PRIORITY }.start()
    }
}

/**
 * The last unexpected error, kept on this phone only (beta11). If PRISM closes unexpectedly (or a background job
 * fails in a way it shouldn't), the stack trace is saved here; You → "Last error report" lets the owner copy it into a
 * bug report. Nothing is sent anywhere, and it holds no codes, keys or passwords.
 */
object CrashLog {
    private const val FILE = "last-error.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(app, error, fatal = true, thread = thread.name) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun record(context: Context, error: Throwable, fatal: Boolean, thread: String = Thread.currentThread().name) {
        val text = buildString {
            append("PRISM ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ")
            append("${Build.MANUFACTURER} ${Build.MODEL}\n")
            append(if (fatal) "PRISM closed unexpectedly" else "Handled error").append(" on thread $thread · ${Date()}\n\n")
            append(error.stackTraceToString().take(16_000))
        }
        runCatching { File(context.applicationContext.filesDir, FILE).writeText(text) }
        PrismLog.e("crash", if (fatal) "PRISM closed unexpectedly on thread $thread" else "Handled error on thread $thread", error)
        if (fatal) PrismLog.flush()
    }

    fun read(context: Context): String? = File(context.filesDir, FILE).takeIf { it.isFile }?.readText()?.takeIf { it.isNotBlank() }

    fun clear(context: Context) { File(context.filesDir, FILE).delete() }
}
