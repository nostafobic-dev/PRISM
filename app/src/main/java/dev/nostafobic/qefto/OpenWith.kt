package dev.nostafobic.qefto

import android.content.Intent
import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.awaitReady
import dev.nostafobic.qefto.cloud.resume
import dev.nostafobic.qefto.cloud.uploadFiles
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassSelect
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
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * beta97 (owner: "when I try to open a video from another app, all my phone's video player apps show, QEFTO doesn't
 * (same with image viewer). If I want to upload a file from another app, there is no QEFTO Cloud upload option"; chose
 * videos, pictures and audio).
 */

/**
 * "Open with QEFTO" for videos, songs and pictures another app hands over (Android's VIEW). Only what an app lends
 * through its own content provider is taken. Videos and songs go to QEFTO's player (the loan passed on with them);
 * a picture shows in QEFTO's picture viewer here, and closing it leaves.
 */
class OpenWithActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data?.takeIf { intent?.action == Intent.ACTION_VIEW && it.scheme == "content" }
        if (uri == null) { finish(); return }
        val name = OpenWith.name(this, uri)
        val type = (intent.type ?: runCatching { contentResolver.getType(uri) }.getOrNull() ?: GrabFiles.mimeType(name)).lowercase()
        when {
            type.startsWith("video/") || type.startsWith("audio/") -> {
                PlayerActivity.open(this, listOf(uri), listOf(name))
                finish()
            }
            type.startsWith("image/") -> showPicture(uri, name)
            else -> { Toast.makeText(this, tr("Qefto can't open this kind of file."), Toast.LENGTH_SHORT).show(); finish() }
        }
    }

    private fun showPicture(uri: Uri, name: String) {
        val store = GrabStore.get(this)
        setContent {
            val prefs by store.settings.collectAsState()
            val viewer = remember { ImageViewerState() }
            QeftoTheme(look = dev.nostafobic.qefto.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) {
                LaunchedEffect(Unit) {
                    viewer.show(listOf(ViewerItem(uri.toString(), name, System.currentTimeMillis(),
                        load = { max -> withContext(Dispatchers.IO) { OpenWith.decode(this@OpenWithActivity, uri, max) } },
                        share = { runCatching { GrabFiles.open(this@OpenWithActivity, uri, name, share = true) } },
                        // 2.2.1: a file this phone received; one that another app opened here has just come from there.
                        openElsewhere = if (intent.getBooleanExtra(RECEIVED, false)) ({ openElsewhere(this@OpenWithActivity, uri, name) }) else null)), 0, { null })
                }
                // Closing the viewer closes this screen.
                var seen by remember { mutableStateOf(false) }
                LaunchedEffect(viewer.open) { if (viewer.open) seen = true else if (seen) finish() }
                ImageViewer(viewer)
            }
        }
    }

    companion object {
        /** From Open on Qefto's own notification for a received file ([OpenActivity]). */
        internal const val RECEIVED = "received"
    }
}

/**
 * "Upload to QEFTO Cloud" in Android's share sheet, for any files: pick a cloud folder (the last one used comes first)
 * and Upload. The files are copied into QEFTO first (the sharing app only lends them while this sheet is open), so the
 * upload carries on after the sheet closes, and after QEFTO is closed (N-231); each copy goes once it's in the cloud.
 */
class CloudShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (PrivacyPolicy.askFirst(this)) return
        val files = OpenWith.shared(this, intent)
        if (files.isEmpty()) { Toast.makeText(this, tr("Nothing to upload: Upload to Qefto Cloud takes files."), Toast.LENGTH_SHORT).show(); finish(); return }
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
            QeftoTheme(look = dev.nostafobic.qefto.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) {
                Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(QeftoRadius.sheet), GlassStyle.Tinted).padding(QeftoSpace.xl),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s + 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        QeftoLogo(Modifier.size(34.dp))
                        QeftoText(tr("Upload to Qefto Cloud"), Modifier.weight(1f), style = Qefto.type.title)
                        GlassIconButton(R.drawable.ic_close, tr("Dismiss"), ::finish, tint = QeftoColors.Muted)
                    }
                    UploadSheet(files)
                }
            }
        } }
    }

    @Composable
    private fun UploadSheet(files: List<OpenWith.Shared>) {
        // rc34 (N-308 Part C): the account on screen, with its chip to pick another.
        var accountId by remember { mutableStateOf(dev.nostafobic.qefto.cloud.CloudAccounts.shownId(this)) }
        val cloud = remember(accountId) { Cloud.of(this, accountId) }
        val phase by cloud.phase.collectAsState()
        val version by cloud.version.collectAsState()
        val scope = rememberCoroutineScope()
        val prefs = remember { getSharedPreferences("qefto.cloud.share", MODE_PRIVATE) }
        // The last folder used, per account (the first account keeps its old name).
        val folderKey = dev.nostafobic.qefto.cloud.AccountPlace(accountId).name("folder")
        var opening by remember(accountId) { mutableStateOf(true) }
        var copying by remember { mutableStateOf<Float?>(null) }
        var error by remember { mutableStateOf("") }
        LaunchedEffect(cloud) { cloud.resume(); cloud.awaitReady(20_000); opening = false }
        QeftoText(if (files.size == 1) files.first().name else tr("{} files", files.size), style = Qefto.type.callout, color = QeftoColors.Muted, maxLines = 3)
        files.sumOf { it.size.coerceAtLeast(0) }.takeIf { it > 0 }?.let { Note(num(Formatter.formatShortFileSize(this, it))) }
        ShareAccount(accountId) { accountId = it }
        val index = cloud.engine?.index
        // 373: opening, the cloud's folders and what to do without one fade into each other as the sheet glides to the new height.
        ViewSwitch(if (phase is CloudPhase.Ready && index != null) 2 else if (opening) 1 else 0, label = "Your cloud") { step ->
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        if (step < 2 || index == null) {
            if (step > 0) { Note(tr("Opening your cloud…")); GlassProgress(null) }
            else {
                Note(tr("Your cloud isn't open on this phone. Sign in or unlock it on Qefto's Cloud side, then share again."))
                GlassButton(tr("Open Qefto"), {
                    startActivity(Intent(this@CloudShareActivity, QeftoActivity::class.java).putExtra("cloud", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish()
                }, Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud, kind = ButtonKind.Primary)
            }
            return@Column
        }
        // Every folder by its path; the top of the cloud first. The last one used is chosen.
        val folders = remember(version, index) {
            listOf(CloudIndex.ROOT to tr("Top of your cloud")) + index.all().filter { it.folder }
                .map { it.id to index.path(it.id).joinToString(" / ") { n -> n.name } }.sortedBy { it.second.lowercase() }
        }
        var folder by remember(accountId) { mutableStateOf(prefs.getString(folderKey, null)?.takeIf { id -> folders.any { it.first == id } } ?: CloudIndex.ROOT) }
        NoteUnder(error) {
            Unfold(copying != null, above = {
                GlassSelect(tr("Into"), folder, folders, { folder = it; prefs.edit().putString(folderKey, it).apply() }, Modifier.fillMaxWidth())
            }) { GlassProgress(copying ?: 1f); Note(tr("Getting the files ready…")) }
        }
        GlassButton(if (files.size == 1) tr("Upload") else tr("Upload {} files", files.size), {
            if (copying != null) return@GlassButton
            scope.launch {
                copying = 0f
                val ready = runCatching { OpenWith.copyIn(this@CloudShareActivity, files) { copying = it } }
                copying = null
                ready.onSuccess { copies ->
                    cloud.uploadFiles(copies, folder) { f, _ -> f.delete() }
                    val where = folders.firstOrNull { it.first == folder && folder != CloudIndex.ROOT }?.second
                    Toast.makeText(this@CloudShareActivity, if (where == null) tr("Uploading to your cloud. Follow it in Qefto › Cloud › Backup.") else tr("Uploading to {}. Follow it in Qefto › Cloud › Backup.", where), Toast.LENGTH_SHORT).show()
                    finish()
                }.onFailure { e -> error = told(userError(e)) }
            }
        }, Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud_upload, kind = ButtonKind.Primary, enabled = copying == null)
        }
        }
    }
}

/**
 * rc34 (N-308 Part C): the share sheet's account, with two or more accounts: its chip (photo in its colour) and name;
 * a tap on the chip picks another ([pick]).
 */
@Composable
internal fun ShareAccount(accountId: String, pick: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val accounts = rememberAccounts()
    if (accounts.size < 2) return
    val profile by remember(accountId) { Cloud.of(context, accountId) }.profile.collectAsState()
    var picking by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
        AccountChipOf(accountId, tr("Uploading to {}. Choose the account", profile?.at() ?: tr("this account")), { picking = true })
        Column(Modifier.weight(1f)) {
            QeftoText(profile?.name?.ifBlank { null } ?: tr("Telegram account"), style = Qefto.type.headline, maxLines = 1)
            Note(profile?.at()?.let { tr("Uploads to {}'s cloud", it) } ?: tr("Not signed in"))
        }
    }
    if (picking) AccountPickSheet(tr("Upload to"), accountId, tr("Each account has its own cloud. The files go to the one you pick."), dismiss = { picking = false }, pick = pick)
}

/** What the two screens above share. */
internal object OpenWith {
    data class Shared(val uri: Uri, val name: String, val size: Long)

    fun name(context: android.content.Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"

    /** A picture another app lent, at most [maxPx] on its longer side. */
    fun decode(context: android.content.Context, uri: Uri, maxPx: Int): Bitmap? = runCatching {
        android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val w = info.size.width; val h = info.size.height
            val scale = minOf(1f, maxPx.toFloat() / maxOf(w, h))
            if (scale < 1f) decoder.setTargetSize(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()))
            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()

    /** The files in a SEND or SEND_MULTIPLE: only what another app lends through its own content provider. */
    fun shared(context: android.content.Context, intent: Intent?): List<Shared> {
        intent ?: return emptyList()
        @Suppress("DEPRECATION")
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else intent.getParcelableExtra(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> (if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()
            else -> emptyList()
        }
        return uris.filter { it.scheme == "content" && it.authority?.startsWith(context.packageName) == false }.take(1000).mapNotNull { uri ->
            runCatching {
                var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
                var size = -1L
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getString(0)?.takeIf { it.isNotBlank() }?.let { name = it }
                        if (!c.isNull(1)) size = c.getLong(1)
                    }
                }
                Shared(uri, sanitizeName(name), size)
            }.getOrNull()
        }
    }

    /** Copies [files] into QEFTO's own storage (kept until uploaded, so an upload can carry on after QEFTO closes). */
    suspend fun copyIn(context: android.content.Context, files: List<Shared>, progress: (Float) -> Unit): List<File> = withContext(Dispatchers.IO) {
        val folder = File(context.filesDir, "share-cloud/${System.currentTimeMillis()}").apply { mkdirs() }
        val total = files.sumOf { it.size.coerceAtLeast(0) }.coerceAtLeast(1)
        var copied = 0L
        var shown = -1
        try {
            files.mapIndexed { index, f ->
                // The cloud keeps the file's own name; the index only keeps two same-named files apart here.
                val target = File(File(folder, "$index").apply { mkdirs() }, f.name)
                val input = context.contentResolver.openInputStream(f.uri) ?: throw java.io.IOException(msg("{} can't be read.", f.name))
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
                target
            }
        } catch (e: Throwable) { folder.deleteRecursively(); throw e }
    }
}
