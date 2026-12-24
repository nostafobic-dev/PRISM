package dev.nostafobic.qefto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudOp
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.CloudProblem
import dev.nostafobic.qefto.cloud.CloudProfile
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.Countries
import dev.nostafobic.qefto.cloud.PasswordReset
import dev.nostafobic.qefto.cloud.PhoneSpace
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.backupNotice
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.cloud.cloudNotice
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.cloud.shown
import dev.nostafobic.qefto.cloud.takenNote
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.latinDigits
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.photos.PhotoAlbums
import dev.nostafobic.qefto.ui.shell.LocalShellBars
import dev.nostafobic.qefto.ui.shell.QeftoPage
import dev.nostafobic.qefto.ui.shell.ShellBars
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import dev.nostafobic.qefto.ui.shell.Destination as Page

/** 2.1.1 part 4 (N-387): the Cloud side and the Safe in Bangla, read through as Media's pages are ([BanglaPages]). */
abstract class BanglaCloudPages : BanglaPages() {
    @get:Rule val temp = TemporaryFolder()
    protected val context get() = compose.activity.applicationContext
    protected val cloud get() = Cloud.of(context, CloudAccounts.FIRST)

    /** What's wrong on any page of a test, all told at its end. */
    private val wrong = ArrayList<String>()
    protected fun pic(name: String, vararg names: String) { runCatching { shoot("cloud-$name", *names, *LATIN) }.onFailure { wrong += it.message.orEmpty() } }

    /** A pop-up's own button: the last with its word (the page under it may have one too). */
    protected fun tapLast(word: String) { compose.onAllNodes(hasText(word) and hasClickAction()).let { it[it.fetchSemanticsNodes().size - 1] }.performSemanticsAction(SemanticsActions.OnClick); settle(1_200) }

    private fun fresh() { Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }; CloudAccounts.resetForTest(context); CameraBackup.save(context, CameraBackup.Settings()) }
    @Before fun noAccounts() { PhoneFiles.accessCheck = { true }; fresh() }
    @After fun done() {
        fresh(); PhoneFiles.accessCheck = { android.os.Environment.isExternalStorageManager() }
        assertEquals("", wrong.joinToString("\n"))
    }

    private class NoChannel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        override suspend fun sendText(text: String) = 1L
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit) = 1L
        override suspend fun messages() = emptyList<ChannelMessage>()
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File = error("no files here")
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun release(id: Long) = Unit
        override suspend fun texts(after: Long) = emptyList<Pair<Long, String>>()
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) = Unit
    }

    /** A cloud with folders and files of each kind; its Safe [safe], with one file in it. */
    protected fun signedIn(safe: SafePhase = SafePhase.Locked()) {
        val then = 1_784_500_000_000L
        fun index(vararg files: Triple<String, String, String>) = CloudIndex().apply {
            var n = 1L
            for ((i, name) in listOf("Holiday", "Camera roll", "App backups", "From phone", "Receipts").withIndex()) apply(CloudOp.MakeFolder("d$i", CloudIndex.ROOT, name, i != 4, then), n++)
            files.forEach { (name, mime, folder) -> apply(CloudOp.AddFile("f$n", folder, name, 4_200_000L * n, mime, then + n, "%064x".format(n), folder != "d4", ByteArray(32), listOf(n), at = then + n), n++) }
        }
        val engine = CloudEngine(NoChannel(), CloudCrypto.randomKey(), temp.newFolder(), index = index(Triple("Beach.jpg", "image/jpeg", "d0"), Triple("Waves.mp4", "video/mp4", "d0"),
            Triple("Golden hour.mp3", "audio/mpeg", "d0"), Triple("Ticket.pdf", "application/pdf", "d4"), Triple("Notes.xyz", "", CloudIndex.ROOT)))
        val hidden = CloudEngine(NoChannel(), CloudCrypto.randomKey(), temp.newFolder(), index = index(Triple("Passport.pdf", "application/pdf", CloudIndex.ROOT)))
        cloud.profileState.value = CloudProfile("Ada Lovelace", "ada")
        cloud.openForTest(engine, hidden.takeIf { safe == SafePhase.Open }, null)
        cloud.phaseState.value = CloudPhase.Ready("@ada"); cloud.safeState.value = safe
    }

    protected val files = arrayOf("Ada Lovelace", "@ada", "AL", "ada", "chemical/x-xyz", "Holiday", "Camera roll", "App backups", "From phone", "Receipts", "Beach.jpg", "Beach", "Waves.mp4", "Waves", "Golden hour.mp3", "Golden hour",
        "Ticket.pdf", "Notes.xyz", "Passport.pdf")

    protected companion object {
        /** What stays in English letters on the Cloud side: Telegram's own menus and words, what's typed, the channel's name. */
        val LATIN = arrayOf("Telegram → Settings → Devices", "Settings → Devices → Link Desktop Device", "Qefto Cloud", "my.telegram.org", "API development tools", "App title: Qefto", "Short name: qefto",
            "Platform: Android", "Create application", "api_id", "api_hash", "name@example.com", "DELETE", "XXXX-XXXX-XXXX-…", "SMS", "QR", "(old)", " / Cloud")
        /** The letters on the Safe's own keyboard. */
        val KEYS = ('a'..'z').map { "$it" }.toTypedArray() + arrayOf("ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "123")
    }
}

/** Signing in, and the cloud's files. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BanglaCloudScreensTest : BanglaCloudPages() {
    // --- Signing in ----------------------------------------------------------------------------------------------------

    private fun steps(name: String, look: String = "light") {
        var phase by mutableStateOf<CloudPhase>(CloudPhase.Off)
        page(look) { CloudSetup(cloud, phase) }
        pic("step-$name-connect")
        tap(hasText("টেলিগ্রাম যুক্ত করুন")); pic("step-$name-consent"); tap(hasText("এখন নয়"))
        val key = "ABCD-EFGH-2345-WXYZ-ABCD-EFGH-2345-WXYZ"
        listOf("app" to CloudPhase.AppId("The api_id is a number, like 1234567."), "phone" to CloudPhase.Phone("That phone number isn't valid. Include the country code, like +880 1…"),
            "code" to CloudPhase.Code("+880 1712 345678", "by SMS", "Too many tries. Wait 5 minutes and try again."), "password" to CloudPhase.Password("my cat", "That password isn't right."),
            "forgot" to CloudPhase.Password("", recoveryEmail = "a***@mail.com", hasRecovery = true, forgot = PasswordReset(error = "That code isn't right. Check the email and try again.")),
            "forgot-new" to CloudPhase.Password("", recoveryEmail = "a***@mail.com", hasRecovery = true, forgot = PasswordReset("1", checked = true)),
            "forgot-none" to CloudPhase.Password("", forgot = PasswordReset()), "email" to CloudPhase.Email(), "email-code" to CloudPhase.EmailCode("a***@mail.com"),
            "qr" to CloudPhase.Qr("tg://login?token=abc"), "none" to CloudPhase.NoAccount, "working" to CloudPhase.Preparing("Unlocking"),
            "new" to CloudPhase.NewPassphrase("Use at least 8 characters. A short sentence is easiest to remember."), "key" to CloudPhase.Recovery(key),
            "unlock" to CloudPhase.Unlock("That passphrase doesn't open this cloud."),
            "failed" to CloudPhase.Failed("Couldn't open your Qefto Cloud: That code expired. Ask for a new one."),
            "ended" to CloudPhase.SignedOut("Your Telegram session on this phone was ended, from another device or by Telegram."),
        ).forEach { (step, at) -> change { phase = at }; pic("step-$name-$step", key, "a***@mail.com", "my cat") }
    }
    @Test fun `Signing in`() = steps("day")
    @Test fun `Signing in, night`() = steps("night", "jade")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1100dp-xhdpi", fontScale = 1.3f) fun `Signing in, narrow`() = steps("narrow")

    @Test fun `the countries, and digits typed in Bangla`() {
        assertEquals("বাংলাদেশ", Countries.byIso("BD")!!.shown)
        assertEquals(listOf("BD"), Countries.search("বাংলাদেশ").map { it.iso }); assertEquals(listOf("BD"), Countries.search("৮৮০").map { it.iso })
        assertTrue(Countries.search("Bangla").any { it.iso == "BD" })
        assertEquals("01712-345678", latinDigits("০১৭১২-৩৪৫৬৭৮"))
        page { QeftoPage { PhoneStep(cloud, "") } }
        tap(androidx.compose.ui.test.hasClickAction() and androidx.compose.ui.test.hasContentDescription("দেশ", substring = true))
        pic("countries")
        compose.onAllNodes(hasSetTextAction())[compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size - 1].performTextInput("zzz"); settle()
        pic("countries-none", "zzz")
    }

    @Test fun `forgot the passphrase, and starting over`() {
        page { QeftoPage { UnlockStep(cloud, "") } }
        tap(hasText("রিকভারি কী দিয়ে খুলুন")); pic("unlock-key")
        tap(hasText("ভুলে গেছেন?")); pic("unlock-forgot")
        tap(hasText("নতুন করে শুরু…")); pic("unlock-over")
    }

    // --- The cloud's files ---------------------------------------------------------------------------------------------

    private fun home(name: String, look: String = "light") {
        signedIn()
        app(Page.Cloud, look)
        // Another test's last place is carried here: back to the home.
        val back = androidx.compose.ui.test.hasContentDescription("ফিরে যান")
        if (compose.onAllNodes(back).fetchSemanticsNodes().isNotEmpty()) tap(back)
        pic("home-$name", *files)
        tap(hasText("ক্লাউডের সব ফাইল")); pic("explorer-$name", *files)
        tap(hasText("নির্বাচন করুন")); tap(hasText("Notes.xyz")); pic("selected-$name", *files)
        tap(hasText("আরও")); pic("more-$name", *files)
        tap(hasText("বিস্তারিত")); pic("details-$name", *files); tapLast("ঠিক আছে")
        tap(hasText("মুভ করুন")); pic("move-$name", *files); tapLast("বাতিল")
        tap(hasText("মুছুন")); pic("delete-$name", *files); tapLast("বাতিল")
    }
    @Test fun `the Cloud and its files`() = home("day")
    @Test fun `the Cloud and its files, night`() = home("night", "orchid")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f) fun `the Cloud and its files, narrow`() = home("narrow")

    private fun browse(at: String, space: CloudSpace = CloudSpace.Cloud, show: () -> Unit = {}, then: () -> Unit) {
        signedIn(SafePhase.Open); show()
        val bars = ShellBars()
        page { CompositionLocalProvider(LocalShellBars provides bars) { CloudFiles(cloud, Preferences(), space, "@ada", mutableStateOf(at), rememberPlaceTrail(), openSafe = {}, moveToSafe = {}) } }
        then()
    }
    @Test fun `a plain folder, a file no app shows, a new folder`() = browse(dirPlace("d4")) {
        pic("plain", *files)
        tap(hasText("Ticket.pdf")); pic("ask-download", *files, "Downloads / Qefto / Cloud", "Downloads / Qefto"); tapLast("বাতিল")
        tap(androidx.compose.ui.test.hasContentDescription("নতুন ফোল্ডার")); pic("new-folder", *files)
    }
    @Test fun `an empty folder`() = browse(dirPlace("d2")) { pic("empty", *files) }
    @Test fun `the cloud's photos`() = browse("kind:photos") { pic("photos", *files) }
    @Test fun `the cloud's videos`() = browse("kind:videos") { pic("videos", *files) }
    @Test fun `the open Safe`() = browse(dirPlace(CloudIndex.ROOT), CloudSpace.Safe) {
        pic("safe-open", *files)
        tap(androidx.compose.ui.test.hasContentDescription("সেফ-এর সেটিংস")); pic("safe-settings", *files, "Keystore")
    }
    @Test fun `the albums`() = browse(ALBUMS) { pic("albums-off", *files) }

    @Test fun `the albums, sorted, and their page to change them`() {
        var edit by mutableStateOf(false)
        val cards = listOf(AlbumCard("food", PhotoAlbums.albums.value.label("food"), 42, null, null), AlbumCard("screenshots", PhotoAlbums.albums.value.label("screenshots"), 1, null, null))
        page { if (edit) AlbumsEditPage(mapOf("food" to 42), {}, side = "cloud", onFolders = {}, onSortAgain = {})
            else AlbumsPage(PhotoAlbums.Work.Ready(3), cards, "", {}, {}, {}, {}, {}) }
        pic("albums", "Screenshot"); assertTrue(shows("খাবার ও পানীয়")); assertTrue(shows("৪২টি"))
        change { edit = true }; pic("albums-edit", "Screenshot")
        tap(hasText("নতুন অ্যালবাম")); pic("albums-new", "Screenshot")
    }

    @Test fun `searching the cloud`() {
        signedIn(); page { CloudSearchPage(cloud, Preferences(), openFolder = { _, _ -> }, moveToSafe = { _, _ -> }) }
        pic("search")
        compose.onNode(hasSetTextAction()).performTextInput("Holiday"); settle(); pic("search-found", *files); assertTrue(shows("১টি পাওয়া গেছে"))
        compose.onNode(hasSetTextAction()).performTextInput("zzz"); settle(); pic("search-none", *files, "zzz", "zzzHoliday", "Holidayzzz")
    }
}

/** The Safe, Backup, the settings and the notifications. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BanglaSafeScreensTest : BanglaCloudPages() {
    // --- The Safe ------------------------------------------------------------------------------------------------------

    private fun gate(name: String, look: String = "light") {
        var phase by mutableStateOf<SafePhase>(SafePhase.NotSetUp)
        page(look) { QeftoPage { SafeGate(cloud, phase) } }
        pic("gate-$name-new", *KEYS)
        tap(hasText("পাসওয়ার্ড")); pic("gate-$name-new-password", *KEYS)
        change { phase = SafePhase.Locked("That PIN doesn't open the Safe.") }; pic("gate-$name-locked", *KEYS)
        tap(hasText("রিকভারি কী")); pic("gate-$name-recovery", *KEYS)
        tap(hasText("ভুলে গেছেন?")); pic("gate-$name-forgot", *KEYS)
        tap(hasText("সেফ মুছুন")); pic("gate-$name-delete", *KEYS); tapLast("বাতিল")
        change { phase = SafePhase.Working("Making the Safe's keys") }; pic("gate-$name-working")
        change { phase = SafePhase.Failed("The Safe couldn't open: Something went wrong.") }; pic("gate-$name-failed"); assertTrue(shows("সেফ খোলা গেল না: কোনো একটা সমস্যা হয়েছে।"))
    }
    @Test fun `the Safe's gate`() = gate("day")
    @Test fun `the Safe's gate, night`() = gate("night", "jade")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h800dp-xhdpi", fontScale = 1.3f) fun `the Safe's gate, narrow`() = gate("narrow")

    @Test fun `into the Safe`() {
        signedIn(SafePhase.Open)
        var across by mutableStateOf(false)
        page { if (across) MoveAcross(cloud, listOf("d0"), CloudSpace.Cloud, CloudSpace.Safe, {}) else SafeCopyOrMove("৩টি ফাইল ও ২টি ফোল্ডার", {}, {}, {}, {}, folders = true) }
        pic("safe-add")
        change { across = true }; pic("safe-move-where", *files)
        tap(hasText("এখানে")); pic("safe-move", *files)
    }

    // --- Backup and settings -------------------------------------------------------------------------------------------

    private fun backup(name: String, look: String = "light") {
        signedIn()
        fun row(id: String, file: String, state: CloudTransfer.State, error: String = "", done: Long = 0) = CloudTransfer(id, file, upload = true, done = done, total = 9_000_000, state = state, error = error)
        cloud.transferState.value = listOf(row("1", "Beach.jpg", CloudTransfer.State.Running, done = 3_000_000), row("2", "Waves.mp4", CloudTransfer.State.Waiting),
            row("3", "Ticket.pdf", CloudTransfer.State.Done, Cloud.SKIPPED), row("4", "Notes.xyz", CloudTransfer.State.Done), row("5", "Passport.pdf", CloudTransfer.State.Failed, "The file changed while it was being uploaded."))
        app(Page.CloudBackup, look); pic("backup-$name", *files)
        tap(hasText("সম্পন্ন")); pic("backup-$name-done", *files)
        tap(hasText("ব্যর্থ")); pic("backup-$name-failed", *files); assertTrue(shows("আপলোডের সময় ফাইলটি বদলে গেছে।"))
    }
    @Test fun `Backup`() = backup("day")
    @Test fun `Backup, night`() = backup("night", "orchid")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f) fun `Backup, narrow`() = backup("narrow")
    @Test fun `Backup, nothing moving`() { signedIn(); app(Page.CloudBackup); pic("backup-empty", *files); tap(hasText("সম্পন্ন")); pic("backup-empty-done", *files); tap(hasText("ব্যর্থ")); pic("backup-empty-failed", *files) }

    @Test fun `what a check of the folders says`() {
        val said = listOf("Starting when Wi-Fi is available…", "Everything is backed up.", "3 couldn't be uploaded. Qefto tries again later.", "Paused. Qefto continues when the conditions allow.",
            "Waiting for @ada and @bea to be signed in and unlocked.", "Stopped.")
        page { Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) { said.forEach { BackupStatus(CameraBackup.Status(System.currentTimeMillis() - 300_000, 3, 2, it)) } } }
        pic("backup-says", "@ada", "@bea"); assertTrue(shows("৩টি আপলোড করা যায়নি।")); assertTrue(shows("@ada ও @bea-এ সাইন ইন করে")); assertTrue(shows("দেখা হয়েছে ৫ মিনিট আগে"))
    }

    private fun settings(name: String, look: String = "light") {
        signedIn()
        val folders = listOf("DCIM/Camera", "Pictures/Screenshots").map { File(PhoneFiles.root, it).apply { mkdirs() }.path }
        CameraBackup.save(context, CameraBackup.Settings().withFolder(folders[0], CloudAccounts.FIRST))
        page(look) { CloudSettingsPage(cloud) {} }
        val mine = arrayOf(*files, "DCIM/Camera", "Pictures/Screenshots", "Camera", "Screenshots", "Pictures", "Keystore")
        pic("settings-$name", *mine)
        tap(hasText("এই ফোন থেকে চাবি মুছুন")); pic("settings-$name-forget", *mine); tapLast("বাতিল")
        tap(hasText("টেলিগ্রাম থেকে সাইন আউট")); pic("settings-$name-out", *mine); tapLast("বাতিল")
    }
    @Test @Config(sdk = [36], qualifiers = "w411dp-h3000dp-xhdpi") fun `the Cloud's settings`() = settings("day")
    @Test @Config(sdk = [36], qualifiers = "w411dp-h3000dp-xhdpi") fun `the Cloud's settings, night`() = settings("night", "jade")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h4200dp-xhdpi", fontScale = 1.3f) fun `the Cloud's settings, narrow`() = settings("narrow")

    @Test fun `Free up space`() {
        val free = FreeUp((1..8).map { CloudAccounts.FIRST to PhoneSpace.Copy(File(PhoneFiles.root, "DCIM/Camera/IMG_$it.jpg"), CloudNode("n$it", CloudIndex.ROOT, "IMG_$it.jpg", folder = false, encrypted = true, size = 400_000_000L * it)) })
        page { FreeUpSheet(free, many = false, close = {}, delete = {}) }
        pic("free-up", *(1..8).map { "IMG_$it.jpg" }.toTypedArray(), "Camera")
    }

    @Test @Config(sdk = [36], qualifiers = "w411dp-h2000dp-xhdpi") fun `keeping Qefto connected, on each maker's phone`() {
        var maker by mutableStateOf(PhoneMaker.Xiaomi)
        var closed by mutableStateOf(emptySet<String>())
        page { QeftoPage {
            ConnectionCard(null, maker, false, {}, {}, {}); ConnectionCard(CloudProblem.Paused, maker, true, {}, {}); ConnectionCard(CloudProblem.NoConnection, maker, false, {}, {})
            GuideSteps(maker, BackgroundSteps.of(maker, context), setOf("recents"), unrestricted = false, open = {}, markDone = {}, openBattery = {}, closed = closed)
        } }
        val phones = PhoneMaker.entries.flatMap { listOf(it.label, it.system) }.filter { it.isNotBlank() }.toTypedArray() + arrayOf("Tecno", "Infinix", "itel", "ZTE", "nubia")
        val buttons = arrayOf("Autostart", "Auto launch", "App info", "Battery usage", "Allow background activity", "No restrictions", "Lock", "Keep open", "Unrestricted", "App launch", "Settings → Battery → Background usage limits")
        PhoneMaker.entries.forEach { change { maker = it; closed = if (it == PhoneMaker.Xiaomi) setOf("autostart") else emptySet() }; pic("guide-${it.name.lowercase()}", *phones, *buttons) }
    }

    // --- What's moving, in notifications -------------------------------------------------------------------------------

    @Test fun `the notifications`() {
        val up = CloudTransfer("1", "Beach.jpg", upload = true, done = 18_000_000, total = 40_000_000, state = CloudTransfer.State.Running)
        cloudNotice(up, 2, 3_100_000f, slowed = true).let { assertEquals("Beach.jpg", it.title); assertEquals("১৮ MB / ৪০ MB · আরও ২টি", it.text); assertTrue(it.sub, it.sub!!.endsWith("টেলিগ্রাম আপলোডের গতি কমিয়ে দিয়েছে")) }
        backupNotice(CameraBackup.Pass(2, 40, "Beach.jpg", 40_000_000, 0, 80_000_000), 18_000_000, null).let { assertEquals("৪০টির মধ্যে ৩ নম্বর ফাইলের ব্যাকআপ হচ্ছে", it.title) }
        assertEquals("ফোল্ডার ব্যাকআপ", backupNotice(null, 0, null).title)
        assertEquals("এখানে “Holiday 2” নামে একটি ফোল্ডার আগে থেকেই আছে। অন্য নাম দিন।", told(takenNote(CloudNode("x", CloudIndex.ROOT, "Holiday 2", folder = true, encrypted = true))))
        assertEquals("Qefto ক্লাউড খোলা গেল না: অনেকবার চেষ্টা হয়েছে। ৫ মিনিট পর আবার চেষ্টা করুন।", told("Couldn't open your Qefto Cloud: Too many tries. Wait 5 minutes and try again."))
        assertEquals("টেলিগ্রামের উত্তর: Peer id invalid", told("Telegram says: Peer id invalid"))
    }
}
