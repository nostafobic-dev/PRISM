package dev.nostafobic.qefto

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.PlainIconButton
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.UNFOLD_STIFFNESS
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.buttonClickable
import dev.nostafobic.qefto.design.copyText
import dev.nostafobic.qefto.design.rememberReducedMotion
import dev.nostafobic.qefto.design.tr

/** One way to open the hub: [first] is said under it while it's the link on the page, [other] while it's in the list. */
internal data class HubLink(val url: String, val first: String, val other: String)

/**
 * The hub's links, the best one first (2.1.0, 373): its name, which is the same every time, then its addresses on this
 * Wi-Fi, then the ones on a VPN. Without a name the address simply stands in its place (the owner: "there's no need to
 * show the text if qefto.local isn't available"). [wifi]: this phone is on Wi-Fi; its hotspot is a network too.
 */
internal fun hubLinks(snapshot: HubSnapshot, wifi: Boolean): List<HubLink> {
    val named = snapshot.nameUrl.isNotBlank()
    val here = if (wifi) tr("On this Wi-Fi") else tr("On this network")
    val address = if (wifi) { if (named) tr("Address on this Wi-Fi. Use it if the name doesn't open") else tr("Address on this Wi-Fi.") }
        else if (named) tr("Address on this network. Use it if the name doesn't open") else tr("Address on this network.")
    val (away, near) = snapshot.urls.partition { it in snapshot.vpnUrls }
    return listOfNotNull(snapshot.nameUrl.takeIf { named }?.let { HubLink(it, here, here) }) +
        near.map { HubLink(it, here, address) } +
        away.map { HubLink(it, tr("On the VPN"), tr("Address on the VPN, for your devices connected to it")) }
}

/** [url] with a place to break before its port, so a narrow page wraps the port whole. */
internal fun wrapPort(url: String) = url.replace(Regex(":(\\d+)$"), "\u200B:$1")

/**
 * 2.1.0 (373; the owner: "if qefto.local works on the phone show only that, and a tap expands to a list"; pick A): one
 * link, and a tap opens the others right under it, each with its own QR code ([onQr]) and copy. A hub with one link has
 * nothing to open: a tap copies it.
 */
@Composable
internal fun HubLinks(links: List<HubLink>, onQr: (String) -> Unit) {
    val first = links.firstOrNull() ?: return
    val others = links.drop(1)
    val context = LocalContext.current
    val toast = LocalToast.current
    var wanted by remember { mutableStateOf(false) }
    val open = wanted && others.isNotEmpty()
    val turn = animateFloatAsState(if (open) 90f else 0f, if (rememberReducedMotion()) snap() else spring(dampingRatio = 1f, stiffness = UNFOLD_STIFFNESS), label = "Links")
    fun copy(url: String) {
        copyText(context, url)
        // Android 13+ shows its own "Copied" notice.
        if (android.os.Build.VERSION.SDK_INT < 33) toast.show(tr("Copied"))
    }
    val more = when (others.size) { 0 -> ""; else -> " · " + tr("{} more", others.size) }
    Column(Modifier.fillMaxWidth().background(QeftoColors.Well, RoundedCornerShape(QeftoRadius.media))) {
        Unfold(open, gap = 0.dp, above = {
            LinkRow {
                Box(Modifier.weight(1f).buttonClickable(RoundedCornerShape(QeftoRadius.media), label = if (others.isEmpty()) tr("Copy") else if (open) tr("Show one link") else tr("Show all links")) {
                    if (others.isEmpty()) copy(first.url) else wanted = !wanted
                }.semantics(mergeDescendants = true) {
                    contentDescription = "${first.url}. ${first.first}$more"
                    if (others.isNotEmpty()) stateDescription = if (open) tr("Expanded") else tr("Collapsed")
                }) {
                    // A name that comes or goes while the hub runs (another network) fades in its place.
                    ViewSwitch(first to more, label = "Hub link", key = { it.first.url }) { (link, count) -> LinkWords(link.url, link.first + count, main = true) }
                }
                PlainIconButton(R.drawable.ic_scan, tr("QR code for {}", first.url), { onQr(first.url) })
                if (others.isEmpty()) PlainIconButton(R.drawable.ic_copy, tr("Copy {}", first.url), { copy(first.url) })
                // The words beside it say the same to TalkBack.
                else Box(Modifier.size(48.dp).clearAndSetSemantics {}.buttonClickable(RoundedCornerShape(QeftoRadius.iconButton)) { wanted = !wanted }, contentAlignment = Alignment.Center) {
                    QeftoIcon(R.drawable.ic_chevron, null, Modifier.graphicsLayer { rotationZ = turn.value }, size = 18.dp, tint = QeftoColors.Muted)
                }
            }
        }) {
            others.forEach { link ->
                key(link.url) {
                    GlassDivider()
                    LinkRow {
                        Box(Modifier.weight(1f)) { LinkWords(link.url, link.other) }
                        PlainIconButton(R.drawable.ic_scan, tr("QR code for {}", link.url), { onQr(link.url) })
                        PlainIconButton(R.drawable.ic_copy, tr("Copy {}", link.url), { copy(link.url) })
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(end = QeftoSpace.xs), verticalAlignment = Alignment.CenterVertically, content = content)

@Composable
private fun LinkWords(url: String, words: String, main: Boolean = false) {
    Column(Modifier.padding(start = QeftoSpace.m, top = QeftoSpace.s, bottom = QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
        QeftoText(wrapPort(url), Modifier.semantics { contentDescription = url }, style = if (main) Qefto.type.body.copy(fontWeight = FontWeight.SemiBold) else Qefto.type.label)
        Note(words)
    }
}
