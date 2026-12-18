package dev.nostafobic.qefto

/** Skip, completion, decoder failure and timeouts can race on the UI thread. */
internal class IntroHandoff(private val onPrepare: () -> Unit, private val onFinish: () -> Unit) {
    private var prepared = false
    private var closed = false

    fun prepare() {
        if (prepared || closed) return
        prepared = true
        onPrepare()
    }

    fun finish() {
        if (closed) return
        closed = true
        if (!prepared) onPrepare()
        onFinish()
    }

    fun dispose() {
        closed = true
    }
}
