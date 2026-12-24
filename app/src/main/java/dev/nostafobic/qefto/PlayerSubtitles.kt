package dev.nostafobic.qefto

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.Timeline
import androidx.media3.common.TrackGroup
import androidx.media3.common.text.Cue
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.BandwidthMeter

/**
 * beta88 (owner: "the subtitles aren't working in the video player"). Two reasons, both fixed here:
 *
 * - Media3 turns a subtitle track on by itself only when the file marks it "default", and most MKVs (and anything ffmpeg
 *   makes) don't, so subtitles stayed off. Now QEFTO turns one on, as VLC and MX Player do, unless you turned them off:
 *   [pick] chooses which, and the choice you make in Audio and subtitles is remembered for the next videos.
 * - Picture subtitles (PGS from Blu-rays, VobSub from DVDs, DVB) have no text, and QEFTO drew only text: [CueImage]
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

    /** The key QEFTO's player settings ("qefto.player") keep the last choice under: [OFF], [ANY] or a language. */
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
     * once a file's tracks are known [turnOn] runs, once per file ([remembered] and [phone] are read then). rc31: a
     * file's own pick ([own], kept by [PlaybackMemory]) comes first, whatever was turned on by itself.
     */
    class AutoOn(
        private val player: androidx.media3.common.Player, private val remembered: () -> String?, private val phone: () -> List<String>,
        private val own: () -> Choice? = { null },
    ) : androidx.media3.common.Player.Listener {
        private var done = false
        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
            if (done || tracks.groups.none { it.type == androidx.media3.common.C.TRACK_TYPE_TEXT }) return
            done = true
            own()?.let { if (restore(player, it)) return }
            turnOn(player, remembered(), phone())
        }
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) { done = false }
    }

    /**
     * rc31 (owner: "QEFTO doesn't remember which subtitle I used last time", for one video): the subtitle picked for one
     * file, put back when it's opened again. A track of the file is known by its language, label and which of the tracks
     * alike it was ([nth]: two unnamed English tracks, full and SDH); a file loaded from the phone by its address.
     */
    sealed interface Choice {
        data object Off : Choice
        data class Track(val language: String, val label: String, val nth: Int) : Choice
        data class File(val uri: String, val mime: String, val label: String) : Choice
    }

    /** [choice] as kept in [PlaybackMemory] (a small JSON object). */
    fun encode(choice: Choice): String = org.json.JSONObject().apply {
        when (choice) {
            Choice.Off -> put("k", "off")
            is Choice.Track -> put("k", "track").put("l", choice.language).put("n", choice.label).put("i", choice.nth)
            is Choice.File -> put("k", "file").put("u", choice.uri).put("m", choice.mime).put("n", choice.label)
        }
    }.toString()

    /** What [encode] wrote, or null for anything else. */
    fun decode(text: String?): Choice? = runCatching {
        val o = org.json.JSONObject(text ?: return null)
        when (o.optString("k")) {
            "off" -> Choice.Off
            "track" -> Choice.Track(o.optString("l"), o.optString("n"), o.optInt("i"))
            "file" -> Choice.File(o.getString("u"), o.optString("m"), o.optString("n")).takeIf { it.uri.isNotBlank() }
            else -> null
        }
    }.getOrNull()

    /** The playable subtitle tracks of [player]'s file, in order: ("group:track", its format). */
    private fun textTracks(player: androidx.media3.common.Player): List<Pair<String, androidx.media3.common.Format>> =
        player.currentTracks.groups.flatMapIndexed { g, group ->
            if (group.type != androidx.media3.common.C.TRACK_TYPE_TEXT) emptyList()
            else (0 until group.length).filter { group.isTrackSupported(it) }.map { t -> "$g:$t" to group.getTrackFormat(t) }
        }

    private fun language(format: androidx.media3.common.Format) = format.language?.takeIf { it.isNotBlank() && it != "und" }.orEmpty()
    private fun alike(format: androidx.media3.common.Format, language: String, label: String) =
        (if (language.isEmpty()) language(format).isEmpty() else same(format.language, language)) && format.label.orEmpty() == label

    /** The [Choice] that picking [id] ("group:track"; null for Off) in [player]'s file makes. */
    fun choiceOf(player: androidx.media3.common.Player, id: String?): Choice? {
        if (id == null) return Choice.Off
        val tracks = textTracks(player)
        val format = tracks.firstOrNull { it.first == id }?.second ?: return null
        val language = language(format)
        val label = format.label.orEmpty()
        val nth = tracks.filter { alike(it.second, language, label) }.indexOfFirst { it.first == id }.coerceAtLeast(0)
        return Choice.Track(language, label, nth)
    }

    /** The track [choice] names in [tracks] ("group:track"), or null when the file has none like it. */
    fun find(tracks: List<Pair<String, androidx.media3.common.Format>>, choice: Choice): String? = when (choice) {
        Choice.Off -> null
        is Choice.Track -> tracks.filter { alike(it.second, choice.language, choice.label) }.let { it.getOrNull(choice.nth) ?: it.firstOrNull() }?.first
        is Choice.File -> tracks.firstOrNull { it.second.label == choice.label }?.first
    }

    /** Shows [choice] in [player]: Off turns subtitles off, a track is chosen. False if the file has no such track. */
    fun restore(player: androidx.media3.common.Player, choice: Choice): Boolean {
        val text = androidx.media3.common.C.TRACK_TYPE_TEXT
        if (choice == Choice.Off) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverridesOfType(text).setTrackTypeDisabled(text, true).build()
            return true
        }
        val id = find(textTracks(player), choice) ?: return false
        val (g, t) = id.split(':').map(String::toInt)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(text, false)
            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(player.currentTracks.groups[g].mediaTrackGroup, t))
            .build()
        return true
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
 * 2.1.1 (the owner, with a recording and a log: "I play long video from continue watching. Both, from cloud and files side";
 * N-391): the file's own tracks are always the ones played.
 *
 * A film with picture subtitles played the first time, and stopped at once each time after. The player's screen reaches the
 * player through Media3's controller, which hands the track picked back as a copy, and the copy leaves out how a subtitle's
 * lines follow each other (Media3 1.9.0: Format's bundle has no cueReplacementBehavior, and its equals doesn't look at it). The next time the file
 * opened, its picture subtitles were played by that copy, as text ones, which must say how long each line stays; picture
 * ones, and an MP4's text ones, don't, and the whole player stopped with an error. Now a track picked is only used to find the file's own.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class OwnTracks private constructor(context: android.content.Context, private val own: Own) : DefaultTrackSelector(context, own) {
    constructor(context: android.content.Context) : this(context, Own())

    override fun selectAllTracks(mappedTrackInfo: MappedTrackInfo, rendererFormatSupports: Array<out Array<IntArray>>,
        rendererMixedMimeTypeAdaptationSupports: IntArray, params: Parameters): Array<ExoTrackSelection.Definition?> {
        // Called just before the choices are made, on the same thread.
        own.groups = (0 until mappedTrackInfo.rendererCount).flatMap { r -> mappedTrackInfo.getTrackGroups(r).let { all -> (0 until all.length).map(all::get) } }
        return super.selectAllTracks(mappedTrackInfo, rendererFormatSupports, rendererMixedMimeTypeAdaptationSupports, params)
    }

    class Own(private val made: ExoTrackSelection.Factory = AdaptiveTrackSelection.Factory()) : ExoTrackSelection.Factory {
        var groups: List<TrackGroup> = emptyList()

        override fun createTrackSelections(definitions: Array<out ExoTrackSelection.Definition?>, bandwidthMeter: BandwidthMeter,
            mediaPeriodId: MediaSource.MediaPeriodId, timeline: Timeline): Array<ExoTrackSelection?> =
            made.createTrackSelections(Array(definitions.size) { i ->
                definitions[i]?.let { d -> groups.firstOrNull { it == d.group }?.takeIf { it !== d.group }?.let { ExoTrackSelection.Definition(it, d.tracks, d.type) } ?: d }
            }, bandwidthMeter, mediaPeriodId, timeline)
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
