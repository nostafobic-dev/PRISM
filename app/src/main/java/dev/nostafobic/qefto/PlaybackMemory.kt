package dev.nostafobic.qefto

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/**
 * beta89 (owner: "if I leave QEFTO in the middle of a video, it doesn't remember where I stopped … and which audio
 * track was played last time"; also chose speed per video and player settings that stay): what QEFTO's player
 * remembers, on this phone only (`qefto.playback`).
 *
 * - **Where you stopped**, per file: videos a minute or longer and audio 20 minutes or longer resume there, with a
 *   "Resumed at … · Start over" chip ([resumed]); a file you'd almost finished starts from the beginning.
 * - **The audio track you picked**, per file, and its language for other files ([AUDIO_LANGUAGE]).
 * - rc31: **the subtitle you picked**, per file ([saveSubtitle]): Off, a track of the file or a subtitle file you loaded.
 * - **The speed**: per file, and the last one you picked for files without one of their own.
 * - **Repeat and shuffle**, kept after QEFTO closes.
 *
 * A file is known by its name (the same video opened from Files, the Library or the cloud is one), and a position is
 * only used when the file is as long as it was. Files from the Safe are never remembered.
 */
internal object PlaybackMemory {
    data class Entry(val name: String, val position: Long, val duration: Long, val at: Long, val video: Boolean,
        val uri: String = "", val speed: Float? = null, val audio: String? = null,
        /** rc31: the subtitle picked for this file ([PlayerSubtitles.encode]). */
        val subtitle: String? = null,
        /** 2.1.1 (N-395): whether it's a wide video, so the player opens sideways at once ([VideoShape]). */
        val wide: Boolean? = null) {
        /** Watched to the end, or close to it (the last 5 %, at least 30 s: credits). */
        val finished get() = duration > 0 && position >= duration - maxOf(30_000L, duration / 20)
        /** How far, 0 to 1, for the thin bar on a thumbnail. */
        val progress get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        /** Where to start again: null when it's too early, finished, or too short to be worth it. */
        val resumeAt get() = position.takeIf { eligible(video, duration) && !finished && it >= MIN_POSITION }
    }

    /** Someone opened a file that was resumed: the player shows the chip for it. */
    data class Resumed(val key: String, val position: Long, val at: Long = android.os.SystemClock.uptimeMillis())

    private val resumedState = MutableStateFlow<Resumed?>(null)
    val resumed: StateFlow<Resumed?> = resumedState.asStateFlow()
    fun clearResumed() { resumedState.value = null }

    /** Bumped when anything is saved, for the screens that show progress. */
    private val versionState = MutableStateFlow(0)
    val version: StateFlow<Int> = versionState.asStateFlow()

    private var entries: LinkedHashMap<String, Entry>? = null

    fun key(name: String): String = name.trim().lowercase()

    /** The key of [item]: its name as QEFTO gave it to the player, else the last part of its address. */
    fun keyOf(item: MediaItem?): String? {
        item ?: return null
        if (SafeMedia.isSafe(item.mediaId)) return null
        val name = item.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
            ?: runCatching { Uri.parse(item.mediaId).lastPathSegment }.getOrNull()
        return name?.takeIf { it.isNotBlank() }?.let(::key)
    }

    fun eligible(video: Boolean, duration: Long) = if (video) duration >= 60_000 else duration >= 20 * 60_000L

    private fun prefs(context: Context) = context.getSharedPreferences("qefto.playback", Context.MODE_PRIVATE)

    @Synchronized
    private fun all(context: Context): LinkedHashMap<String, Entry> = entries ?: LinkedHashMap<String, Entry>().also { map ->
        runCatching {
            val json = JSONObject(prefs(context).getString("entries", null) ?: "{}")
            json.keys().forEach { k ->
                val o = json.getJSONObject(k)
                map[k] = Entry(o.optString("name", k), o.optLong("p"), o.optLong("d"), o.optLong("t"), o.optBoolean("v"), o.optString("u"),
                    o.optDouble("s", Double.NaN).takeIf { !it.isNaN() }?.toFloat(), o.optString("a").ifBlank { null }, o.optString("c").ifBlank { null },
                    if (o.has("w")) o.optBoolean("w") else null)
            }
        }
        entries = map
    }

    @Synchronized
    private fun store(context: Context) {
        val map = all(context)
        // The newest few hundred are kept.
        while (map.size > MAX_ENTRIES) map.remove(map.entries.minByOrNull { it.value.at }!!.key)
        val json = JSONObject()
        map.forEach { (k, e) ->
            json.put(k, JSONObject().put("name", e.name).put("p", e.position).put("d", e.duration).put("t", e.at).put("v", e.video).put("u", e.uri)
                .apply { e.speed?.let { put("s", it.toDouble()) }; e.audio?.let { put("a", it) }; e.subtitle?.let { put("c", it) }; e.wide?.let { put("w", it) } })
        }
        prefs(context).edit().putString("entries", json.toString()).apply()
        versionState.value++
    }

    @Synchronized
    fun entry(context: Context, key: String?): Entry? = key?.let { all(context)[it] }

    /** The entry for a file called [name], if it's as long as [durationMs] (0: unknown, any). */
    fun forFile(context: Context, name: String, durationMs: Long = 0): Entry? =
        entry(context, key(name))?.takeIf { durationMs <= 0 || it.duration <= 0 || kotlin.math.abs(it.duration - durationMs) < 3_000 }

    /** Files stopped part-way, newest first (for Continue watching). */
    @Synchronized
    fun unfinished(context: Context, video: Boolean = true): List<Entry> =
        all(context).values.filter { it.video == video && it.resumeAt != null }.sortedByDescending { it.at }

    @Synchronized
    fun update(context: Context, key: String, change: (Entry?) -> Entry?) {
        val map = all(context)
        val now = change(map[key])
        if (now == null) map.remove(key) else map[key] = now
        store(context)
    }

    /** Where [key] is now (saved every few seconds while it plays, and when it stops or moves on). */
    fun savePosition(context: Context, key: String, name: String, uri: String, position: Long, duration: Long, video: Boolean, wide: Boolean? = null) {
        if (duration <= 0 || !eligible(video, duration)) return
        update(context, key) { old ->
            // Under 10 s in, and never resumed before: nothing to remember yet.
            if (old == null && position < MIN_POSITION) null
            else (old ?: Entry(name, 0, duration, 0, video)).copy(name = name, position = position, duration = duration,
                at = System.currentTimeMillis(), video = video, uri = uri, wide = wide ?: old?.wide)
        }
    }

    fun saveSpeed(context: Context, key: String?, name: String, speed: Float) {
        prefs(context).edit().putFloat(SPEED, speed).apply()
        if (key == null) return
        update(context, key) { old -> (old ?: Entry(name, 0, 0, System.currentTimeMillis(), true)).copy(speed = speed) }
    }

    /** The audio track you picked for [key]: its language and label ("language|label"), and the language for other files. */
    fun saveAudio(context: Context, key: String?, name: String, language: String?, label: String?) {
        if (!language.isNullOrBlank() && language != "und") prefs(context).edit().putString(AUDIO_LANGUAGE, language).apply()
        if (key == null) return
        update(context, key) { old -> (old ?: Entry(name, 0, 0, System.currentTimeMillis(), true)).copy(audio = "${language.orEmpty()}|${label.orEmpty()}") }
    }

    /** rc31: the subtitle picked for [key] (Off, a track of the file, a file loaded from the phone). */
    fun saveSubtitle(context: Context, key: String?, name: String, choice: PlayerSubtitles.Choice) {
        if (key == null) return
        update(context, key) { old -> (old ?: Entry(name, 0, 0, System.currentTimeMillis(), true)).copy(subtitle = PlayerSubtitles.encode(choice)) }
    }

    /** rc31: what [saveSubtitle] kept for [key], if anything. */
    fun subtitleFor(context: Context, key: String?): PlayerSubtitles.Choice? = PlayerSubtitles.decode(entry(context, key)?.subtitle)

    fun audioLanguage(context: Context): String? = prefs(context).getString(AUDIO_LANGUAGE, null)
    fun normalSpeed(context: Context): Float = prefs(context).getFloat(SPEED, 1f)
    fun repeat(context: Context): Int = prefs(context).getInt(REPEAT, Player.REPEAT_MODE_OFF)
    fun shuffle(context: Context): Boolean = prefs(context).getBoolean(SHUFFLE, false)
    fun saveRepeat(context: Context, mode: Int) = prefs(context).edit().putInt(REPEAT, mode).apply()
    fun saveShuffle(context: Context, on: Boolean) = prefs(context).edit().putBoolean(SHUFFLE, on).apply()

    /** Settings › Forget what you watched: positions, speeds and tracks of every file (your normal speed etc. stay). */
    @Synchronized
    fun forgetAll(context: Context) {
        all(context).clear()
        store(context)
        resumedState.value = null
    }

    /** Tests: forget everything kept in memory (the saved copy is read again). */
    @Synchronized
    fun reload() { entries = null }

    /** The playback service's player starts with the speed, repeat, shuffle and audio language kept from before. */
    fun restore(context: Context, player: Player) {
        player.repeatMode = repeat(context)
        player.shuffleModeEnabled = shuffle(context)
        player.playbackParameters = PlaybackParameters(normalSpeed(context))
        audioLanguage(context)?.let { language ->
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setPreferredAudioLanguages(language).build()
        }
    }

    /**
     * The service player's listener: it saves where each file is, resumes a file where it was stopped, and puts back
     * its speed and audio track. [now] and [handler] are replaceable for tests.
     */
    class Keeper(private val context: Context, private val player: Player, private val handler: Handler = Handler(Looper.getMainLooper())) : Player.Listener {
        private var key: String? = null
        private var name = ""
        private var uri = ""
        private var tracksDone = false
        /** The speed QEFTO just set itself (its change event comes later and isn't a pick of yours). */
        private var applied: Float? = null
        private val tick = object : Runnable {
            override fun run() { save(); handler.postDelayed(this, SAVE_EVERY_MS) }
        }

        init { begin(player.currentMediaItem) }

        private fun video(): Boolean = player.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO } ||
            player.videoSize.width > 0

        /** Saves where the current file is (not while the player hasn't read its length yet). */
        fun save() {
            val k = key ?: return
            val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
            // N-390: a swipe makes many small jumps; only where it ends is worth keeping.
            if (player.playbackState == Player.STATE_IDLE || player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_SCRUBBING) return
            // The size is this file's only once it plays (a player handed a new file keeps the last one's until then).
            val size = player.videoSize.takeIf { player.isPlaying }
            savePosition(context, k, name, uri, player.currentPosition.coerceAtLeast(0), duration, video(),
                size?.let { VideoShape.wide((it.width * it.pixelWidthHeightRatio).toInt(), it.height) })
        }

        private fun begin(item: MediaItem?) {
            key = keyOf(item)
            name = item?.mediaMetadata?.title?.toString() ?: ""
            uri = item?.mediaId.orEmpty()
            tracksDone = false
            val e = entry(context, key) ?: run {
                // No speed of its own: the last speed picked.
                applySpeed(normalSpeed(context)); return
            }
            applySpeed(e.speed ?: normalSpeed(context))
            e.resumeAt?.let { at ->
                player.seekTo(at)
                resumedState.value = Resumed(key!!, at)
            }
        }

        private fun applySpeed(speed: Float) {
            if (player.playbackParameters.speed == speed) return
            applied = speed
            player.playbackParameters = PlaybackParameters(speed)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) return
            // The file that was playing: played to its end, or stopped where it was.
            val previous = key
            if (previous != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) update(context, previous) { it?.copy(position = it.duration, at = System.currentTimeMillis()) }
            begin(mediaItem)
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED) key?.let { k -> update(context, k) { it?.copy(position = it.duration, at = System.currentTimeMillis()) } }
            else if (state == Player.STATE_READY) save()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            handler.removeCallbacks(tick)
            if (isPlaying) handler.postDelayed(tick, SAVE_EVERY_MS) else save()
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) save()
        }

        override fun onPlaybackParametersChanged(parameters: PlaybackParameters) {
            if (applied == parameters.speed) { applied = null; return }
            applied = null
            saveSpeed(context, key, name, parameters.speed)
        }

        override fun onRepeatModeChanged(repeatMode: Int) = saveRepeat(context, repeatMode)
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = saveShuffle(context, shuffleModeEnabled)

        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
            if (tracksDone || tracks.groups.none { it.type == C.TRACK_TYPE_AUDIO }) return
            tracksDone = true
            // The audio track picked for this file before, by its language and label.
            val (language, label) = entry(context, key)?.audio?.split('|', limit = 2)?.let { it[0] to it.getOrElse(1) { "" } } ?: return
            pickAudio(player, language, label)
        }

        fun release() { handler.removeCallbacks(tick); save() }
    }

    /** Plays the audio track of [language] (and [label], when several share it) in [player]; false if there's none. */
    fun pickAudio(player: Player, language: String, label: String): Boolean {
        val groups = player.currentTracks.groups
        val candidates = groups.flatMapIndexed { g, group ->
            if (group.type != C.TRACK_TYPE_AUDIO) emptyList()
            else (0 until group.length).filter { group.isTrackSupported(it) }.map { t -> Triple(g, t, group.getTrackFormat(t)) }
        }
        val match = candidates.firstOrNull { (_, _, f) -> PlayerSubtitles.same(f.language, language) && f.label.orEmpty() == label }
            ?: candidates.firstOrNull { (_, _, f) -> PlayerSubtitles.same(f.language, language) }
            ?: candidates.firstOrNull { (_, _, f) -> language.isBlank() && f.label.orEmpty() == label && label.isNotBlank() }
            ?: return false
        val (g, t, _) = match
        if (groups[g].isTrackSelected(t)) return true
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(groups[g].mediaTrackGroup, t)).build()
        return true
    }

    private const val MIN_POSITION = 10_000L
    private const val MAX_ENTRIES = 400
    private const val SAVE_EVERY_MS = 5_000L
    private const val SPEED = "speed"
    private const val REPEAT = "repeat"
    private const val SHUFFLE = "shuffle"
    const val AUDIO_LANGUAGE = "audioLanguage"
}
