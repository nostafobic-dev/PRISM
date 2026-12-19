package dev.nostafobic.qefto.ui.shell

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * A page's explanation: the grey line under its big title that says what the page is for ("Paste a link, choose the
 * quality and QEFTO saves it on this phone."). [key] names the page on this phone; pages that explain the same thing
 * share one.
 */
class PageIntro(val key: String, val text: String)

/**
 * 2.1.0 part 3 (N7, the owner's "do it", N-330): a page's explanation shows until the page has been left once; after
 * that only the title is left. Live lines under a title (counts, a folder's path, the account) aren't explanations and
 * always show; the tour, empty states and the tips keep their words. Kept on this phone only ("qefto.intros").
 */
internal object PageIntros {
    private const val SEEN = "seen"

    private fun prefs(context: Context) = context.getSharedPreferences("qefto.intros", Context.MODE_PRIVATE)

    /** The pages whose explanation has been read and left. */
    fun seen(context: Context): Set<String> = prefs(context).getStringSet(SEEN, null).orEmpty()

    fun markSeen(context: Context, keys: Collection<String>) {
        if (keys.isEmpty()) return
        val p = prefs(context)
        val now = p.getStringSet(SEEN, null).orEmpty()
        if (now.containsAll(keys)) return
        p.edit().putStringSet(SEEN, now + keys).apply()
    }
}

/**
 * One visit to a page, from when it opens until it's left. An explanation shown in it keeps showing for the whole visit,
 * also when the title scrolls out of a list and back, and counts as read once the visit ends.
 */
internal class PageVisit(seen: () -> Set<String>) {
    private val seen by lazy(seen)
    private val shown = mutableSetOf<String>()

    /** Whether the page [key]'s explanation shows in this visit. */
    fun shows(key: String): Boolean = key in shown || (key !in seen).also { if (it) shown += key }

    fun shown(): Set<String> = shown.toSet()
}

/** The visit of the page around a [LargeTitle] ([QeftoPage], [QeftoLazyPage] and [QeftoLazyGridPage] give one). */
internal val LocalPageVisit = compositionLocalOf<PageVisit?> { null }

/**
 * A visit that lasts as long as the caller is on screen. Leaving it (another tab, side or page, Back) marks what it
 * explained as read; turning the phone, which rebuilds the screen, doesn't.
 */
@Composable
internal fun rememberPageVisit(): PageVisit {
    val context = LocalContext.current
    val app = context.applicationContext
    val visit = remember { PageVisit { PageIntros.seen(app) } }
    DisposableEffect(visit) {
        onDispose { if (context.activity()?.isChangingConfigurations != true) PageIntros.markSeen(app, visit.shown()) }
    }
    return visit
}

private fun Context.activity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.firstOrNull { it is Activity } as? Activity
