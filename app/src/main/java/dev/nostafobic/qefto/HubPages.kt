package dev.nostafobic.qefto

import android.content.Context

/** The hub's web pages from the app, in the theme and language the phone shows ([HubRuntime]'s own until 2.1.1 part 2). */
internal class HubPages(private val context: Context) : Pages {
    private val store = GrabStore.get(context)
    override val version = BuildConfig.VERSION_CODE.toString() + "-" + BuildConfig.VERSION_NAME
    override fun asset(name: String) = runCatching { context.assets.open("hub/$name") }.getOrNull()
    private val themedRules by lazy { runCatching { context.assets.open("hub/themed.css").bufferedReader().use { it.readText() } }.getOrDefault("") }
    /**
     * beta94 (owner: "changing theme inside the app doesn't change the webpage theme… it should dynamically change"):
     * the theme the phone shows right now (Day or Night from the top bar, or Auto following the phone's dark mode),
     * whatever mode the browser is in. Made again only when the theme changes.
     */
    override fun theme(): String {
        val prefs = store.settings.value
        val dark = prefs.dark ?: ((context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES)
        val key = if (dark) prefs.nightLook else prefs.dayLook
        // 2.1.1 (N-393): and in the phone's language, with its letters.
        val now = key + "|" + WebWords.tag
        themeCache?.let { (k, css) -> if (k == now) return css }
        val look = dev.nostafobic.qefto.design.QeftoLooks.of(key)
        return (WebThemes.css(look, themedRules) + WebWords.css(look)).also { themeCache = now to it }
    }
    @Volatile private var themeCache: Pair<String, String>? = null
    override fun font(name: String) = (WebThemes.fonts[name] ?: WebWords.fonts[name])?.let { runCatching { context.resources.openRawResource(it) }.getOrNull() }
    /** rc18: the theme's page with its texture, as the app shows it, as WebP; made once per theme (the last two kept). */
    override fun texture(key: String): ByteArray? {
        synchronized(textures) { textures[key]?.let { return it } }
        val bitmap = runCatching { dev.nostafobic.qefto.design.Textures.pageBitmap(context, key) }.getOrNull() ?: return null
        val bytes = java.io.ByteArrayOutputStream().also { bitmap.compress(android.graphics.Bitmap.CompressFormat.WEBP_LOSSY, 80, it) }.toByteArray()
        bitmap.recycle()
        synchronized(textures) { textures[key] = bytes; while (textures.size > 2) textures.remove(textures.keys.first()) }
        return bytes
    }
    private val textures = LinkedHashMap<String, ByteArray>()
}
