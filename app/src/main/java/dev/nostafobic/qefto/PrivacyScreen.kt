package dev.nostafobic.qefto

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.softEdges
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoSystemBars
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.rememberReducedMotion
import dev.nostafobic.qefto.design.tr

/**
 * QEFTO's privacy policy (assets/privacy.md, the same text as PRIVACY.md in the repository) and the agreement to it. 2.1.1: in
 * Bangla too (privacy.bn.md, PRIVACY.bn.md), a translation: the English text counts, and nobody is asked to agree again.
 */
object PrivacyPolicy {
    /** Bump with the policy's "Version" line; a new version is shown once before QEFTO continues. */
    const val VERSION = "2026-12-18.3"

    /** The whole policy in Qefto's language, or in [lang]; in English where that can't be read. */
    fun text(context: Context, lang: Lang = QeftoLang.current): String = listOf(if (lang == Lang.Bangla) "privacy.bn.md" else "privacy.md", "privacy.md")
        .firstNotNullOfOrNull { file -> runCatching { context.assets.open(file).bufferedReader().use { it.readText() } }.getOrNull() }
        // The links to the other language are for the page on GitHub.
        ?.lineSequence()?.filterNot { LANGUAGES.matches(it) }?.joinToString("\n") ?: tr("The privacy policy couldn't be loaded. It's in PRIVACY.md in Qefto's source code.")

    /**
     * rc28 (security check before stable): the share sheet's QEFTO windows open nothing before the policy is agreed to
     * (a first install, or a new version of the policy); quick download fetched the link's details straight away. QEFTO
     * opens instead, on its privacy page, taking [link] with it so it's offered once the policy is agreed to.
     */
    fun askFirst(activity: android.app.Activity, link: String? = null): Boolean {
        if (accepted(activity)) return false
        android.widget.Toast.makeText(activity, tr("Open Qefto and agree to its privacy policy first."), android.widget.Toast.LENGTH_SHORT).show()
        activity.startActivity(android.content.Intent(activity, QeftoActivity::class.java).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            if (link != null) { action = android.content.Intent.ACTION_SEND; type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, link) }
        })
        activity.finish()
        return true
    }

    private val LANGUAGES = Regex("""(\*\*English\*\*|\[English]\([^)]*\)) · .*""")

    fun accepted(context: Context) = context.getSharedPreferences("qefto.privacy", Context.MODE_PRIVATE).getString("accepted", null) == VERSION
    fun accept(context: Context) { context.getSharedPreferences("qefto.privacy", Context.MODE_PRIVATE).edit().putString("accepted", VERSION).apply() }

    /** The bullets under "The short version". */
    fun summary(text: String): List<String> = text.substringAfter("## The short version", "").substringBefore("\n## ")
        .lines().filter { it.startsWith("- ") }.map { clean(it.removePrefix("- ")) }

    internal fun clean(line: String) = line.replace("**", "").replace(Regex("""\[([^]]+)]\([^)]+\)"""), "$1").trim()
}

/** Renders the policy's simple Markdown: headings, bullets and paragraphs. */
@Composable
internal fun PolicyText(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        text.lines().forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> Unit
                line.startsWith("# ") -> Unit // the dialog's own title
                line.startsWith("## ") -> QeftoText(PrivacyPolicy.clean(line.removePrefix("## ")), Modifier.padding(top = QeftoSpace.s).semantics { heading() }, style = Qefto.type.headline)
                line.startsWith("- ") -> Bullet(PrivacyPolicy.clean(line.removePrefix("- ")))
                else -> QeftoText(PrivacyPolicy.clean(line), style = Qefto.type.callout, color = QeftoColors.Silver)
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        Box(Modifier.padding(top = 8.dp).size(5.dp).background(QeftoColors.Cyan, CircleShape))
        QeftoText(text, Modifier.weight(1f), style = Qefto.type.callout, color = QeftoColors.Silver)
    }
}

/** The full policy, from Settings. */
@Composable
internal fun PrivacyDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val text = remember(QeftoLang.current) { PrivacyPolicy.text(context) }
    GlassDialog(onClose, tr("Privacy policy"), actions = { GlassButton(tr("Done"), onClose, kind = ButtonKind.Primary) }) { PolicyText(text) }
}

/**
 * Shown once (and again when the policy changes) before QEFTO can be used.
 *
 * rc28 (owner: "after the start up page, the homepage appears for a fraction of a second before showing privacy policy
 * … I can skip the privacy policy, though the app doesn't work after that"): a full page in the tour's look, not a
 * pop-up. The pop-up was a window over the home screen, so the home showed first while it slid up, and dragging it down,
 * tapping outside it or Back hid it while its empty window stayed over the app and took every touch. This page can't be
 * dragged away; the app isn't drawn behind it ([QeftoActivity] composes it only after [onAgree]); Back returns from the
 * full policy to the short version, or closes QEFTO, like Close QEFTO. [shown]: the words rise in once nothing covers the
 * page (the opening fades into it). [leaving]: after Agree, the page fades out over the app, then [onGone].
 */
@Composable
internal fun PrivacyAgreement(
    onAgree: () -> Unit,
    onDecline: () -> Unit,
    shown: Boolean = true,
    leaving: Boolean = false,
    onGone: () -> Unit = {},
) {
    val context = LocalContext.current
    val text = remember(QeftoLang.current) { PrivacyPolicy.text(context) }
    // The short version is read out of the English text; each of its lines has its Bangla like any other text.
    val short = remember { PrivacyPolicy.summary(PrivacyPolicy.text(context, Lang.English)) }
    var full by rememberSaveable { mutableStateOf(false) }
    val reduced = rememberReducedMotion()
    val rise = remember { Animatable(if (reduced) 1f else 0f) }
    val page = remember { Animatable(1f) }
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(shown) { if (shown && !reduced) rise.animateTo(1f, tween(PRIVACY_RISE_MS, easing = LinearOutSlowInEasing)) }
    LaunchedEffect(leaving) {
        if (!leaving) return@LaunchedEffect
        if (!reduced) page.animateTo(0f, tween(PRIVACY_FADE_MS, easing = FastOutLinearInEasing))
        gone()
    }
    BackHandler { if (full) full = false else onDecline() }
    QeftoSystemBars()
    // Takes every touch, so nothing under it can be reached while it fades. After 373: with no click of its own, which made
    // the whole page one button to TalkBack; now it goes line by line, and from heading to heading.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = page.value }.background(QeftoColors.Background).pointerInput(Unit) {}) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * PRIVACY_RISE.toPx() }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = QeftoSpace.l, vertical = QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
                QeftoLogo(Modifier.size(30.dp))
                Box(Modifier.weight(1f))
                // 373: it keeps its room while it fades, so the row above the page never changes height.
                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterEnd) {
                    androidx.compose.animation.AnimatedVisibility(full, enter = if (reduced) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.fadeIn(tween(220)),
                        exit = if (reduced) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut(tween(140))) {
                        GlassButton(tr("Short version"), { full = false }, icon = dev.nostafobic.qefto.R.drawable.ic_chevron_back, kind = ButtonKind.Quiet)
                    }
                }
            }
            // 373: the full policy slides in and the short version back; each starts at its top.
            ViewSwitch(full, Modifier.weight(1f).fillMaxWidth(), tr("Privacy"), forward = { _, to -> to }) { whole ->
                // 2.1.0 part 4 (item 4): soft edges under the logo row and above the bottom.
                val scroll = rememberScrollState()
                Column(Modifier.fillMaxSize().softEdges(scroll).verticalScroll(scroll).padding(horizontal = QeftoSpace.xl, vertical = QeftoSpace.l),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                    QeftoText(if (whole) tr("Privacy policy") else tr("Before you start"), style = Qefto.type.largeTitle,
                        modifier = Modifier.semantics { heading() })
                    if (whole) PolicyText(text)
                    else {
                        QeftoText(tr("Qefto is free and open source. Here's what it does with your data:"), style = Qefto.type.body, color = QeftoColors.Muted)
                        short.forEach { Bullet(tr(it)) }
                        GlassButton(tr("Read the full policy"), { full = true }, icon = dev.nostafobic.qefto.R.drawable.ic_doc, kind = ButtonKind.Link)
                    }
                }
            }
            // 2.1.1: one under the other where they don't fit side by side, so no word is cut.
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(QeftoSpace.l), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(QeftoSpace.s), itemVerticalAlignment = Alignment.CenterVertically) {
                GlassButton(tr("Close Qefto"), onDecline, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
                GlassButton(tr("Agree and continue"), { if (!leaving) onAgree() }, kind = ButtonKind.Primary)
            }
        }
    }
}

/** rc28: the privacy page's words rise this far as it arrives, over [PRIVACY_RISE_MS] (ease-out); it fades out over [PRIVACY_FADE_MS]. */
internal val PRIVACY_RISE = 24.dp
internal const val PRIVACY_RISE_MS = 420
internal const val PRIVACY_FADE_MS = 240
