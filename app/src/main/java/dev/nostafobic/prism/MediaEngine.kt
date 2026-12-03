package dev.nostafobic.prism

import android.content.Context
import android.net.Uri
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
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

class CaptionDelay(val until: Long) : IOException("The site is rate-limiting subtitles.")

object MediaEngine {
    private data class Cached(val media: MediaDetails, val at: Long)
    private val infoCache = ConcurrentHashMap<String, Cached>()
    private val captionsAfter = ConcurrentHashMap<String, Long>()
    private val runningFFmpeg = ConcurrentHashMap<String, Process>()
    private val cancelled = ConcurrentHashMap.newKeySet<String>()
    private const val CACHE_MS = 8 * 60_000L

    private fun init(context: Context) {
        YoutubeDL.init(context.applicationContext)
        FFmpeg.init(context.applicationContext)
    }

    private fun request(context: Context, url: String, useCookies: Boolean, playlist: Boolean = false): YoutubeDLRequest {
        val normalized = normalizedLink(url) ?: error("Enter a valid video or audio link.")
        return YoutubeDLRequest(normalized).apply {
            if (!playlist) addOption("--no-playlist")
            addOption("--socket-timeout", 18)
            addOption("--extractor-retries", 1)
            addOption("--no-colors")
            val cookies = context.filesDir.resolve("cookies.txt")
            if (!useCookies) addOption("--use-extractors", "default,-generic")
            if (useCookies && cookies.isFile) addOption("--cookies", cookies.absolutePath)
        }
    }

    /** Lists a playlist or channel without fetching each video (fast), up to [Playlists.LIMIT] items. */
    fun analyzePlaylist(context: Context, url: String): PlaylistDetails {
        init(context)
        val target = Playlists.normalize(url)
        val task = request(context, target, useCookies = true, playlist = true).apply {
            addOption("--flat-playlist")
            addOption("--dump-single-json")
            addOption("--playlist-end", Playlists.LIMIT + 1)
        }
        val text = YoutubeDL.execute(task, processId = null, redirectErrorStream = false).out
        val json = JSONObject(text.lineSequence().lastOrNull { it.trimStart().startsWith('{') }
            ?: throw IOException("The site returned no list."))
        val details = Playlists.parse(target, json)
        if (details.entries.isEmpty()) throw IOException("No videos were found at this link.")
        return details
    }

    /** Saves the chosen subtitle tracks as files (no video), into the Subtitles folder. Returns saved names. */
    fun saveSubtitles(context: Context, media: MediaDetails, keys: Collection<String>, destination: Destination): List<String> {
        val tracks = media.captions.filter { it.key in keys }.ifEmpty { throw IOException("Choose at least one subtitle track.") }
        val work = File(context.cacheDir, "subs-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        try {
            return tracks.map { track ->
                val file = File(work, "${track.code}.${track.ext}")
                downloadCaption(track, file, "subs-${track.key}")
                GrabFiles.publish(context, file, destination.copy(section = "Subtitles"),
                    "${sanitizeName(media.title)}.${track.code}.${track.ext}").name
            }
        } finally { work.deleteRecursively() }
    }

    fun analyze(context: Context, url: String, fresh: Boolean = false, useCookies: Boolean = true): MediaDetails {
        val cacheKey = "$useCookies:$url"
        if (!fresh) infoCache[cacheKey]?.let { if (System.currentTimeMillis() - it.at < CACHE_MS) return it.media }
        init(context)
        val task = request(context, url, useCookies).apply {
            addOption("--dump-single-json")
            addOption("--skip-download")
        }
        val text = YoutubeDL.execute(task, processId = null, redirectErrorStream = false).out
        var j = JSONObject(text.lineSequence().lastOrNull { it.trimStart().startsWith('{') }
            ?: throw IOException("The site returned no media details."))
        if (j.optString("_type") == "playlist") {
            j = j.optJSONArray("entries")?.optJSONObject(0) ?: throw IOException("Paste a link to one video.")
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

    /** Stops job [id]: yt-dlp, or FFmpeg (graceful first, forced after 1 s). Safe to call from any thread. */
    fun cancel(id: String) {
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
                store.update(job.id) { it.copy(state = JobState.PROCESSING, status = "Reading shared link") }
                val media = analyze(context, plan.url, useCookies = plan.useCookies)
                plan = plan.copy(title = media.title, image = media.thumbnail)
                store.update(job.id) { it.copy(plan = plan) }
            }
            GrabFiles.validate(context, plan.destination)
            check(work.mkdirs() || work.isDirectory) { "Couldn't create space for the download." }
            init(context)
            val request = request(context, plan.url, plan.useCookies).apply {
                addOption("--newline")
                addOption("--no-simulate")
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
                if (plan.format != "wav") {
                    addOption("--embed-thumbnail")
                    addOption("--convert-thumbnails", "jpg")
                }
            }
            store.update(job.id) { it.copy(state = JobState.DOWNLOADING, status = "Connecting to source") }
            var lastUpdate = 0L
            YoutubeDL.execute(request, processId = job.id, redirectErrorStream = false) { progress, eta, line ->
                val now = System.currentTimeMillis()
                if (now - lastUpdate >= 650 && job.id !in cancelled) {
                    lastUpdate = now
                    val speed = Regex("""\bat\s+(\S+/s)""").find(line)?.groupValues?.getOrNull(1)
                    val detail = listOfNotNull(speed, eta.takeIf { it > 0 }?.let { "${durationText(it)} left" }).joinToString(" · ")
                    store.update(job.id) { current ->
                        current.copy(percent = progress.coerceIn(0f, 100f),
                            status = detail.ifBlank { "Downloading media" })
                    }
                }
            }
            checkCancelled(job.id)
            val source = work.listFiles()?.filter { it.isFile && it.nameWithoutExtension == "media" }
                ?.firstOrNull { it.extension.equals(plan.format, true) }
                ?: throw IOException("The download produced no ${plan.format.uppercase()} file.")
            var finished = source
            var missing = false
            var retryAt = 0L
            var subtitleStatus = ""
            if (!plan.audio && plan.captionKeys.isNotEmpty()) {
                store.update(job.id) { it.copy(state = JobState.PROCESSING, status = "Adding selected subtitles") }
                try {
                    finished = withCaptions(context, job, source, work)
                } catch (e: Exception) {
                    checkCancelled(job.id)
                    missing = true
                    if (e is CaptionDelay) retryAt = e.until
                    subtitleStatus = if (e is CaptionDelay) " · Subtitles delayed" else " · Subtitles unavailable"
                }
            }
            checkCancelled(job.id)
            store.update(job.id) { it.copy(state = JobState.PROCESSING, status = "Saving file") }
            val saved = GrabFiles.publish(context, finished, plan.destination, "${sanitizeName(plan.title)}.${plan.format}")
            store.update(job.id) {
                it.copy(state = JobState.DONE, percent = 100f, status = "Saved$subtitleStatus",
                    uri = saved.uri.toString(), fileName = saved.name, retryAt = retryAt, missingCaptions = missing)
            }
        } catch (error: Exception) {
            if (job.id in cancelled || error is CancellationException) {
                store.update(job.id) { it.copy(state = JobState.CANCELLED, status = "Download cancelled") }
            } else {
                store.update(job.id) { it.copy(state = JobState.FAILED, status = userError(error)) }
            }
        } finally {
            work.deleteRecursively()
            cancelled.remove(job.id)
        }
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
                retryAt = 0, missingCaptions = false, status = "Saved with subtitles") }
        } catch (error: Exception) {
            store.update(job.id) { it.copy(retryAt = (error as? CaptionDelay)?.until ?: 0,
                status = if (error is CaptionDelay) "Saved · Subtitles delayed" else "Saved · ${userError(error)}") }
        } finally {
            store.update(job.id) { it.copy(addingCaptions = false) }
            work.deleteRecursively()
            cancelled.remove(job.id)
        }
    }

    private fun withCaptions(context: Context, job: DownloadJob, source: File, work: File, fresh: Boolean = false): File {
        val records = analyze(context, job.plan.url, fresh, job.plan.useCookies).captions.associateBy { it.key }
        val selected = job.plan.captionKeys.distinct().take(CAPTION_LIMIT).map {
            records[it] ?: throw IOException("One of the selected subtitle tracks is unavailable.")
        }
        require(selected.isNotEmpty()) { "No subtitle tracks are available." }
        val output = File(work, "with-subtitles.${job.plan.format}")
        val args = mutableListOf("-hide_banner", "-loglevel", "error", "-nostdin", "-y", "-i", source.absolutePath)
        selected.forEachIndexed { index, caption ->
            checkCancelled(job.id)
            val file = File(work, "caption-$index.${caption.ext}")
            downloadCaption(caption, file, job.id)
            args += listOf("-i", file.absolutePath)
        }
        args += listOf("-map", "0:v?", "-map", "0:a?", "-map_metadata", "0", "-map_chapters", "0", "-c", "copy")
        selected.forEachIndexed { index, track ->
            args += listOf("-map", "${index + 1}:0", "-metadata:s:s:$index", "language=${track.language}")
        }
        args += listOf("-c:s", if (job.plan.format == "mp4") "mov_text" else "srt", output.absolutePath)
        ffmpeg(context, job.id, args)
        check(output.length() > 0) { "Subtitle embedding didn't produce a file." }
        return output
    }

    /** Caption URLs come from extractor metadata, so every hop goes through [OutboundPolicy] (F-03). */
    @Synchronized private fun downloadCaption(caption: CaptionTrack, target: File, id: String) {
        val host = try { URL(caption.url).host } catch (e: Exception) { throw IOException("This subtitle source uses an unsupported link.") }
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
                    if (status !in 200..299) throw IOException("The subtitle source returned HTTP $status.")
                    connection.inputStream.use { read ->
                        target.outputStream().use { write ->
                            val buffer = ByteArray(32 * 1024)
                            var size = 0L
                            while (true) {
                                checkCancelled(id)
                                val count = read.read(buffer)
                                if (count < 0) break
                                size += count
                                check(size <= CAPTION_BYTES) { "The subtitle file is too large." }
                                write.write(buffer, 0, count)
                            }
                            check(size > 0) { "The subtitle source returned an empty file." }
                        }
                    }
                    return
                }
            } finally { connection.disconnect() }
        }
    }

    /**
     * Converts one local file (audit F-04). Probes first so impossible targets fail before any work,
     * checks free space, reports 0..1 progress, and can be stopped with [cancel] using [jobId].
     * The source copy is deleted before [deliver] runs, so peak storage stays near 2x the source.
     */
    fun <T> convert(
        context: Context,
        input: Uri,
        format: String,
        settings: Preferences,
        jobId: String,
        onProgress: (Float) -> Unit = {},
        deliver: (output: File, name: String) -> T,
    ): T {
        require(format in videoFormats || format in audioFormats) { "Unsupported output format." }
        val folder = File(context.cacheDir, "convert-$jobId")
        folder.deleteRecursively()
        check(folder.mkdirs()) { "Cannot create converter workspace." }
        try {
            checkCancelled(jobId)
            val size = GrabFiles.size(context, input)
            if (size == 0L) throw ConvertProblem.Empty()
            ConvertCommand.checkSpace(size ?: 0L, context.cacheDir.usableSpace)
            init(context)
            val source = GrabFiles.fromUri(context, input, File(folder, "source"))
            if (source.length() == 0L) throw ConvertProblem.Empty()
            checkCancelled(jobId)
            val head = source.inputStream().use { it.readUpTo(4096) }
            val inputFormat = ConvertCommand.detectInputFormat(head) ?: throw ConvertProblem.Unsupported()
            val probe = probe(context, source, inputFormat)
            val output = File(folder, "media.$format")
            val height = settings.videoHeight.takeIf { it > 0 } ?: 0
            val args = ConvertCommand.args(probe, inputFormat, source.absolutePath, output.absolutePath, format,
                settings.audioBitrate, height)
            ffmpeg(context, jobId, args, probe.durationMs, onProgress)
            if (output.length() == 0L) throw ConvertProblem.Failed("FFmpeg produced an empty file.")
            source.delete()
            onProgress(1f)
            val name = GrabFiles.fileName(context, input).substringBeforeLast('.') + ".$format"
            return deliver(output, name)
        } finally {
            folder.deleteRecursively()
            cancelled.remove(jobId)
        }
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

    private fun tool(context: Context, binary: String, arguments: List<String>, env: Map<String, String> = emptyMap()): ProcessBuilder {
        val executable = File(context.applicationInfo.nativeLibraryDir, binary)
        val libraries = File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")
        return ProcessBuilder(listOf(executable.absolutePath) + arguments).apply {
            environment()["LD_LIBRARY_PATH"] = libraries.absolutePath
            environment()["TMPDIR"] = context.cacheDir.absolutePath
            environment().putAll(env)
        }
    }

    private val subtitleTypes = setOf("srt", "ass", "ssa", "vtt")
    private val imageTypes = setOf("jpg", "jpeg", "png", "webp")

    /**
     * Runs one Tools-tab job on [input]. [extra] is the cover image or subtitle file some tools need.
     * Same guarantees as [convert]: checks before work, progress, cancellable with [cancel] by [jobId].
     */
    fun <T> runTool(
        context: Context,
        input: Uri,
        spec: ToolSpec,
        extra: Uri?,
        jobId: String,
        onProgress: (Float) -> Unit = {},
        deliver: (output: File, name: String) -> T,
    ): T {
        val folder = File(context.cacheDir, "tool-$jobId")
        folder.deleteRecursively()
        check(folder.mkdirs()) { "Cannot create tool workspace." }
        try {
            checkCancelled(jobId)
            val name = GrabFiles.fileName(context, input)
            val stem = name.substringBeforeLast('.')
            val sourceExt = name.substringAfterLast('.', "").lowercase()
            val size = GrabFiles.size(context, input)
            if (size == 0L) throw ConvertProblem.Empty()
            if (spec is ToolSpec.ShiftSubtitles) {
                if (sourceExt !in subtitleTypes) throw ConvertProblem.Failed("Choose an SRT or VTT subtitle file.")
                val text = requireNotNull(context.contentResolver.openInputStream(input)).use { it.readUpTo(8 * 1024 * 1024) }.toString(Charsets.UTF_8)
                val ext = MediaTools.extension(spec, MediaProbe(false, false, 0), sourceExt)
                val output = File(folder, "output.$ext").apply { writeText(SubtitleText.shift(text, spec.offsetMs)) }
                onProgress(1f)
                return deliver(output, "$stem · ${MediaTools.suffix(spec)}.$ext")
            }
            ConvertCommand.checkSpace(size ?: 0L, context.cacheDir.usableSpace)
            init(context)
            val source = GrabFiles.fromUri(context, input, File(folder, "source"))
            checkCancelled(jobId)
            val head = source.inputStream().use { it.readUpTo(4096) }
            val inputFormat = ConvertCommand.detectInputFormat(head) ?: throw ConvertProblem.Unsupported()
            val probe = probe(context, source, inputFormat)
            val ext = MediaTools.extension(spec, probe, sourceExt)
            val output = File(folder, "output.$ext")
            var extraPath: String? = null
            if (extra != null) {
                val extraExt = GrabFiles.fileName(context, extra).substringAfterLast('.', "").lowercase()
                val allowed = if (spec is ToolSpec.AddSubtitles) subtitleTypes else imageTypes
                if (extraExt !in allowed) throw ConvertProblem.Failed(
                    if (spec is ToolSpec.AddSubtitles) "Choose an SRT, ASS or VTT subtitle file." else "Choose a JPG, PNG or WebP image.")
                extraPath = GrabFiles.fromUri(context, extra, File(folder, "extra.$extraExt")).absolutePath
            }
            var fontsDir = ""
            val env = mutableMapOf<String, String>()
            if (spec is ToolSpec.AddSubtitles && spec.burn) {
                // libass needs a font and a fontconfig file; ship Geist so burned subtitles look like PRISM.
                val fonts = File(folder, "fonts").apply { mkdirs() }
                context.resources.openRawResource(R.font.geist_semibold).use { input -> File(fonts, "Geist-SemiBold.ttf").outputStream().use { input.copyTo(it) } }
                val config = File(folder, "fonts.conf")
                config.writeText("<?xml version=\"1.0\"?><fontconfig><dir>${fonts.absolutePath}</dir><cachedir>${File(folder, "fc-cache").absolutePath}</cachedir></fontconfig>")
                env["FONTCONFIG_FILE"] = config.absolutePath
                fontsDir = fonts.absolutePath
            }
            val args = MediaTools.args(spec, probe, inputFormat, source.absolutePath, output.absolutePath, ext, extraPath, fontsDir)
            ffmpeg(context, jobId, args, MediaTools.outputDuration(spec, probe), onProgress, env)
            if (output.length() == 0L) throw ConvertProblem.Failed("FFmpeg produced an empty file.")
            source.delete()
            onProgress(1f)
            return deliver(output, "$stem · ${MediaTools.suffix(spec)}.$ext")
        } finally {
            folder.deleteRecursively()
            cancelled.remove(jobId)
        }
    }

    /** Runs FFmpeg as job [id]. Stdout carries `-progress` lines; the last stderr lines explain failures. */
    private fun ffmpeg(context: Context, id: String, arguments: List<String>, durationMs: Long = 0,
        onProgress: ((Float) -> Unit)? = null, env: Map<String, String> = emptyMap()) {
        val process = tool(context, "libffmpeg.so", arguments, env).start()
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

    /** True while job [id] has a running FFmpeg process. */
    fun isRunning(id: String) = runningFFmpeg[id]?.isAlive == true
}

private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

fun userError(error: Throwable): String {
    val clean = error.message.orEmpty().lineSequence().filter { it.isNotBlank() }.lastOrNull().orEmpty()
        .replace(Regex("\\u001b\\[[0-9;]*m"), "").replace(Regex("https?://\\S+"), "the source")
    return clean.take(230).ifBlank { "The operation couldn't finish. Try again." }
}
