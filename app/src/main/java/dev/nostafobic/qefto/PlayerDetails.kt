package dev.nostafobic.qefto

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.CloudStreams
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.dateTimeText
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.Category
import dev.nostafobic.qefto.files.FileSort
import dev.nostafobic.qefto.files.PhoneFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * ⋯ › Details (2.1.0 rc3 list, part 2; N-332): what the playing video is and where it lives. 2.1.0 (owner after rc10:
 * the player back to 2.0.0's; N-352): the page under the picture, with its other videos and the Library's order, is
 * gone (it was PlayerPage.kt); what's left finds the playing file on its side for its size, place and date.
 */

/** Where the playing video is: its side ([source]), its size and date when the side knows them, and its place as people say it. */
@Immutable
internal data class PlayingFile(val source: Source, val size: Long = 0, val added: Long = 0,
    /** "Download › Movies", "Cloud › Films". */
    val place: String = "") {
    enum class Source { Phone, Cloud, Safe, Hub, Queue }

    companion object {
        /** "Download › Movies" for a phone file in [folder] (its storage's root left out). */
        fun phonePlace(folder: String): String {
            val root = android.os.Environment.getExternalStorageDirectory()?.path ?: "/storage/emulated/0"
            val inside = folder.removePrefix(root).trim('/')
            return if (inside.isBlank()) tr("Internal storage") else inside.split('/').filter { it.isNotBlank() }.joinToString(" › ")
        }

        /**
         * The playing [entry] as its side knows it: a cloud space's file for a cloud address, a broadcast's for a hub
         * address, the phone's videos otherwise (Files, the Library and Open with pass its name). Not found there (no
         * access, the cloud closed): only what the player itself has read.
         */
        suspend fun find(context: Context, entry: QueueEntry?, hidden: Boolean): PlayingFile = withContext(Dispatchers.IO) {
            val uri = entry?.uri ?: return@withContext PlayingFile(Source.Queue)
            when {
                CloudStreams.isCloud(uri) -> {
                    val (space, id) = CloudStreams.parse(uri) ?: return@withContext PlayingFile(Source.Queue)
                    val cloud = Cloud.of(context, CloudStreams.account(uri))
                    val source = if (space == CloudSpace.Safe) Source.Safe else Source.Cloud
                    val index = runCatching { cloud.engineFor(space)?.index }.getOrNull() ?: return@withContext PlayingFile(source)
                    val node = index.get(id) ?: return@withContext PlayingFile(source)
                    val place = (listOf(if (space == CloudSpace.Safe) tr("Safe") else tr("Cloud")) + index.path(node.parent).map { it.name }).joinToString(" › ")
                    PlayingFile(source, node.size, cloudDate(node), place)
                }
                uri.scheme == "http" || uri.scheme == "https" -> PlayingFile(Source.Hub)
                else -> {
                    val files = runCatching { PhoneFiles.category(context, Category.Videos, FileSort("date", descending = true), hidden) }.getOrNull().orEmpty()
                    val path = if (uri.scheme == "file") uri.path else null
                    val file = files.firstOrNull { it.path == path } ?: files.firstOrNull { it.name == entry.title }
                        ?: return@withContext PlayingFile(Source.Queue)
                    PlayingFile(Source.Phone, file.size, file.modified, file.file.parent?.let(::phonePlace).orEmpty())
                }
            }
        }
    }
}

/** What the player has read of the video itself, for ⋯ › Details (beta-style labels people know). */
@Immutable
internal data class VideoDetails(val width: Int = 0, val height: Int = 0, val fps: Float = 0f, val video: String = "", val audio: String = "", val channels: Int = 0) {
    companion object {
        fun codec(mime: String?): String = when (mime) {
            "video/avc" -> "H.264"
            "video/hevc" -> "HEVC"
            "video/av01" -> "AV1"
            "video/x-vnd.on2.vp9" -> "VP9"
            "video/x-vnd.on2.vp8" -> "VP8"
            "video/mp4v-es" -> "MPEG-4"
            "video/mpeg2" -> "MPEG-2"
            "video/dolby-vision" -> "Dolby Vision"
            "audio/mp4a-latm" -> "AAC"
            "audio/ac3" -> "Dolby Digital"
            "audio/eac3", "audio/eac3-joc" -> "Dolby Digital Plus"
            "audio/true-hd" -> "Dolby TrueHD"
            "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
            "audio/opus" -> "Opus"
            "audio/vorbis" -> "Vorbis"
            "audio/mpeg" -> "MP3"
            "audio/flac" -> "FLAC"
            "audio/raw" -> "PCM"
            null, "" -> ""
            else -> mime.substringAfter('/').uppercase().take(12)
        }
        fun channels(count: Int): String = when (count) { 1 -> tr("Mono"); 2 -> tr("Stereo"); 6 -> num("5.1"); 8 -> num("7.1"); else -> if (count > 0) tr("{} channels", count) else "" }
    }
}

/**
 * The file's details: what it is, where it lives, its picture, sound and subtitles. Part 2 (owner, N-332): in the
 * video's ⋯ menu, the last section (it was a card on the page, folded to one line until tapped).
 */
@Composable
internal fun DetailsSection(view: PlayerView, where: PlayingFile?) {
    val context = LocalContext.current
    val d = view.details
    val picture = listOfNotNull(
        if (d.width > 0) num("${d.width} × ${d.height}") else null,
        d.fps.takeIf { it > 0f }?.let { num(if (it % 1f < 0.01f) "${it.toInt()} fps" else "%.2f fps".format(it)) },
        d.video.ifBlank { null },
    ).joinToString(" · ")
    val sound = listOfNotNull(d.audio.ifBlank { null }, VideoDetails.channels(d.channels).ifBlank { null },
        view.audioTracks.size.takeIf { it > 1 }?.let { tr("{} tracks", it) }).joinToString(" · ")
    val subtitles = view.textTracks.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.label } ?: tr("None")
    val file = view.queue.getOrNull(view.index)?.title.orEmpty()
    val rows = listOfNotNull(
        file.takeIf { it.isNotBlank() && where?.source != PlayingFile.Source.Safe }?.let { tr("File") to it },
        where?.place?.takeIf { it.isNotBlank() }?.let { tr("Where") to it },
        where?.size?.takeIf { it > 0 }?.let { tr("Size") to num(Formatter.formatFileSize(context, it)) },
        picture.takeIf { it.isNotBlank() }?.let { tr("Picture") to it },
        sound.takeIf { it.isNotBlank() }?.let { tr("Sound") to it },
        tr("Subtitles") to subtitles,
        where?.added?.takeIf { it > 0 }?.let { tr("Added") to dateTimeText(context, it) },
    )
    dev.nostafobic.qefto.design.SectionCard(tr("Details"), icon = R.drawable.ic_info, spacing = QeftoSpace.s) {
        for ((label, value) in rows) Row(Modifier.fillMaxWidth()) {
            QeftoText(label, Modifier.width(88.dp), style = Qefto.type.callout, color = QeftoColors.Muted)
            QeftoText(value, Modifier.weight(1f), style = Qefto.type.callout)
        }
    }
}
