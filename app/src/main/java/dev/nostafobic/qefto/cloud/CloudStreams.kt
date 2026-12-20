package dev.nostafobic.qefto.cloud

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.io.InterruptedIOException

/**
 * Songs (beta32) and videos (beta33) played straight from the cloud. The player gets a
 * `qefto-cloud://cloud/<id>/<name>` address per file (or `qefto-cloud://safe/…`) and reads it through [CloudDataSource], which asks [Cloud] for a [CloudReader]:
 * only the part being played is downloaded and decrypted, in memory. The name at the end only tells the player the
 * file's type.
 * rc32 (N-305): an account other than the first adds `?a=<account>`; the first's addresses are as they always were, so
 * Continue watching keeps playing them.
 */
object CloudStreams {
    const val SCHEME = "qefto-cloud"
    private const val ACCOUNT = "a"

    fun uri(space: CloudSpace, node: CloudNode, account: String): Uri = Uri.Builder().scheme(SCHEME).authority(space.name.lowercase()).appendPath(node.id)
        .appendPath(if (space == CloudSpace.Safe) safeName(node.name) else node.name)
        .apply { if (account != CloudAccounts.FIRST) appendQueryParameter(ACCOUNT, account) }.build()

    /** The account a cloud address belongs to: its `a`, or the first account for an address from before rc32. */
    fun account(uri: Uri): String = runCatching { uri.getQueryParameter(ACCOUNT) }.getOrNull()?.takeIf { it.isNotBlank() } ?: CloudAccounts.FIRST

    /** The cloud that plays [uri] (its account's, whichever is on screen). */
    fun cloudFor(context: Context, uri: Uri): Cloud = Cloud.of(context, account(uri))

    /**
     * beta72: a Safe file's address ends in "file" and its extension only ("file.mp3"), never its name: playing it shows
     * the address to apps that control playback (Bluetooth, watches). The extension stays so the player knows the kind.
     */
    internal fun safeName(name: String): String =
        "file" + name.substringAfterLast('.', "").takeIf { it.isNotEmpty() && it.length <= 8 && it.all(Char::isLetterOrDigit) }?.let { ".$it" }.orEmpty()

    fun isCloud(uri: Uri?) = uri?.scheme == SCHEME

    /** The space and node id in [uri], or null when it isn't a cloud address. */
    fun parse(uri: Uri?): Pair<CloudSpace, String>? {
        if (uri == null || !isCloud(uri)) return null
        val space = CloudSpace.entries.firstOrNull { it.name.equals(uri.authority, ignoreCase = true) } ?: return null
        val id = uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return space to id
    }
}

/** Reads a `qefto-cloud://` address for the player (beta32). Blocking calls run on the player's loading thread. */
@OptIn(UnstableApi::class)
class CloudDataSource(context: Context) : BaseDataSource(true) {
    private val app = context.applicationContext
    private var uri: Uri? = null
    private var reader: CloudReader? = null
    private var position = 0L
    private var remaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val (space, id) = CloudStreams.parse(dataSpec.uri) ?: throw IOException("Not a Qefto Cloud address.")
        // rc32: read through the address's own account (it wakes if it was asleep).
        val cloud = CloudStreams.cloudFor(app, dataSpec.uri)
        val stream = blocking { cloud.streamReader(space, id) }
        stream.users.incrementAndGet()
        reader = stream
        position = dataSpec.position
        if (position > stream.length) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        remaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) minOf(dataSpec.length, stream.length - position) else stream.length - position
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining <= 0) return C.RESULT_END_OF_INPUT
        val stream = reader ?: throw IOException("Not open.")
        val want = minOf(length.toLong(), remaining).toInt()
        val n = blocking { stream.read(position, buffer, offset, want) }
        if (n < 0) return C.RESULT_END_OF_INPUT
        position += n
        remaining -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        reader?.users?.decrementAndGet()
        reader = null
        if (opened) { opened = false; transferEnded() }
    }

    /** Runs [block], turning the player's cancel (an interrupt) and any failure into the IOExceptions it expects. */
    private fun <T> blocking(block: suspend () -> T): T = try {
        runBlocking { block() }
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        throw InterruptedIOException("Stopped.")
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw InterruptedIOException("Stopped.")
    } catch (e: IOException) {
        dev.nostafobic.qefto.QeftoLog.w("cloud", "Stream read failed: ${e.javaClass.simpleName}: ${e.message}")
        throw e
    } catch (e: Exception) {
        // beta35: the beta log says why a song or video couldn't be fetched (ids and Telegram's answer, never names).
        dev.nostafobic.qefto.QeftoLog.w("cloud", "Stream read failed: ${e.javaClass.simpleName}: ${e.message}")
        throw IOException(e.message ?: "Couldn't read from your cloud.", e)
    }
}

/**
 * The player's network source (beta32): `qefto-cloud://` addresses go to [CloudDataSource], everything else to
 * Media3's HTTP source as before. Local files, content and assets never get here; Media3's DefaultDataSource
 * handles those itself.
 */
@OptIn(UnstableApi::class)
class QeftoNetworkDataSource(private val cloud: DataSource, private val http: DataSource) : DataSource {
    private var current: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        cloud.addTransferListener(transferListener)
        http.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val source = if (CloudStreams.isCloud(dataSpec.uri)) cloud else http
        current = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = (current ?: throw IOException("Not open.")).read(buffer, offset, length)
    override fun getUri(): Uri? = current?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = current?.responseHeaders ?: emptyMap()
    override fun close() { current?.close(); current = null }

    class Factory(private val context: Context) : DataSource.Factory {
        private val http = DefaultHttpDataSource.Factory()
        override fun createDataSource(): DataSource = QeftoNetworkDataSource(CloudDataSource(context.applicationContext), http.createDataSource())
    }
}
