package dev.nostafobic.prism.cloud

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * beta97 (owner: "add a star folder option, so user can star most used folders, in the cloud and files side"): the
 * cloud folders starred on this phone, by id (kept on this phone only, like the Files side's stars). They show as
 * places on the Cloud's home. The Safe's folders aren't starred (its names stay inside the Safe).
 */
object CloudStars {
    private val state = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = state.asStateFlow()
    private var loaded = false

    private fun prefs(context: Context) = context.getSharedPreferences("prism.cloud.stars", Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        state.value = prefs(context).getStringSet("ids", emptySet()).orEmpty().toSet()
    }

    fun toggle(context: Context, id: String) = set(context, id, id !in state.value.also { load(context) })

    fun set(context: Context, id: String, on: Boolean) {
        load(context)
        val next = if (on) state.value + id else state.value - id
        state.value = next
        prefs(context).edit().putStringSet("ids", next).apply()
    }

    /** Forgets every star (signing out, starting over). */
    fun clear(context: Context) { state.value = emptySet(); prefs(context).edit().clear().apply() }
}
