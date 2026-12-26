package dev.nostafobic.qefto

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import java.io.File
import java.util.Date

/** QEFTO's application: sets up the local crash report before anything else runs. */
class QeftoApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        QeftoLog.init(this)
        CrashLog.install(this)
        // 2.1.1 (N-387): before anything has a word to say.
        runCatching { dev.nostafobic.qefto.design.QeftoLang.start(this) }
        AppLock.install(this)
        // 2.0.1: before any account opens, copies whose time ran out while QEFTO was stopped are cleared (item 6).
        runCatching { dev.nostafobic.qefto.cloud.CopiesAutoClear.install(this) }
        runCatching { dev.nostafobic.qefto.cloud.CameraBackup.migrate(this) }
        // rc13: the automatic folder backup is set up again if anything dropped it (N-279).
        runCatching { dev.nostafobic.qefto.cloud.CameraBackup.ensureScheduled(this) }
        // rc17: a received file left half-written in Received when QEFTO closed is removed.
        runCatching { HubReceived.clearLeftovers(this) }
        // 2.2.1: and the hub's notifications, where the phone ended Qefto and left them standing.
        runCatching { HubService.clearLeftovers(this) }
        // rc26 (owner's 8.37 GB of Data): copies and work files nothing uses any more go, and the beta log says where
        // QEFTO's storage goes.
        runCatching { StorageTidy.run(this) }
        // 2.1.0-rc7 (N-348): Download/QEFTO becomes Download/Qefto, once.
        Thread({
            runCatching {
                val downloads = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                if (GrabFiles.renameOldFolder(downloads)) QeftoLog.i("storage", "Renamed Download/QEFTO to Download/Qefto")
            }.onFailure { QeftoLog.w("storage", "Download/QEFTO not renamed: ${it.javaClass.simpleName}") }
        }, "qefto-folder").apply { priority = Thread.MIN_PRIORITY }.start()
        // N-365: pictures are given back when Android asks; Qefto's memory goes in the log.
        PictureMemory.install(this)
        MemoryLog.start(this)
        dev.nostafobic.qefto.design.QeftoHaptics.load(this)
        // rc18: the theme's texture is made in the background now, so the first screen has it. N-366: only the one of the
        // theme about to show, by day or night (both were). N-367: none where Basic effects are chosen, which draw none.
        Thread({
            runCatching {
                val prefs = GrabStore.get(this).settings.value
                if (EffectsChoice.of(prefs.effects).level?.let { dev.nostafobic.qefto.design.Effects.of(it).weave } == false) return@runCatching
                val night = prefs.dark ?: (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
                dev.nostafobic.qefto.design.Textures.load(this, if (night) prefs.nightLook else prefs.dayLook)
            }
        }, "textures").apply { priority = Thread.MIN_PRIORITY }.start()
    }
}

/**
 * The last unexpected error, kept on this phone only (beta11). If QEFTO closes unexpectedly (or a background job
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
            append("Qefto ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ")
            append("${Build.MANUFACTURER} ${Build.MODEL}\n")
            append(if (fatal) "Qefto closed unexpectedly" else "Handled error").append(" on thread $thread · ${Date()}\n\n")
            append(error.stackTraceToString().take(16_000))
        }
        runCatching { File(context.applicationContext.filesDir, FILE).writeText(text) }
        QeftoLog.e("crash", if (fatal) "Qefto closed unexpectedly on thread $thread" else "Handled error on thread $thread", error)
        if (fatal) QeftoLog.flush()
    }

    fun read(context: Context): String? = File(context.filesDir, FILE).takeIf { it.isFile }?.readText()?.takeIf { it.isNotBlank() }

    fun clear(context: Context) { File(context.filesDir, FILE).delete() }
}
