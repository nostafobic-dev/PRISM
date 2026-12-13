package dev.nostafobic.prism.cloud

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.nostafobic.prism.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Automatic camera-roll backup to PRISM Cloud (decision N-34). New photos and videos are uploaded into
 * "Camera roll / YYYY-MM" in the main cloud, encrypted unless the user chose otherwise. Each item is remembered by
 * its name, size and capture time (inside the encrypted log), so nothing is uploaded twice, even from another phone.
 */
object CameraBackup {
    enum class Scope(val label: String) { Camera("Camera only"), CameraAndScreenshots("Camera and screenshots"), Everything("All photos and videos") }

    data class Settings(
        val on: Boolean = false, val photos: Boolean = true, val videos: Boolean = true,
        val wifiOnly: Boolean = true, val charging: Boolean = false, val scope: Scope = Scope.Camera, val encrypt: Boolean = true,
        /** Folders on the phone backed up as they are, with their subfolders (N-41). Needs All files access. */
        val folders: List<String> = emptyList(),
    ) {
        val active get() = on || folders.isNotEmpty()
    }

    data class Status(val lastRun: Long = 0, val uploaded: Int = 0, val waiting: Int = -1, val message: String = "", val running: Boolean = false)

    /** One photo or video on the phone. */
    data class Item(val uri: Uri, val key: String, val name: String, val size: Long, val mime: String, val taken: Long, val path: String, val video: Boolean)

    private val statusState = MutableStateFlow(Status())
    val status: StateFlow<Status> = statusState.asStateFlow()

    const val FOLDER = "Camera roll"
    /** Where folder backups went before beta43; only looked for to move them out (see [flattenOldFolderBackups]). */
    const val FOLDERS = "Folder backups"
    private const val PERIODIC = "prism-camera-periodic"
    private const val TRIGGER = "prism-camera-trigger"
    private const val NOW = "prism-camera-now"
    private const val TAG = "prism-backup"

    private fun prefs(context: Context) = context.getSharedPreferences("prism.camera", Context.MODE_PRIVATE)

    fun settings(context: Context): Settings = prefs(context).run {
        Settings(getBoolean("on", false), getBoolean("photos", true), getBoolean("videos", true), getBoolean("wifi", true),
            getBoolean("charging", false), runCatching { Scope.valueOf(getString("scope", null) ?: "") }.getOrDefault(Scope.Camera), getBoolean("encrypt", true),
            getStringSet("folders", emptySet()).orEmpty().sorted())
    }

    fun save(context: Context, settings: Settings) {
        prefs(context).edit().putBoolean("on", settings.on).putBoolean("photos", settings.photos).putBoolean("videos", settings.videos)
            .putBoolean("wifi", settings.wifiOnly).putBoolean("charging", settings.charging).putString("scope", settings.scope.name)
            .putBoolean("encrypt", settings.encrypt).putStringSet("folders", settings.folders.toSet()).apply()
        schedule(context)
    }

    /**
     * beta25: folder backup replaces the camera-roll backup (owner: "it does the job anyway"). A camera-roll backup
     * that was on becomes a backup of the Camera folder, once; what's already in "Camera roll" stays there.
     */
    fun migrate(context: Context) {
        val p = prefs(context)
        if (p.getBoolean("migrated25", false)) return
        val now = settings(context)
        if (now.on) {
            val camera = File(dev.nostafobic.prism.files.PhoneFiles.root, "DCIM/Camera").takeIf { it.isDirectory }?.path
            save(context, now.copy(on = false, folders = (now.folders + listOfNotNull(camera)).distinct()))
        }
        p.edit().putBoolean("migrated25", true).apply()
    }

    /** Folders worth suggesting, like Google Photos' device folders: the ones this phone has. */
    fun suggestions(): List<File> {
        val root = dev.nostafobic.prism.files.PhoneFiles.root
        return listOf("DCIM/Camera", "Pictures/Screenshots", "DCIM/Screenshots", "Download", "Pictures", "Movies", "Documents", "Music",
            "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images", "Pictures/Telegram")
            .map { File(root, it) }.filter { it.isDirectory }
    }

    fun loadStatus(context: Context) {
        if (statusState.value.lastRun != 0L || statusState.value.running) return
        prefs(context).run { statusState.value = Status(getLong("lastRun", 0), getInt("uploaded", 0), getInt("waiting", -1), getString("message", "") ?: "") }
    }

    private fun report(context: Context, status: Status) {
        if (status.message != statusState.value.message || !status.running)
            dev.nostafobic.prism.PrismLog.i("backup", "${status.message} · uploaded ${status.uploaded} · waiting ${status.waiting}")
        statusState.value = status
        if (!status.running) prefs(context).edit().putLong("lastRun", status.lastRun).putInt("uploaded", status.uploaded)
            .putInt("waiting", status.waiting).putString("message", status.message).apply()
    }

    private fun granted(context: Context, permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Full access to photos and videos. */
    fun fullAccess(context: Context) = if (Build.VERSION.SDK_INT >= 33)
        granted(context, Manifest.permission.READ_MEDIA_IMAGES) || granted(context, Manifest.permission.READ_MEDIA_VIDEO)
    else granted(context, Manifest.permission.READ_EXTERNAL_STORAGE)

    /** Android 14+: the user allowed only some photos. */
    fun partialAccess(context: Context) = Build.VERSION.SDK_INT >= 34 && !fullAccess(context) && granted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    fun hasAccess(context: Context) = fullAccess(context) || partialAccess(context)

    private fun constraints(settings: Settings) = Constraints.Builder()
        .setRequiredNetworkType(if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresCharging(settings.charging)
        .setRequiresBatteryNotLow(true)

    /**
     * How often the automatic check runs when no new file woke it. rc13 (owner: "isn't automatically backing up
     * folders while the option is already on"): every hour, was six, so a file the wake-up missed waits an hour at most.
     */
    internal const val EVERY_HOURS = 1L

    private fun periodic(settings: Settings, delayHours: Long = 0) =
        PeriodicWorkRequestBuilder<CameraBackupWorker>(EVERY_HOURS, TimeUnit.HOURS).setConstraints(constraints(settings).build())
            .setInitialDelay(delayHours, TimeUnit.HOURS).addTag(TAG).build()

    /** A check every [EVERY_HOURS], plus a wake-up whenever new photos, videos or files appear. */
    fun schedule(context: Context) {
        val work = WorkManager.getInstance(context)
        val settings = settings(context)
        if (!settings.active) { stop(context); return }
        work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, periodic(settings))
        armTrigger(context, settings)
    }

    /**
     * rc13: makes sure the automatic check and the wake-up are there while backup is on, whatever dropped them (before
     * rc13, "Stop all" on the cloud notice cancelled both and only changing a setting brought them back). Called when
     * PRISM starts. A pass that is running (it may be what started PRISM) isn't cut off: the wake-up is kept as it is
     * ([ExistingWorkPolicy.KEEP]) and the check is only updated ([ExistingPeriodicWorkPolicy.UPDATE], which also moves a
     * phone's six-hour check to [EVERY_HOURS]).
     */
    fun ensureScheduled(context: Context) {
        val settings = settings(context)
        if (!settings.active) return
        val work = WorkManager.getInstance(context)
        work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, periodic(settings))
        work.enqueueUniqueWork(TRIGGER, ExistingWorkPolicy.KEEP, triggerRequest(settings))
    }

    private fun armTrigger(context: Context, settings: Settings) {
        WorkManager.getInstance(context).enqueueUniqueWork(TRIGGER, ExistingWorkPolicy.REPLACE, triggerRequest(settings))
    }

    private fun triggerRequest(settings: Settings): androidx.work.OneTimeWorkRequest {
        val trigger = constraints(settings)
            .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
            .addContentUriTrigger(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
            // New files of any kind in a backed-up folder wake it too (beta25).
            .addContentUriTrigger(MediaStore.Files.getContentUri("external"), true)
            .setTriggerContentUpdateDelay(30, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(10, TimeUnit.MINUTES)
            .build()
        return OneTimeWorkRequestBuilder<CameraBackupWorker>().setConstraints(trigger).addTag(TAG).build()
    }

    /**
     * Stops backing up now, including a pass that is uploading this moment (beta11: turning backup off really stops it).
     * rc13: stopping every job also cancelled the automatic check and the wake-up while backup stayed on ("Stop all" on
     * the cloud notice), so nothing went up by itself again until a setting changed. While backup is on they're set up
     * again: the wake-up waits for the next new file, the check starts its count again ([EVERY_HOURS] from now), so the
     * pass just stopped doesn't start again at once.
     */
    fun stop(context: Context) {
        // rc15 (N-281): only the user stops backups this way (Stop all, backup turned off): the parts of a backup going
        // now are deleted, not kept to carry on from (a stop by Android keeps them).
        UploadStops.byUser()
        val work = WorkManager.getInstance(context)
        val settings = settings(context)
        if (!settings.active) { work.cancelUniqueWork(PERIODIC); work.cancelUniqueWork(TRIGGER) }
        work.cancelUniqueWork(NOW)
        work.cancelAllWorkByTag(TAG)
        if (settings.active) {
            work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, periodic(settings, delayHours = EVERY_HOURS))
            armTrigger(context, settings)
        }
        if (statusState.value.running) report(context, statusState.value.copy(running = false, message = "Stopped."))
    }

    /**
     * Backs up now (still honouring Wi-Fi only and charging). beta56 (owner's beta log): Android runs a job ahead of
     * others ("expedited") only with network and storage conditions; with "Only while charging" on it refused the job
     * and PRISM closed when a folder was added. Then it runs as ordinary work, which waits for the charger anyway.
     */
    fun runNow(context: Context) {
        val settings = settings(context)
        runCatching { WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, nowRequest(settings)) }
            .onFailure { dev.nostafobic.prism.PrismLog.w("backup", "Backing up now couldn't be scheduled: ${it.javaClass.simpleName}") }
        statusState.value = statusState.value.copy(message = if (settings.wifiOnly) "Starting when Wi-Fi is available…" else "Starting…")
    }

    /**
     * The "back up now" job for [settings], ahead of other work. beta96 (owner: "while the toggle 'only while charging'
     * is on, the backup now button doesn't backup files immediately"): asking for it now means now, so it doesn't wait
     * for the charger (the automatic runs still do); Wi-Fi only still holds.
     */
    internal fun nowRequest(settings: Settings): androidx.work.OneTimeWorkRequest {
        val request = OneTimeWorkRequestBuilder<CameraBackupWorker>()
            .setConstraints(constraints(settings).setRequiresCharging(false).setRequiresBatteryNotLow(false).build())
            .addTag(TAG)
        request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        return request.build()
    }

    /** The stable key an item is remembered by. */
    fun key(name: String, size: Long, taken: Long) = "cam:$name:$size:$taken"

    /** Which items [scope] covers, by their folder on the phone. */
    fun inScope(path: String, scope: Scope): Boolean {
        val p = path.lowercase()
        return when (scope) {
            Scope.Camera -> p.startsWith("dcim/")
            Scope.CameraAndScreenshots -> p.startsWith("dcim/") || "screenshot" in p
            Scope.Everything -> true
        }
    }

    /** Photos and videos on the phone that [settings] covers, newest first. */
    fun scan(context: Context, settings: Settings): List<Item> {
        val out = ArrayList<Item>()
        fun query(collection: Uri, video: Boolean) {
            val columns = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.RELATIVE_PATH)
            runCatching {
                context.contentResolver.query(collection, columns, "${MediaStore.MediaColumns.IS_PENDING} = 0", null,
                    "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(1) ?: continue
                        val size = c.getLong(2)
                        if (size <= 0) continue
                        val taken = if (c.isNull(3)) c.getLong(4) * 1000 else c.getLong(3)
                        val path = c.getString(6).orEmpty()
                        if (!inScope(path, settings.scope)) continue
                        out += Item(ContentUris.withAppendedId(collection, c.getLong(0)), key(name, size, taken), name, size,
                            c.getString(5) ?: if (video) "video/mp4" else "image/jpeg", taken, path, video)
                    }
                }
            }
        }
        if (settings.photos) query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false)
        if (settings.videos) query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
        return out.sortedByDescending { it.taken }
    }

    fun month(taken: Long): String = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(taken))

    /** Items already in the cloud: what "Free up space" may remove from the phone. */
    fun backedUp(context: Context, engine: CloudEngine): List<Uri> {
        val done = engine.index.sources()
        return scan(context, settings(context).copy(photos = true, videos = true, scope = Scope.Everything)).filter { it.key in done }.map { it.uri }
    }

    private suspend fun folder(engine: CloudEngine, parent: String, name: String, encrypted: Boolean): String =
        engine.index.children(parent).firstOrNull { it.folder && it.name == name }?.id ?: engine.makeFolder(parent, name, encrypted).id

    /** One backup pass. Returns how many items were uploaded. [stopped] is checked between items. */
    suspend fun run(context: Context, stopped: () -> Boolean, progress: (Int, Int) -> Unit = { _, _ -> }): Int {
        val settings = settings(context)
        if (!settings.active) return 0
        if (settings.on && !hasAccess(context)) { report(context, Status(System.currentTimeMillis(), 0, -1, "PRISM needs access to your photos and videos.")); return 0 }
        val cloud = Cloud.get(context)
        cloud.resume()
        if (!cloud.awaitReady(90_000)) { report(context, statusState.value.copy(message = "Waiting for PRISM Cloud to be signed in and unlocked.", running = false)); return 0 }
        val engine = cloud.engine ?: return 0
        runCatching { engine.sync() }
        if (settings.folders.isNotEmpty()) runCatching { flattenOldFolderBackups(engine) }
        // Backed up by PRISM, or skipped because the same content was already in the cloud (beta18).
        val done = engine.index.sources() + cloud.knownSameContent()
        val pending = if (settings.on) scan(context, settings).filter { it.key !in done } else emptyList()
        val folderFiles = if (settings.folders.isNotEmpty() && dev.nostafobic.prism.files.PhoneFiles.granted)
            settings.folders.map(::File).filter { it.isDirectory }.flatMap { folder -> walk(folder).map { folder to it } }
                .filter { (folder, file) -> folderKey(folder, file) !in done }
        else emptyList()
        if (pending.isEmpty() && folderFiles.isNotEmpty()) return runFolders(context, cloud, engine, settings, folderFiles, stopped, progress)
        report(context, Status(System.currentTimeMillis(), 0, pending.size, if (pending.isEmpty()) "Everything is backed up." else "Backing up…", running = pending.isNotEmpty()))
        if (pending.isEmpty()) return 0
        val root = folder(engine, CloudIndex.ROOT, FOLDER, settings.encrypt)
        var uploaded = 0
        var failed = 0
        for ((i, item) in pending.withIndex()) {
            if (stopped() || !settings(context).on) break
            progress(i, pending.size)
            val month = folder(engine, root, month(item.taken), settings.encrypt)
            val source = cloud.source(item.uri, item.name, item.key, item.taken)
            if (cloud.uploadSources(listOf(source), month) == 1) uploaded++ else failed++
            report(context, Status(System.currentTimeMillis(), uploaded, pending.size - i - 1, "Backing up…", running = true))
        }
        if (folderFiles.isNotEmpty() && !stopped()) uploaded += runFolders(context, cloud, engine, settings, folderFiles, stopped, progress)
        // The last few photos' previews go out together now, not after the quiet wait (beta14).
        cloud.sendPreviews()
        val left = (pending.size + folderFiles.size - uploaded).coerceAtLeast(0)
        report(context, Status(System.currentTimeMillis(), uploaded, left, when {
            left == 0 -> "Everything is backed up."
            failed > 0 -> "$failed couldn't be uploaded. PRISM tries again later."
            else -> "Paused. PRISM continues when the conditions allow."
        }))
        return uploaded
    }

    /**
     * beta43 (owner): backed-up folders go straight to the top of the cloud, not under "Folder backups". Folders backed
     * up before are moved out once: where the top already has a folder of that name, their contents join it, and a
     * file whose name is already taken there stays where it was, so nothing is replaced or lost. Files already backed
     * up aren't sent again (they're known by their phone path, not their place in the cloud).
     */
    internal suspend fun flattenOldFolderBackups(engine: CloudEngine) {
        val old = engine.index.children(CloudIndex.ROOT).firstOrNull { it.folder && it.name == FOLDERS } ?: return
        suspend fun merge(from: String, into: String) {
            for (child in engine.index.children(from)) {
                val same = engine.index.children(into).firstOrNull { it.name == child.name }
                when {
                    same == null -> engine.move(child.id, into)
                    same.folder && child.folder -> {
                        merge(child.id, same.id)
                        if (engine.index.children(child.id).isEmpty()) engine.delete(child.id)
                    }
                    else -> Unit // that name is taken by a file there: this one stays where it was
                }
            }
        }
        merge(old.id, CloudIndex.ROOT)
        if (engine.index.children(old.id).isEmpty()) engine.delete(old.id)
    }

    /** Uploads files from the backed-up folders into "<folder> / …" at the top of the cloud, keeping their subfolders (beta43). */
    private suspend fun runFolders(context: Context, cloud: Cloud, engine: CloudEngine, settings: Settings,
        files: List<Pair<File, File>>, stopped: () -> Boolean, progress: (Int, Int) -> Unit): Int {
        var uploaded = 0
        for ((i, pair) in files.withIndex()) {
            if (stopped()) break
            val (folder, file) = pair
            if (folder.path !in settings(context).folders) continue
            progress(i, files.size)
            val parents = listOf(folder.name) + (file.parentFile?.relativeTo(folder)?.invariantSeparatorsPath?.split('/').orEmpty())
            val parent = runCatching { cloud.ensureFolder(parents, settings.encrypt) }.getOrNull() ?: continue
            if (cloud.uploadSources(listOf(cloud.fileSource(file, folderKey(folder, file))), parent) == 1) uploaded++
            report(context, Status(System.currentTimeMillis(), uploaded, files.size - i - 1, "Backing up folders…", running = true))
        }
        cloud.sendPreviews()
        if (files.isNotEmpty()) report(context, Status(System.currentTimeMillis(), uploaded, (files.size - uploaded).coerceAtLeast(0),
            if (uploaded == files.size) "Everything is backed up." else "Paused. PRISM continues when the conditions allow."))
        return uploaded
    }

    internal fun notification(context: Context, text: String): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("prism_camera", "Folder backup", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(context, "prism_camera").setSmallIcon(R.drawable.ic_cloud_upload)
            .setContentTitle("Folder backup").setContentText(text).setOngoing(true).setOnlyAlertOnce(true).build()
    }

    /**
     * beta94 (owner: "if the backup is done, it doesn't show backup complete… it always shows uploading x of y"): once a
     * pass that sent anything ends, a quiet notice says how it went, in place of the running one (which goes with the
     * pass): done, or how many are left and why. It can be swiped away and goes by itself after a while.
     */
    internal fun finished(context: Context, uploaded: Int) {
        val status = statusState.value
        if (uploaded <= 0 && status.waiting <= 0) return
        val left = status.waiting.coerceAtLeast(0)
        val title = if (left == 0) "Backup complete" else "Backup paused"
        val text = when {
            left == 0 -> "Backed up $uploaded file${if (uploaded == 1) "" else "s"}. Everything is in your cloud."
            else -> "Backed up $uploaded, $left left. ${status.message}".trim()
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("prism_camera", "Folder backup", NotificationManager.IMPORTANCE_LOW))
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            android.app.PendingIntent.getActivity(context, 794, it, android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        }
        runCatching {
            manager.notify(FINISHED_ID, Notification.Builder(context, "prism_camera").setSmallIcon(if (left == 0) R.drawable.ic_cloud else R.drawable.ic_cloud_upload)
                .setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true).setOnlyAlertOnce(true).setTimeoutAfter(6 * 60 * 60_000L)
                .apply { open?.let { setContentIntent(it) } }.build())
        }
    }

    /** The notice a finished pass leaves ([finished]); the running one is 793. */
    internal const val FINISHED_ID = 794

    internal fun rearm(context: Context) { if (settings(context).active) armTrigger(context, settings(context)) }

    /** The key a file in a backed-up folder is remembered by: its path inside that folder, size and change time. */
    fun folderKey(folder: java.io.File, file: java.io.File) = "dir:${folder.name}/${file.relativeTo(folder).invariantSeparatorsPath}:${file.length()}:${file.lastModified()}"

    /** Files in [folder] and its subfolders (hidden ones skipped), at most [limit]. */
    fun walk(folder: java.io.File, limit: Int = 20_000): List<java.io.File> =
        folder.walkTopDown().onEnter { it == folder || !it.name.startsWith('.') }.maxDepth(12)
            .filter { it.isFile && !it.name.startsWith('.') && it.length() > 0 }.take(limit).toList()
}

/** Runs one camera-roll backup pass in the foreground, then waits for the next new photo. */
class CameraBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { setForeground(getForegroundInfo()) }
        // A new pass replaces the last one's "complete" notice.
        runCatching { applicationContext.getSystemService(android.app.NotificationManager::class.java).cancel(CameraBackup.FINISHED_ID) }
        try {
            val uploaded = CameraBackup.run(applicationContext, { isStopped }) { i, total ->
                runCatching { setForegroundAsync(info("Uploading ${i + 1} of $total")) }
            }
            CameraBackup.finished(applicationContext, uploaded)
        } catch (e: Exception) {
            return Result.retry()
        } finally {
            CameraBackup.rearm(applicationContext)
        }
        return Result.success()
    }

    override suspend fun getForegroundInfo() = info("Looking for new files in your folders")

    private fun info(text: String) = ForegroundInfo(793, CameraBackup.notification(applicationContext, text), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
}
