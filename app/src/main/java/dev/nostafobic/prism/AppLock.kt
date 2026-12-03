package dev.nostafobic.prism

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.cloud.SafeLock
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App lock (beta11): when it's on, PRISM is covered whenever it starts or comes back from the background, until the
 * fingerprint, face or screen lock confirms it's you. The cover is opaque and takes every touch, and the recent-apps
 * preview is blanked, so nothing of PRISM can be seen or used before that.
 */
object AppLock {
    private val lockedState = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = lockedState.asStateFlow()
    private var started = 0

    private fun prefs(context: Context) = context.getSharedPreferences("prism.lock", Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("on", false)

    fun set(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("on", on).apply()
        if (!on) lockedState.value = false
    }

    fun unlock() { lockedState.value = false }

    /** Locks at start and each time the last PRISM screen goes to the background. */
    fun install(app: Application) {
        lockedState.value = enabled(app)
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, state: Bundle?) = protect(activity)
            override fun onActivityStarted(activity: Activity) { started++; protect(activity) }
            override fun onActivityStopped(activity: Activity) {
                started = (started - 1).coerceAtLeast(0)
                if (started == 0 && enabled(app) && !activity.isChangingConfigurations) lockedState.value = true
            }
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /** No PRISM content in the recent-apps preview while the lock is on. */
    private fun protect(activity: Activity) {
        val on = enabled(activity)
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!on)
        else if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/** Puts the lock cover over [content] while PRISM is locked. */
@Composable
fun AppLockGate(content: @Composable () -> Unit) {
    val locked by AppLock.locked.collectAsState()
    Box(Modifier.fillMaxSize()) {
        content()
        if (locked) dev.nostafobic.prism.design.PrismTheme(dark = GrabStore.get(LocalContext.current).settings.value.dark) { LockCover() }
    }
}

@Composable
private fun LockCover() {
    val context = LocalContext.current
    var error by remember { mutableStateOf("") }
    val ask = {
        SafeLock.confirm(context) { ok, message -> if (ok) AppLock.unlock() else error = message.orEmpty() }
    }
    LaunchedEffect(Unit) { ask() }
    BackHandler { (context as? Activity)?.moveTaskToBack(true) }
    Box(Modifier.fillMaxSize().background(PrismColors.Background).clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center) {
        Column(Modifier.padding(PrismSpace.xxl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            PrismLogo(Modifier.size(72.dp))
            PrismText("PRISM is locked", style = Prism.type.title, textAlign = TextAlign.Center)
            Note(error.ifBlank { "Confirm it's you with your fingerprint, face or screen lock." })
            GlassButton("Unlock", { error = ""; ask() }, icon = R.drawable.ic_fingerprint, kind = ButtonKind.Primary)
        }
    }
}
