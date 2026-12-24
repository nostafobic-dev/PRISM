package dev.nostafobic.qefto

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.ErrorNote
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoFx
import dev.nostafobic.qefto.design.rememberQeftoFx
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr

val videoFormats = listOf("mp4", "mkv")
val audioFormats = listOf("mp3", "m4a", "opus", "flac", "wav")
val lossyAudio = setOf("mp3", "m4a", "opus")
val heights = listOf(0, 2160, 1440, 1080, 720, 480, 360)
val bitrates = listOf("", "320", "256", "192", "128")

/** Share-sheet quick download: a floating glass sheet over the app the link came from, which stays blurred behind it. */
class ShareActivity : ComponentActivity() {
    /** beta89: where each touch lands, so a dialog or menu it opens grows from there ([dev.nostafobic.qefto.design.TapOrigin]). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) dev.nostafobic.qefto.design.TapOrigin.down(ev.rawX, ev.rawY)
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = intent?.takeIf { it.action == Intent.ACTION_SEND && it.type == "text/plain" }
            ?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        val url = normalizedLink(shared)
        if (url == null) {
            Toast.makeText(this, tr("Share a video or audio link with Qefto."), Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (PrivacyPolicy.askFirst(this, url)) return
        window.setLayout((resources.displayMetrics.widthPixels * .94).toInt().coerceAtMost((480 * resources.displayMetrics.density).toInt()),
            WindowManager.LayoutParams.WRAP_CONTENT)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = 56 }
            window.setDimAmount(.25f)
        } else window.setDimAmount(.55f)
        setFinishOnTouchOutside(true)
        val store = GrabStore.get(this)
        setContent {
            val prefs by store.settings.collectAsState()
            var audio by rememberSaveable { mutableStateOf(false) }
            var error by remember { mutableStateOf("") }
            val fx = rememberQeftoFx()
            val queued = dev.nostafobic.qefto.design.rememberSentFx(tr("Queued"))
            QeftoTheme(glass = GlassStyle(prefs.glassIntensity), look = dev.nostafobic.qefto.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) {
                Column(
                    Modifier.fillMaxWidth().glass(RoundedCornerShape(QeftoRadius.sheet), GlassStyle.Tinted).qeftoFx(fx, RoundedCornerShape(QeftoRadius.sheet)).padding(QeftoSpace.xl),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.m),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s + 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        QeftoLogo(Modifier.size(34.dp))
                        QeftoText(tr("Quick download"), Modifier.weight(1f), style = Qefto.type.title)
                        GlassIconButton(R.drawable.ic_close, tr("Dismiss"), ::finish, tint = QeftoColors.Muted)
                    }
                    QeftoText(url, style = Qefto.type.callout, color = QeftoColors.Muted, maxLines = 2)
                    GlassSegmented(listOf(false to tr("Video"), true to tr("Audio")), audio, { audio = it }, Modifier.fillMaxWidth())
                    val format = if (audio) prefs.audioFormat else prefs.videoFormat
                    val destination = prefs.destination.forMedia(audio)
                    NoteUnder(told(error)) { Note("${format.uppercase()} · ${destination.display}") }
                    GlassButton(tr("Add to queue"), {
                        val title = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString()?.take(180)?.takeIf { it.isNotBlank() }
                        val plan = DownloadPlan(url, title ?: "", "", audio, format, prefs.videoHeight, prefs.audioBitrate, "",
                            emptyList(), destination)
                        val job = store.enqueue(plan)
                        runCatching { DownloadService.start(this@ShareActivity) }.onSuccess {
                            // N-354: the sweep and "Queued" on the button, then the sheet closes (Back or a tap outside: at once).
                            queued.sent()
                            Toast.makeText(this@ShareActivity, tr("Queued in Qefto"), Toast.LENGTH_SHORT).show()
                            window.decorView.postDelayed({ if (!isFinishing) finish() }, dev.nostafobic.qefto.design.SENT_SHEET_MS)
                        }.onFailure { e ->
                            error = userError(e); fx.failure()
                            store.update(job.id) { it.copy(state = JobState.FAILED, status = error) }
                        }
                    }, Modifier.fillMaxWidth(), icon = R.drawable.ic_download, kind = ButtonKind.Primary, sent = queued)
                }
            }
        }
    }
}
