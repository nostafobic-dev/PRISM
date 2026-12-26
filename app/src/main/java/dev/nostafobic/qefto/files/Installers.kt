package dev.nostafobic.qefto.files

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri

/**
 * 2.2.1: who installs an app file that's tapped in Qefto. Without another installer on the phone it's Android's, through
 * [ApkInstaller], as before; with one, that was still the only way. Now Android's default for app files is respected, and
 * where that's Android's own installer, Qefto asks once and remembers the answer (Settings › Files changes it). A file from
 * the Safe always goes through Android's: another app would get a readable copy.
 */
object Installers {
    /** The answer "Android's": [ApkInstaller]. No answer yet is "". */
    const val ANDROID = "android"

    /** An app that takes app files. */
    data class Other(val pkg: String, val name: String)

    /** What to do with a tapped app file. */
    sealed interface Way {
        data object Android : Way
        data class App(val other: Other) : Way
        data class Ask(val others: List<Other>) : Way
    }

    private const val TYPE = "application/vnd.android.package-archive"
    private fun view(uri: Uri, type: String) = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    /** An address of the kind Qefto hands over, only to ask who would take it. */
    private val sample get() = view(Uri.parse("content://qefto.sample/app.apk"), TYPE)

    /** The apps someone installed themselves that open app files, by name. Android's installer is part of the phone. */
    fun others(context: Context): List<Other> = runCatching {
        val pm = context.packageManager
        pm.queryIntentActivities(sample, PackageManager.MATCH_DEFAULT_ONLY).mapNotNull { it.activityInfo }
            .filter { it.packageName != context.packageName && it.exported && it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
            .distinctBy { it.packageName }.map { Other(it.packageName, it.applicationInfo.loadLabel(pm).toString()) }.sortedBy { it.name.lowercase() }
    }.getOrDefault(emptyList())

    /** The app Android opens app files with, if the user made one the default. */
    private fun default(context: Context): String? = runCatching { context.packageManager.resolveActivity(sample, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull()

    fun way(context: Context, answer: String): Way = way(answer, others(context), default(context))

    internal fun way(answer: String, others: List<Other>, default: String?): Way {
        if (answer == ANDROID || others.isEmpty()) return Way.Android
        val app = others.firstOrNull { it.pkg == answer } ?: others.firstOrNull { it.pkg == default }
        return if (app != null) Way.App(app) else Way.Ask(others)
    }

    /** Hands [uri] to the installer [pkg]; false where it doesn't take this kind of file (.apks and .xapk have no type of their own). */
    fun open(context: Context, uri: Uri, bundle: Boolean, pkg: String): Boolean {
        val types = if (bundle) listOf("application/octet-stream", "application/zip", TYPE) else listOf(TYPE)
        for (type in types) {
            val intent = view(uri, type).setPackage(pkg)
            if (context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) == null) continue
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }
        return false
    }
}
