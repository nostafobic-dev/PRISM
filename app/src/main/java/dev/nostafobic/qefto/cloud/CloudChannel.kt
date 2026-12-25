// Cloud › opening the cloud: finding or making the QEFTO Cloud channel, its key message, a new passphrase,
// unlock and recovery, refresh. Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import dev.nostafobic.qefto.CrashLog
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.R
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.ByteArrayOutputStream
import dev.nostafobic.qefto.cloud.Cloud.Companion.CHANNEL
import dev.nostafobic.qefto.cloud.Cloud.Companion.CHANNEL_NAMED
import dev.nostafobic.qefto.cloud.Cloud.Companion.CHANNEL_PHOTO
import dev.nostafobic.qefto.cloud.Cloud.Companion.RELABELLED
import dev.nostafobic.qefto.cloud.Cloud.Companion.RELABEL_GAP_MS
import dev.nostafobic.qefto.cloud.Cloud.Companion.MASTER
import dev.nostafobic.qefto.cloud.Cloud.Companion.KEYCHAIN_SEEN
import dev.nostafobic.qefto.cloud.Cloud.Companion.KEYCHAIN_AT
import dev.nostafobic.qefto.cloud.Cloud.Companion.CHANNEL_TITLE
import dev.nostafobic.qefto.cloud.Cloud.Companion.INDEX
import dev.nostafobic.qefto.cloud.Cloud.Companion.SAFE_KEYCHAIN

internal suspend fun Cloud.prepare(client: Telegram) {
    try {
        // The channel this phone used last time: the saved cloud key belongs to it.
        val previousChannel = secrets.plain(CHANNEL)?.toLongOrNull()
        val stored = secrets.get(MASTER)
        QeftoLog.i("cloud", "Opening the cloud · channel known: ${previousChannel != null} · key saved: ${stored != null}")
        // Root of "couldn't read your cloud's key" (beta15): right after it starts, Telegram's library is still
        // connecting and, keeping no messages on the phone, knows nothing about the channel yet, so early answers
        // are errors or empty. Wait until it's connected and caught up; offline, go on after 20 s.
        phaseState.value = CloudPhase.Preparing(msg("Connecting to Telegram"))
        val connected = kotlinx.coroutines.withTimeoutOrNull(20_000) { client.connection.first { it is TdApi.ConnectionStateReady } } != null
        QeftoLog.i("cloud", if (connected) "Telegram is connected" else "Telegram isn't connected after 20 s (${client.connection.value?.javaClass?.simpleName}); going on")
        phaseState.value = CloudPhase.Preparing(msg("Finding your Qefto Cloud"))
        val me = client.send(TdApi.GetMe())
        account = listOf(me.firstName, me.lastName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { tr("your account") }
        // rc33: the same Telegram account already here under an earlier account: this one is being signed out.
        if (!loadProfile(client, me)) return
        var createdNow = false
        val search = findChannel(client, previousChannel, connected)
        QeftoLog.i("cloud", "Channel search: $search")
        val chat = when (val choice = channelChoice(search, previousChannel, stored != null)) {
            is ChannelChoice.Use -> choice.chat
            ChannelChoice.CantReach -> {
                phaseState.value = CloudPhase.Failed(msg("Qefto couldn't reach your Qefto Cloud channel just now. Your files are safe. Check your connection and tap Try again."))
                return
            }
            ChannelChoice.Create -> {
                phaseState.value = CloudPhase.Preparing(msg("Creating your private Qefto Cloud channel"))
                createdNow = true
                createChannel(client).also { QeftoLog.i("cloud", "Created a new Qefto Cloud channel") }
            }
        }
        secrets.putPlain(CHANNEL, chat.toString())
        // Keep the channel open: in channels, Telegram sends updates (other phones' uploads) only for open chats.
        runCatching { client.send(TdApi.OpenChat(chat)) }
        backend = TelegramCloud(client, chat, me.isPremium)
        var found: Keychain? = null
        var problem: Exception? = null
        // With this channel's key already on the phone, one short look is enough (offline, Telegram holds requests
        // until it's back); otherwise look a few times, as Telegram can answer slowly or partly right after it starts.
        val fallback = stored != null && previousChannel == chat
        for (attempt in 0 until if (createdNow || fallback) 1 else 4) {
            if (attempt > 0) { phaseState.value = CloudPhase.Preparing(msg("Reading your cloud's key")); delay(1500L * attempt) }
            found = try { readKeychain(backend!!, if (fallback) 12_000 else 30_000) }
                catch (e: CancellationException) { throw e } catch (e: Exception) { problem = e; null }
            if (found != null) break
        }
        keychain = found
        QeftoLog.i("cloud", if (found != null) "Key message read" else "Key message not read: ${problem?.let { it.javaClass.simpleName + " " + it.message } ?: "none in the channel"}")
        // Empty only when just made, or when nothing about it is known here and Telegram, connected, confirms it has
        // no messages. An unloaded chat's "last message" is empty too, which once offered a new passphrase.
        val known = previousChannel == chat && (stored != null || secrets.text(KEYCHAIN_SEEN) != null || secrets.plain(KEYCHAIN_AT) != null)
        val emptyChannel = createdNow || (found == null && !known && connected && channelIsEmpty(client, chat))
        val step = keyStep(found, seenKeychain(), stored != null, previousChannel == chat, emptyChannel)
        QeftoLog.i("cloud", "Decision: $step (empty: $emptyChannel, known: $known)")
        when (step) {
            KeyStep.Open -> {
                if (found == null) {
                    // Telegram didn't hand over the key message, but this phone already holds this cloud's key (beta13).
                    // Not recorded in the error report: it keeps one error, and a real crash matters more.
                    scope.launch { rereadKeychain() }
                }
                open(stored!!)
            }
            KeyStep.Unlock -> phaseState.value = CloudPhase.Unlock()
            KeyStep.NewPassphrase -> phaseState.value = CloudPhase.NewPassphrase()
            // A channel that already has messages has a key somewhere: never make a second one (that would hide every file).
            KeyStep.CantRead -> {
                problem?.let { CrashLog.record(context, it, fatal = false) }
                val wait = (problem as? TelegramException)?.retryAfter
                phaseState.value = CloudPhase.Failed(
                    if (wait != null) msg("Telegram asked Qefto to wait {}s before reading your cloud. Your files are safe. Tap Try again after that.", wait)
                    else if (problem != null) msg("Qefto couldn't read your cloud's key from Telegram just now. Your files are safe. Wait a minute and tap Try again. (Details: You → Last error report.)")
                    else msg("Qefto couldn't read your cloud's key from Telegram just now. Your files are safe. Wait a minute and tap Try again."))
            }
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        QeftoLog.e("cloud", "Opening the cloud failed", e)
        phaseState.value = CloudPhase.Failed(msg("Couldn't open your Qefto Cloud: {}", authError(e)))
    }
}

/** Whether the channel has no messages at all, asked a few times (TDLib may answer before it has loaded any). */
private suspend fun Cloud.channelIsEmpty(client: Telegram, chat: Long): Boolean {
    repeat(3) { attempt ->
        val count = runCatching { kotlinx.coroutines.withTimeoutOrNull(10_000) { client.send(TdApi.GetChatHistory(chat, 0, 0, 10, false)).totalCount } }.getOrNull()
            ?: return false
        if (count > 0) return false
        delay(700L * (attempt + 1))
    }
    return runCatching { client.send(TdApi.GetChat(chat)).lastMessage == null }.getOrDefault(false)
}

/** The keychain this phone last unlocked; while it's unchanged, the saved key opens the cloud without asking. */
private fun Cloud.seenKeychain(): Keychain? = secrets.text(KEYCHAIN_SEEN)?.let { runCatching { Keychain.read(it) }.getOrNull() }

/**
 * The cloud's key message: by the id this phone saw last time (one quick request), then the pinned message, then
 * the newest key in the log. Throws the last error when Telegram didn't answer and nothing was found.
 */
private suspend fun Cloud.readKeychain(backend: TelegramCloud, timeoutMs: Long): Keychain? {
    var answered = false
    val found = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { lookUpKeychain(backend).also { answered = true } }
    if (!answered) throw java.io.IOException(msg("Telegram didn't answer within {} seconds.", timeoutMs / 1000))
    return found
}

private suspend fun Cloud.lookUpKeychain(backend: TelegramCloud): Keychain? {
    var failure: Exception? = null
    suspend fun look(way: String, block: suspend () -> Pair<Long, String>?): Keychain? = try {
        block()?.let { (id, text) -> CloudMessages.readKeychain(text)?.also { secrets.putPlain(KEYCHAIN_AT, "${backend.chatId}:$id") } }
            .also { QeftoLog.i("cloud", "Key by $way: ${if (it != null) "found" else "not there"}") }
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        QeftoLog.w("cloud", "Key by $way: ${e.javaClass.simpleName} ${e.message}"); failure = e; null
    }
    val known = secrets.plain(KEYCHAIN_AT)?.split(':')?.takeIf { it.size == 2 && it[0] == backend.chatId.toString() }?.get(1)?.toLongOrNull()
    if (known != null) look("its saved message id") { backend.text(known) }?.let { return it }
    look("the pinned message") { backend.pinned() }?.let { return it }
    look("reading the channel") { backend.texts(0).lastOrNull { CloudMessages.readKeychain(it.second) != null } }?.let { return it }
    failure?.let { throw it }
    return null
}

/** After opening with the saved key, reads the key message again later, for changing the passphrase. */
private suspend fun Cloud.rereadKeychain() {
    for (wait in listOf(20_000L, 60_000L, 180_000L)) {
        delay(wait)
        val backend = backend ?: return
        runCatching { readKeychain(backend, 60_000) }.getOrNull()?.let { keychain = it; return }
    }
}

/**
 * The channel QEFTO (or PRISM, before the rename) made for this account, by the marker in its description. Quick paths
 * first: the channel this phone used before (loaded from what TDLib keeps on the phone, so it's found before the chat
 * list has loaded), then chats titled "QEFTO Cloud" or "PRISM Cloud", then channels the user created (from the archive,
 * where QEFTO puts it, and the main list). Channels the user only follows are never looked into.
 */
private suspend fun Cloud.findChannel(client: Telegram, saved: Long?, connected: Boolean): ChannelSearch {
    val checked = HashSet<Long>()
    var unsure = !connected
    suspend fun look(id: Long): Boolean = when (kotlinx.coroutines.withTimeoutOrNull(15_000) { qeftoChannel(client, id) }) {
        true -> true
        false -> false
        null -> { unsure = true; QeftoLog.w("cloud", "Couldn't check channel $id"); false }
    }
    suspend fun check(id: Long): Boolean = checked.add(id) && look(id)
    // The saved channel isn't marked as checked: if loading it from the phone wasn't enough, the searches below can
    // still find it (with what Telegram needs to reach it), instead of skipping it and making a second channel.
    if (saved != null) {
        loadChannel(client, saved)
        if (look(saved)) return ChannelSearch.Found(saved)
    }
    val titled = LinkedHashSet<Long>()
    for (title in Cloud.CHANNEL_TITLES) {
        runCatching { titled += client.send(TdApi.SearchChats(title, 20)).chatIds.toList() }
        runCatching { titled += client.send(TdApi.SearchChatsOnServer(title, 20)).chatIds.toList() }.onFailure { unsure = true }
    }
    titled.firstOrNull { check(it) }?.let { return ChannelSearch.Found(it) }
    phaseState.value = CloudPhase.Preparing(msg("Looking through your channels"))
    for (list in listOf(TdApi.ChatListArchive(), TdApi.ChatListMain())) {
        runCatching { client.send(TdApi.LoadChats(list, 100)) }
        val ids = runCatching { client.send(TdApi.GetChats(list, 300)).chatIds.toList() }.getOrElse { unsure = true; emptyList() }
        val own = ids.filter { id ->
            val type = runCatching { client.send(TdApi.GetChat(id)) }.getOrNull()?.type as? TdApi.ChatTypeSupergroup ?: return@filter false
            type.isChannel && runCatching { client.send(TdApi.GetSupergroup(type.supergroupId)).status is TdApi.ChatMemberStatusCreator }.getOrDefault(false)
        }
        own.firstOrNull { check(it) }?.let { return ChannelSearch.Found(it) }
    }
    return if (unsure) ChannelSearch.Unsure else ChannelSearch.None
}

/** Makes TDLib know the channel [chat] from the supergroup it keeps on the phone, before its chat list has loaded. */
private suspend fun Cloud.loadChannel(client: Telegram, chat: Long) {
    val supergroup = -1_000_000_000_000L - chat
    if (supergroup <= 0) return
    if (runCatching { client.send(TdApi.CreateSupergroupChat(supergroup, false)) }.isSuccess) return
    runCatching { client.send(TdApi.CreateSupergroupChat(supergroup, true)) }
}

/** True when [id] is a QEFTO Cloud channel, false when it certainly isn't (or is gone), null when Telegram didn't say. */
private suspend fun Cloud.qeftoChannel(client: Telegram, id: Long): Boolean? {
    val chat = try { client.send(TdApi.GetChat(id)) } catch (e: TelegramException) { return if (e.code == 400) false else null }
    val type = chat.type as? TdApi.ChatTypeSupergroup ?: return false
    if (!type.isChannel) return false
    val info = try { client.send(TdApi.GetSupergroupFullInfo(type.supergroupId)) }
        catch (e: TelegramException) { return if (e.code == 400 && e.retryAfter == null) false else null }
    return Cloud.marked(info.description)
}

private suspend fun Cloud.createChannel(client: Telegram): Long {
    val chat = client.sendPatiently(TdApi.CreateNewSupergroupChat().apply {
        title = CHANNEL_TITLE
        isChannel = true
        description = Cloud.DESCRIPTION
    })
    // Keep it quiet and out of the way: muted and archived.
    runCatching {
        client.send(TdApi.SetChatNotificationSettings(chat.id, TdApi.ChatNotificationSettings().apply {
            useDefaultMuteFor = false; muteFor = Int.MAX_VALUE
            useDefaultSound = true; useDefaultShowPreview = true; useDefaultMuteStories = true; useDefaultStorySound = true
            useDefaultShowStoryPoster = true; useDefaultDisablePinnedMessageNotifications = true; useDefaultDisableMentionNotifications = true
        }))
    }
    runCatching { client.send(TdApi.AddChatToList(chat.id, TdApi.ChatListArchive())) }
    return chat.id
}

/**
 * 2.0.1 (owner, after rc2: "rename the old PRISM Cloud channel to QEFTO Cloud too"): once the cloud is open (its key
 * message long posted; the cloud's reader skips the "channel renamed" notice), a channel PRISM made gets QEFTO's name
 * and words ([Cloud.renaming]). Its marker stays PRISM's, so a phone still on PRISM keeps finding it. Seen to once per
 * channel on this phone, like the photo: a name the user gives it later stays. Not marked done when Telegram refuses or
 * is offline, so it's tried next time. 2.1.0-rc6 (N-342): QEFTO's capitals become "Qefto", and PRISM's marker
 * Qefto's (Q2 C); what Telegram gives back is read before it counts.
 */
private suspend fun Cloud.nameChannel(chat: Long) {
    if (secrets.plain(CHANNEL_NAMED) == chat.toString()) return
    val client = telegram ?: return
    try {
        val current = client.send(TdApi.GetChat(chat))
        val supergroup = (current.type as? TdApi.ChatTypeSupergroup)?.supergroupId ?: return
        val (title, description) = Cloud.renaming(current.title, client.send(TdApi.GetSupergroupFullInfo(supergroup)).description)
        if (description != null) client.send(TdApi.SetChatDescription(chat, description))
        if (title != null) client.send(TdApi.SetChatTitle(chat, title))
        if (title != null || description != null) {
            val titleNow = client.send(TdApi.GetChat(chat)).title
            val descriptionNow = client.send(TdApi.GetSupergroupFullInfo(supergroup)).description
            if ((title != null && titleNow != title) || (description != null && descriptionNow != description)) {
                QeftoLog.w("cloud", "Channel renamed, but Telegram doesn't show it yet; checked again next time")
                return
            }
            QeftoLog.i("cloud", "Renamed the channel to Qefto's words")
        }
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        QeftoLog.w("cloud", "Channel not renamed: ${e.javaClass.simpleName} ${e.message}")
        return
    }
    secrets.putPlain(CHANNEL_NAMED, chat.toString())
}

/**
 * 2.1.0-rc6 (owner, N-342 Q2 C): the labels PRISM put in the channel ("prism:op1:", "prism:key1:"…) become Qefto's,
 * once the cloud is open: the key message first, then every older entry and caption, [RELABEL_GAP_MS] apart while the
 * cloud stays open. Only the label changes; the message and its file stay. A message Telegram won't let us edit stays
 * as it is; both labels are read forever. Resumable: what's done no longer starts with PRISM's label. Marked done for
 * the channel when the walk ends. PRISM 2.0.0 and QEFTO up to rc5 read only PRISM's labels (the owner chose this).
 */
private suspend fun Cloud.relabel(backend: CloudBackend, chat: Long) {
    if (secrets.plain(RELABELLED) == chat.toString()) return
    try {
        val key = secrets.plain(KEYCHAIN_AT)?.split(':')?.takeIf { it.size == 2 && it[0] == chat.toString() }?.get(1)?.toLongOrNull()
            ?: backend.pinned()?.first
        val (done, refused) = relabelChannel(backend, key, RELABEL_GAP_MS)
        if (done + refused > 0) QeftoLog.i("cloud", "Gave $done message(s) Qefto's labels" + if (refused > 0) "; Telegram kept $refused as they were" else "")
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        QeftoLog.w("cloud", "Relabelling stopped, carried on next time: ${e.javaClass.simpleName} ${e.message}")
        return
    }
    secrets.putPlain(RELABELLED, chat.toString())
}

/**
 * [relabel]'s walk: every message in [backend]'s channel whose text or caption starts with one of PRISM's labels gets
 * today's ([CloudMessages.relabelled]), the key message [key] first, then oldest first, [gapMs] apart. Returns how many
 * Telegram took (read back) and how many it refused. Network errors are thrown, leaving the rest for next time.
 */
internal suspend fun relabelChannel(backend: CloudBackend, key: Long?, gapMs: Long, pause: suspend (Long) -> Unit = { delay(it) }): Pair<Int, Int> {
    val old = backend.messages().mapNotNull { m -> m.text?.let(CloudMessages::relabelled)?.let { m.id to it } }
        .sortedBy { (id, _) -> if (id == key) 0 else 1 }
    var done = 0
    var refused = 0
    old.forEachIndexed { i, (id, text) ->
        if (i > 0) pause(gapMs)
        if (backend.relabel(id, text)) done++ else refused++
    }
    return done to refused
}

/**
 * rc42 (owner: "use QEFTO's default logo as the backup channel's picture"): once the cloud is open (its key message
 * already posted, so the "photo updated" notice never makes a half-made channel look used), a channel with no photo
 * gets QEFTO's default app icon. Seen to once per channel on this phone: a photo the user chose is never replaced, and
 * one they remove later stays removed. Not marked done when Telegram refuses or is offline, so it's tried next time.
 */
private suspend fun Cloud.giveChannelPhoto(chat: Long) {
    if (secrets.plain(CHANNEL_PHOTO) == chat.toString()) return
    val client = telegram ?: return
    val current = runCatching { client.send(TdApi.GetChat(chat)) }.getOrNull() ?: return
    if (current.photo == null) {
        val file = java.io.File(tempDir, "qefto-channel-photo.jpg")
        try {
            withContext(Dispatchers.IO) { file.writeBytes(channelPhoto(context)) }
            // TDLib answers once the photo is uploaded and set, so the file can go right after.
            client.send(TdApi.SetChatPhoto(chat, TdApi.InputChatPhotoStatic(TdApi.InputFileLocal(file.absolutePath))))
            QeftoLog.i("cloud", "Gave the channel Qefto's logo as its photo")
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            QeftoLog.w("cloud", "Channel photo not set: ${e.javaClass.simpleName} ${e.message}")
            return
        } finally { file.delete() }
    }
    secrets.putPlain(CHANNEL_PHOTO, chat.toString())
}

/**
 * rc42: QEFTO's default app icon (Light's tile and white mark) as a square JPEG for the channel's photo. The mark's
 * layer is 108 units with the visible part the inner 72, so it's drawn 1.5 times bigger, as on the home screen; the
 * round crop Telegram shows keeps all of it.
 */
internal fun channelPhoto(context: Context, size: Int = 640): ByteArray {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bitmap)
        canvas.drawColor(context.getColor(R.color.qefto_icon_tile))
        val mark = requireNotNull(context.getDrawable(R.drawable.ic_qefto_launcher))
        val extra = size / 4
        mark.setBounds(-extra, -extra, size + extra, size + extra)
        mark.draw(canvas)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
    } finally { bitmap.recycle() }
}

/** Sets up a new cloud: the passphrase protects the master key; the recovery key is shown once. */
fun Cloud.create(passphrase: CharArray) {
    val backend = backend ?: return
    if (passphrase.size < 8) { phaseState.value = CloudPhase.NewPassphrase(msg("Use at least 8 characters. A short sentence is easiest to remember.")); return }
    phaseState.value = CloudPhase.Preparing(msg("Making your keys"))
    scope.launch {
        try {
            val created = withContext(Dispatchers.Default) { Keychain.create(passphrase) }
            passphrase.fill(' ')
            val id = backend.sendText(CloudMessages.keychain(created.keychain))
            runCatching { backend.pin(id) }
            keychain = created.keychain
            secrets.putText(KEYCHAIN_SEEN, created.keychain.json())
            pendingMaster = created.masterKey
            phaseState.value = CloudPhase.Recovery(RecoveryKey.format(created.recovery))
            created.recovery.fill(0)
        } catch (e: Exception) { phaseState.value = CloudPhase.NewPassphrase(authError(e)) }
    }
}

/** The user has saved the recovery key. */
fun Cloud.recoverySaved() {
    val master = pendingMaster ?: return
    pendingMaster = null
    scope.launch { open(master) }
}

fun Cloud.unlock(passphrase: CharArray) {
    val keys = keychain ?: return
    phaseState.value = CloudPhase.Preparing(msg("Unlocking"))
    scope.launch {
        val master = runCatching { withContext(Dispatchers.Default) { keys.unlock(passphrase) } }.getOrNull()
        passphrase.fill(' ')
        if (master == null) phaseState.value = CloudPhase.Unlock(msg("That passphrase doesn't open this cloud."))
        else { secrets.putText(KEYCHAIN_SEEN, keys.json()); open(master) }
    }
}

fun Cloud.unlockWithRecovery(code: String) {
    val keys = keychain ?: return
    val secret = RecoveryKey.parse(code) ?: run { phaseState.value = CloudPhase.Unlock(msg("That recovery key has a typo. It's 32 letters and digits.")); return }
    scope.launch {
        val master = runCatching { keys.unlockWithRecovery(secret) }.getOrNull()
        if (master == null) phaseState.value = CloudPhase.Unlock(msg("That recovery key doesn't open this cloud."))
        else { secrets.putText(KEYCHAIN_SEEN, keys.json()); open(master) }
    }
}

private suspend fun Cloud.open(master: ByteArray) {
    val backend = backend ?: return
    secrets.put(MASTER, master)
    val saved = savedIndex()
    // A list saved by beta14–16 may hold temporary ids of messages that were still sending: read it again (beta17).
    val cached = saved?.takeUnless { it.hasUnsentIds(::unsentMessageId) }
    if (saved != null && cached == null) QeftoLog.w("cloud", "The saved file list had ids of messages that were still sending; reading it again from Telegram")
    val engine = CloudEngine(backend, master, tempDir, index = cached ?: CloudIndex())
    // The Safe's keychain is an ordinary message in the same channel; the main log's sync spots it.
    engine.onOtherText = { _, text -> CloudMessages.readKeychain(text, safe = true)?.let(::foundSafe) }
    // Deleted on another phone (beta19): forget the old Safe here too; a newer keychain after it sets it up again.
    // Each deletion is acted on once per phone: reading the log again later must not forget a newer Safe's key.
    engine.onSafeReset = { id -> if (!resetSeen(id)) { markResetSeen(id); QeftoLog.i("safe", "The Safe was deleted on another phone"); forgetSafe() } }
    this.engine = engine
    // N-365: a list an older build kept in the settings moves to its own file.
    if (secrets.plain(INDEX) != null) indexSaves.trySend(Unit)
    phaseState.value = CloudPhase.Ready(account)
    versionState.value = engine.version + 1
    val known = secrets.text(SAFE_KEYCHAIN)?.let { runCatching { Keychain.read(it) }.getOrNull() }
    // 2.2.0 (N-413): a key an older build kept is sealed the new way, once.
    scope.launch { sealOldSafeKey() }
    if (known != null) foundSafe(known) else safeState.value = SafePhase.Checking
    scope.launch {
        runCatching { if (engine.sync()) changed(CloudSpace.Cloud) }
        // beta96: uploads cut off when QEFTO was closed carry on (or their parts go).
        runCatching { resumeUploads() }.onFailure { QeftoLog.w("cloud", "Carrying on uploads: ${it.javaClass.simpleName}") }
        // A phone with a cached index only reads new messages; look through the whole log once for a Safe.
        // The newest Safe keychain wins: changing the PIN or password posts a new one.
        if (safeKeychain == null) runCatching { backend.texts(0).mapNotNull { CloudMessages.readKeychain(it.second, safe = true) }.lastOrNull()?.let(::foundSafe) }
        if (safeKeychain == null) safeState.value = SafePhase.NotSetUp
    }
    scope.launch { nameChannel(backend.chatId); giveChannelPhoto(backend.chatId); relabel(backend, backend.chatId) }
    // rc26 (owner's 8.37 GB): once opening has settled, Telegram's cache is trimmed if it's been six hours.
    scope.launch { kotlinx.coroutines.delay(90_000); trimTelegramCache() }
    // Pick up changes made on another phone as they arrive.
    watcher?.invoke()
    watcher = telegram?.listen { update ->
        if (update is TdApi.UpdateSpeedLimitNotification && update.isUpload) {
            if (!TelegramLimits.slowedNow()) QeftoLog.i("limits", "Telegram is limiting this account's upload speed")
            TelegramLimits.slowed.value = System.currentTimeMillis()
            // rc14-a (N-280): every notice counted and timed for the beta log.
            UploadTrace.speedLimited()
        }
        // Log entries are texts, or captions of uploads and preview packs (beta14).
        // QEFTO's own messages still sending are skipped: their temporary ids aren't where the files end up (beta17).
        if (update is TdApi.UpdateNewMessage && update.message.chatId == backend.chatId && update.message.sendingState == null) {
            val content = update.message.content
            if (content is TdApi.MessageText || (content is TdApi.MessageDocument && !content.caption?.text.isNullOrEmpty())) refresh()
        }
    }
}

fun Cloud.engineFor(space: CloudSpace) = if (space == CloudSpace.Safe) safeEngine else engine

/** Reads new log entries from the channel. */
fun Cloud.refresh() {
    val engine = engine ?: return
    scope.launch {
        runCatching { if (engine.sync()) changed(CloudSpace.Cloud) }
        safeEngine?.let { safe -> runCatching { if (safe.sync()) changed(CloudSpace.Safe) } }
        tidyLog()
    }
}

/** What opening the cloud does once QEFTO has looked for its key message (beta13). */
internal enum class KeyStep { Open, Unlock, NewPassphrase, CantRead }

/**
 * [found] is the key message read from Telegram (null when it couldn't be read), [seen] the one this phone last
 * unlocked. The saved key opens the cloud when the key is unchanged, and also when Telegram didn't hand the key over
 * but the saved key is for this same channel. A channel with messages but no readable key never gets a new key:
 * that would hide every file.
 */
internal fun keyStep(found: Keychain?, seen: Keychain?, hasStoredKey: Boolean, storedForThisChannel: Boolean, emptyChannel: Boolean): KeyStep = when {
    found == null && emptyChannel -> KeyStep.NewPassphrase
    found == null && hasStoredKey && storedForThisChannel -> KeyStep.Open
    found == null -> KeyStep.CantRead
    hasStoredKey && seen == found -> KeyStep.Open
    else -> KeyStep.Unlock
}

/** Where the search for the QEFTO Cloud channel ended (beta15). */
internal sealed interface ChannelSearch {
    data class Found(val chat: Long) : ChannelSearch
    /** Certainly none: Telegram answered every check. Only then may QEFTO make a new channel. */
    data object None : ChannelSearch
    /** Some check got no answer (offline, slow, limited): a new channel would be a guess. */
    data object Unsure : ChannelSearch
}

internal sealed interface ChannelChoice {
    data class Use(val chat: Long) : ChannelChoice
    data object Create : ChannelChoice
    data object CantReach : ChannelChoice
}

/**
 * Which channel to open. A found channel is used; when Telegram couldn't be asked, the channel this phone used
 * before, if it holds that channel's key; a new channel is made only when there certainly is none. Never a second
 * channel because the first was out of reach: that would hide every file.
 */
internal fun channelChoice(search: ChannelSearch, previous: Long?, hasKey: Boolean): ChannelChoice = when (search) {
    is ChannelSearch.Found -> ChannelChoice.Use(search.chat)
    ChannelSearch.Unsure -> if (previous != null && hasKey) ChannelChoice.Use(previous) else ChannelChoice.CantReach
    ChannelSearch.None -> ChannelChoice.Create
}

/** beta43: a song's embedded picture as a preview like the others: a JPEG whose longest side is about 320 px. */
internal fun coverPreview(picture: ByteArray): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(picture, 0, picture.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 320 && bounds.outHeight / (sample * 2) >= 320) sample *= 2
    val bitmap = BitmapFactory.decodeByteArray(picture, 0, picture.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 78, it) }.toByteArray()
}
