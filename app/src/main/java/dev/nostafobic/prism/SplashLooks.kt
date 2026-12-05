package dev.nostafobic.prism

import android.app.Activity
import android.os.Build

/**
 * beta66: the launch screen Android shows before PRISM's first frame takes the colour of the theme that will open, so
 * a Sorbet or Kiln opening doesn't start from paper or black. Android only reads it at launch, so PRISM tells it ahead
 * for the next launch (Android 13+, which keeps the choice). With Auto, the day/night pair styles follow the phone's
 * dark mode by themselves (res/values and res/values-night/splash_looks.xml). Older versions keep paper/black.
 */
internal object SplashLooks {
    fun remember(activity: Activity, dark: Boolean?, dayLook: String, nightLook: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        runCatching { activity.splashScreen.setSplashScreenTheme(style(dark, dayLook, nightLook)) }
    }

    /** The style for the next launch: the forced theme's colour, or the day/night pair that follows the phone. */
    fun style(dark: Boolean?, dayLook: String, nightLook: String): Int = when (dark) {
        false -> single(dayLook)
        true -> single(nightLook)
        null -> pair(dayLook, nightLook)
    }

    private fun single(key: String): Int = when (key) {
        "light" -> R.style.Theme_Prism_Starting_Light
        "sorbet" -> R.style.Theme_Prism_Starting_Sorbet
        "crema" -> R.style.Theme_Prism_Starting_Crema
        "linen" -> R.style.Theme_Prism_Starting_Linen
        "matcha" -> R.style.Theme_Prism_Starting_Matcha
        "dark" -> R.style.Theme_Prism_Starting_Dark
        "kiln" -> R.style.Theme_Prism_Starting_Kiln
        "polar" -> R.style.Theme_Prism_Starting_Polar
        "afterhours" -> R.style.Theme_Prism_Starting_Afterhours
        "signal" -> R.style.Theme_Prism_Starting_Signal
        "voltage" -> R.style.Theme_Prism_Starting_Voltage
        else -> R.style.Theme_Prism_Starting
    }

    private fun pair(day: String, night: String): Int = when ("$day/$night") {
        "light/kiln" -> R.style.Theme_Prism_Starting_LightKiln
        "light/polar" -> R.style.Theme_Prism_Starting_LightPolar
        "light/afterhours" -> R.style.Theme_Prism_Starting_LightAfterhours
        "light/signal" -> R.style.Theme_Prism_Starting_LightSignal
        "light/voltage" -> R.style.Theme_Prism_Starting_LightVoltage
        "sorbet/dark" -> R.style.Theme_Prism_Starting_SorbetDark
        "sorbet/kiln" -> R.style.Theme_Prism_Starting_SorbetKiln
        "sorbet/polar" -> R.style.Theme_Prism_Starting_SorbetPolar
        "sorbet/afterhours" -> R.style.Theme_Prism_Starting_SorbetAfterhours
        "sorbet/signal" -> R.style.Theme_Prism_Starting_SorbetSignal
        "sorbet/voltage" -> R.style.Theme_Prism_Starting_SorbetVoltage
        "crema/dark" -> R.style.Theme_Prism_Starting_CremaDark
        "crema/kiln" -> R.style.Theme_Prism_Starting_CremaKiln
        "crema/polar" -> R.style.Theme_Prism_Starting_CremaPolar
        "crema/afterhours" -> R.style.Theme_Prism_Starting_CremaAfterhours
        "crema/signal" -> R.style.Theme_Prism_Starting_CremaSignal
        "crema/voltage" -> R.style.Theme_Prism_Starting_CremaVoltage
        "linen/dark" -> R.style.Theme_Prism_Starting_LinenDark
        "linen/kiln" -> R.style.Theme_Prism_Starting_LinenKiln
        "linen/polar" -> R.style.Theme_Prism_Starting_LinenPolar
        "linen/afterhours" -> R.style.Theme_Prism_Starting_LinenAfterhours
        "linen/signal" -> R.style.Theme_Prism_Starting_LinenSignal
        "linen/voltage" -> R.style.Theme_Prism_Starting_LinenVoltage
        "matcha/dark" -> R.style.Theme_Prism_Starting_MatchaDark
        "matcha/kiln" -> R.style.Theme_Prism_Starting_MatchaKiln
        "matcha/polar" -> R.style.Theme_Prism_Starting_MatchaPolar
        "matcha/afterhours" -> R.style.Theme_Prism_Starting_MatchaAfterhours
        "matcha/signal" -> R.style.Theme_Prism_Starting_MatchaSignal
        "matcha/voltage" -> R.style.Theme_Prism_Starting_MatchaVoltage
        else -> R.style.Theme_Prism_Starting
    }
}
