package dev.nostafobic.qefto

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.File

/**
 * rc17 (owner: an 8 GB file from a browser said "There is insufficient storage for this file."): the hub phone's
 * Received folder as the place files it accepts are written while they arrive ([GrabFiles.begin]), so a file needs
 * its size free once instead of twice. Each file being written is listed until it's finished or removed; one left
 * half-written because QEFTO was closed is removed the next time QEFTO starts ([clearLeftovers]).
 */
internal class HubReceived(context: Context) : ReceivedPlace {
    private val app = context.applicationContext
    private val destination get() = GrabStore.get(app).settings.value.destination.copy(section = "Received")

    override fun free(): Long? = GrabFiles.freeSpace(app, destination)

    override fun open(name: String, mime: String, size: Long): ReceivedSink? = try {
        GrabFiles.begin(app, destination, name)?.let { Saving(app, it) }
    } catch (e: Exception) {
        // Staged and copied once complete instead, as before rc17 (the copy reports its own error if it fails too).
        QeftoLog.w("hub", "Couldn't save a received file straight into Received (${e.javaClass.simpleName}); staging it")
        null
    }

    /** A file being written into Received, listed while it is. */
    class Saving internal constructor(private val app: Context, private val save: PendingSave) : ReceivedSink {
        init { note(app, save.location, true) }
        override fun write(offset: Long, data: ByteArray) = save.write(offset, data)
        fun finish(): SavedFile = try { save.finish() } finally { note(app, save.location, false) }
        override fun abandon() { save.abandon(); note(app, save.location, false) }
    }

    companion object {
        private const val PREFS = "hub_receiving"
        private const val KEY = "writing"
        private val lock = Any()

        private fun note(context: Context, location: String, writing: Boolean) = synchronized(lock) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableSet()
            if (writing) now.add(location) else now.remove(location)
            prefs.edit().putStringSet(KEY, now).commit()
        }

        /**
         * Called once when QEFTO starts: anything still listed was being written when QEFTO closed, so it's removed
         * (a Downloads entry only while still pending). The list is taken at once; the removing runs in the background.
         */
        fun clearLeftovers(context: Context) {
            val app = context.applicationContext
            val left = synchronized(lock) {
                val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                prefs.getStringSet(KEY, emptySet()).orEmpty().toList().also { if (it.isNotEmpty()) prefs.edit().remove(KEY).commit() }
            }
            if (left.isEmpty()) return
            Thread({ left.forEach { runCatching { remove(app, it) } } }, "hub-leftovers").start()
        }

        private fun remove(context: Context, location: String) {
            val kind = location.substringBefore('\t')
            val where = location.substringAfter('\t')
            val resolver = context.contentResolver
            when (kind) {
                "file" -> File(where).takeIf { it.name.startsWith(".grab-") && it.name.endsWith(".part") }?.delete()
                "tree" -> DocumentsContract.deleteDocument(resolver, Uri.parse(where))
                "media" -> {
                    val uri = Uri.parse(where)
                    val pending = resolver.query(uri, arrayOf(MediaStore.MediaColumns.IS_PENDING), null, null, null)
                        ?.use { it.moveToFirst() && it.getInt(0) == 1 } ?: false
                    if (pending) resolver.delete(uri, null, null)
                }
            }
            QeftoLog.i("hub", "Removed a received file left half-written when Qefto closed")
        }
    }
}
