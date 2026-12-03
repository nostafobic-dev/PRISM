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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.CancellationException

/** Progress and outcome of the current (or last) Tools job. */
data class ToolState(
    val running: Boolean = false,
    val label: String = "",
    val input: String = "",
    val percent: Float = 0f,
    val result: ConvertResult = ConvertResult.Waiting,
    val message: String = "",
    val output: String = "",
    val outputName: String = "",
)

/** Runs one Tools job in the foreground so it survives leaving the app; Cancel stops FFmpeg at once. */
class ToolService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    @Volatile private var job: Job? = null
    @Volatile private var jobId = ""
    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(text: String, percent: Int = -1): Notification {
        val cancel = PendingIntent.getService(this, 781, Intent(this, ToolService::class.java).setAction(CANCEL), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 782, Intent(this, MainActivity::class.java).putExtra("tools", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_video).setContentTitle("PRISM tools")
            .setContentText(text).setOnlyAlertOnce(true).setOngoing(true).setContentIntent(open)
            .apply { if (percent >= 0) setProgress(100, percent, false) }
            .addAction(Notification.Action.Builder(null, "Cancel", cancel).build()).build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Media tools", NotificationManager.IMPORTANCE_LOW))
        startForeground(NOTIFICATION, notification(if (state.value.running) state.value.label else "Preparing"))
        if (intent?.action == CANCEL) { stopJob(); return START_NOT_STICKY }
        if (state.value.running) return START_NOT_STICKY
        val input = intent?.let { IntentCompat.getParcelableExtra(it, "input", Uri::class.java) }
        val extra = intent?.let { IntentCompat.getParcelableExtra(it, "extra", Uri::class.java) }
        val spec = intent?.getStringExtra("spec")?.let { runCatching { ToolSpec.read(JSONObject(it)) }.getOrNull() }
        val label = intent?.getStringExtra("label").orEmpty()
        if (input == null || spec == null) { finish(); return START_NOT_STICKY }
        val name = GrabFiles.fileName(this, input)
        state.value = ToolState(true, label, name, result = ConvertResult.Converting)
        val id = UUID.randomUUID().toString().also { jobId = it }
        job = scope.launch {
            val settings = GrabStore.get(this@ToolService).settings.value
            var shown = -1
            try {
                val saved = MediaEngine.runTool(this@ToolService, input, spec, extra, id, onProgress = { p ->
                    state.value = state.value.copy(percent = p)
                    val percent = (p * 100).toInt()
                    if (percent != shown && percent % 2 == 0) { shown = percent; manager.notify(NOTIFICATION, notification("$label · $percent%", percent)) }
                }) { output, outName -> GrabFiles.publish(this@ToolService, output, destination(settings.destination, outName), outName) }
                state.value = state.value.copy(running = false, percent = 1f, result = ConvertResult.Done,
                    message = destination(settings.destination, saved.name).display, output = saved.uri.toString(), outputName = saved.name)
            } catch (_: CancellationException) {
                state.value = state.value.copy(running = false, result = ConvertResult.Cancelled, message = "Cancelled")
            } catch (e: Exception) {
                state.value = state.value.copy(running = false, result = ConvertResult.Failed, message = userError(e))
            } finally {
                if (state.value.running) state.value = state.value.copy(running = false, result = ConvertResult.Cancelled)
                finish()
            }
        }
        return START_NOT_STICKY
    }

    private fun stopJob() {
        job?.cancel()
        jobId.takeIf { it.isNotEmpty() }?.let(MediaEngine::cancel)
        if (state.value.running) state.value = state.value.copy(running = false, result = ConvertResult.Cancelled, message = "Cancelled")
        finish()
    }

    private fun finish() { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }

    override fun onTimeout(startId: Int, fgsType: Int) = stopJob()

    override fun onDestroy() {
        job?.cancel()
        jobId.takeIf { it.isNotEmpty() }?.let(MediaEngine::cancel)
        if (state.value.running) state.value = state.value.copy(running = false, result = ConvertResult.Cancelled)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "prism_tools"
        private const val NOTIFICATION = 783
        private const val CANCEL = "prism.tools.CANCEL"
        private val state = MutableStateFlow(ToolState())
        val status: StateFlow<ToolState> = state.asStateFlow()

        /** Where a tool's output goes: images and subtitles get their own folders. */
        fun destination(base: Destination, name: String): Destination = when (name.substringAfterLast('.').lowercase()) {
            "jpg", "jpeg", "png", "gif" -> base.copy(section = "Images")
            "srt", "vtt", "ass" -> base.copy(section = "Subtitles")
            in audioFormats, "mka", "ogg" -> base.forMedia(true)
            else -> base.forMedia(false)
        }

        fun start(context: Context, input: Uri, spec: ToolSpec, label: String, extra: Uri? = null) {
            val intent = Intent(context, ToolService::class.java).putExtra("input", input).putExtra("spec", spec.json().toString())
                .putExtra("label", label).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (extra != null) intent.putExtra("extra", extra)
            intent.clipData = ClipData.newRawUri("input", input).apply { if (extra != null) addItem(ClipData.Item(extra)) }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) = ContextCompat.startForegroundService(context, Intent(context, ToolService::class.java).setAction(CANCEL))

        fun clear() { if (!state.value.running) state.value = ToolState() }
    }
}
