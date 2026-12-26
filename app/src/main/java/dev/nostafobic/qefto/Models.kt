package dev.nostafobic.qefto

import android.content.Context
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class MediaTab(private val called: String, private val shown: String) {
    VIDEO(msg("Video"), msg("Paste a video link")),
    AUDIO(msg("Audio"), msg("Paste a video or audio link")),
    SHORTS(msg("Shorts"), msg("Paste a YouTube Shorts link")),
    REELS(msg("Reels"), msg("Paste a reel link")),
    PLAYLIST(msg("Playlist"), msg("Paste a playlist or channel link"));

    val label: String get() = tr(called)
    val example: String get() = tr(shown)
}

data class Destination(val kind: String = "downloads", val path: String = "", val label: String = "Downloads / Qefto", val section: String = "") {
    fun forMedia(audio: Boolean) = copy(section = if (audio) "Audio" else "Video")
    val display get() = if (section.isEmpty()) label else "$label / $section"
    fun json() = JSONObject().put("kind", kind).put("path", path).put("label", label).put("section", section)
    companion object {
        fun read(json: JSONObject?) = if (json == null) Destination()
        else Destination(json.optString("kind"), json.optString("path"),
            // 2.1.0-rc7 (N-348): a choice saved up to rc6 still says the folder's old name.
            json.optString("label").let { if (it == "Downloads / QEFTO") "Downloads / Qefto" else it }, json.optString("section"))
    }
}

data class CaptionTrack(
    val key: String, val code: String, val name: String, val language: String,
    val url: String, val ext: String, val generated: Boolean, val headers: Map<String, String>
)

data class MediaDetails(
    val url: String, val title: String, val creator: String, val duration: Long,
    val thumbnail: String, val hasVideo: Boolean, val heights: List<Int>,
    val languages: List<String>, val captions: List<CaptionTrack>
)

data class DownloadPlan(
    val url: String, val title: String, val image: String, val audio: Boolean,
    val format: String, val height: Int, val bitrate: String, val language: String,
    val captionKeys: List<String>, val destination: Destination, val useCookies: Boolean = true,
    /** Scheduled downloads: don't start before this time (0 = now) and/or only on unmetered Wi-Fi. */
    val notBefore: Long = 0, val wifiOnly: Boolean = false,
) {
    val scheduled get() = notBefore > 0 || wifiOnly
    val description get() = if (audio) format.uppercase()
    else if (height > 0) num("${height}p") + " " + format.uppercase() else tr("Best {}", format.uppercase())

    fun json() = JSONObject().put("url", url).put("title", title).put("image", image)
        .put("audio", audio).put("format", format).put("height", height).put("bitrate", bitrate)
        .put("language", language).put("useCookies", useCookies).put("captions", JSONArray(captionKeys)).put("destination", destination.json())
        .put("notBefore", notBefore).put("wifiOnly", wifiOnly)

    companion object {
        fun read(json: JSONObject): DownloadPlan {
            val caps = json.optJSONArray("captions") ?: JSONArray()
            return DownloadPlan(json.getString("url"), json.getString("title"), json.optString("image"),
                json.optBoolean("audio"), json.optString("format", "mp4"), json.optInt("height"),
                json.optString("bitrate"), json.optString("language"),
                (0 until caps.length()).map { caps.getString(it) }, Destination.read(json.optJSONObject("destination")), json.optBoolean("useCookies", true),
                json.optLong("notBefore"), json.optBoolean("wifiOnly"))
        }
    }
}

enum class JobState(private val called: String) {
    QUEUED(msg("Queued")), DOWNLOADING(msg("Downloading")), PROCESSING(msg("Processing")),
    DONE(msg("Completed")), FAILED(msg("Failed")), CANCELLED(msg("Cancelled"));
    val label: String get() = tr(called)
    val active get() = this == QUEUED || this == DOWNLOADING || this == PROCESSING
}

data class DownloadJob(
    val id: String = UUID.randomUUID().toString(),
    val created: Long = System.currentTimeMillis(), val plan: DownloadPlan,
    val state: JobState = JobState.QUEUED, val percent: Float = 0f,
    /** Kept in English ([msg]); [said] is what's shown. */
    val status: String = msg("Waiting for a download slot"),
    val uri: String = "", val fileName: String = "", val retryAt: Long = 0,
    val missingCaptions: Boolean = false, val addingCaptions: Boolean = false,
    /** Live transfer speed ("3.1 MB/s") and seconds left (-1 unknown) while downloading. Not saved. */
    val speed: String = "", val eta: Long = -1,
    /** rc4: bytes done and in all while downloading (-1 unknown), for "18 MB / 2.98 GB". Not saved. */
    val done: Long = -1, val size: Long = -1,
    /** QEFTO's companion cover for a saved song (see [Artwork]); saved, so it survives a restart. */
    val cover: String = "",
) {
    /** Cover shown in the Queue: the saved companion once there is one, otherwise the source's thumbnail. */
    val artwork: Any? get() = cover.takeIf { it.isNotBlank() }?.let(::File) ?: plan.image.takeIf { it.startsWith("http") }

    /** [status] in the chosen language. A download waiting for its time says it anew, so its date is in that language too. */
    val said: String get() = if (state == JobState.QUEUED && plan.notBefore > 0) DownloadScheduler.waitingShown(plan, status) else told(status)

    fun json() = JSONObject().put("id", id).put("created", created).put("plan", plan.json())
        .put("state", state.name).put("percent", percent.toDouble()).put("status", status)
        .put("uri", uri).put("fileName", fileName).put("retryAt", retryAt)
        .put("missingCaptions", missingCaptions).put("addingCaptions", addingCaptions).put("cover", cover)

    companion object {
        fun read(json: JSONObject): DownloadJob {
            val old = JobState.valueOf(json.getString("state"))
            // Only work that was running is lost on restart; queued and scheduled jobs simply wait.
            val interrupted = old == JobState.DOWNLOADING || old == JobState.PROCESSING
            return DownloadJob(json.getString("id"), json.getLong("created"), DownloadPlan.read(json.getJSONObject("plan")),
                if (interrupted) JobState.FAILED else old, json.optDouble("percent", 0.0).toFloat(),
                if (interrupted) msg("Download interrupted. You can retry.") else json.optString("status"),
                json.optString("uri"), json.optString("fileName"), json.optLong("retryAt"),
                json.optBoolean("missingCaptions"), false, cover = json.optString("cover"))
        }
    }
}

data class Preferences(
    val rgb: Boolean = true, val destination: Destination = Destination(), val videoFormat: String = "mp4",
    val audioFormat: String = "mp3", val videoHeight: Int = 0, val audioBitrate: String = "",
    val cookiesImported: Boolean = false,
    /** Offer to download a link copied in another app when QEFTO opens. */
    val offerClipboard: Boolean = true,
    /** Liquid Glass intensity: 0 clear … 1 tinted (iOS-27-style slider). */
    val glassIntensity: Float = 0.5f,
    /** Real blur behind the floating bars (Android 12+). Off means plain glass everywhere, which is cheaper to draw. */
    val liveBlur: Boolean = true,
    /** "system", "light" or "dark" (beta08). */
    val theme: String = "system",
    /** The local hub's HTTPS port (N-39). */
    val hubPort: Int = HUB_PORT,
    /** Files side: show files and folders whose names start with a dot. */
    val showHidden: Boolean = false,
    /** Files side: default order, "name", "size", "date" or "type", with "-" in front for descending. */
    /** beta25: newest first unless the user picks another order. */
    val fileSort: String = "-date",
    /** Files side: what counts as a large file, in MB. */
    val largeMb: Int = 100,
    /** The welcome tour was shown (or skipped). */
    val toured: Boolean = false,
    /** The first-run hint about tapping and holding the logo was shown. */
    val sideHint: Boolean = false,
    /** beta65: the theme used by day and by night (the top bar's Day/Night/Auto picks between them). */
    val dayLook: String = "light",
    val nightLook: String = "dark",
    /** beta70: how QEFTO moves and which tab bar it shows (You → Style). 2.1.0 rc3 list, item 7: no icon choice. */
    val motion: String = "classic",
    val bar: String = "glass",
    /** beta82 (N-189): browsers may use https:// on the hub (Browser setup › Encrypted in a browser); off, they get http://. */
    val browserTls: Boolean = false,
    /** 2.1.1 (N-410): Browser setup › Encrypted browsers only: http:// isn't served, but on a VPN's address. Never on without [browserTls]. */
    val encryptedOnly: Boolean = false,
    /** 2.1.0 (N-341): You → Style → Effects: "auto", or "high", "balanced" or "basic" to lock it ([EffectsChoice]). */
    val effects: String = "auto",
    /** 2.1.1 (N-387): the language's tag, "en" or "bn" (You → Language, the welcome tour). */
    val language: String = "en",
    /** 2.2.1: who installs app files: an app's package, [dev.nostafobic.qefto.files.Installers.ANDROID], or "" to ask. */
    val installer: String = "",
) {
    companion object {
        /** 2.0.1 part 4 (owner, item 18): 31125; 7743 until then ([OLD_HUB_PORT]). */
        const val HUB_PORT = 31125
        const val OLD_HUB_PORT = 7743
    }

    /** The theme to force, or null to follow the phone. */
    val dark: Boolean? get() = when (theme) { "light" -> false; "dark" -> true; else -> null }
}

class GrabStore private constructor(context: Context) {
    private val app = context.applicationContext
    private val prefs = context.getSharedPreferences("grab", Context.MODE_PRIVATE)
    private val cookieFile = context.filesDir.resolve("cookies.txt")
    private val jobs = MutableStateFlow(readJobs())
    val downloads = jobs.asStateFlow()
    private val config = MutableStateFlow(Preferences(
        prefs.getBoolean("rgb", true),
        Destination.read(prefs.getString("destination", null)?.let { runCatching { JSONObject(it) }.getOrNull() }),
        prefs.getString("videoFormat", "mp4") ?: "mp4", prefs.getString("audioFormat", "mp3") ?: "mp3",
        prefs.getInt("videoHeight", if (prefs.getString("preset", "") == "1080p MP4") 1080 else 0),
        prefs.getString("audioBitrate", "") ?: "",
        cookieFile.isFile, prefs.getBoolean("offerClipboard", true),
        prefs.getFloat("glassIntensity", 0.5f),
        prefs.getBoolean("liveBlur", true),
        prefs.getString("theme", "system") ?: "system",
        movedHubPort(prefs), prefs.getBoolean("showHidden", false),
        prefs.getString("fileOrder", "-date") ?: "-date", prefs.getInt("largeMb", 100), prefs.getBoolean("toured", false),
        prefs.getBoolean("sideHoldHint", false),
        // rc12: a theme removed since it was saved opens as Light (Sorbet) or Dark (Polar, Afterhours, Signal).
        dev.nostafobic.qefto.design.QeftoLooks.kept(prefs.getString("dayLook", "light") ?: "light", "light"),
        dev.nostafobic.qefto.design.QeftoLooks.kept(prefs.getString("nightLook", "dark") ?: "dark", "dark"),
        prefs.getString("motion", "classic") ?: "classic", prefs.getString("bar", "glass") ?: "glass",
        prefs.getBoolean("browserTls", false), prefs.getBoolean("browserTls", false) && prefs.getBoolean("encryptedOnly", false),
        EffectsChoice.of(prefs.getString("effects", null)).key,
        dev.nostafobic.qefto.design.QeftoLang.current.tag,
        prefs.getString("installer", "") ?: "",
    ))
    val settings = config.asStateFlow()

    init {
        config.value.let { dev.nostafobic.qefto.design.QeftoStyle.set(it.motion, it.bar); EffectQuality.choose(it.effects) }
        // 2.1.0 rc3 list, item 7: the icon style is no longer chosen; drop what was saved.
        if (prefs.contains("icons")) prefs.edit().remove("icons").apply()
        // MP4Vault was removed in beta07; drop what it kept.
        if (prefs.contains("vaultHistoryRecords") || prefs.contains("vaultHistory")) prefs.edit().remove("vaultHistoryRecords").remove("vaultHistory").apply()
    }

    @Synchronized fun setPreferences(update: (Preferences) -> Preferences) {
        // Without https:// for browsers there would be no way in for them at all.
        val next = update(config.value).let { if (it.encryptedOnly && !it.browserTls) it.copy(encryptedOnly = false) else it }
        prefs.edit().putBoolean("rgb", next.rgb).putString("destination", next.destination.json().toString())
            .putString("videoFormat", next.videoFormat).putString("audioFormat", next.audioFormat)
            .putInt("videoHeight", next.videoHeight).putString("audioBitrate", next.audioBitrate)
            .putFloat("glassIntensity", next.glassIntensity).putBoolean("offerClipboard", next.offerClipboard)
            .remove("nativeTransfer")
            .putBoolean("liveBlur", next.liveBlur).putString("theme", next.theme)
            .putInt("hubPort", next.hubPort).putBoolean("showHidden", next.showHidden).putString("fileOrder", next.fileSort)
            .putInt("largeMb", next.largeMb).putBoolean("toured", next.toured).putBoolean("sideHoldHint", next.sideHint)
            .putString("dayLook", next.dayLook).putString("nightLook", next.nightLook)
            .putString("motion", next.motion).putString("bar", next.bar).remove("icons")
            .putBoolean("browserTls", next.browserTls).putBoolean("encryptedOnly", next.encryptedOnly).putString("effects", next.effects)
            .putString("language", next.language).putString("installer", next.installer).apply()
        config.value = next
        dev.nostafobic.qefto.design.QeftoStyle.set(next.motion, next.bar)
        EffectQuality.choose(next.effects)
        dev.nostafobic.qefto.design.Lang.of(next.language)?.let { dev.nostafobic.qefto.design.QeftoLang.set(app, it) }
    }

    @Synchronized fun enqueue(plan: DownloadPlan): DownloadJob = enqueue(listOf(plan)).single()

    /** 374: a whole playlist in one go, the first of [plans] first in line (the newest job stands at the list's top). */
    @Synchronized fun enqueue(plans: List<DownloadPlan>, status: (DownloadPlan) -> String? = { null }): List<DownloadJob> {
        val added = plans.map { plan -> DownloadJob(plan = plan).let { job -> status(plan)?.let { job.copy(status = it) } ?: job } }
        saveJobs(added.asReversed() + jobs.value)
        return added
    }

    fun get(id: String) = jobs.value.firstOrNull { it.id == id }

    @Synchronized fun update(id: String, change: (DownloadJob) -> DownloadJob) {
        val before = get(id) ?: return
        // Speed and time left belong to the transfer; never carry them into processing or a finished state.
        val after = change(before).let { if (it.state == JobState.DOWNLOADING) it else it.copy(speed = "", eta = -1, done = -1, size = -1) }
        saveJobs(jobs.value.map { if (it.id == id) after else it },
            // How far a download is isn't worth a write: after a restart it's shown as interrupted, whatever it had.
            keep = before.state != JobState.DOWNLOADING || after.state != JobState.DOWNLOADING)
    }

    @Synchronized fun beginCaptionRetry(id: String): DownloadJob? {
        val job = get(id) ?: return null
        if (!job.missingCaptions || job.addingCaptions || job.state != JobState.DONE || job.retryAt > System.currentTimeMillis()) return null
        update(id) { it.copy(addingCaptions = true, status = msg("Retrying subtitles")) }
        return job
    }

    @Synchronized fun dismiss(id: String): DownloadJob? {
        val job = get(id) ?: return null
        if (job.state.active || job.addingCaptions) return null
        saveJobs(jobs.value.filter { it.id != id })
        return job
    }

    /** rc7: a download the user stopped leaves the queue (owner: a stopped download isn't a failure). */
    @Synchronized fun drop(id: String) { if (get(id) != null) saveJobs(jobs.value.filter { it.id != id }) }

    @Synchronized fun undo(job: DownloadJob) {
        if (get(job.id) == null) saveJobs((jobs.value + job).sortedByDescending { it.created })
    }

    /**
     * 374: the list changes at once and is written after, off this thread, with whatever came in the meantime: each change
     * wrote the whole queue, so queueing a playlist of 300 wrote it 300 times on the main thread, longer each time, and so
     * did cancelling it; a running download wrote it again every 0.65 s. [keep] false: nothing in it needs writing.
     */
    private fun saveJobs(items: List<DownloadJob>, keep: Boolean = true) {
        jobs.value = items
        if (keep && !writing.getAndSet(true)) disk.execute {
            writing.set(false)
            prefs.edit().putString("queue", JSONArray(jobs.value.map { it.json() }).toString()).apply()
        }
    }

    private val writing = java.util.concurrent.atomic.AtomicBoolean(false)
    private val disk = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "qefto-queue").apply { isDaemon = true } }

    // rc7: downloads stopped by an older version (kept as Cancelled under Failed) are left out.
    private fun readJobs() = readArray("queue").mapNotNull { runCatching { DownloadJob.read(it) }.getOrNull() }.filter { it.state != JobState.CANCELLED }

    private fun readArray(key: String): List<JSONObject> {
        val array = runCatching { JSONArray(prefs.getString(key, "[]")) }.getOrElse { JSONArray() }
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    companion object {
        @Volatile private var instance: GrabStore? = null
        fun get(context: Context): GrabStore = instance ?: synchronized(this) {
            instance ?: GrabStore(context.applicationContext).also { instance = it }
        }
    }
}

/** Set once [movedHubPort] has run (2.0.1 part 4). */
private const val PORT_MOVED = "hubPort31125"

/**
 * 2.0.1 part 4 (owner, item 18): the hub's default port is 31125 now. A phone still on the old default (7743) moves with
 * it, once; a port the user chose stays.
 */
internal fun movedHubPort(prefs: android.content.SharedPreferences): Int {
    if (!prefs.getBoolean(PORT_MOVED, false)) {
        val edit = prefs.edit().putBoolean(PORT_MOVED, true)
        if (prefs.getInt("hubPort", Preferences.OLD_HUB_PORT) == Preferences.OLD_HUB_PORT) edit.putInt("hubPort", Preferences.HUB_PORT)
        edit.apply()
    }
    return prefs.getInt("hubPort", Preferences.HUB_PORT)
}

fun durationText(seconds: Long): String {
    val total = seconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val tail = (total % 60).toString().padStart(2, '0')
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$tail" else "$minutes:$tail"
}

/** A media position as m:ss.t (tenths), for player and broadcast timelines. */
internal fun clock(ms: Long): String {
    val tenths = (ms / 100) % 10
    return durationText(ms / 1000) + ".$tenths"
}

fun normalizedLink(value: String): String? {
    val first = Regex("https?://[^\\s<>]+", RegexOption.IGNORE_CASE).find(value.trim())?.value
        ?: value.trim().takeIf { it.isNotEmpty() && it.none(Char::isWhitespace) }?.let { "https://$it" }
        ?: return null
    val uri = runCatching { java.net.URI(first) }.getOrNull() ?: return null
    val host = uri.host ?: return null
    if (!(host.contains('.') || host.contains(':') || host == "localhost") || uri.userInfo != null) return null
    return uri.toASCIIString()
}
