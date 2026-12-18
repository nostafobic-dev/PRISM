package dev.nostafobic.prism

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.ButtonRow
import dev.nostafobic.prism.design.CopyButton
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassDivider
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.SectionCard
import dev.nostafobic.prism.design.WarningNote

/**
 * 2.0.1 (owner, item 13: "an about button right below troubleshooting log": a short paragraph about me, the repo,
 * donations and my socials). The owner's own words, trimmed and made a little playful, as they asked. Every link
 * leaves PRISM, and each button says where it goes.
 */
internal object About {
    const val REPO = "https://github.com/nostafobic-dev/prism"
    const val PROFILE = "https://github.com/nostafobic-dev"
    const val TELEGRAM = "https://t.me/IseeBlueZz"
    const val X = "https://x.com/ISeeBlueZz"
    const val EMAIL = "nostafobic@gmail.com"
    const val BINANCE_PAY_ID = "1289241273"
    /** BNB Smart Chain (BEP20): USDT and the chain's other tokens. */
    const val BSC_ADDRESS = "0xAf727A394a4CDBe2a2F6eCAEd9cf632774208Dd7"
    /** 2.0.1 part 2 (owner): Solana, for SOL and every token on that network. */
    const val SOLANA_ADDRESS = "GECA1ShrzLwoSjfYLgaRhfy4b8V1Lu9Uxmwj24exEv9t"

    const val BIO = "Farhan Anjum, aka ISeeBlueZz, 19 years old. I love technology and the way things work. " +
        "I'm always hunting for something new and interesting to learn. Part-time vibe coder, full-time tech enthusiast: " +
        "I keep at a thing until it's exactly the way I want it, and PRISM is one of those things. " +
        "All my projects are on my GitHub. Go have a look: no boredom, guaranteed."

    /** Opens [url] in the app or browser that handles it; false when nothing on the phone can. */
    fun open(context: Context, url: String): Boolean = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    }.getOrDefault(false)

    fun email(context: Context): Boolean = runCatching {
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL")).putExtra(Intent.EXTRA_SUBJECT, "PRISM")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    }.getOrDefault(false)
}

@Composable
internal fun AboutDialog(onClose: () -> Unit) {
    GlassDialog(onClose, "About", actions = { GlassButton("Done", onClose, kind = ButtonKind.Primary) }, sectioned = true) { AboutCards() }
}

/** The About page's cards (apart from the pop-up, for its screenshot test). */
@Composable
internal fun AboutCards() {
    val context = LocalContext.current
    val toast = LocalToast.current
    fun go(url: String, what: String) { if (!About.open(context, url)) toast.show("No app on this phone can open $what", error = true) }
    SectionCard("Hi, I'm Farhan", detail = "aka ISeeBlueZz · I make PRISM", icon = R.drawable.ic_person) {
        Note(About.BIO, PrismColors.White)
        ButtonRow {
            GlassButton("PRISM's code ↗", { go(About.REPO, "GitHub") }, Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Secondary)
            GlassButton("My projects ↗", { go(About.PROFILE, "GitHub") }, Modifier.weight(1f), icon = R.drawable.ic_apps, kind = ButtonKind.Secondary)
        }
    }
    SectionCard("Support PRISM", detail = "PRISM is free. A tip keeps it growing.", icon = R.drawable.ic_star) {
        Address("Binance Pay ID", About.BINANCE_PAY_ID)
        GlassDivider()
        Address("BNB Smart Chain (BEP20) · USDT and other tokens", About.BSC_ADDRESS)
        WarningNote("Send only on BNB Smart Chain (BEP20). Coins sent on another network can be lost.")
        GlassDivider()
        Address("Solana · SOL and other tokens", About.SOLANA_ADDRESS)
        WarningNote("Send only on Solana. Coins sent on another network can be lost.")
    }
    SectionCard("Say hi", detail = "Ideas, bugs or just hello", icon = R.drawable.ic_people) {
        ButtonRow {
            GlassButton("Telegram ↗", { go(About.TELEGRAM, "Telegram links") }, Modifier.weight(1f), icon = R.drawable.ic_share, kind = ButtonKind.Secondary)
            GlassButton("X ↗", { go(About.X, "X links") }, Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Secondary)
        }
        GlassButton("Email ${About.EMAIL}", { if (!About.email(context)) toast.show("No email app on this phone", error = true) },
            Modifier.fillMaxWidth(), icon = R.drawable.ic_doc, kind = ButtonKind.Secondary)
        Note("@IseeBlueZz on Telegram, @ISeeBlueZz on X. These open in their app or your browser.")
    }
}

/** One way to send a tip: what it is, the ID or address in full (it must be checked), and Copy. */
@Composable
private fun Address(label: String, value: String) {
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(PrismSpace.xs)) {
        PrismText(label, style = Prism.type.label, color = PrismColors.Muted)
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            PrismText(value, Modifier.weight(1f), style = Prism.type.callout.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), color = PrismColors.White)
            CopyButton(value)
        }
    }
}
