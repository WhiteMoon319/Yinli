package io.github.whitemoon319.yinli

/** One main-thread callback for source draws, panel movement and bounded retries. */
internal class QueueSampleScheduler(
    private val now: () -> Long,
    private val postAt: (Runnable, Long) -> Unit,
    private val cancel: (Runnable) -> Unit,
    private val capture: () -> Boolean,
) : Runnable {
    private var lastSample: Long? = null
    private var pendingAt: Long? = null
    private var retries = 0
    private var closed = false

    fun sourceDraw(eco: Boolean) {
        val interval = if (eco) 400L else 200L
        val time = now()
        schedule(lastSample?.let { maxOf(time, it + interval) } ?: time)
    }

    fun geometryChanged(eco: Boolean) {
        val delay = if (lastSample == null) 0L else if (eco) 200L else 80L
        schedule(now() + delay)
    }

    // A newer frame will be included in an existing capture. Never postpone it.
    private fun schedule(at: Long) {
        if (closed) return
        pendingAt?.let {
            if (it <= at) return
            cancel(this)
        }
        pendingAt = at
        postAt(this, at)
    }

    override fun run() {
        if (closed) return
        pendingAt = null
        lastSample = now()
        if (capture()) {
            retries = 0
        } else if (retries < 2) {
            retries++
            schedule(now() + 220L)
        }
    }

    fun close() {
        closed = true
        pendingAt = null
        cancel(this)
    }
}
