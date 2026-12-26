package dev.nostafobic.qefto

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.CloudStreams
import dev.nostafobic.qefto.cloud.engineFor
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 2.1.1 (the owner: "All videos load vertically at the start, even if it's a full screen video"; N-395): whether a video is
 * wide, known before the player opens, so its first picture is already sideways. The player used to learn it from the
 * video itself, a moment after it was on screen.
 *
 * - A phone's file: read from its own header, turned as it was filmed.
 * - A cloud video: its preview, which is upright whatever the camera wrote (the sizes kept by older uploads aren't).
 * - A broadcast's: what the host says ([BroadcastItem.wide]).
 * - Any of them that played before: the shape it had ([PlaybackMemory.Entry.wide]).
 *
 * Null when none of them know: the player opens as the phone is held and turns once the video says.
 */
internal object VideoShape {
    fun wide(width: Int, height: Int, rotation: Int = 0): Boolean? =
        if (width <= 0 || height <= 0) null
        else (if (rotation % 180 != 0) height.toFloat() / width else width.toFloat() / height) > PlayerRotation.WIDE

    /** [uri]'s shape, called [name]; [secure]: a Safe file, never looked for in what was played. */
    fun of(context: Context, uri: Uri, name: String, secure: Boolean = false): Boolean? {
        if (GrabFiles.mimeType(name).startsWith("audio/")) return null
        val played = if (secure) null else PlaybackMemory.entry(context, PlaybackMemory.key(name))?.wide
        return when {
            CloudStreams.isCloud(uri) -> cloud(context, uri, played)
            uri.scheme == "http" || uri.scheme == "https" -> played
            else -> file(context, uri) ?: played
        }
    }

    private fun cloud(context: Context, uri: Uri, played: Boolean?): Boolean? = runCatching {
        val (space, id) = CloudStreams.parse(uri) ?: return played
        val cloud = CloudStreams.cloudFor(context, uri)
        val preview = (if (space == CloudSpace.Safe) cloud.safeThumbs else cloud.thumbs).get(id, 1)
        preview?.let { wide(it.width, it.height) } ?: played ?: cloud.engineFor(space)?.index?.get(id)?.let { wide(it.width, it.height) }
    }.getOrDefault(played)

    private val readers = Executors.newCachedThreadPool { Thread(it, "video-shape").apply { isDaemon = true } }

    /** From the file's header; a file that takes longer than [READ_MS] isn't waited for. */
    private fun file(context: Context, uri: Uri): Boolean? = Reading(context, uri, null).get()

    private class Reading(context: Context, val uri: Uri, private val played: Boolean?) {
        private val app = context.applicationContext
        private val until = SystemClock.uptimeMillis() + READ_MS
        private val shape = readers.submit(Callable { MediaMetadataRetriever().use { r -> r.setDataSource(app, uri); of(r) } })
        fun get(): Boolean? = runCatching { shape.get((until - SystemClock.uptimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS) }
            .onFailure { shape.cancel(true) }.getOrNull() ?: played
    }

    @Volatile private var reading: Reading? = null

    /**
     * 2.2.1: [of] at a tap, which stood still while a phone's file was read. That file's header is read while the player's
     * screen is on its way, and the screen asks for it with [read]; for it this is null, for the others what's known.
     */
    fun ask(context: Context, uri: Uri, name: String, secure: Boolean = false): Boolean? {
        reading = null
        if (CloudStreams.isCloud(uri) || uri.scheme == "http" || uri.scheme == "https" || GrabFiles.mimeType(name).startsWith("audio/")) return of(context, uri, name, secure)
        reading = Reading(context, uri, if (secure) null else PlaybackMemory.entry(context, PlaybackMemory.key(name))?.wide)
        return null
    }

    /** What [ask] left to be read for [uri], once; waited for until [READ_MS] after the tap, not longer. */
    fun read(uri: Uri?): Boolean? = reading?.takeIf { it.uri == uri }?.also { reading = null }?.get()

    fun of(r: MediaMetadataRetriever): Boolean? {
        fun number(key: Int) = r.extractMetadata(key)?.toIntOrNull() ?: 0
        return wide(number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH), number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT),
            number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION))
    }

    private const val READ_MS = 250L
}
