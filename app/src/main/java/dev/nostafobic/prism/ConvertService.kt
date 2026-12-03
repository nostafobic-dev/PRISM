package dev.nostafobic.prism

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.CancellationException

enum class ConvertResult { Waiting, Converting, Done, Failed, Cancelled }

data class ConvertItem(
    val name: String,
    val percent: Float = 0f,
    val result: ConvertResult = ConvertResult.Waiting,
    val message: String = "",
    val output: String = "",
    val outputName: String = "",
)

/** Every file in the batch keeps its own outcome; one failure never hides the others (F-04 §4.10). */
data class ConvertState(
    val running: Boolean = false,
    val format: String = "",
    val items: List<ConvertItem> = emptyList(),
) {
    val done get() = items.count { it.result == ConvertResult.Done }
    val failed get() = items.count { it.result == ConvertResult.Failed }
    val summary: String get() = when {
        items.isEmpty() -> ""
        running -> "Converting ${items.indexOfFirst { it.result == ConvertResult.Converting }.coerceAtLeast(0) + 1} of ${items.size}"
        items.any { it.result == ConvertResult.Cancelled } -> "Cancelled · $done of ${items.size} converted"
        failed > 0 -> "$done of ${items.size} converted · $failed failed"
        else -> "$done converted"
    }

    fun update(index: Int, change: (ConvertItem) -> ConvertItem) =
        copy(items = items.mapIndexed { i, item -> if (i == index) change(item) else item })

    /** Ends the batch: anything not finished becomes Cancelled. Idempotent. */
    fun stopped() = copy(running = false, items = items.map {
        if (it.result in setOf(ConvertResult.Waiting, ConvertResult.Converting)) it.copy(result = ConvertResult.Cancelled) else it
    })
}

class ConvertService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    @Volatile private var batch: Job? = null
    @Volatile private var jobId = ""
    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(text: String, percent: Int = -1): Notification {
        val cancel = PendingIntent.getService(this, 779, Intent(this, ConvertService::class.java).setAction(CANCEL),
            PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 780, Intent(this, MainActivity::class.java).putExtra("convert", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_video)
            .setContentTitle("PRISM converter").setContentText(text).setOnlyAlertOnce(true).setOngoing(true)
            .setContentIntent(open)
            .apply { if (percent >= 0) setProgress(100, percent, false) }
            .addAction(Notification.Action.Builder(null, "Cancel", cancel).build()).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Media conversion", NotificationManager.IMPORTANCE_LOW))
        // Always enter the foreground first, even when busy or cancelling (F-04 §4.12).
        startForeground(NOTIFICATION, notification(if (state.value.running) state.value.summary else "Preparing local media"))
        if (intent?.action == CANCEL) { cancelBatch(); return START_NOT_STICKY }
        if (state.value.running) return START_NOT_STICKY
        val items = intent?.let { IntentCompat.getParcelableArrayListExtra(it, "files", Uri::class.java) }.orEmpty()
        val format = intent?.getStringExtra("format").orEmpty()
        if (items.isEmpty()) { finish(); return START_NOT_STICKY }
        state.value = ConvertState(true, format, items.map { ConvertItem(GrabFiles.fileName(this, it)) })
        batch = scope.launch {
            val settings = GrabStore.get(this@ConvertService).settings.value
            val destination = settings.destination.forMedia(format in audioFormats)
            try {
                items.forEachIndexed { index, uri ->
                    ensureActive()
                    val id = UUID.randomUUID().toString().also { jobId = it }
                    state.value = state.value.update(index) { it.copy(result = ConvertResult.Converting) }
                    var shown = -1
                    try {
                        val saved = MediaEngine.convert(this@ConvertService, uri, format, settings, id, onProgress = { p ->
                            val percent = (p * 100).toInt()
                            state.value = state.value.update(index) { it.copy(percent = p) }
                            if (percent != shown && percent % 2 == 0) {
                                shown = percent
                                manager.notify(NOTIFICATION, notification("${state.value.summary} · $percent%", percent))
                            }
                        }) { output, name -> GrabFiles.publish(this@ConvertService, output, destination, name) }
                        state.value = state.value.update(index) {
                            it.copy(percent = 1f, result = ConvertResult.Done, message = destination.display,
                                output = saved.uri.toString(), outputName = saved.name)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (!isActiveBatch()) throw CancellationException()
                        state.value = state.value.update(index) { it.copy(result = ConvertResult.Failed, message = userError(e)) }
                    } finally {
                        releasePermission(uri)
                    }
                }
            } catch (_: CancellationException) {
            } finally {
                state.value = state.value.stopped()
                finish()
            }
        }
        return START_NOT_STICKY
    }

    private fun isActiveBatch() = batch?.isActive == true

    private fun releasePermission(uri: Uri) {
        runCatching { contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private fun cancelBatch() {
        batch?.cancel()
        jobId.takeIf { it.isNotEmpty() }?.let(MediaEngine::cancel)
        state.value = state.value.stopped()
        finish()
    }

    private fun finish() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Android's foreground-service time limit: stop FFmpeg and clear the busy state (F-04 §4.5, §4.6). */
    override fun onTimeout(startId: Int, fgsType: Int) = cancelBatch()

    override fun onDestroy() {
        batch?.cancel()
        jobId.takeIf { it.isNotEmpty() }?.let(MediaEngine::cancel)
        state.value = state.value.stopped()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "prism_convert"
        private const val NOTIFICATION = 778
        private const val CANCEL = "prism.convert.CANCEL"
        private val state = MutableStateFlow(ConvertState())
        val status: StateFlow<ConvertState> = state.asStateFlow()

        fun start(context: Context, files: List<Uri>, format: String) {
            require(files.isNotEmpty()) { "Choose at least one file." }
            val intent = Intent(context, ConvertService::class.java)
                .putParcelableArrayListExtra("files", ArrayList(files)).putExtra("format", format)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // Carry the read grants with the intent so late files in a long batch stay readable (F-04 §4.11).
            intent.clipData = ClipData.newRawUri("files", files.first()).apply { files.drop(1).forEach { addItem(ClipData.Item(it)) } }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ConvertService::class.java).setAction(CANCEL))
        }

        /** Clears finished results from the screen. */
        fun clear() { if (!state.value.running) state.value = ConvertState() }
    }
}
