package dev.nostafobic.prism.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** PRISM palette: black, silver, and a four-stop spectrum used only as light, never as fill. */
object PrismColors {
    val Black = Color(0xFF000000)
    val Ink = Color(0xFF0B0B0E)
    val Panel = Color(0xFF101012)
    val PanelRaised = Color(0xFF1C1C20)
    val MetalLine = Color(0xFF333339)
    val White = Color(0xFFF4F4F7)
    val Silver = Color(0xFFDEDEE4)
    val Muted = Color(0xFFABABB6)
    val Faint = Color(0xFF75757F)
    val Success = Color(0xFFA0E3BE)
    val Fault = Color(0xFFFFABB5)
    val Caution = Color(0xFFF2D29B)

    val Rose = Color(0xFFFF80AB)
    val Violet = Color(0xFFC294FB)
    val Cyan = Color(0xFF82E0FF)
    val Mint = Color(0xFFA7E9AC)
    val Spectrum = listOf(Rose, Violet, Cyan, Mint)
}

/** 4 dp spacing scale. Layouts use these steps only. */
object PrismSpace {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 28.dp
    val xxxl = 40.dp
}

/** Corner radii. Glass shapes are continuous and generous; nothing is square. */
object PrismRadius {
    val chip = 14.dp
    val control = 18.dp
    val tile = 26.dp
    val card = 28.dp
    val sheet = 34.dp
}

/** Minimum touch target for every interactive element. */
val MinTouch = 48.dp
