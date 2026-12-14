package dev.nostafobic.prism

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismSystemBars
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.rememberReducedMotion

/** PRISM's privacy policy (assets/privacy.md, the same text as PRIVACY.md in the repository) and the agreement to it. */
object PrivacyPolicy {
    /** Bump with the policy's "Version" line; a new version is shown once before PRISM continues. */
    const val VERSION = "2026-12-14.1"

    fun text(context: Context): String = runCatching { context.assets.open("privacy.md").bufferedReader().use { it.readText() } }
        .getOrDefault("The privacy policy couldn't be loaded. It's in PRIVACY.md in PRISM's source code.")

    /**
     * rc28 (security check before stable): the share sheet's PRISM windows open nothing before the policy is agreed to
     * (a first install, or a new version of the policy); quick download fetched the link's details straight away. PRISM
     * opens instead, on its privacy page, taking [link] with it so it's offered once the policy is agreed to.
     */
    fun askFirst(activity: android.app.Activity, link: String? = null): Boolean {
        if (accepted(activity)) return false
        android.widget.Toast.makeText(activity, "Open PRISM and agree to its privacy policy first.", android.widget.Toast.LENGTH_SHORT).show()
        activity.startActivity(android.content.Intent(activity, PrismActivity::class.java).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            if (link != null) { action = android.content.Intent.ACTION_SEND; type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, link) }
        })
        activity.finish()
        return true
    }

    fun accepted(context: Context) = context.getSharedPreferences("prism.privacy", Context.MODE_PRIVATE).getString("accepted", null) == VERSION
    fun accept(context: Context) { context.getSharedPreferences("prism.privacy", Context.MODE_PRIVATE).edit().putString("accepted", VERSION).apply() }

    /** The bullets under "The short version". */
    fun summary(text: String): List<String> = text.substringAfter("## The short version", "").substringBefore("\n## ")
        .lines().filter { it.startsWith("- ") }.map { clean(it.removePrefix("- ")) }

    internal fun clean(line: String) = line.replace("**", "").replace(Regex("""\[([^]]+)]\([^)]+\)"""), "$1").trim()
}

/** Renders the policy's simple Markdown: headings, bullets and paragraphs. */
@Composable
internal fun PolicyText(text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        text.lines().forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> Unit
                line.startsWith("# ") -> Unit // the dialog's own title
                line.startsWith("## ") -> PrismText(PrivacyPolicy.clean(line.removePrefix("## ")), Modifier.padding(top = PrismSpace.s), style = Prism.type.headline)
                line.startsWith("- ") -> Bullet(PrivacyPolicy.clean(line.removePrefix("- ")))
                else -> PrismText(PrivacyPolicy.clean(line), style = Prism.type.callout, color = PrismColors.Silver)
            }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        Box(Modifier.padding(top = 8.dp).size(5.dp).background(PrismColors.Cyan, CircleShape))
        PrismText(text, Modifier.weight(1f), style = Prism.type.callout, color = PrismColors.Silver)
    }
}

/** The full policy, from Settings. */
@Composable
internal fun PrivacyDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val text = remember { PrivacyPolicy.text(context) }
    GlassDialog(onClose, "Privacy policy", actions = { GlassButton("Done", onClose, kind = ButtonKind.Primary) }) { PolicyText(text) }
}

/**
 * Shown once (and again when the policy changes) before PRISM can be used.
 *
 * rc28 (owner: "after the start up page, the homepage appears for a fraction of a second before showing privacy policy
 * … I can skip the privacy policy, though the app doesn't work after that"): a full page in the tour's look, not a
 * pop-up. The pop-up was a window over the home screen, so the home showed first while it slid up, and dragging it down,
 * tapping outside it or Back hid it while its empty window stayed over the app and took every touch. This page can't be
 * dragged away; the app isn't drawn behind it ([PrismActivity] composes it only after [onAgree]); Back returns from the
 * full policy to the short version, or closes PRISM, like Close PRISM. [shown]: the words rise in once nothing covers the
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
    val text = remember { PrivacyPolicy.text(context) }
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
    PrismSystemBars()
    // Takes every touch, so nothing under it can be reached while it fades.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = page.value }.background(PrismColors.Background)
        .clickable(remember { MutableInteractionSource() }, null) {}) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * PRIVACY_RISE.toPx() }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = PrismSpace.l, vertical = PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                PrismLogo(Modifier.size(30.dp))
                Box(Modifier.weight(1f))
                if (full) GlassButton("Short version", { full = false }, icon = dev.nostafobic.prism.R.drawable.ic_chevron_back, kind = ButtonKind.Quiet)
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PrismSpace.xl, vertical = PrismSpace.l),
                verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                PrismText(if (full) "Privacy policy" else "Before you start", style = Prism.type.largeTitle,
                    modifier = Modifier.semantics { heading() })
                if (full) PolicyText(text)
                else {
                    PrismText("PRISM is free and open source. Here's what it does with your data:", style = Prism.type.body, color = PrismColors.Muted)
                    PrivacyPolicy.summary(text).forEach { Bullet(it) }
                    GlassButton("Read the full policy", { full = true }, icon = dev.nostafobic.prism.R.drawable.ic_doc, kind = ButtonKind.Link)
                }
            }
            Row(Modifier.fillMaxWidth().padding(PrismSpace.l), horizontalArrangement = Arrangement.spacedBy(PrismSpace.s, Alignment.End),
                verticalAlignment = Alignment.CenterVertically) {
                GlassButton("Close PRISM", onDecline, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
                GlassButton("Agree and continue", { if (!leaving) onAgree() }, kind = ButtonKind.Primary)
            }
        }
    }
}

/** rc28: the privacy page's words rise this far as it arrives, over [PRIVACY_RISE_MS] (ease-out); it fades out over [PRIVACY_FADE_MS]. */
internal val PRIVACY_RISE = 24.dp
internal const val PRIVACY_RISE_MS = 420
internal const val PRIVACY_FADE_MS = 240
