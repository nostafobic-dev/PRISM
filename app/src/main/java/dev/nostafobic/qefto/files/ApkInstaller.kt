package dev.nostafobic.qefto.files

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import androidx.core.content.IntentCompat
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext

/**
 * QEFTO's own app installer (N-43): a plain .apk, an .apks bundle (QEFTO's own app backups, SAI) or an .xapk
 * (APK + split APKs + optional OBB data) installs through Android's PackageInstaller, so an app restored from the
 * cloud or the phone needs no other installer. Android always shows its own confirmation; QEFTO never installs
 * silently.
 */
object ApkInstaller {
    sealed interface State {
        data object Idle : State
        data class Working(val name: String) : State
        data class Done(val name: String) : State
        data class Failed(val name: String, val message: String) : State
    }

    private val state = MutableStateFlow<State>(State.Idle)
    val status: StateFlow<State> = state.asStateFlow()

    fun installable(name: String) = name.substringAfterLast('.', "").lowercase(Locale.US) in setOf("apk", "apks", "xapk", "apkm")

    /** Whether the user has allowed QEFTO to install apps (Android's "Install unknown apps"). */
    fun allowed(context: Context) = context.packageManager.canRequestPackageInstalls()

    /** Android's page where the user allows QEFTO to install apps. */
    fun allowIntent(context: Context) = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The APK parts inside [file]: itself for an .apk, or every .apk in the bundle, base first. */
    internal fun parts(file: File): List<String> {
        if (file.extension.lowercase(Locale.US) == "apk") return listOf(file.name)
        return ZipFile(file).use { zip ->
            zip.entries().asSequence().filter { !it.isDirectory && it.name.lowercase(Locale.US).endsWith(".apk") && !it.name.contains("..") }
                .map { it.name }.sortedWith(compareBy<String> { !it.substringAfterLast('/').startsWith("base") }.thenBy { it }).toList()
        }
    }

    /**
     * Installs [file]. Writes every APK part into one installer session and hands it to Android, which asks the user
     * to confirm. [name] is what the messages call it.
     */
    suspend fun install(context: Context, file: File, name: String = file.nameWithoutExtension): Unit = withContext(Dispatchers.IO) {
        state.value = State.Working(name)
        val installer = context.packageManager.packageInstaller
        var session: PackageInstaller.Session? = null
        var id = -1
        try {
            val bundle = file.extension.lowercase(Locale.US) != "apk"
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setInstallReason(android.content.pm.PackageManager.INSTALL_REASON_USER)
            }
            id = installer.createSession(params)
            session = installer.openSession(id)
            if (!bundle) {
                session.openWrite("base.apk", 0, file.length()).use { out -> file.inputStream().use { it.copyTo(out) }; session.fsync(out) }
            } else ZipFile(file).use { zip ->
                val apks = parts(file)
                if (apks.isEmpty()) throw IllegalArgumentException(msg("There's no app inside this file."))
                apks.forEachIndexed { i, entryName ->
                    coroutineContext.ensureActive()
                    val entry = zip.getEntry(entryName)
                    val target = if (i == 0) "base.apk" else "split_$i.apk"
                    session.openWrite(target, 0, entry.size.coerceAtLeast(-1)).use { out ->
                        zip.getInputStream(entry).use { it.copyTo(out) }; session.fsync(out)
                    }
                }
                copyObb(zip)
            }
            val callback = PendingIntent.getBroadcast(context, id, Intent(context, InstallReceiver::class.java).putExtra(NAME, name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            session.commit(callback.intentSender)
            session.close()
        } catch (e: Exception) {
            runCatching { session?.abandon() }
            state.value = State.Failed(name, e.message ?: msg("This file couldn't be installed."))
            throw e
        }
    }

    /**
     * An .xapk can carry game data (OBB) for Android/obb/<package>/. QEFTO may write there because it can install
     * apps; when Android doesn't allow it, the app downloads its data itself on first start.
     */
    private fun copyObb(zip: ZipFile) {
        val manifest = zip.getEntry("manifest.json")?.let { e -> runCatching { JSONObject(zip.getInputStream(e).bufferedReader().readText()) }.getOrNull() }
        val pkg = manifest?.optString("package_name").orEmpty()
        val obb = File(Environment.getExternalStorageDirectory(), "Android/obb")
        zip.entries().asSequence().filter { !it.isDirectory && it.name.lowercase(Locale.US).endsWith(".obb") && !it.name.contains("..") }.forEach { entry ->
            runCatching {
                val target = obbFile(obb, entry.name, pkg) ?: return@runCatching
                target.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
            }
        }
    }

    /**
     * Where the game data [entry] of an .xapk goes under [obb]: in the folder of the package it names, or of [pkg]. Null for
     * anywhere else. rc28 (security check): the folder is a package name; the .xapk's own manifest said where, unchecked
     * ("../../DCIM" put the file outside Android/obb). 2.2.0: and wherever that leads, it's under [obb] or nowhere.
     */
    internal fun obbFile(obb: File, entry: String, pkg: String): File? {
        val folder = entry.substringBeforeLast('/', "").substringAfterLast('/').ifBlank { pkg }
        if (!obbFolder(folder)) return null
        val top = obb.toPath().normalize()
        val target = top.resolve(folder).resolve(entry.substringAfterLast('/')).normalize()
        return if (target.startsWith(top) && target.parent == top.resolve(folder)) target.toFile() else null
    }

    /** rc28: an app's package name, the only folder an .xapk's game data may go into under Android/obb. */
    internal fun obbFolder(name: String) = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+").matches(name)

    internal fun report(next: State) { state.value = next }

    fun clear() { state.value = State.Idle }

    internal const val NAME = "qefto.install.name"
}

/** Android's answers about an install: ask the user to confirm, or report how it ended. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(ApkInstaller.NAME).orEmpty()
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .onFailure { ApkInstaller.report(ApkInstaller.State.Failed(name, msg("Android didn't show the install screen. Open Qefto and try again."))) }
            }
            PackageInstaller.STATUS_SUCCESS -> ApkInstaller.report(ApkInstaller.State.Done(name))
            else -> ApkInstaller.report(ApkInstaller.State.Failed(name, when (status) {
                PackageInstaller.STATUS_FAILURE_ABORTED -> msg("Install cancelled.")
                PackageInstaller.STATUS_FAILURE_BLOCKED -> msg("Android blocked this install.")
                PackageInstaller.STATUS_FAILURE_CONFLICT -> msg("A different version of this app is installed and can't be replaced (it may be signed differently). Uninstall it first.")
                PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> msg("This app doesn't work on this phone.")
                PackageInstaller.STATUS_FAILURE_INVALID -> msg("This file is damaged or isn't a complete app.")
                PackageInstaller.STATUS_FAILURE_STORAGE -> msg("Not enough space to install it.")
                else -> intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: msg("The install failed.")
            }))
        }
    }
}
