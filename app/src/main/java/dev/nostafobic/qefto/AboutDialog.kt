package dev.nostafobic.qefto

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
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.CopyButton
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.WarningNote
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr

/**
 * 2.0.1 (owner, item 13: "an about button right below troubleshooting log": a short paragraph about me, the repo,
 * donations and my socials). The owner's own words, trimmed and made a little playful, as they asked. Every link
 * leaves QEFTO, and each button says where it goes.
 */
internal object About {
    const val REPO = "https://github.com/nostafobic-dev/qefto"
    const val PROFILE = "https://github.com/nostafobic-dev"
    const val TELEGRAM = "https://t.me/IseeBlueZz"
    const val X = "https://x.com/ISeeBlueZz"
    const val EMAIL = "nostafobic@gmail.com"
    const val BINANCE_PAY_ID = "1289241273"
    /** BNB Smart Chain (BEP20): USDT and the chain's other tokens. */
    const val BSC_ADDRESS = "0xAf727A394a4CDBe2a2F6eCAEd9cf632774208Dd7"
    /** 2.0.1 part 2 (owner): Solana, for SOL and every token on that network. */
    const val SOLANA_ADDRESS = "GECA1ShrzLwoSjfYLgaRhfy4b8V1Lu9Uxmwj24exEv9t"

    /** 2.1.0 rc3 list, item 1 (owner): the name and AKA stand in the card's header, so the paragraph starts with the age. */
    val BIO = msg("I'm currently 19. I love technology and the way things work. " +
        "I'm always hunting for something new and interesting to learn. Part-time vibe coder, full-time tech enthusiast: " +
        "I keep at a thing until it's exactly the way I want it, and Qefto is one of those things. " +
        "All my projects are on my GitHub. Go have a look: no boredom, guaranteed.")

    /** Opens [url] in the app or browser that handles it; false when nothing on the phone can. */
    fun open(context: Context, url: String): Boolean = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    }.getOrDefault(false)

    /** 2.2.1: a link someone sent, or one of Qefto's own: said when nothing on the phone opens it; the button did nothing. */
    fun openOrSay(context: Context, toast: dev.nostafobic.qefto.design.ToastState, url: String) {
        if (!open(context, url)) toast.show(tr("No app on this phone can open this link"), error = true)
    }

    fun email(context: Context): Boolean = runCatching {
        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL")).putExtra(Intent.EXTRA_SUBJECT, "Qefto")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    }.getOrDefault(false)
}

@Composable
internal fun AboutDialog(onClose: () -> Unit) {
    GlassDialog(onClose, tr("About"), actions = { GlassButton(tr("Done"), onClose, kind = ButtonKind.Primary) }, sectioned = true) { AboutCards() }
}

/** The About page's cards (apart from the pop-up, for its screenshot test). */
@Composable
internal fun AboutCards() {
    val context = LocalContext.current
    val toast = LocalToast.current
    fun go(url: String, what: String) { if (!About.open(context, url)) toast.show(tr("No app on this phone can open {}", what), error = true) }
    // 2.1.0 rc3 list, item 1 (owner): their logo in the header (it was a person icon), "AKA", "I made QEFTO"; the two
    // GitHub buttons one under the other, so "QEFTO's code ↗" is never cut to "QEFTO's code…" (side by side it was).
    SectionCard(tr("Hi, I'm Farhan"), detail = tr("AKA ISeeBlueZz · I made Qefto"), picture = R.drawable.owner_logo) {
        Note(tr(About.BIO), QeftoColors.White)
        GlassButton(tr("Qefto's code ↗"), { go(About.REPO, "GitHub") }, Modifier.fillMaxWidth(), icon = R.drawable.ic_link, kind = ButtonKind.Secondary)
        GlassButton(tr("My projects ↗"), { go(About.PROFILE, "GitHub") }, Modifier.fillMaxWidth(), icon = R.drawable.ic_apps, kind = ButtonKind.Secondary)
    }
    SectionCard(tr("Support Qefto"), detail = tr("Qefto is free. A tip keeps it growing."), icon = R.drawable.ic_star) {
        Address(tr("Binance Pay ID"), About.BINANCE_PAY_ID)
        GlassDivider()
        Address(tr("BNB Smart Chain (BEP20) · USDT and other tokens"), About.BSC_ADDRESS)
        WarningNote(tr("Send only on BNB Smart Chain (BEP20). Coins sent on another network can be lost."))
        GlassDivider()
        Address(tr("Solana · SOL and other tokens"), About.SOLANA_ADDRESS)
        WarningNote(tr("Send only on Solana. Coins sent on another network can be lost."))
    }
    SectionCard(tr("Say hi"), detail = tr("Ideas, bugs or just hello"), icon = R.drawable.ic_people) {
        ButtonRow {
            GlassButton(tr("Telegram ↗"), { go(About.TELEGRAM, tr("Telegram links")) }, Modifier.weight(1f), icon = R.drawable.ic_share, kind = ButtonKind.Secondary)
            GlassButton("X ↗", { go(About.X, tr("X links")) }, Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Secondary)
        }
        GlassButton(tr("Email {}", About.EMAIL), { if (!About.email(context)) toast.show(tr("No email app on this phone"), error = true) },
            Modifier.fillMaxWidth(), icon = R.drawable.ic_doc, kind = ButtonKind.Secondary)
        Note(tr("@IseeBlueZz on Telegram, @ISeeBlueZz on X. These open in their app or your browser."))
    }
}

/** One way to send a tip: what it is, the ID or address in full (it must be checked), and Copy. */
@Composable
private fun Address(label: String, value: String) {
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(QeftoSpace.xs)) {
        QeftoText(label, style = Qefto.type.label, color = QeftoColors.Muted)
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            QeftoText(value, Modifier.weight(1f), style = Qefto.type.callout.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), color = QeftoColors.White)
            CopyButton(value)
        }
    }
}
