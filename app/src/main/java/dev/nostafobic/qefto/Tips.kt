package dev.nostafobic.qefto

import android.content.Context
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.TipAction
import dev.nostafobic.qefto.design.FollowTipSpot
import dev.nostafobic.qefto.design.TipAnchors
import dev.nostafobic.qefto.design.TipBody
import dev.nostafobic.qefto.design.TipInline
import dev.nostafobic.qefto.design.TipKind
import dev.nostafobic.qefto.design.SpotRoom
import dev.nostafobic.qefto.design.SpotTip
import dev.nostafobic.qefto.design.TipSpotlight
import dev.nostafobic.qefto.design.blockTouches
import dev.nostafobic.qefto.design.rememberTipReady
import dev.nostafobic.qefto.cloud.knownIndex
import dev.nostafobic.qefto.ui.shell.Destination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * 2.0.1 part 5 (the owner's item 12): tips. Now and then a small card rises above the tab bar with one thing QEFTO can
 * do, and three buttons: Later (it goes, and next time that tip says it another way: [Tip.again]), Never show (that
 * tip alone, for good) and Guide (takes you there). A tip for something you already use never shows ([Tip.done], and
 * [Tips.used] where a feature is used). One at a time, picked at random; none on the first launch, the backup tip on
 * the second, then at most one a day ([Tips.GAP_MS]). You → Tips turns them off. The list went to the owner first.
 */

/**
 * Where a tip's Guide takes you: a tab ([to], with Share's Clipboard view when [clipboard]), You, or nowhere (Here: the
 * spot is on screen already). Null: "Got it".
 */
internal sealed interface TipGuide {
    data class Tab(val to: Destination, val clipboard: Boolean = false) : TipGuide
    data object You : TipGuide
    data object Here : TipGuide
}

/** How the tab bars name their tabs for tips ([dev.nostafobic.qefto.design.tipAnchor]: "tab:" + the route). */
internal const val TAB_SPOT = "tab:"

/** One tip over the page: the spot it's on ([dev.nostafobic.qefto.design.tipAnchor]'s name) and what it says. */
internal data class TipStep(val anchor: String, val title: String, val text: String, val kind: TipKind = TipKind.Feature)

/** A floating tip shown the first time its spot is on screen. */
internal data class PageTip(val id: String, val step: TipStep)

/** What a tip needs to know about the phone and QEFTO, read when one is picked ([Tips.facts]). */
internal data class TipFacts(
    val backupOn: Boolean = false,
    val autoClear: Boolean = false,
    /** A video or song is in a cloud on this phone. */
    val cloudMedia: Boolean = false,
    /** Something in a cloud came from this phone's backup. */
    val backedUp: Boolean = false,
    val accounts: Int = 0,
    val themed: Boolean = false,
    val appLock: Boolean = false,
    val downloaded: Boolean = false,
    /** Bangla is among the phone's languages, and Qefto is in English. */
    val banglaPhone: Boolean = false,
)

/** One tip: its words, its catch-up words after Later, where Guide goes, when it fits and when it's already done. */
internal class Tip(
    val id: String,
    val title: String,
    val text: String,
    val again: String,
    val guide: TipGuide?,
    /** Its mark and colour (2.0.1 part 5b): the QEFTO mark for what QEFTO does, a bulb for a knack, i for good to know. */
    val kind: TipKind = TipKind.Feature,
    /** Where Guide's spotlight points once there (2.0.1 part 5b); none: Guide only takes you there. */
    val spot: TipStep? = null,
    val fits: (TipFacts) -> Boolean = { true },
    val done: (TipFacts) -> Boolean = { false },
    /** 2.1.1: said once, ever, with [go] on its one button. */
    val go: String? = null,
)

/** What has been said and done about tips (stored in "qefto.tips"). */
internal data class TipBook(
    val never: Set<String> = emptySet(),
    val later: Set<String> = emptySet(),
    val used: Set<String> = emptySet(),
    val last: Long = 0L,
    val lastId: String? = null,
)

internal object Tips {
    /** The second launch's tip (owner: "Did you know QEFTO can back up your files for you?"). */
    const val SECOND = "backup"
    /** 2.1.1 (N-387, the owner: "yes to the tip"): that Qefto speaks Bangla, before any other tip, once. */
    const val LANGUAGE = "language"
    /** At most one tip in this long (one a day, give or take when QEFTO is opened). */
    const val GAP_MS = 20 * 60 * 60 * 1000L

    /** The owner's list (2.0.1 part 5, sent for their review first; 2.0.1 part 5b: titles, marks, spotlights and more tips). */
    val all: List<Tip> = listOf(
        // In Bangla itself, for someone whose Qefto is still in English (an update keeps it).
        Tip(LANGUAGE, "Qefto এখন বাংলাতেও", "পুরো অ্যাপ বাংলায় ব্যবহার করতে পারবেন। ওপরে ডান দিক থেকে “You” খুলে “Language”-এ বাংলা নির্বাচন করুন।", "",
            TipGuide.You, fits = { it.banglaPhone }, go = "ভাষা বদলান"),
        Tip(SECOND, msg("Back up your phone"), msg("Did you know Qefto can back up your files for you?"),
            msg("Still on the fence about backups? Qefto can keep your photos and videos safe in your cloud, all by itself."),
            TipGuide.Tab(Destination.CloudBackup), done = { it.backupOn },
            spot = TipStep("cloud.backup", msg("Folder backup"), msg("Turn a folder on here and its new files go to your cloud by themselves."))),
        Tip("storage", msg("Use less storage"), msg("Want Qefto to use less storage? Clear downloaded copies or set automatic deletion."),
            msg("Qefto's copies piling up? One tap clears them, or let them clear themselves."),
            TipGuide.Tab(Destination.CloudSettings), kind = TipKind.Info, done = { it.autoClear }),
        Tip("stream", msg("Play from the cloud"), msg("Qefto can stream your backed-up videos and audio straight from the cloud."),
            msg("Your backed-up videos and songs play straight from the cloud, no download needed."),
            TipGuide.Tab(Destination.Cloud), fits = { it.cloudMedia }),
        Tip("freeUp", msg("Free up space"), msg("Backed up already? Free up space removes the phone's copies. Your cloud keeps them safe."),
            msg("Still carrying copies your cloud already has? Free up space can let them go."),
            TipGuide.Tab(Destination.CloudSettings), kind = TipKind.Info, fits = { it.backedUp },
            spot = TipStep("cloud.freeUp", msg("Free up space"), msg("Deletes phone files that already have an exact copy in your cloud. Bring back returns them."))),
        Tip("safe", msg("Just for you"), msg("Some things are just for you. The Safe keeps them behind your PIN."),
            msg("Got something private? The Safe is still waiting for it."),
            TipGuide.Tab(Destination.Cloud)),
        Tip("accounts", msg("More than one cloud"), msg("One cloud not enough? Add up to five Telegram accounts and swipe the profile photo to switch."),
            msg("More accounts, same Qefto: add one and swipe between them."),
            TipGuide.You, done = { it.accounts > 1 }),
        Tip("duplicates", msg("Seeing double?"), msg("Twins are cute. Duplicate files, less so. Clean finds them for you."),
            msg("Those duplicate files are still hiding somewhere. Want to find them?"),
            TipGuide.Tab(Destination.FilesClean)),
        Tip("largeFiles", msg("Who's hogging space?"), msg("Running low on space? Clean lists your biggest files, biggest first."),
            msg("Your biggest files are one tap away, if you want to see who's hogging space."),
            TipGuide.Tab(Destination.FilesClean), kind = TipKind.Info),
        Tip("albums", msg("Albums"), msg("Your photos sort themselves into albums. Tap Albums beside Images."),
            msg("Your albums are ready whenever you are: Images › Albums."),
            TipGuide.Tab(Destination.Files)),
        Tip("apps", msg("Switching phones?"), msg("Back up your apps before you switch phones: Apps keeps their installers safe."),
            msg("Your apps' installers can still go to your cloud."),
            TipGuide.Tab(Destination.FilesApps)),
        Tip("share", msg("Share nearby"), msg("Send files to a phone nearby. No cable, no internet, just a pairing code."),
            msg("A phone nearby is still waiting for your files. Pair with a code."),
            TipGuide.Tab(Destination.HubShare)),
        Tip("clipboard", msg("One clipboard"), msg("Copy on one device, paste on another. The hub has a shared clipboard."),
            msg("The shared clipboard is still there for you, across your devices."),
            TipGuide.Tab(Destination.HubShare, clipboard = true)),
        Tip("broadcast", msg("Movie night"), msg("Movie night? Go live and friends nearby watch along on their phones or browsers."),
            msg("Popcorn ready? Go live and everyone nearby watches together."),
            TipGuide.Tab(Destination.HubBroadcast)),
        Tip("link", msg("Copy, then download"), msg("Copied a video link? Open Qefto and it offers to download it."),
            msg("Next time you copy a link, Qefto can grab it for you."),
            TipGuide.Tab(Destination.Download), done = { it.downloaded }),
        Tip("themes", msg("A new look"), msg("Fancy a new look? Qefto has 16 themes, each with its own app icon."),
            msg("Your next favourite theme might be one tap away."),
            TipGuide.You, done = { it.themed }),
        Tip("appLock", msg("Lock it"), msg("Lock Qefto with your fingerprint, face or screen lock."),
            msg("Want Qefto locked when you're away? It takes a second."),
            TipGuide.You, kind = TipKind.Info, done = { it.appLock }),
        Tip("zones", msg("Brightness and volume"), msg("In full screen, slide up or down: left for brightness, right for volume."),
            msg("Brightness and volume live on the sides of a full-screen video."), null, kind = TipKind.Simple),
        Tip("seek", msg("Skip through"), msg("Swipe sideways on a video to skip through it. Quicker swipes go further."),
            msg("Sideways swipes skip through videos, and quicker ones go further."), null, kind = TipKind.Simple),
        Tip("minimize", msg("Keep it playing"), msg("Swipe a video down to keep it playing in a little box while you look around."),
            msg("Videos can shrink into a little box and keep playing. Swipe one down."), null, kind = TipKind.Simple),
        Tip("sleep", msg("Sleep timer"), msg("Falling asleep to a show? The player's sleep timer stops it for you."),
            msg("The sleep timer is in the player's ⋯ menu whenever you need it."), null, kind = TipKind.Simple),
        Tip("dragSelect", msg("Pick many at once"), msg("Hold a file, then slide your finger to pick a whole run at once."),
            msg("Picking lots of files? Hold one and slide."), null, kind = TipKind.Simple),
        // 2.0.1 part 5b (owner: "add more tips").
        Tip("search", msg("Find it fast"), msg("Know a file's name? Files › Search finds it on this phone."),
            msg("Files › Search finds any file on this phone by its name."),
            TipGuide.Tab(Destination.FilesSearch), kind = TipKind.Simple),
        Tip("cloudSearch", msg("Search your cloud"), msg("Cloud › Search finds anything in your cloud by its name."),
            msg("Looking for something in your cloud? Search it by name."),
            TipGuide.Tab(Destination.CloudSearch), fits = { it.accounts > 0 }),
        Tip("sides", msg("Four sides, one mark"), msg("Hold the Qefto mark at the top left to see all four sides."),
            msg("The Qefto mark at the top left holds all four sides. Give it a hold."),
            TipGuide.Here, spot = TipStep("top.side", msg("The Qefto mark"), msg("Hold it to see Media, Hub, Cloud and Files, then pick one."))),
        Tip("dayNight", msg("Day and night"), msg("The button at the top switches between day and night themes, or follows your phone."),
            msg("Day, night or like your phone: the switch is at the top."),
            TipGuide.Here, kind = TipKind.Simple,
            spot = TipStep("top.theme", msg("Day and night"), msg("Switch between the day and night themes here, or let Qefto follow your phone."))),
        Tip("style", msg("Your way"), msg("You › Style changes how Qefto moves and its tab bar."),
            msg("Qefto's motion and tab bar can both change in You › Style."),
            TipGuide.You),
        Tip("pull", msg("Fresh look"), msg("Pull down on a Cloud page to refresh it."),
            msg("Cloud pages refresh when you pull them down."),
            TipGuide.Tab(Destination.Cloud), kind = TipKind.Simple, fits = { it.accounts > 0 }),
        Tip("library", msg("Ready to play"), msg("Media › Library has every video and song Qefto downloaded."),
            msg("Your downloads wait in Media › Library."),
            TipGuide.Tab(Destination.Library), fits = { it.downloaded }),
    )

    /**
     * 2.0.1 part 5b: tips for a moment, said once when it happens ([say]), not picked at random: all set when a folder
     * backup first goes on. (Warnings live in their pages, as inline cards: low storage on Files' home.)
     */
    val moments: List<Tip> = listOf(
        Tip("backupOn", msg("Backup is on"), msg("New files in the folders you turned on go to your cloud by themselves, each only once."),
            "", null, kind = TipKind.Success),
    )

    /** 2.0.1 part 5b: a side's first visit walks through it with a spotlight (skippable; once per side). */
    val walks: Map<dev.nostafobic.qefto.ui.shell.Side, List<TipStep>> = mapOf(
        dev.nostafobic.qefto.ui.shell.Side.Files to listOf(
            TipStep("files.storage", msg("Storage at a glance"), msg("How much of this phone is used and free. It updates as your files change.")),
            TipStep("tab:${Destination.FilesClean.route}", msg("Clean"), msg("Finds exact duplicates and your biggest files, so you can free up space.")),
            TipStep("tab:${Destination.FilesSearch.route}", msg("Search"), msg("Find any file on this phone by its name."))),
        dev.nostafobic.qefto.ui.shell.Side.Cloud to listOf(
            TipStep("tab:${Destination.CloudBackup.route}", msg("Backup"), msg("Pick folders, and their new files go to your cloud by themselves.")),
            TipStep("tab:${Destination.CloudSearch.route}", msg("Search"), msg("Find anything in your cloud by its name."))),
        dev.nostafobic.qefto.ui.shell.Side.Hub to listOf(
            TipStep("tab:${Destination.HubShare.route}", msg("Share"), msg("Send files to a phone nearby with a pairing code. No cable, no internet.")),
            TipStep("tab:${Destination.HubBroadcast.route}", msg("Broadcast"), msg("Go live, and people nearby watch along on their phones or browsers."))),
        dev.nostafobic.qefto.ui.shell.Side.Media to listOf(
            TipStep("tab:${Destination.Queue.route}", msg("Queue"), msg("Downloads on their way and done, with their saved files.")),
            TipStep("tab:${Destination.Library.route}", msg("Library"), msg("Every video and song Qefto downloaded, ready to play."))),
    )

    /** 2.0.1 part 5b: a floating tip the first time a spot is on screen (once each). */
    val pages: List<PageTip> = listOf(
        PageTip("pageBackup", TipStep("cloud.backup", msg("Folder backup"), msg("Turn a folder on and its new files go to your cloud by themselves, each only once."), TipKind.Info)),
        PageTip("pageFreeUp", TipStep("cloud.freeUp", msg("Free up space"), msg("Deletes phone files that already have an exact copy in your cloud. Bring back returns them."), TipKind.Info)),
        PageTip("pageAlbums", TipStep("images.albums", msg("Albums"), msg("Qefto can sort your photos into albums by what's in them. Have a look."), TipKind.Simple)),
    )

    /**
     * 2.1.0 (371, N-372): how turning sides works, the first step of a new phone's first walk (it was a hint of its own,
     * drawn half a second before the walk's wait began). Seen when `Preferences.sideHint` says so, as the hint was.
     */
    val turning = TipStep("top.side", msg("Turn Qefto's sides"), msg("Hold the logo to see Media, Hub, Cloud and Files. Slide onto one and let go."))

    /** [turning]'s mark in [TipWalk.marks]. */
    const val TURNING = "turning"

    /**
     * 2.1.0 (371, N-370 (7)): everything due on [side] now, as one walk so they come in one go, or null: [turning] while it's
     * [untaught], the side's walk on its first visit (once its first spot is [there]), then the floating tips whose spots
     * are [inView]. A walk whose first spot isn't there (Files before it may see the files) comes once it is: until then
     * it's due alone, to wait for.
     */
    fun due(side: dev.nostafobic.qefto.ui.shell.Side, seen: Set<String>, untaught: Boolean, there: (String) -> Boolean, inView: (String) -> Boolean): TipWalk? {
        val id = "$WALK${side.name}"
        val own = walks[side].orEmpty().takeIf { id !in seen }.orEmpty()
        val ready = own.isNotEmpty() && there(own.first().anchor)
        val steps = mutableListOf<TipStep>()
        val marks = mutableSetOf<String>()
        if (untaught) { steps += turning; marks += TURNING }
        if (ready) { steps += own; marks += id }
        pages.filter { p -> p.id !in seen && steps.none { it.anchor == p.step.anchor } && inView(p.step.anchor) }
            .forEach { steps += it.step; marks += it.id }
        return when {
            steps.isNotEmpty() -> TipWalk(marks.joinToString("+"), steps, marks = marks)
            own.isNotEmpty() -> TipWalk(id, own, marks = setOf(id))
            else -> null
        }
    }

    fun of(id: String): Tip? = all.firstOrNull { it.id == id }

    /** The words for [tip]: its catch-up words once Later was pressed on it. */
    fun words(tip: Tip, book: TipBook): String = if (tip.id in book.later) tip.again else tip.text

    /**
     * The tip to show on launch number [launch] at [now], or null: none on the first launch, the backup tip on the second
     * (if it fits), then a random one of those that fit, no sooner than [GAP_MS] after the last, and not the last one
     * again while another fits.
     */
    fun choose(tips: List<Tip>, facts: TipFacts, book: TipBook, launch: Int, now: Long, random: kotlin.random.Random = kotlin.random.Random): Tip? {
        if (launch < 2 || tooSoon(book, now)) return null
        val open = tips.filter { it.id !in book.never && it.id !in book.used && it.fits(facts) && !it.done(facts) }
        open.firstOrNull { it.id == LANGUAGE }?.let { return it }
        if (launch == 2) open.firstOrNull { it.id == SECOND }?.let { return it }
        val fresh = open.filter { it.id != book.lastId }.ifEmpty { open }
        return if (fresh.isEmpty()) null else fresh[random.nextInt(fresh.size)]
    }

    /** Whether the last tip was less than [GAP_MS] ago. */
    fun tooSoon(book: TipBook, now: Long): Boolean = book.last > 0 && now - book.last in 0 until GAP_MS

    private fun prefs(context: Context) = context.getSharedPreferences("qefto.tips", Context.MODE_PRIVATE)

    private val onState = MutableStateFlow<Boolean?>(null)

    /** Whether tips show (You → Tips; on unless turned off). */
    fun on(context: Context): StateFlow<Boolean?> {
        if (onState.value == null) onState.value = prefs(context).getBoolean("on", true)
        return onState.asStateFlow()
    }

    fun setOn(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("on", on).apply()
        onState.value = on
    }

    fun book(context: Context): TipBook = prefs(context).let { p ->
        TipBook(p.getStringSet("never", null).orEmpty().toSet(), p.getStringSet("later", null).orEmpty().toSet(),
            p.getStringSet("used", null).orEmpty().toSet(), p.getLong("last", 0L), p.getString("lastId", null))
    }

    private fun add(context: Context, key: String, id: String) {
        val p = prefs(context)
        val now = p.getStringSet(key, null).orEmpty()
        if (id !in now) p.edit().putStringSet(key, now + id).apply()
    }

    /** Something the tip [id] is about was used, so it never shows (safe to call often, from anywhere). */
    fun used(context: Context, id: String) = add(context.applicationContext, "used", id)

    // ---- 2.0.1 part 5b: walks, floating tips, moments and inline cards -------------------------------------------

    private val seenState = MutableStateFlow<Set<String>?>(null)

    /** The walks (by side), floating tips and moments already shown, as state so the frame notices. */
    fun seen(context: Context): StateFlow<Set<String>?> {
        if (seenState.value == null) seenState.value = prefs(context).getStringSet("seen", null).orEmpty().toSet()
        return seenState.asStateFlow()
    }

    fun markSeen(context: Context, id: String) = markSeen(context, setOf(id))

    fun markSeen(context: Context, ids: Set<String>) {
        val now = seen(context).value.orEmpty()
        if (now.containsAll(ids)) return
        val next = now + ids
        prefs(context.applicationContext).edit().putStringSet("seen", next).apply()
        seenState.value = next
    }

    /** Whether any side has walked yet (You → Tips offers to show the walks again). */
    fun walked(seen: Set<String>?): Boolean = seen.orEmpty().any { it.startsWith(WALK) }

    /**
     * 2.1.0 rc3 list part 6 (owner: "yes, add Show the walks again"): forgets which sides have walked, so each side's
     * first-visit walk comes again on its next visit (the side on screen as soon as You closes). Floating tips and
     * moments stay seen.
     */
    fun walkAgain(context: Context) {
        val next = seen(context).value.orEmpty().filterNot { it.startsWith(WALK) }.toSet()
        prefs(context.applicationContext).edit().putStringSet("seen", next).apply()
        seenState.value = next
    }

    /** A walk's id in [seen]: this, then the side's name (AppChrome). */
    const val WALK = "walk:"

    /** Lets go of what's held in memory (a fresh start: tests; clearing QEFTO's data does the rest). */
    internal fun forget() { seenState.value = null; onState.value = null; saying.value = null; considered = false; launchNumber = 0 }

    /** A moment's tip waiting to be said ([moments]); the frame shows it when it's quiet. */
    val saying = MutableStateFlow<Tip?>(null)

    /** The moment [id] happened: its tip is said once, ever (not with tips off). */
    fun say(context: Context, id: String) {
        val tip = moments.firstOrNull { it.id == id } ?: return
        if (on(context).value == false || id in seen(context).value.orEmpty()) return
        saying.value = tip
    }

    /** An inline card was closed now. */
    fun closeInline(context: Context, id: String, now: Long = System.currentTimeMillis()) =
        prefs(context).edit().putLong("inline.$id", now).apply()

    /** Whether the inline card [id] shows: until it's closed; a warning ([days]) comes back that long after. */
    fun inlineOpen(context: Context, id: String, days: Int? = null, now: Long = System.currentTimeMillis()): Boolean {
        val at = prefs(context).getLong("inline.$id", 0L)
        return at == 0L || (days != null && now - at > days * 86_400_000L)
    }

    fun later(context: Context, tip: Tip) = add(context, "later", tip.id)
    fun never(context: Context, tip: Tip) = add(context, "never", tip.id)

    /** [tip] is on screen now. */
    fun shown(context: Context, tip: Tip, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("last", now).putString("lastId", tip.id).apply()
        if (tip.go != null) used(context, tip.id)
    }

    /** True the first time in this process: one tip is considered per run of QEFTO. */
    private var considered = false
    fun considerOnce(): Boolean = !considered.also { considered = true }

    /** Counts QEFTO's launches (once per process) and returns this one's number. */
    private var launchNumber = 0
    fun launched(context: Context): Int {
        if (launchNumber == 0) {
            val p = prefs(context)
            launchNumber = p.getInt("launches", 0) + 1
            p.edit().putInt("launches", launchNumber).apply()
        }
        return launchNumber
    }

    /** Reads [TipFacts] (off the main thread: it looks into the clouds' indexes). */
    fun facts(context: Context, store: GrabStore): TipFacts {
        val prefs = store.settings.value
        val ids = runCatching { dev.nostafobic.qefto.cloud.CloudAccounts.all(context) }.getOrDefault(emptyList())
        val nodes = ids.flatMap { id ->
            val cloud = runCatching { dev.nostafobic.qefto.cloud.Cloud.of(context, id) }.getOrNull()
            (cloud?.engine?.index ?: runCatching { cloud?.knownIndex() }.getOrNull())?.all()?.toList().orEmpty()
        }
        return TipFacts(
            backupOn = runCatching { dev.nostafobic.qefto.cloud.CameraBackup.settings(context).active }.getOrDefault(false),
            autoClear = runCatching { dev.nostafobic.qefto.cloud.CopiesAutoClear.enabled(context) }.getOrDefault(false),
            cloudMedia = nodes.any { !it.folder && (it.kind == dev.nostafobic.qefto.cloud.CloudNode.Kind.Video || it.kind == dev.nostafobic.qefto.cloud.CloudNode.Kind.Audio) },
            backedUp = nodes.any { it.source != null },
            accounts = ids.size,
            themed = prefs.dayLook != "light" || prefs.nightLook != "dark",
            appLock = AppLock.enabled(context),
            downloaded = store.downloads.value.isNotEmpty(),
            banglaPhone = QeftoLang.current == Lang.English &&
                context.resources.configuration.locales.let { all -> (0 until all.size()).any { all[it].language == Lang.Bangla.tag } },
        )
    }
}

/**
 * The tip card (2.0.1 part 5; 2.0.1 part 5b: the owner's design): the tip's mark, its title and words, ✕ (Later) in the
 * corner, then Never show and Guide (or Got it). A moment's tip ([Tips.moments]) has Got it only. It rises above the tab
 * bar like the mini player. 2.1.0 (371, N-370 (9)): only its buttons close it (no swipe, no timer), and they answer once
 * it's up ([rememberTipReady]). It's solid: it floats over the page with nothing blurred under it.
 */
@Composable
internal fun TipCard(tip: Tip, text: String, onLater: () -> Unit, onNever: () -> Unit, onGuide: () -> Unit, modifier: Modifier = Modifier) {
    val ready = rememberTipReady(tip.id)
    val moment = Tips.moments.any { it.id == tip.id }
    Column(modifier.fillMaxWidth()
        .blockTouches { !ready.value }
        // Touches on the card stay on it, not on the page behind.
        .pointerInput(Unit) { detectTapGestures { } }
        .semantics { paneTitle = tr("Tip") }
        .glass(RoundedCornerShape(QeftoRadius.tile), Qefto.glass, solid = true)
        .padding(start = QeftoSpace.l, end = QeftoSpace.xs, top = QeftoSpace.m, bottom = QeftoSpace.xs)) {
        TipBody(tip.kind, tr(tip.title), tr(text), onClose = onLater, closeLabel = if (moment) tr("Close tip") else tr("Later")) {
            if (!moment && tip.go == null) TipAction(tr("Never show"), onNever, strong = false)
            TipAction(tip.go ?: if (tip.guide != null && !moment) tr("Guide") else tr("Got it"), onGuide, kind = tip.kind)
        }
    }
}

/** An inline tip card ([TipInline]) that stays in its page until closed; a warning's ([days]) returns after that long. */
@Composable
internal fun InlineTip(id: String, kind: TipKind, title: String, text: String, modifier: Modifier = Modifier, days: Int? = null,
    action: String? = null, onAction: (() -> Unit)? = null) {
    val context = LocalContext.current
    val on by remember { Tips.on(context) }.collectAsState()
    var open by remember(id) { mutableStateOf(Tips.inlineOpen(context, id, days)) }
    if (on == false || !open) return
    TipInline(kind, title, text, onClose = { Tips.closeInline(context, id); open = false }, modifier, action, onAction)
}

/**
 * The tips over the page, one after the other (a side's first visit, floating tips, or Guide's spot): its steps, which one
 * shows, how long a step waits for a spot that isn't there ([patience]) and what's seen once it's over ([marks]).
 */
internal data class TipWalk(val id: String, val steps: List<TipStep>, val at: Int = 0, val patience: Long = TIP_HOLD_MS,
    val marks: Set<String> = emptySet()) {
    fun next(): TipWalk? = if (at + 1 < steps.size) copy(at = at + 1) else null
}

/** Whether the keyboard is up; changes only as it comes and goes, not with every frame it moves. */
@Composable
internal fun rememberKeyboardUp(): State<Boolean> {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    return remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
}

/**
 * The layer over the app for the tips that point at a spot (2.0.1 part 5b), at the window's corner so the spots' places
 * line up. A step whose spot isn't on screen is passed over. 2.1.0 (371, N-372): floating tips are a walk of one step, on
 * the same spotlight, so the card they're on can't be moved.
 */
@Composable
internal fun TipLayer(anchors: TipAnchors, walk: TipWalk?, onWalk: (TipWalk?) -> Unit, quiet: Boolean = true) {
    // 2.1.0 (owner after rc13, a walk's Queue tip over the sides menu): a tip waits, out of sight, while something else is
    // over the app (the sides menu, a pop-up, the hub's or the jobs' window; the keyboard, N-369), and shows again once
    // it's gone.
    val typing by rememberKeyboardUp()
    if (!quiet || typing) return
    val step = walk?.let { it.steps[it.at] }
    if (step != null) {
        // 2.1.0 (owner after rc13): its spot is measured again while whatever holds it still moves (TipAnchors.refresh).
        androidx.compose.runtime.key(step.anchor) { FollowTipSpot(anchors, step.anchor) }
        if (anchors.of(step.anchor) == null) LaunchedEffect(walk) { delay(walk.patience); if (anchors.of(step.anchor) == null) onWalk(walk.next()) }
    }
    // The owner's rc5 list, item 3: the hole is the spot itself, in its own shape (a tab's is the pill it lights in; it was
    // a 56 dp circle, rc3 list item 15).
    val gap = with(LocalDensity.current) { QeftoSpace.l.toPx() }
    TipSpotlight(anchors, step?.let { SpotTip(it.anchor, tr(it.title), tr(it.text), it.kind, walk.at, walk.steps.size, walk.id) },
        onNext = { onWalk(walk?.next()) }, onSkip = { onWalk(null) },
        room = { SpotRoom(anchors.of(Tips.turning.anchor)?.bottom ?: Float.NEGATIVE_INFINITY, anchors.topOf(TAB_SPOT) ?: Float.POSITIVE_INFINITY, gap) })
}
