package io.github.whitemoon319.yinli

import android.content.Context
import android.os.SystemClock

internal object TransferPlayback {
    fun current(ctx: Context): CloudTransfer? {
        if (!CloudStream.enabled() || !ServiceProbe.supported(ctx)) return null
        val song = Yinli.currentHostSong() ?: return null
        val key = Yinli.identify(song)
        if (key != Yinli.track.key) return null
        val id = CloudSession.recording(ctx, Songs.path(song)) ?: return null
        val duration = Songs.duration(song)
        val position = runCatching { Playback(ctx.classLoader).position(true) }.getOrNull() ?: return null
        if (position.first !in 0 until duration || position.second <= 0 ||
            kotlin.math.abs(position.second - duration) > 1000L ||
            Yinli.currentHostSong()?.let(Yinli::identify) != key) return null
        return CloudTransfer(id, duration, position.first)
    }

    fun seek(ctx: Context, entry: CloudTransfer, guard: () -> Boolean): String {
        val transport = HostTransport(ctx) {}
        val unavailable = "未能确认当前播放位置，请手动定位到 ${clock(entry.position)}"
        transport.start()
        try {
            val deadline = SystemClock.elapsedRealtime() + 2600L
            while (SystemClock.elapsedRealtime() < deadline) {
                val song = Yinli.currentHostSong() ?: return unavailable
                val track = Yinli.track
                if (Yinli.identify(song) == track.key) {
                    val id = CloudSession.recording(ctx, Songs.path(song))
                    if (!entry.matches(id, track.duration)) return unavailable
                    transport.discover(SystemClock.elapsedRealtime())
                    val sample = transport.sample(track)
                    if (sample != null && sample.playing && entry.matches(id, sample.duration)) {
                        if (SystemClock.elapsedRealtime() >= deadline || !guard() || Yinli.currentHostSong()?.let(Yinli::identify) != track.key) return unavailable
                        return if (transport.send("定位", track, entry.position) == HostTransport.Result.SENT)
                            "已请求从 ${clock(entry.position)} 接续" else unavailable
                    }
                }
                Thread.sleep(100)
            }
            return unavailable
        } finally { transport.stop() }
    }
}
