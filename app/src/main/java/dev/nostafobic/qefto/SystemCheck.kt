package dev.nostafobic.qefto

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import android.os.StatFs

/**
 * A quick look at the phone while the opening plays (beta28): whether it's online and how, free storage, and the
 * battery and data savers that slow QEFTO's background work. Read on the phone only; the result goes into the beta
 * log, and nothing about it leaves the phone.
 */
object SystemCheck {
    data class Report(
        val online: Boolean,
        val network: String,
        val validated: Boolean,
        val freeBytes: Long,
        val totalBytes: Long,
        val batterySaver: Boolean,
        val dataSaver: Boolean,
        val backgroundRestricted: Boolean,
    ) {
        /** Under 500 MB free: downloads and cloud transfers may fail part way. */
        val lowStorage get() = totalBytes > 0 && freeBytes < LOW_STORAGE

        /** One line for the beta log: no names, numbers or addresses, only states and sizes. */
        fun line(): String = listOf(
            if (online) "online · $network" + (if (validated) "" else " · no internet yet") else "offline",
            "storage ${gb(freeBytes)} free of ${gb(totalBytes)}" + if (lowStorage) " (low)" else "",
            "battery saver " + if (batterySaver) "on" else "off",
            "data saver " + if (dataSaver) "on" else "off",
            if (backgroundRestricted) "background restricted" else null,
            "Android ${Build.VERSION.RELEASE}",
        ).filterNotNull().joinToString(" · ")
    }

    const val LOW_STORAGE = 500L shl 20

    fun read(context: Context): Report {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val active = runCatching { connectivity?.activeNetwork }.getOrNull()
        val caps = runCatching { active?.let { connectivity?.getNetworkCapabilities(it) } }.getOrNull()
        val network = when {
            caps == null -> "unknown network"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "other network"
        }
        val stat = runCatching { StatFs(context.filesDir.path) }.getOrNull()
        val power = context.getSystemService(PowerManager::class.java)
        val activity = context.getSystemService(ActivityManager::class.java)
        return Report(
            online = active != null,
            network = network,
            validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            freeBytes = stat?.availableBytes ?: 0L,
            totalBytes = stat?.totalBytes ?: 0L,
            batterySaver = power?.isPowerSaveMode == true,
            dataSaver = runCatching { connectivity?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED }.getOrNull() == true,
            backgroundRestricted = Build.VERSION.SDK_INT >= 28 && runCatching { activity?.isBackgroundRestricted }.getOrNull() == true,
        )
    }

    /** Reads the phone and writes the result to the beta log, off the main thread. */
    fun run(context: Context) {
        val app = context.applicationContext
        Thread({
            runCatching { read(app) }
                .onSuccess { report ->
                    QeftoLog.i("system", report.line())
                    if (report.lowStorage) QeftoLog.w("system", "Storage is low: downloads and cloud transfers may fail")
                }
                .onFailure { QeftoLog.w("system", "Couldn't read the phone's state", it) }
        }, "qefto-system-check").start()
    }

    private fun gb(bytes: Long) = if (bytes >= 1L shl 30) "%.1f GB".format(java.util.Locale.ROOT, bytes / (1L shl 30).toDouble())
        else "${bytes shr 20} MB"
}
