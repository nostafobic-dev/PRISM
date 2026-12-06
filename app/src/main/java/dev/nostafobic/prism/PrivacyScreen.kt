package dev.nostafobic.prism

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText

/** PRISM's privacy policy (assets/privacy.md, the same text as PRIVACY.md in the repository) and the agreement to it. */
object PrivacyPolicy {
    /** Bump with the policy's "Version" line; a new version is shown once before PRISM continues. */
    const val VERSION = "2026-12-06.6"

    fun text(context: Context): String = runCatching { context.assets.open("privacy.md").bufferedReader().use { it.readText() } }
        .getOrDefault("The privacy policy couldn't be loaded. It's in PRIVACY.md in PRISM's source code.")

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

/** Shown once (and again when the policy changes) before PRISM can be used. */
@Composable
internal fun PrivacyAgreement(onAgree: () -> Unit, onDecline: () -> Unit) {
    val context = LocalContext.current
    val text = remember { PrivacyPolicy.text(context) }
    var full by rememberSaveable { mutableStateOf(false) }
    GlassDialog({}, if (full) "Privacy policy" else "Before you start", actions = {
        GlassButton("Close PRISM", onDecline, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Agree and continue", onAgree, kind = ButtonKind.Primary)
    }) {
        if (full) PolicyText(text)
        else {
            Note("PRISM is free and open source. Here's what it does with your data:")
            PrivacyPolicy.summary(text).forEach { Bullet(it) }
            GlassButton("Read the full policy", { full = true }, icon = dev.nostafobic.prism.R.drawable.ic_doc, kind = ButtonKind.Quiet)
        }
    }
}
