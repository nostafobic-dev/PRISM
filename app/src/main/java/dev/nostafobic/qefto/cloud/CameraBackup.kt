package dev.nostafobic.qefto.cloud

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
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.sync.withLock
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.R
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Automatic camera-roll backup to QEFTO Cloud (decision N-34). New photos and videos are uploaded into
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
        /** rc34 (N-308): the account each folder goes to (its path → account id); a folder not here goes to the first. */
        val accounts: Map<String, String> = emptyMap(),
    ) {
        val active get() = on || folders.isNotEmpty()

        /**
         * rc34: the account [path] is backed up to, among [ids] (the accounts on this phone): its own, or the first for
         * one turned on before rc34; null when its account was signed out of (the folder then waits, see [forgetAccount]).
         */
        fun accountOf(path: String, ids: List<String>): String? = accounts[path]?.let { id -> id.takeIf { it in ids } } ?: ids.firstOrNull().takeIf { path !in accounts }

        /** rc34: [path] backed up to [account] (a new folder goes to the account on screen). */
        fun withFolder(path: String, account: String) = copy(folders = (folders + path).distinct(), accounts = accounts + (path to account))

        fun withoutFolder(path: String) = copy(folders = folders - path, accounts = accounts - path)
    }

    data class Status(val lastRun: Long = 0, val uploaded: Int = 0, val waiting: Int = -1, val message: String = "", val running: Boolean = false)

    /**
     * rc20: where a pass is, for its notification: the file going now ([index] of [count], [size] bytes), the bytes of
     * the files before it in this pass ([before]) and of the whole pass ([bytes]).
     */
    data class Pass(val index: Int, val count: Int, val name: String, val size: Long, val before: Long, val bytes: Long)

    /** Counts a pass's files and bytes as they go (photos and videos first, then the backed-up folders' files). */
    internal class PassCounter(val count: Int, val bytes: Long, val report: (Pass) -> Unit) {
        private var index = 0
        private var before = 0L
        fun start(name: String, size: Long) = report(Pass(index, count, name, size.coerceAtLeast(0), before, bytes))
        fun done(size: Long) { index++; before += size.coerceAtLeast(0) }
    }

    /**
     * 2.1.0 (owner after rc13: "It should show all pending back up files too as a list, with a stop icon"): a file of
     * the pass going now that hasn't started yet ([key] as the pass knows it, [account] it goes to), listed on Backup →
     * Active under Waiting.
     */
    data class Queued(val key: String, val name: String, val size: Long, val account: String,
        /** N-407: its card, one for each folder of a pass, and the folder's name ([CloudTransfer.batch]). */
        val batch: String = "", val title: String = "")

    internal val queueState = MutableStateFlow<List<Queued>>(emptyList())
    /** The pass's files still to start, in their order ([Queued]); empty between passes. */
    val queue: StateFlow<List<Queued>> = queueState.asStateFlow()
    /** Files left out of the pass going now ([skip]); forgotten when it ends, so the next check backs them up. */
    private val skipped: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /**
     * 2.1.0 (owner after rc13): a waiting file's Stop on Backup: the pass going now passes it over and carries on with
     * the next one. Like a running file's Stop, it isn't forgotten: the next check (or Back up now) tries it again.
     */
    fun skip(key: String) = skip(setOf(key))

    /** Several at once: a folder's card stopped (N-407). */
    fun skip(keys: Set<String>) {
        if (keys.isEmpty()) return
        skipped += keys
        queueState.update { list -> list.filterNot { it.key in keys } }
    }

    /** [all] of a pass; [at] the index going now (counted over the whole pass), so the queue is what comes after it. */
    private class PassQueue(val all: List<Queued>, val state: MutableStateFlow<List<Queued>>, val skipped: Set<String>) {
        fun at(index: Int) {
            val rest = all.subList((index + 1).coerceAtMost(all.size), all.size)
            state.value = if (skipped.isEmpty()) rest else rest.filterNot { it.key in skipped }
        }
        val left: Int get() = state.value.size
    }

    /** One photo or video on the phone. */
    data class Item(val uri: Uri, val key: String, val name: String, val size: Long, val mime: String, val taken: Long, val path: String, val video: Boolean)

    private val statusState = MutableStateFlow(Status())
    val status: StateFlow<Status> = statusState.asStateFlow()

    /** 2.0.1 part 2: where the pass going now is (null between passes), for the top bar's progress mark. */
    internal val passState = MutableStateFlow<Pass?>(null)
    val pass: StateFlow<Pass?> = passState.asStateFlow()

    const val FOLDER = "Camera roll"
    /** Where folder backups went before beta43; only looked for to move them out (see [flattenOldFolderBackups]). */
    const val FOLDERS = "Folder backups"
    private const val PERIODIC = "qefto-camera-periodic"
    private const val TRIGGER = "qefto-camera-trigger"
    private const val NOW = "qefto-camera-now"
    private const val TAG = "qefto-backup"

    private fun prefs(context: Context) = context.getSharedPreferences("qefto.camera", Context.MODE_PRIVATE)

    fun settings(context: Context): Settings = prefs(context).run {
        Settings(getBoolean("on", false), getBoolean("photos", true), getBoolean("videos", true), getBoolean("wifi", true),
            getBoolean("charging", false), runCatching { Scope.valueOf(getString("scope", null) ?: "") }.getOrDefault(Scope.Camera), getBoolean("encrypt", true),
            getStringSet("folders", emptySet()).orEmpty().sorted(),
            // rc34: "<account id>:<path>" (an id is a number, so the first ':' ends it).
            getStringSet("accounts", emptySet()).orEmpty().mapNotNull { e -> e.indexOf(':').takeIf { it > 0 }?.let { e.substring(it + 1) to e.substring(0, it) } }.toMap())
    }

    fun save(context: Context, settings: Settings) {
        prefs(context).edit().putBoolean("on", settings.on).putBoolean("photos", settings.photos).putBoolean("videos", settings.videos)
            .putBoolean("wifi", settings.wifiOnly).putBoolean("charging", settings.charging).putString("scope", settings.scope.name)
            .putBoolean("encrypt", settings.encrypt).putStringSet("folders", settings.folders.toSet())
            .putStringSet("accounts", settings.accounts.filterKeys { it in settings.folders }.map { (path, id) -> "$id:$path" }.toSet()).apply()
        schedule(context)
    }

    /**
     * rc34 (N-308): the folders backed up to account [id] stop: it's leaving this phone ([CloudAccounts.remove]), so
     * their files never start going to another account by themselves, or its phone backups were deleted. [ids] is the
     * accounts' list (before it goes).
     */
    fun forgetAccount(context: Context, id: String, ids: List<String>) {
        val now = settings(context)
        val gone = now.folders.filter { now.accountOf(it, ids) == id }
        if (gone.isEmpty()) return
        save(context, gone.fold(now) { s, path -> s.withoutFolder(path) })
        QeftoLog.i("backup", "${gone.size} backed-up folder(s) stopped with their account")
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
            val camera = File(dev.nostafobic.qefto.files.PhoneFiles.root, "DCIM/Camera").takeIf { it.isDirectory }?.path
            save(context, now.copy(on = false, folders = (now.folders + listOfNotNull(camera)).distinct()))
        }
        p.edit().putBoolean("migrated25", true).apply()
    }

    /** Folders worth suggesting, like Google Photos' device folders: the ones this phone has. */
    fun suggestions(): List<File> {
        val root = dev.nostafobic.qefto.files.PhoneFiles.root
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
            dev.nostafobic.qefto.QeftoLog.i("backup", "${status.message} · uploaded ${status.uploaded} · waiting ${status.waiting}")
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
     * QEFTO starts. A pass that is running (it may be what started QEFTO) isn't cut off: the wake-up is kept as it is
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
        if (statusState.value.running) report(context, statusState.value.copy(running = false, message = msg("Stopped.")))
    }

    /**
     * Backs up now (still honouring Wi-Fi only and charging). beta56 (owner's beta log): Android runs a job ahead of
     * others ("expedited") only with network and storage conditions; with "Only while charging" on it refused the job
     * and QEFTO closed when a folder was added. Then it runs as ordinary work, which waits for the charger anyway.
     */
    fun runNow(context: Context) {
        val settings = settings(context)
        runCatching { WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, nowRequest(settings)) }
            .onFailure { dev.nostafobic.qefto.QeftoLog.w("backup", "Backing up now couldn't be scheduled: ${it.javaClass.simpleName}") }
        statusState.value = statusState.value.copy(message = if (settings.wifiOnly) msg("Starting when Wi-Fi is available…") else msg("Starting…"))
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

    /**
     * 2.0.1 (owner: with two accounts, a folder backed up to the account not on screen waited until QEFTO was opened):
     * the accounts that folder backup (or the camera roll's) sends to. They stay awake like the one on screen
     * ([CloudAccounts.shouldSleep]) and open when QEFTO starts ([CloudAccounts.resumeAll]).
     */
    fun accountsBackingUp(context: Context): Set<String> {
        val settings = settings(context)
        if (!settings.active) return emptySet()
        val ids = CloudAccounts.all(context)
        return (settings.folders.mapNotNull { settings.accountOf(it, ids) } + listOfNotNull(CloudAccounts.backupAccount(context).takeIf { settings.on })).toSet()
    }

    /**
     * 2.0.1: a pass that found an account still waking (not signed out, not locked: still connecting) checks again in
     * [RETRY_MINUTES] instead of waiting for the hourly check; at most [MAX_RETRIES] times in a row.
     */
    private fun retrySoon(context: Context) {
        val prefs = prefs(context)
        val tries = prefs.getInt("retries", 0)
        if (tries >= MAX_RETRIES) { QeftoLog.w("backup", "An account still wasn't ready after $tries tries; the hourly check carries on"); return }
        prefs.edit().putInt("retries", tries + 1).apply()
        val request = OneTimeWorkRequestBuilder<CameraBackupWorker>().setConstraints(constraints(settings(context)).build())
            .setInitialDelay(RETRY_MINUTES, TimeUnit.MINUTES).addTag(TAG).build()
        runCatching { WorkManager.getInstance(context).enqueueUniqueWork(RETRY, ExistingWorkPolicy.REPLACE, request) }
    }

    internal const val RETRY_MINUTES = 2L
    internal const val MAX_RETRIES = 5
    private const val RETRY = "qefto-camera-retry"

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
        engine.index.children(parent).let { c -> c.firstOrNull { it.folder && it.name == name } ?: c.firstOrNull { it.folder && it.name.equals(name, ignoreCase = true) } }?.id
            ?: engine.makeFolder(parent, name, encrypted).id

    /** One backup pass. Returns how many items were uploaded. [stopped] is checked between items. */
    suspend fun run(context: Context, stopped: () -> Boolean, progress: (Pass) -> Unit = {}): Int =
        // 2.0.1: passes take turns (the hourly check, a new file's wake-up, Back up now and a retry could overlap and
        // send the same file twice); the next one looks again once the last is done.
        passes.withLock {
            try { runPass(context, stopped, progress) } finally { queueState.value = emptyList(); skipped.clear() }
        }

    private val passes = kotlinx.coroutines.sync.Mutex()

    private suspend fun runPass(context: Context, stopped: () -> Boolean, progress: (Pass) -> Unit): Int {
        val settings = settings(context)
        if (!settings.active) return 0
        if (settings.on && !hasAccess(context)) { report(context, Status(System.currentTimeMillis(), 0, -1, msg("Qefto needs access to your photos and videos."))); return 0 }
        // rc34 (N-308): each folder goes to its own account (the camera roll, from before beta25, to the first); the
        // accounts with something to back up wake together.
        val ids = CloudAccounts.all(context)
        val first = CloudAccounts.backupAccount(context)
        val folderAccounts = settings.folders.mapNotNull { path -> settings.accountOf(path, ids)?.let { it to path } }.groupBy({ it.first }, { it.second })
        val targets = (listOfNotNull(first.takeIf { settings.on }) + folderAccounts.keys).distinct()
        if (targets.isEmpty()) return 0
        val shown = CloudAccounts.shownId(context)
        val ready = kotlinx.coroutines.coroutineScope {
            targets.map { id -> async {
                val cloud = Cloud.of(context, id)
                // 2.0.1: which account a pass waits for, and how long, so a log can tell why a backup didn't start.
                val woke = android.os.SystemClock.elapsedRealtime()
                val asleep = cloud.phase.value !is CloudPhase.Ready
                cloud.resume()
                val ok = cloud.awaitReady(90_000)
                val took = (android.os.SystemClock.elapsedRealtime() - woke) / 1000
                if (!ok) QeftoLog.w("backup", "account $id${if (id == shown) " (on screen)" else ""} not ready after $took s: ${cloud.phase.value.javaClass.simpleName}")
                else if (asleep) QeftoLog.i("backup", "account $id${if (id == shown) " (on screen)" else ""} ready for its backup in $took s")
                id.takeIf { ok }
            } }.awaitAll().filterNotNull()
        }
        // 2.0.1: an account that is still connecting (not one that needs the user) is tried again in a few minutes.
        val stillWaking = targets.filter { it !in ready }.any { id ->
            val phase = Cloud.of(context, id).phase.value
            phase !is CloudPhase.Off && phase !is CloudPhase.SignedOut && phase !is CloudPhase.Unlock && phase !is CloudPhase.Phone
        }
        if (stillWaking) retrySoon(context) else prefs(context).edit().putInt("retries", 0).apply()
        val waiting = targets.filter { it !in ready }.map { Cloud.of(context, it).named }
        val waitingNote = if (waiting.isEmpty()) null else if (waiting.size == 1) msg("Waiting for {} to be signed in and unlocked.", waiting[0])
            else msg("Waiting for {} and {} to be signed in and unlocked.", waiting.dropLast(1).joinToString(", "), waiting.last())
        if (ready.isEmpty()) { report(context, statusState.value.copy(message = if (ids.size > 1) waitingNote!! else msg("Waiting for Qefto Cloud to be signed in and unlocked."), running = false)); return 0 }
        for (id in ready) {
            val engine = Cloud.of(context, id).engine ?: continue
            runCatching { engine.sync() }
            if (folderAccounts[id] != null) runCatching { flattenOldFolderBackups(engine) }
        }
        // Backed up by QEFTO, or skipped because the same content was already there (beta18), in any account on this
        // phone (rc34, "treated as one": a file goes up once, to one account).
        val everyone = ids.map { Cloud.of(context, it) }
        val done = backedUpAnywhere(everyone)
        val indexes = knownIndexes(everyone)
        val pending = if (settings.on && first in ready) scan(context, settings).filter { it.key !in done } else emptyList()
        val folderFiles = if (folderAccounts.isNotEmpty() && dev.nostafobic.qefto.files.PhoneFiles.granted)
            ready.flatMap { id -> folderAccounts[id].orEmpty().map(::File).filter { it.isDirectory }.flatMap { folder -> walk(folder).map { FolderFile(id, folder, it) } } }
                .filter { folderKey(it.folder, it.file) !in done }
        else emptyList()
        val sizes = folderFiles.map { it.file.length() }
        val pass = PassCounter(pending.size + folderFiles.size, pending.sumOf { it.size.coerceAtLeast(0) } + sizes.sum(), progress)
        // 2.1.0 (owner after rc13): every file of the pass, listed on Backup until its turn comes.
        val started = System.currentTimeMillis()
        val queue = PassQueue(pending.map { Queued(it.key, it.name, it.size.coerceAtLeast(0), first, "backup-$started", FOLDER) } +
            folderFiles.mapIndexed { i, f -> Queued(folderKey(f.folder, f.file), f.file.name, sizes[i], f.account, "backup-$started-${f.folder.path}", f.folder.name) }, queueState, skipped)
        queue.at(-1)
        if (pending.isEmpty() && folderFiles.isNotEmpty()) return runFolders(context, settings, folderFiles, indexes, stopped, pass, waitingNote, queue, 0)
        report(context, Status(System.currentTimeMillis(), 0, pending.size, if (pending.isEmpty()) waitingNote ?: msg("Everything is backed up.") else msg("Backing up…"), running = pending.isNotEmpty()))
        if (pending.isEmpty()) return 0
        val cloud = Cloud.of(context, first)
        val engine = cloud.engine ?: return 0
        val others = indexes.filter { it.first !== cloud }
        val root = folder(engine, CloudIndex.ROOT, FOLDER, settings.encrypt)
        var uploaded = 0
        var failed = 0
        for ((i, item) in pending.withIndex()) {
            if (stopped() || !settings(context).on) break
            queue.at(i)
            if (item.key in skipped) { pass.done(item.size); continue }
            pass.start(item.name, item.size)
            val month = folder(engine, root, month(item.taken), settings.encrypt)
            val source = cloud.source(item.uri, item.name, item.key, item.taken)
            var stoppedOne = false
            if (cloud.uploadSources(listOf(source), month, stopped = { stoppedOne = true }, elsewhere = others,
                    batch = queue.all[i].batch, title = queue.all[i].title) == 1) uploaded++ else if (!stoppedOne) failed++
            pass.done(item.size)
            report(context, Status(System.currentTimeMillis(), uploaded, queue.left, msg("Backing up…"), running = true))
        }
        if (folderFiles.isNotEmpty() && !stopped()) uploaded += runFolders(context, settings, folderFiles, indexes, stopped, pass, waitingNote, queue, pending.size)
        // The last few photos' previews go out together now, not after the quiet wait (beta14).
        cloud.sendPreviews()
        val left = (pending.size + folderFiles.size - uploaded).coerceAtLeast(0)
        report(context, Status(System.currentTimeMillis(), uploaded, left, when {
            left == 0 -> waitingNote ?: msg("Everything is backed up.")
            failed > 0 -> msg("{} couldn't be uploaded. Qefto tries again later.", failed)
            else -> msg("Paused. Qefto continues when the conditions allow.")
        }))
        return uploaded
    }

    /** rc34: a file of a backed-up [folder] and the account it goes to. */
    internal data class FolderFile(val account: String, val folder: File, val file: File)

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

    /**
     * Uploads files from the backed-up folders into "<folder> / …" at the top of each folder's account's cloud, keeping
     * their subfolders (beta43). A file whose content another account already has is skipped there (rc34).
     */
    private suspend fun runFolders(context: Context, settings: Settings, files: List<FolderFile>, indexes: List<Pair<Cloud, CloudIndex>>,
        stopped: () -> Boolean, pass: PassCounter, waitingNote: String?, queue: PassQueue, offset: Int): Int {
        var uploaded = 0
        val used = LinkedHashSet<Cloud>()
        for ((i, item) in files.withIndex()) {
            if (stopped()) break
            val (account, folder, file) = item
            val size = file.length()
            queue.at(offset + i)
            if (folderKey(folder, file) in skipped) { pass.done(size); continue }
            // Turned off, or sent to another account, since the pass began.
            val now = settings(context)
            if (folder.path !in now.folders || now.accountOf(folder.path, CloudAccounts.all(context)) != account) { pass.done(size); continue }
            pass.start(file.name, size)
            val cloud = Cloud.of(context, account)
            used += cloud
            val parents = listOf(folder.name) + (file.parentFile?.relativeTo(folder)?.invariantSeparatorsPath?.split('/').orEmpty())
            val parent = runCatching { cloud.ensureFolder(parents, settings.encrypt) }.getOrNull()
            if (parent == null) { pass.done(size); continue }
            if (cloud.uploadSources(listOf(cloud.fileSource(file, folderKey(folder, file))), parent, elsewhere = indexes.filter { it.first !== cloud },
                    batch = queue.all[offset + i].batch, title = queue.all[offset + i].title) == 1) uploaded++
            pass.done(size)
            report(context, Status(System.currentTimeMillis(), uploaded, queue.left, msg("Backing up folders…"), running = true))
        }
        used.forEach { it.sendPreviews() }
        if (files.isNotEmpty()) report(context, Status(System.currentTimeMillis(), uploaded, (files.size - uploaded).coerceAtLeast(0),
            if (uploaded == files.size) waitingNote ?: msg("Everything is backed up.") else msg("Paused. Qefto continues when the conditions allow.")))
        return uploaded
    }

    /**
     * rc20 (owner: "it doesn't show a live progress bar for folder backup"): the running pass's notification, read like
     * the other transfers' (rc4): "Backing up 3 of 40 files", the file going now and "1.2 GB / 3.4 GB" of the whole
     * pass, the speed and time left by the app's name, the pass's bar, and Stop (this pass; backup stays on and the next
     * check carries on). A Live Update on Android 16 while files go up; nothing private on the lock screen.
     */
    internal fun notification(context: Context, notice: BackupNotice): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("qefto_camera", tr("Folder backup"), NotificationManager.IMPORTANCE_LOW))
        val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        val open = android.app.PendingIntent.getActivity(context, 795, android.content.Intent(context, dev.nostafobic.qefto.QeftoActivity::class.java)
            .putExtra("cloud", true).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP), flags)
        val stop = android.app.PendingIntent.getBroadcast(context, 796, android.content.Intent(context, CameraBackupStopReceiver::class.java), flags)
        val builder = Notification.Builder(context, "qefto_camera").setSmallIcon(R.drawable.ic_cloud_upload)
            .setContentTitle(notice.title).setContentText(notice.text)
            .setContentIntent(open).setCategory(Notification.CATEGORY_PROGRESS)
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setProgress(100, notice.percent ?: 0, notice.percent == null)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(context, "qefto_camera").setSmallIcon(R.drawable.ic_cloud_upload)
                .setContentTitle(tr("Backing up to Qefto Cloud")).build())
            .addAction(Notification.Action.Builder(null, tr("Stop"), stop).build())
        notice.sub?.let { builder.setSubText(it) }
        // Only while files go up: the minute spent looking for new ones isn't worth a chip in the status bar.
        if (notice.percent != null) dev.nostafobic.qefto.LiveUpdate.promote(builder, tr("{}%", notice.percent))
        return builder.build()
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
        val title = if (left == 0) tr("Backup complete") else tr("Backup paused")
        val text = when {
            left == 0 -> if (uploaded == 1) tr("Backed up 1 file. Everything is in your cloud.") else tr("Backed up {} files. Everything is in your cloud.", uploaded)
            else -> (tr("Backed up {}, {} left.", uploaded, left) + " " + told(status.message)).trim()
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("qefto_camera", tr("Folder backup"), NotificationManager.IMPORTANCE_LOW))
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            android.app.PendingIntent.getActivity(context, 794, it, android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        }
        runCatching {
            manager.notify(FINISHED_ID, Notification.Builder(context, "qefto_camera").setSmallIcon(if (left == 0) R.drawable.ic_cloud else R.drawable.ic_cloud_upload)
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

/** rc20: what the folder backup notification says (worked out without Android, so it's unit-tested). */
internal data class BackupNotice(val title: String, val text: String, val sub: String?, val percent: Int?)

/**
 * The notice for [pass] (null: still looking for new files), the file going now having sent [fileDone] bytes, at
 * [rate] bytes a second over the whole pass.
 */
internal fun backupNotice(pass: CameraBackup.Pass?, fileDone: Long, rate: Float?): BackupNotice {
    if (pass == null) return BackupNotice(tr("Folder backup"), tr("Looking for new files in your folders"), null, null)
    val title = if (pass.count == 1) tr("Backing up a file") else tr("Backing up {} of {} files", pass.index + 1, pass.count)
    val done = (pass.before + fileDone.coerceIn(0, pass.size)).coerceAtMost(pass.bytes)
    val percent = if (pass.bytes > 0) (done * 100 / pass.bytes).toInt().coerceIn(0, 100)
        else (pass.index * 100 / pass.count.coerceAtLeast(1)).coerceIn(0, 100)
    val text = listOfNotNull(pass.name, dev.nostafobic.qefto.bytesLine(done, pass.bytes)).joinToString(" · ")
    return BackupNotice(title, text, dev.nostafobic.qefto.paceLine(rate, done, pass.bytes), percent)
}

/** rc20: the backup notification's Stop: this pass stops, backup stays on ([CameraBackup.stop]). */
class CameraBackupStopReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent) {
        CameraBackup.stop(context)
        // rc34: a pass sends to every folder's account.
        Cloud.live().forEach { it.dropBackupRows() }
    }
}

/** Runs one camera-roll backup pass in the foreground, then waits for the next new photo. */
class CameraBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { setForeground(getForegroundInfo()) }
        // A new pass replaces the last one's "complete" notice.
        runCatching { applicationContext.getSystemService(android.app.NotificationManager::class.java).cancel(CameraBackup.FINISHED_ID) }
        try {
            val uploaded = kotlinx.coroutines.coroutineScope {
                // rc20: the notification follows the pass about once a second (Android drops quicker updates): the file
                // going now from its row on Backup, the pass's bytes, speed and bar.
                val pass = java.util.concurrent.atomic.AtomicReference<CameraBackup.Pass?>(null)
                val meter = dev.nostafobic.qefto.design.TransferMeter()
                var shown = ""
                val follow = launch {
                    while (true) {
                        val now = pass.get()
                        if (now != null) {
                            // rc34: whichever account the file goes to.
                            val row = Cloud.live().firstNotNullOfOrNull { c -> c.transfers.value.firstOrNull { it.backup && it.state == CloudTransfer.State.Running } }
                            val fileDone = row?.done ?: 0L
                            meter.add(android.os.SystemClock.elapsedRealtime(), (now.before + fileDone.coerceIn(0, now.size)).coerceAtMost(now.bytes))
                            val notice = backupNotice(now, fileDone, meter.rate)
                            val key = notice.toString()
                            if (key != shown) { shown = key; runCatching { setForeground(info(notice)) } }
                        }
                        delay(1_000)
                    }
                }
                try { CameraBackup.run(applicationContext, { isStopped }) { pass.set(it); CameraBackup.passState.value = it } }
                finally { follow.cancel(); CameraBackup.passState.value = null }
            }
            CameraBackup.finished(applicationContext, uploaded)
        } catch (e: Exception) {
            return Result.retry()
        } finally {
            CameraBackup.rearm(applicationContext)
        }
        return Result.success()
    }

    override suspend fun getForegroundInfo() = info(backupNotice(null, 0, null))

    private fun info(notice: BackupNotice) = ForegroundInfo(793, CameraBackup.notification(applicationContext, notice), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
}
