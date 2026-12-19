package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.CloudProfile
import dev.nostafobic.qefto.cloud.CloudTransferException
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.cloud.signedIn
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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

/**
 * rc33 (owner, 2026-12-15: "Start part B"): multi-account Part B (N-305, N-307): switching by a swipe on the top bar's
 * photo or the account chip, Settings' switch button and Add account, sign-out of one account, the same place in the
 * next account, Search all accounts, the colour ring, the same Telegram account twice. Pictures: rc33-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc33Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity.applicationContext

    private fun fresh() {
        Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }
        CloudAccounts.resetForTest(context)
    }

    @Before fun oneAccount() = fresh()

    @After fun dropAccounts() = fresh()

    /** A Telegram channel in memory: texts and files. */
    private class Channel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        private val ids = java.util.concurrent.atomic.AtomicLong(100)
        private val texts = sortedMapOf<Long, String>()
        private val documents = sortedMapOf<Long, ByteArray>()
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
            progress(file.length())
            return ids.incrementAndGet().also { synchronized(this) { documents[it] = file.readBytes(); caption?.let { c -> texts[it] = c } } }
        }
        override suspend fun messages() = synchronized(this) { (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it], it in documents, 0) } }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File {
            val bytes = synchronized(this) { documents[id] } ?: throw CloudTransferException("missing")
            return File.createTempFile("qefto-dl", ".bin").apply { writeBytes(bytes); deleteOnExit() }
        }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { texts.filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    private fun engine() = CloudEngine(Channel(), CloudCrypto.randomKey(), temp.newFolder())

    /** Account [id] signed in on this phone as [name] (@[user]), without Telegram. */
    private fun signedIn(id: String, name: String, user: String): Cloud {
        val cloud = Cloud.of(context, id)
        cloud.secrets.putPlain(Cloud.CONNECTED, "1")
        cloud.profileState.value = CloudProfile(name, user)
        return cloud
    }

    /** Two accounts, Ada (on screen) and Bea. */
    private fun two(): Pair<Cloud, Cloud> {
        val second = CloudAccounts.add(context)!!
        return signedIn(CloudAccounts.FIRST, "Ada Lovelace", "ada") to signedIn(second, "Bea Ross", "bea")
    }

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(what: String, check: () -> Boolean) {
        val until = System.currentTimeMillis() + 40_000
        while (!check()) {
            assertTrue("timed out: $what", System.currentTimeMillis() < until)
            compose.mainClock.advanceTimeBy(100)
            Thread.sleep(20)
        }
    }

    @Test fun aSwipeOnTheTopBarPhotoSwitchesAccountsAndATapStillOpensYou() {
        val (ada, bea) = two()
        var opened = 0
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.background(QeftoColors.Background).padding(24.dp)) {
                    val cloud = rememberShownCloud()
                    val profile by cloud.profile.collectAsState()
                    ProfileButton(profile, null, ring = accountColour(cloud.accountId), onStep = { stepAccount(context, it) }) { opened++ }
                }
            }
        }
        compose.onNodeWithText("ada").assertExists()
        save(frame(), "rc33-top-bar-ada")
        // As Google's apps: a swipe sideways puts the next account on screen; its name comes in.
        compose.onNodeWithText("ada").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(bea.accountId, CloudAccounts.shownId(context))
        compose.onNodeWithText("bea").assertExists()
        save(frame(), "rc33-top-bar-bea")
        // Round the list either way, and up and down too.
        compose.onNodeWithText("bea").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(ada.accountId, CloudAccounts.shownId(context))
        compose.onNodeWithText("ada").performTouchInput { swipeDown() }
        compose.waitForIdle()
        assertEquals(bea.accountId, CloudAccounts.shownId(context))
        // A tap opens You and switches nothing.
        compose.onNodeWithText("bea").performClick()
        compose.waitForIdle()
        assertEquals(1, opened)
        assertEquals(bea.accountId, CloudAccounts.shownId(context))
    }

    @Test fun theAccountChipSwitchesWithTwoAndOpensTheListWithMore() {
        val (ada, bea) = two()
        compose.setContent {
            QeftoTheme(dark = false) {
                CompositionLocalProvider(LocalToast provides remember { ToastState() }) {
                    Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(16.dp)) {
                        dev.nostafobic.qefto.ui.shell.LargeTitle("Cloud", "Ada Lovelace", trailing = accountChip())
                    }
                }
            }
        }
        save(frame(), "rc33-chip-title")
        // Two accounts: a tap is the other one.
        compose.onNodeWithContentDescription("Account @ada. Switch to the other account").performClick()
        compose.waitForIdle()
        assertEquals(bea.accountId, CloudAccounts.shownId(context))
        // A swipe on the chip steps too.
        compose.onNodeWithContentDescription("Account @bea. Switch to the other account").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(ada.accountId, CloudAccounts.shownId(context))
        // Three: a tap opens the accounts, the one on screen ticked; picking one puts it on screen.
        val third = CloudAccounts.add(context)!!
        signedIn(third, "Cy Moss", "")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Account @ada. Choose an account").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Accounts").assertExists()
        compose.onNodeWithText("Cy Moss").performClick()
        compose.waitForIdle()
        assertEquals(third, CloudAccounts.shownId(context))
    }

    @Test fun settingsSwitchButtonListsTheAccountsAndAddAccountLeavesTheFirstAlone() {
        val (ada, _) = two()
        ada.phaseState.value = CloudPhase.Ready("Ada Lovelace")
        var adding = 0
        compose.setContent {
            QeftoTheme(dark = true) {
                CompositionLocalProvider(LocalToast provides remember { ToastState() }) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background)) { CloudSettingsPage(ada) { adding++ } }
                }
            }
        }
        // The actions name the account they're for.
        compose.onNodeWithText("Sign out of @ada").assertExists()
        compose.onNodeWithText("Forget @ada's key on this phone").assertExists()
        save(frame(), "rc33-settings-card")
        // 2.1.0 rc3 list, item 19 (owner): Sign out is out of This phone, last on the page below Add account, with no
        // sentence under it.
        val add = compose.onNodeWithText("Add account").getUnclippedBoundsInRoot()
        val out = compose.onNodeWithText("Sign out of @ada").getUnclippedBoundsInRoot()
        assertTrue("Sign out ${out.top} below Add account ${add.bottom}", out.top >= add.bottom)
        compose.onNodeWithText("Signing out forgets", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Switch account").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Bea Ross").assertExists()
        val adds = compose.onAllNodesWithText("Add account")
        val count = adds.fetchSemanticsNodes().size
        assertEquals("Add account in the sheet and at the bottom of the page", 2, count)
        // The sheet's (its window comes after the page's).
        adds[count - 1].performClick()
        compose.waitForIdle()
        // A third account, on screen, at its sign-in (without a built-in app ID, the first step asks for one); the
        // first is still signed in, with its keys and its sign-in untouched.
        val ids = CloudAccounts.all(context)
        assertEquals(3, ids.size)
        val added = ids.last()
        assertEquals(added, CloudAccounts.shownId(context))
        assertEquals(1, adding)
        // 2.0.0 (N-316): a build with the Telegram app ID built in skips that step and starts Telegram's library at once,
        // which a unit test's JVM can't load (Failed); either way the new account is at its sign-in, not signed in.
        val first = Cloud.of(context, added).phase.value
        if (BuildConfig.TELEGRAM_API_ID == 0) assertTrue(first is CloudPhase.AppId || first == CloudPhase.Starting)
        else assertTrue("$first", first == CloudPhase.Starting || first is CloudPhase.Phone || first is CloudPhase.Failed)
        assertTrue(ada.signedIn)
        assertEquals("Ada Lovelace", ada.profile.value?.name)
        assertTrue(ada.phase.value is CloudPhase.Ready)
    }

    @Test fun cancellingAnAddedAccountGoesBackAndSigningOutOfOneLeavesTheOther() {
        val (ada, bea) = two()
        // Adding a third, then Cancel: Bea (on screen before it) comes back, and the third is forgotten.
        CloudAccounts.show(context, bea.accountId)
        val third = CloudAccounts.add(context)!!
        CloudAccounts.show(context, third)
        CloudAccounts.signOut(context, third)
        assertEquals("the account from before comes back at once", bea.accountId, CloudAccounts.shownId(context))
        waitFor("the third account forgotten") { third !in CloudAccounts.all(context) }
        // Signing out of Bea: Ada comes on screen, still signed in.
        CloudAccounts.signOut(context, bea.accountId)
        assertEquals(ada.accountId, CloudAccounts.shownId(context))
        waitFor("Bea forgotten") { CloudAccounts.all(context) == listOf(ada.accountId) }
        assertTrue(ada.signedIn)
        assertFalse("Bea's sign-in went", context.getSharedPreferences("qefto.cloud-${bea.accountId}", android.content.Context.MODE_PRIVATE).contains(Cloud.CONNECTED))
        // The last account is signed out but stays (the sign-in shows).
        CloudAccounts.signOut(context, ada.accountId)
        assertEquals(listOf(ada.accountId), CloudAccounts.all(context))
        assertEquals(CloudPhase.Off, ada.phase.value)
    }

    @Test fun theNextAccountOpensAtTheSamePlace() = runBlocking {
        val (ada, bea) = two()
        val one = engine(); val two = engine()
        ada.openForTest(one, null, null); bea.openForTest(two, null, null)
        val trips = one.makeFolder(CloudIndex.ROOT, "Trips")
        val year = one.makeFolder(trips.id, "2024")
        val only = one.makeFolder(CloudIndex.ROOT, "Only Ada's")
        val bTrips = two.makeFolder(CloudIndex.ROOT, "Trips")
        val bYear = two.makeFolder(bTrips.id, "2024")
        val home = "home"
        // A folder by its path of names; the top and a kind as they are; a missing folder, an album or the upload
        // picker is the home.
        assertEquals(dirPlace(bYear.id), samePlace(dirPlace(year.id), one.index, two.index, home))
        assertEquals(dirPlace(CloudIndex.ROOT), samePlace(dirPlace(CloudIndex.ROOT), one.index, two.index, home))
        assertEquals("kind:videos", samePlace("kind:videos", one.index, two.index, home))
        assertEquals(home, samePlace(dirPlace(only.id), one.index, two.index, home))
        assertEquals(home, samePlace("album:faces", one.index, two.index, home))
        assertEquals(home, samePlace("upload:", one.index, two.index, home))
        // Carried over a switch: Ada's home said where it was; Bea's opens there, once.
        CarriedPlace.at(ada, dirPlace(year.id))
        assertNull("the same account isn't carried to itself", CarriedPlace.take(ada, home))
        assertEquals(dirPlace(bYear.id), CarriedPlace.take(bea, home))
        assertNull(CarriedPlace.take(bea, home))
    }

    @Test fun searchAllAccountsFindsEachAccountsFiles() = runBlocking {
        val (ada, bea) = two()
        val one = engine(); val two = engine()
        ada.openForTest(one, null, null); bea.openForTest(two, null, null)
        one.makeFolder(CloudIndex.ROOT, "Receipts 2024")
        two.makeFolder(CloudIndex.ROOT, "Receipts 2025")
        two.makeFolder(CloudIndex.ROOT, "Holiday")
        val hits = searchClouds(listOf(ada, bea), "receipts")
        assertEquals(setOf("Receipts 2024" to ada.accountId, "Receipts 2025" to bea.accountId), hits.map { it.second.name to it.first.accountId }.toSet())
        assertEquals(listOf("Receipts 2024"), searchClouds(listOf(ada), "receipts").map { it.second.name })
        // On the page: "All accounts" marks each result with its account.
        compose.setContent {
            QeftoTheme(dark = true) {
                CompositionLocalProvider(LocalToast provides remember { ToastState() }) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background)) { CloudSearchPage(ada, Preferences(), openFolder = { _, _ -> }, moveToSafe = { _, _ -> }) }
                }
            }
        }
        compose.onNodeWithText("All accounts").performClick()
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("receipts")
        compose.waitForIdle()
        compose.onNodeWithText("@bea · Cloud", substring = true).assertExists()
        compose.onNodeWithText("@ada · Cloud", substring = true).assertExists()
        save(frame(), "rc33-search-all")
        compose.onNodeWithText("This account").performClick()
        Unit
    }

    @Test fun theAccountRowsShowEachAccountInItsColour() {
        val (ada, bea) = two()
        val third = CloudAccounts.add(context)!!
        signedIn(third, "Cy Moss", "")
        bea.problemState.value = dev.nostafobic.qefto.cloud.CloudProblem.Offline
        val fourth = CloudAccounts.add(context)!!
        var dark by mutableStateOf(true)
        compose.setContent {
            QeftoTheme(dark = dark) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(16.dp)) {
                    listOf(ada.accountId, bea.accountId, third, fourth).forEach { id -> AccountRow(id, id == ada.accountId) {} }
                }
            }
        }
        compose.onNodeWithText("Sign-in not finished").assertExists()
        compose.onNodeWithText(dev.nostafobic.qefto.cloud.CloudProblem.Offline.label).assertExists()
        save(frame(), "rc33-account-rows-dark")
        dark = false
        save(frame(), "rc33-account-rows-light")
    }

    @Test fun eachAccountKeepsItsOwnColour() {
        val (ada, bea) = two()
        val a = CloudAccounts.colour(context, ada.accountId)
        val b = CloudAccounts.colour(context, bea.accountId)
        assertNotEquals(a, b)
        // Kept: asked again, or after a third comes and goes.
        val third = CloudAccounts.add(context)!!
        val c = CloudAccounts.colour(context, third)
        assertTrue(c != a && c != b)
        runBlocking { CloudAccounts.remove(context, third) }
        assertEquals(a, CloudAccounts.colour(context, ada.accountId))
        assertEquals(b, CloudAccounts.colour(context, bea.accountId))
        // One account: no ring, no chip, nothing named (the words stay as before).
        runBlocking { CloudAccounts.remove(context, bea.accountId) }
        var chip: Any? = "unset"
        compose.setContent { QeftoTheme(dark = true) { chip = accountChip() } }
        compose.waitForIdle()
        assertNull(chip)
    }

    @Test fun theSameTelegramAccountTwiceIsSignedOutAgain() {
        val (ada, bea) = two()
        ada.secrets.putPlain(Cloud.PROFILE_ID, "4242")
        val said = mutableListOf<String>()
        val listen = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch { CloudAccounts.duplicates.collect { said += it } }
        // Bea signs in as Ada's Telegram account: Bea, added later, goes; Ada stays.
        assertFalse(CloudAccounts.checkTwin(context, bea.accountId, 4242, "@ada"))
        assertEquals(ada.accountId, CloudAccounts.shownId(context))
        waitFor("the twin forgotten") { CloudAccounts.all(context) == listOf(ada.accountId) }
        assertEquals(listOf("@ada"), said)
        assertTrue(ada.signedIn)
        // Another Telegram account stays.
        assertTrue(CloudAccounts.checkTwin(context, ada.accountId, 4242, "@ada"))
        listen.cancel()
    }
}
