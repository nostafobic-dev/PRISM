package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.QeftoLooks
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * 2.1.1 (N-393): the hub's pages in a browser, in the phone's language. The pages as the phone sends them in Bangla are written
 * to app/build/hub-bangla for tools/hub/bangla-check.mjs, which reads them in a real browser.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class WebWordsTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val assets = File("src/main/assets/hub")
    private fun asset(name: String) = File(assets, name).readText()
    @After fun english() = QeftoLang.set(app, Lang.English)

    @Test fun inEnglishThePagesAreJustAsTheyAre() {
        for (name in listOf("index.html", "watch.html")) assertEquals(asset(name), WebWords.page(asset(name)))
        assertEquals("", WebWords.css(QeftoLooks.of("cobalt")))
        val words = WebWords.script(asset(WebWords.KEYS))
        assertEquals(0, JSONObject(words.removePrefix("export const words = ").trim().removeSuffix(";")).getJSONObject("lines").length())
    }

    @Test fun inBanglaEveryTextOfThePagesIs() {
        QeftoLang.set(app, Lang.Bangla)
        val out = File("build/hub-bangla").apply { mkdirs() }
        for (name in listOf("index.html", "watch.html")) {
            val page = WebWords.page(asset(name))
            File(out, name).writeText(page)
            assertTrue(page.contains("<html lang=\"bn\">"))
            // Nothing but words changed: the same tags, ids and scripts, in the same order.
            val tags = Regex("<[a-z/!][^>]*>")
            fun bare(html: String) = tags.findAll(html).map { it.value.replace(Regex("(aria-label|placeholder|title|alt|lang)=\"[^\"]*\""), "") }.toList()
            assertEquals(bare(asset(name)), bare(page))
            val left = Regex("(?<=>)[^<>]*[A-Za-z]{2,}[^<>]*(?=<)").findAll(page.replace(Regex("<svg.*?</svg>|<kbd>.*?</kbd>|<!--.*?-->|<script.*?</script>", RegexOption.DOT_MATCHES_ALL), ""))
                .map { it.value.trim() }.filter { t -> t !in setOf("QEFTO", "Qefto") && !dev.nostafobic.qefto.design.hasBangla(t) }.toList()
            assertEquals("$name: left in English", emptyList<String>(), left)
        }
        val index = WebWords.page(asset("index.html"))
        assertTrue(index.contains("<h1>আপনার লোকাল হাব</h1>")); assertTrue(index.contains("placeholder=\"৮টি অক্ষর\"")); assertTrue(index.contains("<strong>QEFTO</strong>"))

        val script = WebWords.script(asset(WebWords.KEYS))
        File(out, "words.js").writeText(script)
        val words = JSONObject(script.removePrefix("export const words = ").trim().removeSuffix(";"))
        assertEquals("bn", words.getString("lang"))
        assertEquals("every text the scripts and the hub need", asset(WebWords.KEYS).lines().count { it.isNotBlank() && !it.startsWith("#") }, words.getJSONObject("lines").length())
        assertFalse(script.contains("</"))

        // The letters: joined to each family of the page, with the weights that family has.
        val light = WebWords.css(QeftoLooks.of("light")); val cobalt = WebWords.css(QeftoLooks.of("cobalt"))
        File(out, "theme.css").writeText(light)
        File(out, "letters-cobalt.css").writeText(cobalt)   // for tools/readme/hub-page.mjs
        assertEquals(4, Regex("@font-face").findAll(light).count())
        assertTrue(cobalt.contains("\"QEFTO Night Text\"") && cobalt.contains("\"QEFTO Night Display\""))
        Regex("/font/([a-z_0-9]+)\\.ttf").findAll(cobalt).forEach { assertTrue(it.groupValues[1], it.groupValues[1] in WebWords.fonts) }
    }

    /** What the pages and their scripts ask for is what lang.py listed: a text added to a page needs its Bangla. */
    @Test fun theListOfWordsIsCurrent() {
        val listed = asset(WebWords.KEYS).lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.removeSuffix("\tkept") }.toSet()
        val asked = assets.listFiles()!!.filter { it.extension == "js" }.flatMap { f -> Regex("(?<![\\w.])(?:t|say)\\(\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(f.readText()).map { it.groupValues[1].replace("\\\"", "\"") } }.toSet()
        assertEquals("run docs/redesign/bangla/tools/lang.py", emptySet<String>(), asked - listed)
    }
}

/** The same from a running hub (a plain test: under Robolectric the hub takes the phone's own way of reading a connection). */
class WebWordsHubTest {
    private val assets = File("src/main/assets/hub")
    @After fun english() = QeftoLang.speak(Lang.English, "")

    @Test fun thePhoneServesThem() {
        val people = HubAccess(); val files = HubLibrary(kotlin.io.path.createTempDirectory("hub").toFile(), people)
        val routes = object : HubRoutes {
            override val access = people
            override val library = files
            override val broadcast = BroadcastHub(people)
            override fun state(peer: HubPeer) = JSONObject()
            override fun action(peer: HubPeer, data: JSONObject) = JSONObject()
            override fun asset(name: String) = File(assets, name).takeIf { it.isFile }?.inputStream()
        }
        fun get(port: Int, path: String, tag: String? = null): Pair<Int, Pair<String, String>> = (java.net.URL("http://127.0.0.1:$port$path").openConnection(java.net.Proxy.NO_PROXY) as java.net.HttpURLConnection).run {
            setRequestProperty("Connection", "close")
            tag?.let { setRequestProperty("If-None-Match", it) }
            responseCode to (getHeaderField("ETag").orEmpty() to (if (responseCode == 200) inputStream.readBytes().toString(Charsets.UTF_8) else ""))
        }
        TestHub(routes, plainHttp = true).use { hub ->
            val port = hub.http.listeningPort
            val (_, english) = get(port, "/")
            assertTrue(english.second.contains("Your local hub"))
            assertEquals(304, get(port, "/", english.first).first)
            QeftoLang.speak(Lang.Bangla, File("src/main/res/raw/lang_bn.tsv").readText())
            val (code, bangla) = get(port, "/", english.first)
            assertEquals("another language is another page", 200, code)
            assertTrue(bangla.second.contains("আপনার লোকাল হাব"))
            assertTrue(get(port, "/words.js").second.second.contains("\"lang\":\"bn\""))
            assertTrue(get(port, "/lang.js").second.second.contains("./words.js"))
            assertEquals("the list itself isn't a page", 404, get(port, "/words.txt").first)
        }
        people.close()
    }
}
