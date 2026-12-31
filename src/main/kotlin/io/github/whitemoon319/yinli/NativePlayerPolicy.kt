package io.github.whitemoon319.yinli

/** Pure native-player bypass/preference state; time and preference are injected for tests. */
internal class NativePlayerPolicy(
    private val now: () -> Long,
    private val windowMs: Long = 1500L,
    private val preferred: () -> Boolean = { false },
) {
    private var bypassing = false
    private var deadline = 0L

    fun consume(token: Boolean) {
        if (!token || preferred()) return
        bypassing = true
        deadline = now() + windowMs
    }

    fun bypassing(): Boolean = preferred() || bypassing

    fun isTransient(): Boolean = bypassing && !preferred()

    fun remaining(): Long =
        if (isTransient()) (deadline - now()).coerceAtLeast(0L) else 0L

    /** Clears the transient window only after it expires; explicit native preference wins. */
    fun clearIfExpired(): Boolean {
        if (!isTransient() || now() < deadline) return false
        bypassing = false
        deadline = 0L
        return true
    }

    fun clearTransient() {
        bypassing = false
        deadline = 0L
    }
}
