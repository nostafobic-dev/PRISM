package dev.nostafobic.prism

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.text.Cue

/**
 * beta88 (owner: "the subtitles aren't working in the video player"). Two reasons, both fixed here:
 *
 * - Media3 turns a subtitle track on by itself only when the file marks it "default", and most MKVs (and anything ffmpeg
 *   makes) don't, so subtitles stayed off. Now PRISM turns one on, as VLC and MX Player do, unless you turned them off:
 *   [pick] chooses which, and the choice you make in Audio and subtitles is remembered for the next videos.
 * - Picture subtitles (PGS from Blu-rays, VobSub from DVDs, DVB) have no text, and PRISM drew only text: [CueImage]
 *   places them on the picture where the file says.
 */
internal object PlayerSubtitles {
    /** What's remembered when you pick Off: subtitles stay off until you pick a track. */
    const val OFF = "off"
    /** Remembered when you pick a track that has no language. */
    const val ANY = "any"

    /** A subtitle track the player can show: its id ("group:track"), language and whether it's "forced" (signs only). */
    data class Track(val id: String, val language: String?, val forced: Boolean = false)

    /**
     * Which of [tracks] to turn on by itself: none if [remembered] is [OFF]; else one in the language picked last time,
     * then in the phone's own languages ([phone], in order), then one without a language, then the first full track.
     */
    fun pick(tracks: List<Track>, remembered: String?, phone: List<String>): String? {
        if (tracks.isEmpty() || remembered == OFF) return null
        val wanted = listOfNotNull(remembered?.takeIf { it != ANY }) + phone
        for (language in wanted) tracks.filter { same(it.language, language) }.let { found ->
            (found.firstOrNull { !it.forced } ?: found.firstOrNull())?.let { return it.id }
        }
        tracks.firstOrNull { it.language.isNullOrBlank() || it.language == "und" }?.let { return it.id }
        return (tracks.firstOrNull { !it.forced } ?: tracks.first()).id
    }

    /** The key PRISM's player settings ("prism.player") keep the last choice under: [OFF], [ANY] or a language. */
    const val KEY = "subtitles"

    /** The phone's languages, most wanted first. */
    fun phoneLanguages(context: android.content.Context): List<String> {
        val locales = context.resources.configuration.locales
        return (0 until locales.size()).map { locales[it].language }.filter { it.isNotBlank() }.distinct()
    }

    /** What to remember when you pick a track in Audio and subtitles ([id] "group:track"; null for Off). */
    fun remembered(player: androidx.media3.common.Player, id: String?): String {
        if (id == null) return OFF
        val (g, t) = id.split(':').mapNotNull(String::toIntOrNull).takeIf { it.size == 2 } ?: return ANY
        return player.currentTracks.groups.getOrNull(g)?.takeIf { t < it.length }?.getTrackFormat(t)?.language
            ?.takeIf { it.isNotBlank() && it != "und" } ?: ANY
    }

    /**
     * Turns on [pick]'s track in [player] when the file playing has subtitles and none is on. True if it did. A file
     * whose own "default" track is on, or a choice already made, is left alone.
     */
    fun turnOn(player: androidx.media3.common.Player, remembered: String?, phone: List<String>): Boolean {
        val groups = player.currentTracks.groups
        val text = androidx.media3.common.C.TRACK_TYPE_TEXT
        if (groups.any { it.type == text && it.isSelected }) return false
        val tracks = groups.flatMapIndexed { g, group ->
            if (group.type != text) emptyList()
            else (0 until group.length).filter { group.isTrackSupported(it) }.map { t ->
                val f = group.getTrackFormat(t)
                Track("$g:$t", f.language, f.selectionFlags and androidx.media3.common.C.SELECTION_FLAG_FORCED != 0)
            }
        }
        val id = pick(tracks, remembered, phone) ?: return false
        val (g, t) = id.split(':').map(String::toInt)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(text, false)
            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(groups[g].mediaTrackGroup, t))
            .build()
        return true
    }

    /**
     * The player's own choice, made as each file's tracks are first chosen (so the first line isn't missed): subtitles
     * in the language picked last time, then the phone's languages, then ones without a language. With [remembered]
     * [OFF], subtitles are off. What that leaves unchosen, [AutoOn] picks once the tracks are known.
     */
    fun preferences(params: androidx.media3.common.TrackSelectionParameters, remembered: String?, phone: List<String>): androidx.media3.common.TrackSelectionParameters {
        val text = androidx.media3.common.C.TRACK_TYPE_TEXT
        val languages = (listOfNotNull(remembered?.takeIf { it != OFF && it != ANY }) + phone).distinct()
        return params.buildUpon()
            .setTrackTypeDisabled(text, remembered == OFF)
            .setPreferredTextLanguages(*languages.toTypedArray())
            .setSelectUndeterminedTextLanguage(true)
            .build()
    }

    /**
     * The playback service's helper: Media3 turns a track on only when the file marks it "default", and most don't, so
     * once a file's tracks are known [turnOn] runs, once per file ([remembered] and [phone] are read then).
     */
    class AutoOn(private val player: androidx.media3.common.Player, private val remembered: () -> String?, private val phone: () -> List<String>) :
        androidx.media3.common.Player.Listener {
        private var done = false
        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
            if (done || tracks.groups.none { it.type == androidx.media3.common.C.TRACK_TYPE_TEXT }) return
            done = true
            turnOn(player, remembered(), phone())
        }
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) { done = false }
    }

    /** Whether two language codes name the same language ("en", "en-US", "eng" all do). */
    fun same(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank() || a == "und" || b == "und") return false
        val x = a.substringBefore('-').substringBefore('_').lowercase()
        val y = b.substringBefore('-').substringBefore('_').lowercase()
        if (x == y) return true
        fun three(code: String) = runCatching { java.util.Locale(code).isO3Language }.getOrNull()
        return three(x)?.let { it == three(y) } == true
    }
}

/**
 * A picture subtitle and where it goes on the picture, as fractions of the video's width and height (Media3's own
 * rules for bitmap cues: [Cue.position] and [Cue.line] are where its anchor sits, [Cue.size] its width).
 */
internal class CueImage(val image: ImageBitmap, val left: Float, val top: Float, val width: Float, val height: Float) {
    companion object {
        /** [aspect]: the video's width over its height, for a cue that gives only its width. */
        fun of(cue: Cue, aspect: Float): CueImage? {
            val bitmap = cue.bitmap ?: return null
            if (bitmap.width <= 0 || bitmap.height <= 0) return null
            val width = cue.size.takeIf { it != Cue.DIMEN_UNSET && it > 0f } ?: 0.5f
            val height = cue.bitmapHeight.takeIf { it != Cue.DIMEN_UNSET && it > 0f }
                ?: (width * bitmap.height / bitmap.width * aspect)
            val position = cue.position.takeIf { it != Cue.DIMEN_UNSET } ?: 0.5f
            val positionAnchor = if (cue.position == Cue.DIMEN_UNSET) Cue.ANCHOR_TYPE_MIDDLE else cue.positionAnchor
            // Without a line, near the bottom like text subtitles.
            val line = cue.line.takeIf { it != Cue.DIMEN_UNSET && cue.lineType == Cue.LINE_TYPE_FRACTION } ?: 0.92f
            val lineAnchor = if (cue.line == Cue.DIMEN_UNSET || cue.lineType != Cue.LINE_TYPE_FRACTION) Cue.ANCHOR_TYPE_END else cue.lineAnchor
            val left = when (positionAnchor) { Cue.ANCHOR_TYPE_END -> position - width; Cue.ANCHOR_TYPE_MIDDLE -> position - width / 2; else -> position }
            val top = when (lineAnchor) { Cue.ANCHOR_TYPE_END -> line - height; Cue.ANCHOR_TYPE_MIDDLE -> line - height / 2; else -> line }
            return CueImage(bitmap.asImageBitmap(), left, top, width, height)
        }
    }
}
