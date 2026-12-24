package dev.nostafobic.qefto.design

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * QEFTO's own keys for the Safe (beta20): a round number pad for the PIN and a Gboard-style keyboard for passwords
 * and the recovery key. They live inside QEFTO, so no keyboard app ever sees what is typed, keeps it, or learns from
 * it. They don't use the clipboard and keep nothing.
 */

/**
 * One key: answers on release inside it, like Gboard (or at once and again while held, with [repeat], for delete).
 * Sinks a little when pressed, ticks, and has a label for TalkBack.
 */
@Composable
private fun Key(
    label: String, modifier: Modifier, shape: Shape, color: Color, onPress: () -> Unit, repeat: Boolean = false,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed = rememberButtonPress(source)
    val view = LocalView.current
    val press by rememberUpdatedState(onPress)
    // 2.1.0 buttons (N-340): a press tints the key (it used to sink).
    Box(
        modifier
            .background(color, shape)
            .buttonFeedback(pressed, shape, QeftoColors.White)
            .semantics { contentDescription = label; role = Role.Button; onClick { press(); true } }
            .pointerInput(repeat) {
                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val interaction = PressInteraction.Press(down.position)
                        source.tryEmit(interaction)
                        QeftoHaptics.key(view)
                        // Delete answers at once, then repeats while held: after a short pause, then quickly.
                        val repeater = if (repeat) launch { press(); delay(420); while (true) { press(); delay(55) } } else null
                        val up = waitForUpOrCancellation()
                        repeater?.cancel()
                        source.tryEmit(if (up != null) PressInteraction.Release(interaction) else PressInteraction.Cancel(interaction))
                        if (up != null && !repeat) press()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

// ---------------------------------------------------------------------------------------------
// Number pad
// ---------------------------------------------------------------------------------------------

private val padLetters = mapOf('2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL", '6' to "MNO", '7' to "PQRS", '8' to "TUV", '9' to "WXYZ")

/**
 * A number pad, like a phone's lock screen: 1–9, then [corner] (for example a fingerprint button), 0 and delete.
 * Holding delete keeps deleting. Round keys ([PadKeyShape]): 2.1.0 (N-340) made them rounded squares, the owner's rc5 list
 * (item 1) brought the circles back with N-340's press.
 */
@Composable
fun NumberPad(onDigit: (Char) -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier, corner: (@Composable () -> Unit)? = null,
    keySize: Dp = PAD_KEY) {
    val gap = (keySize * 0.16f).coerceAtLeast(8.dp)
    Column(modifier.widthIn(max = keySize * 4.2f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        for (row in listOf("123", "456", "789")) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { row.forEach { d -> DigitKey(d, keySize, onDigit) } }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(keySize), contentAlignment = Alignment.Center) { corner?.invoke() }
            DigitKey('0', keySize, onDigit)
            Key(tr("Delete"), Modifier.size(keySize), PadKeyShape, Color.Transparent, onDelete, repeat = true) {
                QeftoIcon(R.drawable.ic_backspace, null, size = 26.dp, tint = QeftoColors.White)
            }
        }
    }
}

/** The pad's keys: circles at every size ([padKeyFor]). */
internal val PadKeyShape = CircleShape

/** The pad's largest key; [padKeyFor] makes them smaller on short screens so a page with the pad needs no scrolling. */
val PAD_KEY: Dp = 76.dp

/** The pad's height with keys of [keySize]: four rows and the gaps between them. */
fun padHeight(keySize: Dp): Dp = keySize * 4 + (keySize * 0.16f).coerceAtLeast(8.dp) * 3

/**
 * The key size that lets a page show everything else ([reserved]) and the pad within [screen] (beta21: the Safe's
 * pages no longer scroll to reach the pad). Between 52 and 76 dp.
 */
fun padKeyFor(screen: Dp, reserved: Dp): Dp {
    val room = screen - reserved
    // 4 keys and 3 gaps of 0.16 key each.
    return (room / 4.48f).coerceIn(52.dp, PAD_KEY)
}

@Composable
private fun DigitKey(digit: Char, size: Dp, onDigit: (Char) -> Unit) {
    Key(digit.toString(), Modifier.size(size), PadKeyShape, QeftoColors.Well, { onDigit(digit) }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            QeftoText(digit.toString(), style = Qefto.type.title)
            if (size >= 64.dp) padLetters[digit]?.let { QeftoText(it, style = Qefto.type.caption, color = QeftoColors.Muted) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Keyboard
// ---------------------------------------------------------------------------------------------

private enum class Shift { Off, Once, Locked }
private enum class Layer { Letters, Symbols, More }

private val letterRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
private val symbolRows = listOf("1234567890", "@#\$_&-+()/", "*\"':;!?")
private val moreRows = listOf("~`|•√π÷×¶∆", "£¢€¥^°={}\\", "%©®™✓[]<>")

/**
 * QEFTO's own keyboard, laid out like Gboard: letters with shift (tap once for one capital, twice for caps lock),
 * ?123 for digits and symbols, =\< for more, space, delete (hold to keep deleting) and [doneLabel]. [upper] gives
 * capitals only (recovery keys). Nothing typed here reaches a keyboard app.
 */
@Composable
fun SecureKeyboard(
    onKey: (Char) -> Unit, onDelete: () -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier,
    doneLabel: String = tr("Done"), doneEnabled: Boolean = true, upper: Boolean = false,
) {
    var shift by remember { mutableStateOf(Shift.Off) }
    var layer by remember { mutableStateOf(Layer.Letters) }
    var lastShift by remember { mutableLongStateOf(0L) }
    val keyShape = RoundedCornerShape(8.dp)
    // Like Gboard: keys stand out from a darker board; shift, delete and the page keys are a shade greyer.
    val letterColor = QeftoColors.Surface
    val sideColor = QeftoColors.Well
    fun type(c: Char) {
        val out = if (upper || shift != Shift.Off) c.uppercaseChar() else c
        onKey(out)
        if (shift == Shift.Once) shift = Shift.Off
    }
    Column(
        modifier.fillMaxWidth().background(QeftoColors.Background, RoundedCornerShape(16.dp)).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val rows = when (layer) { Layer.Letters -> letterRows; Layer.Symbols -> symbolRows; Layer.More -> moreRows }
        // Row 1: ten keys.
        KeyRow { rows[0].forEach { c -> CharKey(c, upper || shift != Shift.Off, keyShape, letterColor) { type(c) } } }
        // Row 2: nine letters, indented by half a key, or ten symbols.
        KeyRow {
            if (layer == Layer.Letters) Spacer(Modifier.weight(0.5f))
            rows[1].forEach { c -> CharKey(c, upper || shift != Shift.Off, keyShape, letterColor) { type(c) } }
            if (layer == Layer.Letters) Spacer(Modifier.weight(0.5f))
        }
        // Row 3: shift (or the symbol page switch), seven keys, delete.
        KeyRow {
            when (layer) {
                Layer.Letters -> if (!upper) Key(
                    when (shift) { Shift.Off -> tr("Shift"); Shift.Once -> tr("Shift on"); Shift.Locked -> tr("Caps lock on") },
                    Modifier.weight(1.5f).height(KEY_HEIGHT), keyShape, if (shift == Shift.Off) sideColor else QeftoColors.Surface, {
                        val now = System.currentTimeMillis()
                        shift = when {
                            shift == Shift.Locked -> Shift.Off
                            shift == Shift.Once && now - lastShift < 350 -> Shift.Locked
                            shift == Shift.Once -> Shift.Off
                            else -> Shift.Once
                        }
                        lastShift = now
                    },
                ) { QeftoIcon(if (shift == Shift.Off) R.drawable.ic_shift else R.drawable.ic_shift_on, null, size = 22.dp, tint = QeftoColors.White) }
                else Spacer(Modifier.weight(1.5f))
                Layer.Symbols -> SideKey("=\\<", tr("More symbols"), Modifier.weight(1.5f), keyShape, sideColor) { layer = Layer.More }
                Layer.More -> SideKey("?123", tr("Digits and symbols"), Modifier.weight(1.5f), keyShape, sideColor) { layer = Layer.Symbols }
            }
            rows[2].forEach { c -> CharKey(c, upper || shift != Shift.Off, keyShape, letterColor) { type(c) } }
            Key(tr("Delete"), Modifier.weight(1.5f).height(KEY_HEIGHT), keyShape, sideColor, onDelete, repeat = true) {
                QeftoIcon(R.drawable.ic_backspace, null, size = 22.dp, tint = QeftoColors.White)
            }
        }
        // Row 4: page switch, comma, space, full stop, done.
        KeyRow {
            if (layer == Layer.Letters) SideKey("?123", tr("Digits and symbols"), Modifier.weight(1.5f), keyShape, sideColor) { layer = Layer.Symbols }
            else SideKey("ABC", tr("Letters"), Modifier.weight(1.5f), keyShape, sideColor) { layer = Layer.Letters }
            CharKey(',', false, keyShape, letterColor) { onKey(',') }
            Key(tr("Space"), Modifier.weight(4.5f).height(KEY_HEIGHT), keyShape, letterColor, { onKey(' ') }) {
                QeftoText(tr("Qefto keyboard"), style = Qefto.type.caption, color = QeftoColors.Muted)
            }
            CharKey('.', false, keyShape, letterColor) { onKey('.') }
            // The calmer night (N-362): Done is the main action, so it takes the main fill.
            Key(doneLabel, Modifier.weight(1.5f).height(KEY_HEIGHT), keyShape, if (doneEnabled) QeftoColors.PrimaryFill else sideColor, { if (doneEnabled) onDone() }) {
                KeyWord(doneLabel, if (doneEnabled) QeftoColors.OnPrimaryFill else QeftoColors.Muted)
            }
        }
    }
}

private val KEY_HEIGHT: Dp = 46.dp

/** A word on a key, whole: a little smaller where the key is too narrow for it (2.1.1). */
@Composable
private fun KeyWord(word: String, color: Color) = androidx.compose.foundation.layout.BoxWithConstraints(contentAlignment = Alignment.Center) {
    QeftoText(word, style = fitted(listOf(word), Qefto.type.callout, maxWidth - 4.dp, least = 0.5f), color = color, maxLines = 1)
}

@Composable
private fun KeyRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), content = content)

@Composable
private fun RowScope.CharKey(c: Char, capital: Boolean, shape: Shape, color: Color, onPress: () -> Unit) {
    val shown = if (capital) c.uppercaseChar() else c
    Key(if (c == ',') tr("Comma") else if (c == '.') tr("Full stop") else shown.toString(), Modifier.weight(1f).height(KEY_HEIGHT), shape, color, onPress) {
        QeftoText(shown.toString(), style = Qefto.type.headline)
    }
}

@Composable
private fun SideKey(text: String, label: String, modifier: Modifier, shape: Shape, color: Color, onPress: () -> Unit) {
    Key(label, modifier.height(KEY_HEIGHT), shape, color, onPress) { KeyWord(text, Color.Unspecified) }
}

// ---------------------------------------------------------------------------------------------
// The phone's own keyboard
// ---------------------------------------------------------------------------------------------

/** The keyboard app the phone uses, and whether it's from another company (beta20). */
object PhoneKeyboard {
    data class Info(val name: String, val thirdParty: Boolean)

    /** Gboard counts as the phone's own: it's Google's, and on most phones it came with it. */
    private val trusted = setOf("com.google.android.inputmethod.latin")

    /** From another company: neither part of the phone's system (pre-installed or its updates) nor Gboard. */
    fun thirdParty(packageName: String, flags: Int): Boolean =
        packageName !in trusted && flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

    /** The current keyboard, or null if Android doesn't say. */
    fun current(context: Context): Info? = runCatching {
        val imm = context.getSystemService(InputMethodManager::class.java) ?: return null
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) imm.currentInputMethodInfo else {
            val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            imm.inputMethodList.firstOrNull { it.id == id }
        } ?: return null
        val app = info.serviceInfo.applicationInfo
        Info(info.loadLabel(context.packageManager).toString(), thirdParty(info.packageName, app.flags))
    }.getOrNull()

    private fun prefs(context: Context) = context.getSharedPreferences("qefto.keyboard", Context.MODE_PRIVATE)

    /** Whether the user chose the phone's keyboard over QEFTO's for secrets. QEFTO's is the default. */
    fun preferred(context: Context): Boolean = prefs(context).getBoolean("phone", false)
    fun prefer(context: Context, phone: Boolean) = prefs(context).edit().putBoolean("phone", phone).apply()
}
