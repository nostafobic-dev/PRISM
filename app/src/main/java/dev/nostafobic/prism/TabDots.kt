package dev.nostafobic.prism

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * rc8 (owner: "If there's an action running in a tab or a confirmation awaits … there should be a red dot in the tab
 * bar icon … if the user navigates there, the red dot will be gone … mark receive button too"): which tabs and sections
 * show a red dot.
 *
 * A place is a tab's route ("hub-share") or a section inside it ("hub-share/receive"). [report] says what is running or
 * waiting there now, as ids; a place has a dot while it holds an id that wasn't there the last time it was on screen.
 * Going there ([Looking]) marks everything it holds as seen, and whatever finishes leaves the book by itself. Which
 * places get which ids is [DotSources] (fed from the app frame).
 */
internal object TabDots {
    private val book = MutableStateFlow(DotBook())

    /** The places that show a dot now. */
    val dots: StateFlow<DotBook> = book.asStateFlow()

    fun report(place: String, ids: Set<String>) = book.update { it.report(place, ids) }
    fun look(place: String) = book.update { it.look(place) }
    fun leave(place: String) = book.update { it.leave(place) }

    /** Tests start from an empty book. */
    internal fun reset() { book.value = DotBook(); DotSources.reset() }
}

/** The places, as one value (pure, so the rules are tested without Android). */
internal data class DotBook(
    val live: Map<String, Set<String>> = emptyMap(),
    val seen: Map<String, Set<String>> = emptyMap(),
    /** Places on screen now, counted (a page and its section can both be showing). */
    val looking: Map<String, Int> = emptyMap(),
) {
    fun dot(place: String): Boolean = (live[place].orEmpty() - seen[place].orEmpty()).isNotEmpty()

    /** True when any of [places] has a dot. */
    fun any(places: Iterable<String>): Boolean = places.any(::dot)

    fun report(place: String, ids: Set<String>): DotBook {
        // Something that finished is forgotten, so it can't light the dot when it's long gone; on screen, all is seen.
        val kept = if ((looking[place] ?: 0) > 0) ids else seen[place].orEmpty() intersect ids
        return copy(live = live + (place to ids), seen = seen + (place to kept))
    }

    fun look(place: String): DotBook =
        copy(looking = looking + (place to (looking[place] ?: 0) + 1), seen = seen + (place to live[place].orEmpty()))

    fun leave(place: String): DotBook {
        val left = (looking[place] ?: 0) - 1
        return copy(looking = if (left > 0) looking + (place to left) else looking - place)
    }
}

/** The places that get dots, and what puts one there. */
internal object DotSources {
    const val SHARE = "hub-share"
    const val SHARE_SEND = "hub-share/send"
    const val SHARE_RECEIVE = "hub-share/receive"
    const val BROADCAST = "hub-broadcast"
    const val BROADCAST_WATCH = "hub-broadcast/watch"
    const val QUEUE = "queue"
    const val BACKUP = "cloud-backup"
    const val BACKUP_ACTIVE = "cloud-backup/active"

    /** Files coming in: asking to be accepted, or arriving. */
    fun incoming(list: List<Sharing.Incoming>) {
        val ids = list.filter { it.phase.active }.map { "in:" + it.id }.toSet()
        TabDots.report(SHARE_RECEIVE, ids)
        share(receive = ids)
    }

    /** Files going out. */
    fun outgoing(list: List<Sharing.Outgoing>) {
        val ids = list.filter { it.phase.active }.map { "out:" + it.key }.toSet()
        TabDots.report(SHARE_SEND, ids)
        share(send = ids)
    }

    private var sendIds = emptySet<String>()
    private var receiveIds = emptySet<String>()

    @Synchronized
    private fun share(send: Set<String> = sendIds, receive: Set<String> = receiveIds) {
        sendIds = send; receiveIds = receive
        TabDots.report(SHARE, send + receive)
    }

    @Synchronized
    internal fun reset() { sendIds = emptySet(); receiveIds = emptySet() }

    /** A broadcast on the hub this phone joined. */
    fun broadcast(live: RoomBroadcast?) {
        val ids = setOfNotNull(live?.let { "cast:" + it.id })
        TabDots.report(BROADCAST, ids)
        TabDots.report(BROADCAST_WATCH, ids)
    }

    /** Downloads and conversions under way. */
    fun downloads(ids: Set<String>) = TabDots.report(QUEUE, ids)

    /** Cloud uploads and downloads waiting or running. */
    fun transfers(ids: Set<String>) {
        TabDots.report(BACKUP, ids)
        TabDots.report(BACKUP_ACTIVE, ids)
    }
}

/** While this is in the screen (and PRISM is in front), [place] counts as seen. */
@Composable
internal fun Looking(place: String, on: Boolean = true) {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val shown = on && state.isAtLeast(Lifecycle.State.STARTED)
    DisposableEffect(place, shown) {
        if (shown) TabDots.look(place)
        onDispose { if (shown) TabDots.leave(place) }
    }
}
