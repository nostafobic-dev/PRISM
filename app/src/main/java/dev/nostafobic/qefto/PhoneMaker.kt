package dev.nostafobic.qefto

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import java.util.Locale

/**
 * beta51 (owner, HyperOS 4): some phone makers stop apps in the background on top of Android's own rules, which cut
 * QEFTO Cloud's connection to Telegram while QEFTO sat in recent apps. This says which maker the phone is from and
 * what to turn on there; [BackgroundGuide] shows it. The maker's name is read (Build), and on Xiaomi phones whether two
 * of its switches are on for QEFTO ([MakerSwitches]), all on the phone; nothing is sent anywhere, and no extra
 * permission is needed: each step opens the maker's own settings screen.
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
    Transsion(msg("Tecno, Infinix or itel"), "XOS / HiOS"),
    Asus("ASUS", "ZenUI"),
    Meizu("Meizu", "Flyme"),
    Zte(msg("ZTE or nubia"), "MyOS"),
    Lenovo("Lenovo", "ZUI"),
    Other("", "Android");

    /** Makers known to stop apps in the background beyond Android's own rules. */
    val strict get() = this != Other

    companion object {
        fun current(): PhoneMaker = of(Build.MANUFACTURER.orEmpty(), Build.BRAND.orEmpty())

        internal fun of(manufacturer: String, brand: String): PhoneMaker {
            val names = listOf(manufacturer, brand).map { it.lowercase(Locale.ROOT).trim() }
            fun any(vararg keys: String) = names.any { name -> keys.any { name == it || name.startsWith(it) } }
            return when {
                any("xiaomi", "redmi", "poco", "blackshark") -> Xiaomi
                any("oneplus") -> OnePlus
                any("realme") -> Realme
                any("oppo") -> Oppo
                any("vivo", "iqoo") -> Vivo
                any("honor") -> Honor
                any("huawei") -> Huawei
                any("samsung") -> Samsung
                any("tecno", "infinix", "itel", "transsion") -> Transsion
                any("asus") -> Asus
                any("meizu") -> Meizu
                any("zte", "nubia", "redmagic", "red magic") -> Zte
                any("lenovo") -> Lenovo
                else -> Other
            }
        }
    }
}

/**
 * One thing to turn on: what to do, and the screens that may hold it, tried in order. A battery step's last screen is
 * QEFTO's App info, where every phone has its battery page. A list of apps allowed to start on their own ([list], as the
 * maker calls it) isn't in App info on every phone, so that step never lands there (2.1.0, 373, the owner): the maker's
 * own apps ([apps]) are searched for it instead, and if there's none the guide says what to search for in Settings.
 */
internal data class BackgroundStep(val key: String, val title: String, val how: String, val screens: List<Intent> = emptyList(),
    val list: String? = null, val apps: List<String> = emptyList())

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
        val recents = BackgroundStep("recents", tr("Lock Qefto in recent apps"),
            when (maker) {
                PhoneMaker.Xiaomi -> tr("Open recent apps, press and hold Qefto's card, then tap the lock.")
                PhoneMaker.Oppo, PhoneMaker.Realme, PhoneMaker.OnePlus -> tr("Open recent apps, tap ⋮ above Qefto's card (or hold it), then tap Lock.")
                PhoneMaker.Vivo -> tr("Open recent apps and pull Qefto's card down until it shows a lock.")
                PhoneMaker.Huawei, PhoneMaker.Honor -> tr("Open recent apps and pull Qefto's card down until it shows a lock.")
                PhoneMaker.Samsung -> tr("Open recent apps, tap Qefto's icon above its card, then Keep open.")
                else -> tr("Open recent apps, press and hold Qefto's card and lock it, if your phone offers that.")
            })
        fun autostart(title: String, how: String, list: String, vararg screens: Intent) = BackgroundStep("autostart", title, how, screens.toList(),
            list, (screens.mapNotNull { it.component?.packageName ?: it.`package` } + scanned(maker)).distinct())
        return when (maker) {
            PhoneMaker.Xiaomi -> listOf(
                autostart(tr("Turn on Autostart"), tr("Find Qefto in the list and turn it on, so it can start again and keep the cloud connected."), "Autostart",
                    component("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                    Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT).setPackage("com.miui.securitycenter")),
                BackgroundStep("battery", tr("Battery saver: No restrictions"), tr("On Qefto's battery page, choose No restrictions."), listOf(
                    component("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
                        .putExtra("package_name", pkg).putExtra("package_label", "Qefto"))),
                recents,
            )
            PhoneMaker.Oppo, PhoneMaker.Realme, PhoneMaker.OnePlus -> listOf(
                autostart(tr("Allow auto launch"), tr("Turn Qefto on in the list of apps allowed to start on their own."), "Auto launch",
                    component("com.oplus.battery", "com.oplus.startupapp.view.StartupAppListActivity"),
                    component("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
                    component("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                    component("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                    component("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
                    component("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity")),
                BackgroundStep("battery", tr("Battery: allow background activity"), tr("In Qefto's App info, open Battery usage and turn on Allow background activity (and Allow auto launch if shown).")),
                recents,
            )
            PhoneMaker.Vivo -> listOf(
                autostart(tr("Allow background start"), tr("Turn Qefto on under Autostart or Background startup."), "Autostart",
                    component("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                    component("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
                    component("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")),
                BackgroundStep("battery", tr("Battery: high background power use"), tr("In Qefto's App info, open Battery and allow high background power use (or Don't restrict).")),
                recents,
            )
            PhoneMaker.Huawei, PhoneMaker.Honor -> listOf(
                autostart(tr("App launch: manage manually"), tr("Find Qefto, turn off Manage automatically, then keep Auto-launch, Secondary launch and Run in background on."), "App launch",
                    component("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                    component("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                    component("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"),
                    component("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")),
                BackgroundStep("battery", tr("Battery: don't optimize"), tr("In Qefto's App info, open Battery and choose not to optimize or restrict it.")),
                recents,
            )
            PhoneMaker.Samsung -> listOf(
                BackgroundStep("battery", tr("Battery: Unrestricted"), tr("In Qefto's App info, open Battery and choose Unrestricted.")),
                BackgroundStep("sleeping", tr("Not in sleeping apps"), tr("Settings → Battery → Background usage limits: take Qefto out of Sleeping and Deep sleeping apps, or add it to Never sleeping apps.")),
                recents,
            )
            PhoneMaker.Transsion -> listOf(
                autostart(tr("Allow auto-start"), tr("Turn Qefto on in Phone Master's auto-start list."), "Auto-start",
                    component("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity")),
                BackgroundStep("battery", tr("Battery: don't restrict"), tr("In Qefto's App info, open Battery and choose not to restrict it.")),
                recents,
            )
            PhoneMaker.Asus -> listOf(
                autostart(tr("Allow auto-start"), tr("Turn Qefto on in the Auto-start manager."), "Auto-start",
                    component("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"),
                    component("com.asus.mobilemanager", "com.asus.mobilemanager.entry.FunctionActivity")),
                BackgroundStep("battery", tr("Battery: don't restrict"), tr("In Qefto's App info, open Battery and choose not to restrict it.")),
                recents,
            )
            PhoneMaker.Meizu -> listOf(
                autostart(tr("Let it run in the background"), tr("In Qefto's permissions, open Background management and allow it."), "Background management",
                    component("com.meizu.safe", "com.meizu.safe.permission.SmartBGActivity"),
                    Intent("com.meizu.safe.security.SHOW_APPSEC").addCategory(Intent.CATEGORY_DEFAULT).setPackage("com.meizu.safe").putExtra("packageName", pkg)),
                BackgroundStep("battery", tr("Battery: don't restrict"), tr("In Qefto's App info, open Battery and choose not to restrict it.")),
                recents,
            )
            PhoneMaker.Zte -> listOf(
                autostart(tr("Allow autostart"), tr("Turn Qefto on in the list of apps allowed to start on their own."), "Autostart",
                    component("com.zte.heartyservice", "com.zte.heartyservice.autorun.AppAutoRunManager"),
                    component("cn.nubia.security2", "cn.nubia.security.appmanage.selfstart.ui.SelfStartActivity")),
                BackgroundStep("battery", tr("Battery: don't restrict"), tr("In Qefto's App info, open Battery and choose not to restrict it.")),
                recents,
            )
            PhoneMaker.Lenovo -> listOf(
                autostart(tr("Allow autostart"), tr("Turn Qefto on in the list of apps allowed to start on their own."), "Autostart",
                    component("com.lenovo.security", "com.lenovo.security.purebackground.PureBackgroundActivity")),
                BackgroundStep("battery", tr("Battery: don't restrict"), tr("In Qefto's App info, open Battery and choose not to restrict it.")),
                recents,
            )
            PhoneMaker.Other -> listOf(
                BackgroundStep("battery", tr("Battery: Unrestricted"), tr("In Qefto's App info, open Battery and choose Unrestricted (or turn off optimization).")),
            )
        }.map { if (it.key == "recents" || it.list != null) it else it.copy(screens = it.screens + info) }
    }

    /** The maker's other apps that may hold its list of apps allowed to start on their own (named in the manifest's queries). */
    private fun scanned(maker: PhoneMaker) = when (maker) {
        PhoneMaker.Oppo, PhoneMaker.Realme, PhoneMaker.OnePlus -> listOf("com.oplus.safecenter", "com.coloros.safecenter", "com.oplus.battery", "com.coloros.oppoguardelf")
        PhoneMaker.Honor -> listOf("com.hihonor.systemmanager")
        PhoneMaker.Zte -> listOf("cn.nubia.security2", "com.zte.heartyservice")
        else -> emptyList()
    }

    /** What a list of apps allowed to start on their own is called in the makers' apps, in the end of a screen's class name. */
    private val LIST_NAMES = Regex("(auto_?(start|launch|run|boot)|self_?start|startup|chainlaunch|smartbg|purebackground)", RegexOption.IGNORE_CASE)

    /** The best of [names], screens QEFTO may open in a maker's app, for its list of apps that may start on their own: the plainest name first. */
    internal fun listScreen(names: List<String>): String? =
        names.filter { LIST_NAMES.containsMatchIn(it.substringAfterLast('.')) }.minByOrNull { it.substringAfterLast('.').length }

    /**
     * The makers rename these screens from one version to the next: where none of a step's known ones opens, the phone's
     * own app is asked which screens it has, and one named after such a list is opened.
     */
    private fun found(context: Context, step: BackgroundStep): List<Intent> = step.apps.mapNotNull { app ->
        val open = runCatching { context.packageManager.getPackageInfo(app, android.content.pm.PackageManager.GET_ACTIVITIES).activities }.getOrNull()
            .orEmpty().filter { it.exported && it.enabled && it.permission == null }.map { it.name }
        listScreen(open)?.let { component(app, it) }
    }

    /** Opens the first of [step]'s screens this phone lets QEFTO open. False when there's none: the guide says what to look for then. */
    fun open(context: Context, step: BackgroundStep): Boolean {
        fun start(intent: Intent): Boolean {
            val name = intent.component?.shortClassName ?: intent.action.orEmpty()
            return runCatching { context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onSuccess { QeftoLog.i("guide", "${step.key}: opened $name") }
                .onFailure { QeftoLog.i("guide", "${step.key}: $name didn't open (${it.javaClass.simpleName})") }.isSuccess
        }
        return step.screens.any(::start) || found(context, step).any(::start)
    }

    /** The phone's own settings, for a list QEFTO couldn't open. */
    fun openSettings(context: Context) = runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    /** Whether Android itself lets QEFTO run in the background without battery limits. */
    fun unrestricted(context: Context): Boolean =
        context.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    private fun prefs(context: Context) = context.getSharedPreferences("qefto.background", Context.MODE_PRIVATE)
    /** Steps the user opened or marked done, for the switches the phone doesn't show QEFTO ([MakerSwitches]). */
    fun done(context: Context): Set<String> = prefs(context).getStringSet("done", emptySet()).orEmpty()
    fun markDone(context: Context, key: String) { prefs(context).edit().putStringSet("done", done(context) + key).apply() }
    /** The guide was finished or put off, so the Cloud home stops suggesting it (a connection problem still does). */
    fun settled(context: Context) = prefs(context).getBoolean("settled", false)
    fun settle(context: Context) { prefs(context).edit().putBoolean("settled", true).apply() }

    /** Whether QEFTO's lock in recent apps was ever seen on this phone ([MakerSwitches.lock]). */
    fun lockSeen(context: Context) = prefs(context).getBoolean("lockSeen", false)
    fun seeLock(context: Context) { prefs(context).edit().putBoolean("lockSeen", true).apply() }
}

/** What the phone says about one of its maker's switches for QEFTO; Unknown where it doesn't say. */
internal enum class SwitchState { On, Off, Unknown }

/**
 * The makers' switches a phone lets QEFTO read (2.1.0, 373, the owner: "if Android doesn't reveal it, keep it like that.
 * If it does, then check it"). Only Xiaomi's do, neither of them documented, so whatever doesn't answer as expected is
 * [SwitchState.Unknown] and the step works as before. Read only for QEFTO itself, and nothing is kept or logged.
 */
internal object MakerSwitches {
    /** Each step's switch, by its key; a step that isn't here is Unknown. */
    fun read(maker: PhoneMaker, context: Context): Map<String, SwitchState> =
        if (maker != PhoneMaker.Xiaomi) emptyMap() else mapOf("autostart" to autostart(autostartMode(context)), "recents" to recents(context))

    /** Xiaomi keeps Autostart among Android's own per-app switches (AppOps), under a number of its own. */
    private const val XIAOMI_AUTOSTART = 10008

    @android.annotation.SuppressLint("DiscouragedPrivateApi", "PrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi")
    private fun autostartMode(context: Context): Int? = runCatching {
        val int = Int::class.javaPrimitiveType
        android.app.AppOpsManager::class.java.getMethod("checkOpNoThrow", int, int, String::class.java)
            .invoke(context.getSystemService(android.app.AppOpsManager::class.java), XIAOMI_AUTOSTART, android.os.Process.myUid(), context.packageName) as? Int
    }.getOrNull()

    /** Allowed and ignored are the switch's two answers; anything else (an error, "ask", no such number) says nothing. */
    internal fun autostart(mode: Int?) = when (mode) {
        android.app.AppOpsManager.MODE_ALLOWED -> SwitchState.On
        android.app.AppOpsManager.MODE_IGNORED -> SwitchState.Off
        else -> SwitchState.Unknown
    }

    private fun recents(context: Context): SwitchState {
        val list = runCatching { Settings.System.getString(context.contentResolver, "locked_apps") }.getOrNull()
        val state = lock(list, context.packageName, android.os.Process.myUid() / 100_000, BackgroundSteps.lockSeen(context))
        if (state == SwitchState.On) BackgroundSteps.seeLock(context)
        return state
    }

    /**
     * Whether [pkg] is locked in recent apps, from Xiaomi's own list of locked apps ([{"u": user, "pkgs": [names]}]). A
     * list without it says "off" only once it was seen in there ([seen]): a system that keeps its locks elsewhere by now
     * would otherwise call a locked app unlocked for ever.
     */
    internal fun lock(list: String?, pkg: String, user: Int, seen: Boolean): SwitchState {
        val users = runCatching { org.json.JSONArray(list.orEmpty()) }.getOrNull() ?: return SwitchState.Unknown
        val locked = (0 until users.length()).mapNotNull { users.optJSONObject(it) }.filter { it.optInt("u", 0).let { u -> u == user || u < 0 } }
            .mapNotNull { it.optJSONArray("pkgs") }.any { names -> (0 until names.length()).any { names.optString(it) == pkg } }
        return when { locked -> SwitchState.On; seen -> SwitchState.Off; else -> SwitchState.Unknown }
    }
}
