package dev.nostafobic.qefto

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.util.Locale

/**
 * beta51 (owner, HyperOS 4): some phone makers stop apps in the background on top of Android's own rules, which cut
 * QEFTO Cloud's connection to Telegram while QEFTO sat in recent apps. This says which maker the phone is from and
 * what to turn on there; [BackgroundGuide] shows it. Only the maker's name is read (Build), on the phone; nothing is
 * sent anywhere, and no extra permission is needed: each step opens the maker's own settings screen.
 */
internal enum class PhoneMaker(val label: String, val system: String) {
    Xiaomi("Xiaomi", "HyperOS"),
    Oppo("OPPO", "ColorOS"),
    Realme("realme", "realme UI"),
    OnePlus("OnePlus", "OxygenOS"),
    Vivo("vivo", "OriginOS"),
    Huawei("Huawei", "EMUI"),
    Honor("Honor", "MagicOS"),
    Samsung("Samsung", "One UI"),
    Transsion("Tecno, Infinix or itel", "XOS / HiOS"),
    Asus("ASUS", "ZenUI"),
    Other("", "Android");

    /** Makers known to stop apps in the background beyond Android's own rules. */
    val strict get() = this != Other

    companion object {
        fun current(): PhoneMaker = of(Build.MANUFACTURER.orEmpty(), Build.BRAND.orEmpty())

        internal fun of(manufacturer: String, brand: String): PhoneMaker {
            val names = listOf(manufacturer, brand).map { it.lowercase(Locale.ROOT).trim() }
            fun any(vararg keys: String) = names.any { name -> keys.any { name == it || name.startsWith(it) } }
            return when {
                any("xiaomi", "redmi", "poco") -> Xiaomi
                any("oneplus") -> OnePlus
                any("realme") -> Realme
                any("oppo") -> Oppo
                any("vivo", "iqoo") -> Vivo
                any("honor") -> Honor
                any("huawei") -> Huawei
                any("samsung") -> Samsung
                any("tecno", "infinix", "itel", "transsion") -> Transsion
                any("asus") -> Asus
                else -> Other
            }
        }
    }
}

/** One thing to turn on: what to do, and the screens that may hold it (tried in order; QEFTO's App info last). */
internal data class BackgroundStep(val key: String, val title: String, val how: String, val screens: List<Intent> = emptyList())

internal object BackgroundSteps {
    private fun component(pkg: String, cls: String) = Intent().setComponent(ComponentName(pkg, cls))

    fun appInfo(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    /**
     * beta88 (owner: "one-tap background permission"; approved the permission): Android's own question "Let QEFTO always
     * run in the background?", answered in one tap (needs REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).
     */
    @android.annotation.SuppressLint("BatteryLife")
    fun askUnrestricted(context: Context) = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null))

    /** What [maker] needs, in the order to do it. */
    fun of(maker: PhoneMaker, context: Context): List<BackgroundStep> {
        val pkg = context.packageName
        val info = appInfo(context)
        val recents = BackgroundStep("recents", "Lock Qefto in recent apps",
            when (maker) {
                PhoneMaker.Xiaomi -> "Open recent apps, press and hold Qefto's card, then tap the lock."
                PhoneMaker.Oppo, PhoneMaker.Realme, PhoneMaker.OnePlus -> "Open recent apps, tap ⋮ above Qefto's card (or hold it), then tap Lock."
                PhoneMaker.Vivo -> "Open recent apps and pull Qefto's card down until it shows a lock."
                PhoneMaker.Huawei, PhoneMaker.Honor -> "Open recent apps and pull Qefto's card down until it shows a lock."
                PhoneMaker.Samsung -> "Open recent apps, tap Qefto's icon above its card, then Keep open."
                else -> "Open recent apps, press and hold Qefto's card and lock it, if your phone offers that."
            })
        return when (maker) {
            PhoneMaker.Xiaomi -> listOf(
                BackgroundStep("autostart", "Turn on Autostart", "Lets Qefto start again in the background to keep the cloud connected.", listOf(
                    component("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                    component("com.miui.securitycenter", "com.miui.powercenter.PowerSettings"))),
                BackgroundStep("battery", "Battery saver: No restrictions", "On Qefto's battery page, choose No restrictions.", listOf(
                    component("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
                        .putExtra("package_name", pkg).putExtra("package_label", "Qefto"))),
                recents,
            )
            PhoneMaker.Oppo, PhoneMaker.Realme, PhoneMaker.OnePlus -> listOf(
                BackgroundStep("autostart", "Allow auto launch", "Turn Qefto on in the list of apps allowed to start on their own.", listOf(
                    component("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                    component("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                    component("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
                    component("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
                    component("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"))),
                BackgroundStep("battery", "Battery: allow background activity", "In Qefto's App info, open Battery usage and turn on Allow background activity (and Allow auto launch if shown)."),
                recents,
            )
            PhoneMaker.Vivo -> listOf(
                BackgroundStep("autostart", "Allow background start", "Turn Qefto on under Autostart or Background startup.", listOf(
                    component("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                    component("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
                    component("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"))),
                BackgroundStep("battery", "Battery: high background power use", "In Qefto's App info, open Battery and allow high background power use (or Don't restrict)."),
                recents,
            )
            PhoneMaker.Huawei, PhoneMaker.Honor -> listOf(
                BackgroundStep("autostart", "App launch: manage manually", "Find Qefto, turn off Manage automatically, then keep Auto-launch, Secondary launch and Run in background on.", listOf(
                    component("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                    component("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                    component("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
                    component("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"))),
                BackgroundStep("battery", "Battery: don't optimize", "In Qefto's App info, open Battery and choose not to optimize or restrict it."),
                recents,
            )
            PhoneMaker.Samsung -> listOf(
                BackgroundStep("battery", "Battery: Unrestricted", "In Qefto's App info, open Battery and choose Unrestricted."),
                BackgroundStep("sleeping", "Not in sleeping apps", "Settings → Battery → Background usage limits: take Qefto out of Sleeping and Deep sleeping apps, or add it to Never sleeping apps."),
                recents,
            )
            PhoneMaker.Transsion -> listOf(
                BackgroundStep("autostart", "Allow auto-start", "Turn Qefto on in Phone Master's auto-start list.", listOf(
                    component("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"))),
                BackgroundStep("battery", "Battery: don't restrict", "In Qefto's App info, open Battery and choose not to restrict it."),
                recents,
            )
            PhoneMaker.Asus -> listOf(
                BackgroundStep("autostart", "Allow auto-start", "Turn Qefto on in the Auto-start manager.", listOf(
                    component("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"),
                    component("com.asus.mobilemanager", "com.asus.mobilemanager.entry.FunctionActivity"))),
                BackgroundStep("battery", "Battery: don't restrict", "In Qefto's App info, open Battery and choose not to restrict it."),
                recents,
            )
            PhoneMaker.Other -> listOf(
                BackgroundStep("battery", "Battery: Unrestricted", "In Qefto's App info, open Battery and choose Unrestricted (or turn off optimization)."),
            )
        }.map { if (it.key == "recents") it else it.copy(screens = it.screens + info) }
    }

    /** Opens the first of [step]'s screens this phone has. False when none opened (the step is done by hand). */
    fun open(context: Context, step: BackgroundStep): Boolean = step.screens.any { intent ->
        runCatching { context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /** Whether Android itself lets QEFTO run in the background without battery limits. */
    fun unrestricted(context: Context): Boolean =
        context.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    private fun prefs(context: Context) = context.getSharedPreferences("qefto.background", Context.MODE_PRIVATE)
    /** Steps the user opened or marked done (QEFTO can't read the makers' own switches). */
    fun done(context: Context): Set<String> = prefs(context).getStringSet("done", emptySet()).orEmpty()
    fun markDone(context: Context, key: String) { prefs(context).edit().putStringSet("done", done(context) + key).apply() }
    /** The guide was finished or put off, so the Cloud home stops suggesting it (a connection problem still does). */
    fun settled(context: Context) = prefs(context).getBoolean("settled", false)
    fun settle(context: Context) { prefs(context).edit().putBoolean("settled", true).apply() }
}
