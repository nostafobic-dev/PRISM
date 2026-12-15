package dev.nostafobic.prism.cloud

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * beta97 (owner: "add a star folder option, so user can star most used folders, in the cloud and files side"): the
 * cloud folders starred on this phone, by id (kept on this phone only, like the Files side's stars). They show as
 * places on the Cloud's home. The Safe's folders aren't starred (its names stay inside the Safe).
 * rc32 (N-305): one list per account ([Cloud.stars]); the first account's is kept where it always was.
 */
class CloudStars internal constructor(context: Context, private val name: String) {
    private val app = context.applicationContext
    private val state = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = state.asStateFlow()
    @Volatile private var loaded = false

    private fun prefs() = app.getSharedPreferences(name, Context.MODE_PRIVATE)

    fun load() {
        if (loaded) return
        loaded = true
        state.value = prefs().getStringSet("ids", emptySet()).orEmpty().toSet()
    }

    fun toggle(id: String) { load(); set(id, id !in state.value) }

    fun set(id: String, on: Boolean) {
        load()
        val next = if (on) state.value + id else state.value - id
        state.value = next
        prefs().edit().putStringSet("ids", next).apply()
    }

    /** Forgets every star (signing out, starting over). */
    fun clear() { state.value = emptySet(); prefs().edit().clear().apply() }
}
