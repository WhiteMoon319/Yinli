package io.github.whitemoon319.yinli

/** Pure visibility rules for the source entry on QQ's own player Activity. */
internal object NativeSourceRules {
    fun visible(
        active: Boolean,
        withMinibar: Boolean,
        nativePage: Boolean,
        stopped: Boolean,
        extOn: Boolean,
        sourcesAvailable: Boolean,
        hasTitle: Boolean,
        player: Boolean,
        shell: Boolean,
        playerEnabled: Boolean,
        bypass: Boolean,
        attachFailed: Boolean,
    ): Boolean = active && !withMinibar && nativePage && !stopped && extOn && sourcesAvailable && hasTitle &&
        !player && !shell && (!playerEnabled || bypass || attachFailed)
}
