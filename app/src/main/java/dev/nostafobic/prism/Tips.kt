package dev.nostafobic.prism

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.cloud.knownIndex
import dev.nostafobic.prism.ui.shell.Destination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * 2.0.1 part 5 (the owner's item 12): tips. Now and then a small card rises above the tab bar with one thing PRISM can
 * do, and three buttons: Later (it goes, and next time that tip says it another way: [Tip.again]), Never show (that
 * tip alone, for good) and Guide (takes you there). A tip for something you already use never shows ([Tip.done], and
 * [Tips.used] where a feature is used). One at a time, picked at random; none on the first launch, the backup tip on
 * the second, then at most one a day ([Tips.GAP_MS]). You → Tips turns them off. The list went to the owner first.
 */

/** Where a tip's Guide takes you: a tab ([to], with Share's Clipboard view when [clipboard]), or You. Null: "Got it". */
internal sealed interface TipGuide {
    data class Tab(val to: Destination, val clipboard: Boolean = false) : TipGuide
    data object You : TipGuide
}

/** What a tip needs to know about the phone and PRISM, read when one is picked ([Tips.facts]). */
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
)

/** One tip: its words, its catch-up words after Later, where Guide goes, when it fits and when it's already done. */
internal class Tip(
    val id: String,
    val text: String,
    val again: String,
    val guide: TipGuide?,
    val fits: (TipFacts) -> Boolean = { true },
    val done: (TipFacts) -> Boolean = { false },
)

/** What has been said and done about tips (stored in "prism.tips"). */
internal data class TipBook(
    val never: Set<String> = emptySet(),
    val later: Set<String> = emptySet(),
    val used: Set<String> = emptySet(),
    val last: Long = 0L,
    val lastId: String? = null,
)

internal object Tips {
    /** The second launch's tip (owner: "Did you know PRISM can back up your files for you?"). */
    const val SECOND = "backup"
    /** At most one tip in this long (one a day, give or take when PRISM is opened). */
    const val GAP_MS = 20 * 60 * 60 * 1000L
    /** How long PRISM is open before a tip may come (a quick share or a notification's tap gets none). */
    const val DELAY_MS = 4_000L

    /** The owner's list (2.0.1 part 5, sent for their review first). */
    val all: List<Tip> = listOf(
        Tip(SECOND, "Did you know PRISM can back up your files for you?",
            "Still on the fence about backups? PRISM can keep your photos and videos safe in your cloud, all by itself.",
            TipGuide.Tab(Destination.CloudBackup), done = { it.backupOn }),
        Tip("storage", "Want PRISM to use less storage? Clear downloaded copies or set automatic deletion.",
            "PRISM's copies piling up? One tap clears them, or let them clear themselves.",
            TipGuide.Tab(Destination.CloudSettings), done = { it.autoClear }),
        Tip("stream", "PRISM can stream your backed-up videos and audio straight from the cloud.",
            "Your backed-up videos and songs play straight from the cloud, no download needed.",
            TipGuide.Tab(Destination.Cloud), fits = { it.cloudMedia }),
        Tip("freeUp", "Backed up already? Free up space removes the phone's copies. Your cloud keeps them safe.",
            "Still carrying copies your cloud already has? Free up space can let them go.",
            TipGuide.Tab(Destination.CloudSettings), fits = { it.backedUp }),
        Tip("safe", "Some things are just for you. The Safe keeps them behind your PIN.",
            "Got something private? The Safe is still waiting for it.",
            TipGuide.Tab(Destination.Cloud)),
        Tip("accounts", "One cloud not enough? Add up to five Telegram accounts and swipe the profile photo to switch.",
            "More accounts, same PRISM: add one and swipe between them.",
            TipGuide.You, done = { it.accounts > 1 }),
        Tip("duplicates", "Twins are cute. Duplicate files, less so. Clean finds them for you.",
            "Those duplicate files are still hiding somewhere. Want to find them?",
            TipGuide.Tab(Destination.FilesClean)),
        Tip("largeFiles", "Running low on space? Clean lists your biggest files, biggest first.",
            "Your biggest files are one tap away, if you want to see who's hogging space.",
            TipGuide.Tab(Destination.FilesClean)),
        Tip("albums", "Your photos sort themselves into albums. Tap Albums beside Images.",
            "Your albums are ready whenever you are: Images › Albums.",
            TipGuide.Tab(Destination.Files)),
        Tip("apps", "Back up your apps before you switch phones: Apps keeps their installers safe.",
            "Your apps' installers can still go to your cloud.",
            TipGuide.Tab(Destination.FilesApps)),
        Tip("share", "Send files to a phone nearby. No cable, no internet, just a pairing code.",
            "A phone nearby is still waiting for your files. Pair with a code.",
            TipGuide.Tab(Destination.HubShare)),
        Tip("clipboard", "Copy on one device, paste on another. The hub has a shared clipboard.",
            "The shared clipboard is still there for you, across your devices.",
            TipGuide.Tab(Destination.HubShare, clipboard = true)),
        Tip("broadcast", "Movie night? Go live and friends nearby watch along on their phones or browsers.",
            "Popcorn ready? Go live and everyone nearby watches together.",
            TipGuide.Tab(Destination.HubBroadcast)),
        Tip("link", "Copied a video link? Open PRISM and it offers to download it.",
            "Next time you copy a link, PRISM can grab it for you.",
            TipGuide.Tab(Destination.Download), done = { it.downloaded }),
        Tip("themes", "Fancy a new look? PRISM has 16 themes, each with its own app icon.",
            "Your next favourite theme might be one tap away.",
            TipGuide.You, done = { it.themed }),
        Tip("appLock", "Lock PRISM with your fingerprint, face or screen lock.",
            "Want PRISM locked when you're away? It takes a second.",
            TipGuide.You, done = { it.appLock }),
        Tip("zones", "In full screen, slide up or down: left for brightness, right for volume.",
            "Brightness and volume live on the sides of a full-screen video.", null),
        Tip("seek", "Swipe sideways on a video to skip through it. Quicker swipes go further.",
            "Sideways swipes skip through videos, and quicker ones go further.", null),
        Tip("minimize", "Swipe a video down to keep it playing in a little box while you look around.",
            "Videos can shrink into a little box and keep playing. Swipe one down.", null),
        Tip("sleep", "Falling asleep to a show? The player's sleep timer stops it for you.",
            "The sleep timer is in the player's ⋯ menu whenever you need it.", null),
        Tip("dragSelect", "Hold a file, then slide your finger to pick a whole run at once.",
            "Picking lots of files? Hold one and slide.", null),
    )

    fun of(id: String): Tip? = all.firstOrNull { it.id == id }

    /** The words for [tip]: its catch-up words once Later was pressed on it. */
    fun words(tip: Tip, book: TipBook): String = if (tip.id in book.later) tip.again else tip.text

    /**
     * The tip to show on launch number [launch] at [now], or null: none on the first launch, the backup tip on the second
     * (if it fits), then a random one of those that fit, no sooner than [GAP_MS] after the last, and not the last one
     * again while another fits.
     */
    fun choose(tips: List<Tip>, facts: TipFacts, book: TipBook, launch: Int, now: Long, random: kotlin.random.Random = kotlin.random.Random): Tip? {
        if (launch < 2) return null
        if (book.last > 0 && now - book.last in 0 until GAP_MS) return null
        val open = tips.filter { it.id !in book.never && it.id !in book.used && it.fits(facts) && !it.done(facts) }
        if (launch == 2) open.firstOrNull { it.id == SECOND }?.let { return it }
        val fresh = open.filter { it.id != book.lastId }.ifEmpty { open }
        return if (fresh.isEmpty()) null else fresh[random.nextInt(fresh.size)]
    }

    private fun prefs(context: Context) = context.getSharedPreferences("prism.tips", Context.MODE_PRIVATE)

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

    fun later(context: Context, tip: Tip) = add(context, "later", tip.id)
    fun never(context: Context, tip: Tip) = add(context, "never", tip.id)

    /** [tip] is on screen now. */
    fun shown(context: Context, tip: Tip, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("last", now).putString("lastId", tip.id).apply()
    }

    /** True the first time in this process: one tip is considered per run of PRISM. */
    private var considered = false
    fun considerOnce(): Boolean = !considered.also { considered = true }

    /** Counts PRISM's launches (once per process) and returns this one's number. */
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
        val ids = runCatching { dev.nostafobic.prism.cloud.CloudAccounts.all(context) }.getOrDefault(emptyList())
        val nodes = ids.flatMap { id ->
            val cloud = runCatching { dev.nostafobic.prism.cloud.Cloud.of(context, id) }.getOrNull()
            (cloud?.engine?.index ?: runCatching { cloud?.knownIndex() }.getOrNull())?.all()?.toList().orEmpty()
        }
        return TipFacts(
            backupOn = runCatching { dev.nostafobic.prism.cloud.CameraBackup.settings(context).active }.getOrDefault(false),
            autoClear = runCatching { dev.nostafobic.prism.cloud.CopiesAutoClear.enabled(context) }.getOrDefault(false),
            cloudMedia = nodes.any { !it.folder && (it.kind == dev.nostafobic.prism.cloud.CloudNode.Kind.Video || it.kind == dev.nostafobic.prism.cloud.CloudNode.Kind.Audio) },
            backedUp = nodes.any { it.source != null },
            accounts = ids.size,
            themed = prefs.dayLook != "light" || prefs.nightLook != "dark",
            appLock = AppLock.enabled(context),
            downloaded = store.downloads.value.isNotEmpty(),
        )
    }
}

/**
 * The tip card (2.0.1 part 5): a light bulb, the words, then Later, Never show and Guide (or Got it). It rises above
 * the tab bar like the mini player; a sideways swipe sends it off (as Later).
 */
@Composable
internal fun TipCard(text: String, guide: Boolean, onLater: () -> Unit, onNever: () -> Unit, onGuide: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(PrismRadius.card)
    val slide = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxWidth()
        .graphicsLayer { translationX = slide.value; alpha = (1f - abs(slide.value) / (size.width.coerceAtLeast(1f) * 0.8f)).coerceIn(0f, 1f) }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (abs(slide.value) > size.width * 0.3f) scope.launch {
                        slide.animateTo(if (slide.value > 0) size.width.toFloat() else -size.width.toFloat(), spring(stiffness = 600f)); onLater()
                    } else scope.launch { slide.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f)) }
                },
                onDragCancel = { scope.launch { slide.animateTo(0f) } },
            ) { change, dx -> change.consume(); scope.launch { slide.snapTo(slide.value + dx) } }
        }
        .semantics { paneTitle = "Tip" }
        .glass(shape, Prism.glass)
        .padding(start = PrismSpace.l, end = PrismSpace.s, top = PrismSpace.m, bottom = PrismSpace.xs),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
        Row(Modifier.padding(end = PrismSpace.s), horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(32.dp).background(PrismColors.Accent.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                PrismIcon(R.drawable.ic_lightbulb, null, size = 18.dp, tint = PrismColors.Accent)
            }
            PrismText(text, Modifier.weight(1f).padding(top = 5.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Prism.type.body, maxLines = 3)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PrismSpace.xxs, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            GlassButton("Later", onLater, kind = ButtonKind.Quiet)
            GlassButton("Never show", onNever, kind = ButtonKind.Quiet)
            GlassButton(if (guide) "Guide" else "Got it", onGuide, kind = ButtonKind.Primary)
        }
    }
}
