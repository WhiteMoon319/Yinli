package io.github.whitemoon319.yinli

/**
 * Per-player-page native state.
 *
 * An explicit "stay on QQ's native player" choice is sticky for the page
 * session, while a plain native launch only gets a short transient bypass.
 */
internal class NativePlayerSession(
    now: () -> Long,
    private val consumePreference: () -> Boolean,
    private val consumeTransient: () -> Boolean,
    windowMs: Long = 1500L,
) {
    var userNative: Boolean = false
        private set

    private val policy = NativePlayerPolicy(now, windowMs) { userNative }

    init {
        adoptLaunch()
    }

    /** Called when the Activity resumes so a reused player page adopts a new choice. */
    fun resume(onNativeLaunch: () -> Unit = {}) {
        if (adoptLaunch()) onNativeLaunch()
    }

    fun chooseNative() {
        policy.clearTransient()
        userNative = true
    }

    fun chooseYinli() {
        policy.clearTransient()
        userNative = false
    }

    fun bypassing(): Boolean = policy.bypassing()

    fun clearIfExpired(): Boolean = policy.clearIfExpired()

    fun isTransient(): Boolean = policy.isTransient()

    fun remaining(): Long = policy.remaining()

    fun clearTransient() = policy.clearTransient()

    private fun adoptLaunch(): Boolean {
        val explicit = consumePreference()
        val transient = consumeTransient()
        if (explicit) {
            chooseNative()
        } else if (transient) {
            userNative = false
            policy.consume(true)
        }
        return explicit
    }
}
