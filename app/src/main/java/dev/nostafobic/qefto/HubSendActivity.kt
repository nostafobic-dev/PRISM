package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.told
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.format.Formatter
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ErrorNote
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoFx
import dev.nostafobic.qefto.design.rememberQeftoFx
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * beta91 (owner: "Send from any app"): QEFTO in Android's share sheet for files (any kind, one or many) and text. It
 * sends them to devices in the hub this phone runs or joined, like Share › Send: choose who, then Send. The files are
 * copied into QEFTO first (the app that shared them only lends them while this sheet is open) and the copies are deleted
 * once they're sent, or cleared. A text or link goes on the hub's shared clipboard.
 */
class HubSendActivity : ComponentActivity() {
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) dev.nostafobic.qefto.design.TapOrigin.down(ev.rawX, ev.rawY)
        return super.dispatchTouchEvent(ev)
    }

    /** One shared file: where it is and what it's called. */
    internal data class Shared(val uri: Uri, val name: String, val size: Long, val mime: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (PrivacyPolicy.askFirst(this)) return
        Sharing.attach(applicationContext)
        val files = shared(intent)
        val text = if (files.isEmpty()) intent?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty() else ""
        if (files.isEmpty() && text.isEmpty()) {
            Toast.makeText(this, tr("Nothing to send."), Toast.LENGTH_SHORT).show(); finish(); return
        }
        window.setLayout((resources.displayMetrics.widthPixels * .94).toInt().coerceAtMost((480 * resources.displayMetrics.density).toInt()),
            WindowManager.LayoutParams.WRAP_CONTENT)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = 56 }
            window.setDimAmount(.25f)
        } else window.setDimAmount(.55f)
        setFinishOnTouchOutside(true)
        val store = GrabStore.get(this)
        setContent { QuickLockGate {
            val prefs by store.settings.collectAsState()
            val fx = rememberQeftoFx()
            val sent = dev.nostafobic.qefto.design.rememberSentFx(tr("Sent"))
            QeftoTheme(glass = GlassStyle(prefs.glassIntensity), look = dev.nostafobic.qefto.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) {
                Column(
                    Modifier.fillMaxWidth().glass(RoundedCornerShape(QeftoRadius.sheet), GlassStyle.Tinted).qeftoFx(fx, RoundedCornerShape(QeftoRadius.sheet)).padding(QeftoSpace.xl),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.m),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s + 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        QeftoLogo(Modifier.size(34.dp))
                        QeftoText(tr("Send with Qefto Hub"), Modifier.weight(1f), style = Qefto.type.title)
                        GlassIconButton(R.drawable.ic_close, tr("Dismiss"), ::finish, tint = QeftoColors.Muted)
                    }
                    // N-354: a text the hub has taken shows the sweep and "Sent" on its button, then the sheet closes
                    // (Back or a tap outside still close it at once); files only start sending, so it closes now.
                    SendSheet(files, text, sent, onDone = { message, shown ->
                        runOnUiThread {
                            Toast.makeText(this@HubSendActivity, message, Toast.LENGTH_SHORT).show()
                            if (shown) window.decorView.postDelayed({ if (!isFinishing) finish() }, dev.nostafobic.qefto.design.SENT_SHEET_MS) else finish()
                        }
                    }, onFailed = { runOnUiThread { fx.failure() } }, openApp = {
                            startActivity(Intent(this@HubSendActivity, QeftoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            finish()
                        })
                }
            }
        } }
    }

    @androidx.compose.runtime.Composable
    private fun SendSheet(files: List<Shared>, text: String, sent: dev.nostafobic.qefto.design.SentFx, onDone: (String, Boolean) -> Unit,
        onFailed: () -> Unit, openApp: () -> Unit) {
        val room by Sharing.room.collectAsState()
        val here by Sharing.devices.collectAsState()
        val devices = here.inOrder()
        val scope = rememberCoroutineScope()
        var chosen by remember { mutableStateOf(emptyList<String>()) }
        var copying by remember { mutableStateOf<Float?>(null) }
        var error by remember { mutableStateOf("") }
        val total = files.sumOf { it.size.coerceAtLeast(0) }
        QeftoText(when {
            files.isEmpty() -> text
            files.size == 1 -> files.first().name
            else -> tr("{} files", files.size)
        }, style = Qefto.type.callout, color = QeftoColors.Muted, maxLines = 3)
        if (files.isNotEmpty() && total > 0) Note(Formatter.formatShortFileSize(this, total))
        if (room == null) {
            Note(tr("Connect first: start this phone's hub, or join the hub on another phone, in Qefto › Hub. Then share again."))
            GlassButton(tr("Open Qefto"), openApp, Modifier.fillMaxWidth(), icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
            return
        }
        if (files.isEmpty()) {
            // A text or link: on the hub's clipboard, for every device.
            NoteUnder(error) { Note(tr("It goes on the hub's shared clipboard, for every connected device.")) }
            GlassButton(tr("Send to devices"), {
                scope.launch {
                    runCatching { Sharing.postText(text) }.onSuccess { sent.sent(); onDone(tr("Shared with your devices."), true) }
                        .onFailure { e -> error = told(userError(e)); onFailed() }
                }
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_clipboard, kind = ButtonKind.Primary, sent = sent)
            return
        }
        if (devices.isEmpty()) {
            Note(tr("Nobody else is in the hub yet. Pair a device in Qefto › Hub; it shows here once it's connected."))
            return
        }
        val everyone = chosen.isEmpty() || devices.size == 1
        QeftoText(tr("Send to"), style = Qefto.type.label)
        NoteUnder(error) {
            Unfold(copying != null, above = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                    if (devices.size > 1) GlassChoiceChip(tr("Everyone · {}", devices.size), everyone, { chosen = emptyList() })
                    devices.forEach { device ->
                        val on = !everyone && device.id in chosen || devices.size == 1
                        GlassChoiceChip(senderName(device.id, device.name), on, { if (devices.size > 1) chosen = if (device.id in chosen) chosen - device.id else chosen + device.id })
                    }
                }
            }) { GlassProgress(copying ?: 1f); Note(tr("Getting the files ready…")) }
        }
        GlassButton(if (files.size == 1) tr("Send") else tr("Send {} files", files.size), {
            if (copying != null) return@GlassButton
            val to = if (everyone) devices else devices.filter { it.id in chosen }
            scope.launch {
                copying = 0f
                val ready = runCatching { copyIn(files) { copying = it } }
                copying = null
                ready.onSuccess { picked ->
                    Sharing.send(picked, to)
                    onDone(if (to.size == 1) tr("Sending to {}. Follow it in Qefto › Share.", senderName(to.first().id, to.first().name))
                        else tr("Sending to {} devices. Follow it in Qefto › Share.", to.size), false)
                }.onFailure { e -> error = told(userError(e)); onFailed() }
            }
        }, Modifier.fillMaxWidth(), icon = R.drawable.ic_share, kind = ButtonKind.Primary, enabled = copying == null)
    }

    /** Copies the shared files into QEFTO's own space ([ShareFile.temp]: deleted once sent or cleared). */
    private suspend fun copyIn(files: List<Shared>, progress: (Float) -> Unit): List<ShareFile> = withContext(Dispatchers.IO) {
        val folder = SendCopies.folder(cacheDir, SendCopies.SHEET)
        val total = files.sumOf { it.size.coerceAtLeast(0) }.coerceAtLeast(1)
        var copied = 0L
        var shown = -1
        try { files.mapIndexed { index, f ->
            val target = File(folder, "$index-${sanitizeName(f.name)}")
            val input = contentResolver.openInputStream(f.uri) ?: throw java.io.IOException(msg("{} can't be read.", f.name))
            input.use { inp ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val n = inp.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n); copied += n
                        val percent = (copied * 100 / total).toInt()
                        if (percent != shown) { shown = percent; withContext(Dispatchers.Main) { progress((copied.toFloat() / total).coerceIn(0f, 1f)) } }
                        ensureActive()
                    }
                }
            }
            // Each goes on its own; the folder goes with the last one.
            ShareFile(f.name, target.length(), f.mime, temp = true, discard = { target.delete(); if (folder.list()?.isEmpty() != false) SendCopies.drop(folder) }) { target }
        } } catch (e: Throwable) {
            // Stopped (the sheet closed) or failed: nothing half-copied stays behind.
            SendCopies.drop(folder); throw e
        }
    }

    /** The files in a SEND or SEND_MULTIPLE, with their names and sizes. */
    private fun shared(intent: Intent?): List<Shared> {
        intent ?: return emptyList()
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(stream(intent))
            Intent.ACTION_SEND_MULTIPLE -> streams(intent)
            else -> emptyList()
        }
        // Only files another app lends through its own content provider: never a raw file path, nor QEFTO's own files
        // (an app can't use this sheet to send what's private to QEFTO).
        return uris.filter { it.scheme == "content" && it.authority?.startsWith(packageName) == false }.take(MOST).mapNotNull { uri ->
            runCatching {
                var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
                var size = -1L
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getString(0)?.takeIf { it.isNotBlank() }?.let { name = it }
                        if (!c.isNull(1)) size = c.getLong(1)
                    }
                }
                Shared(uri, sanitizeName(name), size, contentResolver.getType(uri) ?: GrabFiles.mimeType(name))
            }.getOrNull()
        }
    }

    @Suppress("DEPRECATION")
    private fun stream(intent: Intent): Uri? =
        if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else intent.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun streams(intent: Intent): List<Uri> =
        (if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()

    private companion object {
        /** At most this many files in one share (as in Share › Send). */
        const val MOST = 1000
    }
}
