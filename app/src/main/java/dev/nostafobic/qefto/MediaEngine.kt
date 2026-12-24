package dev.nostafobic.qefto

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import dev.nostafobic.qefto.design.msg
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URL
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val CAPTION_LIMIT = 12
private const val CAPTION_BYTES = 12L * 1024 * 1024

object CaptionTiming {
    fun retryAt(header: String?, now: Long, attempt: Int): Long {
        val seconds = header?.trim()?.toLongOrNull()?.coerceIn(0, 86400)?.times(1000)
        val date = header?.let {
            runCatching { ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
        }
        return (seconds?.let { now + it } ?: date ?: (now + (20_000L shl attempt.coerceIn(0, 4))))
            .coerceAtLeast(now + 1_000L)
    }
}

class CaptionDelay(val until: Long) : IOException(msg("The site is rate-limiting subtitles."))

object MediaEngine {
    private data class Cached(val media: MediaDetails, val at: Long)
    private val infoCache = ConcurrentHashMap<String, Cached>()
    private val captionsAfter = ConcurrentHashMap<String, Long>()
    private val runningFFmpeg = ConcurrentHashMap<String, Process>()
    private val cancelled = ConcurrentHashMap.newKeySet<String>()
    private const val CACHE_MS = 8 * 60_000L

    private fun init(context: Context) {
        try {
            YoutubeDL.init(context.applicationContext)
            FFmpeg.init(context.applicationContext)
        } catch (e: LinkageError) {
            // rc39 (N-313): a part of the engine missing from the build (a class or constructor R8 left out, as rc36–38's
            // unpacking did) is an error the screen shows, not QEFTO closing. The log keeps the cause.
            QeftoLog.e("engine", "The engine couldn't start", e)
            throw IllegalStateException(msg("The download engine couldn't start on this phone. Tap your photo at the top, then Share log, so it can be fixed."), e)
        }
    }

    @Volatile private var warmed = false

    /**
     * Gets the engine ready while the Download screen is open (beta36): unpacks it if needed and runs it once
     * (`--version`, no network), so Python and yt-dlp are already in memory when Analyze is tapped. Once per launch.
     */
    fun warmUp(context: Context) {
        if (warmed) return
        warmed = true
        thread(name = "engine-warm-up", isDaemon = true, priority = Thread.MIN_PRIORITY) {
            runCatching { init(context); YoutubeDL.version(context.applicationContext) }
                .onFailure { e -> warmed = false; QeftoLog.w("engine", "Warm-up failed: ${e.javaClass.simpleName}") }
        }
    }

    /** yt-dlp's own cache (beta36): YouTube's player code and solved signature puzzles, kept between runs. */
    private fun cacheDir(context: Context) = File(context.cacheDir, "yt-dlp").apply { mkdirs() }

    /**
     * The analysis JSON of the last few links (beta36), so a download right after Analyze starts from it
     * (`--load-info-json`) instead of reading the page again. Only a few are kept: each is a few hundred kB.
     */
    private data class Info(val json: String, val at: Long, val ipVersion: Int = 0)
    private val infoJson = object : LinkedHashMap<String, Info>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Info>?) = size > 3
    }
    private const val INFO_REUSE_MS = 20 * 60_000L

    internal fun request(context: Context, url: String, useCookies: Boolean, playlist: Boolean = false, info: File? = null): YoutubeDLRequest {
        val normalized = normalizedLink(url) ?: error(msg("Enter a valid video or audio link."))
        // beta36: from a saved analysis, yt-dlp takes no link: it reads everything from the file.
        val base = if (info != null) YoutubeDLRequest(emptyList<String>()).addOption("--load-info-json", info.absolutePath) else YoutubeDLRequest(normalized)
        return base.apply {
            if (!playlist) addOption("--no-playlist")
            addOption("--socket-timeout", 18)
            addOption("--extractor-retries", 1)
            addOption("--no-colors")
            // beta36: without this the library adds --no-cache-dir, so every run fetched YouTube's player code again.
            addOption("--cache-dir", cacheDir(context).absolutePath)
            val cookies = context.filesDir.resolve("cookies.txt")
            if (!useCookies) addOption("--use-extractors", "default,-generic")
            if (useCookies && cookies.isFile) addOption("--cookies", cookies.absolutePath)
        }
    }

    /**
     * Lists a playlist or channel without fetching each video (fast), up to [Playlists.LIMIT] items, [from] a place in it on
     * (375: yt-dlp pages through the ones before it again, so the next 300 take a few seconds longer to start). 374: [part] gets what
     * has come so far, from the first page on and then a few times a second ([Playlists.Reading]): a channel's 300 took nine
     * seconds on the owner's phone before the first one showed. [stopListing] with the same [id] ends it with what it has;
     * so does a site that stops answering half way. Nothing found is an error only at the start of a list.
     */
    fun analyzePlaylist(context: Context, url: String, id: String, from: Int = 1, part: (PlaylistDetails) -> Unit = {}): PlaylistDetails {
        init(context)
        val target = Playlists.normalize(url)
        val reading = Playlists.Reading(target, from)
        val task = request(context, target, useCookies = true, playlist = true).apply {
            addOption("--flat-playlist")
            addOption("--lazy-playlist")
            addOption("--playlist-items", Playlists.places(from))
            addOption("--print", Playlists.LINE)
        }
        var told = 0L
        try {
            YoutubeDL.execute(task, processId = id, redirectErrorStream = false) { _, _, line ->
                val now = android.os.SystemClock.elapsedRealtime()
                // A page's items come within a few ms; the first look waits for them, so the list opens a page long.
                if (reading.take(line) && reading.size >= FIRST_PART && now - told >= PART_MS) { told = now; part(reading.details()) }
            }
        } catch (e: Exception) {
            if (e is InterruptedException || (reading.size == 0 && from == 1)) throw e
            val stopped = listings.remove(id)
            return reading.details(stopped = true, trouble = if (stopped) "" else userError(e))
        } finally { listings.remove(id) }
        if (reading.size == 0 && from == 1) throw IOException(msg("No videos were found at this link."))
        return reading.details()
    }

    /** Listings the user stopped, so an ended process isn't told as trouble. */
    private val listings: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun stopListing(id: String) {
        listings += id
        runCatching { YoutubeDL.destroyProcessById(id) }
    }

    private const val FIRST_PART = 10
    private const val PART_MS = 300L

    /** Saves the chosen subtitle tracks as files (no video), into the Subtitles folder. Returns saved names. */
    fun saveSubtitles(context: Context, media: MediaDetails, keys: Collection<String>, destination: Destination): List<String> {
        val tracks = media.captions.filter { it.key in keys }.ifEmpty { throw IOException(msg("Choose at least one subtitle track.")) }
        val work = File(context.cacheDir, "subs-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        try {
            return tracks.map { track ->
                val file = File(work, "${track.code}.${track.ext}")
                val got = fetchCaption(context, media.url, true, track, file, "subs-${track.key}")
                GrabFiles.publish(context, got, destination.copy(section = "Subtitles"),
                    "${sanitizeName(media.title)}.${track.code}.${got.extension.ifBlank { track.ext }}").name
            }
        } finally { work.deleteRecursively() }
    }

    /** Analyses running now, so asking again for the same link waits for it instead of starting another (beta36). */
    private val running = ConcurrentHashMap<String, java.util.concurrent.CompletableFuture<MediaDetails>>()

    fun analyze(context: Context, url: String, fresh: Boolean = false, useCookies: Boolean = true): MediaDetails {
        val cacheKey = "$useCookies:$url"
        if (!fresh) infoCache[cacheKey]?.let { if (System.currentTimeMillis() - it.at < CACHE_MS) return it.media }
        val mine = java.util.concurrent.CompletableFuture<MediaDetails>()
        val other = running.putIfAbsent(cacheKey, mine)
        if (other != null) return try { other.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e }
        try {
            return analyzeNow(context, url, useCookies, cacheKey).also { mine.complete(it) }
        } catch (e: Throwable) {
            mine.completeExceptionally(e); throw e
        } finally { running.remove(cacheKey, mine) }
    }

    private fun analyzeNow(context: Context, url: String, useCookies: Boolean, cacheKey: String): MediaDetails {
        // beta37: YouTube videos are read in QEFTO's own process first (FastYouTube); yt-dlp if that can't.
        val target = normalizedLink(url) ?: url
        if (FastYouTube.handles(target)) {
            val started = System.currentTimeMillis()
            try {
                val fast = FastYouTube.analyze(target)
                synchronized(infoJson) { infoJson[cacheKey] = Info(fast.infoJson, System.currentTimeMillis(), fast.ipVersion) }
                val result = fast.media.copy(url = url)
                infoCache[cacheKey] = Cached(result, System.currentTimeMillis())
                QeftoLog.i("analyze", "YouTube link read in-process in ${System.currentTimeMillis() - started} ms")
                return result
            } catch (e: Throwable) {
                if (e is InterruptedException) throw e
                QeftoLog.w("analyze", "In-process YouTube reader couldn't (${e.javaClass.simpleName}: ${e.message?.take(160)}); using yt-dlp")
            }
        }
        init(context)
        val task = request(context, url, useCookies).apply {
            addOption("--dump-single-json")
            addOption("--skip-download")
        }
        val text = YoutubeDL.execute(task, processId = null, redirectErrorStream = false).out
        var j = JSONObject(text.lineSequence().lastOrNull { it.trimStart().startsWith('{') }
            ?: throw IOException(msg("The site returned no media details.")))
        if (j.optString("_type") == "playlist") {
            j = j.optJSONArray("entries")?.optJSONObject(0) ?: throw IOException(msg("Paste a link to one video."))
            synchronized(infoJson) { infoJson[cacheKey] = Info(j.toString(), System.currentTimeMillis()) }
        } else {
            val raw = text.lineSequence().last { it.trimStart().startsWith('{') }
            synchronized(infoJson) { infoJson[cacheKey] = Info(raw, System.currentTimeMillis()) }
        }
        val formats = j.optJSONArray("formats")?.objects().orEmpty().ifEmpty { listOf(j) }
        val supportedVideo = setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "ts", "flv")
        val videos = formats.filter {
            it.optString("vcodec") != "none" &&
                (it.optString("vcodec").isNotBlank() || it.optInt("height") > 0 || it.optString("ext") in supportedVideo)
        }
        val languages = formats.filter {
            it.optString("acodec") !in listOf("", "none") && it.optString("vcodec") in listOf("", "none")
        }.map { it.optString("language") }.filter { it.isNotBlank() }.distinct()

        val headers = headerMap(j.optJSONObject("http_headers"))
        val manual = readCaptions(j.optJSONObject("subtitles"), headers, false)
        val automatic = readCaptions(j.optJSONObject("automatic_captions"), headers, true)
        val nativeAuto = automatic.filter {
            it.code.endsWith("-orig") || it.code == j.optString("language") || it.code == "en"
        }.ifEmpty { automatic.take(8) }
        val result = MediaDetails(url, j.optString("title", "Untitled"),
            j.optString("artist").ifBlank { j.optString("channel").ifBlank { j.optString("uploader") } },
            j.optDouble("duration", 0.0).toLong().coerceAtLeast(0), j.optString("thumbnail"),
            videos.isNotEmpty(), videos.map { it.optInt("height") }.filter { it > 0 }.distinct().sortedDescending(),
            languages, (manual + nativeAuto).take(90))
        if (infoCache.size > 40) infoCache.entries.removeIf { System.currentTimeMillis() - it.value.at >= CACHE_MS }
        if (infoCache.size > 40) infoCache.keys.firstOrNull()?.let { infoCache.remove(it) }
        infoCache[cacheKey] = Cached(result, System.currentTimeMillis())
        return result
    }

    private fun headerMap(j: JSONObject?): Map<String, String> = if (j == null) emptyMap()
    else j.keys().asSequence().associateWith { j.optString(it) }

    private fun readCaptions(data: JSONObject?, headers: Map<String, String>, auto: Boolean): List<CaptionTrack> {
        if (data == null) return emptyList()
        val extensions = listOf("srt", "vtt", "ass")
        return data.keys().asSequence().filterNot { it == "live_chat" }.mapNotNull { code ->
            val candidates = data.optJSONArray(code)?.objects().orEmpty()
            val selected = extensions.firstNotNullOfOrNull { ext ->
                candidates.firstOrNull { it.optString("ext") == ext && it.optString("url").startsWith("http") }
            } ?: return@mapNotNull null
            val plain = code.removeSuffix("-orig")
            val locale = Locale.forLanguageTag(plain)
            val label = selected.optString("name").ifBlank { locale.getDisplayName(Locale.getDefault()).ifBlank { plain } }
            val iso = runCatching { locale.isO3Language }.getOrDefault(plain.take(3))
            CaptionTrack((if (auto) "auto:" else "manual:") + code, code, label, iso, selected.getString("url"),
                selected.getString("ext"), auto, headers + headerMap(selected.optJSONObject("http_headers")))
        }.toList()
    }

    /** Jobs the user stopped (rc7): they leave the queue instead of showing under Failed. */
    private val stoppedByUser = ConcurrentHashMap.newKeySet<String>()

    /** Stops job [id]: yt-dlp, or FFmpeg (graceful first, forced after 1 s). Safe to call from any thread. */
    fun cancel(id: String, byUser: Boolean = true) {
        if (byUser) stoppedByUser.add(id)
        cancelled.add(id)
        runCatching { YoutubeDL.destroyProcessById(id) }
        runningFFmpeg[id]?.let { process ->
            process.destroy()
            thread(name = "ffmpeg-kill") { if (!process.waitFor(1, TimeUnit.SECONDS)) process.destroyForcibly() }
        }
    }

    private fun checkCancelled(id: String) {
        if (id in cancelled || Thread.currentThread().isInterrupted) throw CancellationException()
    }

    private val downloadLock = Any()
    fun download(context: Context, job: DownloadJob, store: GrabStore) = synchronized(downloadLock) {
        if (store.get(job.id)?.state == JobState.QUEUED) performDownload(context, job, store)
    }
    private fun performDownload(context: Context, job: DownloadJob, store: GrabStore) {
        val work = File(context.cacheDir, "download-${job.id}")
        var plan = job.plan
        try {
            checkCancelled(job.id)
            if (plan.title.isBlank()) {
                store.update(job.id) { it.copy(state = JobState.PROCESSING, status = msg("Reading shared link")) }
                val media = analyze(context, plan.url, useCookies = plan.useCookies)
                plan = plan.copy(title = media.title, image = media.thumbnail)
                store.update(job.id) { it.copy(plan = plan) }
            }
            GrabFiles.validate(context, plan.destination)
            check(work.mkdirs() || work.isDirectory) { msg("Couldn't create space for the download.") }
            init(context)
            // beta36: start from the analysis made a moment ago instead of reading the page again; if its links have
            // expired (or anything else goes wrong before the download begins), read the page as before.
            val analysis = synchronized(infoJson) { infoJson["${plan.useCookies}:${plan.url}"] }?.takeIf { System.currentTimeMillis() - it.at < INFO_REUSE_MS }
            val infoFile = analysis?.let { File(work, "info.json").apply { writeText(it.json) } }
            var fromInfo = infoFile != null
            /** [thumbnail] false drops yt-dlp's cover steps, for a retry when they broke before the download began. */
            fun request(thumbnail: Boolean) = request(context, plan.url, plan.useCookies, info = if (fromInfo) infoFile else null).apply {
                // beta37: links read in QEFTO's own process are tied to an IPv4 or IPv6 address; download over the same kind.
                if (fromInfo) when (analysis?.ipVersion) { 4 -> addOption("--force-ipv4"); 6 -> addOption("--force-ipv6") }
                addOption("--newline")
                addOption("--no-simulate")
                // beta37: sites that send videos as many small pieces (HLS/DASH) download four pieces at a time.
                addOption("--concurrent-fragments", 4)
                addOption("--windows-filenames")
                addOption("--output", File(work, "media.%(ext)s").absolutePath)
                addOption("--embed-metadata")
                val language = plan.language.replace(Regex("[^A-Za-z0-9_-]"), "")
                val audioMatch = if (language.isNotEmpty()) "ba[language=$language]" else "ba"
                if (plan.audio) {
                    addOption("-f", "$audioMatch/ba/b")
                    addOption("-x")
                    addOption("--audio-format", plan.format)
                    if (plan.format in setOf("mp3", "m4a", "opus")) {
                        addOption("--audio-quality", if (plan.bitrate.isBlank()) "0" else "${plan.bitrate}K")
                    }
                } else {
                    val limit = if (plan.height > 0) "[height<=${plan.height}]" else ""
                    addOption("-f", "bv*$limit+$audioMatch/bv*$limit+ba/b$limit")
                    addOption("--merge-output-format", plan.format)
                    addOption("--remux-video", plan.format)
                    if (plan.format == "mp4") addOption("--format-sort", "res,vcodec:h264,acodec:aac")
                }
                if (thumbnail) {
                    if (plan.format != "wav") addOption("--embed-thumbnail")
                    // Songs keep the image yt-dlp fetched, for checking the cover and for QEFTO's own thumbnail.
                    if (plan.audio) addOption("--write-thumbnail")
                    addOption("--convert-thumbnails", "jpg")
                }
            }
            store.update(job.id) { it.copy(state = JobState.DOWNLOADING, status = msg("Connecting to source")) }
            val tracker = DownloadTracker(plan.format)
            var lastUpdate = 0L
            var phase = ""
            var downloaded = false
            fun run(thumbnail: Boolean) = YoutubeDL.execute(request(thumbnail), processId = job.id, redirectErrorStream = false) { _, _, line ->
                if (job.id in cancelled) return@execute
                when (val event = tracker.read(line)) {
                    is DownloadEvent.Phase -> if (event.status != phase) {
                        phase = event.status
                        store.update(job.id) { it.copy(state = JobState.PROCESSING, status = event.status) }
                    }
                    is DownloadEvent.Progress -> {
                        phase = ""
                        downloaded = true
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate >= 650 || event.percent >= 100f) {
                            lastUpdate = now
                            store.update(job.id) {
                                it.copy(state = JobState.DOWNLOADING, percent = event.percent, speed = event.speed, eta = event.eta,
                                    done = event.done, size = event.size,
                                    status = event.detail.ifBlank { msg("Downloading media") })
                            }
                        }
                    }
                    null -> Unit
                }
            }
            fun output() = work.listFiles()?.filter { it.isFile && it.nameWithoutExtension == "media" }
                ?.firstOrNull { it.extension.equals(plan.format, true) }
            fun runAll() {
                try {
                    run(thumbnail = true)
                } catch (error: YoutubeDLException) {
                    checkCancelled(job.id)
                    when {
                        // The cover or tag step failed after the media was finished; those steps never touch the media
                        // file until they succeed, so it is complete. The cover is checked again below.
                        output() != null && phase in setOf(DownloadTracker.COVER, DownloadTracker.DETAILS) -> Unit
                        // Converting the thumbnail runs before the download starts and stops it when it fails.
                        !downloaded && phase == DownloadTracker.COVER -> run(thumbnail = false)
                        else -> throw error
                    }
                }
            }
            try {
                runAll()
            } catch (error: YoutubeDLException) {
                checkCancelled(job.id)
                if (!fromInfo || downloaded || output() != null) throw error
                QeftoLog.w("download", "Starting from the saved analysis failed; reading the page again")
                fromInfo = false; phase = ""
                runAll()
            }
            checkCancelled(job.id)
            var source = output() ?: throw IOException(msg("The download produced no {} file.", plan.format.uppercase()))
            // beta44: a video that arrived in pieces without an index (often a live stream's replay) is saved with one,
            // so the player can jump in it. Nothing is re-encoded; if this fails, the video is saved as it came.
            if (!plan.audio && MediaIndex.seekable(source) == false) {
                store.update(job.id) { it.copy(state = JobState.PROCESSING, status = msg("Adding an index for seeking")) }
                val indexed = File(work, "indexed.${source.extension}")
                try {
                    index(context, job.id, source, indexed, 0) {}
                    source.delete(); source = indexed
                } catch (e: Exception) {
                    checkCancelled(job.id)
                    if (e is CancellationException) throw e
                    QeftoLog.w("download", "Couldn't add an index: ${e.javaClass.simpleName}")
                    indexed.delete()
                }
            }
            var cover: File? = null
            var coverNote = ""
            if (plan.audio) {
                store.update(job.id) { it.copy(state = JobState.PROCESSING, status = msg("Checking cover art")) }
                val art = artwork(context, job.id, plan, source, work)
                source = art.audio
                cover = art.companion
                coverNote = when {
                    cover == null -> " · " + msg("No cover art")
                    !art.embedded -> " · " + msg("Cover shown in Qefto only")
                    else -> ""
                }
            }
            var finished = source
            var missing = false
            var retryAt = 0L
            var subtitleStatus = ""
            if (!plan.audio && plan.captionKeys.isNotEmpty()) {
                store.update(job.id) { it.copy(state = JobState.PROCESSING, status = msg("Adding selected subtitles")) }
                try {
                    finished = withCaptions(context, job, source, work)
                } catch (e: Exception) {
                    checkCancelled(job.id)
                    missing = true
                    if (e is CaptionDelay) retryAt = e.until
                    subtitleStatus = " · " + if (e is CaptionDelay) msg("Subtitles delayed") else msg("Subtitles unavailable")
                }
            }
            checkCancelled(job.id)
            store.update(job.id) { it.copy(state = JobState.PROCESSING, status = msg("Saving file")) }
            val saved = GrabFiles.publish(context, finished, plan.destination, "${sanitizeName(plan.title)}.${plan.format}")
            val kept = cover?.let { Artwork.keep(context, saved.uri.toString(), it) }
            store.update(job.id) {
                it.copy(state = JobState.DONE, percent = 100f, status = msg("Saved") + subtitleStatus + coverNote,
                    uri = saved.uri.toString(), fileName = saved.name, retryAt = retryAt, missingCaptions = missing,
                    cover = kept?.absolutePath.orEmpty())
            }
        } catch (error: Exception) {
            if (job.id in stoppedByUser) {
                store.drop(job.id)
            } else if (job.id in cancelled || error is CancellationException) {
                store.update(job.id) { it.copy(state = JobState.FAILED, status = DownloadService.STOPPED_BY_ANDROID) }
            } else {
                QeftoLog.w("download", "Download ${job.id} failed: ${userError(error).take(300)}", error)
                store.update(job.id) { it.copy(state = JobState.FAILED, status = userError(error)) }
            }
        } finally {
            work.deleteRecursively()
            cancelled.remove(job.id)
            stoppedByUser.remove(job.id)
        }
    }

    /** A song after the cover check: the file to save, QEFTO's companion thumbnail (or null) and whether the file has the cover. */
    private class SongArt(val audio: File, val companion: File?, val embedded: Boolean)

    /**
     * Makes sure a saved song carries its cover (brief §8). yt-dlp embeds it first. When the file still has none, the
     * image yt-dlp fetched (or else the analysed thumbnail, fetched under [OutboundPolicy]) is embedded with FFmpeg
     * and checked again with ffprobe. A failure here only costs the cover, never the song.
     */
    private fun artwork(context: Context, id: String, plan: DownloadPlan, audio: File, work: File): SongArt {
        val format = plan.format.lowercase(Locale.ROOT)
        val inputFormat = runCatching { audio.inputStream().use { ConvertCommand.detectInputFormat(it.readUpTo(4096)) } }.getOrNull()
        fun coverIn(file: File): Int = if (inputFormat == null) -1
            else runCatching { probe(context, file, inputFormat).coverStream }.getOrDefault(-1)
        var fetched = false
        var picture: File? = null
        fun image(): File? {
            if (!fetched) {
                fetched = true
                picture = work.listFiles()?.filter { it.isFile && it.nameWithoutExtension == "media" &&
                    it.extension.lowercase(Locale.ROOT) in setOf("jpg", "jpeg", "png", "webp") }
                    ?.minByOrNull { if (it.extension.equals("jpg", true)) 0 else 1 }
                    ?: fetchImage(plan.image, File(work, "thumbnail.img"), id)
            }
            return picture
        }
        var song = audio
        var stream = coverIn(song)
        if (stream < 0 && format in Artwork.embeddable) image()?.let { source ->
            runCatching {
                checkCancelled(id)
                val cover = File(work, "cover.jpg")
                ffmpeg(context, id, Artwork.jpegArguments(source.path, cover.path, Artwork.COVER_PX))
                val metadata = if (format == "opus") File(work, "cover.ffmeta").apply {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(cover.path, bounds)
                    writeText(Artwork.opusMetadata(cover.readBytes(), bounds.outWidth.coerceAtLeast(0), bounds.outHeight.coerceAtLeast(0)))
                } else null
                val covered = File(work, "covered.$format")
                ffmpeg(context, id, Artwork.embedArguments(format, song.path, cover.path, covered.path, metadata?.path))
                val check = coverIn(covered)
                if (check >= 0 && covered.length() > 0) { song = covered; stream = check }
            }.onFailure { if (it is CancellationException) throw it }
        }
        val companion = File(work, "companion.jpg")
        val made = runCatching {
            checkCancelled(id)
            val from = if (stream >= 0) null else image()
            when {
                stream >= 0 -> ffmpeg(context, id, Artwork.extractArguments(song.path, stream, companion.path))
                from != null -> ffmpeg(context, id, Artwork.jpegArguments(from.path, companion.path, Artwork.COMPANION_PX))
                else -> return@runCatching false
            }
            companion.length() > 0
        }.onFailure { if (it is CancellationException) throw it }.getOrDefault(false)
        return SongArt(song, companion.takeIf { made }, stream >= 0)
    }

    /** Fetches a thumbnail URL from extractor metadata, every hop checked by [OutboundPolicy] and capped in size. */
    private fun fetchImage(url: String, target: File, id: String): File? {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return null
        return runCatching {
            val connection = OutboundPolicy.open(url, configure = { it.connectTimeout = 10_000; it.readTimeout = 15_000 })
            try {
                if (connection.responseCode !in 200..299 || connection.contentLengthLong > Artwork.MAX_IMAGE_BYTES) return@runCatching null
                connection.inputStream.use { read ->
                    target.outputStream().use { write ->
                        val buffer = ByteArray(32 * 1024)
                        var size = 0L
                        while (true) {
                            checkCancelled(id)
                            val count = read.read(buffer)
                            if (count < 0) break
                            size += count
                            check(size <= Artwork.MAX_IMAGE_BYTES) { "The thumbnail is too large." }
                            write.write(buffer, 0, count)
                        }
                    }
                }
                target.takeIf { it.length() > 0 }
            } finally { connection.disconnect() }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
    }

    fun retryCaptions(context: Context, request: DownloadJob, store: GrabStore) {
        val job = store.beginCaptionRetry(request.id) ?: return
        val work = File(context.cacheDir, "captions-${job.id}")
        try {
            GrabFiles.validate(context, job.plan.destination)
            init(context)
            val source = GrabFiles.fromUri(context, Uri.parse(job.uri), File(work, "original.${job.plan.format}"))
            val merged = withCaptions(context, job, source, work, fresh = true)
            val saved = GrabFiles.publish(context, merged, job.plan.destination,
                "${sanitizeName(job.plan.title)} (subtitles).${job.plan.format}")
            store.update(job.id) { it.copy(uri = saved.uri.toString(), fileName = saved.name,
                retryAt = 0, missingCaptions = false, status = msg("Saved with subtitles")) }
        } catch (error: Exception) {
            store.update(job.id) { it.copy(retryAt = (error as? CaptionDelay)?.until ?: 0,
                status = msg("Saved") + " · " + if (error is CaptionDelay) msg("Subtitles delayed") else userError(error)) }
        } finally {
            store.update(job.id) { it.copy(addingCaptions = false) }
            work.deleteRecursively()
            cancelled.remove(job.id)
        }
    }

    private fun withCaptions(context: Context, job: DownloadJob, source: File, work: File, fresh: Boolean = false): File {
        val records = analyze(context, job.plan.url, fresh, job.plan.useCookies).captions.associateBy { it.key }
        val selected = job.plan.captionKeys.distinct().take(CAPTION_LIMIT).map {
            records[it] ?: throw IOException(msg("One of the selected subtitle tracks is unavailable."))
        }
        require(selected.isNotEmpty()) { msg("No subtitle tracks are available.") }
        val output = File(work, "with-subtitles.${job.plan.format}")
        val args = mutableListOf("-hide_banner", "-loglevel", "error", "-nostdin", "-y", "-i", source.absolutePath)
        selected.forEachIndexed { index, caption ->
            checkCancelled(job.id)
            val file = fetchCaption(context, job.plan.url, job.plan.useCookies, caption, File(work, "caption-$index.${caption.ext}"), job.id)
            args += listOf("-i", file.absolutePath)
        }
        args += listOf("-map", "0:v?", "-map", "0:a?", "-map_metadata", "0", "-map_chapters", "0", "-c", "copy")
        selected.forEachIndexed { index, track ->
            args += listOf("-map", "${index + 1}:0", "-metadata:s:s:$index", "language=${track.language}")
        }
        args += listOf("-c:s", if (job.plan.format == "mp4") "mov_text" else "srt", output.absolutePath)
        ffmpeg(context, job.id, args)
        check(output.length() > 0) { msg("Subtitle embedding didn't produce a file.") }
        return output
    }

    /**
     * beta95 (owner: "subtitle downloads don't work for youtube videos"): a subtitle track into [target], or into a
     * file next to it when yt-dlp gives another type. The address the analysis found is tried first; when that fails or
     * gives no lines (YouTube's subtitle addresses now come back empty without the proof yt-dlp knows how to make),
     * yt-dlp fetches that language itself from the video's page ([pageUrl]). A rate limit ([CaptionDelay]) isn't retried
     * that way: it would only be refused again.
     */
    internal fun fetchCaption(context: Context, pageUrl: String, useCookies: Boolean, caption: CaptionTrack, target: File, id: String): File {
        val first = runCatching {
            downloadCaption(caption, target, id)
            if (!CaptionText.hasCues(target)) throw IOException(msg("The subtitle source returned no lines."))
            target
        }
        first.getOrNull()?.let { return it }
        val error = first.exceptionOrNull()!!
        checkCancelled(id)
        if (error is CaptionDelay) throw error
        QeftoLog.w("engine", "Subtitle address failed (${error.javaClass.simpleName}); asking yt-dlp for the track")
        return runCatching { captionByYtDlp(context, pageUrl, useCookies, caption, target, id) }
            .getOrElse { e -> checkCancelled(id); QeftoLog.w("engine", "yt-dlp subtitles: ${e.javaClass.simpleName}"); throw error }
    }

    /** One subtitle track through yt-dlp (no video), as VTT where the site has it; the file it wrote, next to [target]. */
    private fun captionByYtDlp(context: Context, pageUrl: String, useCookies: Boolean, caption: CaptionTrack, target: File, id: String): File {
        init(context)
        val dir = File(target.parentFile, "yt-subs-${System.nanoTime()}").apply { mkdirs() }
        try {
            val task = request(context, pageUrl, useCookies).apply {
                addOption("--skip-download")
                addOption(if (caption.generated) "--write-auto-subs" else "--write-subs")
                addOption("--sub-langs", Regex.escape(caption.code).let { "^$it$" })
                addOption("--sub-format", "vtt/srt/best")
                addOption("-o", File(dir, "track.%(ext)s").absolutePath)
            }
            YoutubeDL.execute(task, processId = "$id-subs", redirectErrorStream = false)
            val written = dir.listFiles().orEmpty().filter { it.isFile && it.length() > 0 && it.extension.lowercase() in setOf("vtt", "srt", "ass", "ssa", "ttml") }
                .maxByOrNull { it.length() } ?: throw IOException("yt-dlp found no subtitles in that language.")
            if (!CaptionText.hasCues(written)) throw IOException("yt-dlp's subtitles have no lines.")
            val out = File(target.parentFile, target.nameWithoutExtension + "." + written.extension.lowercase())
            written.copyTo(out, overwrite = true)
            return out
        } finally { dir.deleteRecursively() }
    }

    /** Caption URLs come from extractor metadata, so every hop goes through [OutboundPolicy] (F-03). */
    @Synchronized private fun downloadCaption(caption: CaptionTrack, target: File, id: String) {
        val host = try { URL(caption.url).host } catch (e: Exception) { throw IOException(msg("This subtitle source uses an unsupported link.")) }
        repeat(2) { attempt ->
            checkCancelled(id)
            val now = System.currentTimeMillis()
            val allowed = captionsAfter[host] ?: 0L
            if (allowed > now) throw CaptionDelay(allowed)
            val connection = OutboundPolicy.open(caption.url, configure = { c ->
                c.connectTimeout = 12_000
                c.readTimeout = 16_000
                caption.headers.filterKeys { it.lowercase() in setOf("user-agent", "referer", "accept", "accept-language", "origin") }
                    .forEach(c::setRequestProperty)
            })
            try {
                val status = connection.responseCode
                if (status == 429) {
                    val until = CaptionTiming.retryAt(connection.getHeaderField("Retry-After"), System.currentTimeMillis(), attempt)
                    captionsAfter[host] = until
                    val wait = until - System.currentTimeMillis()
                    if (attempt == 0 && wait in 1..5_000) Thread.sleep(wait)
                    else throw CaptionDelay(until)
                } else {
                    if (status !in 200..299) throw IOException(msg("The subtitle source returned HTTP {}.", status))
                    connection.inputStream.use { read ->
                        target.outputStream().use { write ->
                            val buffer = ByteArray(32 * 1024)
                            var size = 0L
                            while (true) {
                                checkCancelled(id)
                                val count = read.read(buffer)
                                if (count < 0) break
                                size += count
                                check(size <= CAPTION_BYTES) { msg("The subtitle file is too large.") }
                                write.write(buffer, 0, count)
                            }
                            check(size > 0) { msg("The subtitle source returned an empty file.") }
                        }
                    }
                    return
                }
            } finally { connection.disconnect() }
        }
    }

    /**
     * beta44: copies [input] into [output] with an index, so the player can jump in it (see [MediaIndex]). Every
     * stream is copied as it is. Stopped with [cancel] using [jobId] (the FFmpeg process is destroyed).
     */
    fun addIndex(context: Context, input: File, output: File, jobId: String, durationMs: Long = 0, onProgress: (Float) -> Unit = {}) {
        init(context)
        try { index(context, jobId, input, output, durationMs, onProgress) } finally { cancelled.remove(jobId); stoppedByUser.remove(jobId) }
    }

    /**
     * beta45: tries [MediaIndex.remuxAttempts] in turn until one makes a copy the player can jump in. Each failure
     * goes to the beta log with FFmpeg's own reason, the file's paths and name taken out. A copy whose index can't
     * be checked in time is kept (FFmpeg always writes one); only a copy known to lack it counts as a failure.
     */
    private fun index(context: Context, id: String, input: File, output: File, durationMs: Long, onProgress: (Float) -> Unit) {
        val attempts = MediaIndex.remuxAttempts(input.absolutePath, output.absolutePath)
        QeftoLog.i("index", "Adding an index: ${input.extension.lowercase()}, ${input.length() shr 20} MB, ${durationMs / 60_000} min, " +
            "${if (input.absolutePath.startsWith("/storage/emulated")) "phone storage" else if (input.absolutePath.startsWith("/storage/")) "memory card" else "app storage"}, " +
            "writing ${if (output.parentFile == input.parentFile) "beside it" else "in Qefto's cache"}")
        var last: Exception? = null
        for ((i, arguments) in attempts.withIndex()) {
            checkCancelled(id)
            try {
                ffmpeg(context, id, arguments, durationMs, onProgress)
                if (output.length() == 0L) throw ConvertProblem.Failed(msg("FFmpeg produced an empty file."))
                if (MediaIndex.seekable(output) == false) throw ConvertProblem.Failed(msg("The copy still had no index."))
                QeftoLog.i("index", "Index added (way ${i + 1} of ${attempts.size})")
                return
            } catch (e: CancellationException) {
                output.delete(); throw e
            } catch (e: Exception) {
                checkCancelled(id)
                output.delete()
                last = e
                QeftoLog.w("index", "Way ${i + 1} of ${attempts.size} failed: ${MediaIndex.redact(e.message ?: e.javaClass.simpleName, input, output)}")
            }
        }
        throw last ?: ConvertProblem.Failed(msg("The index couldn't be added."))
    }

    /** Reads streams and duration with the bundled ffprobe. */
    fun probe(context: Context, file: File, inputFormat: String): MediaProbe {
        init(context)
        val process = tool(context, "libffprobe.so", listOf("-v", "error", "-of", "json", "-show_streams", "-show_format",
            "-protocol_whitelist", "file,pipe", "-f", inputFormat, file.absolutePath)).start()
        val text = process.inputStream.bufferedReader().use { it.readText() }
        process.errorStream.close()
        val exit = process.waitFor()
        if (exit != 0 || text.isBlank()) throw ConvertProblem.Unsupported()
        return MediaProbe.fromFfprobe(text)
    }

    /** beta53: FFmpeg or ffprobe ([binary]) ready to run for the broadcast's audio tracks and subtitles. */
    internal fun toolProcess(context: Context, binary: String, arguments: List<String>): ProcessBuilder =
        tool(context, binary, arguments)

    /**
     * rc36 (N-310): where FFmpeg and ffprobe find their libraries, as youtubedl-android sets it for yt-dlp's runs:
     * Python's folder first, then FFmpeg's. This FFmpeg build also needs libraries only Python's folder has
     * (libc++_shared, libcrypto, libexpat, libandroid-support, libandroid-posix-semaphore); with FFmpeg's folder
     * alone QEFTO's own runs (cover, Fix, probe, the broadcast's tracks) could fail to start.
     */
    internal fun libraryPath(packages: File): String =
        listOf("python", "ffmpeg").joinToString(":") { File(packages, "$it/usr/lib").absolutePath }

    private fun tool(context: Context, binary: String, arguments: List<String>): ProcessBuilder {
        init(context) // both folders unpacked (each only once)
        val executable = File(context.applicationInfo.nativeLibraryDir, binary)
        val packages = File(context.noBackupFilesDir, "youtubedl-android/packages")
        return ProcessBuilder(listOf(executable.absolutePath) + arguments).apply {
            environment()["LD_LIBRARY_PATH"] = libraryPath(packages)
            environment()["TMPDIR"] = context.cacheDir.absolutePath
        }
    }

    /** Runs FFmpeg as job [id]. Stdout carries `-progress` lines; the last stderr lines explain failures. */
    private fun ffmpeg(context: Context, id: String, arguments: List<String>, durationMs: Long = 0,
        onProgress: ((Float) -> Unit)? = null) {
        val process = tool(context, "libffmpeg.so", arguments).start()
        runningFFmpeg[id] = process
        if (id in cancelled) process.destroy()
        val errors = ArrayDeque<String>()
        val drain = thread(name = "ffmpeg-stderr") {
            runCatching {
                process.errorStream.bufferedReader().forEachLine { line ->
                    synchronized(errors) { errors.addLast(line); if (errors.size > 40) errors.removeFirst() }
                }
            }
        }
        try {
            process.inputStream.bufferedReader().forEachLine { line ->
                if (onProgress != null) ConvertCommand.progress(line, durationMs)?.let(onProgress)
            }
            val exit = process.waitFor()
            drain.join(2_000)
            checkCancelled(id)
            if (exit != 0) throw ConvertProblem.Failed(ConvertCommand.failureText(synchronized(errors) { errors.toList() }))
        } finally {
            runningFFmpeg.remove(id, process)
            process.destroy()
        }
    }

}

private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

/** What went wrong, for the log and to keep: in English. Where it's shown: told(userError(e)). */
fun userError(error: Throwable): String {
    val clean = error.message.orEmpty().lineSequence().filter { it.isNotBlank() }.lastOrNull().orEmpty()
        .replace(Regex("\\u001b\\[[0-9;]*m"), "").replace(Regex("https?://\\S+"), "the source")
    return clean.take(230).ifBlank { msg("The operation couldn't finish. Try again.") }
}

/** beta95: whether a subtitle file has any timed lines (VTT and SRT "-->", ASS "Dialogue:", TTML "<p"). */
internal object CaptionText {
    fun hasCues(file: File): Boolean = runCatching {
        file.length() > 0 && file.bufferedReader().use { r ->
            val head = CharArray(256 * 1024).let { b -> String(b, 0, r.read(b).coerceAtLeast(0)) }
            "-->" in head || "Dialogue:" in head || Regex("<p[ >]").containsMatchIn(head)
        }
    }.getOrDefault(false)
}
