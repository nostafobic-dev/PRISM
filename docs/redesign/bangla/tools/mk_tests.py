S='/tmp/claude-0/s/893293192216/scratchpad'
P=S+'/proto/app/src/test/java/dev/nostafobic/qefto/'
HEAD='''package dev.nostafobic.qefto

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.lifecycle.ViewModelProvider
import dev.nostafobic.qefto.cloud.*
import dev.nostafobic.qefto.design.*
import dev.nostafobic.qefto.files.PhoneFiles
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import dev.nostafobic.qefto.ui.shell.Destination as Page

'''
ANN='''@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
internal class %s : LangKit() {
'''
def t(name,body,h=None):
    c=f'@Config(sdk = [36], qualifiers = "w411dp-h{h}dp-xhdpi") ' if h else ''
    return f'    {c}@Test fun {name}() {{ {body} }}\n'
def jobs(): return '''val add = { title: String, audio: Boolean, change: (DownloadJob) -> DownloadJob ->
            val plan = DownloadPlan("https://example.com/$title", title, "", audio, if (audio) "mp3" else "mp4", if (audio) 0 else 1080, "", "", emptyList(), Destination().forMedia(audio))
            store.enqueue(plan).also { store.update(it.id, change) }; Unit }
        add("Rain sounds for sleeping", true) { it }; add("How to repair a bike tyre", false) { it }; add("Evening podcast, episode 112", true) { it }
        add("Mountain timelapse in 4K", false) { it.copy(state = JobState.DOWNLOADING, percent = 64f, status = "8.4 MB/s · 0:21 left") }
        '''
C={}
C['LangMediaTest']=(
 t('tour','wear("light"); compose.setContent { QeftoTheme(look = QeftoLooks.Light) { WelcomeTour {} } }; settle(); save("tour1"); for (i in 2..5) { tap("Next"); settle(1_200); save("tour$i") }')
+t('download','app(Page.Download, "zest"); save("download")')
+t('found','app(Page.Download, "zest", link); val model = ViewModelProvider(compose.activity)[DownloadModel::class.java]; compose.runOnUiThread { model.info = MediaDetails(link, "Mountain timelapse in 4K", "Quiet Hills", 252, "", true, listOf(2160, 1440, 1080, 720, 480, 360), emptyList(), emptyList()) }; settle(2_500); save("found")',1500)
+t('queue',jobs()+'app(Page.Queue, "zest"); save("queue")')
+t('queueEmpty','app(Page.Queue, "zest"); save("queue-empty")')
+t('library','photos(); others(); app(Page.Library, "murano"); settle(1_500); save("library")')
+t('mediaSettings','app(Page.MediaSettings, "murano"); save("settings-media")',1700)
+t('player','''wear("murano"); val art = picture(900, 900, ::lake)
        val queue = listOf("Mountain timelapse.mp4", "Evening podcast 112.mp3", "Rain sounds.mp3").mapIndexed { i, n -> QueueEntry(android.net.Uri.parse("content://media/$i"), n) }
        val clock = PlayerClock().apply { position = 83_000; duration = 252_000; buffered = 150_000 }
        val still = object : PlayerActions {
            override fun playPause() {}; override fun seekTo(ms: Long) {}; override fun skip(ms: Long) {}; override fun next() {}; override fun previous() {}
            override fun jump(index: Int) {}; override fun cycleRepeat() {}; override fun toggleShuffle() {}; override fun setSpeed(speed: Float) {}
            override fun setSleep(minutes: Int) {}; override fun pip() {}; override fun close() {}; override fun fullscreen(on: Boolean) {}
        }
        compose.setContent { QeftoTheme(look = QeftoLooks.of("murano")) { PlayerUi(PlayerView("Mountain timelapse", playing = true, index = 0, queue = queue, speed = 1f), clock, still, art.asImageBitmap(), PlayerArt.tint(art), false) { Box(it) } } }
        settle(); save("player")''')
)
C['LangCloudTest']=(
 t('connect','app(Page.Cloud, "jade"); save("cloud-connect")',1300)
+t('home','signedIn("Mila"); app(Page.Cloud, "jade"); save("cloud-home")',1250)
+t('search','signedIn("Mila"); app(Page.CloudSearch, "jade"); save("cloud-search")')
+t('backup','''signedIn("Mila"); val folders = listOf("DCIM/Camera", "Pictures/Screenshots", "Download").map { java.io.File(PhoneFiles.root, it).apply { mkdirs() }.path }
        CameraBackup.save(context, folders.fold(CameraBackup.Settings()) { s, f -> if (f.endsWith("Download")) s else s.withFolder(f, CloudAccounts.FIRST) }); app(Page.CloudBackup, "jade"); save("cloud-backup")''',1300)
+t('settings','''signedIn("Mila"); val folders = listOf("DCIM/Camera", "Pictures/Screenshots").map { java.io.File(PhoneFiles.root, it).apply { mkdirs() }.path }
        CameraBackup.save(context, folders.fold(CameraBackup.Settings()) { s, f -> s.withFolder(f, CloudAccounts.FIRST) }); app(Page.CloudSettings, "jade"); save("settings-cloud")''',3000)
+t('safe','''signedIn("Mila"); app(Page.Cloud, "orchid")
        tap(SemanticsMatcher("opens the Safe") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Open the Safe" || it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.contains("Open the Safe") } == true })
        save("safe-locked")''')
+t('safeInfo','wear("orchid"); compose.setContent { QeftoTheme(look = QeftoLooks.of("orchid")) { Box(Modifier.fillMaxSize().qeftoBackdrop()) { SafeInfoDialog {} } } }; settle(); save("safe-info")')
+t('freeUp','''signedIn("Mila"); photos(); others()
        fun copy(path: String, size: Long) = CloudAccounts.FIRST to PhoneSpace.Copy(java.io.File(PhoneFiles.root, path), CloudNode("n-$path", CloudIndex.ROOT, path.substringAfterLast('/'), folder = false, encrypted = true, size = size))
        val free = FreeUp(listOf(copy("Movies/Mountain timelapse.mp4", 2_100_000_000), copy("Movies/Garden in spring.mp4", 640_000_000), copy("DCIM/Camera/IMG_0412.jpg", 9_300_000)))
        app(Page.CloudSettings, "linen") { FreeUpSheet(free, many = false, close = {}, delete = {}) }; save("free-up")''')
)
C['LangFilesTest']=(
 t('browse','photos(); others(); app(Page.Files, "linen"); until("Images"); settle(1_500); save("files")',1250)
+t('albums','photos(); others(); app(Page.Files, "linen"); until("Images"); tap("Images"); until("Albums"); tap("Albums"); until("Sort photos"); save("albums-start"); tap("Sort photos"); until("Nature & travel"); settle(2_000); save("albums")',1100)
+t('search','photos(); others(); app(Page.FilesSearch, "linen"); settle(1_000); save("files-search")')
+t('clean','photos(); others(); app(Page.FilesClean, "linen"); settle(2_000); save("clean-large"); tap("Duplicates"); settle(2_000); save("clean-duplicates")')
+t('apps','app(Page.FilesApps, "linen"); settle(1_500); save("apps")')
+t('settings','app(Page.FilesSettings, "linen"); save("settings-files")',1300)
+t('walk','''photos(); others(); context.getSharedPreferences("qefto.tips", 0).edit().clear().commit(); Tips.forget()
        app(Page.Files, "linen"); settle(1_500); save("tips"); context.getSharedPreferences("qefto.tips", 0).edit().clear().commit(); Tips.forget()''')
)
C['LangHubTest']=(
 t('off','app(Page.Hub, "cobalt"); save("hub-off")',1300)
+t('running','startHub(); app(Page.Hub, "cobalt"); settle(1_500); save("hub-on")',1700)
+t('code','startHub(); app(Page.Hub, "cobalt"); settle(800); tap("Pairing code"); settle(1_500); save("hub-code")')
+t('share','''startHub(); photos(); others(); app(Page.HubShare, "cobalt"); settle(1_500); save("share-send"); tap("Receive"); settle(1_200); save("share-receive"); tap("Clipboard"); settle(1_200); save("clipboard")''',1200)
+t('broadcast','startHub(); app(Page.HubBroadcast, "cobalt"); settle(1_500); save("broadcast-live"); tap("Watch"); settle(1_200); save("broadcast-watch")',1200)
+t('settings','startHub(); app(Page.HubSettings, "cobalt"); save("settings-hub")',2200)
)
C['LangYouTest']=(
 t('you','''signedIn("Mila"); app(Page.Download, "light"); tap(SemanticsMatcher("You's button") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "App settings" }); settle(1_500); save("you")''',2950)
+t('about','wear("light"); compose.setContent { QeftoTheme(look = QeftoLooks.Light) { Box(Modifier.fillMaxSize().qeftoBackdrop()) { AboutDialog {} } } }; settle(); save("about")',1500)
+t('privacy','wear("orchid"); compose.setContent { QeftoTheme(look = QeftoLooks.of("orchid")) { Box(Modifier.fillMaxSize().qeftoBackdrop()) { PrivacyAgreement({}, {}) } } }; settle(); save("privacy")')
+t('lock','shadowOf(context.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true); AppLock.set(context, true); AppLock.processStarted(context, false); app(Page.Download, "orchid"); save("app-lock")')
+t('sides','''app(Page.Download, "zest"); compose.onNodeWithContentDescription("Qefto, Media side", substring = true).performTouchInput { down(center) }
        repeat(100) { compose.mainClock.advanceTimeByFrame(); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16)); Thread.sleep(5) }; save("sides")''')
)
for k,b in C.items(): open(P+k+'.kt','w').write(HEAD+ANN%k+b+'}\n')
