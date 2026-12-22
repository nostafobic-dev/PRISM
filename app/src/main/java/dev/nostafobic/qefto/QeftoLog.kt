package dev.nostafobic.qefto

import android.content.Context
import android.os.Build
import android.os.Process
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.LinkedBlockingQueue

/**
 * The beta log (beta15, owner: "a log option that'll save every log, for beta testing builds only, for better
 * troubleshooting"; rc26, N-299: "keep the logging system in stable version", so [BuildConfig.BETA_LOG] is on in every build,
 * shown as You → Troubleshooting log). QEFTO writes
 * what it does and everything that goes wrong to a file in its private storage, on by default, off and cleared from
 * You → Troubleshooting log. Sharing it adds Android's log of QEFTO's own process and Telegram's library warnings.
 *
 * What it never writes: codes, passwords, passphrases, PINs, keys, cookies, tokens, phone numbers, message text, or
 * the names of files and folders in the cloud. Callers log steps, counts, sizes, ids and error messages only.
 * Nothing leaves the phone unless the user shares the file.
 */
object QeftoLog {
    private const val FILE = "qefto.log"
    private const val OLD = "qefto.old.log"
    const val TDLIB_FILE = "tdlib.log"
    private const val MAX_BYTES = 2L shl 20
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    @Volatile private var dir: File? = null
    @Volatile var enabled = false
        private set
    private val queue = LinkedBlockingQueue<String>()
    private val lock = Any()
    @Volatile private var started = false
    /** Lines handed over but not yet in the file, so reading waits for the writer. */
    private val pending = java.util.concurrent.atomic.AtomicInteger()

    /** Starts the log on a test build (from [QeftoApplication]). */
    fun init(context: Context) {
        if (!BuildConfig.BETA_LOG) return
        dir = File(context.filesDir, "logs").apply { mkdirs() }
        enabled = prefs(context).getBoolean("on", true)
        if (!started) synchronized(lock) {
            if (!started) {
                started = true
                Thread({ while (true) { val batch = listOf(queue.take()) + drain(); write(batch); pending.addAndGet(-batch.size) } }, "qefto-log").apply { isDaemon = true; start() }
            }
        }
        i("app", "Qefto ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) started · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
            "${Build.MANUFACTURER} ${Build.MODEL} · process ${Process.myPid()}")
    }

    private fun prefs(context: Context) = context.getSharedPreferences("qefto.betalog", Context.MODE_PRIVATE)

    /** Whether this build has the beta log at all. */
    val available get() = BuildConfig.BETA_LOG

    fun setEnabled(context: Context, on: Boolean) {
        if (!BuildConfig.BETA_LOG) return
        if (!on) i("app", "Beta log turned off")
        prefs(context).edit().putBoolean("on", on).apply()
        enabled = on
        if (on) i("app", "Beta log turned on")
    }

    fun i(tag: String, message: String) = add('I', tag, message, null)
    fun w(tag: String, message: String, error: Throwable? = null) = add('W', tag, message, error)
    fun e(tag: String, message: String, error: Throwable? = null) = add('E', tag, message, error)

    private fun add(level: Char, tag: String, message: String, error: Throwable?) {
        if (!enabled) return
        val text = buildString {
            append(LocalDateTime.now().format(stamp)).append(' ').append(level).append('/').append(tag)
            append(" [").append(Thread.currentThread().name.take(24)).append("] ").append(message.take(2_000))
            if (error != null) append('\n').append(error.stackTraceToString().take(6_000))
        }
        pending.incrementAndGet()
        queue.offer(text)
        runCatching { android.util.Log.println(if (level == 'E') android.util.Log.ERROR else if (level == 'W') android.util.Log.WARN else android.util.Log.INFO, "QEFTO/$tag", message.take(2_000)) }
    }

    private fun drain(): List<String> = ArrayList<String>().also { queue.drainTo(it) }

    /** Writes what's queued now, on this thread (before QEFTO closes after a crash), and waits for the writer. */
    fun flush() {
        val lines = drain()
        if (lines.isNotEmpty()) { write(lines); pending.addAndGet(-lines.size) }
        var waited = 0
        while (pending.get() > 0 && waited < 2_000) { Thread.sleep(5); waited += 5 }
    }

    private fun write(lines: List<String>) = synchronized(lock) {
        val folder = dir ?: return@synchronized
        runCatching {
            val file = File(folder, FILE)
            if (file.length() > MAX_BYTES) { File(folder, OLD).delete(); file.renameTo(File(folder, OLD)) }
            File(folder, FILE).appendText(lines.joinToString("\n", postfix = "\n"))
        }
    }

    /** Where Telegram's library writes its warnings while the beta log is on, or null. */
    fun tdlibLog(): String? = dir?.takeIf { enabled }?.let { File(it, TDLIB_FILE).absolutePath }

    /** Bytes kept on the phone. */
    fun size(): Long = dir?.listFiles()?.sumOf { it.length() } ?: 0L

    fun clear() { flush(); synchronized(lock) { dir?.listFiles()?.forEach { it.delete() } } }

    /** The newest part of QEFTO's own log, for copying. */
    fun tail(maxChars: Int = 200_000): String {
        flush()
        val folder = dir ?: return ""
        val text = synchronized(lock) { listOf(OLD, FILE).map { File(folder, it) }.filter { it.isFile }.joinToString("") { it.readText() } }
        return if (text.length <= maxChars) text else text.takeLast(maxChars)
    }

    /**
     * One file to share: a header, QEFTO's log (older part first), Telegram's library warnings and Android's log of
     * QEFTO's own process (apps can read their own log without any permission).
     */
    fun export(context: Context): File {
        flush()
        val out = File(context.cacheDir, "logs").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
            .let { File(it, "qefto-beta-log-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt") }
        val folder = dir
        out.bufferedWriter().use { w ->
            w.write("Qefto ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n")
            w.write("Exported ${LocalDateTime.now().format(stamp)}\n\n===== Qefto =====\n")
            if (folder != null) synchronized(lock) { for (name in listOf(OLD, FILE)) File(folder, name).takeIf { it.isFile }?.let { w.write(it.readText()) } }
            // beta26: the frame-time numbers that used to be You → Smoothness.
            w.write("\n===== Smoothness (frame times per section) =====\n")
            // 2.1.0 (N-341): the effect level these frames were drawn at.
            runCatching { w.write("Effects: ${EffectQuality.describe()}\n") }
            runCatching { FrameStats.summaries().forEach { w.write(it.text() + "\n") } }
            // N-365: and what Qefto holds in memory as it's shared.
            runCatching { w.write("\n===== Memory =====\n${MemoryLog.describe(context)}\n") }
            w.write("\n===== Telegram library (warnings) =====\n")
            folder?.let { File(it, TDLIB_FILE) }?.takeIf { it.isFile }?.let { w.write(it.readText().takeLast(1_000_000)) }
            w.write("\n===== Android (this process) =====\n")
            runCatching {
                val logcat = ProcessBuilder("logcat", "-d", "-v", "threadtime", "--pid=${Process.myPid()}", "-t", "5000").redirectErrorStream(true).start()
                logcat.inputStream.bufferedReader().use { r -> r.copyTo(w) }
                logcat.waitFor()
            }.onFailure { w.write("(Android's log couldn't be read: ${it.javaClass.simpleName})\n") }
        }
        return out
    }
}
